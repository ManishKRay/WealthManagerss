package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

data class CryptoPriceQuote(
    val coinId: String,
    val priceInr: Double,
    val priceUsd: Double,
    val change24hPercent: Double
)

data class WalletBalanceResult(
    val coinId: String,
    val address: String,
    val balance: Double,
    val sourceNetwork: String
)

data class MutualFundNavQuote(
    val schemeCode: String,
    val schemeName: String,
    val nav: Double,
    val navDate: String
)

data class StockPriceQuote(
    val symbol: String,
    val displayName: String,
    val priceInr: Double,
    val changePercent: Double,
    val exchange: String
)

data class LiveBullionQuote(
    val gold24kPerGram: Double,
    val gold22kPerGram: Double,
    val gold18kPerGram: Double,
    val silverPerGram: Double,
    val gold24kPer10g: Double,
    val gold22kPer10g: Double,
    val silverPerKg: Double,
    val goldChange24hPercent: Double = 0.0,
    val silverChange24hPercent: Double = 0.0,
    val sourceName: String,
    val fetchedAtMillis: Long = System.currentTimeMillis()
)

data class CryptoNetworkOption(
    val code: String,       // ERC20, TRC20, BEP20, POLYGON, SOLANA, ARBITRUM, BASE, OPTIMISM, AVAXC
    val shortLabel: String, // e.g., "ERC-20", "TRC-20", "BEP-20", "Solana"
    val fullName: String,   // e.g., "Ethereum (ERC-20)"
    val addressHint: String // e.g., "0x... (42 chars)"
)

object LiveMarketApi {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(16, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    @Volatile
    private var cachedUsdToInr: Double = 84.5
    @Volatile
    private var cachedUsdToInrMillis: Long = 0L

    val supportedCoins: List<Triple<String, String, String>> = listOf(
        Triple("bitcoin", "BTC", "Bitcoin"),
        Triple("ethereum", "ETH", "Ethereum"),
        Triple("solana", "SOL", "Solana"),
        Triple("tether", "USDT", "Tether USD"),
        Triple("binancecoin", "BNB", "BNB"),
        Triple("ripple", "XRP", "XRP"),
        Triple("cardano", "ADA", "Cardano"),
        Triple("dogecoin", "DOGE", "Dogecoin"),
        Triple("tron", "TRX", "TRON"),
        Triple("matic-network", "POL", "Polygon"),
        Triple("litecoin", "LTC", "Litecoin"),
        Triple("chainlink", "LINK", "Chainlink"),
        Triple("usd-coin", "USDC", "USD Coin")
    )

    private val coinIdToBinanceSymbol: Map<String, String> = mapOf(
        "bitcoin" to "BTCUSDT",
        "ethereum" to "ETHUSDT",
        "solana" to "SOLUSDT",
        "binancecoin" to "BNBUSDT",
        "ripple" to "XRPUSDT",
        "cardano" to "ADAUSDT",
        "dogecoin" to "DOGEUSDT",
        "tron" to "TRXUSDT",
        "matic-network" to "POLUSDT",
        "litecoin" to "LTCUSDT",
        "chainlink" to "LINKUSDT"
    )

    private const val TROY_OUNCE_IN_GRAMS = 31.1034768

    val usdtNetworks: List<CryptoNetworkOption> = listOf(
        CryptoNetworkOption("TRC20", "TRC-20", "TRON (TRC-20)", "T... (34 chars)"),
        CryptoNetworkOption("ERC20", "ERC-20", "Ethereum (ERC-20)", "0x... (42 chars)"),
        CryptoNetworkOption("BEP20", "BEP-20", "BNB Smart Chain (BEP-20)", "0x... (42 chars)"),
        CryptoNetworkOption("POLYGON", "Polygon", "Polygon PoS", "0x... (42 chars)"),
        CryptoNetworkOption("SOLANA", "Solana", "Solana (SPL)", "Solana Base58 address"),
        CryptoNetworkOption("ARBITRUM", "Arbitrum", "Arbitrum One", "0x... (42 chars)"),
        CryptoNetworkOption("OPTIMISM", "Optimism", "Optimism", "0x... (42 chars)"),
        CryptoNetworkOption("AVAXC", "Avax C", "Avalanche C-Chain", "0x... (42 chars)")
    )

    val usdcNetworks: List<CryptoNetworkOption> = listOf(
        CryptoNetworkOption("ERC20", "ERC-20", "Ethereum (ERC-20)", "0x... (42 chars)"),
        CryptoNetworkOption("SOLANA", "Solana", "Solana (SPL)", "Solana Base58 address"),
        CryptoNetworkOption("BASE", "Base", "Base Mainnet", "0x... (42 chars)"),
        CryptoNetworkOption("POLYGON", "Polygon", "Polygon PoS", "0x... (42 chars)"),
        CryptoNetworkOption("BEP20", "BEP-20", "BNB Smart Chain (BEP-20)", "0x... (42 chars)"),
        CryptoNetworkOption("ARBITRUM", "Arbitrum", "Arbitrum One", "0x... (42 chars)"),
        CryptoNetworkOption("OPTIMISM", "Optimism", "Optimism", "0x... (42 chars)"),
        CryptoNetworkOption("AVAXC", "Avax C", "Avalanche C-Chain", "0x... (42 chars)"),
        CryptoNetworkOption("TRC20", "TRC-20", "TRON (TRC-20)", "T... (34 chars)")
    )

    fun networksForCoin(coinId: String): List<CryptoNetworkOption> = when (coinId.lowercase(Locale.US)) {
        "tether" -> usdtNetworks
        "usd-coin" -> usdcNetworks
        else -> emptyList()
    }

    fun defaultNetworkForCoin(coinId: String): String = networksForCoin(coinId).firstOrNull()?.code ?: ""

    fun networkDisplayLabel(coinId: String, networkCode: String): String {
        if (networkCode.isBlank()) return ""
        return networksForCoin(coinId).find { it.code.equals(networkCode, ignoreCase = true) }?.shortLabel
            ?: networkCode.uppercase(Locale.US)
    }

    fun inferNetworkForStablecoin(coinId: String, rawAddress: String): String? {
        val available = networksForCoin(coinId)
        if (available.isEmpty()) return null
        val a = rawAddress.trim()
        return when {
            a.startsWith("T") && a.length == 34 -> available.find { it.code == "TRC20" }?.code
            a.startsWith("0x", ignoreCase = true) && a.length == 42 -> "ERC20"
            a.length in 32..44 && !a.startsWith("0x", ignoreCase = true) && !a.startsWith("T") &&
                a.all { it.isLetterOrDigit() } -> available.find { it.code == "SOLANA" }?.code
            else -> null
        }
    }

    /**
     * Fetches USD -> INR exchange rate with 30-minute in-memory cache so fallback quotes stay accurate.
     */
    suspend fun fetchUsdToInrRate(): Double = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (now - cachedUsdToInrMillis < 30 * 60 * 1000L && cachedUsdToInr > 50.0) {
            return@withContext cachedUsdToInr
        }
        runCatching {
            val req = Request.Builder()
                .url("https://open.er-api.com/v6/latest/USD")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    val inr = root.optJSONObject("rates")?.optDouble("INR", 0.0) ?: 0.0
                    if (inr > 50.0) {
                        cachedUsdToInr = inr
                        cachedUsdToInrMillis = now
                    }
                }
            }
        }
        cachedUsdToInr
    }

    /**
     * Fetches real-time INR, USD prices and 24h % change from CoinGecko, automatically falling back
     * to Binance public market tickers (+ live USD/INR FX rate) if CoinGecko rate-limits or drops a coin.
     */
    suspend fun fetchCryptoPrices(coinIds: List<String>): Result<Map<String, CryptoPriceQuote>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val distinctIds = coinIds.map { it.trim().lowercase(Locale.US) }.filter { it.isNotBlank() }.distinct()
                if (distinctIds.isEmpty()) return@runCatching emptyMap()

                val quotes = mutableMapOf<String, CryptoPriceQuote>()

                // 1. Primary: CoinGecko public simple/price API
                runCatching {
                    val joined = distinctIds.joinToString(",")
                    val url =
                        "https://api.coingecko.com/api/v3/simple/price?ids=$joined&vs_currencies=inr,usd&include_24hr_change=true"
                    val request = Request.Builder()
                        .url(url)
                        .header("Accept", "application/json")
                        .header("User-Agent", "WealthManager-Android/1.0")
                        .build()

                    client.newCall(request).execute().use { response ->
                        if (response.isSuccessful) {
                            val root = JSONObject(response.body?.string() ?: "{}")
                            for (id in distinctIds) {
                                val obj = root.optJSONObject(id) ?: continue
                                val inr = obj.optDouble("inr", 0.0)
                                val usd = obj.optDouble("usd", 0.0)
                                if (inr > 0.0 || usd > 0.0) {
                                    quotes[id] = CryptoPriceQuote(
                                        coinId = id,
                                        priceInr = inr,
                                        priceUsd = usd,
                                        change24hPercent = obj.optDouble(
                                            "inr_24h_change",
                                            obj.optDouble("usd_24h_change", 0.0)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Fallback for any missing coins: Binance 24hr ticker + live USD/INR rate
                val missing = distinctIds.filterNot { it in quotes }
                if (missing.isNotEmpty()) {
                    val usdInr = fetchUsdToInrRate()
                    for (id in missing) {
                        if (id == "tether" || id == "usd-coin") {
                            quotes[id] = CryptoPriceQuote(
                                coinId = id,
                                priceInr = usdInr,
                                priceUsd = 1.0,
                                change24hPercent = 0.0
                            )
                            continue
                        }
                        val binanceSym = coinIdToBinanceSymbol[id] ?: continue
                        runCatching {
                            val req = Request.Builder()
                                .url("https://api.binance.com/api/v3/ticker/24hr?symbol=$binanceSym")
                                .header("Accept", "application/json")
                                .build()
                            client.newCall(req).execute().use { resp ->
                                if (resp.isSuccessful) {
                                    val obj = JSONObject(resp.body?.string() ?: "{}")
                                    val usd = obj.optString("lastPrice", "0").toDoubleOrNull() ?: 0.0
                                    val chg = obj.optString("priceChangePercent", "0").toDoubleOrNull() ?: 0.0
                                    if (usd > 0.0) {
                                        quotes[id] = CryptoPriceQuote(
                                            coinId = id,
                                            priceInr = usd * usdInr,
                                            priceUsd = usd,
                                            change24hPercent = chg
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (quotes.isEmpty()) {
                    throw IllegalStateException("Could not reach live crypto price feeds. Check internet.")
                }
                quotes
            }
        }

    /**
     * Fetches real on-chain balance from public blockchain explorers / JSON-RPC nodes for a watch-only public address.
     * Supports BTC, ETH, BNB (BSC), POL (Polygon), SOL, LTC, DOGE, TRX, XRP (with optional Destination Tag),
     * and multi-network USDT & USDC (ERC-20, TRC-20, BEP-20, Polygon, Solana, Arbitrum, Base, Optimism, Avax C).
     */
    suspend fun fetchCryptoWalletBalance(
        coinId: String,
        rawAddress: String,
        network: String = "",
        destinationTag: String = ""
    ): Result<WalletBalanceResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val addr = rawAddress.trim()
                require(addr.length >= 24) { "Enter a valid public wallet address." }
                when (coinId.lowercase(Locale.US)) {
                    "bitcoin" -> {
                        val bal = fetchBlockstreamLikeBalance(
                            primaryUrl = "https://blockstream.info/api/address/$addr",
                            fallbackRawUrl = "https://blockchain.info/q/addressbalance/$addr"
                        )
                        WalletBalanceResult(coinId, addr, bal, "Bitcoin Mainnet")
                    }
                    "litecoin" -> {
                        val bal = fetchBlockstreamLikeBalance(
                            primaryUrl = "https://litecoinspace.org/api/address/$addr",
                            fallbackRawUrl = null
                        )
                        WalletBalanceResult(coinId, addr, bal, "Litecoin Mainnet")
                    }
                    "ethereum" -> {
                        require(addr.startsWith("0x", ignoreCase = true) && addr.length == 42) {
                            "Ethereum address must start with 0x (42 characters)."
                        }
                        val bal = fetchEvmNativeBalance(
                            address = addr,
                            rpcUrls = listOf(
                                "https://ethereum-rpc.publicnode.com",
                                "https://cloudflare-eth.com",
                                "https://rpc.ankr.com/eth"
                            )
                        )
                        WalletBalanceResult(coinId, addr, bal, "Ethereum Mainnet")
                    }
                    "binancecoin" -> {
                        require(addr.startsWith("0x", ignoreCase = true) && addr.length == 42) {
                            "BSC address must start with 0x (42 characters)."
                        }
                        val bal = fetchEvmNativeBalance(
                            address = addr,
                            rpcUrls = listOf(
                                "https://bsc-rpc.publicnode.com",
                                "https://bsc-dataseed.binance.org"
                            )
                        )
                        WalletBalanceResult(coinId, addr, bal, "BNB Smart Chain")
                    }
                    "matic-network" -> {
                        require(addr.startsWith("0x", ignoreCase = true) && addr.length == 42) {
                            "Polygon address must start with 0x (42 characters)."
                        }
                        val bal = fetchEvmNativeBalance(
                            address = addr,
                            rpcUrls = listOf(
                                "https://polygon-bor-rpc.publicnode.com",
                                "https://polygon-rpc.com"
                            )
                        )
                        WalletBalanceResult(coinId, addr, bal, "Polygon PoS")
                    }
                    "solana" -> {
                        val bal = fetchSolanaBalance(addr)
                        WalletBalanceResult(coinId, addr, bal, "Solana Mainnet")
                    }
                    "tron" -> {
                        val bal = fetchTronBalance(addr)
                        WalletBalanceResult(coinId, addr, bal, "TRON Mainnet")
                    }
                    "ripple" -> {
                        require(addr.startsWith("r") && addr.length in 25..35) {
                            "XRP classic address must start with 'r' (25–35 characters)."
                        }
                        val tagClean = destinationTag.trim()
                        if (tagClean.isNotEmpty()) {
                            val tagNum = tagClean.toLongOrNull()
                            require(tagNum != null && tagNum in 0L..4294967295L) {
                                "Destination Tag must be a valid number (0–4294967295)."
                            }
                        }
                        val bal = fetchXrpBalance(addr)
                        val sourceLabel = if (tagClean.isNotEmpty()) "XRP Ledger (Tag $tagClean)" else "XRP Ledger Mainnet"
                        WalletBalanceResult(coinId, addr, bal, sourceLabel)
                    }
                    "tether" -> {
                        val resolvedNet = network.ifBlank { inferNetworkForStablecoin("tether", addr) ?: "TRC20" }
                            .uppercase(Locale.US)
                        val (bal, netName) = fetchStablecoinTokenBalance("tether", resolvedNet, addr)
                        WalletBalanceResult(coinId, addr, bal, "USDT • $netName")
                    }
                    "usd-coin" -> {
                        val resolvedNet = network.ifBlank { inferNetworkForStablecoin("usd-coin", addr) ?: "ERC20" }
                            .uppercase(Locale.US)
                        val (bal, netName) = fetchStablecoinTokenBalance("usd-coin", resolvedNet, addr)
                        WalletBalanceResult(coinId, addr, bal, "USDC • $netName")
                    }
                    "dogecoin" -> {
                        val req = Request.Builder()
                            .url("https://api.blockcypher.com/v1/doge/main/addrs/$addr/balance")
                            .header("Accept", "application/json")
                            .build()
                        val bal = client.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("Dogecoin node HTTP ${resp.code}")
                            val obj = JSONObject(resp.body?.string() ?: "{}")
                            val sat = obj.optLong("final_balance", obj.optLong("balance", 0L))
                            sat / 1e8
                        }
                        WalletBalanceResult(coinId, addr, bal, "Dogecoin Mainnet")
                    }
                    else -> throw IllegalStateException(
                        "On-chain auto-fetch supports BTC, ETH, SOL, XRP, USDT, USDC, BNB, POL, LTC, DOGE & TRX."
                    )
                }
            }
        }

    private fun fetchBlockstreamLikeBalance(primaryUrl: String, fallbackRawUrl: String?): Double {
        runCatching {
            val req = Request.Builder().url(primaryUrl).header("Accept", "application/json").build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    val chain = root.optJSONObject("chain_stats")
                    val mempool = root.optJSONObject("mempool_stats")
                    if (chain != null) {
                        val funded = chain.optLong("funded_txo_sum", 0L) + (mempool?.optLong("funded_txo_sum", 0L) ?: 0L)
                        val spent = chain.optLong("spent_txo_sum", 0L) + (mempool?.optLong("spent_txo_sum", 0L) ?: 0L)
                        return ((funded - spent).coerceAtLeast(0L)) / 1e8
                    }
                }
            }
        }
        if (fallbackRawUrl != null) {
            val req = Request.Builder().url(fallbackRawUrl).build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val sat = resp.body?.string()?.trim()?.toLongOrNull()
                    if (sat != null) return sat.coerceAtLeast(0L) / 1e8
                }
            }
        }
        throw IllegalStateException("Could not verify address balance on network.")
    }

    private fun fetchEvmNativeBalance(address: String, rpcUrls: List<String>): Double {
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", "eth_getBalance")
            put("params", JSONArray().put(address).put("latest"))
        }.toString()

        var lastErr: Exception? = null
        for (url in rpcUrls) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(jsonMediaType))
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val obj = JSONObject(resp.body?.string() ?: "{}")
                    val hex = obj.optString("result", "")
                    if (hex.startsWith("0x", ignoreCase = true)) {
                        val wei = BigInteger(hex.removePrefix("0x").ifBlank { "0" }, 16)
                        val eth = BigDecimal(wei).divide(BigDecimal("1000000000000000000"), 8, RoundingMode.HALF_UP)
                        return eth.toDouble()
                    }
                }
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw IllegalStateException("Could not fetch EVM wallet balance: ${lastErr?.message ?: "RPC unavailable"}")
    }

    private fun fetchSolanaBalance(address: String): Double {
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", "getBalance")
            put("params", JSONArray().put(address))
        }.toString()
        val req = Request.Builder()
            .url("https://api.mainnet-beta.solana.com")
            .post(payload.toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Solana RPC HTTP ${resp.code}")
            val obj = JSONObject(resp.body?.string() ?: "{}")
            val lamports = obj.optJSONObject("result")?.optLong("value", -1L) ?: -1L
            if (lamports < 0L) throw IllegalStateException("Invalid Solana address or RPC response.")
            return lamports / 1e9
        }
    }

    private fun fetchTronBalance(address: String): Double {
        val req = Request.Builder()
            .url("https://api.trongrid.io/v1/accounts/$address")
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("TronGrid HTTP ${resp.code}")
            val root = JSONObject(resp.body?.string() ?: "{}")
            val data = root.optJSONArray("data")
            if (data == null || data.length() == 0) return 0.0
            val sun = data.getJSONObject(0).optLong("balance", 0L)
            return sun / 1e6
        }
    }

    private fun fetchXrpBalance(address: String): Double {
        val rpcUrls = listOf(
            "https://xrplcluster.com/",
            "https://s1.ripple.com:51234/",
            "https://s2.ripple.com:51234/"
        )
        val payload = JSONObject().apply {
            put("method", "account_info")
            put(
                "params",
                JSONArray().put(
                    JSONObject().apply {
                        put("account", address)
                        put("ledger_index", "validated")
                        put("strict", true)
                    }
                )
            )
        }.toString()

        var lastErr: Exception? = null
        for (url in rpcUrls) {
            try {
                val req = Request.Builder()
                    .url(url)
                    .post(payload.toRequestBody(jsonMediaType))
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val root = JSONObject(resp.body?.string() ?: "{}")
                    val result = root.optJSONObject("result") ?: return@use
                    val errCode = result.optString("error", "")
                    if (errCode == "actNotFound") {
                        return 0.0
                    }
                    val accountData = result.optJSONObject("account_data") ?: return@use
                    val dropsStr = accountData.optString("Balance", "")
                    val drops = dropsStr.toBigDecimalOrNull() ?: return@use
                    return drops.divide(BigDecimal("1000000"), 6, RoundingMode.HALF_UP).toDouble()
                }
            } catch (e: Exception) {
                lastErr = e
            }
        }
        throw IllegalStateException("Could not reach XRP Ledger nodes: ${lastErr?.message ?: "RPC unavailable"}")
    }

    private fun fetchStablecoinTokenBalance(
        coinId: String,
        network: String,
        address: String
    ): Pair<Double, String> {
        val isUsdt = coinId == "tether"
        return when (network) {
            "TRC20" -> {
                require(address.startsWith("T") && address.length == 34) {
                    "TRON TRC-20 address must start with 'T' (34 characters)."
                }
                val contract = if (isUsdt) "TR7NHqjeKQxGTCi8q8ZY4pL8otSzgjLj6t" else "TEkxiTehnzSmSe2XqrBj4w32RUN966rdz8"
                fetchTronTrc20Balance(address, contract, 6) to "TRON (TRC-20)"
            }
            "SOLANA" -> {
                require(address.length in 32..44 && !address.startsWith("0x", ignoreCase = true)) {
                    "Enter a valid Solana Base58 wallet address."
                }
                val mint = if (isUsdt) "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB" else "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v"
                fetchSolanaSplTokenBalance(address, mint) to "Solana (SPL)"
            }
            "ERC20" -> {
                requireEvmAddress(address, "Ethereum ERC-20")
                val contract = if (isUsdt) "0xdAC17F958D2ee523a2206206994597C13D831ec7" else "0xA0b86991c6218b36c1d19D4a2e9Eb0cE3606eB48"
                val bal = fetchEvmErc20Balance(
                    address = address,
                    contractAddresses = listOf(contract),
                    decimals = 6,
                    rpcUrls = listOf(
                        "https://ethereum-rpc.publicnode.com",
                        "https://cloudflare-eth.com",
                        "https://rpc.ankr.com/eth"
                    )
                )
                bal to "Ethereum (ERC-20)"
            }
            "BEP20" -> {
                requireEvmAddress(address, "BNB Smart Chain BEP-20")
                val contract = if (isUsdt) "0x55d398326f99059fF775485246999027B3197955" else "0x8AC76a51cc950d9822D68b83fE1Ad97B32Cd580d"
                val bal = fetchEvmErc20Balance(
                    address = address,
                    contractAddresses = listOf(contract),
                    decimals = 18,
                    rpcUrls = listOf(
                        "https://bsc-rpc.publicnode.com",
                        "https://bsc-dataseed.binance.org"
                    )
                )
                bal to "BNB Smart Chain (BEP-20)"
            }
            "POLYGON" -> {
                requireEvmAddress(address, "Polygon PoS")
                val contracts = if (isUsdt) {
                    listOf("0xc2132D05D31c914a87C6611C10748AEb04B58e8F")
                } else {
                    // Sum both Native USDC and Bridged USDC.e on Polygon
                    listOf(
                        "0x3c499c542cEF5E3811e1192ce70d8cC03d5c3359",
                        "0x2791Bca1f2de4661ED88A30C99A7a9449Aa84174"
                    )
                }
                val bal = fetchEvmErc20Balance(
                    address = address,
                    contractAddresses = contracts,
                    decimals = 6,
                    rpcUrls = listOf(
                        "https://polygon-bor-rpc.publicnode.com",
                        "https://polygon-rpc.com"
                    )
                )
                bal to "Polygon PoS"
            }
            "ARBITRUM" -> {
                requireEvmAddress(address, "Arbitrum One")
                val contracts = if (isUsdt) {
                    listOf("0xFd086bC7CD5C481DCC9C85ebE478A1C0b69FCbb9")
                } else {
                    listOf(
                        "0xaf88d065e77c8cC2239327C5EDb3A432268e5831",
                        "0xFF970A61A04b1cA14834A43f5dE4533eBDDB5CC8"
                    )
                }
                val bal = fetchEvmErc20Balance(
                    address = address,
                    contractAddresses = contracts,
                    decimals = 6,
                    rpcUrls = listOf(
                        "https://arbitrum-one-rpc.publicnode.com",
                        "https://arb1.arbitrum.io/rpc"
                    )
                )
                bal to "Arbitrum One"
            }
            "BASE" -> {
                require(!isUsdt) { "USDT is not natively issued on Base; choose USDC for Base." }
                requireEvmAddress(address, "Base Mainnet")
                val bal = fetchEvmErc20Balance(
                    address = address,
                    contractAddresses = listOf("0x833589fCD6eDb6E08f4c7C32D4f71b54bdA02913"),
                    decimals = 6,
                    rpcUrls = listOf(
                        "https://base-rpc.publicnode.com",
                        "https://mainnet.base.org"
                    )
                )
                bal to "Base Mainnet"
            }
            "OPTIMISM" -> {
                requireEvmAddress(address, "Optimism")
                val contract = if (isUsdt) "0x94b008aA00579c1307B0EF2c499aD98a8ce58e58" else "0x0b2C639c533813f4Aa9D7837CAf62653d097Ff85"
                val bal = fetchEvmErc20Balance(
                    address = address,
                    contractAddresses = listOf(contract),
                    decimals = 6,
                    rpcUrls = listOf(
                        "https://optimism-rpc.publicnode.com",
                        "https://mainnet.optimism.io"
                    )
                )
                bal to "Optimism"
            }
            "AVAXC" -> {
                requireEvmAddress(address, "Avalanche C-Chain")
                val contract = if (isUsdt) "0x9702230A8Ea53601f5cD2dc00fDBc13d4dF4A8c7" else "0xB97EF9Ef8734C71904D8002F8b6Bc66Dd9c48a6E"
                val bal = fetchEvmErc20Balance(
                    address = address,
                    contractAddresses = listOf(contract),
                    decimals = 6,
                    rpcUrls = listOf(
                        "https://avalanche-c-chain-rpc.publicnode.com",
                        "https://api.avax.network/ext/bc/C/rpc"
                    )
                )
                bal to "Avalanche C-Chain"
            }
            else -> throw IllegalStateException("Unsupported network '$network' for ${if (isUsdt) "USDT" else "USDC"}.")
        }
    }

    private fun requireEvmAddress(address: String, networkLabel: String) {
        require(address.startsWith("0x", ignoreCase = true) && address.length == 42) {
            "$networkLabel address must start with 0x (42 characters)."
        }
    }

    private fun fetchEvmErc20Balance(
        address: String,
        contractAddresses: List<String>,
        decimals: Int,
        rpcUrls: List<String>
    ): Double {
        val padded = address.removePrefix("0x").removePrefix("0X").lowercase(Locale.US).padStart(64, '0')
        val callData = "0x70a08231$padded" // balanceOf(address)
        val divisor = BigDecimal.TEN.pow(decimals)

        var total = BigDecimal.ZERO
        var anySucceeded = false
        var lastErr: Exception? = null

        for (contract in contractAddresses) {
            val payload = JSONObject().apply {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "eth_call")
                put(
                    "params",
                    JSONArray()
                        .put(JSONObject().apply {
                            put("to", contract)
                            put("data", callData)
                        })
                        .put("latest")
                )
            }.toString()

            var contractFetched = false
            for (url in rpcUrls) {
                try {
                    val req = Request.Builder()
                        .url(url)
                        .post(payload.toRequestBody(jsonMediaType))
                        .header("Accept", "application/json")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val obj = JSONObject(resp.body?.string() ?: "{}")
                        if (obj.has("error")) return@use
                        val hex = obj.optString("result", "")
                        if (hex.startsWith("0x", ignoreCase = true)) {
                            val cleanHex = hex.removePrefix("0x").removePrefix("0X").trimStart('0').ifBlank { "0" }
                            val rawInt = BigInteger(cleanHex, 16)
                            total = total.add(BigDecimal(rawInt).divide(divisor, 6, RoundingMode.HALF_UP))
                            contractFetched = true
                            anySucceeded = true
                        }
                    }
                    if (contractFetched) break
                } catch (e: Exception) {
                    lastErr = e
                }
            }
        }
        if (!anySucceeded) {
            throw IllegalStateException("Could not fetch ERC-20 token balance: ${lastErr?.message ?: "RPC unavailable"}")
        }
        return total.toDouble()
    }

    private fun fetchTronTrc20Balance(address: String, contractAddress: String, decimals: Int): Double {
        val req = Request.Builder()
            .url("https://api.trongrid.io/v1/accounts/$address")
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("TronGrid HTTP ${resp.code}")
            val root = JSONObject(resp.body?.string() ?: "{}")
            val data = root.optJSONArray("data")
            if (data == null || data.length() == 0) return 0.0
            val trc20Arr = data.getJSONObject(0).optJSONArray("trc20") ?: return 0.0
            val divisor = BigDecimal.TEN.pow(decimals)
            var total = BigDecimal.ZERO
            for (i in 0 until trc20Arr.length()) {
                val entry = trc20Arr.optJSONObject(i) ?: continue
                if (entry.has(contractAddress)) {
                    val raw = entry.optString(contractAddress, "0").toBigDecimalOrNull() ?: BigDecimal.ZERO
                    total = total.add(raw.divide(divisor, 6, RoundingMode.HALF_UP))
                }
            }
            return total.toDouble()
        }
    }

    private fun fetchSolanaSplTokenBalance(ownerAddress: String, mintAddress: String): Double {
        val payload = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", 1)
            put("method", "getTokenAccountsByOwner")
            put(
                "params",
                JSONArray()
                    .put(ownerAddress)
                    .put(JSONObject().apply { put("mint", mintAddress) })
                    .put(JSONObject().apply { put("encoding", "jsonParsed") })
            )
        }.toString()
        val req = Request.Builder()
            .url("https://api.mainnet-beta.solana.com")
            .post(payload.toRequestBody(jsonMediaType))
            .header("Accept", "application/json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Solana RPC HTTP ${resp.code}")
            val root = JSONObject(resp.body?.string() ?: "{}")
            val valueArr = root.optJSONObject("result")?.optJSONArray("value") ?: return 0.0
            var total = 0.0
            for (i in 0 until valueArr.length()) {
                val acc = valueArr.optJSONObject(i)
                    ?.optJSONObject("account")
                    ?.optJSONObject("data")
                    ?.optJSONObject("parsed")
                    ?.optJSONObject("info")
                    ?.optJSONObject("tokenAmount")
                if (acc != null) {
                    val uiAmt = acc.optDouble("uiAmount", Double.NaN)
                    if (!uiAmt.isNaN()) {
                        total += uiAmt
                    } else {
                        val uiStr = acc.optString("uiAmountString", "0").toDoubleOrNull() ?: 0.0
                        total += uiStr
                    }
                }
            }
            return total
        }
    }

    /**
     * Infers likely coinId from a pasted public wallet address prefix (if unambiguous).
     */
    fun inferCoinIdFromAddress(address: String): String? {
        val a = address.trim()
        return when {
            a.startsWith("bc1", ignoreCase = true) || ((a.startsWith("1") || a.startsWith("3")) && a.length in 26..35) -> "bitcoin"
            a.startsWith("ltc1", ignoreCase = true) -> "litecoin"
            a.startsWith("r") && a.length in 25..35 -> "ripple"
            a.startsWith("T") && a.length == 34 -> "tron"
            a.startsWith("D") && a.length == 34 -> "dogecoin"
            else -> null
        }
    }

    /**
     * Fetches real-time Gold (24K, 22K, 18K) and Silver (999) bullion rates per gram, per 10g, and per kg in INR
     * from live public bullion feeds (GoldPrice.org -> Gold-API -> COMEX Yahoo Finance fallback).
     */
    suspend fun fetchLiveBullionRates(): Result<LiveBullionQuote> = withContext(Dispatchers.IO) {
        runCatching {
            // 1. Primary: GoldPrice.org live bullion INR endpoint (direct XAU/INR & XAG/INR per troy ounce)
            runCatching {
                val req = Request.Builder()
                    .url("https://data-asg.goldprice.org/dbXRates/INR")
                    .header("Accept", "application/json")
                    .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) AppleWebKit/537.36")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = JSONObject(resp.body?.string() ?: "{}")
                        val items = root.optJSONArray("items")
                        if (items != null && items.length() > 0) {
                            val first = items.getJSONObject(0)
                            val xauInrOz = first.optDouble("xauPrice", 0.0)
                            val xagInrOz = first.optDouble("xagPrice", 0.0)
                            if (xauInrOz > 0.0 && xagInrOz > 0.0) {
                                return@runCatching buildBullionQuoteFromInrOz(
                                    xauInrPerOz = xauInrOz,
                                    xagInrPerOz = xagInrOz,
                                    goldChangePct = first.optDouble("pcXau", 0.0),
                                    silverChangePct = first.optDouble("pcXag", 0.0),
                                    sourceName = "GoldPrice.org"
                                )
                            }
                        }
                    }
                }
            }

            // 2. Fallback: Gold-API.com live bullion spot (USD/oz) + live USD/INR FX
            val usdInr = fetchUsdToInrRate()
            runCatching {
                val xauUsd = fetchGoldApiUsdPrice("XAU")
                val xagUsd = fetchGoldApiUsdPrice("XAG")
                if (xauUsd > 0.0 && xagUsd > 0.0) {
                    return@runCatching buildBullionQuoteFromInrOz(
                        xauInrPerOz = xauUsd * usdInr,
                        xagInrPerOz = xagUsd * usdInr,
                        goldChangePct = 0.0,
                        silverChangePct = 0.0,
                        sourceName = "Gold-API Bullion"
                    )
                }
            }

            // 3. Fallback: Yahoo Finance COMEX Gold (GC=F) & Silver (SI=F) Futures + live USD/INR FX
            val goldComex = fetchYahooChartQuote("GC=F")
            val silverComex = fetchYahooChartQuote("SI=F")
            if (goldComex != null && goldComex.priceInr > 0.0 && silverComex != null && silverComex.priceInr > 0.0) {
                return@runCatching buildBullionQuoteFromInrOz(
                    xauInrPerOz = goldComex.priceInr,
                    xagInrPerOz = silverComex.priceInr,
                    goldChangePct = goldComex.changePercent,
                    silverChangePct = silverComex.changePercent,
                    sourceName = "COMEX Live Bullion"
                )
            }

            throw IllegalStateException("Could not fetch live bullion rates from bullion websites. Check internet.")
        }
    }

    private fun fetchGoldApiUsdPrice(metalSymbol: String): Double {
        val req = Request.Builder()
            .url("https://api.gold-api.com/price/$metalSymbol")
            .header("Accept", "application/json")
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) 0.0
            else JSONObject(resp.body?.string() ?: "{}").optDouble("price", 0.0)
        }
    }

    private fun buildBullionQuoteFromInrOz(
        xauInrPerOz: Double,
        xagInrPerOz: Double,
        goldChangePct: Double,
        silverChangePct: Double,
        sourceName: String
    ): LiveBullionQuote {
        val gold24kPerGram = xauInrPerOz / TROY_OUNCE_IN_GRAMS
        val gold22kPerGram = gold24kPerGram * (22.0 / 24.0)
        val gold18kPerGram = gold24kPerGram * (18.0 / 24.0)
        val silverPerGram = xagInrPerOz / TROY_OUNCE_IN_GRAMS
        return LiveBullionQuote(
            gold24kPerGram = gold24kPerGram,
            gold22kPerGram = gold22kPerGram,
            gold18kPerGram = gold18kPerGram,
            silverPerGram = silverPerGram,
            gold24kPer10g = gold24kPerGram * 10.0,
            gold22kPer10g = gold22kPerGram * 10.0,
            silverPerKg = silverPerGram * 1000.0,
            goldChange24hPercent = goldChangePct,
            silverChange24hPercent = silverChangePct,
            sourceName = sourceName
        )
    }

    /**
     * Fetches latest Indian Mutual Fund NAV from free public AMFI / MFapi.in endpoint.
     */
    suspend fun fetchMutualFundNav(schemeCode: String): Result<MutualFundNavQuote> =
        withContext(Dispatchers.IO) {
            runCatching {
                val clean = schemeCode.trim()
                require(clean.isNotEmpty() && clean.all { it.isDigit() }) {
                    "Enter a numeric AMFI scheme code (e.g., 122639)"
                }
                val request = Request.Builder()
                    .url("https://api.mfapi.in/mf/$clean")
                    .header("Accept", "application/json")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("MFapi HTTP ${response.code}")
                    }
                    val root = JSONObject(response.body?.string() ?: "{}")
                    val meta = root.optJSONObject("meta")
                    val data = root.optJSONArray("data")
                    if (data == null || data.length() == 0) {
                        throw IllegalStateException("No NAV data found for scheme $clean")
                    }
                    val latest = data.getJSONObject(0)
                    MutualFundNavQuote(
                        schemeCode = clean,
                        schemeName = meta?.optString("scheme_name", "Scheme $clean") ?: "Scheme $clean",
                        nav = latest.optString("nav", "0").toDoubleOrNull() ?: 0.0,
                        navDate = latest.optString("date", "")
                    )
                }
            }
        }

    /**
     * Resolves a Mutual Fund by numeric AMFI code OR by searching MFapi.in by scheme name,
     * returning the latest live NAV and resolved AMFI scheme code.
     */
    suspend fun resolveAndFetchMutualFundNav(codeOrIsin: String, schemeName: String): Result<MutualFundNavQuote> =
        withContext(Dispatchers.IO) {
            val cleanCode = codeOrIsin.trim()
            if (cleanCode.isNotEmpty() && cleanCode.all { it.isDigit() }) {
                return@withContext fetchMutualFundNav(cleanCode)
            }
            runCatching {
                val rawQuery = schemeName.ifBlank { cleanCode }
                    .replace(Regex("""\([^)]*\)"""), " ")
                    .replace("-", " ")
                    .replace(Regex("""\s+"""), " ")
                    .trim()
                require(rawQuery.length >= 3) { "Enter a Mutual Fund name or AMFI code to fetch live NAV." }

                // Try progressively shorter search terms if exact long CAS name returns 0 hits
                val tokens = rawQuery.split(" ").filter { it.length > 1 }
                val candidates = buildList {
                    add(tokens.take(5).joinToString(" "))
                    if (tokens.size > 3) add(tokens.take(3).joinToString(" "))
                    if (tokens.size > 2) add(tokens.take(2).joinToString(" "))
                }.distinct()

                var bestCode: String? = null
                val wantDirect = rawQuery.contains("direct", ignoreCase = true)
                val wantGrowth = !rawQuery.contains("idcw", ignoreCase = true) && !rawQuery.contains("dividend", ignoreCase = true)

                for (q in candidates) {
                    val encoded = URLEncoder.encode(q, "UTF-8")
                    val req = Request.Builder()
                        .url("https://api.mfapi.in/mf/search?q=$encoded")
                        .header("Accept", "application/json")
                        .build()
                    val arr = client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) JSONArray() else JSONArray(resp.body?.string() ?: "[]")
                    }
                    if (arr.length() > 0) {
                        var bestScore = Int.MIN_VALUE
                        for (i in 0 until minOf(arr.length(), 40)) {
                            val item = arr.optJSONObject(i) ?: continue
                            val name = item.optString("schemeName", "")
                            val code = item.optString("schemeCode", "")
                            if (code.isBlank()) continue
                            val lower = name.lowercase(Locale.US)
                            var score = 0
                            tokens.forEach { t -> if (lower.contains(t.lowercase(Locale.US))) score += 10 }
                            if (wantDirect && "direct" in lower) score += 15
                            if (!wantDirect && "regular" in lower) score += 8
                            if (wantGrowth && "growth" in lower) score += 15
                            if (score > bestScore) {
                                bestScore = score
                                bestCode = code
                            }
                        }
                        if (bestCode != null) break
                    }
                }
                val resolvedCode = bestCode ?: throw IllegalStateException("No matching AMFI Mutual Fund found for \"$rawQuery\".")
                fetchMutualFundNav(resolvedCode).getOrThrow()
            }
        }

    /**
     * Fetches live NSE / BSE (or global) stock price via Yahoo Finance public chart & search endpoints.
     * Supports NSE ticker (e.g. RELIANCE, TCS, HDFCBANK), .NS/.BO tickers, ISINs, or company names.
     */
    suspend fun fetchStockLivePrice(symbolOrIsin: String, companyName: String = ""): Result<StockPriceQuote> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawSym = symbolOrIsin.trim().uppercase(Locale.US)
                val candidates = mutableListOf<String>()

                // If user entered a clean ticker (not an ISIN starting with INE/INF of length 12)
                val looksLikeIsin = rawSym.length == 12 && (rawSym.startsWith("INE") || rawSym.startsWith("INF"))
                if (rawSym.isNotBlank() && !looksLikeIsin && !rawSym.contains(" ")) {
                    if (rawSym.contains(".")) {
                        candidates.add(rawSym)
                    } else {
                        candidates.add("$rawSym.NS")
                        candidates.add("$rawSym.BO")
                        candidates.add(rawSym)
                    }
                }

                // Try direct chart fetch first
                for (sym in candidates) {
                    val hit = fetchYahooChartQuote(sym)
                    if (hit != null) return@runCatching hit
                }

                // Otherwise resolve symbol via Yahoo Finance public search (supports ISIN & company name)
                val searchQueries = buildList {
                    if (rawSym.isNotBlank()) add(rawSym)
                    if (companyName.isNotBlank()) {
                        val cleaned = companyName
                            .replace(Regex("""\b(limited|ltd\.?|india|eq|equity|pvt\.?)\b""", RegexOption.IGNORE_CASE), "")
                            .replace(Regex("""\s+"""), " ")
                            .trim()
                        if (cleaned.isNotBlank()) add(cleaned)
                    }
                }.distinct()

                for (q in searchQueries) {
                    val resolvedSym = searchYahooEquitySymbol(q) ?: continue
                    val hit = fetchYahooChartQuote(resolvedSym)
                    if (hit != null) return@runCatching hit
                }

                throw IllegalStateException("Could not find live stock quote for ${symbolOrIsin.ifBlank { companyName }}.")
            }
        }

    private suspend fun fetchYahooChartQuote(yahooSymbol: String): StockPriceQuote? {
        val encoded = URLEncoder.encode(yahooSymbol, "UTF-8")
        val req = Request.Builder()
            .url("https://query1.finance.yahoo.com/v8/finance/chart/$encoded?interval=1d&range=5d")
            .header("Accept", "application/json")
            .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) AppleWebKit/537.36")
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string() ?: "{}")
                val resultArr = root.optJSONObject("chart")?.optJSONArray("result") ?: return@use null
                if (resultArr.length() == 0) return@use null
                val meta = resultArr.getJSONObject(0).optJSONObject("meta") ?: return@use null
                val rawPrice = meta.optDouble("regularMarketPrice", 0.0)
                if (rawPrice <= 0.0) return@use null
                val prevClose = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", rawPrice))
                val chgPct = if (prevClose > 0.0) ((rawPrice - prevClose) / prevClose) * 100.0 else 0.0
                val currency = meta.optString("currency", "INR").uppercase(Locale.US)
                val priceInr = if (currency == "USD") rawPrice * fetchUsdToInrRate() else rawPrice
                val exchange = meta.optString("exchangeName", if (yahooSymbol.endsWith(".NS")) "NSE" else "BSE")
                val name = meta.optString("shortName", meta.optString("longName", yahooSymbol))
                StockPriceQuote(
                    symbol = meta.optString("symbol", yahooSymbol),
                    displayName = name,
                    priceInr = priceInr,
                    changePercent = chgPct,
                    exchange = exchange
                )
            }
        }.getOrNull()
    }

    private fun searchYahooEquitySymbol(query: String): String? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val req = Request.Builder()
            .url("https://query1.finance.yahoo.com/v1/finance/search?q=$encoded&quotesCount=8&newsCount=0")
            .header("Accept", "application/json")
            .header("User-Agent", "Mozilla/5.0 (Android 14; Mobile) AppleWebKit/537.36")
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val quotes = JSONObject(resp.body?.string() ?: "{}").optJSONArray("quotes") ?: return@use null
                var nseBest: String? = null
                var bseBest: String? = null
                var fallbackBest: String? = null
                for (i in 0 until quotes.length()) {
                    val q = quotes.optJSONObject(i) ?: continue
                    val sym = q.optString("symbol", "")
                    if (sym.isBlank()) continue
                    val qType = q.optString("quoteType", "")
                    if (qType != "EQUITY" && qType != "ETF") continue
                    when {
                        sym.endsWith(".NS", ignoreCase = true) && nseBest == null -> nseBest = sym
                        sym.endsWith(".BO", ignoreCase = true) && bseBest == null -> bseBest = sym
                        fallbackBest == null -> fallbackBest = sym
                    }
                }
                nseBest ?: bseBest ?: fallbackBest
            }
        }.getOrNull()
    }
}
