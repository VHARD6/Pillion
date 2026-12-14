package com.custom.athercompanion.unit

import com.custom.athercompanion.AtherBleProtocol
import com.custom.athercompanion.CallDeclineManager
import com.custom.athercompanion.WhatsappParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class M3MessagingAndCallTest {

    // -------------------------------------------------------------------------
    // WhatsappParser tests
    // -------------------------------------------------------------------------

    @Test
    fun whatsappParser_acceptsWhatsappAndWhatsappBusinessPackages() {
        val parser = WhatsappParser()
        val wa = parser.parse(
            packageName = "com.whatsapp",
            title = "Mom",
            text = "Reached safely?",
            nowMs = 1_000L
        )
        assertNotNull(wa)
        assertEquals("com.whatsapp", wa!!.packageName)
        assertEquals("Mom", wa.sender)
        assertEquals("Reached safely?", wa.message)

        val w4b = parser.parse(
            packageName = "com.whatsapp.w4b",
            title = "Ather Service",
            text = "Service completed",
            nowMs = 1_000L
        )
        assertNotNull(w4b)
        assertEquals("com.whatsapp.w4b", w4b!!.packageName)
        assertEquals("Ather Service", w4b.sender)
        assertEquals("Service completed", w4b.message)
    }

    @Test
    fun whatsappParser_rejectsNonWhatsappPackagesAndNull() {
        val parser = WhatsappParser()
        val rejected = listOf(
            null,
            "",
            "   ",
            "com.google.android.apps.maps",
            "com.spotify.music",
            "org.telegram.messenger",
            "com.whatsapp.fake",
            "COM.WHATSAPP"
        )
        for (pkg in rejected) {
            assertFalse("Expected unsupported package for $pkg", WhatsappParser.isSupportedPackage(pkg))
            assertNull(
                "Expected null alert for package=$pkg",
                parser.parse(packageName = pkg, title = "Alex", text = "Hello", nowMs = 1_000L)
            )
        }
    }

    @Test
    fun whatsappParser_skipsGroupSummaryAndDoesNotConsumeDedup() {
        val parser = WhatsappParser(dedupWindowMs = 4_000L)
        val summary = parser.parse(
            packageName = "com.whatsapp",
            title = "Alex",
            text = "Outside now",
            isGroupSummary = true,
            nowMs = 10_000L
        )
        assertNull(summary)

        val individual = parser.parse(
            packageName = "com.whatsapp",
            title = "Alex",
            text = "Outside now",
            isGroupSummary = false,
            nowMs = 10_000L
        )
        assertNotNull("Group summary must not poison dedup for real message", individual)
    }

    @Test
    fun whatsappParser_skipsOngoingNotificationsAndDoesNotConsumeDedup() {
        val parser = WhatsappParser(dedupWindowMs = 4_000L)
        val ongoing = parser.parse(
            packageName = "com.whatsapp",
            title = "Alex",
            text = "Sharing live location",
            isOngoing = true,
            nowMs = 10_000L
        )
        assertNull(ongoing)

        val real = parser.parse(
            packageName = "com.whatsapp",
            title = "Alex",
            text = "Sharing live location",
            isOngoing = false,
            nowMs = 10_000L
        )
        assertNotNull(real)
    }

    @Test
    fun whatsappParser_skipsCallProgressAndServiceCategories() {
        val parser = WhatsappParser()
        for (cat in listOf("call", "CALL", "progress", "service")) {
            assertNull(
                "Expected null for category=$cat",
                parser.parse(
                    packageName = "com.whatsapp",
                    title = "Alex",
                    text = "Hey",
                    category = cat,
                    nowMs = 10_000L
                )
            )
        }
    }

    @Test
    fun whatsappParser_skipsStatusAndAggregateSummaryPlaceholders() {
        val parser = WhatsappParser()
        val placeholders = listOf(
            "Checking for new messages",
            "CHECKING FOR MESSAGES",
            "You may have new messages",
            "WhatsApp Web is currently active",
            "WhatsApp Web is active",
            "Backing up messages",
            "Backup in progress",
            "Restoring media",
            "Restoring messages",
            "Finishing backup",
            "1 new message",
            "3 new messages",
            "12 messages from 4 chats",
            "2 messages from 1 conversation",
            "5 unread messages",
            "Incoming voice call",
            "Incoming video call",
            "Ongoing voice call",
            "Ongoing video call"
        )
        for ((idx, body) in placeholders.withIndex()) {
            assertNull(
                "Placeholder '$body' should be filtered",
                parser.parse(
                    packageName = "com.whatsapp",
                    title = "WhatsApp",
                    text = body,
                    nowMs = 10_000L + idx
                )
            )
        }
    }

    @Test
    fun whatsappParser_preservesGenuineUserMessagesWithNumbersOrCallWords() {
        val parser = WhatsappParser()
        val genuine = listOf(
            "Pick up 2 new helmets",
            "Call me at 5",
            "Checking for new messages at home?",
            "Incoming voice call joke lol"
        )
        for ((idx, body) in genuine.withIndex()) {
            val alert = parser.parse(
                packageName = "com.whatsapp",
                title = "Karthik",
                text = body,
                nowMs = 20_000L + idx
            )
            assertNotNull("Genuine message '$body' must not be filtered", alert)
            assertEquals(body, alert!!.message)
        }
    }

    @Test
    fun whatsappParser_rejectsBlankNullOrInvisibleOnlySenderOrBody() {
        val parser = WhatsappParser()
        val blanks = listOf(null, "", "   \n\t ", "\u200B\u200E\uFEFF")
        for (b in blanks) {
            assertNull(parser.parse("com.whatsapp", title = b, text = "Hello", nowMs = 1_000L))
            assertNull(parser.parse("com.whatsapp", title = "Alex", text = b, nowMs = 1_000L))
        }
        assertNull(parser.parse("com.whatsapp", title = "WhatsApp", text = "Hello", nowMs = 1_000L))
        assertNull(parser.parse("com.whatsapp.w4b", title = "WhatsApp Business", text = "Hello", nowMs = 1_000L))
    }

    @Test
    fun whatsappParser_prefersLatestMessageTextAndBigTextOverTruncatedText() {
        val parser = WhatsappParser()
        val stacked = parser.parse(
            packageName = "com.whatsapp",
            title = "Mom",
            text = "2 new messages",
            bigText = "Older big text",
            latestMessageSender = "Mom",
            latestMessageText = "Bring milk on the way back",
            nowMs = 10_000L
        )
        assertNotNull(stacked)
        assertEquals("Bring milk on the way back", stacked!!.message)

        val expanded = parser.parse(
            packageName = "com.whatsapp",
            title = "Dad",
            text = "Short...",
            bigText = "Full expanded big text message from Dad",
            latestMessageText = "   ",
            nowMs = 10_000L
        )
        assertNotNull(expanded)
        assertEquals("Full expanded big text message from Dad", expanded!!.message)

        val fallback = parser.parse(
            packageName = "com.whatsapp",
            title = "Sam",
            text = "Plain text fallback",
            bigText = null,
            nowMs = 10_000L
        )
        assertNotNull(fallback)
        assertEquals("Plain text fallback", fallback!!.message)
    }

    @Test
    fun whatsappParser_resolvesGroupConversationAndGenericAppTitle() {
        val parser = WhatsappParser()
        val groupMsg = parser.parse(
            packageName = "com.whatsapp",
            title = "Riders Club",
            text = "2 new messages",
            conversationTitle = "Riders Club",
            latestMessageSender = "Karthik",
            latestMessageText = "Meet at Nandi base at 6am",
            nowMs = 1_000L
        )
        assertNotNull(groupMsg)
        assertEquals("Riders Club: Karthik", groupMsg!!.sender)
        assertEquals("Meet at Nandi base at 6am", groupMsg.message)

        val genericTitle = parser.parse(
            packageName = "com.whatsapp",
            title = "WhatsApp",
            text = "Ping",
            latestMessageSender = "Neha",
            latestMessageText = "Ready?",
            nowMs = 1_000L
        )
        assertNotNull(genericTitle)
        assertEquals("Neha", genericTitle!!.sender)
    }

    @Test
    fun whatsappParser_cleansControlCharsNewlinesAndTruncatesLongFields() {
        val parser = WhatsappParser()
        val longSender = "A\u200E\nVeryLongSenderNameExceedingTwentyEightChars"
        val longBody = "Line1\r\nLine2\t\u200B" + "x".repeat(120)
        val parsed = parser.parse(
            packageName = "com.whatsapp",
            title = longSender,
            text = longBody,
            nowMs = 1_000L
        )
        assertNotNull(parsed)
        assertTrue(parsed!!.sender.length <= WhatsappParser.MAX_SENDER_LEN)
        assertTrue(parsed.message.length <= WhatsappParser.MAX_MESSAGE_LEN)
        assertFalse(parsed.sender.contains('\n'))
        assertFalse(parsed.message.contains('\n'))
        assertFalse(parsed.message.contains('\t'))
    }

    @Test
    fun whatsappParser_parsedAlertBuildsValidType4BlePayloadForServiceC() {
        val parser = WhatsappParser()
        assertEquals("9f30e471-a96f-439e-acf6-04e1811917b3", AtherBleProtocol.serviceForType(4).toString())

        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            val alert = parser.parse(
                packageName = pkg,
                title = "Neha \"Work\"",
                text = "Leaving office\nnow",
                nowMs = 5_000L
            )
            assertNotNull(alert)
            val data = AtherBleProtocol.buildWhatsappAlertData(alert!!.sender, alert.message, alert.packageName)
            val wrappedBytes = AtherBleProtocol.wrapPayload(4, data)
            assertTrue(wrappedBytes.size <= AtherBleProtocol.MAX_BLE_PAYLOAD_BYTES)
            val json = wrappedBytes.toString(Charsets.UTF_8)
            assertTrue(json.startsWith("""{"t":4,"data":{"""))
            assertTrue(json.contains(""""package":"$pkg""""))
            assertTrue(json.contains(""""app":"WhatsApp""""))
            assertTrue(json.contains(""""message":"Leaving office now""""))
            assertTrue(json.contains(""""currentTime":"""))
        }
    }

    @Test
    fun whatsappParser_suppressesIdenticalAlertWithinDedupWindowAndAllowsAfterExpiry() {
        val parser = WhatsappParser(dedupWindowMs = 4_000L)
        assertNotNull(parser.parse("com.whatsapp", "Alex", "At gate", nowMs = 10_000L))
        assertNull(parser.parse("com.whatsapp", "Alex", "At gate", nowMs = 10_001L))
        assertNull(parser.parse("com.whatsapp", "Alex", "At gate", nowMs = 13_999L))
        assertNotNull(parser.parse("com.whatsapp", "Alex", "At gate", nowMs = 14_000L))
    }

    @Test
    fun whatsappParser_allowsDistinctChatsInterleavedAndHandlesNonMonotonicAndEviction() {
        val parser = WhatsappParser(dedupWindowMs = 4_000L, maxCacheSize = 2)
        assertNotNull(parser.parse("com.whatsapp", "Alex", "Msg 1", nowMs = 10_000L))
        assertNotNull(parser.parse("com.whatsapp", "Alex", "Msg 2", nowMs = 10_500L))
        // Different sender / package within window
        assertNotNull(parser.parse("com.whatsapp", "Priya", "Msg 1", nowMs = 11_000L))
        // Cache size = 2 evicted Alex|Msg 1 when Priya|Msg 1 was inserted; Alex|Msg 2 is still cached
        assertNull(parser.parse("com.whatsapp", "Alex", "Msg 2", nowMs = 11_500L))
        assertNotNull(parser.parse("com.whatsapp.w4b", "Priya", "Msg 1", nowMs = 11_600L))

        // Non-monotonic timestamp (< stored timestamp) prunes stale entries cleanly
        assertNotNull(parser.parse("com.whatsapp", "Priya", "Msg 1", nowMs = 5_000L))
    }

    @Test
    fun whatsappParser_dedupComparesFormattedStringsAndClearResetsCache() {
        val parser = WhatsappParser(dedupWindowMs = 4_000L)
        assertNotNull(parser.parse("com.whatsapp", "Alex", "Hey\nthere", nowMs = 10_000L))
        assertNull(parser.parse("com.whatsapp", "Alex", "Hey   there", nowMs = 11_000L))
        parser.clearDedupCache()
        assertNotNull(parser.parse("com.whatsapp", "Alex", "Hey there", nowMs = 11_001L))
    }

    // -------------------------------------------------------------------------
    // CallDeclineManager tests
    // -------------------------------------------------------------------------

    @Test
    fun callDeclineManager_normalizesValidNumbersAndRejectsInvalidPlaceholders() {
        assertEquals("+919876543210", CallDeclineManager.normalizeTargetNumber(" +91 98765-43210 "))
        assertEquals("08012345678", CallDeclineManager.normalizeTargetNumber("(080) 1234.5678"))
        assertEquals("100", CallDeclineManager.normalizeTargetNumber("100"))

        val invalid = listOf(
            null,
            "",
            "   ",
            "Unknown",
            "Private",
            "RESTRICTED",
            "anonymous",
            "-1",
            "-2",
            "12",
            "+",
            "VM-HDFCBK",
            "987+654"
        )
        for (raw in invalid) {
            assertNull("Expected invalid number to normalize to null: $raw", CallDeclineManager.normalizeTargetNumber(raw))
        }
    }

    @Test
    fun callDeclineManager_capturesRingingNumberAndIgnoresBlankSecondBroadcast() {
        val mgr = CallDeclineManager()
        mgr.onCallRinging("+91 98765-43210", nowMs = 1_000L)
        mgr.onCallRinging(null, nowMs = 1_050L)
        mgr.onCallRinging("   ", nowMs = 1_100L)
        assertEquals("+919876543210", mgr.activeIncomingNumber(nowMs = 1_200L))
    }

    @Test
    fun callDeclineManager_replacesBlankFirstBroadcastWhenSecondBroadcastHasNumber() {
        val mgr = CallDeclineManager()
        mgr.onCallRinging(null, nowMs = 1_000L)
        assertNull(mgr.activeIncomingNumber(nowMs = 1_010L))
        mgr.onCallRinging("9876543210", nowMs = 1_050L)
        assertEquals("9876543210", mgr.activeIncomingNumber(nowMs = 1_100L))
    }

    @Test
    fun callDeclineManager_newRingingAfterIdleClearsPreviousNumberSoPrivateCallCannotReuseIt() {
        val mgr = CallDeclineManager()
        mgr.onCallRinging("+911111111111", nowMs = 1_000L)
        mgr.onCallIdle(nowMs = 2_000L)
        // New call arrives with private/hidden number
        mgr.onCallRinging(null, nowMs = 3_000L)
        assertNull(mgr.activeIncomingNumber(nowMs = 3_100L))

        var smsCalled = false
        val result = mgr.handleDeclineWithSms(
            hasSmsPermission = true,
            configuredReply = "Busy",
            nowMs = 3_200L
        ) { _, _ -> smsCalled = true }

        assertEquals(CallDeclineManager.DeclineSmsStatus.SKIPPED_NO_NUMBER, result.status)
        assertFalse(smsCalled)
    }

    @Test
    fun callDeclineManager_offhookClearsStoredNumberImmediately() {
        val mgr = CallDeclineManager()
        mgr.onCallRinging("+919876543210", nowMs = 1_000L)
        mgr.onCallOffhook(nowMs = 1_500L)
        assertNull(mgr.activeIncomingNumber(nowMs = 1_600L))

        var smsCalled = false
        val result = mgr.handleDeclineWithSms(
            hasSmsPermission = true,
            configuredReply = "Busy",
            nowMs = 1_700L
        ) { _, _ -> smsCalled = true }
        assertEquals(CallDeclineManager.DeclineSmsStatus.SKIPPED_NO_NUMBER, result.status)
        assertFalse(smsCalled)
    }

    @Test
    fun callDeclineManager_idleGraceWindowAllowsRaceAndExpiresAfterGrace() {
        val mgr = CallDeclineManager(idleGraceMs = 5_000L)
        mgr.onCallRinging("+919876543210", nowMs = 1_000L)
        mgr.onCallIdle(nowMs = 2_000L)

        var sentTo: String? = null
        val withinGrace = mgr.handleDeclineWithSms(
            hasSmsPermission = true,
            configuredReply = "On bike",
            nowMs = 6_999L
        ) { number, _ -> sentTo = number }
        assertEquals(CallDeclineManager.DeclineSmsStatus.SENT, withinGrace.status)
        assertEquals("+919876543210", sentTo)

        // Past grace window
        mgr.onCallRinging("+919876543210", nowMs = 10_000L)
        mgr.onCallIdle(nowMs = 11_000L)
        assertNull(mgr.activeIncomingNumber(nowMs = 16_001L))
        var sentAfterExpiry = false
        val pastGrace = mgr.handleDeclineWithSms(
            hasSmsPermission = true,
            configuredReply = "On bike",
            nowMs = 16_002L
        ) { _, _ -> sentAfterExpiry = true }
        assertEquals(CallDeclineManager.DeclineSmsStatus.SKIPPED_NO_NUMBER, pastGrace.status)
        assertFalse(sentAfterExpiry)
    }

    @Test
    fun callDeclineManager_deniedSendSmsPermission_neverInvokesSendSmsAndClearsPending() {
        val mgr = CallDeclineManager()
        mgr.onCallRinging("+919876543210", nowMs = 1_000L)

        var smsCalled = false
        val denied = mgr.handleDeclineWithSms(
            hasSmsPermission = false,
            configuredReply = "Busy",
            nowMs = 1_200L
        ) { _, _ -> smsCalled = true }
        assertEquals(CallDeclineManager.DeclineSmsStatus.SKIPPED_NO_PERMISSION, denied.status)
        assertFalse(smsCalled)
        assertNull(mgr.activeIncomingNumber(nowMs = 1_300L))
    }

    @Test
    fun callDeclineManager_rx7DeclinedWithoutSms_clearsNumberWithoutSendingSms() {
        val mgr = CallDeclineManager()
        mgr.onCallRinging("+919876543210", nowMs = 1_000L)
        mgr.onCallDeclinedWithoutSms()
        assertNull(mgr.activeIncomingNumber(nowMs = 1_100L))

        var smsCalled = false
        val afterRx7 = mgr.handleDeclineWithSms(
            hasSmsPermission = true,
            configuredReply = "Busy",
            nowMs = 1_200L
        ) { _, _ -> smsCalled = true }
        assertEquals(CallDeclineManager.DeclineSmsStatus.SKIPPED_NO_NUMBER, afterRx7.status)
        assertFalse(smsCalled)
    }

    @Test
    fun callDeclineManager_usesConfiguredQuickReplyOrDefaultFallback() {
        assertEquals(
            "Riding my Ather right now, I'll call you back soon.",
            CallDeclineManager.resolveQuickReplyMessage(null)
        )
        assertEquals(
            "Riding my Ather right now, I'll call you back soon.",
            CallDeclineManager.resolveQuickReplyMessage("   \t ")
        )
        assertEquals(
            "On my Ather, calling back shortly",
            CallDeclineManager.resolveQuickReplyMessage("  On my Ather, calling back shortly  ")
        )

        val mgr = CallDeclineManager()
        mgr.onCallRinging("+919876543210", nowMs = 1_000L)
        var capturedMsg: String? = null
        val resDefault = mgr.handleDeclineWithSms(
            hasSmsPermission = true,
            configuredReply = "   ",
            nowMs = 1_100L
        ) { _, msg -> capturedMsg = msg }
        assertEquals(CallDeclineManager.DeclineSmsStatus.SENT, resDefault.status)
        assertEquals(CallDeclineManager.DEFAULT_QUICK_REPLY_SMS, capturedMsg)
        assertEquals(CallDeclineManager.DEFAULT_QUICK_REPLY_SMS, resDefault.message)

        mgr.onCallRinging("+919876543210", nowMs = 2_000L)
        val resCustom = mgr.handleDeclineWithSms(
            hasSmsPermission = true,
            configuredReply = "On my Ather, calling back shortly",
            nowMs = 2_100L
        ) { _, msg -> capturedMsg = msg }
        assertEquals(CallDeclineManager.DeclineSmsStatus.SENT, resCustom.status)
        assertEquals("On my Ather, calling back shortly", capturedMsg)
    }

    @Test
    fun callDeclineManager_consumesNumberAfterSendToPreventDuplicateSms() {
        val mgr = CallDeclineManager()
        mgr.onCallRinging("+919876543210", nowMs = 1_000L)

        var sendCount = 0
        val first = mgr.handleDeclineWithSms(
            hasSmsPermission = true,
            configuredReply = "Riding now",
            nowMs = 1_100L
        ) { _, _ -> sendCount++ }
        val second = mgr.handleDeclineWithSms(
            hasSmsPermission = true,
            configuredReply = "Riding now",
            nowMs = 1_200L
        ) { _, _ -> sendCount++ }

        assertEquals(CallDeclineManager.DeclineSmsStatus.SENT, first.status)
        assertEquals(CallDeclineManager.DeclineSmsStatus.SKIPPED_NO_NUMBER, second.status)
        assertEquals(1, sendCount)
    }

    @Test
    fun callDeclineManager_sendSmsException_returnsFailedDispatchCleanly() {
        val mgr = CallDeclineManager()
        mgr.onCallRinging("+919876543210", nowMs = 1_000L)

        val result = mgr.handleDeclineWithSms(
            hasSmsPermission = true,
            configuredReply = "Riding now",
            nowMs = 1_100L
        ) { _, _ -> throw SecurityException("SMS blocked by carrier") }

        assertEquals(CallDeclineManager.DeclineSmsStatus.FAILED_DISPATCH, result.status)
        assertEquals("+919876543210", result.targetNumber)
        assertEquals("Riding now", result.message)
        assertEquals("SMS blocked by carrier", result.error)
    }
}
