package com.bastion.kiosk.policy

/** Everything Bastion asks of the device for one kiosk state. Pure data, never stored. */
data class PolicyPlan(
    val lockTaskPackages: List<String>,
    val lockTaskFeatures: Int,
    val statusBarDisabled: Boolean,
    val restrictionsOn: Set<String>,
    val restrictionsOff: Set<String>,
    val cameraDisabled: Boolean,
    val stayOnWhilePluggedIn: Boolean,
    val bastionIsHome: Boolean,
    /**
     * Launcher (`pkg/activity`) Home goes to while Bastion isn't Home. Pointing Home there also
     * makes Android give the default Home app back to it; only clearing Bastion's rule doesn't.
     */
    val launcherHome: String? = null,
    /** Apps whose runtime permissions are granted and locked. */
    val permissionsGranted: List<String> = emptyList(),
    /** Apps whose permissions go back to the user's control (grants already given stay). */
    val permissionsReleased: List<String> = emptyList(),
    /** Single runtime permissions granted one by one, e.g. Bastion's own notifications (009 R3). */
    val grants: List<PermissionGrant> = emptyList(),
    val knox: KnoxPlan,
)

data class KnoxPlan(
    val hideSystemBars: Boolean = false,
    val blockMultiWindow: Boolean = false,
    val blockEdgeAndTaskManager: Boolean = false,
    val blockPowerOff: Boolean = false,
)

/** One runtime permission for one package (009 research R3). */
data class PermissionGrant(val pkg: String, val permission: String)
