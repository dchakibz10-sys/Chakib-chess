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
import android.graphics.RectF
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
    private var hint: HintView? = null
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var vd: VirtualDisplay? = null
    private var last: Bitmap? = null
    private var lastTime = 0L
    private var wantFrame = false
    private var busy = false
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

        val hv = HintView(this)
        val hp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        hp.gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 28) {
            hp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        wm?.addView(hv, hp)
        hint = hv

        val tv = TextView(this)
        tv.text = "♞ اضغط عليا"
        tv.textSize = 18f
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
        if (busy) return
        busy = true
        tv.visibility = View.INVISIBLE
        hint?.visibility = View.INVISIBLE
        wantFrame = true
        handler.postDelayed(Runnable { process(tv) }, 800L)
    }

    private fun process(tv: TextView) {
        tv.visibility = View.VISIBLE
        hint?.visibility = View.VISIBLE
        tv.typeface = Typeface.DEFAULT
        tv.textSize = 18f
        val b = last
        if (b == null) {
            tv.text = "♞ ما كاينش صورة"
            busy = false
            return
        }
        if (!board.findBoard(b, capW)) {
            hint?.clear()
            tv.text = "❌ ما لقيتش الرقعة\nصورة: ${b.width}x${b.height}\nشاشة: ${capW}x${capH}"
            busy = false
            return
        }
        var prefix = ""
        if (!board.learned) {
            if (!board.learn(b)) {
                hint?.clear()
                tv.text = "❌ ما قدرتش نتعلم\nالرقعة خاصها تكون فـ الوضعية الأولى"
                busy = false
                return
            }
            prefix = "✅ تعلمت القطع\n"
        }
        val rows = board.grid(b)
        val flipped = board.flipped
        val top = board.top.toFloat()
        val sqf = board.sq.toFloat()
        val frames = ArrayList<RectF>()
        for (r in 0 until 8) {
            for (c in 0 until 8) {
                if (rows[r][c] != '.') {
                    frames.add(
                        RectF(
                            c * sqf + 4f, top + r * sqf + 4f,
                            (c + 1) * sqf - 4f, top + (r + 1) * sqf - 4f
                        )
                    )
                }
            }
        }
        hint?.setData(frames, null, null)
        tv.text = prefix + "⏳ كنفكر..."
        Thread(Runnable {
            val res = Engine.bestFromRows(rows, flipped, 3000L)
            handler.post(Runnable { showHint(tv, frames, res, sqf, top, prefix) })
        }).start()
    }

    private fun showHint(
        tv: TextView, frames: List<RectF>, res: Engine.Hint?,
        sq: Float, top: Float, prefix: String
    ) {
        busy = false
        if (view == null) return
        if (res == null) {
            tv.text = prefix + "❓ ما لقيتش حركة\nجرب تضغط مرة أخرى"
            return
        }
        val from = RectF(
            res.fc * sq, top + res.fr * sq,
            (res.fc + 1) * sq, top + (res.fr + 1) * sq
        )
        val to = RectF(
            res.tc * sq, top + res.tr * sq,
            (res.tc + 1) * sq, top + (res.tr + 1) * sq
        )
        hint?.setData(frames, from, to)
        tv.text = prefix + "♞ " + res.name
    }

    override fun onDestroy() {
        view?.let { wm?.removeView(it) }
        hint?.let { wm?.removeView(it) }
        view = null
        hint = null
        vd?.release()
        reader?.close()
        projection?.stop()
        last?.recycle()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
