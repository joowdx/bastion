package com.bastion.kiosk.update

import com.bastion.kiosk.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.coroutineContext

sealed interface FeedResult {
    data class Ok(val json: String) : FeedResult
    data object NoReleases : FeedResult
    data object RateLimited : FeedResult
    data object Unreachable : FeedResult
}

sealed interface DownloadResult {
    /** [sha256] is lowercase hex of what was written to the file. */
    data class Ok(val sha256: String, val bytes: Long) : DownloadResult
    data object TooLarge : DownloadResult
    data object Failed : DownloadResult
}

/**
 * The only place Bastion talks to the internet (constitution III v1.4.0, 004 research R5,
 * contracts/release-feed.md). Called only from UpdateManager, which asks UpdatePolicy first.
 */
interface UpdateClient {
    suspend fun latest(): FeedResult
    suspend fun download(url: String, dest: File, maxBytes: Long, onProgress: (Int) -> Unit = {}): DownloadResult
}

class HttpsUpdateClient(private val repo: String = BuildConfig.UPDATE_REPO) : UpdateClient {

    override suspend fun latest(): FeedResult = withContext(Dispatchers.IO) {
        val conn = try {
            open("https://api.github.com/repos/$repo/releases/latest", ACCEPT_JSON)
        } catch (_: IOException) {
            return@withContext FeedResult.Unreachable
        }
        try {
            when (conn.responseCode) {
                200 -> FeedResult.Ok(conn.inputStream.bufferedReader().use { it.readText() })
                404 -> FeedResult.NoReleases
                403, 429 -> FeedResult.RateLimited
                else -> FeedResult.Unreachable
            }
        } catch (_: IOException) {
            FeedResult.Unreachable
        } finally {
            conn.disconnect()
        }
    }

    override suspend fun download(url: String, dest: File, maxBytes: Long, onProgress: (Int) -> Unit): DownloadResult =
        withContext(Dispatchers.IO) {
            val conn = try {
                open(url, ACCEPT_BINARY)
            } catch (_: IOException) {
                return@withContext DownloadResult.Failed
            }
            try {
                if (conn.responseCode != 200) return@withContext DownloadResult.Failed
                val total = conn.contentLengthLong
                if (total > maxBytes) return@withContext DownloadResult.TooLarge

                dest.parentFile?.mkdirs()
                val digest = MessageDigest.getInstance("SHA-256")
                var written = 0L
                conn.inputStream.use { input ->
                    dest.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            written += n
                            if (written > maxBytes) return@withContext DownloadResult.TooLarge
                            digest.update(buf, 0, n)
                            out.write(buf, 0, n)
                            if (total > 0) onProgress((written * 100 / total).toInt())
                        }
                    }
                }
                DownloadResult.Ok(digest.digest().joinToString("") { "%02x".format(it) }, written)
            } catch (_: IOException) {
                DownloadResult.Failed
            } finally {
                conn.disconnect()
            }
        }

    /**
     * Opens [start] with redirects followed by hand, at most [MAX_REDIRECTS], each to https only.
     * Sends only the Accept header: no body, no query of our own, no device data.
     */
    private fun open(start: String, accept: String): HttpsURLConnection {
        var uri = URI(start)
        repeat(MAX_REDIRECTS + 1) {
            if (uri.scheme != "https") throw IOException("refusing non-https URL")
            val conn = uri.toURL().openConnection() as HttpsURLConnection
            conn.instanceFollowRedirects = false
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("Accept", accept)
            when (conn.responseCode) {
                301, 302, 303, 307, 308 -> {
                    val location = conn.getHeaderField("Location") ?: throw IOException("redirect without Location")
                    conn.disconnect()
                    uri = uri.resolve(location)
                }
                else -> return conn
            }
        }
        throw IOException("too many redirects")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        const val TIMEOUT_MS = 15_000
        const val ACCEPT_JSON = "application/vnd.github+json"
        const val ACCEPT_BINARY = "application/octet-stream"
    }
}
