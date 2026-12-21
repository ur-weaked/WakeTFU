package com.waketfu.data

import android.content.Context
import android.os.UserManager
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
        private const val DB_NAME = "waketfu.db"

        @Volatile
        private var INSTANCE: WakeTFUDatabase? = null

        fun getInstance(context: Context): WakeTFUDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }

        private fun buildDatabase(appContext: Context): WakeTFUDatabase {
            val deviceProtectedContext = appContext.createDeviceProtectedStorageContext()
            migrateToDeviceProtectedStorageIfPossible(appContext, deviceProtectedContext)
            return Room.databaseBuilder(
                deviceProtectedContext,
                WakeTFUDatabase::class.java,
                DB_NAME
            ).build()
        }

        private fun migrateToDeviceProtectedStorageIfPossible(
            ceContext: Context,
            deContext: Context
        ) {
            runCatching {
                val userManager = ceContext.getSystemService(Context.USER_SERVICE) as? UserManager
                if (userManager?.isUserUnlocked != true) return
                val ceDb = ceContext.getDatabasePath(DB_NAME)
                val deDb = deContext.getDatabasePath(DB_NAME)
                if (ceDb.exists() && !deDb.exists()) {
                    deContext.moveDatabaseFrom(ceContext, DB_NAME)
                }
            }
        }
    }
}
