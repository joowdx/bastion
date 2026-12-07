package com.bastion.kiosk.policy

/**
 * Applies a [PolicyPlan] through [KioskPolicy]. Order matters: the lock task allowlist goes first
 * so startLockTask succeeds, and clearing it on stop makes the system leave lock task mode.
 */
object PlanApplier {
    fun apply(policy: KioskPolicy, plan: PolicyPlan) {
        policy.setLockTaskPackages(plan.lockTaskPackages)
        policy.setLockTaskFeatures(plan.lockTaskFeatures)
        policy.setStatusBarDisabled(plan.statusBarDisabled)
        plan.restrictionsOn.forEach { policy.setUserRestriction(it, true) }
        plan.restrictionsOff.forEach { policy.setUserRestriction(it, false) }
        policy.setCameraDisabled(plan.cameraDisabled)
        plan.permissionsGranted.forEach { policy.setAppPermissionsGranted(it, true) }
        plan.permissionsReleased.forEach { policy.setAppPermissionsGranted(it, false) }
        plan.grants.forEach { policy.grantPermission(it.pkg, it.permission) }
        policy.setStayOnWhilePluggedIn(plan.stayOnWhilePluggedIn)
        policy.setPersistentHome(plan.bastionIsHome, plan.launcherHome)
    }
}
