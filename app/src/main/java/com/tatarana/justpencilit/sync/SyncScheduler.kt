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
import com.tatarana.justpencilit.data.MemoRepository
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

    /**
     * Fitas já entregues esperando a transcrição: volta logo para buscar o
     * texto, em vez de esperar a rodada periódica de 15 min. Espaça com o
     * tempo, para não gastar bateria se o iPad estiver fechado: a cada 1 min
     * nos primeiros 10 min, a cada 5 min até 1 h, e depois só a periódica.
     */
    suspend fun followUpIfWaiting(memos: MemoRepository, now: Long = System.currentTimeMillis()) {
        val since = memos.awaitingTranscriptionSince() ?: return
        val delaySeconds = followUpDelaySeconds(now - since) ?: return
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(needsNetwork)
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .build()
        // APPEND_OR_REPLACE: quem chama costuma ser o próprio worker desta fila,
        // ainda rodando. KEEP ignoraria o pedido (a fila não está vazia) e a
        // volta pararia na primeira; assim, a próxima entra depois desta.
        workManager.enqueueUniqueWork(FOLLOW_UP, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    fun cancelAll() {
        workManager.cancelUniqueWork(PERIODIC)
        workManager.cancelUniqueWork(SOON)
        workManager.cancelUniqueWork(FOLLOW_UP)
    }

    private companion object {
        const val PERIODIC = "sync-periodic"
        const val SOON = "sync-soon"
        const val FOLLOW_UP = "sync-follow-up"
    }
}

/** Quanto esperar para buscar de novo a transcrição, pela idade da espera; null = deixa pra periódica. */
internal fun followUpDelaySeconds(waitingMs: Long): Long? = when {
    waitingMs < 10 * 60_000L -> 60
    waitingMs < 60 * 60_000L -> 300
    else -> null
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        if (!container.pairingStore.isPaired) return Result.success()
        val status = container.syncManager.syncNow()
        container.syncScheduler.followUpIfWaiting(container.memoRepository)
        return when (status) {
            // Caiu a rede no meio: o WorkManager tenta de novo, com espera crescente.
            SyncStatus.Unreachable -> Result.retry()
            // Erro de verdade (pareamento desfeito, versão nova): não adianta
            // insistir; aparece na tela quando a pessoa abrir o app.
            else -> Result.success()
        }
    }
}
