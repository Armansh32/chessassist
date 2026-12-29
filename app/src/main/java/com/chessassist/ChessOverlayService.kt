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
import android.util.DisplayMetrics
import android.view.*
import android.widget.*
import androidx.core.app.NotificationCompat
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.max

class ChessOverlayService : Service() {
    companion object {
        const val ACTION_START = "start"
        var frame: RectF? = null
        var fen: String? = null
        var best: String? = null
    }
    private lateinit var wm: WindowManager
    private var panel: LinearLayout? = null
    private var arrow: ArrowView? = null
    private var tv: TextView? = null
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
        buildPanel(); buildArrow()
        h.postDelayed(::loop, 800)
    }
    private fun notif() = NotificationCompat.Builder(this, "ch").setContentTitle("Шахматный помощник").setContentText("Работает").setSmallIcon(android.R.drawable.ic_menu_compass).build()
    private fun startFG() {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(NotificationChannel("ch", "Chess", NotificationManager.IMPORTANCE_LOW))
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) else startForeground(1, notif())
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == ACTION_START) {
            startFG()
            val m = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mp = m.getMediaProjection(CaptureRequestActivity.resultCode, CaptureRequestActivity.data!!)
            val dm = DisplayMetrics(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
            ir = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 2)
            vd = mp!!.createVirtualDisplay("cap", dm.widthPixels, dm.heightPixels, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, ir!!.surface, null, null)
        }
        return START_STICKY
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun buildPanel() {
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#E6101418")); setPadding(dp(10), dp(10), dp(10), dp(10)) }
        val lp = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.START; x = 0; y = dp(60) }
        tv = TextView(this).apply { text = "Помощник"; setTextColor(Color.WHITE); textSize = 12f }
        l.addView(tv)
        val rows = listOf(
            listOf("Найти доску" to ::findBoard, "Рамка вручную" to ::manualFrame),
            listOf("Авто" to ::toggleAuto, "Авто-ход" to ::autoMove),
            listOf("Ход?" to ::showMove, "Сброс" to ::reset, "Выход" to ::stopSelf)
        )
        for (row in rows) {
            val r = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            for ((t, fn) in row) {
                val b = Button(this).apply { text = t; setTextColor(Color.WHITE); textSize = 11f; setBackgroundColor(Color.parseColor("#374151")); setOnClickListener { fn() } }
                r.addView(b)
            }
            l.addView(r)
        }
        panel = l; wm.addView(l, lp)
    }
    private fun buildArrow() {
        val dm = DisplayMetrics(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
        arrow = ArrowView(this)
        val lp = WindowManager.LayoutParams(dm.widthPixels, dm.heightPixels,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT)
        wm.addView(arrow, lp)
    }
    private fun findBoard() { setStatus("Тапни 2 угла доски"); manualFrame() }
    private fun manualFrame() {
        pickStep = 0
        val dm = DisplayMetrics(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealMetrics(dm)
        val p = FramePicker(this) { x, y ->
            if (pickStep == 0) { pickA = PointF(x, y); pickStep = 1; setStatus("Тапни правый нижний угол") }
            else { frame = RectF(min(pickA.x, x), min(pickA.y, y), max(pickA.x, x), max(pickA.y, y)); setStatus("Рамка задана"); wm.removeView(p); picker = null }
        }
        val lp = WindowManager.LayoutParams(dm.widthPixels, dm.heightPixels,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        picker = p; wm.addView(p, lp)
    }
    private fun toggleAuto() { auto = !auto; setStatus(if (auto) "Авто ВКЛ" else "Авто выкл") }
    private fun showMove() {
        val f = fen ?: run { setStatus("Нет FEN"); return }
        engine?.analyze(f, 900) { mv -> if (mv.length >= 4 && mv != "(none)") { best = mv; drawArrow(mv); setStatus("Ход: ${mv.uppercase()}") } }
    }
    private fun autoMove() {
        val mv = best ?: run { setStatus("Сначала «Ход?»"); return }
        val fr = frame ?: run { setStatus("Задань рамку"); return }
        val a = sqCenter(fr, mv.substring(0, 2)); val b = sqCenter(fr, mv.substring(2, 4))
        ChessAccessibilityService.instance?.drag(a.x, a.y, b.x, b.y); setStatus("Выполнен ${mv.uppercase()}")
    }
    private fun reset() { fen = null; best = null; arrow?.clear() }
    private fun setStatus(s: String) { h.post { tv?.text = s } }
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
                    if (f != null && f != lastFen) { lastFen = f; fen = f; if (auto) showMove() }
                } else img.close()
            }
        } catch (e: Exception) {}
        h.postDelayed(::loop, 700)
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
            val blob = max(dark, light)
            if (blob > px.size * 0.18 && abs(mean - (if (light > dark) 200 else 90)) > 25) {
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
        val whiteKing = all.contains('K'); val blackKing = all.contains('k')
        if (!whiteKing || !blackKing) return null
        return sb.toString() + " w - - 0 1"
    }
    private fun sqCenter(fr: RectF, sq: String): PointF {
        val f = sq[0] - 'a'; val r = 7 - (sq[1] - '1')
        return PointF(fr.left + (f + 0.5f) * fr.width() / 8f, fr.top + (r + 0.5f) * fr.height() / 8f)
    }
    private fun drawArrow(mv: String) { val fr = frame ?: return; arrow?.setArrow(sqCenter(fr, mv.substring(0, 2)), sqCenter(fr, mv.substring(2, 4)), Color.parseColor("#A855F7")); arrow?.invalidate() }
    override fun onDestroy() { try { panel?.let { wm.removeView(it) }; arrow?.let { wm.removeView(it) }; picker?.let { wm.removeView(it) } } catch (e: Exception) {}; vd?.release(); mp?.stop(); engine?.quit(); super.onDestroy() }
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
