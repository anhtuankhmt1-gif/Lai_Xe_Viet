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
    @Volatile var gpsSignalBars: Int = 0
}

class FloatingSpeedBubbleService : Service() {
    private var windowManager: WindowManager? = null
    private var container: LinearLayout? = null
    private var speedView: TextView? = null
    private var limitView: TextView? = null
    private var alertView: TextView? = null
    private var gpsWaveView: SatelliteWaveView? = null
    private var gpsWavePhase: Float = 0f

    private class SatelliteWaveView(context: android.content.Context) : android.view.View(context) {
        var signalBars: Int = 0
        var wavePhase: Float = 0f
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val arcRect = android.graphics.RectF()

        override fun onDraw(canvas: android.graphics.Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val baseColor = when {
                signalBars >= 3 -> Color.parseColor("#34D399")
                signalBars == 2 -> Color.parseColor("#FBBF24")
                else -> Color.parseColor("#F87171")
            }
            val ox = w * 0.24f
            val oy = h * 0.76f
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = baseColor
            canvas.drawCircle(ox, oy, w * 0.11f, paint)
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeCap = android.graphics.Paint.Cap.ROUND
            paint.strokeWidth = w * 0.09f
            paint.color = Color.argb(220, Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
            canvas.drawLine(ox - w * 0.14f, oy - h * 0.14f, ox + w * 0.14f, oy + h * 0.14f, paint)

            val activeArcs = if (signalBars <= 0) 3 else signalBars.coerceAtMost(3)
            for (ring in 1..3) {
                val rFrac = (wavePhase + (ring - 1) * 0.33f) % 1f
                val radius = w * (0.24f + rFrac * 0.62f)
                val baseAlpha = (1f - rFrac).coerceIn(0.1f, 0.95f)
                val ringAlpha = if (signalBars == 0) baseAlpha * 0.85f else if (ring <= activeArcs) baseAlpha else 0.14f
                paint.color = Color.argb((ringAlpha * 255).toInt().coerceIn(20, 255), Color.red(baseColor), Color.green(baseColor), Color.blue(baseColor))
                arcRect.set(ox - radius, oy - radius, ox + radius, oy + radius)
                canvas.drawArc(arcRect, -85f, 80f, false, paint)
            }
        }
    }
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
            val bars = FloatingBubbleState.gpsSignalBars.coerceIn(0, 4)
            gpsWavePhase = (gpsWavePhase + if (bars > 0) 0.10f else 0.15f) % 1f
            gpsWaveView?.let { v ->
                v.signalBars = bars
                v.wavePhase = gpsWavePhase
                v.invalidate()
            }
            handler.postDelayed(this, 140L)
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
                val ch = NotificationChannel(channelId, "Bong bóng Lái Xe Việt", NotificationManager.IMPORTANCE_MIN).apply {
                    setSound(null, null)
                    enableVibration(false)
                }
                nm?.createNotificationChannel(ch)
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
            val prefs = getSharedPreferences("laixeviet_settings_prefs", MODE_PRIVATE)
            var lastLat = 0.0
            var lastLon = 0.0
            var lastTimeMs = 0L
            val cb = object : LocationCallback() {
                override fun onLocationResult(res: LocationResult) {
                    val loc = res.lastLocation ?: return
                    val offsetKmh = prefs.getInt("gpsSpeedOffsetKmh", 0)
                    FloatingBubbleState.gpsSignalBars = when {
                        !loc.hasAccuracy() -> 2
                        loc.accuracy <= 8f -> 4
                        loc.accuracy <= 18f -> 3
                        loc.accuracy <= 35f -> 2
                        else -> 1
                    }
                    val nowMs = System.currentTimeMillis()
                    val kmh = if (loc.hasSpeed() && loc.speed >= 0f) {
                        (kotlin.math.round(loc.speed * 3.6f).toInt() + offsetKmh).coerceAtLeast(0)
                    } else if (lastTimeMs > 0L && loc.hasAccuracy() && loc.accuracy <= 25f) {
                        val dtSec = (nowMs - lastTimeMs) / 1000.0
                        val results = FloatArray(1)
                        android.location.Location.distanceBetween(lastLat, lastLon, loc.latitude, loc.longitude, results)
                        if (dtSec in 0.4..4.0 && results[0] >= 1.5f) {
                            (kotlin.math.round((results[0] / dtSec) * 3.6).toInt() + offsetKmh).coerceIn(0, 220)
                        } else FloatingBubbleState.speedKmh
                    } else {
                        FloatingBubbleState.speedKmh
                    }
                    lastLat = loc.latitude
                    lastLon = loc.longitude
                    lastTimeMs = nowMs
                    FloatingBubbleState.speedKmh = kmh
                    FloatingBubbleState.isOverSpeed = kmh > FloatingBubbleState.speedLimitKmh
                }
            }
            locCallback = cb
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
                .setMinUpdateIntervalMillis(500L)
                .setMinUpdateDistanceMeters(0f)
                .build()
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
            setColor(Color.parseColor("#E00F172A"))
            cornerRadius = 31 * d
            setStroke((1.5f * d).toInt(), Color.parseColor("#AA38BDF8"))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pillBg
            setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        }

        // Logo ứng dụng bo tròn ôm sát đầu khung
        val circleSize = (52 * d).toInt()
        val iconBadge = android.widget.ImageView(this).apply {
            setImageResource(vn.laixeviet.nav.R.mipmap.ic_launcher_round)
            scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(circleSize, circleSize)
        }

        // Cột tốc độ rộng rãi ở giữa để luôn hiển thị đủ 3 chữ số và chữ km/h trên 1 dòng
        val speedCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            minimumWidth = (64 * d).toInt()
            layoutParams = LinearLayout.LayoutParams((64 * d).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding((6 * d).toInt(), (2 * d).toInt(), (6 * d).toInt(), (2 * d).toInt())
        }
        val shadowColor = Color.parseColor("#E60F172A")
        speedView = TextView(this).apply {
            text = "${FloatingBubbleState.speedKmh}"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setShadowLayer(4f * d, 0f, 1.5f * d, shadowColor)
            gravity = Gravity.CENTER
            setSingleLine(true)
            maxLines = 1
            setIncludeFontPadding(false)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val unitView = TextView(this).apply {
            text = "km/h"
            textSize = 10.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F1F5F9"))
            setShadowLayer(3.5f * d, 0f, 1f * d, shadowColor)
            gravity = Gravity.CENTER
            setSingleLine(true)
            maxLines = 1
            setIncludeFontPadding(false)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val gpsBadge = SatelliteWaveView(this).apply {
            val sz = (16 * d).toInt()
            layoutParams = LinearLayout.LayoutParams(sz, sz).apply {
                topMargin = (2 * d).toInt()
            }
        }.also { gpsWaveView = it }
        speedCol.addView(speedView)
        speedCol.addView(unitView)
        speedCol.addView(gpsBadge)

        // Biển tròn giới hạn tốc độ ôm tròn cuối khung
        val limitBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.WHITE)
            setStroke((4f * d).toInt(), Color.parseColor("#EF4444"))
        }
        limitView = TextView(this).apply {
            text = "${FloatingBubbleState.speedLimitKmh}"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
            background = limitBg
            layoutParams = LinearLayout.LayoutParams(circleSize, circleSize)
        }

        root.addView(iconBadge)
        root.addView(speedCol)
        root.addView(limitView)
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
