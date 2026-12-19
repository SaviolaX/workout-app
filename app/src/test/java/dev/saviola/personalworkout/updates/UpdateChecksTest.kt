package dev.saviola.personalworkout.updates

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class UpdateChecksTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val digest = "ab".repeat(32)
    private val base = "https://github.com/test/app/releases/download/v1.0.0"
    private val listing = """{"tag_name":"v1.0.0","body":"Release notes","draft":false,"prerelease":false,
        "assets":[{"name":"release.json","browser_download_url":"$base/release.json"},
        {"name":"workout.apk","browser_download_url":"$base/workout.apk","size":42,"digest":"sha256:$digest"}]}"""
    private val manifest = """{"versionName":"1.0.0","versionCode":3,"apk":"workout.apk","size":42,"sha256":"$digest"}"""

    private fun source(json: String = listing, metadata: String = manifest) = ReleaseSource("test/app") {
        when (it) {
            "https://api.github.com/repos/test/app/releases/latest" -> json
            "$base/release.json" -> metadata
            else -> error("Unexpected request: $it")
        }
    }

    @Test fun stableMetadataAndInvalidResponses() {
        assertEquals(3, source().latest()!!.code)
        assertNull(source(listing.replace("\"draft\":false", "\"draft\":true")).latest())
        assertNull(source(listing.replace("\"prerelease\":false", "\"prerelease\":true")).latest())
        for (bad in listOf("{}", listing.replace(base, "http://untrusted.example"), listing.replace("v1.0.0", "v01.0.0"))) {
            assertThrows(InvalidMetadata::class.java) { source(bad).latest() }
        }
        for (bad in listOf("not json", manifest.replace("42", "43"), manifest.replace(digest, "01".repeat(32)))) {
            assertThrows(InvalidMetadata::class.java) { source(metadata = bad).latest() }
        }
    }

    @Test fun automaticIntervalDisableAndManualChecksSurviveRestart() = runBlocking {
        var time = 10_000L
        var calls = 0
        fun checks(code: Int) = UpdateChecks(context, code, { calls++; source().latest() }, { time })
        val first = checks(2)
        first.check(false)
        assertEquals(CheckStatus.Available, first.state.value.status)
        first.configure(true, 7)
        time += 86_400_000
        val restarted = checks(3)
        restarted.check(false)
        assertEquals(1, calls)
        assertEquals(7, restarted.state.value.days)
        time += 6 * 86_400_000
        restarted.check(false)
        assertEquals(CheckStatus.Current, restarted.state.value.status)
        restarted.configure(false, 1)
        time += 86_400_000
        checks(4).check(false)
        assertEquals(2, calls)
        checks(4).check(true)
        assertEquals(3, calls)
    }

    @Test fun errorsAndServerBackoffDoNotBlockOfflineNavigationOrManualRetry() = runBlocking {
        var time = 1000L
        var calls = 0
        val checks = UpdateChecks(context, 2, {
            when (++calls) {
                1 -> throw RateLimited(releaseRetryTime(time, "120", null))
                2 -> throw IOException("offline")
                3 -> throw InvalidMetadata()
                else -> null
            }
        }, { time })
        checks.check(true)
        assertEquals(CheckStatus.Limited, checks.state.value.status)
        checks.check(true)
        assertEquals(1, calls)
        time += 120_000
        checks.check(true)
        assertEquals(CheckStatus.NetworkError, checks.state.value.status)
        checks.check(true)
        assertEquals(CheckStatus.Invalid, checks.state.value.status)
        checks.check(true)
        assertEquals(CheckStatus.Current, checks.state.value.status)
        assertEquals(180_000L, releaseRetryTime(time, null, "180"))
    }
}
