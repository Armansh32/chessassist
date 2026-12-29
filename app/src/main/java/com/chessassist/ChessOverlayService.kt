package com.chessassist
import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.*
import androidx.core.app.NotificationCompat

class ChessOverlayService : Service() {
    companion object {
        const val ACTION_START = "start"
        var frame: RectF? = null
        var fen: String? = null
        var best: String? = null
        var status: String = "Остановлен"
    }
    private lateinit var wm: WindowManager
    private var arrow: ArrowView? = null
    private var engine: StockfishEngine? = null
    private val h = Handler(Looper.getMainLooper())
    private var mp: MediaProjection? = null
    private var ir: ImageReader? = null
    private var vd: VirtualDisplay? = null
    private var auto = false
    private var lastFen: String? = null
    private var pickStep = 0
    private var pickA = PointF()
    private var picker: FramePicker? = null

    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        engine = StockfishEngine(this)
        val eng = engine
        if (eng != null) {
            eng.onStatus = { s: String -> status = s }
        }
        buildArrow()
        status = "Работает"
        h.postDelayed(Runnable { loop() }, 800)
    }
    private fun notif() = NotificationCompat.Builder(this, "ch").setContentTitle("Шахматный помощник").setContentText(status).setSmallIcon(android.R.drawable.ic_menu_compass).build()
    private fun startFG() {
        try {
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(NotificationChannel("ch", "Chess", NotificationManager.IMPORTANCE_LOW))
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, notif(), 0x40) else startForeground(1, notif())
        } catch (e: Exception) { status = "FG error: ${e.message}" }
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        when (i?.action) {
            ACTION_START -> startCap()
            "frame" -> startFramePick()
            "move" -> showMove()
            "auto" -> { auto = !auto; status = if (auto) "Авто-подсказка ВКЛ" else "Авто-подсказка выкл" }
            "automove" -> autoMove()
            "reset" -> { fen = null; best = null; arrow?.clear(); arrow?.invalidate(); status = "Сброшен" }
            "stop" -> stopSelf()
        }
        return START_STICKY
    }
    private fun startCap() {
        try { startFG() } catch (e: Exception) { status = "FG error: ${e.message}"; return }
        h.postDelayed({
            try {
                val m = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                mp = m.getMediaProjection(CaptureRequestActivity.resultCode, CaptureRequestActivity.data!!)
                val dm = resources.displayMetrics
                ir = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 2)
                vd = mp!!.createVirtualDisplay("cap", dm.widthPixels, dm.heightPixels, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, ir!!.surface, null, null)
                status = "Запись экрана включена"
            } catch (e: Exception) { status = "Cap error: ${e.message}" }
        }, 500)
    } catch (e: Exception) { status = "FG error: ${e.message}"; return }
        h.postDelayed({
            try {
                val m = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                mp = m.getMediaProjection(CaptureRequestActivity.resultCode, CaptureRequestActivity.data!!)
                val dm = resources.displayMetrics
                ir = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 2)
                vd = mp!!.createVirtualDisplay("cap", dm.widthPixels, dm.heightPixels, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, ir!!.surface, null, null)
                status = "Запись экрана включена"
            } catch (e: Exception) { status = "Cap error: ${e.message}" }
        }, 300)
    }
    private fun buildArrow() {
        try {
            val dm = resources.displayMetrics
            arrow = ArrowView(this)
            val lp = WindowManager.LayoutParams(dm.widthPixels, dm.heightPixels,
                if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT)
            wm.addView(arrow, lp)
        } catch (e: Exception) { status = "Overlay error: ${e.message}" }
    }
    private fun startFramePick() {
        pickStep = 0; status = "Тапни левый-верхний угол доски"
        val dm = resources.displayMetrics
        var p: FramePicker? = null
        p = FramePicker(this) { x, y ->
            if (pickStep == 0) { pickA = PointF(x, y); pickStep = 1; status = "Тапни правый-нижний угол" }
            else { frame = RectF(Math.min(pickA.x, x), Math.min(pickA.y, y), Math.max(pickA.x, x), Math.max(pickA.y, y)); status = "Рамка задана"; p?.let { try { wm.removeView(it) } catch (e: Exception) {} }; picker = null }
        }
        val lp = WindowManager.LayoutParams(dm.widthPixels, dm.heightPixels,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        picker = p; try { wm.addView(p, lp) } catch (e: Exception) { status = "Frame overlay error: ${e.message}" }
    }
    private fun showMove() {
        val f = fen ?: run { status = "Нет FEN — подожди или задай рамку"; return }
        status = "Думаю..."
        engine?.analyze(f, 900) { mv -> if (mv.length >= 4 && mv != "(none)") { best = mv; drawArrow(mv); status = "Ход: ${mv.uppercase()}" } else status = "Нет хода" }
    }
    private fun autoMove() {
        val mv = best ?: run { status = "Сначала «Ход?»"; return }
        val fr = frame ?: run { status = "Задань рамку"; return }
        val a = sqCenter(fr, mv.substring(0, 2)); val b = sqCenter(fr, mv.substring(2, 4))
        ChessAccessibilityService.instance?.drag(a.x, a.y, b.x, b.y); status = "Выполнен ${mv.uppercase()}"
    }
    private fun loop() {
        try {
            val img = ir?.acquireLatestImage()
            if (img != null) {
                val fr = frame
                if (fr != null) {
                    val bmp = Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888)
                    val pl = img.planes[0]; val buf = pl.buffer
                    val rowStride = pl.rowStride; val pix = IntArray(img.width)
                    for (y in 0 until img.height) {
                        buf.position(y * rowStride)
                        for (x in 0 until img.width) { val b0 = buf.get().toInt() and 0xFF; val b1 = buf.get().toInt() and 0xFF; val b2 = buf.get().toInt() and 0xFF; val b3 = buf.get().toInt() and 0xFF; pix[x] = (b3 shl 24) or (b0 shl 16) or (b1 shl 8) or b2 }
                        bmp.setPixels(pix, 0, img.width, 0, y, img.width, 1)
                    }
                    img.close()
                    val f = recognize(bmp, fr)
                    if (f != null && f != lastFen) { lastFen = f; fen = f; if (auto) { status = "Авто: думаю..."; engine?.analyze(f, 900) { mv -> if (mv.length >= 4 && mv != "(none)") { best = mv; drawArrow(mv); status = "Ход: ${mv.uppercase()}" } } } }
                } else img.close()
            }
        } catch (e: Exception) {}
        h.postDelayed(Runnable { loop() }, 700)
    }
    private fun recognize(bmp: Bitmap, fr: RectF): String? {
        val cw = fr.width() / 8f; val ch = fr.height() / 8f
        val board = Array(8) { CharArray(8) { '.' } }
        for (r in 0 until 8) for (c in 0 until 8) {
            val x0 = (fr.left + c * cw).toInt(); val y0 = (fr.top + r * ch).toInt()
            val w = cw.toInt(); val ht = ch.toInt()
            if (x0 + w > bmp.width || y0 + ht > bmp.height) return null
            val px = IntArray(w * ht); bmp.getPixels(px, 0, w, x0, y0, w, ht)
            var dark = 0; var light = 0; var sum = 0
            for (p in px) { val l = (Color.red(p) + Color.green(p) + Color.blue(p)) / 3; sum += l; if (l < 70) dark++; else if (l > 150) light++ }
            val mean = sum / px.size
            val blob = Math.max(dark, light)
            if (blob > px.size * 0.18 && Math.abs(mean - (if (light > dark) 200 else 90)) > 25) {
                val isWhite = light > dark * 1.3
                val piece = when {
                    blob < px.size * 0.30 -> 'p'
                    blob < px.size * 0.42 -> if ((c + r) % 2 == 0) 'n' else 'b'
                    blob < px.size * 0.55 -> 'r'
                    blob < px.size * 0.68 -> 'q'
                    else -> 'k'
                }
                board[r][c] = if (isWhite) piece.uppercaseChar() else piece.lowercaseChar()
            }
        }
        val sb = StringBuilder()
        for (r in 0 until 8) { var e = 0; for (c in 0 until 8) { if (board[r][c] == '.') e++ else { if (e > 0) { sb.append(e); e = 0 }; sb.append(board[r][c]) } }; if (e > 0) sb.append(e); if (r < 7) sb.append('/') }
        val all = board.flatMap { it.toList() }
        if (!all.contains('K') || !all.contains('k')) return null
        return sb.toString() + " w - - 0 1"
    }
    private fun sqCenter(fr: RectF, sq: String): PointF {
        val f = sq[0] - 'a'; val r = 7 - (sq[1] - '1')
        return PointF(fr.left + (f + 0.5f) * fr.width() / 8f, fr.top + (r + 0.5f) * fr.height() / 8f)
    }
    private fun drawArrow(mv: String) { val fr = frame ?: return; arrow?.setArrow(sqCenter(fr, mv.substring(0, 2)), sqCenter(fr, mv.substring(2, 4)), Color.parseColor("#A855F7")); arrow?.invalidate() }
    override fun onDestroy() { try { arrow?.let { wm.removeView(it) }; picker?.let { wm.removeView(it) } } catch (e: Exception) {}; vd?.release(); mp?.stop(); engine?.quit(); status = "Остановлен"; super.onDestroy() }
}
class FramePicker(ctx: Context, val cb: (Float, Float) -> Unit) : View(ctx) {
    override fun onTouchEvent(e: MotionEvent): Boolean { if (e.action == MotionEvent.ACTION_DOWN) { cb(e.rawX, e.rawY); return true }; return false }
}
class ArrowView(ctx: Context) : View(ctx) {
    private var a: PointF? = null; private var b: PointF? = null; private var col = Color.parseColor("#A855F7")
    fun setArrow(from: PointF, to: PointF, c: Int) { a = from; b = to; col = c }
    fun clear() { a = null; b = null }
    override fun onDraw(cv: Canvas) { val p = a ?: return; val q = b ?: return
        val pa = Paint().apply { color = col; strokeWidth = 14f; strokeCap = Paint.Cap.ROUND; isAntiAlias = true }
        cv.drawLine(p.x, p.y, q.x, q.y, pa)
        val ang = Math.atan2((q.y - p.y).toDouble(), (q.x - p.x).toDouble()); val hd = 40f
        val p1 = PointF((q.x - hd * Math.cos(ang - 0.5f)).toFloat(), (q.y - hd * Math.sin(ang - 0.5f)).toFloat())
        val p2 = PointF((q.x - hd * Math.cos(ang + 0.5f)).toFloat(), (q.y - hd * Math.sin(ang + 0.5f)).toFloat())
        cv.drawPath(Path().apply { moveTo(q.x, q.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); close() }, Paint().apply { color = col; style = Paint.Style.FILL })
    }
}
