package com.bastion.kiosk.appcontrol

/** What to do with the animation scales (data-model.md QuietPlan.animations). */
enum class AnimationAction { OFF, RESTORE, NONE }

/** data-model.md QuietInputs. [modes] holds the modes that were read (unknown apps are absent). */
data class QuietInputs(
    val active: Boolean,
    val quietOtherApps: Boolean,
    val noAnimations: Boolean,
    val ready: Boolean,
    val installed: Set<String>,
    val running: Set<String>,
    val kioskPackages: Set<String>,
    val protectedPackages: Set<String>,
    val self: String,
    val recorded: Map<String, AppOpMode>,
    val modes: Map<String, AppOpMode>,
    val animationsSaved: Boolean,
)

/** data-model.md QuietPlan. */
data class QuietPlan(
    val quietSet: Set<String>,
    val stop: Set<String>,
    val restrict: Set<String>,
    val release: Set<String>,
    val drop: Set<String>,
    val animations: AnimationAction,
) {
    /** Animations never need adb. */
    val needsAdb: Boolean get() = stop.isNotEmpty() || restrict.isNotEmpty() || release.isNotEmpty()
}

/** Pure: inputs → plan (FR-002, FR-004, FR-006, FR-013). */
object QuietPlanner {
    fun quietSet(i: QuietInputs): Set<String> =
        if (i.active && i.quietOtherApps && i.ready) {
            i.installed - i.self - i.kioskPackages - i.protectedPackages
        } else {
            emptySet()
        }

    fun plan(i: QuietInputs): QuietPlan {
        val quiet = quietSet(i)
        val recorded = i.recorded.keys
        return QuietPlan(
            quietSet = quiet,
            stop = quiet intersect i.running,
            restrict = quiet.filter { it !in recorded && i.modes[it].let { m -> m != null && m != AppOpMode.IGNORE } }.toSet(),
            release = (recorded intersect i.installed) - quiet,
            drop = recorded - i.installed,
            animations = when {
                i.active && i.noAnimations && !i.animationsSaved -> AnimationAction.OFF
                !(i.active && i.noAnimations) && i.animationsSaved -> AnimationAction.RESTORE
                else -> AnimationAction.NONE
            },
        )
    }
}
