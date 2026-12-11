package vn.laixeviet.nav.engine

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import vn.laixeviet.nav.MainActivity

object FloatingBubbleState {
    @Volatile var isRunning: Boolean = false
    @Volatile var speedKmh: Int = 0
    @Volatile var speedLimitKmh: Int = 50
    @Volatile var alertLine: String = "An toàn"
    @Volatile var isOverSpeed: Boolean = false
    @Volatile var isAppForeground: Boolean = false
}

class FloatingSpeedBubbleService : Service() {
    private var windowManager: WindowManager? = null
    private var container: LinearLayout? = null
    private var speedView: TextView? = null
    private var limitView: TextView? = null
    private var alertView: TextView? = null
    private var fusedClient: FusedLocationProviderClient? = null
    private var locCallback: LocationCallback? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            container?.visibility = if (FloatingBubbleState.isAppForeground) android.view.View.GONE else android.view.View.VISIBLE
            speedView?.text = "${FloatingBubbleState.speedKmh}"
            speedView?.setTextColor(
                if (FloatingBubbleState.isOverSpeed) Color.parseColor("#FCA5A5") else Color.WHITE
            )
            limitView?.text = "${FloatingBubbleState.speedLimitKmh}"
            alertView?.text = FloatingBubbleState.alertLine
            handler.postDelayed(this, 350L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        FloatingBubbleState.isRunning = false
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    private fun promoteToForeground() {
        val channelId = "laixeviet_bubble_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm?.getNotificationChannel(channelId) == null) {
                nm?.createNotificationChannel(
                    NotificationChannel(channelId, "Bong bóng Lái Xe Việt", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }.setContentTitle("Lái Xe Việt đang chạy nổi")
            .setContentText("Hiển thị tốc độ & cảnh báo giao thông")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(101, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(101, notif)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startBackgroundSpeedUpdates() {
        val hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine) return
        runCatching {
            fusedClient = LocationServices.getFusedLocationProviderClient(this)
            val cb = object : LocationCallback() {
                override fun onLocationResult(res: LocationResult) {
                    val loc = res.lastLocation ?: return
                    if (loc.hasSpeed()) {
                        val kmh = (loc.speed * 3.6f).toInt()
                        FloatingBubbleState.speedKmh = kmh
                        FloatingBubbleState.isOverSpeed = kmh > FloatingBubbleState.speedLimitKmh
                    }
                }
            }
            locCallback = cb
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L).build()
            fusedClient?.requestLocationUpdates(req, cb, Looper.getMainLooper())
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate() {
        super.onCreate()
        runCatching { promoteToForeground() }
        runCatching {
            val pm = getSystemService(POWER_SERVICE) as? PowerManager
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LaiXeViet::BubbleWakeLock")?.apply {
                acquire(4 * 60 * 60 * 1000L)
            }
        }
        FloatingBubbleState.isRunning = true
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        val d = resources.displayMetrics.density
        val pillBg = GradientDrawable().apply {
            setColor(Color.parseColor("#E61E293B"))
            cornerRadius = 28 * d
            setStroke((1.5f * d).toInt(), Color.parseColor("#38BDF8"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg
            setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
        }

        // Logo ứng dụng Lái Xe Việt
        val logoSize = (30 * d).toInt()
        val iconBadge = android.widget.ImageView(this).apply {
            setImageResource(vn.laixeviet.nav.R.mipmap.ic_launcher_round)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            layoutParams = LinearLayout.LayoutParams(logoSize, logoSize).apply {
                marginEnd = (8 * d).toInt()
            }
        }

        // Cột tốc độ hiện tại + cảnh báo nhỏ
        val speedCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 0, (8 * d).toInt(), 0)
        }
        speedView = TextView(this).apply {
            text = "${FloatingBubbleState.speedKmh}"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val unitView = TextView(this).apply {
            text = "km/h"
            textSize = 9f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
        }
        alertView = TextView(this).apply {
            text = FloatingBubbleState.alertLine
            textSize = 9f
            setTextColor(Color.parseColor("#93C5FD"))
            maxLines = 1
        }
        speedCol.addView(speedView)
        speedCol.addView(unitView)
        speedCol.addView(alertView)

        // Biển tròn giới hạn tốc độ viền đỏ (chuẩn Lái Xe Việt)
        val limitSize = (38 * d).toInt()
        val limitBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
            setStroke((4 * d).toInt(), Color.parseColor("#EF4444"))
        }
        limitView = TextView(this).apply {
            text = "${FloatingBubbleState.speedLimitKmh}"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            background = limitBg
            layoutParams = LinearLayout.LayoutParams(limitSize, limitSize)
        }

        val closeBtn = TextView(this).apply {
            text = " ✕"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding((6 * d).toInt(), 0, (2 * d).toInt(), 0)
            setOnClickListener { stopSelf() }
        }

        root.addView(iconBadge)
        root.addView(speedCol)
        root.addView(limitView)
        root.addView(closeBtn)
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
            x = (14 * d).toInt()
            y = (90 * d).toInt()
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
                    if (kotlin.math.abs(ev.rawX - touchX) < 12 && kotlin.math.abs(ev.rawY - touchY) < 12) {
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
        startBackgroundSpeedUpdates()
        handler.post(ticker)
    }

    override fun onDestroy() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        FloatingBubbleState.isRunning = false
        handler.removeCallbacks(ticker)
        locCallback?.let { runCatching { fusedClient?.removeLocationUpdates(it) } }
        container?.let { runCatching { windowManager?.removeView(it) } }
        super.onDestroy()
    }
}
