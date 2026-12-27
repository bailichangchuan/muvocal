package com.muvocal.app.playback

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs
import kotlin.math.roundToInt

class FloatingLyricsOverlay(private val context: Context) {
    private val windowManager = context.getSystemService(WindowManager::class.java)
    private var view: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var lastText: String = ""
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    fun isShowing(): Boolean = view != null

    @SuppressLint("ClickableViewAccessibility")
    fun show(text: String) {
        val displayText = text.ifBlank { return hide() }
        if (!Settings.canDrawOverlays(context)) {
            hide()
            return
        }
        if (view == null) {
            val textView = TextView(context).apply {
                setTextColor(Color.WHITE)
                textSize = 18f
                gravity = Gravity.CENTER
                maxLines = 2
                setPadding(dp(20), dp(10), dp(20), dp(10))
                background = GradientDrawable().apply {
                    setColor(0xB31E2430.toInt())
                    cornerRadius = dp(22).toFloat()
                }
            }
            val lp = WindowManager.LayoutParams(
                (context.resources.displayMetrics.widthPixels * 0.68f).roundToInt(),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                x = 0
                y = dp(96)
            }
            var startX = 0
            var startY = 0
            var downRawX = 0f
            var downRawY = 0f
            textView.setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startX = lp.x
                        startY = lp.y
                        downRawX = event.rawX
                        downRawY = event.rawY
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                            lp.x = (startX + dx).toInt()
                            lp.y = (startY + dy).toInt().coerceAtLeast(0)
                            runCatching { windowManager.updateViewLayout(textView, lp) }
                        }
                        true
                    }
                    else -> true
                }
            }
            runCatching { windowManager.addView(textView, lp) }.onFailure {
                return
            }
            view = textView
            params = lp
        }
        if (lastText != displayText) {
            view?.text = displayText
            lastText = displayText
        }
    }

    fun updateText(text: String) {
        val current = view ?: return
        if (!Settings.canDrawOverlays(context)) {
            hide()
            return
        }
        if (text.isBlank()) {
            hide()
            return
        }
        if (lastText != text) {
            current.text = text
            lastText = text
        }
    }

    fun hide() {
        val current = view ?: return
        runCatching { windowManager.removeView(current) }
        view = null
        params = null
        lastText = ""
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).roundToInt()
}
