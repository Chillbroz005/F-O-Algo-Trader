package com.fnotrader.android.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trades")
data class TradeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: String, // "PAPER" or "LIVE"
    val market: String, // "NIFTY" or "MCX"
    val symbol: String,
    val token: String = "",
    val exchange: String = "NFO",
    val optionType: String, // "CE", "PE", "FUT"
    val strikePrice: Double = 0.0,
    val expiry: String = "",
    val side: String = "BUY",
    val lots: Int,
    val lotSize: Int,
    val quantity: Int,
    val entryPrice: Double,
    val exitPrice: Double? = null,
    val stopLoss: Double? = null,
    val targetPrice: Double? = null,
    val status: String = "OPEN", // "OPEN", "CLOSED", "CANCELLED"
    val strategy: String = "Manual",
    val brokerOrderId: String? = null,
    val entryTime: Long = System.currentTimeMillis(),
    val exitTime: Long? = null,
    val realizedPnl: Double = 0.0,
    val notes: String = ""
)

@Entity(tableName = "risk_presets")
data class RiskPresetEntity(
    @PrimaryKey val presetNumber: Int, // 1..5
    val name: String,
    val capital: Double,
    val riskPercent: Double,
    val maxExposurePercent: Double,
    val maxLots: Int,
    val maxDailyTrades: Int = 15,
    val autoSave: Boolean = true
)
