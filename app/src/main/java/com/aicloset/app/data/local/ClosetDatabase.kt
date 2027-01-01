package com.aicloset.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [GarmentEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(GarmentConverters::class)
abstract class ClosetDatabase : RoomDatabase() {
    abstract fun garmentDao(): GarmentDao

    companion object {
        private const val DB_NAME = "closet_database.db"

        @Volatile
        private var instance: ClosetDatabase? = null

        fun getInstance(context: Context): ClosetDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClosetDatabase::class.java,
                    DB_NAME
                ).build().also { instance = it }
            }
    }
}
