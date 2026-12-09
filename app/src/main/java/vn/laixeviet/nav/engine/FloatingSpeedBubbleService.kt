package vn.laixeviet.nav.engine

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import vn.laixeviet.nav.MainActivity

object FloatingBubbleState {
    @Volatile var isRunning: Boolean = false
    @Volatile var speedKmh: Int = 0
    @Volatile var speedLimitKmh: Int = 50
    @Volatile var alertLine: String = "An toàn"
    @Volatile var isOverSpeed: Boolean = false
}

class FloatingSpeedBubbleService : Service() {
    private var windowManager: WindowManager? = null
    private var container: LinearLayout? = null
    private var speedView: TextView? = null
    private var limitView: TextView? = null
    private var alertView: TextView? = null
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            speedView?.text = "${FloatingBubbleState.speedKmh} km/h"
            speedView?.setTextColor(if (FloatingBubbleState.isOverSpeed) Color.parseColor("#EF4444") else Color.WHITE)
            limitView?.text = "Giới hạn ${FloatingBubbleState.speedLimitKmh}"
            alertView?.text = FloatingBubbleState.alertLine
            handler.postDelayed(this, 400L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        FloatingBubbleState.isRunning = true
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val density = resources.displayMetrics.density
        val pad = (10 * density).toInt()
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#EA0F172A"))
            cornerRadius = 18 * density
            setStroke((2 * density).toInt(), Color.parseColor("#38BDF8"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = bg
            setPadding(pad, pad, pad, pad)
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        speedView = TextView(this).apply {
            text = "${FloatingBubbleState.speedKmh} km/h"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        }
        val closeBtn = TextView(this).apply {
            text = "  ✕"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setOnClickListener { stopSelf() }
        }
        topRow.addView(speedView)
        topRow.addView(closeBtn)

        limitView = TextView(this).apply {
            text = "Giới hạn ${FloatingBubbleState.speedLimitKmh}"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FACC15"))
        }
        alertView = TextView(this).apply {
            text = FloatingBubbleState.alertLine
            textSize = 11f
            setTextColor(Color.parseColor("#93C5FD"))
            maxLines = 1
        }

        root.addView(topRow)
        root.addView(limitView)
        root.addView(alertView)
        container = root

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
            y = (180 * density).toInt()
        }

        var initX = 0
        var initY = 0
        var touchX = 0f
        var touchY = 0f
        root.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    initX = params.x
                    initY = params.y
                    touchX = ev.rawX
                    touchY = ev.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initX + (ev.rawX - touchX).toInt()
                    params.y = initY + (ev.rawY - touchY).toInt()
                    runCatching { windowManager?.updateViewLayout(root, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (kotlin.math.abs(ev.rawX - touchX) < 10 && kotlin.math.abs(ev.rawY - touchY) < 10) {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(openIntent)
                    }
                    true
                }
                else -> false
            }
        }

        runCatching { windowManager?.addView(root, params) }
        handler.post(ticker)
    }

    override fun onDestroy() {
        FloatingBubbleState.isRunning = false
        handler.removeCallbacks(ticker)
        container?.let { runCatching { windowManager?.removeView(it) } }
        super.onDestroy()
    }
}
