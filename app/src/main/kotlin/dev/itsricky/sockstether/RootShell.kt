package dev.itsricky.sockstether

import java.io.IOException
import java.util.concurrent.TimeUnit

/** Runs shell scripts as root through `su`. Blocking: call from a background thread. */
object RootShell {
    data class Result(val code: Int, val output: String) {
        val ok get() = code == 0
    }

    fun run(script: String, timeoutSec: Long = 20): Result {
        val p = try {
            ProcessBuilder("su", "-c", "sh").redirectErrorStream(true).start()
        } catch (e: IOException) {
            return Result(-1, "su not found")
        }
        return try {
            p.outputStream.bufferedWriter().use { it.write(script); it.write("\nexit\n") }
            val out = StringBuilder()
            val reader = Thread { runCatching { out.append(p.inputStream.bufferedReader().readText()) } }.also { it.start() }
            if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
                p.destroyForcibly()
                reader.join(1000)
                Result(-2, "timed out (is a root permission prompt waiting on screen?)\n$out")
            } else {
                reader.join(2000)
                Result(p.exitValue(), out.toString().trim())
            }
        } catch (e: IOException) {
            p.destroyForcibly()
            Result(-1, e.message ?: "su failed")
        }
    }

    fun hasRoot(): Boolean = run("id", timeoutSec = 30).let { it.ok && "uid=0" in it.output }
}
