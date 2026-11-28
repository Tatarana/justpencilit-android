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
    entities = [AudioMemo::class, SnapshotSection::class, SnapshotPage::class, PinnedNotebook::class, ShareItem::class],
    version = 4,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun audioMemoDao(): AudioMemoDao
    abstract fun snapshotSectionDao(): SnapshotSectionDao
    abstract fun shelfDao(): ShelfDao
    abstract fun shareDao(): ShareDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "caderneta.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()

        /** v2: exclusões que precisam subir pro iPad (protocolo v1). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE audio_memos ADD COLUMN deletedAt INTEGER")
            }
        }

        /** v3: estante de leitura (fase 2) — páginas e cadernos guardados offline. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `snapshot_pages` (`id` TEXT NOT NULL, `notebookId` TEXT NOT NULL, " +
                        "`sectionId` TEXT NOT NULL, `order` INTEGER NOT NULL, `rev` INTEGER NOT NULL, " +
                        "`imageKey` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, " +
                        "`text` TEXT, `searchText` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_snapshot_pages_sectionId` ON `snapshot_pages` (`sectionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_snapshot_pages_notebookId` ON `snapshot_pages` (`notebookId`)")
                db.execSQL("CREATE TABLE IF NOT EXISTS `pinned_notebooks` (`notebookId` TEXT NOT NULL, PRIMARY KEY(`notebookId`))")
            }
        }

        /** v4: o que foi compartilhado de outros apps, esperando pra subir (fase 3). */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `share_items` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `text` TEXT, " +
                        "`imageFileName` TEXT, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, " +
                        "`sectionId` TEXT, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }
    }
}
