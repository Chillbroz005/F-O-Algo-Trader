package com.fnotrader.android.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.fnotrader.android.data.local.RiskPresetEntity
import com.fnotrader.android.domain.*

@Composable
fun SignalDashboard(state: MainUiState, activePreset: RiskPresetEntity, vm: TradingViewModel) {
    val automatic = state.liveAutoEnabled
    val reports = SignalAnalysis.reports(state.chartCandles, if (state.rsiFilterEnabled) RsiEntryFilter(state.rsiBuyMinimum, state.rsiSellMaximum) else null)
    val sizing = TradingEngine.calculateWholeLotSize(activePreset, state.selectedContract.ltp, state.selectedContract.lotSize)
    var buyRsi by remember(state.rsiBuyMinimum) { mutableStateOf(state.rsiBuyMinimum.toString()) }
    var sellRsi by remember(state.rsiSellMaximum) { mutableStateOf(state.rsiSellMaximum.toString()) }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("Trade criteria", style = MaterialTheme.typography.headlineSmall)
            Text("Live trading only. 1. Connect in Settings. 2. Verify a contract and risk preset in Setup. 3. Arm orders here; enable automatic entry or use manual BUY/SELL in Setup.")
        }
        item {
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${state.mode.name} • ${state.market.name} • ${activePreset.name}", style = MaterialTheme.typography.titleMedium)
                Text("${state.selectedContract.symbol} • ${state.selectedContract.lotSize} units/lot")
                Text("Sizing: ${sizing.reason}")
                Text("${if (state.brokerContractVerified) "Verified broker contract" else "Contract needs verification in Setup"}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Automatic entry")
                    Switch(checked = automatic, onCheckedChange = vm::setAutomaticEntry)
                }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Arm real broker orders")
                        Switch(checked = state.liveTradeArmed, onCheckedChange = vm::setLiveTradeArmed)
                    }
                    Text("Live entries need a connected session, verified contract, affordable lot, and broker funds. BUY/SELL applies to the selected contract.")
                Text("Automatic entry OFF means manual control in Setup. Orders stay Live; disarm broker orders to stop new entries.")
                Text(state.autoTradeStatus, color = MaterialTheme.colorScheme.primary)
                Text("Last evaluated: ${state.chartCandles.lastOrNull()?.timestamp ?: "Waiting for market data"}")
                Text("Signal source: ${if (state.market == MarketType.MCX) state.selectedContract.symbol else "${state.market.name} underlying index"}. BUY/SELL applies to the selected contract.")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("5m" to "FIVE_MINUTE", "30m" to "THIRTY_MINUTE", "1h" to "ONE_HOUR").forEach { (label, interval) ->
                        FilterChip(selected = state.chartInterval == interval, onClick = { vm.setSignalInterval(interval) }, label = { Text(label) })
                    }
                }
            } }
        }
        item {
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Strategies", style = MaterialTheme.typography.titleMedium)
                TradingEngine.ALL_STRATEGIES.forEach { id ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Checkbox(checked = id in state.selectedStrategies, onCheckedChange = { vm.toggleStrategy(id) })
                        Text(SignalAnalysis.label(id))
                    }
                }
                Text("At least one strategy stays selected. Each selected strategy can enter once per completed candle.")
                Text("RSI 14 actual: ${SignalAnalysis.rsi(state.chartCandles.map { it.close })?.let { "%.2f".format(it) } ?: "Waiting for data"}")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add RSI entry filter")
                    Switch(checked = state.rsiFilterEnabled, onCheckedChange = vm::setRsiFilterEnabled)
                }
                if (state.rsiFilterEnabled) {
                    OutlinedTextField(value = buyRsi, onValueChange = { buyRsi = it }, label = { Text("BUY requires RSI >=") }, singleLine = true)
                    OutlinedTextField(value = sellRsi, onValueChange = { sellRsi = it }, label = { Text("SELL requires RSI <=") }, singleLine = true)
                    Button(onClick = { vm.setRsiThresholds(buyRsi.toDoubleOrNull(), sellRsi.toDoubleOrNull()) }) { Text("Apply RSI thresholds") }
                } else Text("RSI is informational until its filter is enabled.")
            } }
        }
        if (reports.isEmpty()) item { Text("No sample signals are shown. At least 25 completed broker candles are needed to evaluate criteria.") }
        items(reports.filter { it.strategy in state.selectedStrategies }) { report ->
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(report.name, style = MaterialTheme.typography.titleMedium)
                Text(report.side?.let { "$it criteria matched; entry still requires all gates above." } ?: "Waiting: criteria do not all match.")
                listOf("BUY" to report.buy, "SELL" to report.sell).forEach { (side, checks) ->
                    Text("$side requirements", style = MaterialTheme.typography.titleSmall)
                    checks.forEach { check ->
                        Text("${if (check.matched) "MATCH" else "WAIT"} • ${check.rule}\nActual: ${check.actual}", color = if (check.matched) Color(0xFF22C55E) else MaterialTheme.colorScheme.onSurface)
                    }
                }
            } }
        }
    }
}
