package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Context
import coil.ImageLoader
import coil.compose.SubcomposeAsyncImage
import coil.decode.SvgDecoder
import coil.request.CachePolicy
import coil.request.ImageRequest
import java.util.Locale

/**
 * Resolves original official brand logos (PNG/WebP via CDN + official domain high-res icons)
 * for all Indian banks, digital payment apps/wallets, cryptocurrencies, and crypto wallets/exchanges.
 */
object BrandLogoRegistry {

    private data class BankBrandSource(
        val ifscSlug: String? = null,
        val domains: List<String> = emptyList()
    )

    private val bankCodeSources: Map<String, BankBrandSource> = mapOf(
        // Major Indian Public & Private Sector Banks
        "SBI" to BankBrandSource("sbin", listOf("sbi.co.in", "onlinesbi.sbi")),
        "HDFC" to BankBrandSource("hdfc", listOf("hdfcbank.com")),
        "ICICI" to BankBrandSource("icic", listOf("icicibank.com")),
        "AXIS" to BankBrandSource("utib", listOf("axisbank.com")),
        "KOTAK" to BankBrandSource("kkbk", listOf("kotak.com")),
        "BOB" to BankBrandSource("barb", listOf("bankofbaroda.in")),
        "PNB" to BankBrandSource("punb", listOf("pnbindia.in")),
        "CANARA" to BankBrandSource("cnrb", listOf("canarabank.com")),
        "UNION" to BankBrandSource("ubin", listOf("unionbankofindia.co.in")),
        "IDFC" to BankBrandSource("idfb", listOf("idfcfirstbank.com")),
        "INDUSIND" to BankBrandSource("indb", listOf("indusind.com")),
        "YES" to BankBrandSource("yesb", listOf("yesbank.in")),
        "FEDERAL" to BankBrandSource("fdrl", listOf("federalbank.co.in")),
        // Small Finance & Co-operative Banks
        "UNITY_SFB" to BankBrandSource("unba", listOf("theunitybank.com", "unitybank.co.in", "unity.bank.in")),
        "SLICE_SFB" to BankBrandSource("nesf", listOf("sliceit.com", "slice.bank.in")),
        "SURYODAY" to BankBrandSource("sury", listOf("suryodaybank.com", "suryoday.bank.in")),
        "SARVODAYA" to BankBrandSource(null, listOf("sarvodayabank.com", "sarvodaya.bank.in", "ssbl.bank.in")),
        "AU_SFB" to BankBrandSource("aubl", listOf("aubank.in")),
        "EQUITAS_SFB" to BankBrandSource("esfb", listOf("equitasbank.com")),
        "JANA_SFB" to BankBrandSource("jsfb", listOf("janabank.com")),
        "UJJIVAN_SFB" to BankBrandSource("ujvn", listOf("ujjivansfb.in")),
        // Payments Banks
        "IPPB" to BankBrandSource("ippb", listOf("ippbonline.com")),
        "AIRTEL_PB" to BankBrandSource("airp", listOf("airtel.in")),
        "JIO_PB" to BankBrandSource("jiop", listOf("jiopaymentsbank.com", "jio.com")),
        // Digital Payment Apps & Wallets
        "GPAY" to BankBrandSource(null, listOf("pay.google.com")),
        "PHONEPE" to BankBrandSource(null, listOf("phonepe.com")),
        "PAYTM" to BankBrandSource(null, listOf("paytm.com")),
        "AMAZON_PAY" to BankBrandSource(null, listOf("amazon.in", "pay.amazon.in")),
        "UPI_LITE" to BankBrandSource(null, listOf("bhimupi.org.in", "npci.org.in")),
        "CRED" to BankBrandSource(null, listOf("cred.club")),
        "MOBIKWIK" to BankBrandSource(null, listOf("mobikwik.com")),
        "FASTAG" to BankBrandSource(null, listOf("npci.org.in", "ihmcl.co.in")),
        // Pension / Govt Schemes / RBI
        "NPS" to BankBrandSource(null, listOf("npstrust.org.in", "npscra.nsdl.co.in")),
        "EPFO" to BankBrandSource(null, listOf("epfindia.gov.in")),
        "POST_OFFICE" to BankBrandSource("ippb", listOf("indiapost.gov.in", "ippbonline.com")),
        "RBI" to BankBrandSource(null, listOf("rbi.org.in"))
    )

    // Keyword matcher for custom bank/app/broker/PFM names entered by the user
    private val nameKeywordSources: List<Pair<String, BankBrandSource>> = listOf(
        "unity" to BankBrandSource("unba", listOf("theunitybank.com", "unitybank.co.in", "unity.bank.in")),
        "slice" to BankBrandSource("nesf", listOf("sliceit.com", "slice.bank.in")),
        "suryoday" to BankBrandSource("sury", listOf("suryodaybank.com", "suryoday.bank.in")),
        "sarvodaya" to BankBrandSource(null, listOf("sarvodayabank.com", "sarvodaya.bank.in", "ssbl.bank.in")),
        "state bank" to BankBrandSource("sbin", listOf("sbi.co.in")),
        "sbi" to BankBrandSource("sbin", listOf("sbi.co.in")),
        "hdfc" to BankBrandSource("hdfc", listOf("hdfcbank.com")),
        "icici" to BankBrandSource("icic", listOf("icicibank.com")),
        "axis" to BankBrandSource("utib", listOf("axisbank.com")),
        "kotak" to BankBrandSource("kkbk", listOf("kotak.com")),
        "baroda" to BankBrandSource("barb", listOf("bankofbaroda.in")),
        "punjab national" to BankBrandSource("punb", listOf("pnbindia.in")),
        "pnb" to BankBrandSource("punb", listOf("pnbindia.in")),
        "canara" to BankBrandSource("cnrb", listOf("canarabank.com")),
        "union bank" to BankBrandSource("ubin", listOf("unionbankofindia.co.in")),
        "idfc" to BankBrandSource("idfb", listOf("idfcfirstbank.com")),
        "indusind" to BankBrandSource("indb", listOf("indusind.com")),
        "yes bank" to BankBrandSource("yesb", listOf("yesbank.in")),
        "federal" to BankBrandSource("fdrl", listOf("federalbank.co.in")),
        "au small" to BankBrandSource("aubl", listOf("aubank.in")),
        "equitas" to BankBrandSource("esfb", listOf("equitasbank.com")),
        "jana" to BankBrandSource("jsfb", listOf("janabank.com")),
        "ujjivan" to BankBrandSource("ujvn", listOf("ujjivansfb.in")),
        "india post" to BankBrandSource("ippb", listOf("ippbonline.com")),
        "ippb" to BankBrandSource("ippb", listOf("ippbonline.com")),
        "airtel" to BankBrandSource("airp", listOf("airtel.in")),
        "jio" to BankBrandSource("jiop", listOf("jiopaymentsbank.com", "jio.com")),
        "bank of india" to BankBrandSource("bkid", listOf("bankofindia.co.in")),
        "indian bank" to BankBrandSource("idib", listOf("indianbank.in")),
        "indian overseas" to BankBrandSource("ioba", listOf("iob.in")),
        "central bank" to BankBrandSource("cbin", listOf("centralbankofindia.co.in")),
        "bank of maharashtra" to BankBrandSource("mahb", listOf("bankofmaharashtra.in")),
        "idbi" to BankBrandSource("ibkl", listOf("idbibank.in")),
        "uco" to BankBrandSource("ucba", listOf("ucobank.com")),
        "rbl" to BankBrandSource("ratn", listOf("rblbank.com")),
        "bandhan" to BankBrandSource("bdbl", listOf("bandhanbank.com")),
        "south indian" to BankBrandSource("sibl", listOf("southindianbank.com")),
        "karnataka" to BankBrandSource("karb", listOf("karnatakabank.com")),
        "karur vysya" to BankBrandSource("kvbl", listOf("kvb.co.in")),
        "dbs" to BankBrandSource("dbss", listOf("dbs.com")),
        "hsbc" to BankBrandSource("hsbc", listOf("hsbc.co.in")),
        "standard chartered" to BankBrandSource("scbl", listOf("sc.com")),
        "citi" to BankBrandSource("citi", listOf("citibank.co.in")),
        "google pay" to BankBrandSource(null, listOf("pay.google.com")),
        "gpay" to BankBrandSource(null, listOf("pay.google.com")),
        "phonepe" to BankBrandSource(null, listOf("phonepe.com")),
        "paytm" to BankBrandSource(null, listOf("paytm.com")),
        "amazon" to BankBrandSource(null, listOf("amazon.in")),
        "bhim" to BankBrandSource(null, listOf("bhimupi.org.in")),
        "cred" to BankBrandSource(null, listOf("cred.club")),
        "mobikwik" to BankBrandSource(null, listOf("mobikwik.com")),
        "bharatpe" to BankBrandSource(null, listOf("bharatpe.com")),
        "freecharge" to BankBrandSource(null, listOf("freecharge.in")),
        "jupiter" to BankBrandSource(null, listOf("jupiter.money")),
        "fi money" to BankBrandSource(null, listOf("fi.money")),
        "niyo" to BankBrandSource(null, listOf("goniyo.com")),
        "paypal" to BankBrandSource(null, listOf("paypal.com")),
        // Brokers, AMCs & NPS PFMs
        "zerodha" to BankBrandSource(null, listOf("zerodha.com")),
        "kite" to BankBrandSource(null, listOf("zerodha.com")),
        "groww" to BankBrandSource(null, listOf("groww.in")),
        "upstox" to BankBrandSource(null, listOf("upstox.com")),
        "angel" to BankBrandSource(null, listOf("angelone.in")),
        "indmoney" to BankBrandSource(null, listOf("indmoney.com")),
        "kuvera" to BankBrandSource(null, listOf("kuvera.in")),
        "coin" to BankBrandSource(null, listOf("zerodha.com")),
        "uti" to BankBrandSource(null, listOf("utimf.com")),
        "lic" to BankBrandSource(null, listOf("licindia.in")),
        "aditya birla" to BankBrandSource(null, listOf("adityabirlacapital.com")),
        "tata" to BankBrandSource(null, listOf("tatapensionmanagement.com", "tatamutualfund.com")),
        "nippon" to BankBrandSource(null, listOf("mf.nipponindiaim.com")),
        "mirae" to BankBrandSource(null, listOf("miraeassetmf.co.in")),
        "parag parikh" to BankBrandSource(null, listOf("amc.ppfas.com")),
        "ppfas" to BankBrandSource(null, listOf("amc.ppfas.com")),
        "quant" to BankBrandSource(null, listOf("quantmutual.com")),
        "nps" to BankBrandSource(null, listOf("npstrust.org.in")),
        // Govt Institutions, NBFCs & Insurers (Loans, SGB, EPF, Insurance)
        "epfo" to BankBrandSource(null, listOf("epfindia.gov.in")),
        "rbi" to BankBrandSource(null, listOf("rbi.org.in")),
        "reserve bank" to BankBrandSource(null, listOf("rbi.org.in")),
        "post office" to BankBrandSource("ippb", listOf("indiapost.gov.in", "ippbonline.com")),
        "bajaj finserv" to BankBrandSource(null, listOf("bajajfinserv.in")),
        "bajaj allianz" to BankBrandSource(null, listOf("bajajallianz.com")),
        "bajaj" to BankBrandSource(null, listOf("bajajfinserv.in")),
        "hdfc ergo" to BankBrandSource("hdfc", listOf("hdfcergo.com", "hdfcbank.com")),
        "hdfc life" to BankBrandSource("hdfc", listOf("hdfclife.com", "hdfcbank.com")),
        "icici lombard" to BankBrandSource("icic", listOf("icicilombard.com", "icicibank.com")),
        "icici prudential" to BankBrandSource("icic", listOf("iciciprulife.com", "icicibank.com")),
        "sbi life" to BankBrandSource("sbin", listOf("sbilife.co.in", "sbi.co.in")),
        "star health" to BankBrandSource(null, listOf("starhealth.in")),
        "niva bupa" to BankBrandSource(null, listOf("nivabupa.com")),
        "care health" to BankBrandSource(null, listOf("careinsurance.com")),
        "max life" to BankBrandSource(null, listOf("maxlifeinsurance.com")),
        "axis max" to BankBrandSource("utib", listOf("maxlifeinsurance.com", "axisbank.com")),
        "tata aia" to BankBrandSource(null, listOf("tataaia.com")),
        "tata capital" to BankBrandSource(null, listOf("tatacapital.com")),
        "acko" to BankBrandSource(null, listOf("acko.com")),
        "digit" to BankBrandSource(null, listOf("godigit.com")),
        "muthoot" to BankBrandSource(null, listOf("muthootfinance.com")),
        "manappuram" to BankBrandSource(null, listOf("manappuram.com")),
        "shriram" to BankBrandSource(null, listOf("shriramfinance.in")),
        "pnb housing" to BankBrandSource("punb", listOf("pnbhousing.com")),
        "lic housing" to BankBrandSource(null, listOf("lichousing.com", "licindia.in")),
        "new india" to BankBrandSource(null, listOf("newindia.co.in")),
        "oriental" to BankBrandSource(null, listOf("orientalinsurance.org.in")),
        "united india" to BankBrandSource(null, listOf("uiic.co.in"))
    )

    private data class CryptoBrandSpec(
        val coinGeckoDirectUrl: String,
        val symbolLower: String,
        val brandColorHex: Long
    )

    private val cryptoSpecs: Map<String, CryptoBrandSpec> = mapOf(
        "bitcoin" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/1/large/bitcoin.png", "btc", 0xFFF7931A),
        "ethereum" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/279/large/ethereum.png", "eth", 0xFF627EEA),
        "solana" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/4128/large/solana.png", "sol", 0xFF9945FF),
        "tether" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/325/large/Tether.png", "usdt", 0xFF26A17B),
        "binancecoin" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/825/large/bnb-icon2_2x.png", "bnb", 0xFFF3BA2F),
        "ripple" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/44/large/xrp-symbol-white-128.png", "xrp", 0xFF23292F),
        "cardano" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/975/large/cardano.png", "ada", 0xFF0033AD),
        "dogecoin" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/5/large/dogecoin.png", "doge", 0xFFC2A633),
        "tron" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/1094/large/tron-logo.png", "trx", 0xFFEF0027),
        "matic-network" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/4713/large/polygon.png", "matic", 0xFF8247E5),
        "polygon-ecosystem-token" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/4713/large/polygon.png", "matic", 0xFF8247E5),
        "litecoin" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/2/large/litecoin.png", "ltc", 0xFF345D9D),
        "chainlink" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/877/large/chainlink-new-logo.png", "link", 0xFF2A5ADA),
        "usd-coin" to CryptoBrandSpec("https://coin-images.coingecko.com/coins/images/6319/large/usdc.png", "usdc", 0xFF2775CA)
    )

    private val cryptoWalletDomains: List<Pair<String, List<String>>> = listOf(
        "metamask" to listOf("metamask.io"),
        "trust" to listOf("trustwallet.com"),
        "ledger" to listOf("ledger.com"),
        "binance" to listOf("binance.com"),
        "coindcx" to listOf("coindcx.com"),
        "phantom" to listOf("phantom.app"),
        "coinbase" to listOf("coinbase.com"),
        "coinswitch" to listOf("coinswitch.co"),
        "wazirx" to listOf("wazirx.com"),
        "zebpay" to listOf("zebpay.com"),
        "okx" to listOf("okx.com"),
        "bybit" to listOf("bybit.com"),
        "kraken" to listOf("kraken.com"),
        "exodus" to listOf("exodus.com"),
        "trezor" to listOf("trezor.io"),
        "kucoin" to listOf("kucoin.com"),
        "bitget" to listOf("bitget.com"),
        "safepal" to listOf("safepal.com"),
        "rabby" to listOf("rabby.io"),
        "solflare" to listOf("solflare.com")
    )

    private fun clearbitLogo(domain: String): String =
        "https://logo.clearbit.com/$domain?size=128"

    private fun faviconV2(domain: String): String =
        "https://t2.gstatic.com/faviconV2?client=SOCIAL&type=FAVICON&fallback_opts=TYPE,SIZE,URL&url=https://$domain&size=128"

    private fun googleS2(domain: String): String =
        "https://www.google.com/s2/favicons?domain=$domain&sz=128"

    private fun indianBanksSymbolSvg(slug: String): String =
        "https://cdn.jsdelivr.net/gh/praveenpuglia/indian-banks@HEAD/assets/logos/${slug.lowercase(Locale.US)}/symbol.svg"

    private fun indianBanksLogoSvg(slug: String): String =
        "https://cdn.jsdelivr.net/gh/praveenpuglia/indian-banks@HEAD/assets/logos/${slug.lowercase(Locale.US)}/logo.svg"

    private fun indianBanksSymbolPng(slug: String): String =
        "https://cdn.jsdelivr.net/gh/praveenpuglia/indian-banks@HEAD/assets/logos/${slug.lowercase(Locale.US)}/symbol.png"

    private fun indianBanksLogoPng(slug: String): String =
        "https://cdn.jsdelivr.net/gh/praveenpuglia/indian-banks@HEAD/assets/logos/${slug.lowercase(Locale.US)}/logo.png"

    fun bankAndAppLogoUrls(
        bankCode: String,
        bankName: String? = null,
        ifscCode: String? = null
    ): List<String> {
        val codeUpper = bankCode.trim().uppercase(Locale.US)
        if (codeUpper == "CASH") return emptyList()

        val urls = LinkedHashSet<String>()

        // 1. Dynamic 4-letter IFSC prefix lookup (works for 100+ Indian banks via official SVG symbols!)
        val ifscClean = ifscCode?.trim()?.uppercase(Locale.US).orEmpty()
        if (ifscClean.length >= 4 && ifscClean.take(4).all { it.isLetter() }) {
            val slug = ifscClean.take(4).lowercase(Locale.US)
            urls.add(indianBanksSymbolSvg(slug))
            urls.add(indianBanksSymbolPng(slug))
            urls.add(indianBanksLogoSvg(slug))
        }

        // 2. Name-based match when CUSTOM / NPS / APP_WALLET / unrecognized code
        val nameLower = bankName?.trim()?.lowercase(Locale.US).orEmpty()
        val matchedByName = if (nameLower.isNotBlank() && (codeUpper == "CUSTOM" || codeUpper == "NPS" || codeUpper == "APP_WALLET" || codeUpper !in bankCodeSources)) {
            nameKeywordSources.firstOrNull { (kw, _) -> nameLower.contains(kw) }?.second
        } else null

        val primarySource = matchedByName ?: bankCodeSources[codeUpper]
        if (primarySource != null) {
            primarySource.ifscSlug?.let { slug ->
                urls.add(indianBanksSymbolSvg(slug))
                urls.add(indianBanksSymbolPng(slug))
                urls.add(indianBanksLogoSvg(slug))
            }
            primarySource.domains.forEach { domain ->
                urls.add(clearbitLogo(domain))
            }
            primarySource.domains.forEach { domain ->
                urls.add(faviconV2(domain))
            }
            primarySource.ifscSlug?.let { slug ->
                urls.add(indianBanksLogoPng(slug))
            }
            primarySource.domains.forEach { domain ->
                urls.add(googleS2(domain))
            }
        }

        // Also try secondary bankCodeSources if name match came first (e.g., NPS fallback)
        if (matchedByName != null) {
            bankCodeSources[codeUpper]?.domains?.forEach { domain ->
                urls.add(clearbitLogo(domain))
                urls.add(faviconV2(domain))
                urls.add(googleS2(domain))
            }
        }

        return urls.toList()
    }

    fun cryptoCoinLogoUrls(coinId: String, symbol: String): List<String> {
        val idLower = coinId.trim().lowercase(Locale.US)
        val symLower = symbol.trim().lowercase(Locale.US)
        val spec = cryptoSpecs[idLower]
        val urls = LinkedHashSet<String>()

        // 1. Official CoinGecko direct CDN PNG (highest crispness & authentic brand logo)
        spec?.coinGeckoDirectUrl?.let { urls.add(it) }
        // 2. jsDelivr CoinGecko mirror (zero rate limit, fast global CDN)
        if (idLower.isNotBlank()) {
            urls.add("https://cdn.jsdelivr.net/gh/simplr-sh/coin-logos/images/$idLower/large.png")
        }
        // 3. SpotHQ cryptocurrency-icons 128px PNG
        val iconSym = spec?.symbolLower ?: symLower.let { if (it == "pol") "matic" else it }
        if (iconSym.isNotBlank()) {
            urls.add("https://raw.githubusercontent.com/spothq/cryptocurrency-icons/master/128/color/$iconSym.png")
            urls.add("https://assets.coincap.io/assets/icons/${iconSym}@2x.png")
        }
        return urls.toList()
    }

    fun cryptoBrandColor(coinId: String, symbol: String): Color {
        val idLower = coinId.trim().lowercase(Locale.US)
        val hex = cryptoSpecs[idLower]?.brandColorHex ?: when (symbol.uppercase(Locale.US)) {
            "BTC" -> 0xFFF7931A
            "ETH" -> 0xFF627EEA
            "SOL" -> 0xFF9945FF
            "USDT" -> 0xFF26A17B
            "BNB" -> 0xFFF3BA2F
            "XRP" -> 0xFF23292F
            "ADA" -> 0xFF0033AD
            "DOGE" -> 0xFFC2A633
            "TRX" -> 0xFFEF0027
            "POL", "MATIC" -> 0xFF8247E5
            "LTC" -> 0xFF345D9D
            "LINK" -> 0xFF2A5ADA
            "USDC" -> 0xFF2775CA
            else -> 0xFF7C3AED
        }
        return Color(hex)
    }

    fun cryptoWalletLogoUrls(walletName: String): List<String> {
        val lower = walletName.trim().lowercase(Locale.US)
        if (lower.isBlank() || lower.contains("watch")) return emptyList()
        val domains = cryptoWalletDomains.firstOrNull { (kw, _) -> lower.contains(kw) }?.second ?: return emptyList()
        val urls = LinkedHashSet<String>()
        domains.forEach { urls.add(faviconV2(it)) }
        domains.forEach { urls.add(googleS2(it)) }
        return urls.toList()
    }
}

private object BrandSvgImageLoaderHolder {
    @Volatile
    private var loader: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return loader ?: synchronized(this) {
            loader ?: ImageLoader.Builder(context.applicationContext)
                .components {
                    add(SvgDecoder.Factory())
                }
                .crossfade(true)
                .build()
                .also { loader = it }
        }
    }
}

/**
 * Loads an original brand logo (SVG, PNG, or WebP) from a prioritized list of official CDN /
 * domain URLs using Coil + SvgDecoder, automatically advancing past 404s or tiny 16x16 generic
 * placeholder favicons, and gracefully displaying [fallback] while loading or when offline.
 */
@Composable
fun CascadingBrandLogo(
    urls: List<String>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
    fallback: @Composable () -> Unit
) {
    val context = LocalContext.current
    val imageLoader = remember(context) { BrandSvgImageLoaderHolder.get(context) }
    var urlIndex by remember(urls) { mutableIntStateOf(0) }
    val currentUrl = urls.getOrNull(urlIndex)

    if (currentUrl == null) {
        fallback()
        return
    }

    val request = remember(currentUrl, context) {
        ImageRequest.Builder(context)
            .data(currentUrl)
            .addHeader("User-Agent", "Mozilla/5.0 (Android; WealthManager/1.0)")
            .crossfade(true)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }

    SubcomposeAsyncImage(
        model = request,
        imageLoader = imageLoader,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        loading = { fallback() },
        error = { fallback() },
        onError = {
            if (urlIndex < urls.size) {
                urlIndex += 1
            }
        },
        onSuccess = { state ->
            // Reject tiny 16x16 generic globe favicons returned by Google S2 when a domain lacks an icon
            val d = state.result.drawable
            if (d.intrinsicWidth in 1..16 && d.intrinsicHeight in 1..16 && urlIndex < urls.size) {
                urlIndex += 1
            }
        }
    )
}

/**
 * Displays the original official logo for any cryptocurrency (BTC, ETH, SOL, USDT, BNB, XRP,
 * ADA, DOGE, TRX, POL/MATIC, LTC, LINK, USDC, etc.) with a crisp circular badge and bespoke
 * branded fallback when offline.
 */
@Composable
fun CryptoLogoBadge(
    coinId: String,
    symbol: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val brandColor = remember(coinId, symbol) { BrandLogoRegistry.cryptoBrandColor(coinId, symbol) }
    val urls = remember(coinId, symbol) { BrandLogoRegistry.cryptoCoinLogoUrls(coinId, symbol) }
    val innerPadding = (size * 0.10f).coerceAtLeast(2.dp)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.2.dp, brandColor.copy(alpha = 0.45f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        CascadingBrandLogo(
            urls = urls,
            contentDescription = "$symbol logo",
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .clip(CircleShape),
            contentScale = ContentScale.Fit,
            fallback = {
                CryptoFallbackEmblem(
                    symbol = symbol,
                    brandColor = brandColor,
                    size = size
                )
            }
        )
    }
}

@Composable
private fun CryptoFallbackEmblem(
    symbol: String,
    brandColor: Color,
    size: Dp
) {
    val sym = symbol.trim().uppercase(Locale.US)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(brandColor, brandColor.copy(alpha = 0.80f)))),
        contentAlignment = Alignment.Center
    ) {
        when (sym) {
            "ETH" -> {
                Canvas(modifier = Modifier.size(size * 0.56f)) {
                    val w = this.size.width
                    val h = this.size.height
                    val cx = w / 2f
                    val top = Path().apply {
                        moveTo(cx, 0f)
                        lineTo(w * 0.86f, h * 0.52f)
                        lineTo(cx, h * 0.68f)
                        lineTo(w * 0.14f, h * 0.52f)
                        close()
                    }
                    val bottom = Path().apply {
                        moveTo(w * 0.14f, h * 0.60f)
                        lineTo(cx, h * 0.76f)
                        lineTo(w * 0.86f, h * 0.60f)
                        lineTo(cx, h)
                        close()
                    }
                    drawPath(top, Color.White)
                    drawPath(bottom, Color.White.copy(alpha = 0.82f))
                }
            }
            "SOL" -> {
                Canvas(modifier = Modifier.size(size * 0.56f)) {
                    val w = this.size.width
                    val h = this.size.height
                    val stroke = Stroke(width = h * 0.16f, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.14f, h * 0.25f), Offset(w * 0.86f, h * 0.25f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.14f, h * 0.50f), Offset(w * 0.86f, h * 0.50f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(w * 0.14f, h * 0.75f), Offset(w * 0.86f, h * 0.75f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                }
            }
            else -> {
                val glyph = when (sym) {
                    "BTC" -> "₿"
                    "USDT" -> "₮"
                    "DOGE" -> "Ð"
                    "LTC" -> "Ł"
                    "USDC" -> "$"
                    else -> sym.take(3)
                }
                val fontSize = if (glyph.length == 1) (size.value * 0.48f).sp else (size.value * 0.28f).sp
                Text(
                    text = glyph,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = fontSize,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Displays the original official logo for crypto wallets & exchanges (MetaMask, Trust Wallet,
 * Ledger, Binance, CoinDCX, Phantom, Coinbase, WazirX, etc.).
 */
@Composable
fun CryptoWalletLogoBadge(
    walletName: String,
    size: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val urls = remember(walletName) { BrandLogoRegistry.cryptoWalletLogoUrls(walletName) }
    val corner = (size * 0.26f).coerceIn(4.dp, 10.dp)
    val isWatchOnly = walletName.contains("watch", ignoreCase = true)

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(corner))
            .background(if (urls.isNotEmpty()) Color.White else MaterialTheme.colorScheme.secondaryContainer)
            .border(0.8.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(corner)),
        contentAlignment = Alignment.Center
    ) {
        CascadingBrandLogo(
            urls = urls,
            contentDescription = "$walletName logo",
            modifier = Modifier
                .fillMaxSize()
                .padding((size * 0.12f).coerceAtLeast(1.5.dp))
                .clip(RoundedCornerShape(corner)),
            contentScale = ContentScale.Fit,
            fallback = {
                Icon(
                    imageVector = if (isWatchOnly) Icons.Rounded.Visibility else Icons.Rounded.AccountBalanceWallet,
                    contentDescription = "$walletName icon",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(size * 0.66f)
                )
            }
        )
    }
}
