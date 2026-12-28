package com.fnotrader.android.domain

import com.fnotrader.android.data.local.RiskPresetEntity
import kotlin.math.floor
import kotlin.math.min

enum class TradeMode { LIVE }
enum class MarketType { NIFTY, SENSEX, MCX }

data class ContractQuote(
    val symbol: String,
    val token: String,
    val exchange: String,
    val optionType: String, // "CE", "PE", "FUT"
    val strikePrice: Double,
    val expiry: String,
    val lotSize: Int,
    val ltp: Double,
    val bid: Double,
    val ask: Double,
    val volume: Long,
    val oi: Long,
    val pcr: Double = 1.0,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val spread: Double get() = (ask - bid).coerceAtLeast(0.0)
    val isFresh: Boolean get() = (System.currentTimeMillis() - updatedAtMillis) <= 15_000L
}

data class SizingResult(
    val lots: Int,
    val quantity: Int,
    val requiredCapital: Double,
    val maxAllowedCapital: Double,
    val reason: String
)

object TradingEngine {
    val strategies = listOf(
        "Codex Multi-Factor",
        "EMA + RSI + OI",
        "VWAP",
        "Opening Range Breakout",
        "20-Bar Breakout",
        "Manual"
    )

    val mcxRoots = listOf(
        "CRUDEOIL", "CRUDEOILM", "GOLD", "GOLDM",
        "SILVER", "SILVERM", "NATURALGAS", "COPPER", "ZINC"
    )

    fun calculateWholeLotSize(
        preset: RiskPresetEntity,
        ltp: Double,
        lotSize: Int
    ): SizingResult {
        if (!ltp.isFinite() || ltp <= 0.0 || lotSize <= 0) {
            return SizingResult(0, 0, 0.0, 0.0, "Invalid LTP or lot size")
        }
        if (!preset.capital.isFinite() || preset.capital <= 0 || !preset.maxExposurePercent.isFinite() || preset.maxExposurePercent !in 0.0..100.0 || preset.maxLots <= 0) {
            return SizingResult(0, 0, 0.0, 0.0, "Invalid capital, exposure limit, or lot limit")
        }
        val costPerLot = ltp * lotSize
        val maxExposure = preset.capital * (preset.maxExposurePercent / 100.0)
        val affordableLots = floor(maxExposure / costPerLot).toInt()
        val finalLots = min(min(affordableLots, preset.maxLots), Int.MAX_VALUE / lotSize).coerceAtLeast(0)
        val qty = finalLots * lotSize
        val reqCap = finalLots * costPerLot

        val reason = if (finalLots == 0) {
            "1 lot (₹${costPerLot.toInt()}) exceeds exposure cap (₹${maxExposure.toInt()})"
        } else {
            "$finalLots lot(s) × $lotSize = $qty qty (₹${reqCap.toInt()})"
        }
        return SizingResult(finalLots, qty, reqCap, maxExposure, reason)
    }

    /**
     * 3-Stage Profit Protection:
     * Stage 1: Initial Hard SL (-25% premium)
     * Stage 2: At +30% gain, book 50% qty and move SL to Cost-to-Cost (entry + 0.5% buffer)
     * Stage 3: Trail remaining 50% at 15% below peak LTP
     */
    fun evaluateProfitProtection(
        entryPrice: Double,
        currentLtp: Double,
        peakLtp: Double,
        currentSl: Double?
    ): Triple<Double, Boolean, String> {
        val gainPct = if (entryPrice > 0) ((currentLtp - entryPrice) / entryPrice) * 100.0 else 0.0
        return when {
            gainPct >= 30.0 -> {
                val trailSl = (peakLtp * 0.85).coerceAtLeast(entryPrice * 1.005)
                val newSl = maxOf(currentSl ?: 0.0, trailSl)
                Triple(newSl, true, "Stage 2/3: 50% Partial Book + Trail SL @ ₹${"%.2f".format(newSl)}")
            }
            else -> {
                val hardSl = currentSl ?: (entryPrice * 0.75)
                Triple(hardSl, false, "Stage 1: Hard SL @ ₹${"%.2f".format(hardSl)}")
            }
        }
    }

    data class BacktestResult(
        val totalTrades: Int,
        val wins: Int,
        val winRatePct: Double,
        val netPnlPoints: Double,
        val maxDrawdownPoints: Double,
        val source: String
    )

    fun runBacktest(candles: List<com.fnotrader.android.data.remote.Candle>, strategy: String): BacktestResult {
        if (candles.size < 25) return BacktestResult(0, 0, 0.0, 0.0, 0.0, "Not enough candles")
        var ema9 = candles.first().close
        var ema21 = candles.first().close
        val k9 = 2.0 / 10.0
        val k21 = 2.0 / 22.0

        var inTrade = false
        var entry = 0.0
        var peak = 0.0
        var sl = 0.0
        var wins = 0
        var total = 0
        var netPnl = 0.0
        var equity = 0.0
        var maxEq = 0.0
        var maxDd = 0.0

        for (i in 1 until candles.size) {
            val c = candles[i]
            ema9 = c.close * k9 + ema9 * (1.0 - k9)
            ema21 = c.close * k21 + ema21 * (1.0 - k21)
            if (i < 21) continue

            if (!inTrade) {
                val bullishSignal = ema9 > ema21 && c.close > c.open
                if (bullishSignal) {
                    inTrade = true
                    entry = c.close
                    peak = c.close
                    sl = entry * 0.995
                }
            } else {
                if (c.high > peak) peak = c.high
                val (newSl, _, _) = evaluateProfitProtection(entry, c.close, peak, sl)
                sl = newSl
                if (c.low <= sl || ema9 < ema21) {
                    val exit = if (c.low <= sl) sl else c.close
                    val pnl = exit - entry
                    netPnl += pnl
                    equity += pnl
                    if (equity > maxEq) maxEq = equity
                    val dd = maxEq - equity
                    if (dd > maxDd) maxDd = dd
                    total++
                    if (pnl > 0) wins++
                    inTrade = false
                }
            }
        }
        val winRate = if (total > 0) (wins * 100.0) / total else 0.0
        return BacktestResult(total, wins, winRate, netPnl, maxDd, strategy)
    }

    fun detectPattern(candles: List<com.fnotrader.android.data.remote.Candle>): String? {
        if (candles.size < 3) return null
        val prev = candles[candles.size - 2]
        val curr = candles[candles.size - 1]
        val bodyCurr = kotlin.math.abs(curr.close - curr.open)
        val bodyPrev = kotlin.math.abs(prev.close - prev.open)
        val upperWick = curr.high - maxOf(curr.open, curr.close)
        val lowerWick = minOf(curr.open, curr.close) - curr.low

        return when {
            curr.close > curr.open && prev.close < prev.open && curr.open <= prev.close && curr.close >= prev.open && bodyCurr > bodyPrev ->
                "Bullish Engulfing (High-Prob CE)"
            curr.close < curr.open && prev.close > prev.open && curr.open >= prev.close && curr.close <= prev.open && bodyCurr > bodyPrev ->
                "Bearish Engulfing (High-Prob PE)"
            lowerWick > bodyCurr * 2.0 && upperWick < bodyCurr * 0.5 ->
                "Hammer Reversal (Bullish CE)"
            upperWick > bodyCurr * 2.0 && lowerWick < bodyCurr * 0.5 ->
                "Shooting Star (Bearish PE)"
            else -> null
        }
    }

    data class StrategySignal(
        val strategy: String,
        val side: String,
        val reason: String
    )

    val ALL_STRATEGIES = listOf("EMA_CROSS", "CANDLE_PATTERN", "MULTI_CONDITION")

    fun evaluateStrategies(candles: List<com.fnotrader.android.data.remote.Candle>): List<StrategySignal> {
        if (candles.size < 25) return emptyList()
        val signals = mutableListOf<StrategySignal>()
        val latest = candles.last()
        val ema9 = candles.takeLast(9).map { it.close }.average()
        val ema21 = candles.takeLast(21).map { it.close }.average()

        if (ema9 > ema21 && latest.close > latest.open) {
            signals.add(StrategySignal("EMA_CROSS", "BUY", "EMA9 > EMA21 & bullish candle"))
        } else if (ema9 < ema21 && latest.close < latest.open) {
            signals.add(StrategySignal("EMA_CROSS", "SELL", "EMA9 < EMA21 & bearish candle"))
        }

        val pattern = detectPattern(candles)
        if (pattern != null) {
            val side = if (pattern.contains("Bullish", ignoreCase = true) || pattern.contains("CE")) "BUY" else "SELL"
            signals.add(StrategySignal("CANDLE_PATTERN", side, pattern))
        }

        val avgVol = candles.takeLast(10).map { it.volume.toDouble() }.average()
        if (ema9 > ema21 && latest.close > latest.open && latest.volume >= avgVol && pattern != null) {
            signals.add(StrategySignal("MULTI_CONDITION", "BUY", "EMA + Volume + Pattern aligned"))
        } else if (ema9 < ema21 && latest.close < latest.open && latest.volume >= avgVol && pattern != null) {
            signals.add(StrategySignal("MULTI_CONDITION", "SELL", "EMA + Volume + Pattern aligned"))
        }

        return signals
    }
}
