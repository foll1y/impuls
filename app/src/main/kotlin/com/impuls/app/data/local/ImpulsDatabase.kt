package com.impuls.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CardEntity::class,
        CaptureEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ImpulsDatabase : RoomDatabase() {
    abstract fun cardDao(): CardDao
    abstract fun captureDao(): CaptureDao

    companion object {
        @Volatile
        private var instance: ImpulsDatabase? = null

        fun getInstance(context: Context): ImpulsDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ImpulsDatabase::class.java,
                    "impuls.db",
                ).build().also { instance = it }
            }
        }
    }
}
