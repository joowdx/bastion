package com.bastion.kiosk.update

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** A full disk and a lost connection are different results (004 US4). */
class CopyDownloadTest {
    private val hello = "hello".toByteArray()
    private val helloSha = "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"

    private val brokenRead = object : InputStream() {
        override fun read(): Int = throw IOException("connection reset")
    }
    private val brokenWrite = object : OutputStream() {
        override fun write(b: Int) = throw IOException("ENOSPC")
    }

    @Test fun copiesHashesAndReportsProgress() = runTest {
        val out = ByteArrayOutputStream()
        val percents = mutableListOf<Int>()
        val r = copyDownload(ByteArrayInputStream(hello), { out }, total = 5, maxBytes = 10, percents::add)
        assertEquals(DownloadResult.Ok(helloSha, 5), r)
        assertArrayEquals(hello, out.toByteArray())
        assertEquals(listOf(100), percents)
    }

    @Test fun failedReadIsAFailedConnection() = runTest {
        assertEquals(DownloadResult.Failed, copyDownload(brokenRead, { ByteArrayOutputStream() }, 5, 10) {})
    }

    @Test fun failedWriteIsNoSpace() = runTest {
        assertEquals(DownloadResult.NoSpace, copyDownload(ByteArrayInputStream(hello), { brokenWrite }, 5, 10) {})
    }

    @Test fun fileThatCantBeCreatedIsNoSpace() = runTest {
        assertEquals(
            DownloadResult.NoSpace,
            copyDownload(ByteArrayInputStream(hello), { throw IOException("ENOSPC") }, 5, 10) {},
        )
    }

    @Test fun stopsAtTheLimitWhenTheServerSendsNoSize() = runTest {
        val out = ByteArrayOutputStream()
        assertEquals(DownloadResult.TooLarge, copyDownload(ByteArrayInputStream(hello), { out }, -1, 4) {})
        assertEquals(0, out.size())
    }
}
