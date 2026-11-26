package com.tatarana.justpencilit.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Cópia SÓ DE LEITURA de uma seção de caderno do iPad, recebida na
 * sincronização. Serve pra etiquetar fitas ("Caderno : Seção") e, na fase 2,
 * pra estante de leitura. O celular nunca cria nem edita seções.
 */
@Entity(tableName = "snapshot_sections")
data class SnapshotSection(
    @PrimaryKey val id: String,
    val notebookId: String,
    val notebookTitle: String,
    val title: String,
    val order: Int,
    val notebookColor: NotebookColor,
) {
    val displayName: String get() = "$notebookTitle : $title"
}
