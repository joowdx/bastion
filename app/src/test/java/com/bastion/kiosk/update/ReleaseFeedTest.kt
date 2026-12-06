package com.bastion.kiosk.update

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseFeedTest {
    private fun fixture(name: String): String =
        checkNotNull(javaClass.getResource("/release/$name")) { "missing fixture $name" }.readText()

    @Test fun parsesAValidRelease() {
        val r = ReleaseFeed.parse(fixture("latest-ok.json"))
        assertNotNull(r)
        r!!
        assertEquals(AppVersion(0, 4, 1), r.version)
        assertEquals(
            "https://github.com/joowdx/bastion/releases/download/v0.4.1/bastion-0.4.1.apk",
            r.apkUrl,
        )
        assertEquals(
            "https://github.com/joowdx/bastion/releases/download/v0.4.1/bastion-0.4.1.apk.sha256",
            r.sha256Url,
        )
        assertEquals(true, r.notes.startsWith("Changes since v0.4.0:"))
    }

    @Test fun rejectsInvalidReleases() {
        listOf(
            "latest-draft.json", "latest-prerelease.json", "latest-no-apk.json",
            "latest-two-apks.json", "latest-bad-tag.json", "latest-http-asset.json",
        ).forEach { assertNull(it, ReleaseFeed.parse(fixture(it))) }
    }

    @Test fun rejectsAMissingOrInsecureChecksumAsset() {
        val noSum = JSONObject(fixture("latest-ok.json")).apply {
            put("assets", getJSONArray("assets").apply { remove(1) })
        }
        assertNull(ReleaseFeed.parse(noSum.toString()))

        val httpSum = JSONObject(fixture("latest-ok.json")).apply {
            val sum = getJSONArray("assets").getJSONObject(1)
            sum.put("browser_download_url", sum.getString("browser_download_url").replace("https://", "http://"))
        }
        assertNull(ReleaseFeed.parse(httpSum.toString()))
    }

    @Test fun cutsLongNotesAndToleratesMissingNotes() {
        val long = JSONObject(fixture("latest-ok.json")).put("body", "x".repeat(10_000))
        assertEquals(ReleaseFeed.MAX_NOTES, ReleaseFeed.parse(long.toString())!!.notes.length)

        val none = JSONObject(fixture("latest-ok.json")).apply { remove("body") }
        assertEquals("", ReleaseFeed.parse(none.toString())!!.notes)

        val nul = JSONObject(fixture("latest-ok.json")).put("body", JSONObject.NULL)
        assertEquals("", ReleaseFeed.parse(nul.toString())!!.notes)
    }

    @Test fun garbageIsNotARelease() {
        assertNull(ReleaseFeed.parse(""))
        assertNull(ReleaseFeed.parse("not json"))
        assertNull(ReleaseFeed.parse("[]"))
        assertNull(ReleaseFeed.parse("{}"))
    }
}
