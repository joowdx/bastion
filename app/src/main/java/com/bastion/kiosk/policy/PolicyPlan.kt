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
    val knox: KnoxPlan,
)

data class KnoxPlan(
    val hideSystemBars: Boolean = false,
    val blockMultiWindow: Boolean = false,
    val blockEdgeAndTaskManager: Boolean = false,
    val blockPowerOff: Boolean = false,
)
