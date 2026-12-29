package com.chessassist
import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
class StockfishEngine(ctx: Context) {
    private var proc: Process? = null
    private var out: OutputStreamWriter? = null
    private var reader: BufferedReader? = null
    @Volatile private var pending: ((String) -> Unit)? = null
    @Volatile private var ready = false
    @Volatile private var queuedFen: String? = null
    @Volatile private var queuedMs = 800
    var onStatus: ((String) -> Unit)? = null
    init {
        Thread {
            try {
                val f = File(ctx.filesDir, "stockfish")
                if (!f.exists() || f.length() < 1000000L) {
                    onStatus?.invoke("Загрузка движка...")
                    val url = URL("https://github.com/Armansh32/chessassist/releases/download/v1/stockfish")
                    val c = url.openConnection() as HttpURLConnection
                    c.connectTimeout = 15000; c.readTimeout = 30000
                    c.instanceFollowRedirects = true
                    val tmp = File(ctx.filesDir, "stockfish.tmp")
                    c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                    c.disconnect()
                    if (tmp.renameTo(f)) f.setExecutable(true, false)
                    onStatus?.invoke("Движок готов")
                } else {
                    f.setExecutable(true, false)
                    onStatus?.invoke("Движок готов")
                }
                if (f.exists() && f.length() > 1000000L) {
                    proc = ProcessBuilder(f.absolutePath).redirectErrorStream(true).start()
                    out = OutputStreamWriter(proc!!.outputStream)
                    reader = BufferedReader(InputStreamReader(proc!!.inputStream))
                    Thread {
                        reader!!.forEachLine { line ->
                            if (line.startsWith("bestmove")) { val mv = line.split(" ").getOrNull(1) ?: ""; val cb = pending; pending = null; cb?.invoke(mv) }
                        }
                    }.start()
                    send("uci"); send("setoption name Threads value 2"); send("setoption name Hash value 64"); send("isready")
                    ready = true
                    val qf = queuedFen
                    if (qf != null) { queuedFen = null; doAnalyze(qf, queuedMs) }
                } else {
                    onStatus?.invoke("Ошибка движка")
                }
            } catch (e: Exception) { onStatus?.invoke("Ошибка загрузки: ${e.message}") }
        }.start()
    }
    private fun send(c: String) { try { out!!.write("$c\n"); out!!.flush() } catch (e: Exception) {} }
    private fun doAnalyze(fen: String, ms: Int) { send("position fen $fen"); send("go movetime $ms") }
    fun analyze(fen: String, ms: Int = 800, cb: (String) -> Unit) {
        if (ready) { pending = cb; doAnalyze(fen, ms) }
        else { pending = cb; queuedFen = fen; queuedMs = ms; onStatus?.invoke("Ждём движок...") }
    }
    fun quit() { try { send("quit"); proc?.destroy() } catch (e: Exception) {} }
}
