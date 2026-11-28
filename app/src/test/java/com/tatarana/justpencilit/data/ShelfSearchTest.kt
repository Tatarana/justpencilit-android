package com.tatarana.justpencilit.data

import com.tatarana.justpencilit.sync.SnapshotDto
import com.tatarana.justpencilit.sync.SyncJson
import com.tatarana.justpencilit.ui.shelf.snippet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfSearchTest {
    @Test
    fun `busca ignora acentos e maiúsculas`() {
        assertEquals("acao imediata", normalizeForSearch("Ação Imediata"))
        assertEquals("onibus", normalizeForSearch("ÔNIBUS"))
    }

    @Test
    fun `curingas do LIKE digitados viram texto`() {
        assertEquals("50\\% de \\_tudo\\\\", escapeLike("50% de _tudo\\"))
    }

    @Test
    fun `trecho destaca a palavra mesmo com acento diferente`() {
        val text = "Projeto da estante: ler os cadernos no ônibus, buscar por palavra."
        val result = snippet(text, "onibus", radius = 10)
        assertTrue(result.text.contains("ônibus"))
        val bold = result.spanStyles.single()
        assertEquals("ônibus", result.text.substring(bold.start, bold.end))
        assertTrue(result.text.startsWith("…"))
    }

    @Test
    fun `snapshot v2 traz as páginas e v1 sem páginas ainda é lido`() {
        val v2 = """{"protocolVersion":2,"generatedAt":1,"sections":[],"memoUpdates":[],"deletedMemoIds":[],
            "pages":[{"id":"P","notebookId":"N","sectionId":"S","order":0,"rev":3,
            "imageKey":"snapshot/pages/P-3.jpg","width":1668,"height":2224,"text":"Ação"}]}"""
        val page = SyncJson.decodeFromString(SnapshotDto.serializer(), v2).pages.single()
        assertEquals(3L, page.rev)
        assertEquals("snapshot/pages/P-3.jpg", page.imageKey)

        val v1 = """{"protocolVersion":1,"generatedAt":1,"sections":[],"memoUpdates":[]}"""
        assertTrue(SyncJson.decodeFromString(SnapshotDto.serializer(), v1).pages.isEmpty())
    }
}
