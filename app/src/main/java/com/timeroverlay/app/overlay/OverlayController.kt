package com.timeroverlay.app.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import com.timeroverlay.app.data.OverlayCorner
import com.timeroverlay.app.data.OverlaySettings
import com.timeroverlay.app.usage.FormattedTimer
import com.timeroverlay.app.usage.PillVisualState

/**
 * Ultra-lightweight floating countdown pill built with a single native Android TextView
 * attached directly to WindowManager (no Compose in overlay).
 */
class OverlayController(
    private val context: Context
) {
    private val windowManager =
        context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var pillView: TextView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var isAttached: Boolean = false

    private var lastSettings: OverlaySettings? = null
    private var lastVisualState: PillVisualState? = null
    private var lastText: String? = null
    private var lastVisible: Boolean = false

    fun attach(settings: OverlaySettings) {
        runOnMain {
            if (isAttached) {
                applySettingsInternal(settings)
                return@runOnMain
            }
            if (!Settings.canDrawOverlays(context)) return@runOnMain

            val textView = TextView(context.applicationContext).apply {
                typeface = Typeface.MONOSPACE
                fontFeatureSettings = "tnum"
                includeFontPadding = false
                setSingleLine(true)
                elevation = dpToPx(4).toFloat()
                visibility = View.GONE
            }

            applyPillSize(textView, settings)
            applyVisualState(textView, PillVisualState.NORMAL)
            textView.alpha = settings.opacity

            val params = buildLayoutParams(settings)
            pillView = textView
            layoutParams = params
            lastSettings = settings
            lastVisible = false

            try {
                windowManager.addView(textView, params)
                isAttached = true
            } catch (_: Exception) {
                pillView = null
                layoutParams = null
                isAttached = false
            }
        }
    }

    fun updateSettings(settings: OverlaySettings) {
        runOnMain {
            if (!isAttached) return@runOnMain
            applySettingsInternal(settings)
        }
    }

    fun showTimer(formatted: FormattedTimer, settings: OverlaySettings) {
        runOnMain {
            if (!Settings.canDrawOverlays(context)) {
                detachInternal()
                return@runOnMain
            }
            if (!isAttached) {
                attach(settings)
            }
            val view = pillView ?: return@runOnMain

            if (lastSettings != settings) {
                applySettingsInternal(settings)
            }
            if (lastVisualState != formatted.state) {
                applyVisualState(view, formatted.state)
                lastVisualState = formatted.state
            }
            if (lastText != formatted.text) {
                view.text = formatted.text
                lastText = formatted.text
            }
            if (!lastVisible) {
                view.visibility = View.VISIBLE
                lastVisible = true
            }
        }
    }

    fun hide() {
        runOnMain {
            val view = pillView ?: return@runOnMain
            if (lastVisible || view.visibility != View.GONE) {
                view.visibility = View.GONE
                lastVisible = false
            }
        }
    }

    fun detach() {
        runOnMain {
            detachInternal()
        }
    }

    private fun detachInternal() {
        val view = pillView
        if (isAttached && view != null) {
            try {
                windowManager.removeViewImmediate(view)
            } catch (_: Exception) {
                // View may already be detached by the system
            }
        }
        pillView = null
        layoutParams = null
        isAttached = false
        lastSettings = null
        lastVisualState = null
        lastText = null
        lastVisible = false
    }

    private fun applySettingsInternal(settings: OverlaySettings) {
        val view = pillView ?: return
        val params = layoutParams ?: return
        val previous = lastSettings

        val sizeChanged = previous?.pillSize != settings.pillSize
        if (sizeChanged) {
            applyPillSize(view, settings)
        }
        if (previous?.opacity != settings.opacity) {
            view.alpha = settings.opacity.coerceIn(0.3f, 1.0f)
        }
        if (previous?.corner != settings.corner || sizeChanged) {
            updatePositionParams(params, settings)
            if (isAttached) {
                try {
                    windowManager.updateViewLayout(view, params)
                } catch (_: Exception) {
                }
            }
        }
        lastSettings = settings
    }

    private fun applyPillSize(view: TextView, settings: OverlaySettings) {
        val size = settings.pillSize
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size.textSizeSp)
        val padH = dpToPx(size.horizontalPaddingDp)
        val padV = dpToPx(size.verticalPaddingDp)
        view.setPadding(padH, padV, padH, padV)
    }

    private fun applyVisualState(view: TextView, state: PillVisualState) {
        val (bgColor, strokeColor, textColor) = when (state) {
            PillVisualState.NORMAL -> Triple(
                COLOR_BG_NORMAL,
                COLOR_BORDER_NORMAL,
                COLOR_TEXT_NORMAL
            )
            PillVisualState.WARNING -> Triple(
                COLOR_BG_WARNING,
                COLOR_BORDER_WARNING,
                COLOR_TEXT_WARNING
            )
            PillVisualState.OVER_LIMIT -> Triple(
                COLOR_BG_OVER_LIMIT,
                COLOR_BORDER_OVER_LIMIT,
                COLOR_TEXT_OVER_LIMIT
            )
        }

        val background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpToPx(999).toFloat()
            setColor(bgColor)
            setStroke(dpToPx(1), strokeColor)
        }
        view.background = background
        view.setTextColor(textColor)
    }

    private fun buildLayoutParams(settings: OverlaySettings): WindowManager.LayoutParams {
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        updatePositionParams(params, settings)
        return params
    }

    private fun updatePositionParams(params: WindowManager.LayoutParams, settings: OverlaySettings) {
        val statusBarHeight = getStatusBarHeightPx()
        val safeTopOffset = statusBarHeight + dpToPx(10)
        val safeBottomOffset = getNavigationBarHeightPx() + dpToPx(14)
        val horizontalMargin = dpToPx(12)

        val screenWidth = getScreenWidthPx()
        val topCutout = getTopCutoutRect()
        val estimatedPillHeight = estimatePillHeightPx(settings)
        val cutoutBandHeight = if (topCutout != null && topCutout.height() > 0) {
            topCutout.bottom
        } else {
            statusBarHeight
        }
        val statusBarCenteredY = ((cutoutBandHeight - estimatedPillHeight) / 2)
            .coerceAtLeast(dpToPx(2))

        when (settings.corner) {
            OverlayCorner.TOP_LEFT -> {
                params.gravity = Gravity.TOP or Gravity.START
                params.x = horizontalMargin
                params.y = safeTopOffset
            }
            OverlayCorner.TOP_RIGHT -> {
                params.gravity = Gravity.TOP or Gravity.END
                params.x = horizontalMargin
                params.y = safeTopOffset
            }
            OverlayCorner.TOP_CUTOUT_LEFT -> {
                params.gravity = Gravity.TOP or Gravity.END
                val gap = dpToPx(6)
                params.x = if (topCutout != null && topCutout.left > dpToPx(48)) {
                    (screenWidth - topCutout.left + gap).coerceAtLeast(horizontalMargin)
                } else {
                    (screenWidth / 2) + dpToPx(20)
                }
                params.y = statusBarCenteredY
            }
            OverlayCorner.TOP_CUTOUT_RIGHT -> {
                params.gravity = Gravity.TOP or Gravity.START
                val gap = dpToPx(6)
                params.x = if (topCutout != null && (screenWidth - topCutout.right) > dpToPx(48)) {
                    (topCutout.right + gap).coerceAtLeast(horizontalMargin)
                } else {
                    (screenWidth / 2) + dpToPx(20)
                }
                params.y = statusBarCenteredY
            }
            OverlayCorner.TOP_CENTER -> {
                params.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                params.x = 0
                val centerX = screenWidth / 2
                val cutoutBlocksCenter = topCutout != null &&
                    topCutout.left <= centerX && topCutout.right >= centerX
                params.y = if (cutoutBlocksCenter && topCutout != null) {
                    topCutout.bottom + dpToPx(4)
                } else {
                    statusBarCenteredY
                }
            }
            OverlayCorner.BOTTOM_LEFT -> {
                params.gravity = Gravity.BOTTOM or Gravity.START
                params.x = horizontalMargin
                params.y = safeBottomOffset
            }
            OverlayCorner.BOTTOM_RIGHT -> {
                params.gravity = Gravity.BOTTOM or Gravity.END
                params.x = horizontalMargin
                params.y = safeBottomOffset
            }
        }
    }

    private fun getScreenWidthPx(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds.width()
        } else {
            context.resources.displayMetrics.widthPixels
        }
    }

    private fun getTopCutoutRect(): Rect? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val cutout = windowManager.currentWindowMetrics.windowInsets.displayCutout ?: return null
            val topRect = cutout.boundingRectTop
            if (!topRect.isEmpty) return topRect
        }
        return null
    }

    private fun estimatePillHeightPx(settings: OverlaySettings): Int {
        val textPx = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            settings.pillSize.textSizeSp,
            context.resources.displayMetrics
        )
        return (textPx * 1.25f).toInt() + dpToPx(settings.pillSize.verticalPaddingDp * 2)
    }

    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun getStatusBarHeightPx(): Int {
        val resId = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else dpToPx(28)
    }

    @SuppressLint("DiscouragedApi", "InternalInsetResource")
    private fun getNavigationBarHeightPx(): Int {
        val resId = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else dpToPx(36)
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            context.resources.displayMetrics
        ).toInt()
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        private val COLOR_BG_NORMAL = Color.parseColor("#CC121212")
        private val COLOR_BORDER_NORMAL = Color.parseColor("#4DFFFFFF")
        private val COLOR_TEXT_NORMAL = Color.WHITE

        private val COLOR_BG_WARNING = Color.parseColor("#D91A1608")
        private val COLOR_BORDER_WARNING = Color.parseColor("#FFFFB300")
        private val COLOR_TEXT_WARNING = Color.parseColor("#FFFFCA28")

        private val COLOR_BG_OVER_LIMIT = Color.parseColor("#D9B71C1C")
        private val COLOR_BORDER_OVER_LIMIT = Color.parseColor("#FFEF5350")
        private val COLOR_TEXT_OVER_LIMIT = Color.WHITE
    }
}
