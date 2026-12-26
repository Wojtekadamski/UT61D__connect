package com.wadamski.ut61dconnect.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONArray
import javax.net.ssl.HttpsURLConnection

class UpdateClient(private val context: Context) {
    private val pm = context.packageManager

    @Suppress("DEPRECATION")
    private val flags: Int
        get() = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun installed(): PackageInfo = pm.getPackageInfo(context.packageName, flags)

    val installedVersionCode: Long get() = PackageInfoCompat.getLongVersionCode(installed())
    val installedVersionName: String get() = installed().versionName ?: "?"

    @Suppress("DEPRECATION")
    private fun signingHashes(info: PackageInfo): List<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else info.signatures
        return signatures.orEmpty().map { sha256(it.toByteArray()) }.sorted()
    }

    fun canUpdate(release: UpdateRelease): Boolean =
        signingHashes(installed()) == listOf(release.signerSha256)

    fun fetchLatest(betaChannel: Boolean = false): UpdateRelease {
        val stable = fetchMetadata("https://github.com/Wojtekadamski/UT61D__connect/releases/latest/download/update.json")
        require(!stable.isBeta) { "Kanał stabilny wskazuje wydanie beta." }
        if (!betaChannel) return stable
        val releases = withHttps("https://api.github.com/repos/Wojtekadamski/UT61D__connect/releases?per_page=30") { connection ->
            JSONArray(connection.inputStream.use { readLimited(it, 1024 * 1024) })
        }
        // Workflow enforces strictly increasing build codes across channels.
        // GitHub lists recent releases first; only published prereleases with our beta tag format qualify.
        val betaTag = (0 until releases.length()).asSequence().map { releases.getJSONObject(it) }
            .filter { it.optBoolean("prerelease") && !it.optBoolean("draft") }
            .map { it.optString("tag_name") }.firstOrNull { UpdateRelease.isBetaTag(it) }
        val beta = betaTag?.let { tag ->
            fetchMetadata("https://github.com/Wojtekadamski/UT61D__connect/releases/download/$tag/update.json").also {
                require(it.tag == tag && it.isBeta) { "Nieprawidłowe metadane beta." }
            }
        }
        return UpdateRelease.choose(stable,beta,true)
    }

    private fun readLimited(input: java.io.InputStream, max: Int): String {
        val bytes = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            require(total <= max) { "Nieprawidłowe metadane aktualizacji." }
            bytes.write(buffer,0,count)
        }
        return bytes.toString("UTF-8")
    }

    private fun fetchMetadata(url: String): UpdateRelease {
        return withHttps(url) { connection ->
            connection.inputStream.use { input -> UpdateRelease.parse(readLimited(input,16_384)) }
        }
    }

    @Suppress("DEPRECATION")
    fun download(release: UpdateRelease, progress: (Int) -> Unit): File {
        require(release.isNewerThan(installedVersionCode)) { "Ta wersja nie jest nowsza." }
        require(canUpdate(release)) { "Podpis wydania różni się od podpisu zainstalowanej aplikacji." }
        val directory = File(context.cacheDir, "updates").apply { mkdirs() }
        val partial = File(directory, "download-partial.apk")
        val verified = File(directory, "UT61D-Connect.apk")
        partial.delete()
        verified.delete()
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            withHttps(release.downloadUrl) { connection ->
                val advertised = connection.contentLengthLong
                if (advertised > 0) require(advertised == release.sizeBytes) { "Nieprawidłowy rozmiar pliku." }
                connection.inputStream.use { input ->
                    partial.outputStream().use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var total = 0L
                        var lastPercent = -1
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            require(total <= release.sizeBytes) { "Plik jest za duży." }
                            digest.update(buffer, 0, n)
                            output.write(buffer, 0, n)
                            val percent = (100 * total / release.sizeBytes).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                progress(percent)
                            }
                        }
                        require(total == release.sizeBytes) { "Niepełny plik APK." }
                    }
                }
            }
            require(hex(digest.digest()) == release.sha256) { "Suma kontrolna APK jest nieprawidłowa." }
            val info = pm.getPackageArchiveInfo(partial.absolutePath, flags)
                ?: throw IOException("Pobrany plik nie jest poprawnym APK.")
            require(info.packageName == context.packageName) { "Inny identyfikator aplikacji." }
            require(PackageInfoCompat.getLongVersionCode(info) == release.versionCode) { "Inny kod wersji APK." }
            require(info.versionName == release.versionName) { "Inna nazwa wersji APK." }
            require(signingHashes(info) == signingHashes(installed())) { "Nieprawidłowy podpis APK." }
            require(partial.renameTo(verified)) { "Nie udało się zapisać aktualizacji." }
            return verified
        } finally {
            partial.delete()
        }
    }

    private fun <T> withHttps(initialUrl: String, request: (HttpsURLConnection) -> T): T {
        var url = URL(initialUrl)
        repeat(6) {
            require(url.protocol == "https") { "Aktualizacja wymaga HTTPS." }
            val connection = url.openConnection() as HttpsURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12_000
            connection.readTimeout = 25_000
            connection.setRequestProperty("User-Agent", "UT61D-Connect")
            try {
                when (val code = connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> return request(connection)
                    301, 302, 303, 307, 308 -> {
                        val destination = connection.getHeaderField("Location")
                            ?: throw IOException("Brak adresu przekierowania.")
                        url = URL(url, destination)
                    }
                    404 -> throw IOException("Nie znaleziono metadanych lub pliku wydania.")
                    else -> throw IOException("GitHub: HTTP " + code)
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("Za dużo przekierowań.")
    }

    companion object {
        fun sha256(bytes: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(bytes))
        private fun hex(bytes: ByteArray): String =
            bytes.joinToString("") { "%02x".format(java.util.Locale.ROOT, it.toInt() and 0xff) }
    }
}
