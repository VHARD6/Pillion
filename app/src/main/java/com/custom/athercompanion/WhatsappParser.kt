package com.custom.athercompanion

data class ParsedWhatsappAlert(
    val sender: String,
    val message: String,
    val packageName: String
)

/**
 * Pure-Kotlin WhatsApp notification filter, sanitizer, and deduplicator.
 * Zero android.* imports so all logic runs natively on the JVM.
 */
class WhatsappParser(
    private val dedupWindowMs: Long = DEFAULT_DEDUP_WINDOW_MS,
    private val maxCacheSize: Int = DEFAULT_MAX_CACHE_SIZE
) {
    private val recentAlerts = LinkedHashMap<String, Long>(16)

    @Synchronized
    fun parse(
        packageName: String?,
        title: String?,
        text: String?,
        bigText: String? = null,
        isGroupSummary: Boolean = false,
        isOngoing: Boolean = false,
        category: String? = null,
        nowMs: Long = System.currentTimeMillis(),
        conversationTitle: String? = null,
        latestMessageSender: String? = null,
        latestMessageText: String? = null
    ): ParsedWhatsappAlert? {
        if (!isSupportedPackage(packageName)) return null
        val pkg = packageName!!
        if (isGroupSummary || isOngoing) return null
        if (category != null && category.lowercase() in IGNORED_CATEGORIES) return null

        val normalizedLatest = DashFormatter.formatWhatsappText(latestMessageText, MAX_RAW_CHECK_LEN)
        val normalizedBig = DashFormatter.formatWhatsappText(bigText, MAX_RAW_CHECK_LEN)
        val normalizedText = DashFormatter.formatWhatsappText(text, MAX_RAW_CHECK_LEN)
        val normalizedBody = normalizedLatest
            .ifBlank { normalizedBig }
            .ifBlank { normalizedText }
        if (normalizedBody.isBlank()) return null
        if (isStatusOrSummaryPlaceholder(normalizedBody)) return null

        val resolvedSender = resolveSender(
            title = title,
            conversationTitle = conversationTitle,
            latestMessageSender = latestMessageSender
        )
        val cleanSender = DashFormatter.formatWhatsappText(resolvedSender, MAX_SENDER_LEN)
        if (cleanSender.isBlank()) return null

        val cleanMessage = DashFormatter.formatWhatsappText(normalizedBody, MAX_MESSAGE_LEN)
        if (cleanMessage.isBlank()) return null

        val dedupKey = "$pkg|$cleanSender|$cleanMessage"
        pruneExpired(nowMs)
        val prevTs = recentAlerts[dedupKey]
        if (prevTs != null && nowMs >= prevTs && (nowMs - prevTs) < dedupWindowMs) {
            return null
        }

        recentAlerts.remove(dedupKey)
        if (recentAlerts.size >= maxCacheSize) {
            val oldestKey = recentAlerts.entries.firstOrNull()?.key
            if (oldestKey != null) recentAlerts.remove(oldestKey)
        }
        recentAlerts[dedupKey] = nowMs

        return ParsedWhatsappAlert(
            sender = cleanSender,
            message = cleanMessage,
            packageName = pkg
        )
    }

    @Synchronized
    fun clearDedupCache() {
        recentAlerts.clear()
    }

    private fun pruneExpired(nowMs: Long) {
        val it = recentAlerts.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            val age = nowMs - entry.value
            if (age < 0L || age >= dedupWindowMs) {
                it.remove()
            }
        }
    }

    private fun resolveSender(
        title: String?,
        conversationTitle: String?,
        latestMessageSender: String?
    ): String {
        val normTitle = DashFormatter.formatWhatsappText(title, MAX_RAW_CHECK_LEN)
        val normConv = DashFormatter.formatWhatsappText(conversationTitle, MAX_RAW_CHECK_LEN)
        val normMsgSender = DashFormatter.formatWhatsappText(latestMessageSender, MAX_RAW_CHECK_LEN)

        if (normTitle.isBlank()) {
            return normMsgSender.ifBlank { normConv }
        }
        if (isGenericAppTitle(normTitle)) {
            return normMsgSender.ifBlank { normConv }
        }
        if (normConv.isNotBlank() &&
            normMsgSender.isNotBlank() &&
            !normTitle.contains(normMsgSender, ignoreCase = true)
        ) {
            return "$normTitle: $normMsgSender"
        }
        return normTitle
    }

    companion object {
        const val PACKAGE_WHATSAPP = "com.whatsapp"
        const val PACKAGE_WHATSAPP_BUSINESS = "com.whatsapp.w4b"
        const val CATEGORY_CALL = "call"
        const val DEFAULT_DEDUP_WINDOW_MS = 4_000L
        const val DEFAULT_MAX_CACHE_SIZE = 64
        const val MAX_SENDER_LEN = 28
        const val MAX_MESSAGE_LEN = 80
        private const val MAX_RAW_CHECK_LEN = 160

        val SUPPORTED_PACKAGES = setOf(PACKAGE_WHATSAPP, PACKAGE_WHATSAPP_BUSINESS)
        private val IGNORED_CATEGORIES = setOf(CATEGORY_CALL, "progress", "service")

        private val NEW_MESSAGES_REGEX = Regex("""^\d+\s+new\s+messages?$""", RegexOption.IGNORE_CASE)
        private val MULTI_CHAT_SUMMARY_REGEX = Regex(
            """^\d+\s+messages?\s+from\s+\d+\s+(?:chats?|conversations?)$""",
            RegexOption.IGNORE_CASE
        )
        private val UNREAD_MESSAGES_REGEX = Regex("""^\d+\s+unread\s+messages?$""", RegexOption.IGNORE_CASE)

        private val EXACT_PLACEHOLDERS = setOf(
            "checking for new messages",
            "checking for messages",
            "you may have new messages",
            "whatsapp web is currently active",
            "whatsapp web is active",
            "backing up messages",
            "backup in progress",
            "restoring media",
            "restoring messages",
            "finishing backup",
            "incoming voice call",
            "incoming video call",
            "ongoing voice call",
            "ongoing video call"
        )

        fun isSupportedPackage(packageName: String?): Boolean =
            packageName != null && packageName in SUPPORTED_PACKAGES

        fun isStatusOrSummaryPlaceholder(normalizedMessage: String): Boolean {
            val trimmed = normalizedMessage.trim()
            if (trimmed.isBlank()) return true
            if (trimmed.lowercase() in EXACT_PLACEHOLDERS) return true
            if (NEW_MESSAGES_REGEX.matches(trimmed)) return true
            if (MULTI_CHAT_SUMMARY_REGEX.matches(trimmed)) return true
            if (UNREAD_MESSAGES_REGEX.matches(trimmed)) return true
            return false
        }

        private fun isGenericAppTitle(title: String): Boolean {
            val lower = title.trim().lowercase()
            return lower == "whatsapp" || lower == "whatsapp business"
        }
    }
}
