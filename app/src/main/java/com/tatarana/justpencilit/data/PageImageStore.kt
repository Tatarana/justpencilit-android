package com.tatarana.justpencilit.data

import android.content.Context
import java.io.File

/**
 * Imagens das páginas da estante, já decifradas, no armazenamento privado do
 * app (criptografado pelo Android, como os áudios).
 *
 * - Caderno guardado offline → `filesDir/pages`: só sai quando a página muda
 *   ou o caderno deixa de ser guardado.
 * - Página só visitada → `cacheDir/pages`: o próprio Android apaga quando
 *   precisar de espaço, e ela é baixada de novo na próxima vez.
 */
class PageImageStore(context: Context) {
    private val pinnedDir = File(context.filesDir, "pages").apply { mkdirs() }
    private val cacheDir = File(context.cacheDir, "pages").apply { mkdirs() }

    /** O arquivo já baixado desta revisão da página, se houver. */
    fun find(page: SnapshotPage): File? =
        listOf(File(pinnedDir, page.imageFileName), File(cacheDir, page.imageFileName)).firstOrNull { it.exists() }

    fun save(page: SnapshotPage, bytes: ByteArray, pinned: Boolean): File {
        val target = File(if (pinned) pinnedDir else cacheDir, page.imageFileName)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeBytes(bytes)
        tmp.renameTo(target)
        return target
    }

    /** Leva para o lugar certo depois de guardar/deixar de guardar o caderno. */
    fun move(page: SnapshotPage, pinned: Boolean) {
        val from = File(if (pinned) cacheDir else pinnedDir, page.imageFileName)
        if (from.exists()) from.renameTo(File(if (pinned) pinnedDir else cacheDir, page.imageFileName))
    }

    /** Apaga as imagens de páginas (ou revisões) que não existem mais. */
    fun retainOnly(pages: Collection<SnapshotPage>) {
        val keep = pages.mapTo(HashSet()) { it.imageFileName }
        for (dir in listOf(pinnedDir, cacheDir)) {
            dir.listFiles()?.forEach { if (it.name !in keep) it.delete() }
        }
    }
}
