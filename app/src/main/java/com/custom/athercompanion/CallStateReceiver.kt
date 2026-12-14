package com.custom.athercompanion

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.TelephonyManager

class CallStateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return

        val stateStr = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
        @Suppress("DEPRECATION")
        val rawNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER).orEmpty()

        val stateCode = when (stateStr) {
            TelephonyManager.EXTRA_STATE_RINGING -> {
                AtherBleService.callDeclineManager.onCallRinging(rawNumber)
                1
            }
            TelephonyManager.EXTRA_STATE_OFFHOOK -> {
                AtherBleService.callDeclineManager.onCallOffhook()
                2
            }
            TelephonyManager.EXTRA_STATE_IDLE -> {
                AtherBleService.callDeclineManager.onCallIdle()
                0
            }
            else -> return
        }

        val svc = AtherBleService.instance ?: return
        if (!AtherBleService.isScooterConnected) return

        val effectiveNumber = if (stateCode == 1) {
            rawNumber.ifBlank { AtherBleService.callDeclineManager.activeIncomingNumber().orEmpty() }
        } else {
            rawNumber
        }

        val callerName = if (stateCode == 0) {
            ""
        } else {
            resolveContactName(context, effectiveNumber).ifBlank { effectiveNumber.ifBlank { "Incoming Call" } }
        }

        AtherBleService.log("Call state=$stateCode caller='$callerName'")
        svc.enqueue(1, AtherBleProtocol.buildCallData(callerName, stateCode))
    }

    private fun resolveContactName(context: Context, number: String): String {
        if (number.isBlank()) return ""
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return ""
        }
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() else ""
            }.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }
}
