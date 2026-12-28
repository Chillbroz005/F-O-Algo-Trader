package com.fnotrader.android.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [TradeEntity::class, RiskPresetEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tradeDao(): TradeDao
    abstract fun riskPresetDao(): RiskPresetDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "fno_trader.sqlite3"
                )
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                getInstance(context).riskPresetDao().insertAll(defaultPresets())
                            }
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private fun defaultPresets(): List<RiskPresetEntity> = listOf(
            RiskPresetEntity(1, "Preset 1 (Starter)", 5000.0, 0.5, 50.0, 1, 15, true),
            RiskPresetEntity(2, "Preset 2 (Balanced)", 25000.0, 1.0, 60.0, 2, 15, true),
            RiskPresetEntity(3, "Preset 3 (Active)", 50000.0, 1.5, 70.0, 4, 20, true),
            RiskPresetEntity(4, "Preset 4 (Pro)", 100000.0, 2.0, 75.0, 8, 25, true),
            RiskPresetEntity(5, "Preset 5 (Custom)", 200000.0, 2.0, 80.0, 10, 30, false)
        )
    }
}
