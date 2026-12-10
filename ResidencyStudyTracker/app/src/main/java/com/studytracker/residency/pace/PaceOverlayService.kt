package com.studytracker.residency.pace

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import com.studytracker.residency.MainActivity
import com.studytracker.residency.R
import com.studytracker.residency.domain.DeckSnapshot
import com.studytracker.residency.domain.NudgePolicy
import com.studytracker.residency.domain.PaceTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Foreground service that owns the floating pace monitor. It polls AnkiDroid about once a second
 * while the screen is on, and only while the monitor is running.
 */
class PaceOverlayService : Service() {
    companion object {
        const val ACTION_STOP = "com.studytracker.residency.pace.STOP"
        private const val CHANNEL_ID = "pace_monitor"
        private const val NOTIFICATION_ID = 4711
        private val _running = MutableStateFlow(false)
        val running: StateFlow<Boolean> = _running

        fun start(context: Context) {
            context.startForegroundService(Intent(context, PaceOverlayService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, PaceOverlayService::class.java))
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pollJob: Job? = null
    private var tickJob: Job? = null
    private var windowManager: WindowManager? = null
    private var view: PaceOverlayView? = null
    private var params: WindowManager.LayoutParams? = null
    private lateinit var reader: AnkiPaceReader
    private lateinit var tracker: PaceTracker
    private lateinit var nudges: NudgePolicy
    private var lastSnapshot: DeckSnapshot? = null
    private var screenOn = true
    private var finishBuzzed = false
    private val wake = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var burstUntil = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val now = SystemClock.elapsedRealtime()
            if (intent.action == Intent.ACTION_SCREEN_OFF) { screenOn = false; tracker.breakNow(now) }
            else if (intent.action == Intent.ACTION_SCREEN_ON) { screenOn = true; tracker.resumeFromBreak(now) }
        }
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == PaceSettings.KEY_GENTLE) nudges = NudgePolicy(PaceSettings.gentle(this))
        if (key == PaceSettings.KEY_SCALE) {
            val v = view ?: return@OnSharedPreferenceChangeListener
            val s = PaceSettings.scale(this)
            if (kotlin.math.abs(s - v.scaleFactor) > 0.01f) v.setScaleExternally(s)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        if (_running.value) return START_NOT_STICKY
        goForeground()
        if (!Settings.canDrawOverlays(this) || !AnkiPaceReader.hasPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        _running.value = true
        reader = AnkiPaceReader(this)
        tracker = PaceTracker(PaceSettings.config(this))
        nudges = NudgePolicy(PaceSettings.gentle(this))
        showOverlay()
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF)
        })
        PaceSettings.prefs(this).registerOnSharedPreferenceChangeListener(prefListener)
        startLoops()
        // Not sticky: the overlay is something you start on purpose, never revive by itself.
        return START_NOT_STICKY
    }

    private fun goForeground() {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, PaceOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Anki pace monitor is running")
            .setContentText("Drag, pinch or tap the floating timer. Tap Stop to close it.")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Stop", stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Pace monitor", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun showOverlay() {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm
        val prefs = PaceSettings.prefs(this)
        val v = PaceOverlayView(this, PaceSettings.scale(this), prefs.getBoolean(PaceSettings.KEY_COLLAPSED, false), PaceSettings.batchMode(this))
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = prefs.getInt(PaceSettings.KEY_X, 24)
            y = prefs.getInt(PaceSettings.KEY_Y, 220)
        }
        v.onMoved = { dx, dy ->
            lp.x += dx; lp.y += dy
            runCatching { wm.updateViewLayout(v, lp) }
        }
        v.onMoveEnd = {
            clampToScreen(v, lp)
            prefs.edit().putInt(PaceSettings.KEY_X, lp.x).putInt(PaceSettings.KEY_Y, lp.y).apply()
            runCatching { wm.updateViewLayout(v, lp) }
        }
        v.onScaleChanged = { s ->
            prefs.edit().putFloat(PaceSettings.KEY_SCALE, s).apply()
            v.post { clampToScreen(v, lp); runCatching { wm.updateViewLayout(v, lp) } }
        }
        v.onTap = {
            val st = tracker.state()
            if (st.blockFinished) {
                tracker.start(SystemClock.elapsedRealtime(), lastSnapshot)
                finishBuzzed = false
            } else {
                v.collapsed = !v.collapsed
                prefs.edit().putBoolean(PaceSettings.KEY_COLLAPSED, v.collapsed).apply()
                v.post { clampToScreen(v, lp); runCatching { wm.updateViewLayout(v, lp) } }
            }
        }
        v.onLongPress = {
            tracker.setManualPause(SystemClock.elapsedRealtime(), !tracker.isManuallyPaused())
            vibrate(30)
        }
        wm.addView(v, lp)
        view = v
        params = lp
    }

    private fun clampToScreen(v: PaceOverlayView, lp: WindowManager.LayoutParams) {
        val dm = resources.displayMetrics
        lp.x = lp.x.coerceIn(0, (dm.widthPixels - v.width).coerceAtLeast(0))
        lp.y = lp.y.coerceIn(0, (dm.heightPixels - v.height).coerceAtLeast(0))
    }

    private fun startLoops() {
        val now = SystemClock.elapsedRealtime()
        tracker.start(now, null)
        pollJob = scope.launch {
            var failures = 0
            while (isActive) {
                if (!screenOn) { delay(1000); continue }
                val t0 = SystemClock.elapsedRealtime()
                val reading = withContext(Dispatchers.IO) { reader.read() }
                if (reading == null) {
                    failures++
                    if (failures >= 3) view?.showError(
                        if (AnkiPaceReader.selectedDeckCount(this@PaceOverlayService) == 0) "Choose decks in the Anki tab"
                        else "Can't read AnkiDroid"
                    )
                } else {
                    failures = 0
                    view?.showError(null)
                    val snap = reading.snapshot
                    if (snap != null) {
                        if (snap.totalReps != lastSnapshot?.totalReps) burstUntil = 0L // the answer showed up
                        reading.addedBaseline?.let { tracker.addBaseline(it) }
                        tracker.onSnapshot(SystemClock.elapsedRealtime(), snap)
                        lastSnapshot = snap
                    }
                }
                // About two reads per second; back off if AnkiDroid answers slowly (big collections).
                val took = SystemClock.elapsedRealtime() - t0
                val after = SystemClock.elapsedRealtime()
                val wait = when {
                    // Right after a tap: read again and again until the answer shows up in AnkiDroid.
                    after < burstUntil -> 40L
                    // The taps are reported instantly, so the background reads can be calmer.
                    AnswerSignals.connected.value -> maxOf(800L, took * 2)
                    else -> maxOf(500L, took * 2)
                }
                withTimeoutOrNull(wait) { wake.receive() }
            }
        }
        scope.launch {
            AnswerSignals.events.collect { at ->
                tracker.onAnswerSignal(at)
                view?.render(tracker.state()) // show the reset right now, not at the next 250 ms tick
                burstUntil = SystemClock.elapsedRealtime() + 2_000
                wake.trySend(Unit)
            }
        }
        tickJob = scope.launch {
            while (isActive) {
                val n = SystemClock.elapsedRealtime()
                tracker.advance(n)
                val s = tracker.state()
                view?.render(s)
                if (nudges.shouldNudge(n, s)) vibrate(40)
                if (s.blockFinished && !finishBuzzed) {
                    finishBuzzed = true
                    if (PaceSettings.gentle(this@PaceOverlayService)) vibrate(40, 2)
                }
                delay(250)
            }
        }
    }

    private fun vibrate(ms: Long, times: Int = 1) {
        val vib: Vibrator? = if (Build.VERSION.SDK_INT >= 31)
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        else @Suppress("DEPRECATION") getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        if (vib == null || !vib.hasVibrator()) return
        val effect = if (times == 1) VibrationEffect.createOneShot(ms, 90)
        else VibrationEffect.createWaveform(longArrayOf(0, ms, 120, ms), -1)
        vib.vibrate(effect)
    }

    override fun onDestroy() {
        pollJob?.cancel()
        tickJob?.cancel()
        scope.cancel()
        runCatching { PaceSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(prefListener) }
        runCatching { unregisterReceiver(screenReceiver) }
        view?.let { v -> runCatching { windowManager?.removeView(v) } }
        view = null
        _running.value = false
        AnkiPaceReader.clearStatus()
        super.onDestroy()
    }
}
