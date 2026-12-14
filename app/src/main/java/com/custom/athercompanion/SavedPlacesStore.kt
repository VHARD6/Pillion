package com.custom.athercompanion

import android.content.Context

object SavedPlacesStore {
    const val PREFS_NAME = "ather_companion"
    const val KEY_SAVED_PLACES = "saved_places"
    const val KEY_QUICK_REPLY_SMS = "quick_reply_sms"
    const val DEFAULT_QUICK_REPLY_SMS = "Riding my Ather right now, I'll call you back soon."

    fun loadPlaces(context: Context): List<SavedPlace> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SavedPlacesCodec.decode(prefs.getString(KEY_SAVED_PLACES, null))
    }

    fun savePlaces(context: Context, places: List<SavedPlace>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SAVED_PLACES, SavedPlacesCodec.encode(places))
            .apply()
    }

    fun getQuickReplySms(context: Context): String {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_QUICK_REPLY_SMS, null)
        return if (raw.isNullOrBlank()) DEFAULT_QUICK_REPLY_SMS else raw.trim()
    }

    fun setQuickReplySms(context: Context, text: String) {
        val value = text.trim().ifEmpty { DEFAULT_QUICK_REPLY_SMS }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_QUICK_REPLY_SMS, value)
            .apply()
    }
}
