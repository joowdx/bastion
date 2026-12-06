package com.bastion.kiosk.update

import com.bastion.kiosk.BuildConfig

/**
 * A release version, MAJOR.MINOR.PATCH (004 data-model.md AppVersion). The same rule is enforced
 * on tags by the release workflow and on `-PbastionVersion` by the Gradle build.
 */
data class AppVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<AppVersion> {

    /** Android's update number; rises with the version because minor and patch stay under 100. */
    val versionCode: Int get() = major * 10000 + minor * 100 + patch

    override fun compareTo(other: AppVersion): Int =
        compareValuesBy(this, other, AppVersion::major, AppVersion::minor, AppVersion::patch)

    override fun toString() = "$major.$minor.$patch"

    companion object {
        private val RULE = Regex("""^v?(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]?)\.(0|[1-9][0-9]?)$""")

        /** `1.2.3` or `v1.2.3`; null for anything else (leading zeros, suffixes, out of range). */
        fun parse(text: String): AppVersion? {
            val (a, b, c) = RULE.matchEntire(text)?.destructured ?: return null
            return AppVersion(a.toInt(), b.toInt(), c.toInt())
        }

        /** The installed version, or null for a development build (any official release is newer). */
        fun installed(
            versionName: String = BuildConfig.VERSION_NAME,
            official: Boolean = BuildConfig.OFFICIAL_RELEASE,
        ): AppVersion? = if (official) parse(versionName) else null

        fun displayText(
            versionName: String = BuildConfig.VERSION_NAME,
            official: Boolean = BuildConfig.OFFICIAL_RELEASE,
        ): String = if (official) "Bastion $versionName" else "Bastion (development build)"

        /** True if [offered] is newer than [installed]; every release is newer than a development build. */
        fun isNewer(offered: AppVersion, installed: AppVersion?): Boolean = installed == null || offered > installed
    }
}
