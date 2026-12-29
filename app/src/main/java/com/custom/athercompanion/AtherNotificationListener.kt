package com.custom.athercompanion

import android.annotation.TargetApi
import android.app.Notification
import android.app.Person
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONObject

class AtherNotificationListener : NotificationListenerService() {

    companion object {
        @Volatile
        private var instance: AtherNotificationListener? = null

        @Volatile
        var activeController: MediaController? = null
            private set

        @Volatile
        var currentTrackTitle: String = ""
            private set

        @Volatile
        var currentTrackArtist: String = ""
            private set

        @Volatile
        var isMediaPlaying: Boolean = false
            private set

        @Volatile
        private var mediaNotifPackage: String = ""

        @Volatile
        private var mediaNotifTitle: String = ""

        @Volatile
        private var mediaNotifArtist: String = ""

        private val mainHandler = Handler(Looper.getMainLooper())

        fun controlMedia(action: String): Boolean {
            return try {
                instance?.refreshBestController()
                val ctrl = activeController ?: return false
                val tc = ctrl.transportControls
                when (action) {
                    "next" -> tc.skipToNext()
                    "prev" -> tc.skipToPrevious()
                    "toggle" -> {
                        val playing = ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
                        if (playing) tc.pause() else tc.play()
                    }
                    else -> return false
                }
                true
            } catch (_: Exception) {
                false
            }
        }

        fun syncCurrentMedia() {
            instance?.refreshBestController()
            updateCurrentMedia(notifyUi = false)
        }

        private fun isActivelyPlaying(state: Int?): Boolean = state == PlaybackState.STATE_PLAYING

        private fun pickBestController(
            controllers: List<MediaController>?,
            current: MediaController?
        ): MediaController? {
            if (controllers.isNullOrEmpty()) return null
            val playing = controllers.filter { isActivelyPlaying(it.playbackState?.state) }
            if (playing.isNotEmpty()) {
                return playing.firstOrNull { it.packageName == current?.packageName }
                    ?: playing.firstOrNull { it.packageName == "com.spotify.music" }
                    ?: playing.first()
            }
            val buffering = controllers.filter {
                val st = it.playbackState?.state
                st == PlaybackState.STATE_BUFFERING || st == PlaybackState.STATE_CONNECTING
            }
            if (buffering.isNotEmpty()) {
                return buffering.firstOrNull { it.packageName == current?.packageName } ?: buffering.first()
            }
            if (current != null && controllers.any { it.sessionToken == current.sessionToken } &&
                !extractTitle(current).isNullOrBlank()
            ) {
                return current
            }
            return controllers.firstOrNull { !extractTitle(it).isNullOrBlank() }
                ?: controllers.firstOrNull { it.packageName == "com.spotify.music" }
                ?: controllers.first()
        }

        private fun extractTitle(ctrl: MediaController): String? {
            val meta = ctrl.metadata
            val fromMeta = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                    ?.takeIf { it.isNotBlank() }
            if (fromMeta != null) return fromMeta
            if (ctrl.packageName == mediaNotifPackage && mediaNotifTitle.isNotBlank()) {
                return mediaNotifTitle
            }
            return null
        }

        private fun extractArtist(ctrl: MediaController): String {
            val meta = ctrl.metadata
            val fromMeta = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                    ?.takeIf { it.isNotBlank() }
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                    ?.takeIf { it.isNotBlank() }
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }
            if (fromMeta != null) return fromMeta
            if (ctrl.packageName == mediaNotifPackage && mediaNotifArtist.isNotBlank()) {
                return mediaNotifArtist
            }
            return ""
        }

        private fun updateCurrentMedia(notifyUi: Boolean) {
            try {
                val ctrl = activeController
                val rawTitle = ctrl?.let { extractTitle(it) }
                    ?: mediaNotifTitle.takeIf { it.isNotBlank() }
                    ?: return
                val title = DashFormatter.formatMediaTitle(rawTitle)
                if (title.isBlank()) return
                val rawArtist = ctrl?.let { extractArtist(it) } ?: mediaNotifArtist
                val artist = DashFormatter.formatMediaArtist(rawArtist)
                val state = ctrl?.playbackState
                val isPlaying = state?.state == PlaybackState.STATE_PLAYING

                currentTrackTitle = title
                currentTrackArtist = artist
                isMediaPlaying = isPlaying
                if (notifyUi) {
                    mainHandler.post { AtherBleService.onStateChanged?.invoke() }
                }

                val svc = AtherBleService.instance ?: return
                if (!AtherBleService.isScooterConnected || OfflineNavEngine.isNavBannerOverrideActive || AtherBleService.isProbeActive) return
                val durationSec = ((ctrl?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L) / 1000f).coerceAtLeast(0f)
                val posSec = ((state?.position ?: 0L) / 1000f).coerceAtLeast(0f)
                svc.enqueue(2, AtherBleProtocol.buildMediaData(title, artist, isPlaying, durationSec, posSec))
            } catch (e: Exception) {
                AtherBleService.log("Media update skipped: ${e.javaClass.simpleName}")
            }
        }
    }

    private var mediaSessionManager: MediaSessionManager? = null
    private val whatsappParser = WhatsappParser()

    private var lastNavKey = ""
    private var lastNavSentAt = 0L
    private var mapsNavSessionActive = false
    private var lastAutoReviveAtMs = 0L

    private val mediaCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushMediaUpdate()
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            if (!isActivelyPlaying(state?.state)) {
                refreshBestController()
            }
            pushMediaUpdate()
        }

        override fun onSessionDestroyed() {
            activeController = null
            refreshBestController()
            pushMediaUpdate()
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        val best = pickBestController(controllers, activeController)
        attachToController(best)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        AtherBleService.log("NotificationListener connected (Maps TBT, WhatsApp & multi-app Media active)")
        try {
            mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val comp = ComponentName(this, AtherNotificationListener::class.java)
            mediaSessionManager?.addOnActiveSessionsChangedListener(sessionsListener, comp)
            refreshBestController()
        } catch (e: Exception) {
            AtherBleService.log("MediaSessionManager init error: ${e.message}")
        }
    }

    override fun onListenerDisconnected() {
        try {
            activeController?.unregisterCallback(mediaCallback)
        } catch (_: Exception) {
        }
        activeController = null
        mediaNotifPackage = ""
        mediaNotifTitle = ""
        mediaNotifArtist = ""
        mapsNavSessionActive = false
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        if (instance === this) instance = null
        mainHandler.removeCallbacksAndMessages(null)
        whatsappParser.clearDedupCache()
        super.onListenerDisconnected()
    }

    private fun refreshBestController() {
        try {
            val mgr = mediaSessionManager ?: (getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager)
                ?.also { mediaSessionManager = it } ?: return
            val comp = ComponentName(this, AtherNotificationListener::class.java)
            val sessions = mgr.getActiveSessions(comp)
            attachToController(pickBestController(sessions, activeController))
        } catch (_: Exception) {
        }
    }

    private fun attachToController(controller: MediaController?) {
        try {
            if (controller?.sessionToken == activeController?.sessionToken) return
            try {
                activeController?.unregisterCallback(mediaCallback)
            } catch (_: Exception) {
            }
            activeController = controller
            activeController?.registerCallback(mediaCallback)
            pushMediaUpdate()
        } catch (_: Exception) {
        }
    }

    private fun pushMediaUpdate() {
        try {
            val prefs = getSharedPreferences("ather_companion", MODE_PRIVATE)
            val now = System.currentTimeMillis()
            if (!AtherBleService.isRunning &&
                prefs.getBoolean("service_active", false) &&
                now - lastAutoReviveAtMs >= 15_000L
            ) {
                val bm = getSystemService(Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
                if (bm?.adapter?.isEnabled == true) {
                    lastAutoReviveAtMs = now
                    val restartIntent = android.content.Intent(this, AtherBleService::class.java).apply {
                        action = AtherBleService.ACTION_START
                    }
                    startForegroundService(restartIntent)
                }
            }
        } catch (_: Exception) {
        }
        updateCurrentMedia(notifyUi = true)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        when (sbn.packageName) {
            "com.google.android.apps.maps" -> handleMapsNotification(sbn)
            "com.whatsapp", "com.whatsapp.w4b" -> handleWhatsappNotification(sbn)
            else -> handlePotentialMediaNotification(sbn)
        }
    }

    /**
     * Fallback for OEM/built-in media players (e.g. HyperOS Mi Music, VLC, browsers)
     * that omit METADATA_KEY_TITLE or fail to surface in getActiveSessions().
     */
    private fun handlePotentialMediaNotification(sbn: StatusBarNotification) {
        val notif = sbn.notification ?: return
        val extras = notif.extras ?: return
        val token = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) as? MediaSession.Token
        }
        val isMediaStyle = token != null || notif.category == Notification.CATEGORY_TRANSPORT
        if (!isMediaStyle) return

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val artist = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isNotEmpty()) {
            mediaNotifPackage = sbn.packageName
            mediaNotifTitle = title
            mediaNotifArtist = artist
        }

        if (token != null) {
            try {
                val ctrl = MediaController(this, token)
                val currentPlaying = isActivelyPlaying(activeController?.playbackState?.state)
                if (!currentPlaying || isActivelyPlaying(ctrl.playbackState?.state)) {
                    attachToController(ctrl)
                    return
                }
            } catch (_: Exception) {
            }
        }
        refreshBestController()
        if (!isActivelyPlaying(activeController?.playbackState?.state) && title.isNotEmpty()) {
            pushMediaUpdate()
        }
    }

    private fun handleMapsNotification(sbn: StatusBarNotification) {
        val notif = sbn.notification
        if (!sbn.isOngoing && notif.category != Notification.CATEGORY_NAVIGATION) return

        val svc = AtherBleService.instance ?: return
        if (!AtherBleService.isScooterConnected) return

        val extras = notif.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()

        val combined = "$title $text $bigText".trim()
        if (combined.isBlank()) return

        val (icon, exitNum) = AtherBleProtocol.mapManeuverFromText(combined)
        val rawDistMeters = AtherBleProtocol.parseDistanceMeters(title)
            .takeIf { it > 0 } ?: AtherBleProtocol.parseDistanceMeters(text)
        val roundedDist = DashFormatter.roundAtherDistance(rawDistMeters)
        val rawRemMeters = AtherBleProtocol.parseDistanceMeters(subText)
        val roundedRem = DashFormatter.roundAtherDistance(rawRemMeters.coerceAtLeast(rawDistMeters))
            .coerceAtLeast(roundedDist)
        val hours = Regex("""(\d+)\s*hr""").find(subText)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val mins = Regex("""(\d+)\s*min""").find(subText)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val etaMin = hours * 60 + mins

        val navKey = "$icon|$roundedDist|$etaMin|$exitNum"
        val now = System.currentTimeMillis()
        if (mapsNavSessionActive && navKey == lastNavKey && now - lastNavSentAt < 4000) return
        lastNavKey = navKey
        lastNavSentAt = now

        val sendArrow = {
            if (mapsNavSessionActive && AtherBleService.isScooterConnected) {
                AtherBleService.log("Maps TBT -> icon=$icon d=${roundedDist}m eta=${etaMin}m exit=$exitNum")
                svc.enqueue(6, AtherBleProtocol.buildTbtData(icon, roundedDist, etaMin, roundedRem, exitNum))
            }
        }
        if (!mapsNavSessionActive) {
            mapsNavSessionActive = true
            val initData = JSONObject().apply {
                put("i", 0)
                put("state", 1)
            }
            svc.enqueue(6, initData)
            mainHandler.postDelayed({ sendArrow() }, 350L)
        } else {
            sendArrow()
        }
    }

    private fun handleWhatsappNotification(sbn: StatusBarNotification) {
        val svc = AtherBleService.instance ?: return
        if (!AtherBleService.isScooterConnected) return

        val notif = sbn.notification ?: return
        val extras = notif.extras ?: return
        val isGroupSummary = (notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val isOngoing = sbn.isOngoing || (notif.flags and Notification.FLAG_ONGOING_EVENT) != 0

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val conversationTitle = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
        val (latestSender, latestText) = extractLatestMessagingEntry(extras)

        val parsed = whatsappParser.parse(
            packageName = sbn.packageName,
            title = title,
            text = text,
            bigText = bigText,
            isGroupSummary = isGroupSummary,
            isOngoing = isOngoing,
            category = notif.category,
            conversationTitle = conversationTitle,
            latestMessageSender = latestSender,
            latestMessageText = latestText
        ) ?: return

        AtherBleService.log("WhatsApp [${parsed.packageName}] -> ${parsed.sender}")
        svc.enqueue(4, AtherBleProtocol.buildWhatsappAlertData(parsed.sender, parsed.message, parsed.packageName))
        val waFallback = getSharedPreferences("ather_companion", MODE_PRIVATE).getBoolean("wa_music_fallback", false)
        if (waFallback && !OfflineNavEngine.isNavBannerOverrideActive) {
            val preview = DashFormatter.formatMediaTitle("WA: ${parsed.sender}", 24)
            if (preview.isNotEmpty()) {
                svc.enqueue(2, AtherBleProtocol.buildMediaData(preview, "", true, 100f, 1f))
                mainHandler.postDelayed({
                    if (!OfflineNavEngine.isNavBannerOverrideActive) {
                        syncCurrentMedia()
                    }
                }, 4000L)
            }
        }
    }

    private fun extractLatestMessagingEntry(extras: Bundle): Pair<String?, String?> {
        val messages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
        } ?: return null to null

        for (i in messages.size - 1 downTo 0) {
            val item = messages[i] as? Bundle ?: continue
            val msgText = item.getCharSequence("text")?.toString()
            if (msgText.isNullOrBlank()) continue
            val senderName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                extractPersonName(item)
            } else {
                null
            } ?: item.getCharSequence("sender")?.toString()
            return senderName to msgText
        }
        return null to null
    }

    @TargetApi(Build.VERSION_CODES.P)
    private fun extractPersonName(bundle: Bundle): String? {
        val person = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bundle.getParcelable("sender_person", Person::class.java)
        } else {
            @Suppress("DEPRECATION")
            bundle.getParcelable("sender_person")
        }
        return person?.name?.toString()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val notif = sbn.notification
        val isMediaRemoved = notif != null && (
            notif.category == Notification.CATEGORY_TRANSPORT ||
                notif.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true
            )
        if (isMediaRemoved && sbn.packageName == mediaNotifPackage) {
            mediaNotifPackage = ""
            mediaNotifTitle = ""
            mediaNotifArtist = ""
            refreshBestController()
        }
        if (sbn.packageName != "com.google.android.apps.maps") return
        if (!sbn.isOngoing && notif?.category != Notification.CATEGORY_NAVIGATION) return
        lastNavKey = ""
        mapsNavSessionActive = false
        val svc = AtherBleService.instance ?: return
        if (!AtherBleService.isScooterConnected) return
        AtherBleService.log("Maps navigation ended -> clearing TBT on dash")
        val stopData = JSONObject().apply {
            put("i", 0)
            put("state", 0)
        }
        svc.enqueue(6, stopData)
    }
}
