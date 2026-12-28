package com.fnotrader.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.fnotrader.android.ui.SignalDashboard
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
    val livePnl by vm.liveRealizedPnl.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedPresetIdx by remember { mutableIntStateOf(0) }
    val activePreset = presets.getOrNull(selectedPresetIdx)
        ?: RiskPresetEntity(1, "Preset 1", 5000.0, 0.5, 50.0, 1, 15, true)

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, state.isConnected, state.market, state.chartInterval,
        state.mode, state.liveAutoEnabled, state.liveTradeArmed, state.selectedStrategies,
        state.rsiFilterEnabled, state.rsiBuyMinimum, state.rsiSellMaximum,
        state.selectedContract.token, state.brokerContractVerified, activePreset) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                vm.refreshTradingCycle(activePreset)
                delay(30_000)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("F&O Trader", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                color = Color(0xFF991B1B),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "LIVE",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                        val activePnl = livePnl
                        Text(
                            text = "P&L: ₹${"%.2f".format(activePnl)}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activePnl >= 0) Color(0xFF22C55E) else Color(0xFFEF4444)
                        )
                    }
                },
                actions = {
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
                    label = { Text("Criteria", fontSize = 10.sp) }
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
                    label = { Text("Orders (${openTrades.size})", fontSize = 10.sp) }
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
                0 -> SignalDashboard(state = state, activePreset = activePreset, vm = vm)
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
    var brokerLotSize by remember(state.selectedContract.lotSize) { mutableStateOf(state.selectedContract.lotSize.toString()) }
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
                    Text("Choose automatic entry rules and inspect their actual values on the Criteria tab.")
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
                        "Broker contract lot size: ${state.selectedContract.lotSize}",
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
                            label = { Text("Exact broker symbol") },
                            modifier = Modifier.weight(1.4f),
                            singleLine = true
                        )
                    }

                    OutlinedTextField(value = brokerLotSize, onValueChange = { brokerLotSize = it }, label = { Text("Broker contract lot size") }, singleLine = true)
                    OutlinedButton(onClick = { vm.verifyBrokerContract(customSymbol, brokerLotSize.toIntOrNull()) }) { Text("Verify exact broker symbol and quote") }
                    Text(if (state.brokerContractVerified) "Verified: ${state.selectedContract.symbol}" else "Enter the exact broker trading symbol, including expiry, and its lot size. All orders are Live and use the verified broker quote.")

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = slText,
                            onValueChange = { slText = it },
                            label = { Text("Journal SL (not a broker exit)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = targetText,
                            onValueChange = { targetText = it },
                            label = { Text("Journal target (not a broker exit)") },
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

                    // Manual entries use the same verified Live execution path as automatic entries.
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                if (state.confirmLiveOrder) {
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
                                if (state.confirmLiveOrder) {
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
fun PosAndJournalTab(
    openTrades: List<TradeEntity>,
    closedTrades: List<TradeEntity>,
    livePnl: Double,
    state: MainUiState,
    vm: TradingViewModel
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            PositionsTab(openTrades = openTrades, vm = vm, mode = state.mode)
        }
        HorizontalDivider()
        Box(Modifier.weight(1f)) {
            JournalTab(closedTrades = closedTrades, livePnl = livePnl, state = state, vm = vm)
        }
    }
}

@Composable
fun PositionsTab(openTrades: List<TradeEntity>, vm: TradingViewModel, mode: TradeMode) {
    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Live broker orders (${openTrades.size})", style = MaterialTheme.typography.titleMedium)
            Text("Submitted orders are tracked here. Check fills and manage exits in the broker application.")
        }
        if (openTrades.isEmpty()) item { Text("No submitted Live orders.") }
        items(openTrades, key = { it.id }) { trade ->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${trade.side} ${trade.symbol}", fontWeight = FontWeight.Bold)
                Text("${trade.quantity} qty (${trade.lots} lot) • ${trade.strategy}")
                Text("Broker order ID: ${trade.brokerOrderId ?: "Unavailable"}")
                Text("Quote at submission: ${trade.entryPrice}; this is not a confirmed fill price.")
            } }
        }
    }
}

@Composable
fun JournalTab(
    closedTrades: List<TradeEntity>,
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
