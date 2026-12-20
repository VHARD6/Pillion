package com.custom.athercompanion

import android.content.Context

/**
 * Persists custom handlebar RX byte -> action mappings in SharedPreferences
 * so riders on different scooter firmwares can remap Mute/Unmute, Volume, or Cancel Nav.
 */
object ButtonMapper {
    private const val PREFS_NAME = "ather_companion"
    private const val PREFIX = "rx_map_"

    val ACTIONS = listOf(
        "mute_toggle" to "Mute / Unmute Mic",
        "mute" to "Mute Mic",
        "unmute" to "Unmute Mic",
        "vol_up" to "Volume Up",
        "vol_down" to "Volume Down",
        "cancel_nav" to "Cancel Navigation",
        "media_toggle" to "Play / Pause Music",
        "media_next" to "Next Track",
        "media_prev" to "Previous Track",
        "call_answer" to "Answer Call",
        "call_decline" to "Decline Call",
        "call_decline_sms" to "Decline Call + SMS"
    )

    fun getAction(context: Context, cmd: Int): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("$PREFIX$cmd", null)
            ?.takeIf { it.isNotBlank() }
    }

    fun setAction(context: Context, cmd: Int, actionKey: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("$PREFIX$cmd", actionKey)
            .apply()
    }

    fun clearAll(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        for (k in prefs.all.keys) {
            if (k.startsWith(PREFIX)) editor.remove(k)
        }
        editor.apply()
    }

    fun labelFor(actionKey: String): String =
        ACTIONS.firstOrNull { it.first == actionKey }?.second ?: actionKey
}
