package com.pocketboot.app

import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class EngineUpdateUiState {
    UPDATE_AVAILABLE,
    MISSING,
    UP_TO_DATE,
    CHECK_NEEDED
}

object ShellUtils {

    fun shellQuote(value: String): String = ShellSafety.shellQuote(value)

    fun nowTs(): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())

    /**
     * Pure-JVM helper determining the Multi-Boot Engine Settings action state.
     * Hides the Update button completely when the installed version is already >= latest remote.
     */
    fun resolveEngineUpdateState(
        installedReady: Boolean,
        installedVersion: String,
        latestRemoteVersion: String
    ): EngineUpdateUiState {
        if (!installedReady) return EngineUpdateUiState.MISSING
        if (latestRemoteVersion.isBlank()) return EngineUpdateUiState.CHECK_NEEDED
        return if (AppUpdateChecker.compareSemVer(latestRemoteVersion, installedVersion) > 0) {
            EngineUpdateUiState.UPDATE_AVAILABLE
        } else {
            EngineUpdateUiState.UP_TO_DATE
        }
    }

    /**
     * Executes a root script in an isolated global-namespace `su -mm -c sh` process
     * (matching libsu's FLAG_MOUNT_MASTER namespace) with a hard wall-clock timeout.
     * Falls back to `su -c sh` only if `su` rejects `-mm`.
     * Prevents hung FUSE/ntfs-3g/mount/losetup calls from deadlocking libsu's shared shell
     * and ensures mounts created here are visible to `Shell.cmd(...)` and vice versa.
     */
    fun runRootWithTimeout(
        script: String,
        timeoutSec: Long = 10L
    ): Pair<Boolean, List<String>> {
        val first = runRootWithArgs(listOf("su", "-mm", "-c", "sh"), script, timeoutSec)
        // If `su` itself doesn't understand `-mm`, retry once with plain `su -c sh`.
        if (!first.first) {
            val joined = first.second.joinToString(" ").lowercase(Locale.ROOT)
            if (joined.contains("invalid option") || joined.contains("unrecognized option") || joined.contains("usage: su")) {
                return runRootWithArgs(listOf("su", "-c", "sh"), script, timeoutSec)
            }
        }
        return first
    }

    private fun runRootWithArgs(
        cmdArgs: List<String>,
        script: String,
        timeoutSec: Long
    ): Pair<Boolean, List<String>> {
        var proc: Process? = null
        return runCatching {
            val p = ProcessBuilder(cmdArgs).redirectErrorStream(true).start()
            proc = p
            val outLines = Collections.synchronizedList(mutableListOf<String>())
            val readerThread = Thread {
                runCatching {
                    p.inputStream.bufferedReader(Charsets.UTF_8).useLines { seq ->
                        seq.forEach { line ->
                            if (outLines.size < 2000) outLines.add(line)
                        }
                    }
                }
            }.apply { isDaemon = true; start() }
            runCatching {
                p.outputStream.bufferedWriter(Charsets.UTF_8).use { w ->
                    w.write(script)
                    w.write("\nexit\n")
                    w.flush()
                }
            }
            val finished = p.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                p.destroyForcibly()
                return@runCatching false to listOf("TIMEOUT after ${timeoutSec}s")
            }
            readerThread.join(1000L)
            (p.exitValue() == 0) to outLines.toList()
        }.getOrElse { e ->
            false to listOf(e.message ?: "Root command failed")
        }.also {
            proc?.let { p -> if (p.isAlive) p.destroyForcibly() }
        }
    }
}
