package com.alam.antigravity.agent

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

enum class ShellBackend(val label: String, val subtitle: String) {
    SANDBOX_SH("Sandbox sh", "Built-in app workspace shell (/system/bin/sh)"),
    TERMUX_INTENT("Termux", "Launches command in Termux via RUN_COMMAND"),
    SHIZUKU_RISH("Shizuku rish", "Runs via exported rish binary if present");

    companion object {
        fun fromName(name: String?): ShellBackend =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SANDBOX_SH
    }
}

data class ShellResult(
    val command: String,
    val backend: ShellBackend,
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val durationMs: Long,
    val launchedExternally: Boolean = false
) {
    val isOk: Boolean get() = exitCode == 0

    fun formattedOutput(): String = buildString {
        if (stdout.isNotBlank()) append(stdout.trimEnd())
        if (stderr.isNotBlank()) {
            if (isNotEmpty()) append("\n")
            append("[stderr]\n").append(stderr.trimEnd())
        }
        if (isEmpty()) append("(no output)")
    }
}

/**
 * Safe, zero-root shell bridge supporting 3 backends:
 * 1) SANDBOX_SH — isolated project workspace shell (/system/bin/sh)
 * 2) TERMUX_INTENT — hands off to Termux RUN_COMMAND (if installed & allowed)
 * 3) SHIZUKU_RISH — invokes rish if user provides path / exports binary into filesDir/bin/rish
 *
 * Security invariant: Network Secrets and API keys are NEVER injected into process environment.
 */
class ShellBridge(
    private val context: Context,
    private val workspace: WorkspaceStore
) {
    private val appContext = context.applicationContext

    fun isTermuxInstalled(): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.packageManager.getPackageInfo("com.termux", PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            appContext.packageManager.getPackageInfo("com.termux", 0)
        }
        true
    }.getOrDefault(false)

    fun findRishBinary(customPath: String = ""): File? {
        val candidates = buildList {
            if (customPath.isNotBlank()) add(File(customPath.trim()))
            add(File(appContext.filesDir, "bin/rish"))
            add(File("/data/local/tmp/rish"))
        }
        return candidates.firstOrNull { it.exists() && it.isFile }
    }

    suspend fun execute(
        backend: ShellBackend,
        workspaceId: String,
        command: String,
        safeEnvVars: Map<String, String> = emptyMap(),
        customRishPath: String = "",
        timeoutSec: Int = 15
    ): ShellResult = withContext(Dispatchers.IO) {
        val cleanCmd = command.trim()
        val t0 = System.currentTimeMillis()
        if (cleanCmd.isEmpty()) {
            return@withContext ShellResult(cleanCmd, backend, 1, "", "Command cannot be empty.", 0L)
        }

        when (backend) {
            ShellBackend.SANDBOX_SH -> runLocalProcess(
                cmd = arrayOf("/system/bin/sh", "-c", cleanCmd),
                workDir = workspace.getWorkspaceDir(workspaceId),
                safeEnvVars = safeEnvVars,
                commandLabel = cleanCmd,
                backend = backend,
                timeoutSec = timeoutSec,
                t0 = t0
            )
            ShellBackend.SHIZUKU_RISH -> {
                val rish = findRishBinary(customRishPath)
                    ?: return@withContext ShellResult(
                        command = cleanCmd,
                        backend = backend,
                        exitCode = 127,
                        stdout = "",
                        stderr = "rish binary not found. Export rish + rish_shizuku.dex from Shizuku to ${appContext.filesDir.absolutePath}/bin/rish (or set a custom path in Settings → Permissions).",
                        durationMs = System.currentTimeMillis() - t0
                    )
                if (!rish.canExecute()) runCatching { rish.setExecutable(true) }
                runLocalProcess(
                    cmd = arrayOf(rish.absolutePath, "-n", "-T", timeoutSec.toString(), "-c", cleanCmd),
                    workDir = workspace.getWorkspaceDir(workspaceId),
                    safeEnvVars = emptyMap(),
                    commandLabel = cleanCmd,
                    backend = backend,
                    timeoutSec = timeoutSec + 3,
                    t0 = t0
                )
            }
            ShellBackend.TERMUX_INTENT -> launchTermux(cleanCmd, t0)
        }
    }

    private fun runLocalProcess(
        cmd: Array<String>,
        workDir: File,
        safeEnvVars: Map<String, String>,
        commandLabel: String,
        backend: ShellBackend,
        timeoutSec: Int,
        t0: Long
    ): ShellResult {
        return runCatching {
            val pb = ProcessBuilder(*cmd)
                .directory(workDir)
            if (safeEnvVars.isNotEmpty()) {
                val env = pb.environment()
                safeEnvVars.forEach { (k, v) ->
                    if (k.matches(Regex("[A-Za-z_][A-Za-z0-9_]*"))) {
                        env[k] = v
                    }
                }
            }
            val proc = pb.start()
            val outBuf = StringBuilder()
            val errBuf = StringBuilder()

            val outThread = Thread {
                runCatching {
                    proc.inputStream.bufferedReader().use { reader ->
                        val arr = CharArray(1024)
                        while (outBuf.length < MAX_OUTPUT_CHARS) {
                            val n = reader.read(arr)
                            if (n <= 0) break
                            val keep = (MAX_OUTPUT_CHARS - outBuf.length).coerceAtMost(n)
                            outBuf.append(arr, 0, keep)
                        }
                    }
                }
            }
            val errThread = Thread {
                runCatching {
                    proc.errorStream.bufferedReader().use { reader ->
                        val arr = CharArray(1024)
                        while (errBuf.length < MAX_OUTPUT_CHARS) {
                            val n = reader.read(arr)
                            if (n <= 0) break
                            val keep = (MAX_OUTPUT_CHARS - errBuf.length).coerceAtMost(n)
                            errBuf.append(arr, 0, keep)
                        }
                    }
                }
            }
            outThread.start()
            errThread.start()

            val finished = proc.waitFor(timeoutSec.toLong(), TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                outThread.join(300)
                errThread.join(300)
                return@runCatching ShellResult(
                    command = commandLabel,
                    backend = backend,
                    exitCode = 124,
                    stdout = outBuf.toString(),
                    stderr = (errBuf.toString() + "\n[timed out after ${timeoutSec}s]").trim(),
                    durationMs = System.currentTimeMillis() - t0
                )
            }
            outThread.join(600)
            errThread.join(600)
            ShellResult(
                command = commandLabel,
                backend = backend,
                exitCode = proc.exitValue(),
                stdout = outBuf.toString(),
                stderr = errBuf.toString(),
                durationMs = System.currentTimeMillis() - t0
            )
        }.getOrElse { err ->
            ShellResult(
                command = commandLabel,
                backend = backend,
                exitCode = 1,
                stdout = "",
                stderr = err.message ?: err::class.java.simpleName,
                durationMs = System.currentTimeMillis() - t0
            )
        }
    }

    private fun launchTermux(command: String, t0: Long): ShellResult {
        if (!isTermuxInstalled()) {
            return ShellResult(
                command = command,
                backend = ShellBackend.TERMUX_INTENT,
                exitCode = 127,
                stdout = "",
                stderr = "Termux (com.termux) is not installed on this device.",
                durationMs = System.currentTimeMillis() - t0
            )
        }
        return runCatching {
            val intent = Intent("com.termux.RUN_COMMAND").apply {
                setClassName("com.termux", "com.termux.app.RunCommandService")
                putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/sh")
                putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", command))
                putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/com.termux/files/home")
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", false)
                putExtra("com.termux.RUN_COMMAND_SESSION_ACTION", "0")
            }
            appContext.startService(intent)
            ShellResult(
                command = command,
                backend = ShellBackend.TERMUX_INTENT,
                exitCode = 0,
                stdout = "Dispatched to Termux session.\nNote: Ensure 'allow-external-apps=true' is set in ~/.termux/termux.properties.",
                stderr = "",
                durationMs = System.currentTimeMillis() - t0,
                launchedExternally = true
            )
        }.getOrElse { err ->
            ShellResult(
                command = command,
                backend = ShellBackend.TERMUX_INTENT,
                exitCode = 1,
                stdout = "",
                stderr = "Termux launch failed: ${err.message}. Grant Termux RUN_COMMAND permission and set allow-external-apps=true.",
                durationMs = System.currentTimeMillis() - t0
            )
        }
    }

    companion object {
        private const val MAX_OUTPUT_CHARS = 16_000

        private val DESTRUCTIVE_REGEX = Regex(
            """\b(rm\s+-[a-z]*r|mkfs|dd\s+|chmod\s+777|pm\s+uninstall|reboot|shutdown|format)\b""",
            RegexOption.IGNORE_CASE
        )

        fun isPotentiallyDestructive(command: String): Boolean = DESTRUCTIVE_REGEX.containsMatchIn(command)
    }
}
