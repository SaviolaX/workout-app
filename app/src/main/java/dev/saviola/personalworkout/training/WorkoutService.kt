package dev.saviola.personalworkout.training

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.*
import dev.saviola.personalworkout.MainActivity
import dev.saviola.personalworkout.R
import dev.saviola.personalworkout.WorkoutApplication
import dev.saviola.personalworkout.domain.*
import dev.saviola.personalworkout.exercises.catalog

class WorkoutService : Service() {
    private val training get() = (application as WorkoutApplication).training
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    private val signals by lazy { PhaseSignals(this) }
    private val wakeLock by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PersonalWorkout:timedPhase")
    }
    private val handler = Handler(Looper.getMainLooper())
    private var active: WorkoutEngine? = null
    private var latestStartId = 0
    private val stopAfterCue = Runnable {
        if (active?.state?.finished == true && (training.engine == null || training.engine === active)) {
            stopSelfResult(latestStartId)
        }
    }
    private val tick = object : Runnable {
        override fun run() {
            val session = active ?: return
            if (session !== training.engine || session.state.finished || session.state.paused) return
            training.dispatch(session, session.state.revision, PlayerAction.Tick)
            handler.removeCallbacks(this)
            if (!session.state.finished && !session.state.paused && session.remainingMillis != null) {
                handler.postDelayed(this, minOf(250L, session.remainingMillis!!))
            }
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val session = training.engine
        // A quick finish can be committed before Android delivers the foreground start.
        // Even then the start must be acknowledged before removing the service.
        if (intent?.action == null || (session != null && active !== session && !session.state.finished)) {
            val channelName = workoutContext(this).getString(R.string.workout_channel)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, channelName, NotificationManager.IMPORTANCE_LOW))
            val notice = if (session != null && !session.state.finished && !training.recovering) notification(session)
                else Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.exercise_placeholder)
                    .setContentTitle(channelName).build()
            try {
                if (Build.VERSION.SDK_INT >= 34) startForeground(ID, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                else startForeground(ID, notice)
            } catch (_: SecurityException) {
                training.backgroundUnavailable = true
                stopSelf(startId)
                return START_NOT_STICKY
            } catch (_: IllegalStateException) {
                training.backgroundUnavailable = true
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
        if (session == null || session.state.finished || training.recovering) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (active !== session) {
            handler.removeCallbacks(stopAfterCue)
            active = session
            training.serviceAttached = true
            training.backgroundUnavailable = false
            training.phaseChanged = { effects -> if (session === training.engine) refresh(session, effects) }
            refresh(session, if (session.state.revision == 0L) listOf(PlayerEffect.Cue(session.state.phase)) else emptyList())
        }
        val command = intent?.data
        if (command?.host == training.sessionId) {
            val revision = command?.lastPathSegment?.toLongOrNull()
            val action = when (intent?.action) {
                "pause" -> PlayerAction.Pause
                "resume" -> PlayerAction.Resume
                "skip" -> PlayerAction.Skip
                else -> null
            }
            if (action != null && revision != null) training.dispatch(session, revision, action)
        }
        return START_NOT_STICKY
    }

    private fun refresh(session: WorkoutEngine, effects: List<PlayerEffect>) {
        handler.removeCallbacks(tick)
        if (wakeLock.isHeld) wakeLock.release()
        if (effects.any { it is PlayerEffect.Cue || it == PlayerEffect.Finished(SessionStatus.Completed) }) signals.play(training.cues)
        if (session.state.finished) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            handler.postDelayed(stopAfterCue, 200)
            return
        }
        manager.notify(ID, notification(session))
        val remaining = session.remainingMillis
        if (!session.state.paused && remaining != null) {
            wakeLock.acquire(remaining + 2000L)
            handler.post(tick)
        }
    }

    private fun notification(session: WorkoutEngine): Notification {
        val context = workoutContext(this)
        val state = session.state
        val entry = session.plan.sets[state.index].entry
        val phase = when {
            state.paused -> R.string.player_paused
            state.phase == Phase.Preparation -> R.string.player_prepare
            state.phase == Phase.Rest -> R.string.player_rest
            state.phase == Phase.TimedWork -> R.string.timed
            else -> R.string.reps
        }
        fun action(key: String, label: Int): Notification.Action {
            val intent = Intent(this, WorkoutService::class.java).setAction(key)
                .setData(Uri.parse("workout://${training.sessionId}/${state.revision}"))
            val pending = PendingIntent.getService(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            return Notification.Action.Builder(null, context.getString(label), pending).build()
        }
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val exercise = catalog.find { it.id == entry.exerciseId }?.let { context.getString(it.name) } ?: training.fallbackName(entry.exerciseId)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.exercise_placeholder).setContentTitle(session.plan.program.name)
            .setContentText(context.getString(R.string.workout_notice, context.getString(phase), exercise))
            .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true).setOngoing(true)
            .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
            .addAction(if (state.paused) action("resume", R.string.player_resume) else action("pause", R.string.player_pause))
            .apply { if (!state.paused) addAction(action("skip", R.string.player_skip)) }
            .build()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (wakeLock.isHeld) wakeLock.release()
        signals.close()
        training.phaseChanged = null
        training.serviceAttached = false
        if (active === training.engine && active?.state?.finished == false) training.backgroundUnavailable = true
        super.onDestroy()
    }

    private companion object {
        const val CHANNEL = WORKOUT_CHANNEL
        const val ID = 1
    }
}

internal const val WORKOUT_CHANNEL = "active_workout"
