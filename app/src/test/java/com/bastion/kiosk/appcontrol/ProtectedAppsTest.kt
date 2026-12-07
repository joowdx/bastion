package com.bastion.kiosk.appcontrol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** data-model.md ProtectedApps, research R8. */
class ProtectedAppsTest {
    private val self = "com.bastion.kiosk"
    private fun app(pkg: String, uid: Int = 10100, persistent: Boolean = false) = InstalledApp(pkg, uid, persistent)

    private val apps = listOf(
        app(self),
        app("com.shop.menu"),
        app("com.android.documentsui"),
        app("com.example.chat"),
        app("com.example.news"),
        app("com.google.android.inputmethod.latin"),
        app("com.google.android.webview"),
        app("com.google.android.gms"),
        app("com.google.android.gsf"),
        app("com.google.android.dialer"),
        app("com.google.android.apps.messaging"),
        app("com.sec.android.app.launcher"),
        app("com.android.phone", uid = 1001),
        app("com.android.systemui", uid = 10050, persistent = true),
        app("com.example.persistent", persistent = true),
        app("com.example.mdm"),
        app("android", uid = 1000),
        app("com.android.permissioncontroller"),
        app("com.android.settings", uid = 1000),
    )

    private val inputs = ProtectedInputs(
        self = self,
        kioskPackages = setOf("com.shop.menu"),
        filePicker = "com.android.documentsui",
        holders = setOf(
            "com.google.android.inputmethod.latin",
            "com.google.android.webview",
            "com.google.android.dialer",
            "com.google.android.apps.messaging",
            "com.sec.android.app.launcher",
            "com.example.mdm",
        ),
        apps = apps,
    )

    private val protected = ProtectedApps.of(inputs)

    @Test fun bastionKioskAndFilePickerAreProtected() {
        assertTrue(self in protected)
        assertTrue("com.shop.menu" in protected)
        assertTrue("com.android.documentsui" in protected)
    }

    @Test fun filePickerOnlyWhileLetIn() {
        assertFalse("com.android.documentsui" in ProtectedApps.of(inputs.copy(filePicker = null)))
    }

    @Test fun gatheredHoldersAreProtected() {
        listOf(
            "com.google.android.inputmethod.latin", "com.google.android.webview", "com.google.android.dialer",
            "com.google.android.apps.messaging", "com.sec.android.app.launcher", "com.example.mdm",
        ).forEach { assertTrue(it, it in protected) }
    }

    @Test fun fixedSystemPackagesAreProtected() {
        listOf(
            "com.google.android.gms", "com.google.android.gsf", "com.android.phone", "com.android.systemui",
            "com.android.permissioncontroller", "com.android.settings",
        ).forEach { assertTrue(it, it in protected) }
    }

    @Test fun persistentAppsAndCoreUidsAreProtected() {
        assertTrue("com.example.persistent" in protected)
        assertTrue("android" in protected)
    }

    @Test fun ordinaryAppsAreNotProtected() {
        assertFalse("com.example.chat" in protected)
        assertFalse("com.example.news" in protected)
    }

    @Test fun quietSetIsInstalledMinusProtected() {
        assertEquals(setOf("com.example.chat", "com.example.news"), apps.map { it.pkg }.toSet() - protected)
    }
}
