package com.tatarana.justpencilit.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AudioMemoDao {
    @Query("SELECT * FROM audio_memos WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<AudioMemo>>

    @Query("SELECT * FROM audio_memos WHERE id = :id AND deletedAt IS NULL")
    fun observe(id: String): Flow<AudioMemo?>

    @Query("SELECT * FROM audio_memos WHERE id = :id")
    suspend fun get(id: String): AudioMemo?

    @Query("SELECT COUNT(*) FROM audio_memos")
    suspend fun count(): Int

    @Query("SELECT COUNT(*) FROM audio_memos WHERE syncState != 'SYNCED' AND deletedAt IS NULL")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM audio_memos WHERE syncState != 'SYNCED' AND deletedAt IS NULL")
    suspend fun pendingCount(): Int

    /** Desde quando a fita mais antiga já entregue espera a transcrição do iPad (ou null). */
    @Query(
        "SELECT MIN(updatedAt) FROM audio_memos WHERE syncState = 'SYNCED' AND deletedAt IS NULL " +
            "AND transcriptionStatus IN ('pending', 'transcribing')"
    )
    suspend fun awaitingTranscriptionSince(): Long?

    @Query("SELECT * FROM audio_memos WHERE syncState != 'SYNCED' ORDER BY createdAt")
    suspend fun pending(): List<AudioMemo>

    /** Só marca se ninguém editou desde o envio (mesmo `updatedAt`). */
    @Query("UPDATE audio_memos SET syncState = 'SYNCED' WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markSynced(id: String, updatedAt: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(memo: AudioMemo)

    @Update
    suspend fun update(memo: AudioMemo)

    @Delete
    suspend fun delete(memo: AudioMemo)

    /** Remove de vez uma exclusão que já subiu — se ninguém mexeu nela desde então. */
    @Query("DELETE FROM audio_memos WHERE id = :id AND updatedAt = :updatedAt AND deletedAt IS NOT NULL")
    suspend fun purgeDeleted(id: String, updatedAt: Long)
}

@Dao
abstract class SnapshotSectionDao {
    @Query("SELECT * FROM snapshot_sections ORDER BY notebookTitle COLLATE NOCASE, `order`")
    abstract fun observeAll(): Flow<List<SnapshotSection>>

    @Query("DELETE FROM snapshot_sections")
    abstract suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(sections: List<SnapshotSection>)

    /** O snapshot do iPad é a verdade: troca tudo de uma vez. */
    @Transaction
    open suspend fun replaceAll(sections: List<SnapshotSection>) {
        deleteAll()
        insertAll(sections)
    }
}
