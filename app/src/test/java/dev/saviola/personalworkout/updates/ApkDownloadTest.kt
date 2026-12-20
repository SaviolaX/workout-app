package dev.saviola.personalworkout.updates

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.URL
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkDownloadTest {
    @get:Rule val temp = TemporaryFolder()
    private val bytes = "abc".toByteArray()
    private val release = Release("1.0.0", 2, "", "https://github.com/test/app/releases/download/v1.0.0/workout.apk",
        3, "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
    private val local = ApkIdentity("test.app", 1, setOf("installed signer"))
    private val candidate = local.copy(code = 2)
    private fun downloader(
        apk: ApkIdentity? = candidate,
        body: (String, (InputStream, Long) -> Unit) -> Unit = { _, consume -> consume(bytes.inputStream(), -1) },
    ) = ApkDownload(temp.root, { local }, { apk }, body)

    @Test fun retriesReplaceStaleFilesOnlyWithVerifiedBytes() = runBlocking {
        File(temp.root, "pending.apk").writeText("interrupted")
        val file = downloader().download(release)
        assertArrayEquals(bytes, file.readBytes())
        for (apk in listOf(null, candidate.copy(name = "other"), local, candidate.copy(code = 3),
            candidate.copy(signers = emptySet()), candidate.copy(signers = setOf("different")))) {
            assertThrows(InvalidMetadata::class.java) { runBlocking { downloader(apk).download(release) } }
            assertTrue(temp.root.list()!!.isEmpty())
        }
    }

    @Test fun rejectsCorruptionSizeViolationsAndInterruptedTransfer() {
        val bodies = listOf<Pair<ByteArray, Long>>(
            bytes to 9L, bytes.copyOf(2) to -1L, bytes.copyOf(4) to -1L, "abd".toByteArray() to 3L)
        for ((data, header) in bodies) {
            val download = downloader { _, consume -> consume(data.inputStream(), header) }
            assertThrows(InvalidMetadata::class.java) { runBlocking { download.download(release) } }
            assertTrue(temp.root.list()!!.isEmpty())
        }
        val offline = downloader { _, consume ->
            consume(bytes.inputStream(), 3)
            throw IOException("interrupted")
        }
        assertThrows(IOException::class.java) { runBlocking { offline.download(release) } }
        for (bad in listOf(release.copy(code = 1), release.copy(size = MAX_APK_BYTES + 1))) {
            assertThrows(InvalidMetadata::class.java) { runBlocking { offline.download(bad) } }
        }
        assertTrue(temp.root.list()!!.isEmpty())
    }

    @Test fun cancellationRemovesPartialFile() = runBlocking {
        val task = launch(start = CoroutineStart.UNDISPATCHED) {
            downloader().download(release) { cancel() }
        }
        task.join()
        assertTrue(task.isCancelled)
        assertTrue(temp.root.list()!!.isEmpty())
    }

    @Test fun redirectRequiresExactHttpsAssetOrigin() {
        val host = "release-assets.githubusercontent.com"
        for (url in listOf("http://$host/a", "https://$host.example/a", "https://user@$host/a",
            "https://$host:444/a")) assertFalse(trustedUrl(URL(url), setOf(host)))
        assertTrue(trustedUrl(URL("https://$host/a?signature=example"), setOf(host)))
    }
}
