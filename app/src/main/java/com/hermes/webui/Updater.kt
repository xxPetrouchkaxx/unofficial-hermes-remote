package com.hermes.webui

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import org.json.JSONException
import org.json.JSONObject

/**
 * Self-update from GitHub Releases. The release must carry `hermes-remote-<version>.apk` and
 * `hermes-remote-<version>.apk.sha256`; the download is checked against that hash, and Android
 * itself refuses an update that is not signed with the installed app's key.
 */
object Updater {
    const val DEFAULT_API_URL = "https://api.github.com/repos/xxPetrouchkaxx/unofficial-hermes-remote/releases/latest"
    /** The owner is not pinned: GitHub accounts get renamed, and the release info itself comes from this repository's API. */
    private val TRUSTED_PATH = Regex("^/[^/]+/unofficial-hermes-remote/releases/download/")
    private const val MAX_JSON_BYTES = 1_000_000
    private const val MAX_APK_BYTES = 100L * 1024 * 1024

    data class Release(val version: String, val apkUrl: String, val shaUrl: String)

    /** The download did not match its published checksum (or was not the right app). */
    class VerifyException(message: String) : Exception(message)

    /** `2.4.2` / `v2.4.2` -> [2, 4, 2]; anything else (pre-release suffixes, text) -> null. */
    fun versionParts(version: String): List<Int>? {
        val parts = version.trim().removePrefix("v").removePrefix("V").split('.')
        if (parts.isEmpty() || parts.size > 4) return null
        return parts.map { p -> if (p.isNotEmpty() && p.length <= 6 && p.all { it in '0'..'9' }) p.toInt() else return null }
    }

    fun isNewer(latest: String, current: String): Boolean {
        val a = versionParts(latest) ?: return false
        val b = versionParts(current) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun parseSha256(text: String): String? =
        Regex("(?<![0-9a-fA-F])[0-9a-fA-F]{64}(?![0-9a-fA-F])").find(text)?.value?.lowercase()

    /** Only the project's own release downloads are accepted when [restrictHosts] (always, in release builds). */
    fun isTrustedAssetUrl(url: String): Boolean = try {
        val u = URL(url)
        u.protocol == "https" && u.host == "github.com" && TRUSTED_PATH.containsMatchIn(u.path)
    } catch (e: Exception) {
        false
    }

    fun parseRelease(json: String, restrictHosts: Boolean = true): Release? {
        val o = try { JSONObject(json) } catch (e: JSONException) { return null }
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val version = o.optString("tag_name").removePrefix("v")
        if (versionParts(version) == null) return null
        val assets = o.optJSONArray("assets") ?: return null
        var apk: String? = null
        var sha: String? = null
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val url = a.optString("browser_download_url")
            when (a.optString("name")) {
                "hermes-remote-$version.apk" -> apk = url
                "hermes-remote-$version.apk.sha256" -> sha = url
            }
        }
        if (apk.isNullOrEmpty() || sha.isNullOrEmpty()) return null
        if (restrictHosts && !(isTrustedAssetUrl(apk) && isTrustedAssetUrl(sha))) return null
        return Release(version, apk, sha)
    }

    private fun open(url: String, userAgent: String, restrictHosts: Boolean): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", userAgent)
        c.setRequestProperty("Accept", "application/vnd.github+json, application/octet-stream")
        c.connect()
        if (c.responseCode != 200) { c.disconnect(); throw java.io.IOException("HTTP ${c.responseCode}") }
        // GitHub redirects release downloads to its CDN; never end up on plain http.
        if (restrictHosts && c.url.protocol != "https") { c.disconnect(); throw java.io.IOException("not https") }
        return c
    }

    private fun readText(url: String, userAgent: String, restrictHosts: Boolean, limit: Int): String {
        val c = open(url, userAgent, restrictHosts)
        try {
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8192)
            c.inputStream.use { s ->
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > limit) throw java.io.IOException("too large")
                }
            }
            return out.toString("UTF-8")
        } finally {
            c.disconnect()
        }
    }

    /** The newest published release, or null when it has no usable APK. Throws IOException when GitHub is unreachable. */
    fun fetchLatest(apiUrl: String, userAgent: String, restrictHosts: Boolean): Release? =
        parseRelease(readText(apiUrl, userAgent, restrictHosts, MAX_JSON_BYTES), restrictHosts)

    /** Downloads into [dir] (emptied first) and returns the verified APK. */
    fun download(release: Release, dir: File, userAgent: String, restrictHosts: Boolean,
                 isCancelled: () -> Boolean = { false }, onProgress: (Int) -> Unit = {}): File {
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val expected = parseSha256(readText(release.shaUrl, userAgent, restrictHosts, 4096))
            ?: throw VerifyException("no checksum")
        val part = File(dir, "hermes-remote-${release.version}.apk.part")
        val digest = MessageDigest.getInstance("SHA-256")
        val c = open(release.apkUrl, userAgent, restrictHosts)
        try {
            // Whatever goes wrong half way, no partial file may stay behind (deleted once the streams are closed).
            try {
                val total = c.contentLengthLong
                var done = 0L
                var shown = -1
                c.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            if (isCancelled()) throw java.io.IOException("cancelled")
                            val n = input.read(buf)
                            if (n < 0) break
                            digest.update(buf, 0, n)
                            out.write(buf, 0, n)
                            done += n
                            if (done > MAX_APK_BYTES) throw java.io.IOException("too large")
                            if (total > 0) {
                                val pct = (done * 100 / total).toInt()
                                if (pct != shown) { shown = pct; onProgress(pct) }
                            }
                        }
                    }
                }
            } catch (e: Throwable) {
                part.delete()
                throw e
            }
        } finally {
            c.disconnect()
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (actual != expected) { part.delete(); throw VerifyException("checksum mismatch") }
        val apk = File(dir, "hermes-remote-${release.version}.apk")
        if (!part.renameTo(apk)) throw java.io.IOException("rename failed")
        return apk
    }
}
