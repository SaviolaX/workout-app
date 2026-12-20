package dev.saviola.personalworkout.updates

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject
import org.json.JSONException

internal data class Release(
    val version: String, val code: Int, val notes: String, val apkUrl: String,
    val size: Long, val sha256: String,
)

internal class InvalidMetadata : IOException()
internal const val MAX_APK_BYTES = 200L * 1024 * 1024
internal class RateLimited(val untilMillis: Long) : IOException()
private class NotFound : IOException()
private val stableVersion = Regex("(0|[1-9][0-9]*)(\\.(0|[1-9][0-9]*)){2}")

internal class ReleaseSource(
    repository: String = "SaviolaX/workout-app",
    private val read: (String) -> String = ::readReleaseJson,
) {
    init { require(repository.matches(Regex("[\\w.-]+/[\\w.-]+"))) }
    private val api = "https://api.github.com/repos/$repository/releases/latest"
    private val downloads = "https://github.com/$repository/releases/download"

    fun latest(): Release? {
        try {
            val text = try { read(api) } catch (_: NotFound) { return null }
            val release = JSONObject(text)
            if (release.getBoolean("draft") || release.getBoolean("prerelease")) return null
            val tag = release.getString("tag_name")
            val version = tag.removePrefix("v")
            if (tag == version || !stableVersion.matches(version)) throw InvalidMetadata()
            val base = "$downloads/$tag"
            val assets = release.getJSONArray("assets")
            fun asset(name: String): JSONObject {
                val found = (0 until assets.length()).map(assets::getJSONObject)
                    .singleOrNull { it.getString("name") == name } ?: throw InvalidMetadata()
                if (found.getString("browser_download_url") != "$base/$name") throw InvalidMetadata()
                return found
            }
            val manifestUrl = asset("release.json").getString("browser_download_url")
            val apk = asset("workout.apk")
            val meta = JSONObject(read(manifestUrl))
            val code = meta.get("versionCode").toString().toIntOrNull() ?: throw InvalidMetadata()
            val size = meta.get("size").toString().toLongOrNull() ?: throw InvalidMetadata()
            val digest = meta.getString("sha256")
            if (meta.getString("versionName") != version || meta.getString("apk") != "workout.apk" ||
                code !in 1..2_100_000_000 || size !in 1..MAX_APK_BYTES ||
                apk.getLong("size") != size || !digest.matches(Regex("[0-9a-f]{64}")) ||
                (apk.has("digest") && apk.getString("digest") != "sha256:$digest")
            ) throw InvalidMetadata()
            return Release(version, code, release.optString("body"), "$base/workout.apk", size, digest)
        } catch (_: JSONException) {
            throw InvalidMetadata()
        }
    }
}

internal fun releaseRetryTime(now: Long, retryAfter: String?, reset: String?): Long {
    val delay = retryAfter?.toLongOrNull()?.coerceIn(1, 86400)
    val resetSeconds = reset?.toLongOrNull()
    return when {
        delay != null -> now + delay * 1000
        resetSeconds != null -> resetSeconds.coerceIn(now / 1000 + 1, now / 1000 + 86400) * 1000
        else -> now + 60_000
    }
}

private fun readReleaseJson(address: String): String = readReleaseBody(address) { stream, _ ->
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = stream.read(buffer)
        if (count < 0) break
        if (bytes.size() + count > 256 * 1024) throw InvalidMetadata()
        bytes.write(buffer, 0, count)
    }
    bytes.toString("UTF-8")
}

internal fun trustedUrl(url: URL, hosts: Set<String>): Boolean =
    url.protocol == "https" && url.host in hosts && url.userInfo == null && url.port in listOf(-1, 443)

internal fun <T> readReleaseBody(address: String, consume: (InputStream, Long) -> T): T {
    var url = URL(address)
    if (!trustedUrl(url, setOf("api.github.com", "github.com"))) throw InvalidMetadata()
    repeat(4) {
        val connection = url.openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("User-Agent", "PersonalWorkout-Updater")
            connection.setRequestProperty("Accept-Encoding", "identity")
            val status = connection.responseCode
            when {
                status == 404 -> throw NotFound()
                status == 429 || status == 403 && (connection.getHeaderField("X-RateLimit-Remaining") == "0" ||
                    connection.getHeaderField("Retry-After") != null) ->
                    throw RateLimited(releaseRetryTime(System.currentTimeMillis(),
                        connection.getHeaderField("Retry-After"), connection.getHeaderField("X-RateLimit-Reset")))
                status in listOf(301, 302, 303, 307, 308) -> {
                    val next = URL(url, connection.getHeaderField("Location") ?: throw InvalidMetadata())
                    if (!trustedUrl(next, setOf("release-assets.githubusercontent.com"))) throw InvalidMetadata()
                    url = next
                }
                status == 200 -> return connection.inputStream.use { stream ->
                    consume(stream, connection.contentLengthLong)
                }
                else -> throw IOException("HTTP $status")
            }
        } finally {
            connection.disconnect()
        }
    }
    throw InvalidMetadata()
}
