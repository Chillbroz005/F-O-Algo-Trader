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
import com.fnotrader.android.domain.SignalAnalysis
import com.fnotrader.android.domain.RsiEntryFilter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

private fun emptyContract(market: MarketType) = ContractQuote(
    symbol = "No contract selected", token = "",
    exchange = when (market) { MarketType.NIFTY -> "NFO"; MarketType.SENSEX -> "BFO"; MarketType.MCX -> "MCX" },
    optionType = "", strikePrice = 0.0, expiry = "", lotSize = 0,
    ltp = 0.0, bid = 0.0, ask = 0.0, volume = 0, oi = 0
)

data class MainUiState(
    val mode: TradeMode = TradeMode.LIVE,
    val liveTradeArmed: Boolean = false,
    val liveAutoEnabled: Boolean = false,
    val brokerContractVerified: Boolean = false,
    val autoTradeStatus: String = "Connect a broker session to evaluate actual market data.",
    val rsiFilterEnabled: Boolean = false,
    val rsiBuyMinimum: Double = 70.0,
    val rsiSellMaximum: Double = 30.0,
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
    val entryAlertsEnabled: Boolean = true,
    val exitAlertsEnabled: Boolean = true,
    val manualInterventionAlertsEnabled: Boolean = true,
    val confirmLiveOrder: Boolean = false,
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
    val detectedPattern: String? = null,
    val backtestResult: TradingEngine.BacktestResult? = null,
    val isBacktesting: Boolean = false,
    val statusMessage: String = "Live trading only. Connect and verify a broker contract, then arm orders in Criteria.",
    val niftySpot: Double = 24350.0,
    val niftyChangePct: Double = 0.42,
    val sensexSpot: Double = 80120.0,
    val sensexChangePct: Double = 0.38,
    val giftNiftySpot: Double = 24395.0,
    val giftNiftyChangePct: Double = 0.18,
    val selectedContract: ContractQuote = emptyContract(MarketType.NIFTY)
)

class TradingViewModel(application: Application) : AndroidViewModel(application) {
    private val db = (application as FnOTraderApp).database
    private val tradeDao = db.tradeDao()
    private val presetDao = db.riskPresetDao()
    private val sessionManager = SessionManager(application)
    private val smartApi = SmartApiClient(sessionManager)
    private val orderMutex = Mutex()
    private val pendingAutoEntries = mutableSetOf<String>()
    private val completedAutoEntries = mutableMapOf<String, String>()

    private val _uiState = MutableStateFlow(
        MainUiState(
            isConnected = sessionManager.hasValidTodaySession(),
            clientCode = sessionManager.getClientCode(),
            apiKey = sessionManager.getApiKey(),
            pin = sessionManager.getPin(),
            notificationsEnabled = sessionManager.isNotificationsEnabled(),
            vibrationEnabled = sessionManager.isVibrationEnabled(),
            liveAlertsEnabled = sessionManager.isLiveAlertsEnabled(),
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

    val liveRealizedPnl = tradeDao.observeRealizedPnl("LIVE")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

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
                liveTradeArmed = it.liveTradeArmed,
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
            val next = state.selectedStrategies.toMutableSet()
            if (strategy in next && next.size > 1) next.remove(strategy) else next.add(strategy)
            state.copy(selectedStrategies = next)
        }
    }

    fun setAutomaticEntry(enabled: Boolean) {
        setLiveAutoEnabled(enabled)
    }

    fun setSignalInterval(interval: String) {
        _uiState.update { it.copy(chartInterval = interval, chartCandles = emptyList()) }
    }

    fun setRsiFilterEnabled(enabled: Boolean) {
        _uiState.update { it.copy(rsiFilterEnabled = enabled) }
    }

    fun setRsiThresholds(buy: Double?, sell: Double?) {
        if (buy == null || sell == null || !buy.isFinite() || !sell.isFinite() || buy !in 0.0..100.0 || sell !in 0.0..100.0) {
            _uiState.update { it.copy(statusMessage = "RSI thresholds must be numbers between 0 and 100.") }
            return
        }
        _uiState.update { it.copy(rsiBuyMinimum = buy, rsiSellMaximum = sell, statusMessage = "RSI entry thresholds applied.") }
    }

    fun evaluateAutoSignals(preset: RiskPresetEntity) {
        val state = _uiState.value
        val automatic = state.liveAutoEnabled
        fun status(message: String) { _uiState.update { it.copy(autoTradeStatus = message) } }
        val reports = SignalAnalysis.reports(state.chartCandles, if (state.rsiFilterEnabled) RsiEntryFilter(state.rsiBuyMinimum, state.rsiSellMaximum) else null)
            .filter { it.strategy in state.selectedStrategies }
        if (!automatic) { status("Automatic entry is off. Criteria remain visible."); return }
        if (!state.brokerContractVerified) { status("Blocked: Verify an exact broker contract and its lot size in Setup."); return }
        val sizing = TradingEngine.calculateWholeLotSize(preset, state.selectedContract.ltp, state.selectedContract.lotSize)
        if (sizing.lots == 0) { status("Blocked: ${sizing.reason}. Edit or select a suitable risk preset in Setup."); return }
        if (state.mode == TradeMode.LIVE && !state.liveTradeArmed) { status("Blocked: Arm real broker orders on the Criteria tab."); return }
        val signals = reports.filter { it.side != null }
        if (signals.isEmpty()) { status("Waiting: selected strategies do not match all entry criteria."); return }
        val candle = state.chartCandles.lastOrNull()?.timestamp ?: return
        var submitted = false
        for (report in signals) {
            val strategyKey = "${state.mode}:${state.market}:${state.selectedContract.token}:${report.strategy}"
            val entryKey = "$strategyKey|$candle"
            val alreadyOpen = openTrades.value.any {
                it.mode == state.mode.name && it.symbol == state.selectedContract.symbol &&
                    (it.strategy == report.strategy || it.notes.startsWith("${report.strategy}:"))
            }
            if (alreadyOpen || completedAutoEntries[strategyKey] == candle || entryKey in pendingAutoEntries) continue
            submitted = true
            placeOrder(preset, report.side!!, null, null, "${report.strategy}: all displayed criteria matched", entryKey, report.strategy)
        }
        status(if (submitted) "Entry criteria matched; checking quote, funds, and daily limit." else "Waiting: this strategy already has an open trade or entered this candle.")
    }

    fun setMarket(market: MarketType) {
        _uiState.update { it.copy(market = market, selectedContract = emptyContract(market), brokerContractVerified = false, chartCandles = emptyList()) }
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
                brokerContractVerified = false,
                selectedContract = it.selectedContract.copy(symbol = "$root OPT")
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
                        statusMessage = "Connected. Verify a broker contract in Setup before automatic trading."
                    )
                }
                refreshBrokerBalance()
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
                liveAutoEnabled = false,
                brokerContractVerified = false,
                chartCandles = emptyList(),
                statusMessage = "Disconnected. Session tokens cleared."
            )
        }
    }

    fun refreshNiftyQuote() {
        val state = _uiState.value
        if (!state.isConnected || !state.brokerContractVerified) {
            _uiState.update { it.copy(statusMessage = "Connect and verify a broker contract in Setup before refreshing its quote.") }
            return
        }
        viewModelScope.launch {
            smartApi.fetchLtp(state.selectedContract.exchange, state.selectedContract.symbol, state.selectedContract.token)
                .onSuccess { quote ->
                    if (_uiState.value.selectedContract.token == state.selectedContract.token) {
                        _uiState.update { it.copy(selectedContract = it.selectedContract.copy(ltp = quote.ltp, updatedAtMillis = System.currentTimeMillis()), statusMessage = "Broker contract quote refreshed.") }
                    }
                }.onFailure { error -> _uiState.update { it.copy(statusMessage = "Quote error: ${error.message}") } }
        }
    }

    fun placeOrder(
        preset: RiskPresetEntity,
        side: String,
        stopLoss: Double?,
        targetPrice: Double?,
        notes: String,
        autoEntryKey: String? = null,
        automaticStrategy: String? = null
    ) {
        if (autoEntryKey != null && !pendingAutoEntries.add(autoEntryKey)) return
        viewModelScope.launch {
            orderMutex.withLock {
            var submitted = false
            try {
            val state = _uiState.value
            if (autoEntryKey != null && !state.liveAutoEnabled) return@launch
            if (autoEntryKey != null && tradeDao.hasAutomaticEntry("[AUTO:$autoEntryKey]")) return@launch
            if (state.mode == TradeMode.LIVE && (!state.isConnected || !state.brokerContractVerified)) {
                _uiState.update { it.copy(statusMessage = "Blocked: Connect and verify the exact broker contract in Setup.", autoTradeStatus = "Blocked: broker session or contract is not verified.") }
                return@launch
            }
            var contract = state.selectedContract
            if (autoEntryKey != null && !autoEntryKey.startsWith("${state.mode}:${state.market}:${contract.token}:")) return@launch
            if (autoEntryKey != null) {
                val seconds = when (state.chartInterval) { "THIRTY_MINUTE" -> 1800L; "ONE_HOUR" -> 3600L; else -> 300L }
                val reports = SignalAnalysis.reports(state.chartCandles, if (state.rsiFilterEnabled) RsiEntryFilter(state.rsiBuyMinimum, state.rsiSellMaximum) else null)
                if (!state.brokerContractVerified || !SignalAnalysis.isFresh(state.chartCandles, seconds, Instant.now()) ||
                    automaticStrategy !in state.selectedStrategies || reports.none { it.strategy == automaticStrategy && it.side == side }) return@launch
            }
            if (state.mode == TradeMode.LIVE) {
                val quote = smartApi.fetchLtp(contract.exchange, contract.symbol, contract.token)
                if (quote.isFailure || quote.getOrNull()?.ltp?.let { it > 0.0 && it.isFinite() } != true) {
                    _uiState.update { it.copy(statusMessage = "Blocked: A current broker quote is required.", autoTradeStatus = "Blocked: Cannot obtain a current contract quote.") }
                    return@launch
                }
                contract = contract.copy(ltp = quote.getOrThrow().ltp, updatedAtMillis = System.currentTimeMillis())
            }
            val sizing = TradingEngine.calculateWholeLotSize(preset, contract.ltp, contract.lotSize)
            if (sizing.lots <= 0) {
                _uiState.update { it.copy(statusMessage = "Blocked: ${sizing.reason}") }
                return@launch
            }

            val startOfDay = LocalDate.now(ZoneId.of("Asia/Kolkata")).atStartOfDay(ZoneId.of("Asia/Kolkata")).toInstant().toEpochMilli()
            val todayCount = tradeDao.countTodayTrades(startOfDay, state.mode.name)
            if (todayCount >= preset.maxDailyTrades) {
                _uiState.update { it.copy(statusMessage = "Blocked: Daily trade limit (${preset.maxDailyTrades}) reached.") }
                return@launch
            }

            if (state.mode == TradeMode.LIVE) {
                val latest = _uiState.value
                if (latest.mode != state.mode || latest.selectedContract.token != contract.token || !latest.brokerContractVerified || !latest.isConnected || !latest.liveTradeArmed || (autoEntryKey != null && !latest.liveAutoEnabled)) {
                    _uiState.update { it.copy(statusMessage = "Blocked: Trading state changed while checking the order. Review the entry again.") }
                    return@launch
                }
                if (!state.liveTradeArmed) {
                    _uiState.update { it.copy(statusMessage = "Blocked: Arm Live Trading first.") }
                    return@launch
                }
                if (!state.bypassMarginCheck) {
                    val funds = smartApi.fetchBrokerBalance()
                    val bal = funds.getOrNull()
                    if (bal == null || !bal.isFinite() || bal < sizing.requiredCapital) {
                        _uiState.update {
                            it.copy(statusMessage = "Blocked: ${if (funds.isFailure) "Could not refresh broker funds: ${funds.exceptionOrNull()?.message}" else "Available broker funds ₹${bal ?: 0.0} are below the required ₹${sizing.requiredCapital.toInt()}"}.", autoTradeStatus = "Blocked: Broker funds could not cover or verify this entry.")
                        }
                        return@launch
                    }
                    _uiState.update { it.copy(brokerBalance = bal) }
                }
                val beforeSubmit = _uiState.value
                if (beforeSubmit.mode != state.mode || !beforeSubmit.liveTradeArmed || !beforeSubmit.isConnected || beforeSubmit.selectedContract.token != contract.token || !beforeSubmit.brokerContractVerified || (autoEntryKey != null && !beforeSubmit.liveAutoEnabled)) return@launch
                val orderRes = smartApi.placeLiveOrder(
                    exchange = contract.exchange,
                    tradingSymbol = contract.symbol,
                    symbolToken = contract.token,
                    transactionType = side,
                    quantity = sizing.quantity,
                    productType = state.productType
                )
                orderRes.onSuccess { orderId ->
                    submitted = true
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
                            strategy = automaticStrategy ?: state.selectedStrategy,
                            brokerOrderId = orderId,
                            notes = if (autoEntryKey != null) "$notes [AUTO:$autoEntryKey]" else notes
                        )
                    )
                    _uiState.update { it.copy(statusMessage = "LIVE broker order submitted. ID: $orderId", autoTradeStatus = "LIVE broker order submitted. ID: $orderId") }
                }.onFailure { err ->
                    _uiState.update { it.copy(statusMessage = "LIVE order failed: ${err.message}", autoTradeStatus = "LIVE order failed: ${err.message}") }
                }
            }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                _uiState.update { it.copy(statusMessage = "Entry failed: ${error.message}", autoTradeStatus = "Entry failed: ${error.message}") }
            } finally {
                if (autoEntryKey != null) {
                    pendingAutoEntries.remove(autoEntryKey)
                    if (submitted) completedAutoEntries[autoEntryKey.substringBeforeLast('|')] = autoEntryKey.substringAfterLast('|')
                }
            }
            }
        }
    }

    fun savePreset(preset: RiskPresetEntity) {
        if (!preset.capital.isFinite() || preset.capital <= 0 || !preset.maxExposurePercent.isFinite() || preset.maxExposurePercent !in 0.0..100.0 || preset.maxLots <= 0 || preset.maxDailyTrades <= 0) {
            _uiState.update { it.copy(statusMessage = "Enter positive capital and trade limits, with exposure between 0 and 100 percent.") }
            return
        }
        viewModelScope.launch {
            presetDao.upsertPreset(preset)
            _uiState.update { it.copy(statusMessage = "Saved ${preset.name}") }
        }
    }

    suspend fun refreshTradingCycle(preset: RiskPresetEntity) {
        val state = _uiState.value
        if (!state.isConnected) {
            _uiState.update { it.copy(autoTradeStatus = "Connect a broker session in Settings. No sample data is used for entries.") }
            return
        }
        if (state.market == MarketType.MCX && !state.brokerContractVerified) {
            _uiState.update { it.copy(autoTradeStatus = "Verify a broker MCX contract in Setup to load its market data.") }
            return
        }
        val now = java.time.LocalDateTime.now(ZoneId.of("Asia/Kolkata"))
        val fmt = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val source = when (state.market) {
            MarketType.SENSEX -> "BSE" to "99919000"
            MarketType.NIFTY -> "NSE" to "99926000"
            MarketType.MCX -> state.selectedContract.exchange to state.selectedContract.token
        }
        val result = smartApi.fetchHistoricalCandles(source.first, source.second, state.chartInterval, now.minusDays(10).format(fmt), now.format(fmt))
        val current = _uiState.value
        if (!current.isConnected || current.market != state.market || current.chartInterval != state.chartInterval || current.selectedContract.token != state.selectedContract.token) return
        result.onSuccess { candles ->
            val seconds = when (state.chartInterval) { "THIRTY_MINUTE" -> 1800L; "ONE_HOUR" -> 3600L; else -> 300L }
            val closed = SignalAnalysis.completedCandles(candles, seconds, Instant.now())
            _uiState.update { it.copy(chartCandles = closed, detectedPattern = TradingEngine.detectPattern(closed)) }
            if (closed.size < 25) {
                _uiState.update { it.copy(autoTradeStatus = "Waiting: ${closed.size}/25 completed broker candles available.") }
                return@onSuccess
            }
            if (!SignalAnalysis.isFresh(closed, seconds, Instant.now())) {
                _uiState.update { it.copy(autoTradeStatus = "Waiting: latest completed candle is stale. Market data must be current before entering.") }
                return@onSuccess
            }
            if (_uiState.value.brokerContractVerified) {
                val quote = smartApi.fetchLtp(state.selectedContract.exchange, state.selectedContract.symbol, state.selectedContract.token)
                quote.onSuccess { data ->
                    if (_uiState.value.selectedContract.token == state.selectedContract.token) {
                        _uiState.update { it.copy(selectedContract = it.selectedContract.copy(ltp = data.ltp, updatedAtMillis = System.currentTimeMillis())) }
                    }
                }.onFailure { error ->
                    _uiState.update { it.copy(autoTradeStatus = "Quote error: ${error.message}") }
                }
                if (quote.isFailure) return@onSuccess
            }
            evaluateAutoSignals(preset)
        }.onFailure { error ->
            _uiState.update { it.copy(chartCandles = emptyList(), autoTradeStatus = "Market data error: ${error.message}") }
        }
    }

    fun verifyBrokerContract(symbol: String, lotSize: Int?) {
        val state = _uiState.value
        if (!state.isConnected || symbol.isBlank() || lotSize == null || lotSize <= 0) {
            _uiState.update { it.copy(statusMessage = "Connect first and enter the exact broker symbol and a positive lot size.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Verifying broker contract…", brokerContractVerified = false) }
            val result = smartApi.resolveContract(state.selectedContract.exchange, symbol.trim())
            result.onSuccess { instrument ->
                val quote = smartApi.fetchLtp(instrument.exchange, instrument.tradingsymbol, instrument.symboltoken)
                quote.onSuccess { data ->
                    if (data.ltp > 0 && data.ltp.isFinite() && _uiState.value.market == state.market && _uiState.value.isConnected) {
                        _uiState.update { it.copy(brokerContractVerified = true, selectedContract = it.selectedContract.copy(
                            symbol = instrument.tradingsymbol, token = instrument.symboltoken, exchange = instrument.exchange,
                            lotSize = lotSize, ltp = data.ltp, updatedAtMillis = System.currentTimeMillis()
                        ), statusMessage = "Broker symbol and quote verified. Confirm the lot size matches your broker contract.") }
                    } else _uiState.update { it.copy(statusMessage = "Contract verification needs a valid positive broker quote.") }
                }.onFailure { error -> _uiState.update { it.copy(statusMessage = "Contract quote failed: ${error.message}") } }
            }.onFailure { error -> _uiState.update { it.copy(statusMessage = "Contract verification failed: ${error.message}") } }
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
