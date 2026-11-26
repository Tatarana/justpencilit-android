package com.tatarana.justpencilit.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.tatarana.justpencilit.MainActivity

/**
 * Bloco "Gravar ideia" nas Configurações rápidas: puxa a gaveta, toca, fala.
 * Abre o app já gravando (o microfone exige que o app esteja na tela pra
 * começar). Com o celular bloqueado, pede o desbloqueio antes — a fitoteca
 * mostra os títulos das fitas, que são conteúdo pessoal.
 */
class RecordTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { openRecorder() } else openRecorder()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openRecorder() {
        val intent = Intent(this, MainActivity::class.java)
            .setAction(MainActivity.ACTION_RECORD)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
