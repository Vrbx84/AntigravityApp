package com.alam.antigravity.automation

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import com.alam.antigravity.AntigravityApplication
import com.alam.antigravity.agent.AgentCallbacks
import com.alam.antigravity.agent.ApprovalDecision
import com.alam.antigravity.data.prefs.AutomationItem
import com.alam.antigravity.llm.ConversationRecord
import com.alam.antigravity.llm.MessageRecord
import com.alam.antigravity.llm.ModelSlot
import com.alam.antigravity.llm.StreamUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.UUID

data class AutomationRunRecord(
    val id: String = UUID.randomUUID().toString(),
    val automationId: String,
    val title: String,
    val status: String, // "ok" | "error"
    val summary: String,
    val conversationId: String = "",
    val durationMs: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Native Android JobScheduler-based periodic Automation runner (zero extra Maven deps).
 * Persists across reboots; unattended runs strictly deny mutating file/shell/MCP writes.
 */
object AutomationScheduler {
    private const val EXTRA_AUTO_ID = "automation_id"

    val intervalOptions: List<Pair<Int, String>> = listOf(
        0 to "Manual",
        15 to "Every 15m",
        60 to "Every 1h",
        360 to "Every 6h",
        720 to "Every 12h",
        1440 to "Daily (24h)"
    )

    fun jobIdFor(automationId: String): Int = 40_000 + (automationId.hashCode() and 0x7FFF)

    fun syncAll(context: Context, items: List<AutomationItem>) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        val wantedIds = items.filter { it.enabled && it.intervalMinutes >= 15 }.map { jobIdFor(it.id) }.toSet()

        scheduler.allPendingJobs.forEach { job ->
            if (job.id in 40_000..72_767 && job.id !in wantedIds) {
                scheduler.cancel(job.id)
            }
        }
        items.forEach { item ->
            if (item.enabled && item.intervalMinutes >= 15) {
                schedule(context, item)
            } else {
                scheduler.cancel(jobIdFor(item.id))
            }
        }
    }

    fun schedule(context: Context, item: AutomationItem): Boolean {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        val jobId = jobIdFor(item.id)
        if (!item.enabled || item.intervalMinutes < 15) {
            scheduler.cancel(jobId)
            return false
        }
        val periodMs = item.intervalMinutes.coerceAtLeast(15).toLong() * 60_000L
        val extras = PersistableBundle().apply {
            putString(EXTRA_AUTO_ID, item.id)
        }
        val info = JobInfo.Builder(jobId, ComponentName(context, AutomationJobService::class.java))
            .setPeriodic(periodMs)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .setExtras(extras)
            .build()
        return scheduler.schedule(info) == JobScheduler.RESULT_SUCCESS
    }

    fun cancel(context: Context, automationId: String) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
        scheduler.cancel(jobIdFor(automationId))
    }

    fun extractAutomationId(params: JobParameters): String? =
        params.extras.getString(EXTRA_AUTO_ID)
}

class AutomationJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters): Boolean {
        val autoId = AutomationScheduler.extractAutomationId(params)
        if (autoId.isNullOrBlank()) {
            jobFinished(params, false)
            return false
        }
        val app = application as AntigravityApplication
        val item = app.settings.state.value.automations.firstOrNull { it.id == autoId && it.enabled }
        if (item == null) {
            jobFinished(params, false)
            return false
        }

        serviceScope.launch {
            val t0 = System.currentTimeMillis()
            val conv = ConversationRecord(
                title = "[Auto] ${item.title}".take(48)
            )
            app.db.upsertConversation(conv)
            val userMsg = MessageRecord(conversationId = conv.id, role = "user", content = item.prompt)
            app.db.upsertMessage(userMsg)

            val snap = app.settings.state.value
            val result = runCatching {
                app.agent.run(
                    slot = ModelSlot.MAIN,
                    settings = snap,
                    workspaceId = "default",
                    initialHistory = listOf(userMsg),
                    allowUnattendedWrite = false,
                    callbacks = AgentCallbacks(
                        onTargetSelected = { _, _ -> },
                        onStreamReset = {},
                        onStreamDelta = {},
                        onStreamReasoning = {},
                        onToolTraceAdded = { tr -> app.db.upsertToolTrace(conv.id, tr) },
                        onToolTraceUpdated = { tr -> app.db.upsertToolTrace(conv.id, tr) },
                        onFileChanged = { ch -> app.db.upsertFileChange(conv.id, ch) },
                        onArtifactCreated = { art -> app.db.upsertArtifact(conv.id, art) },
                        requestApproval = { ApprovalDecision.DENY }
                    )
                )
            }.getOrElse { StreamUpdate.Failed(it.message ?: "Background job error") }

            val duration = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            val ok = result is StreamUpdate.Completed
            val body = when (result) {
                is StreamUpdate.Completed -> result.fullText.ifBlank { "(Empty response)" }
                is StreamUpdate.Failed -> result.message
                else -> "Unexpected end"
            }

            app.db.upsertMessage(
                MessageRecord(
                    conversationId = conv.id,
                    role = "assistant",
                    content = body,
                    providerName = (result as? StreamUpdate.Completed)?.providerName.orEmpty(),
                    modelId = (result as? StreamUpdate.Completed)?.modelId.orEmpty(),
                    tokensIn = (result as? StreamUpdate.Completed)?.promptTokens ?: 0,
                    tokensOut = (result as? StreamUpdate.Completed)?.completionTokens ?: 0,
                    latencyMs = duration,
                    isError = !ok
                )
            )
            app.db.touchConversation(conv.id)
            app.settings.markAutomationRun(item.id)
            app.db.insertAutomationRun(
                AutomationRunRecord(
                    automationId = item.id,
                    title = item.title,
                    status = if (ok) "ok" else "error",
                    summary = body.replace('\n', ' ').take(180),
                    conversationId = conv.id,
                    durationMs = duration
                )
            )
            if (snap.notifyAgentDone) {
                NotificationHelper.postCompletion(
                    context = applicationContext,
                    notificationId = AutomationScheduler.jobIdFor(item.id),
                    title = "Automation: ${item.title}",
                    body = body.replace('\n', ' ').take(240),
                    playSound = snap.notifySounds
                )
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        return true
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
