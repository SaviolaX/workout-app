package dev.saviola.personalworkout.updates

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class ApkIdentity(val name: String, val code: Long, val signers: Set<String>)

@Suppress("DEPRECATION")
private fun PackageInfo.identity(): ApkIdentity {
    val current = if (Build.VERSION.SDK_INT >= 28) signingInfo?.apkContentsSigners else signatures
    val code = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
    return ApkIdentity(packageName, code, current.orEmpty().map { it.toCharsString() }.toSet())
}

internal class ApkDownload(
    private val directory: File,
    private val installed: () -> ApkIdentity,
    private val inspect: (File) -> ApkIdentity?,
    private val read: (String, (InputStream, Long) -> Unit) -> Unit = ::readReleaseBody,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lock = Mutex()

    @Suppress("DEPRECATION")
    companion object {
        fun forApp(context: Context): ApkDownload {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES
                else PackageManager.GET_SIGNATURES
            return ApkDownload(File(context.cacheDir, "updates"),
                { pm.getPackageInfo(context.packageName, flags).identity() },
                { pm.getPackageArchiveInfo(it.path, flags)?.identity() })
        }
    }

    suspend fun download(release: Release, progress: (Long) -> Unit = {}): File = withContext(dispatcher) {
        lock.withLock {
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Update cache unavailable")
            val partial = File(directory, "pending.apk")
            if (!release.sha256.matches(Regex("[0-9a-f]{64}"))) throw InvalidMetadata()
            val ready = File(directory, "${release.sha256}.apk")
            directory.listFiles()?.filter { it != partial }?.forEach { Files.deleteIfExists(it.toPath()) }
            val job = currentCoroutineContext()
            try {
                val local = installed()
                if (release.size !in 1..MAX_APK_BYTES || release.code <= local.code) throw InvalidMetadata()
                val digest = MessageDigest.getInstance("SHA-256")
                var total = 0L
                read(release.apkUrl) { stream, length ->
                    if (length >= 0 && length != release.size) throw InvalidMetadata()
                    partial.outputStream().buffered().use { out ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            job.ensureActive()
                            val count = stream.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > release.size) throw InvalidMetadata()
                            out.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            progress(total)
                        }
                    }
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                if (total != release.size || hash != release.sha256) throw InvalidMetadata()
                job.ensureActive()
                val apk = inspect(partial) ?: throw InvalidMetadata()
                if (apk.name != local.name || apk.code != release.code.toLong() ||
                    apk.signers.isEmpty() || apk.signers != local.signers) throw InvalidMetadata()
                job.ensureActive()
                Files.move(partial.toPath(), ready.toPath(), StandardCopyOption.ATOMIC_MOVE)
                ready
            } finally {
                Files.deleteIfExists(partial.toPath())
            }
        }
    }
}
