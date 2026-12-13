package com.example.data.xbox

import android.util.Log
import com.example.data.auth.XboxAuthRepository
import com.example.data.model.ConsolePowerState
import com.example.data.model.GamePassSubscriptionStatus
import com.example.data.model.GameSource
import com.example.data.model.SubscriptionTier
import com.example.data.model.XboxAuthTokens
import com.example.data.model.XboxConsole
import com.example.data.model.XboxGame
import com.example.data.model.XboxUserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private const val TAG = "XboxCatalogRepo"

class XboxCatalogAndLibraryRepository(
    private val httpClient: OkHttpClient,
    private val authRepository: XboxAuthRepository
) {
    companion object {
        private const val PROFILE_URL =
            "https://profile.xboxlive.com/users/me/profile/settings?settings=Gamertag,Gamerscore,GameDisplayName,GameDisplayPicRaw,AccountTier,TenureLevel"
        private const val SIGL_ALL_CONSOLE_GAMEPASS = "f6f1f99f-9b49-4ccd-b3bf-4d9767a77f5e"
        private const val SIGL_CLOUD_GAMEPASS = "29a81209-df6f-41fd-a528-2ae6b91f719c"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    suspend fun fetchUserProfile(tokens: XboxAuthTokens): XboxUserProfile =
        withContext(Dispatchers.IO) {
            val activeTokens = authRepository.refreshTokensIfNeeded()
            val request = Request.Builder()
                .url(PROFILE_URL)
                .header("Authorization", "XBL3.0 x=${activeTokens.userHash};${activeTokens.xstsXboxLiveToken}")
                .header("x-xbl-contract-version", "2")
                .header("Accept", "application/json")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Failed to load Xbox profile (HTTP ${response.code}).")
                }
                val json = JSONObject(raw)
                val userObj = json.getJSONArray("profileUsers").getJSONObject(0)
                val xuid = userObj.optString("id", activeTokens.xuid)
                val settingsMap = mutableMapOf<String, String>()
                val settingsArr = userObj.getJSONArray("settings")
                for (i in 0 until settingsArr.length()) {
                    val item = settingsArr.getJSONObject(i)
                    settingsMap[item.getString("id")] = item.optString("value", "")
                }

                val accountTier = settingsMap["AccountTier"].orEmpty()
                val hasCloud = activeTokens.xcloudGsToken.isNotBlank()
                val hasHome = activeTokens.xhomeGsToken.isNotBlank()

                val subscription = when {
                    hasCloud -> GamePassSubscriptionStatus(
                        tier = SubscriptionTier.GAME_PASS_ULTIMATE,
                        label = "Game Pass Ultimate",
                        cloudStreamingEnabled = true,
                        remotePlayEnabled = hasHome,
                        entitlementDetails = "Cloud Gaming (xgpuweb) & Console Remote Play active"
                    )
                    accountTier.equals("Gold", ignoreCase = true) -> GamePassSubscriptionStatus(
                        tier = SubscriptionTier.GAME_PASS_CORE,
                        label = "Game Pass Core / Live Gold",
                        cloudStreamingEnabled = false,
                        remotePlayEnabled = hasHome,
                        entitlementDetails = "Console Remote Play ready • Upgrade to Ultimate for Cloud"
                    )
                    else -> GamePassSubscriptionStatus(
                        tier = SubscriptionTier.FREE,
                        label = "Xbox Network (Free)",
                        cloudStreamingEnabled = false,
                        remotePlayEnabled = hasHome,
                        entitlementDetails = "Console Remote Play ready for owned games"
                    )
                }

                XboxUserProfile(
                    xuid = xuid,
                    gamertag = settingsMap["Gamertag"].orEmpty().ifBlank { "Xbox Player" },
                    displayName = settingsMap["GameDisplayName"].orEmpty()
                        .ifBlank { settingsMap["Gamertag"].orEmpty() },
                    gamerscore = settingsMap["Gamerscore"].orEmpty().ifBlank { "0" },
                    avatarUrl = normalizeHttps(settingsMap["GameDisplayPicRaw"].orEmpty()),
                    accountTier = accountTier.ifBlank { "Standard" },
                    tenureLevel = settingsMap["TenureLevel"].orEmpty().ifBlank { "0" },
                    subscription = subscription
                )
            }
        }

    suspend fun fetchUserTitleHistory(tokens: XboxAuthTokens): List<XboxGame> =
        withContext(Dispatchers.IO) {
            val activeTokens = authRepository.refreshTokensIfNeeded()
            val xuid = activeTokens.xuid
            if (xuid.isBlank()) return@withContext emptyList()

            val url =
                "https://titlehub.xboxlive.com/users/xuid($xuid)/titles/titlehistory/decoration/scid,image,detail,achievement"
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "XBL3.0 x=${activeTokens.userHash};${activeTokens.xstsXboxLiveToken}")
                .header("x-xbl-contract-version", "2")
                .header("Accept", "application/json")
                .header("Accept-Language", "en-US")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IllegalStateException("Failed to fetch Xbox library (HTTP ${response.code}).")
                }
                val json = JSONObject(raw)
                val titles = json.optJSONArray("titles") ?: JSONArray()
                val games = mutableListOf<XboxGame>()
                for (i in 0 until titles.length()) {
                    val t = titles.getJSONObject(i)
                    val type = t.optString("type", "Game")
                    if (!type.equals("Game", ignoreCase = true)) continue

                    val detail = t.optJSONObject("detail")
                    val achievement = t.optJSONObject("achievement")
                    val history = t.optJSONObject("titleHistory")
                    val images = t.optJSONArray("images")

                    var boxArt = normalizeHttps(t.optString("displayImage", ""))
                    var heroArt = boxArt
                    if (images != null) {
                        for (j in 0 until images.length()) {
                            val img = images.getJSONObject(j)
                            val imgType = img.optString("type", "")
                            val imgUrl = normalizeHttps(img.optString("url", ""))
                            if (imgUrl.isNotBlank()) {
                                if (imgType.equals("SuperHeroArt", true) ||
                                    imgType.equals("BrandedKeyArt", true)
                                ) {
                                    heroArt = imgUrl
                                } else if (imgType.equals("BoxArt", true) && boxArt.isBlank()) {
                                    boxArt = imgUrl
                                }
                            }
                        }
                    }

                    val genres = mutableListOf<String>()
                    detail?.optJSONArray("genres")?.let { gArr ->
                        for (k in 0 until gArr.length()) {
                            genres.add(gArr.optString(k))
                        }
                    }

                    games.add(
                        XboxGame(
                            productId = detail?.optString("productId", "").orEmpty()
                                .ifBlank { t.optString("titleId", "") },
                            titleId = t.optString("titleId", ""),
                            title = t.optString("name", "Untitled"),
                            publisher = detail?.optString("publisherName", "").orEmpty(),
                            description = detail?.optString("shortDescription", "").orEmpty()
                                .ifBlank { detail?.optString("description", "").orEmpty() },
                            boxArtUrl = boxArt,
                            heroArtUrl = heroArt,
                            categories = genres.filter { it.isNotBlank() },
                            isGamePass = t.optBoolean("isStreamable", false) ||
                                detail?.optBoolean("hasEntitlement", false) == true,
                            isCloudPlayable = t.optBoolean("isStreamable", false),
                            lastPlayedIso = history?.optString("lastTimePlayed", "").orEmpty(),
                            currentAchievements = achievement?.optInt("currentAchievements", 0) ?: 0,
                            totalAchievements = achievement?.optInt("totalAchievements", 0) ?: 0,
                            currentGamerscore = achievement?.optInt("currentGamerscore", 0) ?: 0,
                            totalGamerscore = achievement?.optInt("totalGamerscore", 0) ?: 0,
                            source = GameSource.OWNED_RECENT
                        )
                    )
                }
                games
            }
        }

    suspend fun fetchRegisteredConsoles(tokens: XboxAuthTokens): List<XboxConsole> =
        withContext(Dispatchers.IO) {
            val activeTokens = authRepository.refreshTokensIfNeeded()
            val consoles = linkedMapOf<String, XboxConsole>()

            // 1. Primary xHome servers endpoint (gives exact Remote Play serverId)
            if (activeTokens.xhomeGsToken.isNotBlank()) {
                val xhomeUrl = "${activeTokens.xhomeBaseUrl.trimEnd('/')}/v6/servers/home"
                val xhomeReq = Request.Builder()
                    .url(xhomeUrl)
                    .header("Authorization", "Bearer ${activeTokens.xhomeGsToken}")
                    .header("Accept", "application/json")
                    .get()
                    .build()

                runCatching {
                    httpClient.newCall(xhomeReq).execute().use { response ->
                        val raw = response.body?.string().orEmpty()
                        if (response.isSuccessful) {
                            val json = JSONObject(raw)
                            val results = json.optJSONArray("results") ?: JSONArray()
                            for (i in 0 until results.length()) {
                                val item = results.getJSONObject(i)
                                val serverId = item.getString("serverId")
                                consoles[serverId] = XboxConsole(
                                    serverId = serverId,
                                    deviceName = item.optString("deviceName", "Xbox Console"),
                                    consoleType = item.optString("consoleType", "XboxSeriesX"),
                                    powerState = parsePowerState(item.optString("powerState", "")),
                                    outOfHomeWarning = item.optBoolean("outOfHomeWarning", false),
                                    wirelessWarning = item.optBoolean("wirelessWarning", false)
                                )
                            }
                        }
                    }
                }.onFailure {
                    Log.w(TAG, "xHome servers lookup failed", it)
                }
            }

            // 2. Supplement from XCCS devices list if available
            val xccsReq = Request.Builder()
                .url("https://xccs.xboxlive.com/lists/devices")
                .header(
                    "Authorization",
                    "XBL3.0 x=${activeTokens.userHash};${activeTokens.xstsXboxLiveToken}"
                )
                .header("x-xbl-contract-version", "4")
                .header("Accept", "application/json")
                .get()
                .build()

            runCatching {
                httpClient.newCall(xccsReq).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        val json = JSONObject(raw)
                        val result = json.optJSONArray("result") ?: JSONArray()
                        for (i in 0 until result.length()) {
                            val dev = result.getJSONObject(i)
                            val id = dev.optString("id", "")
                            if (id.isNotBlank() && !consoles.containsKey(id)) {
                                consoles[id] = XboxConsole(
                                    serverId = id,
                                    deviceName = dev.optString("name", "Xbox Console"),
                                    consoleType = dev.optString("consoleType", "Xbox"),
                                    powerState = parsePowerState(dev.optString("powerState", "")),
                                    locale = dev.optString("locale", "en-US")
                                )
                            }
                        }
                    }
                }
            }.onFailure {
                Log.w(TAG, "XCCS devices lookup failed", it)
            }

            consoles.values.toList()
        }

    suspend fun wakeUpConsole(console: XboxConsole): Boolean = withContext(Dispatchers.IO) {
        val activeTokens = authRepository.refreshTokensIfNeeded()
        val payload = JSONObject().apply {
            put("destination", "Xbox")
            put("type", "Power")
            put("command", "WakeUp")
            put("sessionId", UUID.randomUUID().toString())
            put("sourceId", "com.microsoft.xboxone.smartglass")
            put("operands", JSONArray())
            put("linkedXboxId", console.serverId)
        }
        val req = Request.Builder()
            .url("https://xccs.xboxlive.com/commands")
            .header(
                "Authorization",
                "XBL3.0 x=${activeTokens.userHash};${activeTokens.xstsXboxLiveToken}"
            )
            .header("x-xbl-contract-version", "4")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(req).execute().use { response ->
            response.isSuccessful
        }
    }

    suspend fun fetchConsoleInstalledGames(consoleId: String): List<XboxGame> =
        withContext(Dispatchers.IO) {
            val activeTokens = authRepository.refreshTokensIfNeeded()
            val req = Request.Builder()
                .url("https://xccs.xboxlive.com/lists/installedApps?deviceId=$consoleId")
                .header(
                    "Authorization",
                    "XBL3.0 x=${activeTokens.userHash};${activeTokens.xstsXboxLiveToken}"
                )
                .header("x-xbl-contract-version", "4")
                .header("Accept", "application/json")
                .get()
                .build()

            val productIds = mutableListOf<String>()
            httpClient.newCall(req).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) return@withContext emptyList()
                val json = JSONObject(raw)
                val apps = json.optJSONArray("result") ?: JSONArray()
                for (i in 0 until apps.length()) {
                    val app = apps.getJSONObject(i)
                    if (!app.optBoolean("isGame", true)) continue
                    val oneStoreId = app.optString("oneStoreProductId", "")
                    if (oneStoreId.isNotBlank()) productIds.add(oneStoreId)
                }
            }

            if (productIds.isEmpty()) return@withContext emptyList()
            hydrateProductsFromDisplayCatalog(
                productIds = productIds.take(40),
                market = activeTokens.market,
                cloudIds = emptySet(),
                source = GameSource.CONSOLE_INSTALLED
            )
        }

    suspend fun fetchLiveGamePassCatalog(market: String = "US"): List<XboxGame> =
        withContext(Dispatchers.IO) {
            val cleanMarket = market.ifBlank { "US" }.uppercase()
            val allConsoleIds = fetchSiglProductIds(SIGL_ALL_CONSOLE_GAMEPASS, cleanMarket)
            val cloudIds = fetchSiglProductIds(SIGL_CLOUD_GAMEPASS, cleanMarket).toSet()

            val orderedIds = (cloudIds + allConsoleIds).distinct().take(60)
            if (orderedIds.isEmpty()) {
                throw IllegalStateException("Game Pass catalog returned no products for market $cleanMarket.")
            }

            hydrateProductsFromDisplayCatalog(
                productIds = orderedIds,
                market = cleanMarket,
                cloudIds = cloudIds,
                source = GameSource.GAME_PASS_CATALOG
            )
        }

    private fun fetchSiglProductIds(siglId: String, market: String): List<String> {
        val url = "https://catalog.gamepass.com/sigls/v2?id=$siglId&language=en-us&market=$market"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        return httpClient.newCall(req).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) return emptyList()
            val arr = JSONArray(raw)
            val ids = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val id = obj.optString("id", "")
                if (id.isNotBlank() && !id.equals("siglId", ignoreCase = true)) {
                    ids.add(id)
                }
            }
            ids
        }
    }

    private suspend fun hydrateProductsFromDisplayCatalog(
        productIds: List<String>,
        market: String,
        cloudIds: Set<String>,
        source: GameSource
    ): List<XboxGame> = coroutineScope {
        val chunks = productIds.chunked(20)
        val deferreds = chunks.map { batch ->
            async(Dispatchers.IO) {
                val bigIds = batch.joinToString(",")
                val url =
                    "https://displaycatalog.mp.microsoft.com/v7.0/products?bigIds=$bigIds&market=$market&languages=en-us"
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("MS-CV", UUID.randomUUID().toString().take(16))
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { response ->
                    val raw = response.body?.string().orEmpty()
                    if (!response.isSuccessful) return@use emptyList<XboxGame>()
                    parseDisplayCatalogProducts(JSONObject(raw), cloudIds, source)
                }
            }
        }
        deferreds.awaitAll().flatten()
    }

    private fun parseDisplayCatalogProducts(
        json: JSONObject,
        cloudIds: Set<String>,
        source: GameSource
    ): List<XboxGame> {
        val products = json.optJSONArray("Products") ?: return emptyList()
        val list = mutableListOf<XboxGame>()
        for (i in 0 until products.length()) {
            val prod = products.getJSONObject(i)
            val productId = prod.optString("ProductId", "")
            val localizedArr = prod.optJSONArray("LocalizedProperties") ?: continue
            if (localizedArr.length() == 0) continue
            val loc = localizedArr.getJSONObject(0)

            val title = loc.optString("ProductTitle", "")
            if (title.isBlank()) continue
            val publisher = loc.optString("PublisherName", "")
            val shortDesc = loc.optString("ShortDescription", "")
                .ifBlank { loc.optString("ProductDescription", "") }

            val images = loc.optJSONArray("Images")
            var boxArt = ""
            var poster = ""
            var hero = ""
            if (images != null) {
                for (j in 0 until images.length()) {
                    val img = images.getJSONObject(j)
                    val purpose = img.optString("ImagePurpose", "")
                    val uri = normalizeHttps(img.optString("Uri", ""))
                    if (uri.isBlank()) continue
                    when {
                        purpose.equals("BoxArt", true) -> boxArt = uri
                        purpose.equals("Poster", true) -> poster = uri
                        purpose.equals("SuperHeroArt", true) ||
                            purpose.equals("TitledHeroArt", true) -> hero = uri
                    }
                }
            }

            val properties = prod.optJSONObject("Properties")
            val categories = mutableListOf<String>()
            properties?.optString("Category", "")?.takeIf { it.isNotBlank() }?.let {
                categories.add(it)
            }
            properties?.optJSONArray("Categories")?.let { catArr ->
                for (c in 0 until catArr.length()) {
                    val cat = catArr.optString(c)
                    if (cat.isNotBlank() && cat !in categories) categories.add(cat)
                }
            }

            val bestBox = poster.ifBlank { boxArt }.ifBlank { hero }
            val bestHero = hero.ifBlank { boxArt }.ifBlank { poster }

            list.add(
                XboxGame(
                    productId = productId,
                    title = title,
                    publisher = publisher,
                    description = shortDesc,
                    boxArtUrl = bestBox,
                    heroArtUrl = bestHero,
                    categories = categories,
                    isGamePass = source == GameSource.GAME_PASS_CATALOG,
                    isCloudPlayable = cloudIds.contains(productId),
                    isConsoleInstalled = source == GameSource.CONSOLE_INSTALLED,
                    source = source
                )
            )
        }
        return list
    }

    private fun parsePowerState(raw: String): ConsolePowerState {
        return when (raw.lowercase()) {
            "on" -> ConsolePowerState.ON
            "connectedstandby", "standby" -> ConsolePowerState.CONNECTED_STANDBY
            "off" -> ConsolePowerState.OFF
            else -> ConsolePowerState.UNKNOWN
        }
    }

    private fun normalizeHttps(url: String): String {
        if (url.isBlank()) return ""
        return when {
            url.startsWith("//") -> "https:$url"
            url.startsWith("http://") -> url.replaceFirst("http://", "https://")
            else -> url
        }
    }
}
