package com.fnotrader.android.domain

import com.fnotrader.android.data.remote.Candle
import java.time.Instant
import java.time.OffsetDateTime

data class EntryCriterion(val rule: String, val actual: String, val matched: Boolean)
data class StrategyReport(
    val strategy: String,
    val name: String,
    val buy: List<EntryCriterion>,
    val sell: List<EntryCriterion>
) {
    val side: String? get() = when {
        buy.isNotEmpty() && buy.all { it.matched } -> "BUY"
        sell.isNotEmpty() && sell.all { it.matched } -> "SELL"
        else -> null
    }
}

data class RsiEntryFilter(val buyMinimum: Double = 70.0, val sellMaximum: Double = 30.0)

object SignalAnalysis {
    fun completedCandles(candles: List<Candle>, intervalSeconds: Long, now: Instant): List<Candle> =
        candles.mapNotNull { candle ->
            runCatching { OffsetDateTime.parse(candle.timestamp).toInstant() to candle }.getOrNull()
        }.filter { it.first.plusSeconds(intervalSeconds) <= now }.sortedBy { it.first }.map { it.second }

    fun isFresh(candles: List<Candle>, intervalSeconds: Long, now: Instant): Boolean {
        val end = candles.lastOrNull()?.let { runCatching { OffsetDateTime.parse(it.timestamp).toInstant().plusSeconds(intervalSeconds) }.getOrNull() } ?: return false
        val age = java.time.Duration.between(end, now).seconds
        return age in 0..(intervalSeconds + 60)
    }

    fun ema(closes: List<Double>, period: Int): Double? {
        if (closes.size < period) return null
        var value = closes.take(period).average()
        val alpha = 2.0 / (period + 1)
        closes.drop(period).forEach { value += alpha * (it - value) }
        return value
    }

    fun rsi(closes: List<Double>, period: Int = 14): Double? {
        if (closes.size <= period) return null
        val changes = closes.zipWithNext { a, b -> b - a }
        var gain = changes.take(period).sumOf { it.coerceAtLeast(0.0) } / period
        var loss = changes.take(period).sumOf { (-it).coerceAtLeast(0.0) } / period
        changes.drop(period).forEach {
            gain = (gain * (period - 1) + it.coerceAtLeast(0.0)) / period
            loss = (loss * (period - 1) + (-it).coerceAtLeast(0.0)) / period
        }
        return when {
            gain == 0.0 && loss == 0.0 -> 50.0
            loss == 0.0 -> 100.0
            else -> 100.0 - 100.0 / (1.0 + gain / loss)
        }
    }

    fun reports(candles: List<Candle>, rsiFilter: RsiEntryFilter? = null): List<StrategyReport> {
        if (candles.size < 25) return emptyList()
        val latest = candles.last()
        val closes = candles.map { it.close }
        val fast = ema(closes, 9) ?: return emptyList()
        val slow = ema(closes, 21) ?: return emptyList()
        val actualRsi = rsi(closes) ?: return emptyList()
        val pattern = TradingEngine.detectPattern(candles)
        val bullishPattern = pattern?.let { it.contains("Bullish", true) || it.contains("CE") } == true
        val bearishPattern = pattern != null && !bullishPattern
        val averageVolume = candles.dropLast(1).takeLast(10).map { it.volume.toDouble() }.average()
        fun number(value: Double) = "%.2f".format(java.util.Locale.US, value)
        fun conditions(buy: Boolean, volume: Boolean = false, candlePattern: Boolean = false): List<EntryCriterion> {
            val checks = mutableListOf(
                EntryCriterion(if (buy) "EMA 9 > EMA 21" else "EMA 9 < EMA 21", "${number(fast)} / ${number(slow)}", if (buy) fast > slow else fast < slow),
                EntryCriterion(if (buy) "Close > open" else "Close < open", "${number(latest.close)} / ${number(latest.open)}", if (buy) latest.close > latest.open else latest.close < latest.open)
            )
            if (volume) checks += EntryCriterion("Volume > 0 and >= previous 10-bar average", "${latest.volume} / ${number(averageVolume)}", latest.volume > 0 && averageVolume > 0 && latest.volume >= averageVolume)
            if (candlePattern) checks += EntryCriterion(if (buy) "Bullish candle pattern" else "Bearish candle pattern", pattern ?: "None", if (buy) bullishPattern else bearishPattern)
            return checks
        }
        fun rsiCheck(buy: Boolean): List<EntryCriterion> = rsiFilter?.let {
            listOf(EntryCriterion(if (buy) "RSI 14 >= ${number(it.buyMinimum)}" else "RSI 14 <= ${number(it.sellMaximum)}", number(actualRsi), if (buy) actualRsi >= it.buyMinimum else actualRsi <= it.sellMaximum))
        } ?: emptyList()
        return listOf(
            StrategyReport("EMA_CROSS", "EMA trend + candle", conditions(true) + rsiCheck(true), conditions(false) + rsiCheck(false)),
            StrategyReport("CANDLE_PATTERN", "Candle pattern", listOf(EntryCriterion("Bullish pattern", pattern ?: "None", bullishPattern)) + rsiCheck(true), listOf(EntryCriterion("Bearish pattern", pattern ?: "None", bearishPattern)) + rsiCheck(false)),
            StrategyReport("MULTI_CONDITION", "EMA + volume + pattern", conditions(true, true, true) + rsiCheck(true), conditions(false, true, true) + rsiCheck(false))
        )
    }

    fun label(id: String): String = when (id) {
        "EMA_CROSS" -> "EMA trend + candle"
        "CANDLE_PATTERN" -> "Candle pattern"
        "MULTI_CONDITION" -> "EMA + volume + pattern"
        else -> id
    }
}
