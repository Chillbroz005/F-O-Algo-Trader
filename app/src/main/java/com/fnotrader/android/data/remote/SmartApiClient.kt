package com.fnotrader.android.data.remote

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class SmartApiLoginResponse(
    val status: Boolean = false,
    val message: String = "",
    val data: LoginData? = null
) {
    data class LoginData(
        val jwtToken: String? = null,
        val refreshToken: String? = null,
        val feedToken: String? = null
    )
}

data class LtpResponse(
    val status: Boolean = false,
    val message: String = "",
    val data: LtpData? = null
) {
    data class LtpData(
        val exchange: String = "",
        val tradingsymbol: String = "",
        val symboltoken: String = "",
        val open: Double = 0.0,
        val high: Double = 0.0,
        val low: Double = 0.0,
        val close: Double = 0.0,
        val ltp: Double = 0.0
    )
}

data class PlaceOrderResponse(
    val status: Boolean = false,
    val message: String = "",
    val data: OrderData? = null
) {
    data class OrderData(
        @SerializedName("orderid") val orderId: String? = null
    )
}

data class RmsResponse(
    val status: Boolean = false,
    val message: String = "",
    val data: RmsData? = null
) {
    data class RmsData(
        val net: String? = null,
        val availablecash: String? = null
    )
}

data class Candle(
    val timestamp: String,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Long
)

data class HistoricalCandleResponse(
    val status: Boolean = false,
    val message: String = "",
    val data: List<List<Any>>? = null
)

data class BrokerInstrument(val exchange: String = "", val tradingsymbol: String = "", val symboltoken: String = "")
data class InstrumentSearchResponse(val status: Boolean = false, val message: String = "", val data: List<BrokerInstrument>? = null)

class SmartApiClient(private val sessionManager: SessionManager) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val gson = Gson()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun resolveContract(exchange: String, symbol: String): Result<BrokerInstrument> = withContext(Dispatchers.IO) {
        runCatching {
            require(sessionManager.getJwtToken().isNotBlank()) { "Connect your broker session first." }
            val request = Request.Builder()
                .url("$BASE_URL/rest/secure/angelbroking/order/v1/searchScrip")
                .headers(commonHeaders(sessionManager.getApiKey(), sessionManager.getJwtToken()))
                .post(gson.toJson(mapOf("exchange" to exchange, "searchscrip" to symbol)).toRequestBody(jsonMedia))
                .build()
            client.newCall(request).execute().use { response ->
                val parsed = gson.fromJson(response.body?.string(), InstrumentSearchResponse::class.java)
                check(response.isSuccessful && parsed?.status == true) { parsed?.message ?: "Broker symbol search failed (${response.code})." }
                parsed.data.orEmpty().singleOrNull {
                    it.exchange.equals(exchange, true) && it.tradingsymbol.equals(symbol, true) &&
                        it.symboltoken.isNotBlank() && it.symboltoken !in setOf("99926000", "99919000", "99926009")
                } ?: error("Enter the complete broker trading symbol, including expiry and strike. No exact tradable contract matched.")
            }
        }
    }

    suspend fun login(
        apiKey: String,
        clientCode: String,
        pin: String,
        totp: String
    ): Result<SmartApiLoginResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = mapOf(
                "clientcode" to clientCode.trim(),
                "password" to pin.trim(),
                "totp" to totp.trim()
            )
            val request = Request.Builder()
                .url("$BASE_URL/rest/auth/angelbroking/user/v1/loginByPassword")
                .headers(commonHeaders(apiKey.trim(), jwt = null))
                .post(gson.toJson(payload).toRequestBody(jsonMedia))
                .build()

            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val parsed = gson.fromJson(body, SmartApiLoginResponse::class.java)
                if (parsed?.status == true && parsed.data?.jwtToken != null) {
                    sessionManager.saveCredentialsMeta(apiKey, clientCode, pin)
                    sessionManager.saveSessionTokens(
                        jwt = parsed.data.jwtToken,
                        refresh = parsed.data.refreshToken.orEmpty(),
                        feed = parsed.data.feedToken.orEmpty()
                    )
                    parsed
                } else {
                    error(parsed?.message?.ifBlank { "Login failed (${resp.code})" } ?: "Login failed")
                }
            }
        }
    }

    suspend fun fetchLtp(
        exchange: String,
        tradingSymbol: String,
        symbolToken: String
    ): Result<LtpResponse.LtpData> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = sessionManager.getApiKey()
            val jwt = sessionManager.getJwtToken()
            require(apiKey.isNotBlank() && jwt.isNotBlank()) { "Angel One session not connected" }

            val payload = mapOf(
                "exchange" to exchange,
                "tradingsymbol" to tradingSymbol,
                "symboltoken" to symbolToken
            )
            val request = Request.Builder()
                .url("$BASE_URL/rest/secure/angelbroking/order/v1/getLtpData")
                .headers(commonHeaders(apiKey, jwt))
                .post(gson.toJson(payload).toRequestBody(jsonMedia))
                .build()

            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val parsed = gson.fromJson(body, LtpResponse::class.java)
                if (parsed?.status == true && parsed.data != null) {
                    parsed.data
                } else {
                    error(parsed?.message?.ifBlank { "LTP fetch failed (${resp.code})" } ?: "LTP fetch failed")
                }
            }
        }
    }

    suspend fun placeLiveOrder(
        exchange: String,
        tradingSymbol: String,
        symbolToken: String,
        transactionType: String,
        quantity: Int,
        orderType: String = "MARKET",
        price: Double = 0.0,
        productType: String = "INTRADAY"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = sessionManager.getApiKey()
            val jwt = sessionManager.getJwtToken()
            require(apiKey.isNotBlank() && jwt.isNotBlank()) { "Angel One session not connected" }

            val payload = mapOf(
                "variety" to "NORMAL",
                "tradingsymbol" to tradingSymbol,
                "symboltoken" to symbolToken,
                "transactiontype" to transactionType,
                "exchange" to exchange,
                "ordertype" to orderType,
                "producttype" to productType,
                "duration" to "DAY",
                "price" to price.toString(),
                "squareoff" to "0",
                "stoploss" to "0",
                "quantity" to quantity.toString()
            )
            val request = Request.Builder()
                .url("$BASE_URL/rest/secure/angelbroking/order/v1/placeOrder")
                .headers(commonHeaders(apiKey, jwt))
                .post(gson.toJson(payload).toRequestBody(jsonMedia))
                .build()

            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val parsed = gson.fromJson(body, PlaceOrderResponse::class.java)
                val orderId = parsed?.data?.orderId
                if (parsed?.status == true && !orderId.isNullOrBlank()) {
                    orderId
                } else {
                    error(parsed?.message?.ifBlank { "Order failed (${resp.code})" } ?: "Order failed")
                }
            }
        }
    }

    suspend fun fetchBrokerBalance(): Result<Double> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = sessionManager.getApiKey()
            val jwt = sessionManager.getJwtToken()
            require(apiKey.isNotBlank() && jwt.isNotBlank()) { "Angel One session not connected" }

            val request = Request.Builder()
                .url("$BASE_URL/rest/secure/angelbroking/user/v1/getRMS")
                .headers(commonHeaders(apiKey, jwt))
                .get()
                .build()

            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val parsed = gson.fromJson(body, RmsResponse::class.java)
                val raw = parsed?.data?.availablecash ?: parsed?.data?.net
                if (parsed?.status == true && raw != null) {
                    raw.toDoubleOrNull() ?: 0.0
                } else {
                    error(parsed?.message?.ifBlank { "Balance fetch failed (${resp.code})" } ?: "Balance fetch failed")
                }
            }
        }
    }

    suspend fun fetchHistoricalCandles(
        exchange: String,
        symbolToken: String,
        interval: String,
        fromDate: String,
        toDate: String
    ): Result<List<Candle>> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = sessionManager.getApiKey()
            val jwt = sessionManager.getJwtToken()
            require(apiKey.isNotBlank() && jwt.isNotBlank()) { "Angel One session not connected" }

            val payload = mapOf(
                "exchange" to exchange,
                "symboltoken" to symbolToken,
                "interval" to interval,
                "fromdate" to fromDate,
                "todate" to toDate
            )
            val request = Request.Builder()
                .url("$BASE_URL/rest/secure/angelbroking/historical/v1/getCandleData")
                .headers(commonHeaders(apiKey, jwt))
                .post(gson.toJson(payload).toRequestBody(jsonMedia))
                .build()

            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                val parsed = gson.fromJson(body, HistoricalCandleResponse::class.java)
                val rows = parsed?.data
                if (parsed?.status == true && rows != null) {
                    rows.mapNotNull { row ->
                        if (row.size >= 6) {
                            Candle(
                                timestamp = row[0].toString(),
                                open = (row[1] as? Number)?.toDouble() ?: 0.0,
                                high = (row[2] as? Number)?.toDouble() ?: 0.0,
                                low = (row[3] as? Number)?.toDouble() ?: 0.0,
                                close = (row[4] as? Number)?.toDouble() ?: 0.0,
                                volume = (row[5] as? Number)?.toLong() ?: 0L
                            )
                        } else null
                    }
                } else {
                    error(parsed?.message?.ifBlank { "Candle fetch failed (${resp.code})" } ?: "Candle fetch failed")
                }
            }
        }
    }

    private fun commonHeaders(apiKey: String, jwt: String?) = okhttp3.Headers.Builder().apply {
        add("Content-Type", "application/json")
        add("Accept", "application/json")
        add("X-UserType", "USER")
        add("X-SourceID", "WEB")
        add("X-ClientLocalIP", "127.0.0.1")
        add("X-ClientPublicIP", "127.0.0.1")
        add("X-MACAddress", "00:00:00:00:00:00")
        add("X-PrivateKey", apiKey)
        if (!jwt.isNullOrBlank()) {
            add("Authorization", "Bearer $jwt")
        }
    }.build()

    companion object {
        private const val BASE_URL = "https://apiconnect.angelone.in"
    }
}
