package com.savedex.core.data.backup

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Sends the latest library to the user's cloud. Never loads the save editor. */
@HiltWorker
class CloudBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val cloud: CloudBackup,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val outcome = cloud.copy(force = false)
        val again = outcome == CloudBackup.Outcome.Failed && cloud.state.value.error == CloudError.Failed
        // After a few tries it waits for the next change, or for the next automatic backup.
        return if (again && runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
    }

    private companion object {
        const val MAX_RETRIES = 4
    }
}
