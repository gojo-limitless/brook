package com.local.brook

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlin.math.abs

/**
 * Floating Obsidian + Emerald dictation bubble that stays on top of any app
 * while leaving the user's normal keyboard completely untouched.
 */
class FloatingBubbleService : Service() {

    companion object {
        private const val TAG = "FloatingBubbleService"
        private const val CHANNEL_ID = "brook_floating_bubble"
        private const val NOTIF_ID = 2027
        const val ACTION_STOP = "com.local.brook.action.STOP_BUBBLE"

        @Volatile
        var isRunning: Boolean = false
            private set

        private val runningListeners = mutableSetOf<(Boolean) -> Unit>()

        fun addRunningListener(listener: (Boolean) -> Unit) {
            synchronized(runningListeners) { runningListeners.add(listener) }
            listener(isRunning)
        }

        fun removeRunningListener(listener: (Boolean) -> Unit) {
            synchronized(runningListeners) { runningListeners.remove(listener) }
        }

        private fun notifyRunning(running: Boolean) {
            isRunning = running
            val snapshot = synchronized(runningListeners) { runningListeners.toList() }
            Handler(Looper.getMainLooper()).post { snapshot.forEach { it(running) } }
        }
    }

    private lateinit var windowManager: WindowManager
    private lateinit var params: WindowManager.LayoutParams
    private var rootView: View? = null

    private lateinit var idleCircle: View
    private lateinit var activePill: LinearLayout
    private lateinit var pillMicIcon: ImageView
    private lateinit var pillWaveform: WaveformView
    private lateinit var pillStatus: TextView
    private lateinit var pillCancel: ImageButton

    private val handler = Handler(Looper.getMainLooper())
    private var collapseRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        BrookVoiceEngine.ensureModelLoaded(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            startForegroundSafely()
            if (rootView == null) {
                createBubbleView()
            }
            notifyRunning(true)
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to start FloatingBubbleService", t)
            handler.post {
                Toast.makeText(
                    applicationContext,
                    "Bubble error: ${t.message ?: t.javaClass.simpleName}",
                    Toast.LENGTH_LONG,
                ).show()
            }
            notifyRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun startForegroundSafely() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Brook Floating Bubble",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps the on-device Brook dictation bubble ready over other apps."
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingBubbleService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Brook Bubble Active")
            .setContentText("Tap the floating mic anywhere to dictate offline")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Hide Bubble", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun createBubbleView() {
        val themedContext = ContextThemeWrapper(this, R.style.Theme_Brook)
        val inflater = LayoutInflater.from(themedContext)
        val view = inflater.inflate(R.layout.floating_bubble, null)
        rootView = view

        idleCircle = view.findViewById(R.id.bubbleIdleCircle)
        activePill = view.findViewById(R.id.bubbleActivePill)
        pillMicIcon = view.findViewById(R.id.pillMicIcon)
        pillWaveform = view.findViewById(R.id.pillWaveform)
        pillStatus = view.findViewById(R.id.pillStatusText)
        pillCancel = view.findViewById(R.id.btnPillCancel)
        pillWaveform.barCount = 5

        val displayMetrics = resources.displayMetrics
        val marginPx = (14 * displayMetrics.density).toInt()

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = displayMetrics.widthPixels - (66 * displayMetrics.density).toInt() - marginPx
            y = (displayMetrics.heightPixels * 0.42f).toInt()
        }

        setupDragAndTap(idleCircle)
        setupDragAndTap(activePill)

        pillCancel.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            BrookVoiceEngine.cancelRecording()
            showIdleBubble()
        }

        windowManager.addView(view, params)
    }

    private fun setupDragAndTap(target: View) {
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var isDragging = false
        val slopPx = (12 * resources.displayMetrics.density).toInt()

        target.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    isDragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > slopPx || abs(dy) > slopPx) {
                        isDragging = true
                    }
                    if (isDragging) {
                        params.x = initialX + dx
                        params.y = initialY + dy
                        safeUpdateLayout()
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        onBubbleTapped()
                    } else {
                        snapToNearestEdge()
                    }
                    true
                }

                else -> false
            }
        }
    }

    private fun snapToNearestEdge() {
        val view = rootView ?: return
        val screenW = resources.displayMetrics.widthPixels
        val marginPx = (12 * resources.displayMetrics.density).toInt()
        val viewW = maxOf(view.width, (58 * resources.displayMetrics.density).toInt())
        val centerX = params.x + viewW / 2
        val targetX = if (centerX < screenW / 2) marginPx else screenW - viewW - marginPx

        ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 210
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                safeUpdateLayout()
            }
            start()
        }
    }

    private fun onBubbleTapped() {
        cancelPendingCollapse()
        if (BrookVoiceEngine.isRecording()) {
            BrookVoiceEngine.stopAndTranscribe()
            return
        }

        // Refresh foreground mic binding before starting AudioRecord
        try {
            startForegroundSafely()
        } catch (_: Throwable) {
        }

        showRecordingPill()
        BrookVoiceEngine.startRecording(
            context = this,
            onLevel = { level ->
                pillWaveform.pushLevel(level)
            },
            onTranscribing = { statusLabel ->
                pillWaveform.visibility = View.GONE
                pillCancel.visibility = View.GONE
                pillMicIcon.setColorFilter(ContextCompat.getColor(this, R.color.sky_blue))
                pillStatus.text = statusLabel
            },
            onFinal = { cleaned ->
                recordWords(cleaned)
                val inserted = BrookAccessibilityService.insertTextAtCursor(this, cleaned)
                if (inserted) {
                    showResultPill("✓ Inserted")
                } else {
                    copyToClipboard(cleaned)
                    showResultPill("✓ Copied")
                }
            },
            onError = { err ->
                showResultPill(err, isError = true)
            },
        )
    }

    private fun showRecordingPill() {
        cancelPendingCollapse()
        idleCircle.visibility = View.GONE
        activePill.visibility = View.VISIBLE
        pillWaveform.visibility = View.VISIBLE
        pillWaveform.reset()
        pillCancel.visibility = View.VISIBLE
        pillMicIcon.setColorFilter(ContextCompat.getColor(this, R.color.recording_red))
        pillStatus.text = "Listening…"
        pillStatus.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        clampInsideScreen()
    }

    private fun showResultPill(message: String, isError: Boolean = false) {
        idleCircle.visibility = View.GONE
        activePill.visibility = View.VISIBLE
        pillWaveform.visibility = View.GONE
        pillCancel.visibility = View.GONE
        pillMicIcon.setColorFilter(
            ContextCompat.getColor(this, if (isError) R.color.recording_red else R.color.sky_blue)
        )
        pillStatus.text = message
        pillStatus.setTextColor(
            ContextCompat.getColor(this, if (isError) R.color.recording_red else R.color.sky_blue)
        )
        clampInsideScreen()

        val r = Runnable { showIdleBubble() }
        collapseRunnable = r
        handler.postDelayed(r, if (isError) 2000 else 1200)
    }

    private fun showIdleBubble() {
        cancelPendingCollapse()
        activePill.visibility = View.GONE
        idleCircle.visibility = View.VISIBLE
        pillWaveform.reset()
        safeUpdateLayout()
        snapToNearestEdge()
    }

    private fun clampInsideScreen() {
        val screenW = resources.displayMetrics.widthPixels
        val marginPx = (12 * resources.displayMetrics.density).toInt()
        val approxPillW = (240 * resources.displayMetrics.density).toInt()
        if (params.x + approxPillW > screenW - marginPx) {
            params.x = maxOf(marginPx, screenW - approxPillW - marginPx)
        }
        safeUpdateLayout()
    }

    private fun cancelPendingCollapse() {
        collapseRunnable?.let { handler.removeCallbacks(it) }
        collapseRunnable = null
    }

    private fun safeUpdateLayout() {
        val view = rootView ?: return
        try {
            windowManager.updateViewLayout(view, params)
        } catch (_: Throwable) {
        }
    }

    private fun copyToClipboard(text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("Brook Dictation", text))
    }

    private fun recordWords(text: String) {
        val added = text.split(Regex("""\s+""")).count { it.isNotBlank() }
        if (added > 0) {
            val prefs = getSharedPreferences("brook_prefs", Context.MODE_PRIVATE)
            val total = prefs.getInt("lifetime_words", 0) + added
            prefs.edit().putInt("lifetime_words", total).apply()
        }
    }

    override fun onDestroy() {
        cancelPendingCollapse()
        BrookVoiceEngine.cancelRecording()
        rootView?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Throwable) {
            }
        }
        rootView = null
        notifyRunning(false)
        super.onDestroy()
    }
}
