package com.example.chesshelper

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(40, 80, 40, 40)

        val title = TextView(this)
        title.text = "ChessHelper"
        title.textSize = 28f
        layout.addView(title)

        val start = Button(this)
        start.text = "ابدأ"
        start.setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "سمح بالإذن، ثم رجع وعاود اضغط ابدأ", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } else {
                startService(Intent(this, OverlayService::class.java))
            }
        }
        layout.addView(start)

        val stop = Button(this)
        stop.text = "إيقاف"
        stop.setOnClickListener { stopService(Intent(this, OverlayService::class.java)) }
        layout.addView(stop)

        setContentView(layout)
    }
}
