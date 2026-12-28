package com.fnotrader.android.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fnotrader.android.FnOTraderApp
import com.fnotrader.android.data.local.RiskPresetEntity
import com.fnotrader.android.data.local.TradeEntity
import com.fnotrader.android.data.remote.SessionManager
import com.fnotrader.android.data.remote.SmartApiClient
import com.fnotrader.android.domain.ContractQuote
import com.fnotrader.android.domain.MarketType
import com.fnotrader.android.domain.TradeMode
import com.fnotrader.android.domain.TradingEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

data class MainUiState(
    val mode: TradeMode = TradeMode.PAPER,
    val liveTradeArmed: Boolean = false,
    val liveAutoEnabled: Boolean = false,
    val liveMultiStrategy: Boolean = false,
    val selectedStrategies: Set<String> = setOf("EMA_CROSS"),
    val market: MarketType = MarketType.NIFTY,
    val productType: String = "CARRYFORWARD", // "INTRADAY" or "CARRYFORWARD" (Delivery)
    val selectedStrategy: String = TradingEngine.strategies.first(),
    val selectedMcxRoot: String = "CRUDEOIL",
    val isConnected: Boolean = false,
    val clientCode: String = "",
    val apiKey: String = "",
    val pin: String = "",
    val notificationsEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val liveAlertsEnabled: Boolean = true,
    val paperAlertsEnabled: Boolean = true,
    val entryAlertsEnabled: Boolean = true,
    val exitAlertsEnabled: Boolean = true,
    val manualInterventionAlertsEnabled: Boolean = true,
    val confirmLiveOrder: Boolean = false,
    val runAllStrategiesInPaper: Boolean = true,
    val runAllStrategiesInLive: Boolean = false,
    val autoExitEnabled: Boolean = true,
    val brokerBalance: Double? = null,
    val bypassMarginCheck: Boolean = false,
    val ema9: Double = 24342.5,
    val ema21: Double = 24318.0,
    val rsi14: Double = 58.4,
    val vwap: Double = 24330.0,
    val chartInterval: String = "FIVE_MINUTE",
    val chartCandles: List<com.fnotrader.android.data.remote.Candle> = emptyList(),
    val detectedPattern: String? = "Hammer Reversal (Bullish CE)",
    val backtestResult: TradingEngine.BacktestResult? = null,
    val isBacktesting: Boolean = false,
    val statusMessage: String = "Paper mode active. Orders use live market quotes without broker execution.",
    val niftySpot: Double = 24350.0,
    val niftyChangePct: Double = 0.42,
    val sensexSpot: Double = 80120.0,
    val sensexChangePct: Double = 0.38,
    val giftNiftySpot: Double = 24395.0,
    val giftNiftyChangePct: Double = 0.18,
    val selectedContract: ContractQuote = ContractQuote(
        symbol = "NIFTY 24400 CE",
        token = "99926000",
        exchange = "NFO",
        optionType = "CE",
        strikePrice = 24400.0,
        expiry = "Nearest Weekly",
        lotSize = 75,
        ltp = 112.50,
        bid = 112.20,
        ask = 112.80,
        volume = 1254000,
        oi = 3420000,
        pcr = 1.08
    )
)

class TradingViewModel(application: Application) : AndroidViewModel(application) {
    private val db = (application as FnOTraderApp).database
    private val tradeDao = db.tradeDao()
    private val presetDao = db.riskPresetDao()
    private val sessionManager = SessionManager(application)
    private val smartApi = SmartApiClient(sessionManager)

    private val _uiState = MutableStateFlow(
        MainUiState(
            isConnected = sessionManager.hasValidTodaySession(),
            clientCode = sessionManager.getClientCode(),
            apiKey = sessionManager.getApiKey(),
            pin = sessionManager.getPin(),
            notificationsEnabled = sessionManager.isNotificationsEnabled(),
            vibrationEnabled = sessionManager.isVibrationEnabled(),
            liveAlertsEnabled = sessionManager.isLiveAlertsEnabled(),
            paperAlertsEnabled = sessionManager.isPaperAlertsEnabled(),
            entryAlertsEnabled = sessionManager.isEntryAlertsEnabled(),
            exitAlertsEnabled = sessionManager.isExitAlertsEnabled(),
            manualInterventionAlertsEnabled = sessionManager.isManualInterventionAlertsEnabled(),
            confirmLiveOrder = sessionManager.isConfirmLiveOrderEnabled()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    val openTrades = tradeDao.observeOpenTrades()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val closedTrades = tradeDao.observeClosedTrades()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val presets = presetDao.observePresets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val paperRealizedPnl = tradeDao.observeRealizedPnl("PAPER")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val liveRealizedPnl = tradeDao.observeRealizedPnl("LIVE")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    fun setMode(mode: TradeMode) {
        _uiState.update {
            it.copy(
                mode = mode,
                liveTradeArmed = if (mode == TradeMode.PAPER) false else it.liveTradeArmed,
                statusMessage = if (mode == TradeMode.LIVE) {
                    "LIVE mode selected. Arm Live Trading before placing broker orders."
                } else {
                    "Paper mode active. Orders are simulated locally."
                }
            )
        }
    }

    fun setLiveTradeArmed(armed: Boolean) {
        if (armed && !_uiState.value.isConnected) {
            _uiState.update { it.copy(statusMessage = "Connect Angel One session before arming Live Trading.") }
            return
        }
        _uiState.update {
            it.copy(
                liveTradeArmed = armed,
                statusMessage = if (armed) "LIVE TRADING ARMED — real broker orders enabled!" else "Live trading disarmed."
            )
        }
    }

    fun setLiveAutoEnabled(enabled: Boolean) {
        if (enabled && !_uiState.value.isConnected) {
            _uiState.update { it.copy(statusMessage = "Connect Angel One session before enabling Live Auto-Trading.") }
            return
        }
        _uiState.update {
            it.copy(
                liveAutoEnabled = enabled,
                liveTradeArmed = if (enabled) true else it.liveTradeArmed,
                statusMessage = if (enabled) "Live Auto-Trading ON." else "Live Auto-Trading OFF."
            )
        }
    }

    fun setLiveMultiStrategy(multi: Boolean) {
        _uiState.update { state ->
            val nextStrategies = if (!multi && state.selectedStrategies.size > 1) {
                setOf(state.selectedStrategies.first())
            } else {
                state.selectedStrategies
            }
            state.copy(liveMultiStrategy = multi, selectedStrategies = nextStrategies)
        }
    }

    fun toggleStrategy(strategy: String) {
        _uiState.update { state ->
            val next = if (state.liveMultiStrategy) {
                val mutable = state.selectedStrategies.toMutableSet()
                if (mutable.contains(strategy) && mutable.size > 1) mutable.remove(strategy)
                else mutable.add(strategy)
                mutable
            } else {
                setOf(strategy)
            }
            state.copy(selectedStrategies = next)
        }
    }

    fun evaluateAutoSignals(preset: RiskPresetEntity) {
        val state = _uiState.value
        val candles = state.chartCandles
        if (candles.size < 25) return
        val signals = TradingEngine.evaluateStrategies(candles)
        if (signals.isEmpty()) return

        val activeList = if (state.mode == TradeMode.LIVE) {
            if (!state.liveAutoEnabled) return
            signals.filter { state.selectedStrategies.contains(it.strategy) }
        } else {
            signals
        }

        val currentOpen = openTrades.value
        val contract = state.selectedContract
        for (sig in activeList) {
            val alreadyOpen = currentOpen.any {
                it.symbol == contract.symbol && it.notes.contains(sig.strategy)
            }
            if (!alreadyOpen) {
                placeOrder(
                    preset = preset,
                    side = sig.side,
                    stopLoss = null,
                    targetPrice = null,
                    notes = "${sig.strategy}: ${sig.reason}"
                )
            }
        }
    }

    fun setMarket(market: MarketType) {
        val contract = when (market) {
            MarketType.NIFTY -> ContractQuote(
                symbol = "NIFTY 24400 CE",
                token = "99926000",
                exchange = "NFO",
                optionType = "CE",
                strikePrice = 24400.0,
                expiry = "Nearest Weekly",
                lotSize = 75,
                ltp = 112.50,
                bid = 112.20,
                ask = 112.80,
                volume = 1254000,
                oi = 3420000,
                pcr = 1.08
            )
            MarketType.SENSEX -> ContractQuote(
                symbol = "SENSEX 80100 CE",
                token = "99919000",
                exchange = "BFO",
                optionType = "CE",
                strikePrice = 80100.0,
                expiry = "Nearest Weekly",
                lotSize = 20,
                ltp = 245.0,
                bid = 244.0,
                ask = 246.0,
                volume = 485000,
                oi = 1650000,
                pcr = 1.04
            )
            MarketType.MCX -> {
                val root = _uiState.value.selectedMcxRoot
                ContractQuote(
                    symbol = "$root FUT/OPT",
                    token = "0",
                    exchange = "MCX",
                    optionType = "CE",
                    strikePrice = 6000.0,
                    expiry = "Nearest Monthly",
                    lotSize = 100,
                    ltp = 84.0,
                    bid = 83.5,
                    ask = 84.5,
                    volume = 42000,
                    oi = 185000,
                    pcr = 0.95
                )
            }
        }
        _uiState.update { it.copy(market = market, selectedContract = contract) }
    }

    fun setProductType(productType: String) {
        _uiState.update { it.copy(productType = productType) }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        sessionManager.setNotificationsEnabled(enabled)
        _uiState.update { it.copy(notificationsEnabled = enabled) }
    }

    fun setVibrationEnabled(enabled: Boolean) {
        sessionManager.setVibrationEnabled(enabled)
        _uiState.update { it.copy(vibrationEnabled = enabled) }
    }

    fun setLiveAlertsEnabled(enabled: Boolean) {
        sessionManager.setLiveAlertsEnabled(enabled)
        _uiState.update { it.copy(liveAlertsEnabled = enabled) }
    }

    fun setPaperAlertsEnabled(enabled: Boolean) {
        sessionManager.setPaperAlertsEnabled(enabled)
        _uiState.update { it.copy(paperAlertsEnabled = enabled) }
    }

    fun setEntryAlertsEnabled(enabled: Boolean) {
        sessionManager.setEntryAlertsEnabled(enabled)
        _uiState.update { it.copy(entryAlertsEnabled = enabled) }
    }

    fun setExitAlertsEnabled(enabled: Boolean) {
        sessionManager.setExitAlertsEnabled(enabled)
        _uiState.update { it.copy(exitAlertsEnabled = enabled) }
    }

    fun setManualInterventionAlertsEnabled(enabled: Boolean) {
        sessionManager.setManualInterventionAlertsEnabled(enabled)
        _uiState.update { it.copy(manualInterventionAlertsEnabled = enabled) }
    }

    fun setConfirmLiveOrder(enabled: Boolean) {
        sessionManager.setConfirmLiveOrderEnabled(enabled)
        _uiState.update { it.copy(confirmLiveOrder = enabled) }
    }

    fun setRunAllStrategies(enabled: Boolean) {
        _uiState.update {
            if (it.mode == TradeMode.PAPER) it.copy(runAllStrategiesInPaper = enabled)
            else it.copy(runAllStrategiesInLive = enabled)
        }
    }

    fun setAutoExitEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                autoExitEnabled = enabled,
                statusMessage = if (enabled) "Auto-Exit (SL/Target/Trail) ON" else "Auto-Exit OFF (manual close only)"
            )
        }
    }

    fun checkAutoExits(currentLtp: Double) {
        if (!_uiState.value.autoExitEnabled) return
        viewModelScope.launch {
            openTrades.value.forEach { trade ->
                val sl = trade.stopLoss
                val target = trade.targetPrice
                val hitSl = sl != null && currentLtp <= sl
                val hitTarget = target != null && currentLtp >= target
                if (hitSl || hitTarget) {
                    closeTrade(trade, currentLtp)
                }
            }
        }
    }

    fun setBypassMarginCheck(bypass: Boolean) {
        _uiState.update {
            it.copy(
                bypassMarginCheck = bypass,
                statusMessage = if (bypass) "Margin/Balance check BYPASSED for Live orders." else "Margin/Balance check enabled."
            )
        }
    }

    fun refreshBrokerBalance() {
        viewModelScope.launch {
            val res = smartApi.fetchBrokerBalance()
            res.onSuccess { bal ->
                _uiState.update { it.copy(brokerBalance = bal, statusMessage = "Broker balance: ₹${"%.2f".format(bal)}") }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Balance error: ${err.message}") }
            }
        }
    }

    fun setStrategy(strategy: String) {
        _uiState.update { it.copy(selectedStrategy = strategy) }
    }

    fun setMcxRoot(root: String) {
        _uiState.update {
            it.copy(
                selectedMcxRoot = root,
                selectedContract = it.selectedContract.copy(symbol = "$root OPT")
            )
        }
    }

    fun updateContractQuote(symbol: String, ltp: Double, lotSize: Int, optionType: String, token: String) {
        _uiState.update {
            it.copy(
                selectedContract = it.selectedContract.copy(
                    symbol = symbol,
                    ltp = ltp,
                    bid = (ltp - 0.25).coerceAtLeast(0.05),
                    ask = ltp + 0.25,
                    lotSize = lotSize,
                    optionType = optionType,
                    token = token,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
        }
    }

    fun loginAngelOne(apiKey: String, clientCode: String, pin: String, totp: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Connecting to Angel One SmartAPI...") }
            val result = smartApi.login(apiKey, clientCode, pin, totp)
            result.onSuccess {
                _uiState.update {
                    it.copy(
                        isConnected = true,
                        apiKey = apiKey.trim(),
                        clientCode = clientCode.trim(),
                        statusMessage = "Connected to Angel One (session cached for today)."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isConnected = false,
                        statusMessage = "Login failed: ${err.message}"
                    )
                }
            }
        }
    }

    fun disconnectAngelOne() {
        sessionManager.clearSessionTokens()
        _uiState.update {
            it.copy(
                isConnected = false,
                liveTradeArmed = false,
                statusMessage = "Disconnected. Session tokens cleared."
            )
        }
    }

    fun refreshNiftyQuote() {
        viewModelScope.launch {
            if (!_uiState.value.isConnected) {
                _uiState.update {
                    it.copy(
                        selectedContract = it.selectedContract.copy(updatedAtMillis = System.currentTimeMillis()),
                        statusMessage = "Simulated quote refreshed (offline)."
                    )
                }
                return@launch
            }
            val res = smartApi.fetchLtp("NSE", "Nifty 50", "99926000")
            res.onSuccess { data ->
                _uiState.update {
                    it.copy(
                        niftySpot = data.ltp,
                        selectedContract = it.selectedContract.copy(updatedAtMillis = System.currentTimeMillis()),
                        statusMessage = "Live NIFTY 50 quote: ${data.ltp}"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(statusMessage = "Quote error: ${err.message}") }
            }
        }
    }

    fun placeOrder(
        preset: RiskPresetEntity,
        side: String,
        stopLoss: Double?,
        targetPrice: Double?,
        notes: String
    ) {
        viewModelScope.launch {
            val state = _uiState.value
            val contract = state.selectedContract
            val sizing = TradingEngine.calculateWholeLotSize(preset, contract.ltp, contract.lotSize)
            if (sizing.lots <= 0) {
                _uiState.update { it.copy(statusMessage = "Blocked: ${sizing.reason}") }
                return@launch
            }

            val startOfDay = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val todayCount = tradeDao.countTodayTrades(startOfDay)
            if (todayCount >= preset.maxDailyTrades) {
                _uiState.update { it.copy(statusMessage = "Blocked: Daily trade limit (${preset.maxDailyTrades}) reached.") }
                return@launch
            }

            if (state.mode == TradeMode.LIVE) {
                if (!state.liveTradeArmed) {
                    _uiState.update { it.copy(statusMessage = "Blocked: Arm Live Trading first.") }
                    return@launch
                }
                if (!state.bypassMarginCheck) {
                    val bal = state.brokerBalance
                    if (bal == null || bal < sizing.requiredCapital) {
                        _uiState.update {
                            it.copy(statusMessage = "Blocked: Broker balance (₹${bal ?: 0.0}) < required ₹${sizing.requiredCapital.toInt()}. Enable Bypass or refresh balance.")
                        }
                        return@launch
                    }
                }
                val orderRes = smartApi.placeLiveOrder(
                    exchange = contract.exchange,
                    tradingSymbol = contract.symbol,
                    symbolToken = contract.token,
                    transactionType = side,
                    quantity = sizing.quantity,
                    productType = state.productType
                )
                orderRes.onSuccess { orderId ->
                    tradeDao.insertTrade(
                        TradeEntity(
                            mode = "LIVE",
                            market = state.market.name,
                            symbol = contract.symbol,
                            token = contract.token,
                            exchange = contract.exchange,
                            optionType = contract.optionType,
                            strikePrice = contract.strikePrice,
                            expiry = contract.expiry,
                            side = side,
                            lots = sizing.lots,
                            lotSize = contract.lotSize,
                            quantity = sizing.quantity,
                            entryPrice = contract.ltp,
                            stopLoss = stopLoss,
                            targetPrice = targetPrice,
                            strategy = state.selectedStrategy,
                            brokerOrderId = orderId,
                            notes = notes
                        )
                    )
                    _uiState.update { it.copy(statusMessage = "LIVE order placed! ID: $orderId") }
                }.onFailure { err ->
                    _uiState.update { it.copy(statusMessage = "LIVE order failed: ${err.message}") }
                }
            } else {
                tradeDao.insertTrade(
                    TradeEntity(
                        mode = "PAPER",
                        market = state.market.name,
                        symbol = contract.symbol,
                        token = contract.token,
                        exchange = contract.exchange,
                        optionType = contract.optionType,
                        strikePrice = contract.strikePrice,
                        expiry = contract.expiry,
                        side = side,
                        lots = sizing.lots,
                        lotSize = contract.lotSize,
                        quantity = sizing.quantity,
                        entryPrice = contract.ltp,
                        stopLoss = stopLoss,
                        targetPrice = targetPrice,
                        strategy = state.selectedStrategy,
                        notes = notes
                    )
                )
                _uiState.update { it.copy(statusMessage = "Paper $side placed: ${contract.symbol} (${sizing.lots} lot)") }
            }
        }
    }

    fun closeTrade(trade: TradeEntity, exitPrice: Double) {
        viewModelScope.launch {
            val multiplier = if (trade.side == "BUY") 1.0 else -1.0
            val pnl = (exitPrice - trade.entryPrice) * trade.quantity * multiplier
            tradeDao.updateTrade(
                trade.copy(
                    exitPrice = exitPrice,
                    exitTime = System.currentTimeMillis(),
                    status = "CLOSED",
                    realizedPnl = pnl
                )
            )
            _uiState.update {
                it.copy(statusMessage = "Closed ${trade.symbol} @ ₹$exitPrice | P&L: ₹${"%.2f".format(pnl)}")
            }
        }
    }

    fun savePreset(preset: RiskPresetEntity) {
        viewModelScope.launch {
            presetDao.upsertPreset(preset)
            _uiState.update { it.copy(statusMessage = "Saved ${preset.name}") }
        }
    }

    fun loadChartCandles(interval: String, watchIdx: Int) {
        viewModelScope.launch {
            _uiState.update { it.copy(chartInterval = interval) }
            if (!_uiState.value.isConnected) return@launch
            val now = java.time.LocalDateTime.now()
            val from = now.minusDays(if (interval == "FIVE_MINUTE") 2 else 10)
            val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            val (exch, tok) = when (watchIdx) {
                1 -> "BSE" to "99919000"
                2 -> "NSE" to "99926009"
                else -> "NSE" to "99926000"
            }
            val res = smartApi.fetchHistoricalCandles(exch, tok, interval, from.format(fmt), now.format(fmt))
            res.onSuccess { list ->
                if (list.isNotEmpty()) {
                    val pat = TradingEngine.detectPattern(list)
                    _uiState.update { it.copy(chartCandles = list, detectedPattern = pat ?: it.detectedPattern) }
                }
            }
        }
    }

    fun runStrategyBacktest(interval: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBacktesting = true, statusMessage = "Running $interval backtest...") }
            val state = _uiState.value
            val now = java.time.LocalDateTime.now()
            val from = now.minusDays(5)
            val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            val exchange = if (state.market == MarketType.SENSEX) "BSE" else "NSE"
            val token = if (state.market == MarketType.SENSEX) "99919000" else "99926000"

            val res = if (state.isConnected) {
                smartApi.fetchHistoricalCandles(exchange, token, interval, from.format(fmt), now.format(fmt))
            } else {
                Result.failure(IllegalStateException("Offline"))
            }

            val candles = res.getOrElse {
                // Offline fallback sample candles
                (0 until 80).map { idx ->
                    val base = state.niftySpot + kotlin.math.sin(idx * 0.25) * 60.0 + idx * 0.8
                    com.fnotrader.android.data.remote.Candle("T-$idx", base - 4, base + 8, base - 7, base + 3, 10000L)
                }
            }
            val result = TradingEngine.runBacktest(candles, "${state.selectedStrategy} ($interval)")
            _uiState.update {
                it.copy(
                    backtestResult = result,
                    isBacktesting = false,
                    statusMessage = "Backtest done: ${result.totalTrades} trades, ${"%.1f".format(result.winRatePct)}% win rate"
                )
            }
        }
    }
}
