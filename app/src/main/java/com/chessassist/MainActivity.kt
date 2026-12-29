package com.chessassist
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
class MainActivity : AppCompatActivity() {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var tvStatus: TextView
    private val poll = object : Runnable {
        override fun run() {
            tvStatus.text = "Статус: " + ChessOverlayService.status
            h.postDelayed(this, 700)
        }
    }
    override fun onCreate(s: Bundle?) {
        super.onCreate(s); setContentView(R.layout.activity_main)
        tvStatus = findViewById(R.id.tvStatus)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        findViewById<Button>(R.id.btnOverlay).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            else Toast.makeText(this, "Уже разрешено", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnAcc).setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); Toast.makeText(this, "Найди «Шахматный помощник» → включи", Toast.LENGTH_LONG).show() }
        findViewById<Button>(R.id.btnLaunch).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) { Toast.makeText(this, "Сначала пункт 1", Toast.LENGTH_LONG).show(); return@setOnClickListener }
            startActivity(Intent(this, CaptureRequestActivity::class.java))
        }
        findViewById<Button>(R.id.btnFrame).setOnClickListener { send("frame") }
        findViewById<Button>(R.id.btnMove).setOnClickListener { send("move") }
        findViewById<Button>(R.id.btnAuto).setOnClickListener { send("auto") }
        findViewById<Button>(R.id.btnAutoMove).setOnClickListener { send("automove") }
        findViewById<Button>(R.id.btnReset).setOnClickListener { send("reset") }
        findViewById<Button>(R.id.btnStop).setOnClickListener { send("stop"); finish() }
    }
    private fun send(a: String) {
        startService(Intent(this, ChessOverlayService::class.java).setAction(a))
        if (a == "frame" || a == "move") { Toast.makeText(this, "Смотрю на chess.com...", Toast.LENGTH_SHORT).show(); h.postDelayed({ moveTaskToBack(true) }, 150) }
    }
    override fun onResume() { super.onResume(); h.post(poll) }
    override fun onPause() { super.onPause(); h.removeCallbacks(poll) }
}
