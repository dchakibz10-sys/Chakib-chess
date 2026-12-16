package com.example.chesshelper

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import kotlin.math.abs

class OverlayService : Service() {
    private var wm: WindowManager? = null
    private var view: TextView? = null
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var vd: VirtualDisplay? = null
    private var last: Bitmap? = null
    private var lastTime = 0L
    private var wantFrame = false
    private var capW = 0
    private var capH = 0
    private val board = BoardReader()
    private val handler = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (view != null) return START_NOT_STICKY
        startForegroundNow()
        val code = intent?.getIntExtra("code", 0) ?: 0
        val data = intent?.getParcelableExtra<Intent>("data")
        if (data != null) setupCapture(code, data)
        showOverlay()
        return START_NOT_STICKY
    }

    private fun startForegroundNow() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val ch = "chess"
        nm.createNotificationChannel(
            NotificationChannel(ch, "ChessHelper", NotificationManager.IMPORTANCE_LOW)
        )
        val n = Notification.Builder(this, ch)
            .setContentTitle("ChessHelper يخدم")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    private fun setupCapture(code: Int, data: Intent) {
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = mpm.getMediaProjection(code, data)
        mp.registerCallback(object : MediaProjection.Callback() {}, handler)
        projection = mp

        val dm = DisplayMetrics()
        val dsp = (getSystemService(DISPLAY_SERVICE) as DisplayManager)
            .getDisplay(Display.DEFAULT_DISPLAY)
        dsp.getRealMetrics(dm)
        val w = dm.widthPixels
        val h = dm.heightPixels
        capW = w
        capH = h

        val r = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        vd = mp.createVirtualDisplay(
            "chess", w, h, dm.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            r.surface, null, handler
        )
        r.setOnImageAvailableListener({ rd ->
            val img = rd.acquireLatestImage()
            if (img != null) {
                val now = SystemClock.uptimeMillis()
                if (now - lastTime > 500 || wantFrame) {
                    lastTime = now
                    wantFrame = false
                    val p = img.planes[0]
                    val pad = p.rowStride - p.pixelStride * w
                    val bmp = Bitmap.createBitmap(w + pad / p.pixelStride, h, Bitmap.Config.ARGB_8888)
                    bmp.copyPixelsFromBuffer(p.buffer)
                    last?.recycle()
                    last = bmp
                }
                img.close()
            }
        }, handler)
        reader = r
    }

    private fun showOverlay() {
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val tv = TextView(this)
        tv.text = "♞ اضغط عليا"
        tv.textSize = 22f
        tv.setTextColor(Color.WHITE)
        tv.setBackgroundColor(Color.parseColor("#CC1B5E20"))
        tv.setPadding(40, 24, 40, 24)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 50
        params.y = 300

        var ix = 0
        var iy = 0
        var tx = 0f
        var ty = 0f
        var moved = false
        tv.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    ix = params.x
                    iy = params.y
                    tx = e.rawX
                    ty = e.rawY
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - tx
                    val dy = e.rawY - ty
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = ix + dx.toInt()
                    params.y = iy + dy.toInt()
                    wm?.updateViewLayout(tv, params)
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onTap(tv)
                }
            }
            true
        }
        wm?.addView(tv, params)
        view = tv
    }

    private fun onTap(tv: TextView) {
        tv.visibility = View.INVISIBLE
        wantFrame = true
        handler.postDelayed(Runnable {
            showResult(tv)
            tv.visibility = View.VISIBLE
        }, 800L)
    }

    private fun showResult(tv: TextView) {
        tv.textSize = 20f
        tv.typeface = Typeface.MONOSPACE
        val b = last
        if (b == null) {
            tv.text = "♞ ما كاينش صورة"
            return
        }
        if (!board.findBoard(b, capW)) {
            tv.text = "❌ ما لقيتش الرقعة\nصورة: ${b.width}x${b.height}\nشاشة: ${capW}x${capH}"
            return
        }
        if (!board.learned) {
            val ok = board.learn(b)
            if (ok) {
                tv.text = "✅ تعلمت القطع\nاضغط باش نقرا الرقعة"
            } else {
                tv.text = "❌ ما قدرتش نتعلم\nالرقعة خاصها تكون فـ الوضعية الأولى"
            }
        } else {
            val rows = board.grid(b)
            val sb = StringBuilder()
            for (row in rows) {
                for (ch in row) {
                    sb.append(ch).append(' ')
                }
                sb.append('\n')
            }
            tv.text = sb.toString().trim()
        }
    }

    override fun onDestroy() {
        view?.let { wm?.removeView(it) }
        view = null
        vd?.release()
        reader?.close()
        projection?.stop()
        last?.recycle()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
