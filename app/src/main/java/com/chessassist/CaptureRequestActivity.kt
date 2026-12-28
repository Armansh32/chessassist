package com.chessassist
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
class CaptureRequestActivity : Activity() {
    companion object { var resultCode = 0; var data: Intent? = null }
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val m = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(m.createScreenCaptureIntent(), 1)
    }
    override fun onActivityResult(r: Int, res: Int, d: Intent?) {
        if (r == 1 && res == RESULT_OK) {
            resultCode = res; data = d
            startService(Intent(this, ChessOverlayService::class.java).setAction(ChessOverlayService.ACTION_START))
        }
        finish()
    }
}
