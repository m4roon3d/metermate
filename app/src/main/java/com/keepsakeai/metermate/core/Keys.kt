package com.keepsakeai.metermate.core

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Meter Mate's Gemini key, kept encrypted on the phone. */
class Keys(context: Context) {
    private val prefs = runCatching {
        EncryptedSharedPreferences.create(
            context.applicationContext, "companion_keys",
            MasterKey.Builder(context.applicationContext).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrNull()

    var ownGemini: String
        get() = prefs?.getString("gemini", "").orEmpty()
        set(v) { prefs?.edit()?.putString("gemini", v.trim())?.apply() }

    /** The key and where it comes from, or null when there's none. */
    fun gemini(): Pair<String, String>? {
        return ownGemini.takeIf { it.isNotBlank() }?.let { it to "this app" }
    }
}
