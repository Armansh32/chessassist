package com.chessassist
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class SettingsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        val sp = getSharedPreferences("settings", MODE_PRIVATE)
        val menuSize = findViewById<SeekBar>(R.id.seekMenuSize)
        val menuAlpha = findViewById<SeekBar>(R.id.seekMenuAlpha)
        val arrowSize = findViewById<SeekBar>(R.id.seekArrowSize)
        val txtMenuSize = findViewById<TextView>(R.id.txtMenuSize)
        val txtMenuAlpha = findViewById<TextView>(R.id.txtMenuAlpha)
        val txtArrowSize = findViewById<TextView>(R.id.txtArrowSize)
        val chkMoveLabel = findViewById<CheckBox>(R.id.chkMoveLabel)
        val chkThreats = findViewById<CheckBox>(R.id.chkThreats)
        val chkCaptures = findViewById<CheckBox>(R.id.chkCaptures)
        val chkVibrate = findViewById<CheckBox>(R.id.chkVibrate)
        
        menuSize.progress = sp.getInt("menuSize", 100)
        menuAlpha.progress = sp.getInt("menuAlpha", 52)
        arrowSize.progress = sp.getInt("arrowSize", 15)
        chkMoveLabel.isChecked = sp.getBoolean("moveLabel", false)
        chkThreats.isChecked = sp.getBoolean("threats", false)
        chkCaptures.isChecked = sp.getBoolean("captures", false)
        chkVibrate.isChecked = sp.getBoolean("vibrate", false)
        
        txtMenuSize.text = "Размер меню: ${menuSize.progress}%"
        txtMenuAlpha.text = "Прозрачность меню: ${menuAlpha.progress}%"
        txtArrowSize.text = "Толщина стрелки: ${arrowSize.progress}%"
        
        menuSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, f: Boolean) { txtMenuSize.text = "Размер меню: $p%"; sp.edit().putInt("menuSize", p).apply() }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        menuAlpha.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, f: Boolean) { txtMenuAlpha.text = "Прозрачность меню: $p%"; sp.edit().putInt("menuAlpha", p).apply() }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        arrowSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, f: Boolean) { txtArrowSize.text = "Толщина стрелки: $p%"; sp.edit().putInt("arrowSize", p).apply() }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        chkMoveLabel.setOnCheckedChangeListener { _, c -> sp.edit().putBoolean("moveLabel", c).apply() }
        chkThreats.setOnCheckedChangeListener { _, c -> sp.edit().putBoolean("threats", c).apply() }
        chkCaptures.setOnCheckedChangeListener { _, c -> sp.edit().putBoolean("captures", c).apply() }
        chkVibrate.setOnCheckedChangeListener { _, c -> sp.edit().putBoolean("vibrate", c).apply() }
    }
}
