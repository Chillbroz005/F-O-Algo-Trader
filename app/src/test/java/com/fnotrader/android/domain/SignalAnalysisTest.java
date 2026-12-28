package com.fnotrader.android.domain;

import com.fnotrader.android.data.local.RiskPresetEntity;
import com.fnotrader.android.data.remote.Candle;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class SignalAnalysisTest {
    private List<Candle> rising(long volume) {
        List<Candle> candles = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            double close = 100.0 + i;
            candles.add(new Candle("2026-12-28T09:15:00+05:30", close - 1, close + 1, close - 2, close, volume));
        }
        return candles;
    }

    @Test public void emaUsesExponentialWeighting() {
        List<Double> closes = new ArrayList<>(Collections.nCopies(24, 100.0));
        closes.add(200.0);
        assertEquals(120.0, SignalAnalysis.INSTANCE.ema(closes, 9), 0.00001);
        assertNotEquals(closes.subList(16, 25).stream().mapToDouble(Double::doubleValue).average().getAsDouble(), SignalAnalysis.INSTANCE.ema(closes, 9), 0.001);
    }

    @Test public void rsiUsesRealClosesAndHandlesFlatMarkets() {
        assertEquals(100.0, SignalAnalysis.INSTANCE.rsi(Arrays.asList(1., 2., 3., 4., 5.), 3), 0.00001);
        assertEquals(0.0, SignalAnalysis.INSTANCE.rsi(Arrays.asList(5., 4., 3., 2., 1.), 3), 0.00001);
        assertEquals(50.0, SignalAnalysis.INSTANCE.rsi(Collections.nCopies(20, 100.0), 14), 0.00001);
        assertNull(SignalAnalysis.INSTANCE.rsi(Arrays.asList(1., 2.), 14));
    }

    @Test public void displayedCriteriaAndSignalUseTheSameChecks() {
        StrategyReport trend = SignalAnalysis.INSTANCE.reports(rising(100), new RsiEntryFilter(70, 30)).get(0);
        assertEquals("BUY", trend.getSide());
        assertTrue(trend.getBuy().stream().allMatch(EntryCriterion::getMatched));
        EntryCriterion rsi = trend.getBuy().get(trend.getBuy().size() - 1);
        assertEquals("RSI 14 >= 70.00", rsi.getRule());
        assertEquals("100.00", rsi.getActual());
        assertFalse(trend.getSell().get(trend.getSell().size() - 1).getMatched());
        assertEquals(2, SignalAnalysis.INSTANCE.reports(rising(100), null).get(0).getBuy().size());
    }

    @Test public void missingVolumeCannotMatchTheVolumeStrategy() {
        StrategyReport multi = SignalAnalysis.INSTANCE.reports(rising(0), null).get(2);
        assertFalse(multi.getBuy().get(2).getMatched());
        assertFalse(multi.getSell().get(2).getMatched());
    }

    @Test public void insufficientCandlesDoNotCreateSampleSignals() {
        assertTrue(SignalAnalysis.INSTANCE.reports(rising(100).subList(0, 24), null).isEmpty());
    }

    @Test public void incompleteInvalidAndStaleCandlesCannotTriggerEntries() {
        Instant now = Instant.parse("2026-12-28T04:10:00Z");
        Candle complete = new Candle("2026-12-28T09:30:00+05:30", 100, 102, 99, 101, 100);
        Candle open = new Candle("2026-12-28T09:39:00+05:30", 100, 102, 99, 101, 100);
        Candle invalid = new Candle("invalid", 100, 102, 99, 101, 100);
        List<Candle> completed = SignalAnalysis.INSTANCE.completedCandles(Arrays.asList(open, invalid, complete), 300, now);
        assertEquals(Collections.singletonList(complete), completed);
        assertTrue(SignalAnalysis.INSTANCE.isFresh(completed, 300, now));
        assertFalse(SignalAnalysis.INSTANCE.isFresh(completed, 300, now.plusSeconds(361)));
        assertFalse(SignalAnalysis.INSTANCE.isFresh(Collections.emptyList(), 300, now));
    }

    @Test public void riskLimitStillBlocksAnUnaffordableWholeLot() {
        RiskPresetEntity starter = new RiskPresetEntity(1, "Starter", 5000, 0.5, 50, 1, 15, true);
        assertEquals(0, TradingEngine.INSTANCE.calculateWholeLotSize(starter, 112.5, 75).getLots());
        assertEquals(0, TradingEngine.INSTANCE.calculateWholeLotSize(starter, Double.NaN, 75).getLots());
        RiskPresetEntity funded = new RiskPresetEntity(2, "Funded", 25000, 1, 60, 2, 15, true);
        SizingResult sizing = TradingEngine.INSTANCE.calculateWholeLotSize(funded, 100, 75);
        assertEquals(2, sizing.getLots());
        assertEquals(150, sizing.getQuantity());
    }
}
