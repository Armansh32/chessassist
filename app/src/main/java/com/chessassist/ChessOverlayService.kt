package com.chessassist
import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.*
import android.widget.*
import androidx.core.app.NotificationCompat

class ChessOverlayService : Service() {
    companion object {
        const val ACTION_START = "start"
        var frame: RectF? = null
        var fen: String? = null
        var best: String? = null
        var status: String = "Остановлен"
        var autoMode = false
    }
    private lateinit var wm: WindowManager
    private var menuView: LinearLayout? = null
    private var arrow: ArrowView? = null
    private var engine: StockfishEngine? = null
    private val h = Handler(Looper.getMainLooper())
    private var mp: MediaProjection? = null
    private var ir: ImageReader? = null
    private var vd: VirtualDisplay? = null
    private var lastFen: String? = null
    private var auto = false
    private var boardFound = false

    override fun onBind(i: Intent?): IBinder? = null
    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        engine = StockfishEngine(this)
        val eng = engine
        if (eng != null) { eng.onStatus = { s: String -> status = s } }
        buildArrow()
        buildMenu()
        status = "Работает"
        h.postDelayed(Runnable { loop() }, 800)
    }
    private fun notif() = NotificationCompat.Builder(this, "ch").setContentTitle("Шахматный помощник").setContentText(status).setSmallIcon(android.R.drawable.ic_menu_compass).build()
    private fun startFG() {
        (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(NotificationChannel("ch", "Chess", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, notif())
    }
    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        when (i?.action) {
            "start" -> startCap()
            "findBoard" -> findBoardAuto()
            "manualFrame" -> startFramePick()
            "auto" -> { auto = !auto; status = if (auto) "Авто ВКЛ" else "Авто ВЫКЛ" }
            "automove" -> autoMove()
            "move" -> showMove()
            "reset" -> { fen = null; best = null; boardFound = false; arrow?.clear(); arrow?.invalidate(); status = "Сброшен" }
            "stop" -> stopSelf()
        }
        return START_STICKY
    }
    private fun startCap() {
        try { startFG() } catch (e: Exception) { status = "FG error: ${e.message}"; return }
        h.postDelayed(Runnable {
            try {
                val m = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                mp = m.getMediaProjection(MainActivity.resultCode, MainActivity.data!!)
                mp?.registerCallback(object : MediaProjection.Callback() {
                    override fun onStop() { status = "Запись остановлена" }
                }, h)
                val dm = resources.displayMetrics
                ir = ImageReader.newInstance(dm.widthPixels, dm.heightPixels, PixelFormat.RGBA_8888, 2)
                vd = mp!!.createVirtualDisplay("cap", dm.widthPixels, dm.heightPixels, dm.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, ir!!.surface, null, null)
                status = "Запись экрана включена"
            } catch (e: Exception) { status = "Cap error: ${e.message}" }
        }, 500)
    }
    private fun buildMenu() { android.util.Log.d("Chess", "buildMenu called")
        val sp = getSharedPreferences("settings", MODE_PRIVATE)
        val menuSize = sp.getInt("menuSize", 100)
        val menuAlpha = sp.getInt("menuAlpha", 52)
        val scale = menuSize / 100f
        val alpha = (menuAlpha * 255 / 100).coerceIn(0, 255)
        menuView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(Color.argb(235, 18, 18, 22)); setStroke(4, Color.parseColor("#A855F7")); cornerRadius = 24f }
            setPadding(20, 20, 20, 20)
        }
        val title = TextView(this).apply {
            text = "♞ Шахматный помощник"
            setTextColor(Color.WHITE)
            textSize = 18f * scale
            setPadding(0, 0, 0, 10)
        }
        menuView?.addView(title)
        val statusTxt = TextView(this).apply {
            text = "Статус: $status"
            setTextColor(Color.LTGRAY)
            textSize = 14f * scale
            setPadding(0, 0, 0, 10)
        }
        menuView?.addView(statusTxt)
        val btnFind = Button(this).apply { text = "Найти доску"; textSize = 14f * scale }
        btnFind.setOnClickListener { findBoardAuto() }
        menuView?.addView(btnFind)
        val btnManual = Button(this).apply { text = "Рамка вручную"; textSize = 14f * scale }
        btnManual.setOnClickListener { startFramePick() }
        menuView?.addView(btnManual)
        val btnAuto = Button(this).apply { text = "Авто: ВЫКЛ"; textSize = 14f * scale }
        btnAuto.setOnClickListener { auto = !auto; btnAuto.text = "Авто: ${if (auto) "ВКЛ" else "ВЫКЛ"}"; status = if (auto) "Авто ВКЛ" else "Авто ВЫКЛ" }
        menuView?.addView(btnAuto)
        val btnAutoMove = Button(this).apply { text = "Авто-ход"; textSize = 14f * scale }
        btnAutoMove.setOnClickListener { autoMove() }
        menuView?.addView(btnAutoMove)
        val btnMove = Button(this).apply { text = "Ход?"; textSize = 14f * scale }
        btnMove.setOnClickListener { showMove() }
        menuView?.addView(btnMove)
        val btnReset = Button(this).apply { text = "Сброс"; textSize = 14f * scale }
        btnReset.setOnClickListener { fen = null; best = null; boardFound = false; arrow?.clear(); arrow?.invalidate(); status = "Сброшен" }
        menuView?.addView(btnReset)
        val btnExit = Button(this).apply { text = "Выход"; textSize = 14f * scale }
        btnExit.setOnClickListener { stopSelf() }
        menuView?.addView(btnExit)
        val dm = resources.displayMetrics
        val lp = WindowManager.LayoutParams(
            (320 * scale).toInt(), (620 * scale).toInt(),
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = 50; lp.y = 100
        wm.addView(menuView, lp)
        h.postDelayed(Runnable { updateStatus(statusTxt) }, 1000)
    }
    private fun updateStatus(txt: TextView) {
        txt.text = "Статус: $status"
        h.postDelayed(Runnable { updateStatus(txt) }, 1000)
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
    private fun findBoardAuto() {
        status = "Ищу доску..."
        val img = ir?.acquireLatestImage()
        if (img == null) { status = "Нет кадра"; return }
        val bmp = Bitmap.createBitmap(img.width, img.height, Bitmap.Config.ARGB_8888)
        val pl = img.planes[0]; val buf = pl.buffer
        val rowStride = pl.rowStride; val pix = IntArray(img.width)
        for (y in 0 until img.height) {
            buf.position(y * rowStride)
            for (x in 0 until img.width) { val b0 = buf.get().toInt() and 0xFF; val b1 = buf.get().toInt() and 0xFF; val b2 = buf.get().toInt() and 0xFF; val b3 = buf.get().toInt() and 0xFF; pix[x] = (b3 shl 24) or (b0 shl 16) or (b1 shl 8) or b2 }
            bmp.setPixels(pix, 0, img.width, 0, y, img.width, 1)
        }
        img.close()
        val fr = detectBoard(bmp)
        if (fr != null) { frame = fr; boardFound = true; status = "Доска найдена" }
        else { status = "Доска не найдена. Попробуй 'Рамка вручную'." }
    }
    private fun detectBoard(bmp: Bitmap): RectF? {
        val w = bmp.width; val h = bmp.height
        val stepX = w / 20; val stepY = h / 20
        var bestScore = 0f; var bestRect: RectF? = null
        for (x in 0 until w - stepX * 8 step stepX) {
            for (y in 0 until h - stepY * 8 step stepY) {
                val cellW = stepX; val cellH = stepY
                var score = 0f
                for (r in 0 until 8) for (c in 0 until 8) {
                    val cx = x + c * cellW + cellW / 2; val cy = y + r * cellH + cellH / 2
                    if (cx >= w || cy >= h) continue
                    val px = bmp.getPixel(cx, cy)
                    val lum = (Color.red(px) + Color.green(px) + Color.blue(px)) / 3
                    val isLight = (r + c) % 2 == 0
                    if ((isLight && lum > 150) || (!isLight && lum < 100)) score += 1f
                }
                if (score > bestScore) { bestScore = score; bestRect = RectF(x.toFloat(), y.toFloat(), (x + 8 * cellW).toFloat(), (y + 8 * cellH).toFloat()) }
            }
        }
        return if (bestScore > 40) bestRect else null
    }
    private fun startFramePick() {
        status = "Тапни левый-верхний угол доски"
        val dm = resources.displayMetrics
        var p: FramePicker? = null
        var pickStep = 0; var pickA = PointF()
        p = FramePicker(this) { x, y ->
            if (pickStep == 0) { pickA = PointF(x, y); pickStep = 1; status = "Тапни правый-нижний угол" }
            else { frame = RectF(Math.min(pickA.x, x), Math.min(pickA.y, y), Math.max(pickA.x, x), Math.max(pickA.y, y)); boardFound = true; status = "Рамка задана"; p?.let { try { wm.removeView(it) } catch (e: Exception) {} } }
        }
        val lp = WindowManager.LayoutParams(dm.widthPixels, dm.heightPixels,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
        try { wm.addView(p, lp) } catch (e: Exception) { status = "Frame overlay error: ${e.message}" }
    }
    private fun showMove() {
        val f = fen ?: run { status = "Нет FEN — задай рамку"; return }
        status = "Думаю..."
        engine?.analyze(f, 900) { mv -> if (mv.length >= 4 && mv != "(none)") { best = mv; drawArrow(mv); status = "Ход: ${mv.uppercase()}" } else status = "Нет хода" }
    }
    private fun autoMove() {
        val mv = best ?: run { status = "Сначала 'Ход?'"; return }
        val fr = frame ?: run { status = "Задань рамку"; return }
        val a = sqCenter(fr, mv.substring(0, 2)); val b = sqCenter(fr, mv.substring(2, 4))
        ChessAccessibilityService.instance?.drag(a.x, a.y, b.x, b.y); status = "Выполнен ${mv.uppercase()}"
    }
    private fun loop() {
        try {
            val img = ir?.acquireLatestImage()
            if (img != null) {
                val fr = frame
                if (fr != null && boardFound) {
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
    private fun drawArrow(mv: String) { val fr = frame ?: return; arrow?.setArrow(sqCenter(fr, mv.substring(0, 2)), sqCenter(fr, mv.substring(2, 4)), Color.parseColor("#A855F7"), mv); arrow?.invalidate() }
    override fun onDestroy() { try { menuView?.let { wm.removeView(it) }; arrow?.let { wm.removeView(it) } } catch (e: Exception) {}; vd?.release(); mp?.stop(); engine?.quit(); status = "Остановлен"; super.onDestroy() }
}
class FramePicker(ctx: Context, val cb: (Float, Float) -> Unit) : View(ctx) {
    private val pts = ArrayList<PointF>()
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) { pts.add(PointF(e.x, e.y)); cb(e.rawX, e.rawY); invalidate(); return true }
        return true
    }
    override fun onDraw(cv: Canvas) {
        cv.drawColor(Color.parseColor("#66000000"))
        val t = Paint().apply { color = Color.WHITE; textSize = 44f; isAntiAlias = true; textAlign = Paint.Align.CENTER }
        cv.drawText(ChessOverlayService.status, width / 2f, 140f, t)
        val tp = Paint().apply { color = Color.parseColor("#A855F7"); style = Paint.Style.FILL }
        for (q in pts) cv.drawCircle(q.x, q.y, 22f, tp)
    }
}
class ArrowView(ctx: Context) : View(ctx) {
    private var a: PointF? = null; private var b: PointF? = null; private var col = Color.parseColor("#A855F7"); private var label = ""
    fun setArrow(from: PointF, to: PointF, c: Int, lbl: String) { a = from; b = to; col = c; label = lbl }
    fun clear() { a = null; b = null; label = "" }
    override fun onDraw(cv: Canvas) { val p = a ?: return; val q = b ?: return
        val pa = Paint().apply { color = col; strokeWidth = 14f; strokeCap = Paint.Cap.ROUND; isAntiAlias = true }
        cv.drawLine(p.x, p.y, q.x, q.y, pa)
        val ang = Math.atan2((q.y - p.y).toDouble(), (q.x - p.x).toDouble()); val hd = 40f
        val p1 = PointF((q.x - hd * Math.cos(ang - 0.5f)).toFloat(), (q.y - hd * Math.sin(ang - 0.5f)).toFloat())
        val p2 = PointF((q.x - hd * Math.cos(ang + 0.5f)).toFloat(), (q.y - hd * Math.sin(ang + 0.5f)).toFloat())
        cv.drawPath(Path().apply { moveTo(q.x, q.y); lineTo(p1.x, p1.y); lineTo(p2.x, p2.y); close() }, Paint().apply { color = col; style = Paint.Style.FILL })
        if (label.isNotEmpty()) { val tp = Paint().apply { color = Color.WHITE; textSize = 36f; isAntiAlias = true; textAlign = Paint.Align.CENTER }; cv.drawText(label.uppercase(), (p.x + q.x) / 2f, (p.y + q.y) / 2f - 20f, tp) }
    }
}
