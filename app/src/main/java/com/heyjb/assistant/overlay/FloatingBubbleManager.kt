package com.heyjb.assistant.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.widget.FrameLayout
import android.widget.TextView
import com.heyjb.assistant.domain.model.AssistantOperatingMode
import com.heyjb.assistant.domain.model.AssistantVisualState
import com.heyjb.assistant.domain.model.BubbleAppearance
import com.heyjb.assistant.domain.model.BubbleSettings
import com.heyjb.assistant.utils.PermissionUtils

/**
 * Visual status indicator ONLY — never accepts click commands to trigger voice input.
 * Strictly visible ONLY in ACTIVE mode when bubble feature & overlay permission are enabled.
 */
class FloatingBubbleManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var containerView: FrameLayout? = null
    private var coreOrbView: View? = null
    private var statusLabelView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    fun syncState(
        mode: AssistantOperatingMode,
        visualState: AssistantVisualState,
        settings: BubbleSettings
    ) {
        mainHandler.post {
            val shouldBeVisible = mode == AssistantOperatingMode.ACTIVE &&
                settings.enabled &&
                PermissionUtils.hasOverlay(context)

            if (!shouldBeVisible) {
                hideInternal()
                return@post
            }

            if (containerView == null) {
                showInternal(visualState, settings.appearance)
            } else {
                updateAppearance(visualState, settings.appearance)
            }
        }
    }

    fun hide() {
        mainHandler.post { hideInternal() }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showInternal(visualState: AssistantVisualState, appearance: BubbleAppearance) {
        if (!PermissionUtils.hasOverlay(context)) return

        val overlayType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(20)
            y = dp(180)
        }
        layoutParams = params

        val root = FrameLayout(context).apply {
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }

        val orb = View(context).apply {
            layoutParams = FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER)
        }

        val label = TextView(context).apply {
            textSize = 10f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        root.addView(orb)
        root.addView(label)

        // Allow dragging position only — explicitly NOT a voice command button
        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).toInt()
                    params.y = initialY + (event.rawY - initialTouchY).toInt()
                    runCatching { windowManager.updateViewLayout(root, params) }
                    true
                }
                else -> false
            }
        }

        containerView = root
        coreOrbView = orb
        statusLabelView = label

        updateAppearance(visualState, appearance)
        runCatching {
            windowManager.addView(root, params)
        }.onFailure {
            containerView = null
            coreOrbView = null
            statusLabelView = null
        }
    }

    private fun updateAppearance(visualState: AssistantVisualState, appearance: BubbleAppearance) {
        val orb = coreOrbView ?: return
        val label = statusLabelView ?: return

        val (primaryColor, strokeColor, shortTag) = when (visualState) {
            AssistantVisualState.LISTENING -> Triple(Color.parseColor("#06B6D4"), Color.parseColor("#67E8F9"), "MIC")
            AssistantVisualState.PROCESSING -> Triple(Color.parseColor("#8B5CF6"), Color.parseColor("#C4B5FD"), "AI")
            AssistantVisualState.SPEAKING -> Triple(Color.parseColor("#3B82F6"), Color.parseColor("#93C5FD"), "TTS")
            AssistantVisualState.ERROR -> Triple(Color.parseColor("#EF4444"), Color.parseColor("#FCA5A5"), "ERR")
            AssistantVisualState.IDLE -> Triple(Color.parseColor("#1D4ED8"), Color.parseColor("#38BDF8"), "JB")
            AssistantVisualState.INACTIVE -> Triple(Color.DKGRAY, Color.GRAY, "OFF")
        }

        val sizeLp = orb.layoutParams as FrameLayout.LayoutParams
        when (appearance) {
            BubbleAppearance.ORB_GLOW -> {
                sizeLp.width = dp(56)
                sizeLp.height = dp(56)
                orb.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(primaryColor)
                    setStroke(dp(3), strokeColor)
                }
                label.text = shortTag
            }
            BubbleAppearance.MINIMAL_RING -> {
                sizeLp.width = dp(48)
                sizeLp.height = dp(48)
                orb.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#CC0B1124"))
                    setStroke(dp(4), strokeColor)
                }
                label.text = shortTag
            }
            BubbleAppearance.COMPACT_PILL -> {
                sizeLp.width = dp(76)
                sizeLp.height = dp(38)
                orb.background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = dp(19).toFloat()
                    setColor(Color.parseColor("#E60B1124"))
                    setStroke(dp(2), strokeColor)
                }
                label.text = "JB•$shortTag"
            }
        }
        orb.layoutParams = sizeLp

        orb.clearAnimation()
        if (visualState == AssistantVisualState.LISTENING ||
            visualState == AssistantVisualState.PROCESSING ||
            visualState == AssistantVisualState.SPEAKING
        ) {
            val pulse = AlphaAnimation(1.0f, 0.55f).apply {
                duration = if (visualState == AssistantVisualState.LISTENING) 450L else 700L
                repeatMode = Animation.REVERSE
                repeatCount = Animation.INFINITE
            }
            orb.startAnimation(pulse)
        }
    }

    private fun hideInternal() {
        val root = containerView ?: return
        coreOrbView?.clearAnimation()
        runCatching { windowManager.removeViewImmediate(root) }
        containerView = null
        coreOrbView = null
        statusLabelView = null
        layoutParams = null
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }
}
