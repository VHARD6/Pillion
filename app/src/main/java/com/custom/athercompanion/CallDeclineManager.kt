package com.custom.athercompanion

class CallDeclineManager(
    private val idleGraceMs: Long = DEFAULT_IDLE_GRACE_MS
) {

    enum class CallState {
        IDLE,
        RINGING,
        OFFHOOK
    }

    enum class DeclineSmsStatus {
        SENT,
        SKIPPED_NO_PERMISSION,
        SKIPPED_NO_NUMBER,
        FAILED_DISPATCH
    }

    data class DeclineSmsResult(
        val status: DeclineSmsStatus,
        val targetNumber: String? = null,
        val message: String? = null,
        val error: String? = null
    )

    companion object {
        const val PREF_NAME = "ather_companion"
        const val PREF_KEY_QUICK_REPLY_SMS = "quick_reply_sms"
        const val DEFAULT_QUICK_REPLY_SMS = "Riding my Ather right now, I'll call you back soon."
        const val DEFAULT_IDLE_GRACE_MS = 5_000L

        fun normalizeTargetNumber(raw: String?): String? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            val stripped = buildString(trimmed.length) {
                for (ch in trimmed) {
                    when (ch) {
                        ' ', '-', '(', ')', '.' -> Unit
                        else -> append(ch)
                    }
                }
            }
            if (stripped.isBlank()) return null
            var digitCount = 0
            for (i in stripped.indices) {
                val c = stripped[i]
                when {
                    c == '+' && i == 0 -> Unit
                    c in '0'..'9' -> digitCount++
                    else -> return null
                }
            }
            return if (digitCount >= 3) stripped else null
        }

        fun resolveQuickReplyMessage(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            return if (trimmed.isBlank()) DEFAULT_QUICK_REPLY_SMS else trimmed
        }
    }

    private var callState: CallState = CallState.IDLE
    private var storedIncomingNumber: String? = null
    private var wasRingingBeforeIdle: Boolean = false
    private var idleAtMs: Long = 0L

    @Synchronized
    fun onCallRinging(rawNumber: String?, nowMs: Long = System.currentTimeMillis()) {
        if (callState != CallState.RINGING) {
            storedIncomingNumber = null
            wasRingingBeforeIdle = false
            idleAtMs = 0L
            callState = CallState.RINGING
        }
        val normalized = normalizeTargetNumber(rawNumber)
        if (normalized != null) {
            storedIncomingNumber = normalized
        }
    }

    @Synchronized
    fun onCallOffhook(nowMs: Long = System.currentTimeMillis()) {
        callState = CallState.OFFHOOK
        storedIncomingNumber = null
        wasRingingBeforeIdle = false
        idleAtMs = 0L
    }

    @Synchronized
    fun onCallIdle(nowMs: Long = System.currentTimeMillis()) {
        if (callState == CallState.RINGING && !storedIncomingNumber.isNullOrBlank()) {
            wasRingingBeforeIdle = true
            idleAtMs = nowMs
        } else {
            storedIncomingNumber = null
            wasRingingBeforeIdle = false
            idleAtMs = 0L
        }
        callState = CallState.IDLE
    }

    @Synchronized
    fun onCallDeclinedWithoutSms() {
        storedIncomingNumber = null
        wasRingingBeforeIdle = false
        idleAtMs = 0L
    }

    @Synchronized
    fun activeIncomingNumber(nowMs: Long = System.currentTimeMillis()): String? {
        return when {
            callState == CallState.RINGING -> storedIncomingNumber
            callState == CallState.IDLE && wasRingingBeforeIdle -> {
                if (nowMs - idleAtMs in 0L..idleGraceMs) {
                    storedIncomingNumber
                } else {
                    storedIncomingNumber = null
                    wasRingingBeforeIdle = false
                    idleAtMs = 0L
                    null
                }
            }
            else -> null
        }
    }

    @Synchronized
    private fun consumeActiveNumber(nowMs: Long): String? {
        val target = activeIncomingNumber(nowMs)
        storedIncomingNumber = null
        wasRingingBeforeIdle = false
        idleAtMs = 0L
        return target
    }

    @Synchronized
    private fun clearPendingNumber() {
        storedIncomingNumber = null
        wasRingingBeforeIdle = false
        idleAtMs = 0L
    }

    fun handleDeclineWithSms(
        hasSmsPermission: Boolean,
        configuredReply: String?,
        nowMs: Long = System.currentTimeMillis(),
        sendSms: (number: String, message: String) -> Unit
    ): DeclineSmsResult {
        if (!hasSmsPermission) {
            clearPendingNumber()
            return DeclineSmsResult(DeclineSmsStatus.SKIPPED_NO_PERMISSION)
        }
        val target = consumeActiveNumber(nowMs)
        if (target.isNullOrBlank()) {
            return DeclineSmsResult(DeclineSmsStatus.SKIPPED_NO_NUMBER)
        }
        val msg = resolveQuickReplyMessage(configuredReply)
        return try {
            sendSms(target, msg)
            DeclineSmsResult(
                status = DeclineSmsStatus.SENT,
                targetNumber = target,
                message = msg
            )
        } catch (e: Exception) {
            DeclineSmsResult(
                status = DeclineSmsStatus.FAILED_DISPATCH,
                targetNumber = target,
                message = msg,
                error = e.message ?: e::class.java.simpleName
            )
        }
    }
}
