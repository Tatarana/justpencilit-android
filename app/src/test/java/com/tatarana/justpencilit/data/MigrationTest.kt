package com.tatarana.justpencilit.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * O banco de quem instalou uma versão antiga tem que chegar intacto na atual:
 * cria o v1 com uma fita, migra até o v3 e confere que o Room aceita o
 * resultado (validação contra os esquemas em app/schemas).
 */
@RunWith(RobolectricTestRunner::class)
// Application vazia: a do app sobe o WorkManager e o container inteiro.
@Config(sdk = [34], application = android.app.Application::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun `v1 migra até a versão atual sem perder fitas`() {
        // (cria v1, migra até v4: fitas → exclusões → estante → envios)
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL(
                "INSERT INTO audio_memos (id, title, createdAt, durationMs, audioFileName, transcript, " +
                    "transcriptionStatus, coverColor, sectionId, syncState, updatedAt) VALUES " +
                    "('A', 'Fita antiga', 1, 2, 'A.m4a', NULL, 'pending', 'teal', NULL, 'SYNCED', 3)"
            )
        }

        val db = helper.runMigrationsAndValidate(
            DB, 4, true, AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4,
        )

        db.query("SELECT title, deletedAt FROM audio_memos WHERE id = 'A'").use { c ->
            c.moveToFirst()
            assertEquals("Fita antiga", c.getString(0))
            assertNull(c.getString(1))
        }
        db.query("SELECT COUNT(*) FROM snapshot_pages").use { c ->
            c.moveToFirst()
            assertEquals(0, c.getInt(0))
        }
        db.close()
    }

    private companion object {
        const val DB = "migracao-teste"
    }
}
