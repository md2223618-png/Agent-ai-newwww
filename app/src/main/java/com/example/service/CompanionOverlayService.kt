package com.example.service

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.AgentApplication
import com.example.MainActivity
import com.example.R
import com.example.assistant.AssistOverlayActivity
import com.example.model.AgentMood
import com.example.model.CompanionAvatarSkin
import com.example.model.EdgeGlowMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

class CompanionOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager

    private var bubbleContainer: LinearLayout? = null
    private var avatarImageView: ImageView? = null
    private var haloView: AnimatedCompanionHaloView? = null
    private var quickMenuContainer: LinearLayout? = null
    private var floatAnimator: ObjectAnimator? = null

    private var edgeGlowView: EdgeGlowView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()
        ensureEdgeGlowWindow()
        ensureFloatingCompanionWindow()
        observeRuntimeBus()
        AgentRuntimeBus.setOverlayRunning(true)
        return START_STICKY
    }

    private fun startAsForeground() {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, CompanionOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, AgentApplication.CHANNEL_OVERLAY)
            .setContentTitle("AGENT AI Companion Active")
            .setContentText("Animated companion & edge glow active")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openAppIntent)
            .addAction(0, "Hide", stopIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun ensureEdgeGlowWindow() {
        if (edgeGlowView != null) return
        val glow = EdgeGlowView(this)
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        windowManager.addView(glow, params)
        edgeGlowView = glow
    }

    private fun ensureFloatingCompanionWindow() {
        if (bubbleContainer != null) return
        val density = resources.displayMetrics.density
        val avatarSizePx = (68 * density).toInt()
        val ringSizePx = (86 * density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val avatarFrame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(ringSizePx, ringSizePx)
            clipChildren = false
            clipToPadding = false
        }

        val animatedHalo = AnimatedCompanionHaloView(this).apply {
            layoutParams = FrameLayout.LayoutParams(ringSizePx, ringSizePx, Gravity.CENTER)
        }
        haloView = animatedHalo

        val img = ImageView(this).apply {
            setImageResource(AgentRuntimeBus.activeSkin.value.drawableRes)
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setOval(0, 0, view.width, view.height)
                }
            }
            layoutParams = FrameLayout.LayoutParams(avatarSizePx, avatarSizePx, Gravity.CENTER)
        }
        avatarImageView = img

        avatarFrame.addView(animatedHalo)
        avatarFrame.addView(img)
        root.addView(avatarFrame)

        // Sleek dark glass action pill
        val menu = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding((12 * density).toInt(), (8 * density).toInt(), (12 * density).toInt(), (8 * density).toInt())
            background = GradientDrawable().apply {
                cornerRadius = 26 * density
                setColor(Color.parseColor("#F00D0F18"))
                setStroke((1 * density).toInt(), Color.parseColor("#44FFFFFF"))
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.marginStart = (8 * density).toInt()
            layoutParams = lp
        }

        fun makeActionChip(label: String, tintHex: String, onClick: () -> Unit): TextView {
            return TextView(this).apply {
                text = label
                setTextColor(Color.parseColor(tintHex))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding((10 * density).toInt(), (6 * density).toInt(), (10 * density).toInt(), (6 * density).toInt())
                setOnClickListener {
                    menu.visibility = View.GONE
                    onClick()
                }
            }
        }

        menu.addView(makeActionChip("Voice", "#38BDF8") {
            launchAssistOverlay(autoListen = true, captureScreen = false)
        })
        menu.addView(makeActionChip("Screen", "#A78BFA") {
            launchAssistOverlay(autoListen = true, captureScreen = true)
        })
        menu.addView(makeActionChip("Open", "#F4F6FB") {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
        menu.addView(makeActionChip("×", "#FB7185") {
            scope.launch {
                AgentApplication.instance.settingsRepository.saveOverlayEnabled(false)
            }
            stopSelf()
        })
        quickMenuContainer = menu
        root.addView(menu)

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (16 * density).toInt()
            y = (220 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isClick = true

        avatarFrame.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isClick = true
                    avatarFrame.animate().scaleX(0.92f).scaleY(0.92f).setDuration(110L).start()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (abs(dx) > 8 || abs(dy) > 8) {
                        isClick = false
                        params.x = initialX + dx
                        params.y = initialY + dy
                        windowManager.updateViewLayout(root, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    avatarFrame.animate().scaleX(1f).scaleY(1f).setDuration(140L).start()
                    if (isClick) {
                        menu.visibility = if (menu.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                    } else {
                        val screenW = resources.displayMetrics.widthPixels
                        val targetX = if (params.x + ringSizePx / 2 < screenW / 2) {
                            (12 * density).toInt()
                        } else {
                            screenW - ringSizePx - (12 * density).toInt()
                        }
                        params.x = targetX
                        windowManager.updateViewLayout(root, params)
                    }
                    true
                }
                else -> false
            }
        }

        // Gentle vertical floating + breathing scale on the avatar image
        floatAnimator = ObjectAnimator.ofPropertyValuesHolder(
            img,
            PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -3.5f * density, 3.5f * density),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.96f, 1.04f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.96f, 1.04f)
        ).apply {
            duration = 2100L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            interpolator = AccelerateDecelerateInterpolator()
            start()
        }

        windowManager.addView(root, params)
        bubbleContainer = root
    }

    private fun launchAssistOverlay(autoListen: Boolean, captureScreen: Boolean) {
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.WAKE, autoOffMs = 5000L)
        val intent = Intent(this, AssistOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AssistOverlayActivity.EXTRA_AUTO_LISTEN, autoListen)
            putExtra(AssistOverlayActivity.EXTRA_CAPTURE_SCREEN, captureScreen)
        }
        startActivity(intent)
    }

    private fun observeRuntimeBus() {
        scope.launch {
            AgentRuntimeBus.edgeGlowMode.collectLatest { mode ->
                edgeGlowView?.setMode(mode)
                haloView?.setActiveIntensity(mode != EdgeGlowMode.OFF)
            }
        }
        scope.launch {
            AgentApplication.instance.voiceController.isSpeaking.collectLatest { speaking ->
                haloView?.setActiveIntensity(speaking || AgentRuntimeBus.edgeGlowMode.value != EdgeGlowMode.OFF)
            }
        }
        scope.launch {
            AgentRuntimeBus.activeSkin.collectLatest { skin: CompanionAvatarSkin ->
                avatarImageView?.setImageResource(skin.drawableRes)
            }
        }
        scope.launch {
            AgentRuntimeBus.activeMood.collectLatest { mood: AgentMood ->
                val accentColors = when (mood) {
                    AgentMood.GF_ARIA -> intArrayOf(
                        Color.parseColor("#FB7185"),
                        Color.parseColor("#C084FC"),
                        Color.parseColor("#38BDF8"),
                        Color.parseColor("#FB7185")
                    )
                    AgentMood.PRO_JARVIS -> intArrayOf(
                        Color.parseColor("#38BDF8"),
                        Color.parseColor("#6366F1"),
                        Color.parseColor("#2DD4BF"),
                        Color.parseColor("#38BDF8")
                    )
                    AgentMood.BESTIE_CHILL -> intArrayOf(
                        Color.parseColor("#FBBF24"),
                        Color.parseColor("#FB7185"),
                        Color.parseColor("#38BDF8"),
                        Color.parseColor("#FBBF24")
                    )
                    AgentMood.CYBER_CODER -> intArrayOf(
                        Color.parseColor("#A78BFA"),
                        Color.parseColor("#38BDF8"),
                        Color.parseColor("#818CF8"),
                        Color.parseColor("#A78BFA")
                    )
                    AgentMood.ZEN_MENTOR -> intArrayOf(
                        Color.parseColor("#34D399"),
                        Color.parseColor("#38BDF8"),
                        Color.parseColor("#A78BFA"),
                        Color.parseColor("#34D399")
                    )
                }
                haloView?.setColors(accentColors)
            }
        }
    }

    override fun onDestroy() {
        AgentRuntimeBus.setOverlayRunning(false)
        floatAnimator?.cancel()
        haloView?.stop()
        bubbleContainer?.let { runCatching { windowManager.removeView(it) } }
        edgeGlowView?.let { runCatching { windowManager.removeView(it) } }
        bubbleContainer = null
        edgeGlowView = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.action.STOP_OVERLAY"
        private const val NOTIF_ID = 3001
    }
}

private class AnimatedCompanionHaloView(context: Context) : View(context) {
    private var angle = 0f
    private var pulse = 0f
    private var highIntensity = false
    private val matrix = Matrix()
    private var colors = intArrayOf(
        Color.parseColor("#FB7185"),
        Color.parseColor("#C084FC"),
        Color.parseColor("#38BDF8"),
        Color.parseColor("#FB7185")
    )
    private var sweepShader: SweepGradient? = null
    private var auraShader: RadialGradient? = null

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val auraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 2800L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            angle = it.animatedValue as Float
            pulse = (sin(Math.toRadians((angle * 2.0))).toFloat() + 1f) * 0.5f
            invalidate()
        }
    }

    init {
        animator.start()
    }

    fun setColors(newColors: IntArray) {
        colors = newColors
        rebuildShaders()
    }

    fun setActiveIntensity(active: Boolean) {
        highIntensity = active
        animator.duration = if (active) 1300L else 2800L
    }

    fun stop() {
        animator.cancel()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShaders()
    }

    private fun rebuildShaders() {
        if (width <= 0 || height <= 0) return
        val cx = width / 2f
        val cy = height / 2f
        sweepShader = SweepGradient(cx, cy, colors, null)
        auraShader = RadialGradient(
            cx,
            cy,
            width / 2f,
            intArrayOf(
                Color.argb(115, Color.red(colors[0]), Color.green(colors[0]), Color.blue(colors[0])),
                Color.TRANSPARENT
            ),
            null,
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val cx = width / 2f
        val cy = height / 2f
        val density = resources.displayMetrics.density

        auraShader?.let {
            auraPaint.shader = it
            auraPaint.alpha = if (highIntensity) 235 else (120 + 60 * pulse).toInt()
            canvas.drawCircle(cx, cy, (width / 2f) * (0.92f + 0.06f * pulse), auraPaint)
        }

        sweepShader?.let { shader ->
            matrix.reset()
            matrix.setRotate(angle, cx, cy)
            shader.setLocalMatrix(matrix)
            ringPaint.shader = shader
            ringPaint.strokeWidth = (if (highIntensity) 3.4f else 2.2f) * density
            val r = (width / 2f) - 7f * density + (if (highIntensity) 1.5f * pulse * density else 0f)
            canvas.drawCircle(cx, cy, r, ringPaint)
        }
    }
}
