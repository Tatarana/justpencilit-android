package com.tatarana.justpencilit.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Enums guardados pelo valor cru do protocolo (cores e status), pra o banco
 * e a sincronização falarem a mesma língua. SyncState é só local: vai pelo nome.
 */
class Converters {
    @TypeConverter fun colorToRaw(value: NotebookColor): String = value.raw
    @TypeConverter fun rawToColor(value: String): NotebookColor = NotebookColor.fromRaw(value)

    @TypeConverter fun statusToRaw(value: TranscriptionStatus): String = value.raw
    @TypeConverter fun rawToStatus(value: String): TranscriptionStatus = TranscriptionStatus.fromRaw(value)

    @TypeConverter fun syncToRaw(value: SyncState): String = value.name
    @TypeConverter fun rawToSync(value: String): SyncState = SyncState.valueOf(value)
}

@Database(
    entities = [AudioMemo::class, SnapshotSection::class],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun audioMemoDao(): AudioMemoDao
    abstract fun snapshotSectionDao(): SnapshotSectionDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "caderneta.db")
                .addMigrations(MIGRATION_1_2)
                .build()

        /** v2: exclusões que precisam subir pro iPad (protocolo v1). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE audio_memos ADD COLUMN deletedAt INTEGER")
            }
        }
    }
}
