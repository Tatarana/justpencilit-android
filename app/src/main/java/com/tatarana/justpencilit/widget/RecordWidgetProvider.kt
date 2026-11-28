package com.tatarana.justpencilit.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.tatarana.justpencilit.MainActivity
import com.tatarana.justpencilit.R
import com.tatarana.justpencilit.appContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Widget "Gravar ideia": um toque abre a Caderneta já gravando (a mesma ação
 * do atalho do ícone e do bloco das Configurações rápidas) e mostra quantas
 * fitas ainda esperam pra ir pro iPad.
 *
 * Não tem atualização periódica: o [com.tatarana.justpencilit.AppContainer]
 * chama [refresh] sempre que a contagem de pendentes muda.
 */
class RecordWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        // Ler o banco não pode travar o broadcast: goAsync segura o receiver
        // vivo até a contagem chegar.
        val pending = goAsync()
        scope.launch {
            try {
                val count = context.appContainer.memoRepository.pendingCountNow()
                render(context, manager, appWidgetIds, count)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Redesenha todos os widgets com a contagem atual. */
        fun refresh(context: Context, pendingCount: Int) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RecordWidgetProvider::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids, pendingCount)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, pendingCount: Int) {
            val record = PendingIntent.getActivity(
                context,
                REQUEST_RECORD,
                Intent(context, MainActivity::class.java)
                    .setAction(MainActivity.ACTION_RECORD)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val status = when {
                pendingCount > 0 ->
                    context.resources.getQuantityString(R.plurals.widget_status_pending, pendingCount, pendingCount)
                context.appContainer.pairingStore.isPaired -> context.getString(R.string.widget_status_synced)
                else -> context.getString(R.string.widget_status_empty)
            }
            val views = RemoteViews(context.packageName, R.layout.widget_record).apply {
                setOnClickPendingIntent(R.id.widget_root, record)
                setTextViewText(R.id.widget_status, status)
            }
            manager.updateAppWidget(ids, views)
        }

        private const val REQUEST_RECORD = 1
    }
}
