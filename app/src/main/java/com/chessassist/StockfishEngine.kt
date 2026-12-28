package com.chessassist
import android.content.Context
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
class StockfishEngine(ctx: Context) {
    private var proc: Process? = null
    private var out: OutputStreamWriter? = null
    private var reader: BufferedReader? = null
    @Volatile private var pending: ((String) -> Unit)? = null
    init {
        try {
            val f = File(ctx.filesDir, "stockfish")
            if (!f.exists()) ctx.assets.open("stockfish").use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            f.setExecutable(true, false)
            proc = ProcessBuilder(f.absolutePath).redirectErrorStream(true).start()
            out = OutputStreamWriter(proc!!.outputStream)
            reader = BufferedReader(InputStreamReader(proc!!.inputStream))
            Thread {
                reader!!.forEachLine { line ->
                    if (line.startsWith("bestmove")) { val mv = line.split(" ").getOrNull(1) ?: ""; val cb = pending; pending = null; cb?.invoke(mv) }
                }
            }.start()
            send("uci"); send("setoption name Threads value 2"); send("setoption name Hash value 64"); send("isready")
        } catch (e: Exception) { e.printStackTrace() }
    }
    private fun send(c: String) { try { out!!.write("$c\n"); out!!.flush() } catch (e: Exception) {} }
    fun analyze(fen: String, ms: Int = 800, cb: (String) -> Unit) { pending = cb; send("position fen $fen"); send("go movetime $ms") }
    fun quit() { try { send("quit"); proc?.destroy() } catch (e: Exception) {} }
}
