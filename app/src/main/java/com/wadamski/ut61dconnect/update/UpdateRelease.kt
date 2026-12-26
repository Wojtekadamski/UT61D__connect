package com.wadamski.ut61dconnect.update

import org.json.JSONObject

/** Metadata is generated from the signed APK by the release workflow. */
data class UpdateRelease(
    val versionCode: Long,
    val versionName: String,
    val sha256: String,
    val signerSha256: String,
    val sizeBytes: Long
) {
    val isBeta: Boolean get() = "-beta." in versionName
    val tag: String get() = "v" + versionName
    val downloadUrl: String get() =
        "https://github.com/Wojtekadamski/UT61D__connect/releases/download/" + tag + "/UT61D-Connect.apk"

    fun isNewerThan(installedCode: Long): Boolean = versionCode > installedCode

    companion object {
        const val MAX_APK_BYTES = 100L * 1024L * 1024L
        private val VERSION = Regex("[0-9]+(?:\\.[0-9]+){1,2}(?:-beta\\.[1-9][0-9]*)?")
        private val HASH = Regex("[0-9a-f]{64}")

        fun isBetaTag(tag: String): Boolean = tag.startsWith("v") &&
            VERSION.matches(tag.removePrefix("v")) && "-beta." in tag

        fun choose(stable: UpdateRelease, beta: UpdateRelease?, betaEnabled: Boolean): UpdateRelease {
            require(!stable.isBeta)
            require(beta == null || beta.isBeta)
            return if (betaEnabled && beta != null && beta.versionCode > stable.versionCode) beta else stable
        }

        fun parse(json: String): UpdateRelease {
            val obj = JSONObject(json)
            val release = UpdateRelease(
                obj.getLong("versionCode"),
                obj.getString("versionName"),
                obj.getString("sha256").lowercase(java.util.Locale.ROOT),
                obj.getString("signerSha256").lowercase(java.util.Locale.ROOT),
                obj.getLong("sizeBytes")
            )
            require(release.versionCode in 1..Int.MAX_VALUE.toLong()) { "Nieprawidłowy kod wersji." }
            require(VERSION.matches(release.versionName)) { "Nieprawidłowy numer wersji." }
            require(HASH.matches(release.sha256) && HASH.matches(release.signerSha256)) { "Nieprawidłowa suma kontrolna." }
            require(release.sizeBytes in 1..MAX_APK_BYTES) { "Nieprawidłowy rozmiar APK." }
            return release
        }
    }
}
