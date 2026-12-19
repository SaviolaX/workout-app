package dev.saviola.personalworkout.updates

import android.content.Context
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

internal enum class CheckStatus { Idle, Checking, Current, Available, NetworkError, Invalid, Limited }
internal data class CheckState(
    val automatic: Boolean = true, val days: Int = 1,
    val status: CheckStatus = CheckStatus.Idle, val release: Release? = null,
)

internal class UpdateChecks(
    context: Context,
    private val installedCode: Int,
    private val latest: () -> Release? = ReleaseSource()::latest,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val preferences by lazy { context.getSharedPreferences("update_checks", Context.MODE_PRIVATE) }
    private val running = Mutex()
    private val mutable = MutableStateFlow(CheckState())
    val state = mutable.asStateFlow()

    suspend fun configure(automatic: Boolean, days: Int) = withContext(Dispatchers.IO) {
        require(days == 1 || days == 7)
        preferences.edit().putBoolean("automatic", automatic).putInt("days", days).apply()
        mutable.updateSettings(automatic, days)
    }

    suspend fun check(manual: Boolean) = withContext(Dispatchers.IO) {
        if (!running.tryLock()) return@withContext
        try {
            val automatic = preferences.getBoolean("automatic", true)
            val days = preferences.getInt("days", 1)
            mutable.updateSettings(automatic, days)
            val time = now()
            val last = preferences.getLong("attempt", -1)
            if (!manual && (!automatic || last >= 0 && time - last in 0 until days * 86_400_000L)) return@withContext
            if (preferences.getLong("retry", 0) > time) {
                result(CheckStatus.Limited)
                return@withContext
            }
            preferences.edit().putLong("attempt", time).apply()
            result(CheckStatus.Checking)
            val release = latest()
            result(if (release != null && release.code > installedCode) CheckStatus.Available else CheckStatus.Current, release)
        } catch (limited: RateLimited) {
            preferences.edit().putLong("retry", limited.untilMillis).apply()
            result(CheckStatus.Limited)
        } catch (_: InvalidMetadata) {
            result(CheckStatus.Invalid)
        } catch (_: IOException) {
            result(CheckStatus.NetworkError)
        } finally {
            running.unlock()
        }
    }

    private fun result(status: CheckStatus, release: Release? = null) {
        mutable.update { it.copy(status = status, release = release) }
    }
    private fun MutableStateFlow<CheckState>.updateSettings(automatic: Boolean, days: Int) =
        update { it.copy(automatic = automatic, days = days) }
}
