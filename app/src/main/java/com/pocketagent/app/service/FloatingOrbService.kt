package com.pocketagent.app.service

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.pocketagent.app.MainActivity
import com.pocketagent.app.PocketAgentApp
import com.pocketagent.app.R
import com.pocketagent.app.data.OrbState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingOrbService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var windowManager: WindowManager? = null
    private var rootContainer: LinearLayout? = null
    private var orbView: FrameLayout? = null
    private var quickPanel: LinearLayout? = null
    private var statusLabel: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var speechRecognizer: SpeechRecognizer? = null
    private var isMuted: Boolean = false
    private var isOverlayVisible: Boolean = false
    private var isExpanded: Boolean = false
    private var pulseAnimator: ValueAnimator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopLiveCall()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_MUTE -> {
                setMuted(!isMuted)
            }

            ACTION_SHOW_OVERLAY -> {
                if (_isRunning.value) {
                    showOverlayIfPermitted()
                }
            }

            ACTION_HIDE_OVERLAY -> {
                hideOverlay()
            }

            ACTION_START, null -> {
                startLiveForeground()
            }
        }
        return START_STICKY
    }

    private fun startLiveForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        _isRunning.value = true
        _orbState.value = if (isMuted) OrbState.MUTED else OrbState.LISTENING
        initSpeechRecognizer()
        startListeningIfActive()
    }

    private fun stopLiveCall() {
        _isRunning.value = false
        _orbState.value = OrbState.IDLE
        destroySpeechRecognizer()
        hideOverlay()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun setMuted(muted: Boolean) {
        isMuted = muted
        _isMutedFlow.value = muted
        if (muted) {
            _orbState.value = OrbState.MUTED
            runCatching { speechRecognizer?.cancel() }
            statusLabel?.text = "Muted"
        } else {
            _orbState.value = OrbState.LISTENING
            statusLabel?.text = "Listening..."
            startListeningIfActive()
        }
        updateNotification()
    }

    private fun initSpeechRecognizer() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        destroySpeechRecognizer()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    if (!isMuted && _isRunning.value) {
                        _orbState.value = OrbState.LISTENING
                        statusLabel?.text = "Listening..."
                    }
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    if (!isMuted && _isRunning.value) {
                        _orbState.value = OrbState.THINKING
                    }
                }

                override fun onError(error: Int) {
                    if (_isRunning.value && !isMuted) {
                        mainHandler.postDelayed({ startListeningIfActive() }, 450L)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val transcript = matches?.firstOrNull()?.trim()
                    if (!transcript.isNullOrEmpty()) {
                        handleTranscript(transcript)
                    } else {
                        scheduleRestartListening()
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
        }
    }

    private fun handleTranscript(transcript: String) {
        _orbState.value = OrbState.THINKING
        statusLabel?.text = "Thinking..."
        _lastTranscript.value = transcript

        val app = application as? PocketAgentApp
        serviceScope.launch {
            val result = app?.engineManager?.processInput(transcript)
            statusLabel?.text = result?.actionSummary ?: "Ready"
            _orbState.value = if (isMuted) OrbState.MUTED else OrbState.LISTENING
            scheduleRestartListening()
        }
    }

    private fun scheduleRestartListening() {
        mainHandler.postDelayed({ startListeningIfActive() }, 350L)
    }

    private fun startListeningIfActive() {
        if (!_isRunning.value || isMuted) return
        val recognizer = speechRecognizer ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        runCatching { recognizer.startListening(intent) }
    }

    private fun destroySpeechRecognizer() {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOverlayIfPermitted() {
        if (isOverlayVisible || !Settings.canDrawOverlays(this)) return

        val density = resources.displayMetrics.density
        val orbSizePx = (64 * density).toInt()
        val screenWidth = resources.displayMetrics.widthPixels

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = screenWidth - orbSizePx - (16 * density).toInt()
            y = (220 * density).toInt()
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding((14 * density).toInt(), (8 * density).toInt(), (10 * density).toInt(), (8 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 24 * density
                setColor(Color.parseColor("#E60F1526"))
                setStroke((1 * density).toInt(), Color.parseColor("#664F8CFF"))
            }
        }

        val statusTv = TextView(this).apply {
            text = if (isMuted) "Muted" else "Listening..."
            setTextColor(Color.WHITE)
            textSize = 12f
            setPadding(0, 0, (10 * density).toInt(), 0)
        }

        val muteBtn = TextView(this).apply {
            text = if (isMuted) "Unmute" else "Mute"
            setTextColor(Color.parseColor("#22D3EE"))
            textSize = 12f
            setPadding((8 * density).toInt(), (4 * density).toInt(), (8 * density).toInt(), (4 * density).toInt())
            setOnClickListener {
                setMuted(!isMuted)
                text = if (isMuted) "Unmute" else "Mute"
            }
        }

        val stopBtn = TextView(this).apply {
            text = "Stop"
            setTextColor(Color.parseColor("#F87171"))
            textSize = 12f
            setPadding((8 * density).toInt(), (4 * density).toInt(), (4 * density).toInt(), (4 * density).toInt())
            setOnClickListener { stopLiveCall() }
        }

        panel.addView(statusTv)
        panel.addView(muteBtn)
        panel.addView(stopBtn)

        val orb = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(orbSizePx, orbSizePx)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#22D3EE"),
                    Color.parseColor("#4F8CFF"),
                    Color.parseColor("#8B5CF6")
                )
            ).apply {
                shape = GradientDrawable.OVAL
                setStroke((2 * density).toInt(), Color.parseColor("#AAFFFFFF"))
            }
            elevation = 12 * density
        }

        val coreDot = View(this).apply {
            val dotSize = (20 * density).toInt()
            layoutParams = FrameLayout.LayoutParams(dotSize, dotSize, Gravity.CENTER)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#EEFFFFFF"))
            }
        }
        orb.addView(coreDot)

        var initialX = 0
        var initialY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        var moved = false

        orb.setOnTouchListener { _, event ->
            val currentParams = layoutParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = currentParams.x
                    initialY = currentParams.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    moved = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchStartX).toInt()
                    val dy = (event.rawY - touchStartY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    currentParams.x = initialX + dx
                    currentParams.y = initialY + dy
                    windowManager?.updateViewLayout(container, currentParams)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        isExpanded = !isExpanded
                        panel.visibility = if (isExpanded) View.VISIBLE else View.GONE
                    } else {
                        snapToNearestEdge(container, currentParams, density)
                    }
                    true
                }

                else -> false
            }
        }

        container.addView(panel)
        container.addView(orb)

        layoutParams = params
        rootContainer = container
        orbView = orb
        quickPanel = panel
        statusLabel = statusTv

        runCatching {
            windowManager?.addView(container, params)
            isOverlayVisible = true
            startPulseAnimation(orb)
        }
    }

    private fun snapToNearestEdge(
        container: View,
        params: WindowManager.LayoutParams,
        density: Float
    ) {
        val screenWidth = resources.displayMetrics.widthPixels
        val margin = (14 * density).toInt()
        val width = container.width.takeIf { it > 0 } ?: (64 * density).toInt()
        val targetX = if (params.x + width / 2 < screenWidth / 2) {
            margin
        } else {
            (screenWidth - width - margin).coerceAtLeast(margin)
        }

        ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                params.x = anim.animatedValue as Int
                if (isOverlayVisible) {
                    runCatching { windowManager?.updateViewLayout(container, params) }
                }
            }
            start()
        }
    }

    private fun startPulseAnimation(view: View) {
        pulseAnimator?.cancel()
        pulseAnimator = ValueAnimator.ofFloat(1f, 1.09f).apply {
            duration = 950L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { anim ->
                val s = anim.animatedValue as Float
                view.scaleX = s
                view.scaleY = s
            }
            start()
        }
    }

    private fun hideOverlay() {
        pulseAnimator?.cancel()
        pulseAnimator = null
        rootContainer?.let { view ->
            if (isOverlayVisible) {
                runCatching { windowManager?.removeView(view) }
            }
        }
        isOverlayVisible = false
        rootContainer = null
        orbView = null
        quickPanel = null
        statusLabel = null
        isExpanded = false
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.orb_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.orb_channel_description)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val muteIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingOrbService::class.java).setAction(ACTION_TOGGLE_MUTE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, FloatingOrbService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("PocketAgent Live Call")
            .setContentText(if (isMuted) "Microphone muted" else "Listening for voice commands")
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, if (isMuted) "Unmute" else "Mute", muteIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    override fun onDestroy() {
        destroySpeechRecognizer()
        hideOverlay()
        serviceScope.cancel()
        _isRunning.value = false
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "pocket_agent_live_orb"
        const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.pocketagent.app.action.START_ORB"
        const val ACTION_STOP = "com.pocketagent.app.action.STOP_ORB"
        const val ACTION_TOGGLE_MUTE = "com.pocketagent.app.action.TOGGLE_MUTE"
        const val ACTION_SHOW_OVERLAY = "com.pocketagent.app.action.SHOW_OVERLAY"
        const val ACTION_HIDE_OVERLAY = "com.pocketagent.app.action.HIDE_OVERLAY"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _isMutedFlow = MutableStateFlow(false)
        val isMutedFlow: StateFlow<Boolean> = _isMutedFlow.asStateFlow()

        private val _orbState = MutableStateFlow(OrbState.IDLE)
        val orbState: StateFlow<OrbState> = _orbState.asStateFlow()

        private val _lastTranscript = MutableStateFlow<String?>(null)
        val lastTranscript: StateFlow<String?> = _lastTranscript.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, FloatingOrbService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, FloatingOrbService::class.java).setAction(ACTION_STOP)
            )
        }

        fun sendAction(context: Context, action: String) {
            if (!_isRunning.value && action != ACTION_START) return
            context.startService(
                Intent(context, FloatingOrbService::class.java).setAction(action)
            )
        }
    }
}
