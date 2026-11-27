package com.luelue.hagisk.core.utils

import android.os.SystemClock
import com.luelue.hagisk.core.AppContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Root command executor for the hu relay.
 *
 * The resident daemon only offers one-shot execution (`hu -c <script>`); it has
 * no persistent shell. Every call below therefore runs in its own root shell.
 * That also means a dead daemon can never leave a shared shell in a broken
 * state: the previous libsu + FIFO bridge did exactly that and froze every tab
 * forever once the persistent shell died.
 */
object RootSh {

    data class Result(val code: Int, val out: List<String>) {
        val success get() = code == 0
        val text get() = out.joinToString("\n")
    }

    // hu -c starts a clean /system/bin/sh; put the daemon client on PATH so
    // `hagisk ...` resolves from every caller.
    private const val PRELUDE = "export PATH=/dev/.hagisk:/system/bin:/system/xbin:\$PATH\ncd /\n"

    private const val DEFAULT_TIMEOUT = 15_000L
    private const val FAIL_COOLDOWN = 5_000L

    @Volatile private var binCache: String? = null
    @Volatile private var failUntil = 0L

    val available: Boolean get() = resolveBin() != null

    /** Called after the daemon was (re)started so the next call probes again. */
    fun invalidate() {
        failUntil = 0L
        binCache = null
    }

    fun resolveBin(): String? {
        binCache?.let { if (File(it).canExecute()) return it }
        val candidates = ArrayList<String>(3)
        candidates.add("/dev/.hagisk_dev/hu")
        runCatching {
            candidates.add(File(AppContext.applicationInfo.nativeLibraryDir, "libhu.so").absolutePath)
        }
        candidates.add("/dev/.hagisk/suu")
        val found = candidates.firstOrNull {
            runCatching { File(it).canExecute() }.getOrDefault(false)
        }
        binCache = found
        return found
    }

    /**
     * Blocks the calling thread. Prefer [execSuspend] outside of IO threads.
     * [onLine] is invoked from the reader thread while output streams in.
     */
    fun exec(
        script: String,
        timeoutMs: Long = DEFAULT_TIMEOUT,
        onLine: ((String) -> Unit)? = null
    ): Result {
        if (SystemClock.elapsedRealtime() < failUntil)
            return Result(127, emptyList())

        val bin = resolveBin() ?: run {
            failUntil = SystemClock.elapsedRealtime() + FAIL_COOLDOWN
            return Result(127, emptyList())
        }

        val proc = try {
            ProcessBuilder(bin, "-c", PRELUDE + script)
                .redirectErrorStream(true)
                .start()
        } catch (e: Exception) {
            failUntil = SystemClock.elapsedRealtime() + FAIL_COOLDOWN
            return Result(127, emptyList())
        }

        val lines = mutableListOf<String>()
        val reader = Thread {
            runCatching {
                proc.inputStream.bufferedReader().useLines { seq ->
                    seq.forEach { line ->
                        synchronized(lines) { lines.add(line) }
                        onLine?.invoke(line)
                    }
                }
            }
        }.apply {
            isDaemon = true
            start()
        }

        val finished = runCatching {
            proc.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
        }.getOrDefault(false)
        if (!finished) {
            runCatching { proc.destroyForcibly() }
        }
        reader.join(2000)

        val code = if (finished) {
            runCatching { proc.exitValue() }.getOrDefault(127)
        } else {
            124
        }
        val snapshot = synchronized(lines) { lines.toList() }
        if (code == 124 || (code == 127 && snapshot.isEmpty())) {
            failUntil = SystemClock.elapsedRealtime() + FAIL_COOLDOWN
        }
        return Result(code, snapshot)
    }

    suspend fun execSuspend(
        script: String,
        timeoutMs: Long = DEFAULT_TIMEOUT
    ): Result = withContext(Dispatchers.IO) { exec(script, timeoutMs) }

    /** Fire-and-forget for UI callbacks (toggles, denylist edits, reboot). */
    fun execDetached(script: String, timeoutMs: Long = DEFAULT_TIMEOUT) {
        Thread { exec(script, timeoutMs) }.apply {
            isDaemon = true
            start()
        }
    }
}
