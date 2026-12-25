package de.privat.kartenfach.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Card::class, Place::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {

    abstract fun cardDao(): CardDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /** 1 → 2: App-Verknüpfungen und eigene Logos. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN type TEXT")
                db.execSQL("ALTER TABLE cards ADD COLUMN logoPath TEXT")
            }
        }

        /** 2 → 3: Kartenart, Ablaufdatum, Archiv, manuelle Reihenfolge, Codebild, Filialstandorte. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN kind TEXT")
                db.execSQL("ALTER TABLE cards ADD COLUMN expiresAt INTEGER")
                db.execSQL("ALTER TABLE cards ADD COLUMN archived INTEGER")
                db.execSQL("ALTER TABLE cards ADD COLUMN position INTEGER")
                db.execSQL("ALTER TABLE cards ADD COLUMN imagePath TEXT")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `places` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`cardId` INTEGER NOT NULL, " +
                        "`label` TEXT NOT NULL, " +
                        "`lat` REAL NOT NULL, " +
                        "`lon` REAL NOT NULL, " +
                        "`automatic` INTEGER NOT NULL)"
                )
            }
        }

        /** 3 → 4: zeitbasierte Codes (TOTP). */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN totpSecret TEXT")
            }
        }

        /** 4 → 5: Ort-Typ für Vorschläge (Bahnhöfe/Tankstellen). */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN poiType TEXT")
            }
        }

        /** 5 → 6: eigene Filialnamen; alte Online-Treffer entfallen (stecken jetzt vollständig in den Filialdaten). */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN storeQuery TEXT")
                db.execSQL("DELETE FROM places WHERE automatic = 1")
            }
        }

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kartenfach.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { instance = it }
            }
    }
}
