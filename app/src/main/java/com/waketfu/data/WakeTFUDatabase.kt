package com.waketfu.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [AlarmEntity::class, QrCodeEntity::class],
    version = 1,
    exportSchema = false
)
abstract class WakeTFUDatabase : RoomDatabase() {
    abstract fun alarmDao(): AlarmDao
    abstract fun qrCodeDao(): QrCodeDao

    companion object {
        @Volatile
        private var INSTANCE: WakeTFUDatabase? = null

        fun getInstance(context: Context): WakeTFUDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    WakeTFUDatabase::class.java,
                    "waketfu.db"
                ).build().also { INSTANCE = it }
            }
    }
}
