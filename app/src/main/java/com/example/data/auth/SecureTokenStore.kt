package com.example.data.auth

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.data.model.XboxAuthTokens

private const val TAG = "SecureTokenStore"
private const val PREFS_NAME = "xlink_secure_tokens"

class SecureTokenStore(private val context: Context) {

    private val prefs: SharedPreferences by lazy { createEncryptedPrefs() }

    private fun createEncryptedPrefs(): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Exception) {
            Log.e(TAG, "EncryptedSharedPreferences init failed, resetting keystore prefs", e)
            context.deleteSharedPreferences(PREFS_NAME)
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }

    fun saveTokens(tokens: XboxAuthTokens) {
        prefs.edit()
            .putString("msa_access_token", tokens.msaAccessToken)
            .putString("msa_refresh_token", tokens.msaRefreshToken)
            .putString("xbl_user_token", tokens.xblUserToken)
            .putString("user_hash", tokens.userHash)
            .putString("xuid", tokens.xuid)
            .putString("xsts_xbl_token", tokens.xstsXboxLiveToken)
            .putString("xsts_gssv_token", tokens.xstsGssvToken)
            .putLong("xsts_expires_at", tokens.xstsExpiresAtMs)
            .putString("xhome_gs_token", tokens.xhomeGsToken)
            .putString("xhome_base_url", tokens.xhomeBaseUrl)
            .putString("xcloud_gs_token", tokens.xcloudGsToken)
            .putString("xcloud_base_url", tokens.xcloudBaseUrl)
            .putString("market", tokens.market)
            .putString("client_id", tokens.clientId)
            .apply()
    }

    fun loadTokens(): XboxAuthTokens? {
        val xstsXbl = prefs.getString("xsts_xbl_token", null) ?: return null
        val uhs = prefs.getString("user_hash", null) ?: return null
        return XboxAuthTokens(
            msaAccessToken = prefs.getString("msa_access_token", "") ?: "",
            msaRefreshToken = prefs.getString("msa_refresh_token", "") ?: "",
            xblUserToken = prefs.getString("xbl_user_token", "") ?: "",
            userHash = uhs,
            xuid = prefs.getString("xuid", "") ?: "",
            xstsXboxLiveToken = xstsXbl,
            xstsGssvToken = prefs.getString("xsts_gssv_token", "") ?: "",
            xstsExpiresAtMs = prefs.getLong("xsts_expires_at", 0L),
            xhomeGsToken = prefs.getString("xhome_gs_token", "") ?: "",
            xhomeBaseUrl = prefs.getString(
                "xhome_base_url",
                "https://xhome.gssv-play-prod.xboxlive.com"
            ) ?: "https://xhome.gssv-play-prod.xboxlive.com",
            xcloudGsToken = prefs.getString("xcloud_gs_token", "") ?: "",
            xcloudBaseUrl = prefs.getString(
                "xcloud_base_url",
                "https://xgpuweb.gssv-play-prod.xboxlive.com"
            ) ?: "https://xgpuweb.gssv-play-prod.xboxlive.com",
            market = prefs.getString("market", "US") ?: "US",
            clientId = prefs.getString("client_id", XboxAuthTokens.DEFAULT_XBOX_CLIENT_ID)
                ?: XboxAuthTokens.DEFAULT_XBOX_CLIENT_ID
        )
    }

    fun saveCustomClientId(clientId: String) {
        prefs.edit().putString("custom_client_id", clientId.trim()).apply()
    }

    fun getCustomClientId(): String {
        return prefs.getString("custom_client_id", "") ?: ""
    }

    fun clear() {
        val customId = getCustomClientId()
        prefs.edit().clear().apply()
        if (customId.isNotBlank()) {
            saveCustomClientId(customId)
        }
    }
}
