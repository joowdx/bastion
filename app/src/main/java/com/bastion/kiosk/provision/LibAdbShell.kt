package com.bastion.kiosk.provision

import android.os.Build
import com.bastion.kiosk.appcontrol.AppBatch
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.AdbAuthenticationFailedException
import io.github.muntashirakon.adb.AdbPairingRequiredException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * [AdbShell] over libadb (research R1). The host is a private constant: this class can only
 * reach this device's own Wireless debugging (research R4, FR-006, constitution III). Every
 * command passes [checkedShell] before the socket, so only the reviewed list is ever sent.
 *
 * TLS 1.3 with keying-material export comes from the bundled Conscrypt, which libadb finds by
 * reflection (`org.conscrypt.Conscrypt`; research R2).
 *
 * [keys] supplies the key pair: since 006 it is the stored key ([StoredAdbKey], research R3).
 */
class LibAdbShell(keys: () -> AdbKeys) : AdbShell {

    private val keyPair by lazy { sessionKeys(keys) }

    private val manager = object : AbsAdbConnectionManager() {
        override fun getPrivateKey(): PrivateKey = keyPair.privateKey
        override fun getCertificate(): Certificate = keyPair.certificate
        override fun getDeviceName(): String = DEVICE_NAME
    }.apply {
        setApi(Build.VERSION.SDK_INT)
        setTimeout(TIMEOUT_S, TimeUnit.SECONDS)
        setThrowOnUnauthorised(true)
    }

    override suspend fun pair(port: Int, code: String) = withContext(Dispatchers.IO) {
        val paired = try {
            manager.pair(LOOPBACK, port, code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ConnectException) {
            throw IOException("Pairing service not reachable", e)
        } catch (e: SocketTimeoutException) {
            throw IOException("Pairing service not reachable", e)
        } catch (e: SSLException) {
            if (e.message?.contains("TLSv1.3") == true) throw IllegalStateException("TLS 1.3 unavailable", e)
            throw PairingRejected(e)
        } catch (e: Exception) {
            // After the TLS handshake every libadb failure means the SPAKE2 exchange failed,
            // which is what a wrong or expired code looks like.
            throw PairingRejected(e)
        }
        if (!paired) throw PairingRejected()
    }

    override suspend fun connect(port: Int) = withContext(Dispatchers.IO) {
        val connected = try {
            manager.connect(LOOPBACK, port)
        } catch (e: CancellationException) {
            throw e
        } catch (e: AdbPairingRequiredException) {
            // libadb's reading of adbd refusing the TLS client key: the key isn't paired (006).
            throw Unauthorised(e)
        } catch (e: AdbAuthenticationFailedException) {
            throw Unauthorised(e)
        } catch (e: Exception) {
            throw ConnectionLost(e)
        }
        if (!connected) throw ConnectionLost()
    }

    override suspend fun run(command: ShellCommand): String = runShell(command.checkedShell())

    override suspend fun runBatch(batch: AppBatch): List<Result<String>> {
        batch.commands.forEach { it.checkedShell() }
        return batch.split(runShell(batch.render()))
    }

    /** [shell] has already passed [checkedShell] (or is a batch of commands that each did). */
    private suspend fun runShell(shell: String): String = withContext(Dispatchers.IO) {
        try {
            manager.openStream("shell:$shell").use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (true) {
                    // libadb drains queued data first, then reports the remote close either
                    // as -1 or as IOException("Stream closed."); both mean end of output.
                    val n = try {
                        stream.read(buf, 0, buf.size)
                    } catch (e: IOException) {
                        if (stream.isClosed) -1 else throw e
                    }
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
                out.toString(Charsets.UTF_8.name())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw ConnectionLost(e)
        }
    }

    override fun close() {
        runCatching { manager.close() }
    }

    private companion object {
        const val LOOPBACK = "127.0.0.1"
        const val DEVICE_NAME = "Bastion"
        const val TIMEOUT_S = 10L

        /** Keys pinned in libadb's process-wide TLS context when it can't be reset. */
        private var pinned: AdbKeys? = null

        /**
         * libadb builds its TLS context once per process (`SslUtils.sslContext`) with the first
         * key it sees. Since 006 there is one stored key per device (research R3), so this only
         * matters when the key is replaced: after its file is deleted (owner removal, cleared
         * data) and setup makes a new one in the same process. A stale context would present the
         * old certificate while pairing sends the new key, and adbd would reject the connect.
         * Clear the cache so the current key is used; if that fails, reuse the key libadb holds.
         */
        @Synchronized
        fun sessionKeys(generate: () -> AdbKeys): AdbKeys {
            val reset = runCatching {
                Class.forName("io.github.muntashirakon.adb.SslUtils").getDeclaredField("sslContext")
                    .apply { isAccessible = true }
                    .set(null, null)
            }.isSuccess
            if (reset) return generate()
            return pinned ?: generate().also { pinned = it }
        }
    }
}
