package com.bastion.kiosk.update

import android.content.pm.PackageManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdateVerifierTest {
    private val sha = "a".repeat(64)
    private val certs = setOf("c0ffee")
    private val ok = UpdateVerifier.Input(
        expectedSha256 = sha, actualSha256 = sha,
        packageName = "com.bastion.kiosk", expectedPackage = "com.bastion.kiosk",
        signers = certs, installedSigners = certs,
        versionCode = 401, installedVersionCode = 400,
        versionName = "0.4.1", installedVersionName = "0.4.0",
    )

    @Test fun passesWhenEverythingMatches() {
        assertEquals(Verification.Ok, UpdateVerifier.verify(ok))
    }

    @Test fun checksumMismatch() {
        assertEquals(Verification.ChecksumMismatch, UpdateVerifier.verify(ok.copy(actualSha256 = "b".repeat(64))))
    }

    @Test fun checksumComparisonIgnoresCase() {
        assertEquals(Verification.Ok, UpdateVerifier.verify(ok.copy(expectedSha256 = "A".repeat(64))))
    }

    @Test fun wrongPackage() {
        assertEquals(Verification.WrongPackage, UpdateVerifier.verify(ok.copy(packageName = "com.evil")))
        assertEquals(Verification.WrongPackage, UpdateVerifier.verify(ok.copy(packageName = null)))
    }

    @Test fun wrongSigner() {
        assertEquals(Verification.WrongSigner, UpdateVerifier.verify(ok.copy(signers = setOf("bad"))))
        assertEquals(Verification.WrongSigner, UpdateVerifier.verify(ok.copy(signers = emptySet())))
        assertEquals(
            Verification.WrongSigner,
            UpdateVerifier.verify(ok.copy(signers = emptySet(), installedSigners = emptySet())),
        )
    }

    @Test fun notNewer() {
        assertEquals(
            Verification.NotNewer("0.4.0", "0.4.0"),
            UpdateVerifier.verify(ok.copy(versionCode = 400, versionName = "0.4.0")),
        )
        assertEquals(
            Verification.NotNewer("0.4.0", "0.3.9"),
            UpdateVerifier.verify(ok.copy(versionCode = 309, versionName = "0.3.9")),
        )
    }

    @Test fun checksumIsCheckedFirst() {
        val all = ok.copy(actualSha256 = "b".repeat(64), packageName = "x", signers = emptySet(), versionCode = 1)
        assertEquals(Verification.ChecksumMismatch, UpdateVerifier.verify(all))
    }

    @Test fun readsTheDigestFromASha256sumLine() {
        val digest = "0123456789abcdef".repeat(4)
        assertEquals(digest, UpdateVerifier.expectedDigest("$digest  bastion-0.4.1.apk\n"))
        assertEquals(digest, UpdateVerifier.expectedDigest(digest.uppercase()))
        assertNull(UpdateVerifier.expectedDigest("not a digest"))
        assertNull(UpdateVerifier.expectedDigest("abc123  file"))
        assertNull(UpdateVerifier.expectedDigest(""))
    }

    /** Android 9, 10 and early 13 read an archive's certificates only when asked with the old flag. */
    @Test @Suppress("DEPRECATION")
    fun archiveIsReadWithBothSignerFlags() {
        assertEquals(
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES,
            UpdateVerifier.ARCHIVE_FLAGS,
        )
    }

    @Test fun messages() {
        assertEquals("The download was damaged. Try again.", Verification.ChecksumMismatch.message)
        assertEquals("This file is not Bastion.", Verification.WrongPackage.message)
        assertEquals("This package is not signed by the Bastion release key.", Verification.WrongSigner.message)
        assertEquals("Version 0.3.9 is not newer than the installed 0.4.0.", Verification.NotNewer("0.4.0", "0.3.9").message)
    }
}
