package com.example.cargo.util

import android.content.Context

/** Consentimento para enviar fotos ao Gemini; guardado por usuário no aparelho. */
object AiConsent {
    private const val PREFS = "cardex_privacy"

    private fun key(uid: String) = "gemini_photo_consent_$uid"

    fun has(context: Context, uid: String): Boolean =
        context.getSharedPreferences(PREFS, 0).getBoolean(key(uid), false)

    fun grant(context: Context, uid: String) {
        context.getSharedPreferences(PREFS, 0).edit().putBoolean(key(uid), true).apply()
    }
}
