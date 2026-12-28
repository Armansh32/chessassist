package com.chessassist
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
class MainActivity : AppCompatActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s); setContentView(R.layout.activity_main)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        findViewById<Button>(R.id.btnOverlay).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            else Toast.makeText(this, "Уже разрешено", Toast.LENGTH_SHORT).show()
        }
        findViewById<Button>(R.id.btnAcc).setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); Toast.makeText(this, "Найди «Шахматный помощник» → включи", Toast.LENGTH_LONG).show() }
        findViewById<Button>(R.id.btnLaunch).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) { Toast.makeText(this, "Сначала пункт 1", Toast.LENGTH_LONG).show(); return@setOnClickListener }
            findViewById<TextView>(R.id.tvStatus).text = "Разреши запись экрана, затем открой chess.com."
            startActivity(Intent(this, CaptureRequestActivity::class.java))
        }
    }
}
