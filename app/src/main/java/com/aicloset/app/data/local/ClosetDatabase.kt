package com.aicloset.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GarmentEntity::class,
        SavedOutfitEntity::class,
        WearLogEntity::class,
        StyleFeedbackEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(GarmentConverters::class)
abstract class ClosetDatabase : RoomDatabase() {
    abstract fun garmentDao(): GarmentDao
    abstract fun outfitHistoryDao(): OutfitHistoryDao

    companion object {
        private const val DB_NAME = "closet_database.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `garments` ADD COLUMN `useOriginalImage` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `garments` ADD COLUMN `closetSection` TEXT NOT NULL DEFAULT 'ACTIVE'")
                db.execSQL("ALTER TABLE `garments` ADD COLUMN `capsuleTag` TEXT")
                db.execSQL("ALTER TABLE `garments` ADD COLUMN `brand` TEXT")
                db.execSQL("ALTER TABLE `garments` ADD COLUMN `price` REAL")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_outfits` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `itemIds` TEXT NOT NULL,
                        `reasoning` TEXT NOT NULL,
                        `occasion` TEXT NOT NULL,
                        `isFavorite` INTEGER NOT NULL,
                        `canvasLayoutJson` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `wear_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `dateEpochDay` INTEGER NOT NULL,
                        `outfitName` TEXT NOT NULL,
                        `itemIds` TEXT NOT NULL,
                        `weatherSummary` TEXT,
                        `loggedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `style_feedback` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `outfitName` TEXT NOT NULL,
                        `itemIds` TEXT NOT NULL,
                        `isPositive` INTEGER NOT NULL,
                        `reason` TEXT,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `garments` ADD COLUMN `totalWearCount` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `garments` SET `totalWearCount` = `wearCount`")
                db.execSQL("ALTER TABLE `wear_logs` ADD COLUMN `isPlanned` INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var instance: ClosetDatabase? = null

        fun getInstance(context: Context): ClosetDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClosetDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { instance = it }
            }
    }
}
