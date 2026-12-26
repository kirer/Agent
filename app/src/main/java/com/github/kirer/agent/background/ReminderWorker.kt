package com.github.kirer.agent.background

import android.content.Context
import androidx.work.*
import com.github.kirer.agent.AgentApplication
import java.util.concurrent.TimeUnit

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val job = inputData.getString("job") ?: return Result.failure()
        val repository = (applicationContext as AgentApplication).container.repository
        val task = repository.getTask(job) ?: return Result.failure()
        if (task.status == com.github.kirer.agent.domain.TaskStatus.RUNNING) return Result.retry()
        if (task.status != com.github.kirer.agent.domain.TaskStatus.SUCCEEDED) return Result.success()
        // A reminder subtask whose parent task was cancelled must not fire.
        val parent = task.parentJobId?.let { repository.getTask(it) }
        if (parent != null && parent.status == com.github.kirer.agent.domain.TaskStatus.CANCELLED) return Result.success()
        repository.deliverReminder(job, task.goal)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context, job: String, at: Long) {
            val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay((at - System.currentTimeMillis()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
                .setInputData(workDataOf("job" to job)).build()
            WorkManager.getInstance(context).enqueueUniqueWork("reminder-$job", ExistingWorkPolicy.KEEP, request)
                .result.get(10, TimeUnit.SECONDS)
        }
    }
}
