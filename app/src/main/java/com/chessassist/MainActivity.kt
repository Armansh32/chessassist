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
