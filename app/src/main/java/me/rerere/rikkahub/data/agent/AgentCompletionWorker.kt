package me.rerere.rikkahub.data.agent

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import me.rerere.rikkahub.data.workflow.WorkflowApiException
import me.rerere.rikkahub.data.workflow.WorkflowRepository
import me.rerere.rikkahub.data.workflow.WorkflowSession
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit
import kotlin.uuid.Uuid

/** Durable fallback when Android reclaims the process and its realtime subscription. */
internal class AgentCompletionWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params), KoinComponent {
    private val workflow by inject<WorkflowRepository>()
    private val repository by inject<AgentRepository>()
    private val conversations by inject<AgentConversationDao>()

    override suspend fun doWork(): Result {
        val session = workflow.session.value ?: return Result.success()
        val id = inputData.getString("conversation") ?: return Result.failure()
        val job = inputData.getString("job") ?: return Result.failure()
        if (inputData.getString("owner") != session.userId || inputData.getString("server") != session.baseUrl) {
            return Result.success()
        }
        if (!conversations.getById(id).isTracking(job)) return Result.success()
        try {
            // Use the same conversation lock and transaction as SSE and manual refresh.
            val updated = repository.syncRemoteJob(session, Uuid.parse(id), job, previous = null)
            if (updated?.isActive == false || !conversations.getById(id).isTracking(job)) return Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is WorkflowApiException && e.statusCode in setOf(401, 403, 404)) return Result.failure()
            Log.w("AgentCompletion", "Unable to reconcile job (${e.javaClass.simpleName})")
        }
        return if (runAttemptCount < 16) Result.retry() else Result.failure()
    }

    companion object {
        fun schedule(context: Context, session: WorkflowSession, id: Uuid, job: String) {
            try {
                val request = OneTimeWorkRequestBuilder<AgentCompletionWorker>()
                    .setInputData(workDataOf(
                        "owner" to session.userId, "server" to session.baseUrl,
                        "conversation" to id.toString(), "job" to job,
                    ))
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInitialDelay(90, TimeUnit.SECONDS)
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 30, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork("agent-completion:$job", ExistingWorkPolicy.KEEP, request)
            } catch (e: Exception) {
                // A scheduler failure must never turn an accepted submission into a failed send.
                Log.w("AgentCompletion", "Unable to schedule recovery", e)
            }
        }
    }
}
