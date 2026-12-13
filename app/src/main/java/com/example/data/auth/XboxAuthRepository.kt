package com.example.data.auth

import android.net.Uri
import android.util.Log
import com.example.data.model.DeviceCodeSession
import com.example.data.model.XboxAuthTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

private const val TAG = "XboxAuthRepository"

class XboxAuthException(message: String, cause: Throwable? = null) : Exception(message, cause)

class XboxAuthRepository(
    private val httpClient: OkHttpClient,
    private val tokenStore: SecureTokenStore
) {
    companion object {
        const val LIVE_AUTHORIZE_URL = "https://login.live.com/oauth20_authorize.srf"
        const val LIVE_REDIRECT_URI = "https://login.live.com/oauth20_desktop.srf"
        const val LIVE_TOKEN_URL = "https://login.live.com/oauth20_token.srf"
        const val MSA_DEVICE_CODE_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
        const val MSA_V2_TOKEN_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
        const val XBL_USER_AUTH_URL = "https://user.auth.xboxlive.com/user/authenticate"
        const val XSTS_AUTH_URL = "https://xsts.auth.xboxlive.com/xsts/authorize"
        const val XHOME_LOGIN_URL = "https://xhome.gssv-play-prod.xboxlive.com/v2/login/user"
        const val XCLOUD_LOGIN_URL = "https://xgpuweb.gssv-play-prod.xboxlive.com/v2/login/user"

        const val SCOPE_XBOX_LIVE = "Xboxlive.signin Xboxlive.offline_access"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    fun getActiveClientId(): String {
        val custom = tokenStore.getCustomClientId()
        return if (custom.isNotBlank()) custom else XboxAuthTokens.DEFAULT_XBOX_CLIENT_ID
    }

    fun saveCustomClientId(clientId: String) {
        tokenStore.saveCustomClientId(clientId)
    }

    fun buildAuthorizeUrl(clientId: String = getActiveClientId()): String {
        return Uri.parse(LIVE_AUTHORIZE_URL).buildUpon()
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("approval_prompt", "auto")
            .appendQueryParameter("scope", SCOPE_XBOX_LIVE)
            .appendQueryParameter("redirect_uri", LIVE_REDIRECT_URI)
            .build()
            .toString()
    }

    fun getSavedTokens(): XboxAuthTokens? = tokenStore.loadTokens()

    fun signOut() {
        tokenStore.clear()
    }

    suspend fun requestDeviceCode(clientId: String = getActiveClientId()): DeviceCodeSession =
        withContext(Dispatchers.IO) {
            val body = FormBody.Builder()
                .add("client_id", clientId)
                .add("scope", SCOPE_XBOX_LIVE)
                .build()

            val request = Request.Builder()
                .url(MSA_DEVICE_CODE_URL)
                .post(body)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val jsonErr = runCatching { JSONObject(raw) }.getOrNull()
                    val desc = jsonErr?.optString("error_description")
                        ?: "Microsoft device code request failed (HTTP ${response.code})."
                    throw XboxAuthException(desc)
                }
                val json = JSONObject(raw)
                DeviceCodeSession(
                    userCode = json.getString("user_code"),
                    deviceCode = json.getString("device_code"),
                    verificationUri = json.optString("verification_uri", "https://microsoft.com/link"),
                    expiresInSeconds = json.optInt("expires_in", 900),
                    intervalSeconds = json.optInt("interval", 5).coerceAtLeast(3),
                    message = json.optString(
                        "message",
                        "Sign in with your Microsoft account using the code above."
                    )
                )
            }
        }

    suspend fun pollDeviceCodeAndAuthenticate(
        session: DeviceCodeSession,
        clientId: String = getActiveClientId()
    ): XboxAuthTokens = withContext(Dispatchers.IO) {
        val deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(session.expiresInSeconds.toLong())
        var intervalMs = TimeUnit.SECONDS.toMillis(session.intervalSeconds.toLong())

        while (System.currentTimeMillis() < deadline) {
            val form = FormBody.Builder()
                .add("grant_type", "urn:ietf:params:oauth:grant-type:device_code")
                .add("client_id", clientId)
                .add("device_code", session.deviceCode)
                .build()

            val request = Request.Builder()
                .url(MSA_V2_TOKEN_URL)
                .post(form)
                .build()

            var shouldContinue = false
            var tokensResult: Pair<String, String>? = null

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(raw) }.getOrNull()
                if (response.isSuccessful && json != null) {
                    val accessToken = json.getString("access_token")
                    val refreshToken = json.optString("refresh_token", "")
                    tokensResult = accessToken to refreshToken
                } else {
                    val err = json?.optString("error").orEmpty()
                    when (err) {
                        "authorization_pending" -> shouldContinue = true
                        "slow_down" -> {
                            intervalMs += 3000L
                            shouldContinue = true
                        }
                        "expired_token" -> throw XboxAuthException("Device code expired. Please generate a new code.")
                        "access_denied" -> throw XboxAuthException("Microsoft sign-in was cancelled.")
                        else -> {
                            val desc = json?.optString("error_description")
                                ?: "Microsoft token polling failed (HTTP ${response.code})."
                            throw XboxAuthException(desc)
                        }
                    }
                }
            }

            if (tokensResult != null) {
                val (accessToken, refreshToken) = tokensResult!!
                return@withContext completeXboxLiveAuthPipeline(
                    msaAccessToken = accessToken,
                    msaRefreshToken = refreshToken,
                    clientId = clientId,
                    preferRpsPrefixT = true
                )
            }

            if (shouldContinue) {
                delay(intervalMs)
            }
        }
        throw XboxAuthException("Device code login timed out. Please try again.")
    }

    suspend fun exchangeAuthCodeAndAuthenticate(
        authCode: String,
        clientId: String = getActiveClientId()
    ): XboxAuthTokens = withContext(Dispatchers.IO) {
        val form = FormBody.Builder()
            .add("client_id", clientId)
            .add("code", authCode)
            .add("grant_type", "authorization_code")
            .add("redirect_uri", LIVE_REDIRECT_URI)
            .add("scope", SCOPE_XBOX_LIVE)
            .build()

        val request = Request.Builder()
            .url(LIVE_TOKEN_URL)
            .post(form)
            .build()

        val (accessToken, refreshToken) = httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrNull()
            if (!response.isSuccessful || json == null) {
                val errMsg = json?.optString("error_description")
                    ?: json?.optString("error")
                    ?: "Microsoft OAuth token exchange failed (HTTP ${response.code})."
                throw XboxAuthException(errMsg)
            }
            json.getString("access_token") to json.optString("refresh_token", "")
        }

        completeXboxLiveAuthPipeline(
            msaAccessToken = accessToken,
            msaRefreshToken = refreshToken,
            clientId = clientId,
            preferRpsPrefixT = false
        )
    }

    suspend fun refreshTokensIfNeeded(force: Boolean = false): XboxAuthTokens =
        withContext(Dispatchers.IO) {
            val current = tokenStore.loadTokens()
                ?: throw XboxAuthException("Not signed in to Microsoft account.")

            val now = System.currentTimeMillis()
            if (!force && current.xstsExpiresAtMs > now + 120_000L && current.xstsXboxLiveToken.isNotBlank()) {
                return@withContext current
            }

            if (current.msaRefreshToken.isBlank()) {
                throw XboxAuthException("Session expired. Please sign in again.")
            }

            val form = FormBody.Builder()
                .add("client_id", current.clientId)
                .add("refresh_token", current.msaRefreshToken)
                .add("grant_type", "refresh_token")
                .add("scope", SCOPE_XBOX_LIVE)
                .build()

            // Try Live endpoint first, fallback to MSA v2 endpoint
            val tokenResponse = runCatching {
                executeRefreshRequest(LIVE_TOKEN_URL, form)
            }.getOrElse {
                executeRefreshRequest(MSA_V2_TOKEN_URL, form)
            }

            completeXboxLiveAuthPipeline(
                msaAccessToken = tokenResponse.first,
                msaRefreshToken = tokenResponse.second.ifBlank { current.msaRefreshToken },
                clientId = current.clientId,
                preferRpsPrefixT = false
            )
        }

    private fun executeRefreshRequest(url: String, form: FormBody): Pair<String, String> {
        val request = Request.Builder().url(url).post(form).build()
        return httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw) }.getOrNull()
            if (!response.isSuccessful || json == null) {
                val msg = json?.optString("error_description")
                    ?: "Token refresh failed (HTTP ${response.code})."
                throw XboxAuthException(msg)
            }
            json.getString("access_token") to json.optString("refresh_token", "")
        }
    }

    private fun completeXboxLiveAuthPipeline(
        msaAccessToken: String,
        msaRefreshToken: String,
        clientId: String,
        preferRpsPrefixT: Boolean
    ): XboxAuthTokens {
        // 1. Exchange Microsoft Access Token for Xbox Live User Token
        val primaryTicket = if (preferRpsPrefixT) "t=$msaAccessToken" else "d=$msaAccessToken"
        val fallbackTicket = if (preferRpsPrefixT) "d=$msaAccessToken" else "t=$msaAccessToken"

        val xblResult = runCatching {
            requestXblUserToken(primaryTicket)
        }.getOrElse {
            requestXblUserToken(fallbackTicket)
        }

        // 2. Obtain XSTS token for core Xbox Live services (Profile, TitleHub, Consoles)
        val xstsCore = requestXstsToken(xblResult.token, "http://xboxlive.com")

        // 3. Obtain XSTS token for Xbox Game Streaming Service (xHome & xCloud)
        val xstsGssv = runCatching {
            requestXstsToken(xblResult.token, "http://gssv.xboxlive.com/")
        }.getOrNull()

        // 4. Exchange GSSV XSTS token for xHome (Console Remote Play) & xCloud (Game Pass Ultimate) tokens
        var xhomeGsToken = ""
        var xhomeBaseUrl = "https://xhome.gssv-play-prod.xboxlive.com"
        var xcloudGsToken = ""
        var xcloudBaseUrl = "https://xgpuweb.gssv-play-prod.xboxlive.com"
        var market = Locale.getDefault().country.ifBlank { "US" }

        if (xstsGssv != null) {
            loginGssv(XHOME_LOGIN_URL, xstsGssv.token, "xhome")?.let { login ->
                xhomeGsToken = login.gsToken
                if (login.defaultBaseUri.isNotBlank()) xhomeBaseUrl = login.defaultBaseUri
                if (login.market.isNotBlank()) market = login.market
            }
            loginGssv(XCLOUD_LOGIN_URL, xstsGssv.token, "xgpuweb")?.let { login ->
                xcloudGsToken = login.gsToken
                if (login.defaultBaseUri.isNotBlank()) xcloudBaseUrl = login.defaultBaseUri
                if (login.market.isNotBlank()) market = login.market
            }
        }

        val tokens = XboxAuthTokens(
            msaAccessToken = msaAccessToken,
            msaRefreshToken = msaRefreshToken,
            xblUserToken = xblResult.token,
            userHash = xstsCore.uhs,
            xuid = xstsCore.xuid,
            xstsXboxLiveToken = xstsCore.token,
            xstsGssvToken = xstsGssv?.token.orEmpty(),
            xstsExpiresAtMs = xstsCore.expiresAtMs,
            xhomeGsToken = xhomeGsToken,
            xhomeBaseUrl = xhomeBaseUrl,
            xcloudGsToken = xcloudGsToken,
            xcloudBaseUrl = xcloudBaseUrl,
            market = market,
            clientId = clientId
        )
        tokenStore.saveTokens(tokens)
        return tokens
    }

    private data class XblUserResult(val token: String, val uhs: String)
    private data class XstsResult(
        val token: String,
        val uhs: String,
        val xuid: String,
        val expiresAtMs: Long
    )
    private data class GssvLoginResult(
        val gsToken: String,
        val defaultBaseUri: String,
        val market: String
    )

    private fun requestXblUserToken(rpsTicket: String): XblUserResult {
        val payload = JSONObject().apply {
            put("Properties", JSONObject().apply {
                put("AuthMethod", "RPS")
                put("SiteName", "user.auth.xboxlive.com")
                put("RpsTicket", rpsTicket)
            })
            put("RelyingParty", "http://auth.xboxlive.com")
            put("TokenType", "JWT")
        }

        val request = Request.Builder()
            .url(XBL_USER_AUTH_URL)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("x-xbl-contract-version", "1")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw XboxAuthException("Xbox Live user auth failed (HTTP ${response.code}).")
            }
            val json = JSONObject(raw)
            val token = json.getString("Token")
            val uhs = json.getJSONObject("DisplayClaims")
                .getJSONArray("xui")
                .getJSONObject(0)
                .getString("uhs")
            XblUserResult(token, uhs)
        }
    }

    private fun requestXstsToken(xblUserToken: String, relyingParty: String): XstsResult {
        val payload = JSONObject().apply {
            put("Properties", JSONObject().apply {
                put("SandboxId", "RETAIL")
                put("UserTokens", JSONArray().apply { put(xblUserToken) })
            })
            put("RelyingParty", relyingParty)
            put("TokenType", "JWT")
        }

        val request = Request.Builder()
            .url(XSTS_AUTH_URL)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("x-xbl-contract-version", "1")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        return httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errJson = runCatching { JSONObject(raw) }.getOrNull()
                val xErr = errJson?.optLong("XErr", 0L) ?: 0L
                val friendly = when (xErr) {
                    2148916233L -> "This Microsoft account does not have an Xbox profile. Create one at xbox.com first."
                    2148916235L -> "Xbox Live is not available in your account's country or region."
                    2148916236L, 2148916237L -> "Adult verification is required on xbox.com for this account."
                    2148916238L -> "Child account detected. Add this account to a Microsoft Family group on xbox.com."
                    else -> "Xbox XSTS authorization failed (HTTP ${response.code})."
                }
                throw XboxAuthException(friendly)
            }
            val json = JSONObject(raw)
            val token = json.getString("Token")
            val notAfter = json.optString("NotAfter", "")
            val xui = json.getJSONObject("DisplayClaims")
                .getJSONArray("xui")
                .getJSONObject(0)
            val uhs = xui.getString("uhs")
            val xuid = xui.optString("xid", "")
            XstsResult(
                token = token,
                uhs = uhs,
                xuid = xuid,
                expiresAtMs = parseIsoTimestampMs(notAfter)
            )
        }
    }

    private fun loginGssv(url: String, xstsGssvToken: String, offeringId: String): GssvLoginResult? {
        return try {
            val payload = JSONObject().apply {
                put("token", xstsGssvToken)
                put("offeringId", offeringId)
            }
            val request = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()

            httpClient.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.w(TAG, "GSSV login for $offeringId returned HTTP ${response.code}")
                    return null
                }
                val json = JSONObject(raw)
                val gsToken = json.optString("gsToken", "")
                if (gsToken.isBlank()) return null

                val market = json.optString("market", "")
                var baseUri = ""
                val regions = json.optJSONArray("regions")
                if (regions != null) {
                    for (i in 0 until regions.length()) {
                        val reg = regions.getJSONObject(i)
                        if (reg.optBoolean("isDefault", false) || baseUri.isBlank()) {
                            baseUri = reg.optString("baseUri", "")
                        }
                    }
                }
                GssvLoginResult(gsToken = gsToken, defaultBaseUri = baseUri, market = market)
            }
        } catch (e: IOException) {
            Log.e(TAG, "Network error during GSSV $offeringId login", e)
            null
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during GSSV $offeringId login", e)
            null
        }
    }

    private fun parseIsoTimestampMs(iso: String): Long {
        if (iso.isBlank()) return System.currentTimeMillis() + TimeUnit.HOURS.toMillis(12)
        val clean = iso.replace(Regex("\\.\\d+Z$"), "Z")
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fmt.parse(clean)?.time ?: (System.currentTimeMillis() + TimeUnit.HOURS.toMillis(12))
        }.getOrDefault(System.currentTimeMillis() + TimeUnit.HOURS.toMillis(12))
    }
}
