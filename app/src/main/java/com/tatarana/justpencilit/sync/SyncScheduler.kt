package com.tatarana.justpencilit.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tatarana.justpencilit.appContainer
import java.util.concurrent.TimeUnit

/**
 * Sincronização em segundo plano, pelo WorkManager: o sistema escolhe a
 * hora (respeitando bateria e modo soneca) e só roda com internet.
 *
 * - **Periódica**, a cada ~15 min (o mínimo do Android), enquanto houver iPad pareado.
 * - **Logo**, quando algo muda aqui (fita gravada, renomeada, apagada): a
 *   fita sobe assim que houver rede, mesmo com o app fechado.
 */
class SyncScheduler(context: Context) {
    private val workManager = WorkManager.getInstance(context)

    private val needsNetwork = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedulePeriodic() {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(needsNetwork)
            .build()
        workManager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun requestSoon() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(needsNetwork)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // REPLACE: várias edições seguidas viram uma rodada só.
        workManager.enqueueUniqueWork(SOON, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelAll() {
        workManager.cancelUniqueWork(PERIODIC)
        workManager.cancelUniqueWork(SOON)
    }

    private companion object {
        const val PERIODIC = "sync-periodic"
        const val SOON = "sync-soon"
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        if (!container.pairingStore.isPaired) return Result.success()
        return when (container.syncManager.syncNow()) {
            // Caiu a rede no meio: o WorkManager tenta de novo, com espera crescente.
            SyncStatus.Unreachable -> Result.retry()
            // Erro de verdade (pareamento desfeito, versão nova): não adianta
            // insistir; aparece na tela quando a pessoa abrir o app.
            else -> Result.success()
        }
    }
}
