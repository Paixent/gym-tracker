package io.github.paixent.gymtracker.core.updater

import kotlinx.serialization.Serializable

/** Version nach dem Muster aus `version.txt`. [code] rechnet wie der versionCode in `app/build.gradle.kts`. */
@Serializable
data class AppVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<AppVersion> {
    val code: Int get() = major * 1_000_000 + minor * 1_000 + patch

    override fun compareTo(other: AppVersion): Int = code.compareTo(other.code)

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        /** Android nimmt höchstens 2 100 000 000 als versionCode an. */
        private const val MAX_MAJOR = 2_099
        private val TAG = Regex("v(0|[1-9][0-9]{0,3})\\.(0|[1-9][0-9]{0,2})\\.(0|[1-9][0-9]{0,2})")

        fun fromTag(tag: String): AppVersion? {
            val (major, minor, patch) = TAG.matchEntire(tag)?.destructured ?: return null
            return AppVersion(major.toInt(), minor.toInt(), patch.toInt()).takeIf { it.major <= MAX_MAJOR }
        }

        fun fromCode(code: Long): AppVersion =
            AppVersion((code / 1_000_000).toInt(), (code / 1_000 % 1_000).toInt(), (code % 1_000).toInt())
    }
}
