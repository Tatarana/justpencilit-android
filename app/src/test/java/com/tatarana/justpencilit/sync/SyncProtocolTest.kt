package com.tatarana.justpencilit.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Compatibilidade entre versões: v1 tem que ler os pacotes v0 (e o que o iPad manda). */
class SyncProtocolTest {
    @Test
    fun `snapshot v0 sem deletedMemoIds ainda é lido`() {
        val json = """{"protocolVersion":0,"generatedAt":1,"sections":[],"memoUpdates":[]}"""
        val snapshot = SyncJson.decodeFromString(SnapshotDto.serializer(), json)
        assertTrue(snapshot.deletedMemoIds.isEmpty())
    }

    @Test
    fun `snapshot do iPad com campos opcionais ausentes`() {
        // O iPad omite title/transcript de fitas em cadernos protegidos.
        val json = """{"protocolVersion":1,"generatedAt":5,"sections":[],
            "memoUpdates":[{"id":"A","transcriptionStatus":"done"}],"deletedMemoIds":["B"],"campoNovo":true}"""
        val snapshot = SyncJson.decodeFromString(SnapshotDto.serializer(), json)
        assertEquals(null, snapshot.memoUpdates.single().title)
        assertEquals(listOf("B"), snapshot.deletedMemoIds)
    }

    @Test
    fun `item enviado sempre leva isDeleted`() {
        val item = InboxItemDto(
            id = "A", isNew = false, title = "t", createdAt = 1, updatedAt = 2, durationMs = 3,
            audioFileName = null, coverColor = "blue", sectionId = null,
        )
        val json = SyncJson.encodeToString(InboxItemDto.serializer(), item)
        assertTrue(json.contains("\"isDeleted\":false"))
        assertFalse(SyncJson.decodeFromString(InboxItemDto.serializer(), json).isDeleted)
    }
}

class FollowUpDelayTest {
    @Test
    fun `volta logo no começo e espaça com o tempo`() {
        assertEquals(60L, followUpDelaySeconds(30_000))
        assertEquals(300L, followUpDelaySeconds(20 * 60_000L))
        assertEquals(null, followUpDelaySeconds(2 * 60 * 60_000L))
    }
}
