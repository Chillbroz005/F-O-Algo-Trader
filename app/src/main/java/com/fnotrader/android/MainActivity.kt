package com.fnotrader.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fnotrader.android.data.local.RiskPresetEntity
import com.fnotrader.android.data.local.TradeEntity
import com.fnotrader.android.domain.MarketType
import com.fnotrader.android.domain.TradeMode
import com.fnotrader.android.domain.TradingEngine
import com.fnotrader.android.ui.MainUiState
import com.fnotrader.android.ui.TradingViewModel
import com.fnotrader.android.ui.UpdatePrompt
import com.fnotrader.android.ui.UpdateSettings

class MainActivity : ComponentActivity() {
    private val viewModel: TradingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF38BDF8),
                    secondary = Color(0xFF22C55E),
                    error = Color(0xFFEF4444),
                    background = Color(0xFF0F172A),
                    surface = Color(0xFF1E293B)
                )
            ) {
                FnOTraderRoot(viewModel)
                UpdatePrompt()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FnOTraderRoot(vm: TradingViewModel) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val openTrades by vm.openTrades.collectAsStateWithLifecycle()
    val closedTrades by vm.closedTrades.collectAsStateWithLifecycle()
    val presets by vm.presets.collectAsStateWithLifecycle()
    val paperPnl by vm.paperRealizedPnl.collectAsStateWithLifecycle()
    val livePnl by vm.liveRealizedPnl.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedPresetIdx by remember { mutableIntStateOf(0) }
    val activePreset = presets.getOrNull(selectedPresetIdx)
        ?: RiskPresetEntity(1, "Preset 1", 5000.0, 0.5, 50.0, 1, 15, true)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("F&O Trader", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = if (state.mode == TradeMode.LIVE) Color(0xFF991B1B) else Color(0xFF1E3A8A),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (state.mode == TradeMode.LIVE) "LIVE" else "PAPER",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                        val activePnl = if (state.mode == TradeMode.LIVE) livePnl else paperPnl
                        Text(
                            text = "P&L: ₹${"%.2f".format(activePnl)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activePnl >= 0) Color(0xFF22C55E) else Color(0xFFEF4444)
                        )
                    }
                },
                actions = {
                    FilterChip(
                        selected = state.mode == TradeMode.LIVE,
                        onClick = {
                            vm.setMode(if (state.mode == TradeMode.PAPER) TradeMode.LIVE else TradeMode.PAPER)
                        },
                        label = { Text(if (state.mode == TradeMode.LIVE) "Switch Paper" else "Switch Live", fontSize = 11.sp) }
                    )
                    IconButton(onClick = { vm.refreshNiftyQuote() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Visibility, null) },
                    label = { Text("Watch", fontSize = 10.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Tune, null) },
                    label = { Text("Setup", fontSize = 10.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.ListAlt, null) },
                    label = { Text("Pos (${openTrades.size})", fontSize = 10.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Settings, null) },
                    label = { Text("Settings", fontSize = 10.sp) }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Status Banner
            Surface(
                color = Color(0xFF1E293B),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = state.statusMessage,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = 12.sp,
                    color = Color(0xFF94A3B8)
                )
            }

            when (selectedTab) {
                0 -> WatchTab(state = state, activePreset = activePreset, vm = vm)
                1 -> DashboardTab(
                    state = state,
                    activePreset = activePreset,
                    presets = presets,
                    selectedPresetIdx = selectedPresetIdx,
                    onSelectPreset = { selectedPresetIdx = it },
                    vm = vm
                )
                2 -> PosAndJournalTab(
                    openTrades = openTrades,
                    closedTrades = closedTrades,
                    paperPnl = paperPnl,
                    livePnl = livePnl,
                    state = state,
                    vm = vm
                )
                3 -> SettingsTab(state = state, vm = vm)
            }
        }
    }
}

@Composable
fun WatchTab(
    state: MainUiState,
    activePreset: RiskPresetEntity,
    vm: TradingViewModel
) {
    val sizing = TradingEngine.calculateWholeLotSize(
        activePreset,
        state.selectedContract.ltp,
        state.selectedContract.lotSize
    )
    val quoteFresh = state.selectedContract.isFresh
    val balanceOk = state.mode == TradeMode.PAPER ||
        state.bypassMarginCheck ||
        (state.brokerBalance != null && state.brokerBalance >= sizing.requiredCapital)

    var selectedWatchIdx by remember { mutableIntStateOf(0) } // 0=NIFTY, 1=SENSEX, 2=BN, 3=STRIKE
    var crosshairPos by remember { mutableStateOf<Offset?>(null) }
    var candleCount by remember { mutableIntStateOf(24) }

    Column(
        modifier = Modifier.fillMaxSize().padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Compact NIFTY / SENSEX / BN / STRIKE selector with % change
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(
                Triple("NIFTY", state.niftySpot, state.niftyChangePct),
                Triple("SENSEX", state.sensexSpot, state.sensexChangePct),
                Triple("BN", 52180.0, 0.25),
                Triple("STRIKE", state.selectedContract.ltp, 0.0)
            ).forEachIndexed { idx, (name, price, pct) ->
                val pctStr = if (idx == 3) "" else " ${if (pct >= 0) "+" else ""}${"%.2f".format(pct)}%"
                FilterChip(
                    selected = selectedWatchIdx == idx,
                    onClick = { selectedWatchIdx = idx },
                    modifier = Modifier.weight(1f),
                    label = { Text("$name\n${price.toInt()}$pctStr", fontSize = 9.sp, lineHeight = 11.sp) }
                )
            }
        }
        val pcr = state.selectedContract.pcr
        val isBullish = state.ema9 > state.ema21 && state.rsi14 >= 50.0
        val trendLabel = if (isBullish) "BULLISH" else "BEARISH"
        val trendColor = if (isBullish) Color(0xFF22C55E) else Color(0xFFEF4444)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("PCR: ${"%.2f".format(pcr)} • ${state.selectedContract.symbol} ₹${state.selectedContract.ltp}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Surface(color = trendColor.copy(alpha = 0.2f), shape = RoundedCornerShape(4.dp)) {
                Text(trendLabel, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = trendColor)
            }
        }
        state.detectedPattern?.let { pat ->
            Surface(color = Color(0xFF1E3A8A), shape = RoundedCornerShape(6.dp), modifier = Modifier.fillMaxWidth()) {
                Text("Pattern Alert: $pat", modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
            }
        }

        // Interactive TradingView-style Chart (Pinch-to-Zoom + Varying Candles + R1-R4/S1-S4 + Volume + Full Crosshair + RSI 70/30)
        val spot = when (selectedWatchIdx) {
            1 -> state.sensexSpot
            2 -> 52180.0
            3 -> state.selectedContract.ltp
            else -> state.niftySpot
        }
        val step = when (selectedWatchIdx) {
            1 -> 150.0
            3 -> (spot * 0.08).coerceAtLeast(5.0)
            else -> 50.0
        }
        Card(Modifier.fillMaxWidth().weight(1f)) {
            Column(Modifier.fillMaxSize().padding(6.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pinch ($candleCount) • R1-R4 / S1-S4", fontSize = 9.sp, color = Color(0xFF94A3B8))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("5m" to "FIVE_MINUTE", "30m" to "THIRTY_MINUTE", "1h" to "ONE_HOUR", "4h" to "ONE_DAY").forEach { (lbl, iv) ->
                            FilterChip(
                                selected = state.chartInterval == iv,
                                onClick = { vm.loadChartCandles(iv, selectedWatchIdx) },
                                modifier = Modifier.height(24.dp),
                                label = { Text(lbl, fontSize = 9.sp) }
                            )
                        }
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .pointerInput(Unit) {
                            detectTapGestures { offset -> crosshairPos = offset }
                        }
                        .pointerInput(Unit) {
                            detectTransformGestures { centroid, _, zoom, _ ->
                                if (zoom != 1f) {
                                    candleCount = (candleCount / zoom).toInt().coerceIn(10, 48)
                                }
                                crosshairPos = centroid
                            }
                        }
                ) {
                    Column(Modifier.fillMaxSize()) {
                        Canvas(Modifier.fillMaxWidth().weight(0.74f)) {
                            val rightAxisW = 90f
                            val chartW = (size.width - rightAxisW).coerceAtLeast(100f)
                            val h = size.height
                            val realCandles = state.chartCandles.takeLast(candleCount)
                            val count = if (realCandles.isNotEmpty()) realCandles.size else candleCount
                            val stepW = chartW / count

                            val realMin = if (realCandles.isNotEmpty()) realCandles.minOf { it.low } else (spot - step * 4.5)
                            val realMax = if (realCandles.isNotEmpty()) realCandles.maxOf { it.high } else (spot + step * 4.5)
                            val minP = minOf(realMin, spot - step * 4.5)
                            val maxP = maxOf(realMax, spot + step * 4.5)
                            val rangeP = (maxP - minP).coerceAtLeast(1.0)
                            fun priceToY(p: Double): Float = (h - ((p - minP) / rangeP) * h).toFloat().coerceIn(4f, h - 4f)

                            val textPaint = android.graphics.Paint().apply {
                                color = android.graphics.Color.parseColor("#94A3B8")
                                textSize = 20f
                                isAntiAlias = true
                            }

                            val swingHighs = if (realCandles.size >= 5) {
                                (1 until realCandles.size - 1)
                                    .filter { realCandles[it].high > realCandles[it - 1].high && realCandles[it].high > realCandles[it + 1].high }
                                    .map { realCandles[it].high }
                                    .distinct()
                                    .sortedDescending()
                                    .take(4)
                            } else emptyList()
                            val swingLows = if (realCandles.size >= 5) {
                                (1 until realCandles.size - 1)
                                    .filter { realCandles[it].low < realCandles[it - 1].low && realCandles[it].low < realCandles[it + 1].low }
                                    .map { realCandles[it].low }
                                    .distinct()
                                    .sorted()
                                    .take(4)
                            } else emptyList()

                            val rLevels = if (swingHighs.isNotEmpty()) swingHighs else (1..4).map { spot + step * it }
                            val sLevels = if (swingLows.isNotEmpty()) swingLows else (1..4).map { spot - step * it }

                            rLevels.forEachIndexed { idx, rPrice ->
                                val ry = priceToY(rPrice)
                                drawLine(Color(0xFFEF4444).copy(alpha = 0.45f), Offset(0f, ry), Offset(chartW, ry), strokeWidth = 1.5f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                                drawContext.canvas.nativeCanvas.drawText("R${idx + 1} ${rPrice.toInt()}", chartW + 6f, ry + 7f, textPaint)
                            }
                            sLevels.forEachIndexed { idx, sPrice ->
                                val sy = priceToY(sPrice)
                                drawLine(Color(0xFF22C55E).copy(alpha = 0.45f), Offset(0f, sy), Offset(chartW, sy), strokeWidth = 1.5f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                                drawContext.canvas.nativeCanvas.drawText("S${idx + 1} ${sPrice.toInt()}", chartW + 6f, sy + 7f, textPaint)
                            }

                            var prevEmaX = 0f
                            var prevEmaY = h * 0.5f
                            var prevStX = 0f
                            var prevStY = h * 0.6f
                            for (i in 0 until count) {
                                val x = i * stepW + stepW * 0.5f
                                val (o, c, hi, lo) = if (realCandles.isNotEmpty()) {
                                    val rc = realCandles[i]
                                    listOf(rc.open, rc.close, rc.high, rc.low)
                                } else {
                                    val wave = kotlin.math.sin(i * 0.45f) * (step * 1.4) + kotlin.math.cos(i * 0.23f) * (step * 0.6)
                                    val bodyMult = 0.25 + ((i * 13) % 7) * 0.12
                                    val isG = (i * 5 + 1) % 3 != 0
                                    val op = spot + wave - (if (isG) step * bodyMult else -step * bodyMult)
                                    val cl = spot + wave + (if (isG) step * bodyMult else -step * bodyMult)
                                    listOf(op, cl, maxOf(op, cl) + step * 0.2, minOf(op, cl) - step * 0.2)
                                }
                                val isGreen = c >= o
                                val cColor = if (isGreen) Color(0xFF22C55E) else Color(0xFFEF4444)

                                val volH = (h * 0.16f) * (0.25f + ((i * 7) % 8) * 0.09f)
                                drawRect(cColor.copy(alpha = 0.28f), Offset(x - stepW * 0.28f, h - volH), Size(stepW * 0.56f, volH))

                                val topY = priceToY(maxOf(o, c))
                                val botY = priceToY(minOf(o, c))
                                drawLine(cColor, Offset(x, priceToY(hi)), Offset(x, priceToY(lo)), strokeWidth = 2f)
                                drawRect(cColor, Offset(x - stepW * 0.26f, topY), Size(stepW * 0.52f, (botY - topY).coerceAtLeast(3f)))

                                val emaY = (topY + botY) * 0.5f
                                val stY = emaY + if (isBullish) 18f else -18f
                                if (i > 0) {
                                    drawLine(Color(0xFF38BDF8), Offset(prevEmaX, prevEmaY), Offset(x, emaY), strokeWidth = 2f)
                                    drawLine(if (isBullish) Color(0xFF22C55E) else Color(0xFFEF4444), Offset(prevStX, prevStY), Offset(x, stY), strokeWidth = 1.8f)
                                }
                                prevEmaX = x; prevEmaY = emaY
                                prevStX = x; prevStY = stY
                            }

                            val ltpY = priceToY(spot)
                            drawRect(Color(0xFFEF4444), Offset(chartW + 2f, ltpY - 14f), Size(rightAxisW - 4f, 28f))
                            val ltpPaint = android.graphics.Paint().apply {
                                color = android.graphics.Color.WHITE
                                textSize = 20f
                                isFakeBoldText = true
                                isAntiAlias = true
                            }
                            drawContext.canvas.nativeCanvas.drawText("${spot.toInt()}", chartW + 8f, ltpY + 7f, ltpPaint)

                            // Full Crosshair (defaults to current candle + current LTP, or follows touch/drag)
                            val lastCandleX = ((count - 1) * stepW + stepW * 0.5f).coerceIn(0f, chartW)
                            val cx = crosshairPos?.x?.coerceIn(0f, chartW) ?: lastCandleX
                            val cy = crosshairPos?.y?.coerceIn(0f, h) ?: ltpY
                            drawLine(Color.White.copy(alpha = 0.7f), Offset(cx, 0f), Offset(cx, h), strokeWidth = 1.5f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                            drawLine(Color.White.copy(alpha = 0.7f), Offset(0f, cy), Offset(chartW, cy), strokeWidth = 1.5f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                        }
                        // X-Axis Time Labels
                        Row(Modifier.fillMaxWidth().padding(end = 36.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf("09:30", "11:00", "12:30", "14:00", "15:15").forEach { t ->
                                Text(t, fontSize = 9.sp, color = Color(0xFF94A3B8))
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 2.dp))
                        Text("RSI(14): ${"%.1f".format(state.rsi14)}", fontSize = 9.sp, color = Color(0xFF38BDF8))
                        Canvas(Modifier.fillMaxWidth().weight(0.26f)) {
                            val rightAxisW = 90f
                            val w = (size.width - rightAxisW).coerceAtLeast(100f)
                            val h = size.height
                            val rsiPaint = android.graphics.Paint().apply {
                                color = android.graphics.Color.parseColor("#94A3B8")
                                textSize = 18f
                                isAntiAlias = true
                            }
                            drawLine(Color(0xFF22C55E).copy(alpha = 0.6f), Offset(0f, h * 0.3f), Offset(w, h * 0.3f), strokeWidth = 1.2f)
                            drawContext.canvas.nativeCanvas.drawText("70", w + 8f, h * 0.3f + 6f, rsiPaint)
                            drawLine(Color(0xFFEF4444).copy(alpha = 0.6f), Offset(0f, h * 0.7f), Offset(w, h * 0.7f), strokeWidth = 1.2f)
                            drawContext.canvas.nativeCanvas.drawText("30", w + 8f, h * 0.7f + 6f, rsiPaint)

                            var px = 0f
                            var py = h * 0.5f
                            for (i in 1..candleCount) {
                                val x = (i / candleCount.toFloat()) * w
                                val y = h * (0.5f - kotlin.math.sin(i * 0.4f) * 0.28f)
                                drawLine(Color(0xFF38BDF8), Offset(px, py), Offset(x, y), strokeWidth = 2f)
                                px = x; py = y
                            }
                            // Vertical Crosshair extends into RSI pane + current RSI horizontal line & badge
                            val cx = crosshairPos?.x?.coerceIn(0f, w) ?: w
                            val rsiY = (h * (1f - (state.rsi14.toFloat() / 100f))).coerceIn(4f, h - 4f)
                            drawLine(Color.White.copy(alpha = 0.7f), Offset(cx, 0f), Offset(cx, h), strokeWidth = 1.5f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
                            drawLine(Color(0xFF38BDF8).copy(alpha = 0.6f), Offset(0f, rsiY), Offset(w, rsiY), strokeWidth = 1f, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                            drawRect(Color(0xFF0284C7), Offset(w + 2f, rsiY - 11f), Size(rightAxisW - 4f, 22f))
                            val rsiBadgePaint = android.graphics.Paint().apply {
                                color = android.graphics.Color.WHITE
                                textSize = 18f
                                isFakeBoldText = true
                                isAntiAlias = true
                            }
                            drawContext.canvas.nativeCanvas.drawText("${"%.1f".format(state.rsi14)}", w + 8f, rsiY + 6f, rsiBadgePaint)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardTab(
    state: MainUiState,
    activePreset: RiskPresetEntity,
    presets: List<RiskPresetEntity>,
    selectedPresetIdx: Int,
    onSelectPreset: (Int) -> Unit,
    vm: TradingViewModel
) {
    var slText by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }
    var notesText by remember { mutableStateOf("") }
    var customSymbol by remember { mutableStateOf(state.selectedContract.symbol) }
    var customLtp by remember { mutableStateOf(state.selectedContract.ltp.toString()) }
    var pendingLiveSide by remember { mutableStateOf<String?>(null) }
    var showEditPreset by remember { mutableStateOf(false) }
    var autoExpiry by remember { mutableStateOf(true) }
    var tapToSelectStrike by remember { mutableStateOf(false) }

    val sizing = TradingEngine.calculateWholeLotSize(
        activePreset,
        state.selectedContract.ltp,
        state.selectedContract.lotSize
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Index Overview Row
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IndexTile("NIFTY 50", state.niftySpot, state.niftyChangePct, Modifier.weight(1f))
                IndexTile("SENSEX", state.sensexSpot, state.sensexChangePct, Modifier.weight(1f))
                IndexTile("GIFT NIFTY", state.giftNiftySpot, state.giftNiftyChangePct, Modifier.weight(1f))
            }
        }

        // Market & Strategy Row
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = state.market == MarketType.NIFTY,
                            onClick = { vm.setMarket(MarketType.NIFTY) },
                            label = { Text("NIFTY (NFO)", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = state.market == MarketType.SENSEX,
                            onClick = { vm.setMarket(MarketType.SENSEX) },
                            label = { Text("SENSEX (BFO)", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = state.market == MarketType.MCX,
                            onClick = { vm.setMarket(MarketType.MCX) },
                            label = { Text("MCX", fontSize = 11.sp) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.productType == "INTRADAY",
                            onClick = { vm.setProductType("INTRADAY") },
                            label = { Text("Intraday", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = state.productType == "CARRYFORWARD",
                            onClick = { vm.setProductType("CARRYFORWARD") },
                            label = { Text("Delivery (Carryforward)", fontSize = 11.sp) }
                        )
                    }
                    if (state.market == MarketType.NIFTY || state.market == MarketType.SENSEX) {
                        val isSensex = state.market == MarketType.SENSEX
                        val step = if (isSensex) 100 else 50
                        val spot = if (isSensex) state.sensexSpot else state.niftySpot
                        val prefix = if (isSensex) "SENSEX" else "NIFTY"
                        val atm = ((spot / step).toInt() * step)
                        val strikes = (-10..10).map { atm + (it * step) }
                        val expiries = listOf("Nearest Weekly", "Next Weekly", "Monthly")
                        val sides = listOf("CE", "PE")

                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto-Select Expiry (${state.selectedContract.expiry})", fontSize = 12.sp)
                            Switch(checked = autoExpiry, onCheckedChange = { autoExpiry = it })
                        }
                        if (!autoExpiry) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                expiries.forEach { exp ->
                                    FilterChip(
                                        selected = state.selectedContract.expiry == exp,
                                        onClick = {
                                            val sym = "NIFTY ${state.selectedContract.strikePrice.toInt()} ${state.selectedContract.optionType}"
                                            vm.updateContractQuote(sym, state.selectedContract.ltp, state.selectedContract.lotSize, state.selectedContract.optionType, state.selectedContract.token)
                                        },
                                        label = { Text(exp, fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            sides.forEach { side ->
                                FilterChip(
                                    selected = state.selectedContract.optionType == side,
                                    onClick = {
                                        val sym = "NIFTY ${state.selectedContract.strikePrice.toInt()} $side"
                                        vm.updateContractQuote(sym, state.selectedContract.ltp, state.selectedContract.lotSize, side, state.selectedContract.token)
                                    },
                                    label = { Text(side, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Strike Chain (Scrollable)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Tap Select", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                Spacer(Modifier.width(4.dp))
                                Switch(checked = tapToSelectStrike, onCheckedChange = { tapToSelectStrike = it })
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Strike", fontSize = 11.sp, color = Color(0xFF94A3B8), modifier = Modifier.weight(1f))
                            Text("CE LTP / OI", fontSize = 11.sp, color = Color(0xFF22C55E), modifier = Modifier.weight(1.2f))
                            Text("PE LTP / OI", fontSize = 11.sp, color = Color(0xFFEF4444), modifier = Modifier.weight(1.2f))
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(210.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(strikes) { strike ->
                                val dist = (strike - atm) / step
                                val ceLtp = (115.0 - dist * 22.0).coerceAtLeast(12.0)
                                val peLtp = (110.0 + dist * 22.0).coerceAtLeast(12.0)
                                val ceOi = "${(18 + kotlin.math.abs(dist) * 4)}L"
                                val peOi = "${(21 + kotlin.math.abs(dist) * 3)}L"
                                val isSelected = state.selectedContract.strikePrice.toInt() == strike
                                Surface(
                                    color = if (isSelected) Color(0xFF1E3A8A) else Color(0xFF0F172A),
                                    shape = RoundedCornerShape(6.dp),
                                    onClick = {
                                        if (tapToSelectStrike) {
                                            val side = state.selectedContract.optionType
                                            val ltp = if (side == "CE") ceLtp else peLtp
                                            vm.updateContractQuote("$prefix $strike $side", ltp, state.selectedContract.lotSize, side, state.selectedContract.token)
                                        }
                                    }
                                ) {
                                    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("$strike", fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        Text("₹${"%.1f".format(ceLtp)} / $ceOi", fontSize = 11.sp, modifier = Modifier.weight(1.2f))
                                        Text("₹${"%.1f".format(peLtp)} / $peOi", fontSize = 11.sp, modifier = Modifier.weight(1.2f))
                                    }
                                }
                            }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TradingEngine.mcxRoots.take(4).forEach { root ->
                                FilterChip(
                                    selected = state.selectedMcxRoot == root,
                                    onClick = { vm.setMcxRoot(root) },
                                    label = { Text(root, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Exit (SL / Target / Trail)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Switch(checked = state.autoExitEnabled, onCheckedChange = { vm.setAutoExitEnabled(it) })
                    }
                    val runAll = if (state.mode == TradeMode.PAPER) state.runAllStrategiesInPaper else state.runAllStrategiesInLive
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Run All Strategies (${state.mode.name})", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Switch(checked = runAll, onCheckedChange = { vm.setRunAllStrategies(it) })
                    }
                    if (!runAll) {
                        Text("Strategy: ${state.selectedStrategy}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TradingEngine.strategies.take(3).forEach { strat ->
                                FilterChip(
                                    selected = state.selectedStrategy == strat,
                                    onClick = { vm.setStrategy(strat) },
                                    label = { Text(strat, fontSize = 10.sp) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Preset 1-5 Selector (compact single row + Edit button)
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                presets.forEachIndexed { idx, p ->
                    FilterChip(
                        selected = idx == selectedPresetIdx,
                        onClick = { onSelectPreset(idx) },
                        modifier = Modifier.weight(1f),
                        label = {
                            Text(
                                "P${p.presetNumber}\n₹${(p.capital / 1000).toInt()}k",
                                fontSize = 10.sp,
                                lineHeight = 12.sp
                            )
                        }
                    )
                }
                IconButton(onClick = { showEditPreset = true }) {
                    Icon(Icons.Default.Edit, contentDescription = "Customize Preset")
                }
            }
        }

        // Selected Contract & Sizing
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(state.selectedContract.symbol, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "LTP: ₹${state.selectedContract.ltp}",
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF38BDF8),
                            fontSize = 16.sp
                        )
                    }
                    Text(
                        "Lot: ${state.selectedContract.lotSize} | Bid/Ask: ${state.selectedContract.bid}/${state.selectedContract.ask} | PCR: ${state.selectedContract.pcr}",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                    Text(
                        "Sizing (${activePreset.name}): ${sizing.reason}",
                        fontSize = 12.sp,
                        color = if (sizing.lots > 0) Color(0xFF22C55E) else Color(0xFFEF4444)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customSymbol,
                            onValueChange = { customSymbol = it },
                            label = { Text("Symbol") },
                            modifier = Modifier.weight(1.4f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = customLtp,
                            onValueChange = { customLtp = it },
                            label = { Text("LTP") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                val ltp = customLtp.toDoubleOrNull() ?: state.selectedContract.ltp
                                vm.updateContractQuote(
                                    customSymbol,
                                    ltp,
                                    state.selectedContract.lotSize,
                                    state.selectedContract.optionType,
                                    state.selectedContract.token
                                )
                            },
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) { Text("Set") }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = slText,
                            onValueChange = { slText = it },
                            label = { Text("Stop Loss") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = targetText,
                            onValueChange = { targetText = it },
                            label = { Text("Target") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Trade Notes") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    LaunchedEffect(state.chartCandles, state.liveAutoEnabled, state.mode, activePreset) {
                        vm.evaluateAutoSignals(activePreset)
                    }

                    if (state.mode == TradeMode.LIVE) {
                        Text("Live Auto-Trading (Preset: ${activePreset.name})", fontWeight = FontWeight.Bold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = state.liveAutoEnabled,
                                onClick = { vm.setLiveAutoEnabled(true) },
                                label = { Text("Auto") }
                            )
                            FilterChip(
                                selected = !state.liveAutoEnabled,
                                onClick = { vm.setLiveAutoEnabled(false) },
                                label = { Text("Off") }
                            )
                        }
                        Text("Strategy Mode", fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !state.liveMultiStrategy,
                                onClick = { vm.setLiveMultiStrategy(false) },
                                label = { Text("Single Strategy") }
                            )
                            FilterChip(
                                selected = state.liveMultiStrategy,
                                onClick = { vm.setLiveMultiStrategy(true) },
                                label = { Text("Multi-Strategy") }
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TradingEngine.ALL_STRATEGIES.forEach { strat ->
                                FilterChip(
                                    selected = state.selectedStrategies.contains(strat),
                                    onClick = { vm.toggleStrategy(strat) },
                                    label = { Text(strat) }
                                )
                            }
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (state.mode == TradeMode.LIVE && state.confirmLiveOrder) {
                                    pendingLiveSide = "BUY"
                                } else {
                                    vm.placeOrder(
                                        activePreset,
                                        "BUY",
                                        slText.toDoubleOrNull(),
                                        targetText.toDoubleOrNull(),
                                        notesText
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            modifier = Modifier.weight(1f),
                            enabled = sizing.lots > 0
                        ) {
                            Text("BUY (${sizing.lots} Lot)")
                        }
                        Button(
                            onClick = {
                                if (state.mode == TradeMode.LIVE && state.confirmLiveOrder) {
                                    pendingLiveSide = "SELL"
                                } else {
                                    vm.placeOrder(
                                        activePreset,
                                        "SELL",
                                        slText.toDoubleOrNull(),
                                        targetText.toDoubleOrNull(),
                                        notesText
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            modifier = Modifier.weight(1f),
                            enabled = sizing.lots > 0
                        ) {
                            Text("SELL (${sizing.lots} Lot)")
                        }
                    }
                    }
                }
            }
        }
    }

    if (pendingLiveSide != null) {
        val side = pendingLiveSide!!
        AlertDialog(
            onDismissRequest = { pendingLiveSide = null },
            title = { Text("Confirm LIVE Order") },
            text = {
                Text(
                    "Place REAL broker order?\n\n" +
                        "Side: $side\n" +
                        "Symbol: ${state.selectedContract.symbol}\n" +
                        "Qty: ${sizing.quantity} (${sizing.lots} lot)\n" +
                        "LTP: ₹${state.selectedContract.ltp}"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.placeOrder(
                            activePreset,
                            side,
                            slText.toDoubleOrNull(),
                            targetText.toDoubleOrNull(),
                            notesText
                        )
                        pendingLiveSide = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) { Text("Confirm LIVE $side") }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingLiveSide = null }) { Text("Cancel") }
            }
        )
    }

    if (showEditPreset) {
        var capText by remember(activePreset) { mutableStateOf(activePreset.capital.toInt().toString()) }
        var riskText by remember(activePreset) { mutableStateOf(activePreset.riskPercent.toString()) }
        var expText by remember(activePreset) { mutableStateOf(activePreset.maxExposurePercent.toString()) }
        var lotsText by remember(activePreset) { mutableStateOf(activePreset.maxLots.toString()) }
        var dailyText by remember(activePreset) { mutableStateOf(activePreset.maxDailyTrades.toString()) }

        AlertDialog(
            onDismissRequest = { showEditPreset = false },
            title = { Text("Customize ${activePreset.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = capText, onValueChange = { capText = it }, label = { Text("Capital (₹)") }, singleLine = true)
                    OutlinedTextField(value = riskText, onValueChange = { riskText = it }, label = { Text("Risk %") }, singleLine = true)
                    OutlinedTextField(value = expText, onValueChange = { expText = it }, label = { Text("Max Exposure %") }, singleLine = true)
                    OutlinedTextField(value = lotsText, onValueChange = { lotsText = it }, label = { Text("Max Lots") }, singleLine = true)
                    OutlinedTextField(value = dailyText, onValueChange = { dailyText = it }, label = { Text("Max Daily Trades") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    vm.savePreset(
                        activePreset.copy(
                            capital = capText.toDoubleOrNull() ?: activePreset.capital,
                            riskPercent = riskText.toDoubleOrNull() ?: activePreset.riskPercent,
                            maxExposurePercent = expText.toDoubleOrNull() ?: activePreset.maxExposurePercent,
                            maxLots = lotsText.toIntOrNull() ?: activePreset.maxLots,
                            maxDailyTrades = dailyText.toIntOrNull() ?: activePreset.maxDailyTrades
                        )
                    )
                    showEditPreset = false
                }) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEditPreset = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun IndexTile(title: String, value: Double, pct: Double, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(Modifier.padding(8.dp)) {
            Text(title, fontSize = 10.sp, color = Color(0xFF94A3B8))
            Text("${"%.1f".format(value)}", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                "${if (pct >= 0) "+" else ""}${"%.2f".format(pct)}%",
                fontSize = 11.sp,
                color = if (pct >= 0) Color(0xFF22C55E) else Color(0xFFEF4444)
            )
        }
    }
}

@Composable
fun PosAndJournalTab(
    openTrades: List<TradeEntity>,
    closedTrades: List<TradeEntity>,
    paperPnl: Double,
    livePnl: Double,
    state: MainUiState,
    vm: TradingViewModel
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            PositionsTab(openTrades = openTrades, vm = vm)
        }
        HorizontalDivider()
        Box(Modifier.weight(1f)) {
            JournalTab(closedTrades = closedTrades, paperPnl = paperPnl, livePnl = livePnl, state = state, vm = vm)
        }
    }
}

@Composable
fun PositionsTab(openTrades: List<TradeEntity>, vm: TradingViewModel) {
    var posMode by remember { mutableStateOf("LIVE") }
    val filtered = openTrades.filter { it.mode == posMode }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = posMode == "LIVE",
                onClick = { posMode = "LIVE" },
                label = { Text("Live Positions (${openTrades.count { it.mode == "LIVE" }})") }
            )
            FilterChip(
                selected = posMode == "PAPER",
                onClick = { posMode = "PAPER" },
                label = { Text("Paper Positions (${openTrades.count { it.mode == "PAPER" }})") }
            )
        }
        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No open $posMode positions", color = Color(0xFF94A3B8))
            }
            return
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { trade ->
            var exitPriceText by remember { mutableStateOf(trade.entryPrice.toString()) }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${trade.mode} • ${trade.side} ${trade.symbol}", fontWeight = FontWeight.Bold)
                        Text("${trade.lots} lot (${trade.quantity} qty)", fontSize = 12.sp)
                    }
                    Text("Entry: ₹${trade.entryPrice} | Strategy: ${trade.strategy}", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = exitPriceText,
                            onValueChange = { exitPriceText = it },
                            label = { Text("Exit Price") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(onClick = {
                            val exit = exitPriceText.toDoubleOrNull() ?: trade.entryPrice
                            vm.closeTrade(trade, exit)
                        }) {
                            Text("Close")
                        }
                    }
                }
            }
        }
    }
}
}

@Composable
fun JournalTab(
    closedTrades: List<TradeEntity>,
    paperPnl: Double,
    livePnl: Double,
    state: MainUiState,
    vm: TradingViewModel
) {
    var subTab by remember { mutableIntStateOf(0) }
    var interval by remember { mutableStateOf("FIVE_MINUTE") }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text("Trade Journal") })
            FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text("Backtest (What-If)") })
        }
        Spacer(Modifier.height(8.dp))
        if (subTab == 1) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Strategy Backtest • ${state.selectedStrategy}", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = interval == "FIVE_MINUTE", onClick = { interval = "FIVE_MINUTE" }, label = { Text("5m") })
                        FilterChip(selected = interval == "ONE_HOUR", onClick = { interval = "ONE_HOUR" }, label = { Text("1h") })
                        Button(onClick = { vm.runStrategyBacktest(interval) }, enabled = !state.isBacktesting) {
                            Text(if (state.isBacktesting) "Running..." else "Run Backtest")
                        }
                    }
                    state.backtestResult?.let { r ->
                        Text("Trades: ${r.totalTrades} | Wins: ${r.wins} (${"%.1f".format(r.winRatePct)}%)", fontWeight = FontWeight.Medium)
                        Text(
                            "Net Points: ${"%.2f".format(r.netPnlPoints)} | Max DD: ${"%.2f".format(r.maxDrawdownPoints)}",
                            color = if (r.netPnlPoints >= 0) Color(0xFF22C55E) else Color(0xFFEF4444),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            return
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Card(Modifier.weight(1f)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Paper P&L", fontSize = 12.sp, color = Color(0xFF94A3B8))
                        Text(
                            "₹${"%.2f".format(paperPnl)}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = if (paperPnl >= 0) Color(0xFF22C55E) else Color(0xFFEF4444)
                        )
                    }
                }
                Card(Modifier.weight(1f)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("Live P&L", fontSize = 12.sp, color = Color(0xFF94A3B8))
                        Text(
                            "₹${"%.2f".format(livePnl)}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = if (livePnl >= 0) Color(0xFF22C55E) else Color(0xFFEF4444)
                        )
                    }
                }
            }
        }
        items(closedTrades, key = { it.id }) { trade ->
            Card(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.padding(12.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("${trade.mode} • ${trade.symbol}", fontWeight = FontWeight.Bold)
                        Text("Entry ₹${trade.entryPrice} → Exit ₹${trade.exitPrice ?: 0.0}", fontSize = 12.sp, color = Color(0xFF94A3B8))
                    }
                    Text(
                        "₹${"%.2f".format(trade.realizedPnl)}",
                        fontWeight = FontWeight.Bold,
                        color = if (trade.realizedPnl >= 0) Color(0xFF22C55E) else Color(0xFFEF4444)
                    )
                }
            }
        }
    }
}
}

@Composable
fun SettingsTab(state: MainUiState, vm: TradingViewModel) {
    var apiKey by remember { mutableStateOf(state.apiKey) }
    var clientCode by remember { mutableStateOf(state.clientCode) }
    var pin by remember { mutableStateOf(state.pin) }
    var totp by remember { mutableStateOf("") }
    var expandApi by remember { mutableStateOf(false) }
    var expandAlerts by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { UpdateSettings() }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("API Settings (Angel One)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                if (state.isConnected) "Connected" else "Not connected",
                                fontSize = 11.sp,
                                color = if (state.isConnected) Color(0xFF22C55E) else Color(0xFF94A3B8)
                            )
                        }
                        OutlinedButton(onClick = { expandApi = !expandApi }) {
                            Text(if (expandApi) "Hide" else "Open", fontSize = 12.sp)
                        }
                    }
                    if (expandApi) {
                        OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = clientCode, onValueChange = { clientCode = it }, label = { Text("Client Code") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = pin, onValueChange = { pin = it }, label = { Text("PIN (saved encrypted)") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = totp, onValueChange = { totp = it }, label = { Text("6-digit TOTP") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.loginAngelOne(apiKey, clientCode, pin, totp) }) { Text("Connect") }
                            if (state.isConnected) {
                                OutlinedButton(onClick = { vm.disconnectAngelOne() }) { Text("Disconnect") }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Balance: ${state.brokerBalance?.let { "₹${"%.2f".format(it)}" } ?: "Not fetched"}", fontSize = 13.sp)
                            OutlinedButton(onClick = { vm.refreshBrokerBalance() }) { Text("Refresh", fontSize = 12.sp) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Bypass Margin Check (Live)", fontSize = 13.sp)
                            Switch(checked = state.bypassMarginCheck, onCheckedChange = { vm.setBypassMarginCheck(it) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Arm Live Trading (Real Orders)", fontSize = 13.sp)
                            Switch(checked = state.liveTradeArmed, onCheckedChange = { vm.setLiveTradeArmed(it) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Confirm Before Live Order", fontSize = 13.sp)
                            Switch(checked = state.confirmLiveOrder, onCheckedChange = { vm.setConfirmLiveOrder(it) })
                        }
                    }
                }
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Alert Settings", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        OutlinedButton(onClick = { expandAlerts = !expandAlerts }) {
                            Text(if (expandAlerts) "Hide" else "Open", fontSize = 12.sp)
                        }
                    }
                    if (expandAlerts) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Trade & Alert Notifications", fontSize = 13.sp)
                            Switch(checked = state.notificationsEnabled, onCheckedChange = { vm.setNotificationsEnabled(it) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Vibration on Alerts / Orders", fontSize = 13.sp)
                            Switch(checked = state.vibrationEnabled, onCheckedChange = { vm.setVibrationEnabled(it) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Live Mode Alerts", fontSize = 13.sp)
                            Switch(checked = state.liveAlertsEnabled, onCheckedChange = { vm.setLiveAlertsEnabled(it) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Paper Mode Alerts", fontSize = 13.sp)
                            Switch(checked = state.paperAlertsEnabled, onCheckedChange = { vm.setPaperAlertsEnabled(it) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Entry Order Alerts", fontSize = 13.sp)
                            Switch(checked = state.entryAlertsEnabled, onCheckedChange = { vm.setEntryAlertsEnabled(it) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Exit / SL / Target Alerts", fontSize = 13.sp)
                            Switch(checked = state.exitAlertsEnabled, onCheckedChange = { vm.setExitAlertsEnabled(it) })
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Manual Intervention Alerts", fontSize = 13.sp)
                            Switch(checked = state.manualInterventionAlertsEnabled, onCheckedChange = { vm.setManualInterventionAlertsEnabled(it) })
                        }
                    }
                }
            }
        }
    }
}
