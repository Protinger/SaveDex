package com.savedex.core.data.backup

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.savedex.core.domain.usecase.AutoBackupUseCase
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

/** Periodic local backup. Never loads the save editor. */
@HiltWorker
class AutoBackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val autoBackup: AutoBackupUseCase,
    private val cloud: CloudBackup,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result =
        try {
            // Unreadable games are retried at the next period, not in a tight loop.
            autoBackup()
            cloud.request()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.retry()
        }
}
