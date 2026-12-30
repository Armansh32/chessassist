package com.chessassist
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    companion object {
        var resultCode: Int = -1
        var data: Intent? = null
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        val btnStart = findViewById<Button>(R.id.btnStart)
        val btnOverlay = findViewById<Button>(R.id.btnOverlay)
        val btnSettings = findViewById<Button>(R.id.btnSettings)
        val txtStatus = findViewById<TextView>(R.id.txtStatus)
        
        btnStart.setOnClickListener {
            val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(mpm.createScreenCaptureIntent(), 1001)
        }
        btnOverlay.setOnClickListener {
            startService(Intent(this, ChessOverlayService::class.java).apply { action = "start" })
            val prefs = listOf("com.chess.com", "com.chess")
            var target: String? = prefs.firstOrNull { packageManager.getLaunchIntentForPackage(it) != null }
            if (target == null) target = packageManager.getInstalledPackages(0).map { it.packageName }
                .firstOrNull { it.contains("chess") && it != packageName && packageManager.getLaunchIntentForPackage(it) != null }
            val launch = target?.let { packageManager.getLaunchIntentForPackage(it) }
            if (launch != null) { launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(launch) }
            else { ChessOverlayService.status = "Шахматы не найдены" }
            finish()
        }
        btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001 && resultCode == Activity.RESULT_OK) {
            Companion.resultCode = resultCode
            Companion.data = data
            findViewById<TextView>(R.id.txtStatus).text = "Разрешение получено. Жми 'Запустить помощник'."
        }
    }
}
