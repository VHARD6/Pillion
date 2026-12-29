package com.custom.athercompanion

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.ceil

@SuppressLint("MissingPermission")
object OfflineNavEngine {

    data class NavStep(
        val lat: Double,
        val lon: Double,
        val icon: Int,
        val exit: Int,
        val distanceMeters: Int,
        val durationSec: Double,
        val instruction: String
    )

    data class PlaceCandidate(
        val label: String,
        val detail: String,
        val lat: Double,
        val lon: Double
    )

    private data class OsrmRouteResult(
        val steps: List<NavStep>,
        val polyline: List<LatLon>
    )

    @Volatile
    var isNavigating = false
        private set

    @Volatile
    var currentInstruction = ""
        private set

    @Volatile
    var currentSummary = ""
        private set

    @Volatile
    var currentIconId = 9
        private set

    @Volatile
    var currentDistMeters = 0
        private set

    @Volatile
    var currentEtaMin = 0
        private set

    @Volatile
    var activeDestLat: Double? = null
        private set

    @Volatile
    var activeDestLon: Double? = null
        private set

    @Volatile
    var activeDestLabel: String = ""
        private set

    private val stateLock = Any()
    private val routeTracker = RouteTracker(offRouteThresholdMeters = 45.0)
    private var steps: List<NavStep> = emptyList()
    private var routePolyline: List<LatLon> = emptyList()
    private var stepPoints: List<LatLon> = emptyList()
    private var stepIcons: IntArray = IntArray(0)
    private var routeCumArc: DoubleArray = DoubleArray(0)
    private var stepArcMeters: DoubleArray = DoubleArray(0)
    private var maxRiderArcMeters = 0.0
    private var lastSegmentIndex = 0
    private var consecutiveBackwardCount = 0
    private var lastBackwardRerouteAtMs = 0L
    private var stepIdx = 0
    private var routeGeneration = 0L
    private var isRerouting = false
    private var locationManager: LocationManager? = null
    private var wakeLock: android.os.PowerManager.WakeLock? = null
    @Volatile
    private var appContext: Context? = null
    @Volatile
    var isNavBannerOverrideActive = false
        private set

    private var lastBannerOverride: String? = null
    private var rideStartedAtMs = 0L
    private var rideTotalDistM = 0
    private var lastSentAt = 0L
    private var lastSentTbtKey = ""
    @Volatile
    private var usingLiveTraffic = false
    private var lastTrafficRefreshAtMs = 0L
    @Volatile
    private var lastSentLocation: Location? = null
    private val mainHandler by lazy { android.os.Handler(Looper.getMainLooper()) }

    private fun installRouteLocked(route: OsrmRouteResult) {
        steps = route.steps
        routePolyline = route.polyline
        stepPoints = route.steps.map { LatLon(it.lat, it.lon) }
        stepIcons = IntArray(route.steps.size) { route.steps[it].icon }
        routeCumArc = RouteProgressMath.buildCumulativeArcMeters(route.polyline)
        stepArcMeters = RouteProgressMath.mapStepArcMeters(stepPoints, route.polyline, routeCumArc)
        maxRiderArcMeters = 0.0
        lastSegmentIndex = 0
        consecutiveBackwardCount = 0
        stepIdx = 0
    }

    private fun notifyUi() {
        mainHandler.post { AtherBleService.onStateChanged?.invoke() }
    }

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(loc: Location) {
            updateProgress(loc)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }

    private fun resetRouteStateLocked(): Boolean {
        val wasNavigating = isNavigating
        isNavigating = false
        routeGeneration++
        steps = emptyList()
        routePolyline = emptyList()
        stepPoints = emptyList()
        stepIcons = IntArray(0)
        routeCumArc = DoubleArray(0)
        stepArcMeters = DoubleArray(0)
        maxRiderArcMeters = 0.0
        stepIdx = 0
        currentIconId = 9
        currentDistMeters = 0
        currentEtaMin = 0
        isRerouting = false
        activeDestLat = null
        activeDestLon = null
        activeDestLabel = ""
        lastSentAt = 0L
        lastSentTbtKey = ""
        lastBannerOverride = null
        isNavBannerOverrideActive = false
        routeTracker.reset()
        try {
            locationManager?.removeUpdates(locationListener)
        } catch (_: Exception) {
        }
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) {
        }
        wakeLock = null
        return wasNavigating
    }

    private fun beginNewSession(): Long = synchronized(stateLock) {
        resetRouteStateLocked()
        routeGeneration
    }

    private fun isStaleGeneration(gen: Long): Boolean = synchronized(stateLock) {
        gen != routeGeneration
    }

    fun startNavigation(context: Context, destinationInput: String) {
        val appCtx = context.applicationContext
        appContext = appCtx
        VoiceAlertManager.resetTripFlags()
        val gen = beginNewSession()
        AtherBleService.log("Nav: resolving '$destinationInput'...")
        currentInstruction = "Resolving destination..."
        currentSummary = "Fetching lightweight route (no GMaps needed)"
        notifyUi()

        thread(name = "AtherRouteFetch") {
            try {
                val lm = appCtx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                val origin = acquireOriginLocation(appCtx, lm, gen)
                if (isStaleGeneration(gen)) return@thread

                val dest = resolveDestination(destinationInput, origin)
                if (isStaleGeneration(gen)) return@thread

                if (dest == null) {
                    synchronized(stateLock) {
                        if (gen != routeGeneration) return@thread
                        currentInstruction = "Destination not found"
                        currentSummary = "Try 'Place, City' or 'lat,lon'"
                    }
                    AtherBleService.log("Nav: could not resolve '$destinationInput'")
                    notifyUi()
                    return@thread
                }

                if (origin == null) {
                    synchronized(stateLock) {
                        if (gen != routeGeneration) return@thread
                        currentInstruction = "No GPS fix yet"
                        currentSummary = "Enable Location & wait a few seconds"
                    }
                    AtherBleService.log("Nav: waiting for GPS fix (enable Location)")
                    notifyUi()
                    return@thread
                }

                val label = destinationInput.trim().ifBlank {
                    String.format(Locale.US, "%.4f, %.4f", dest.first, dest.second)
                }
                startRouteWithCoordinates(lm, origin, dest.first, dest.second, label, gen)
            } catch (e: Exception) {
                if (isStaleGeneration(gen)) return@thread
                val msg = friendlyError(e)
                AtherBleService.log("Nav error: $msg")
                synchronized(stateLock) {
                    if (gen != routeGeneration) return@thread
                    currentInstruction = "Could not start route"
                    currentSummary = msg
                }
                notifyUi()
            }
        }
    }

    fun startNavigation(context: Context, label: String, lat: Double, lon: Double) {
        val appCtx = context.applicationContext
        appContext = appCtx
        VoiceAlertManager.resetTripFlags()
        val gen = beginNewSession()
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) {
            AtherBleService.log("Nav: invalid coordinates ($lat, $lon)")
            synchronized(stateLock) {
                if (gen != routeGeneration) return
                currentInstruction = "Invalid location"
                currentSummary = "Pick a valid point on the map"
            }
            notifyUi()
            return
        }

        val displayLabel = label.trim().ifBlank {
            String.format(Locale.US, "%.4f, %.4f", lat, lon)
        }
        AtherBleService.log("Nav: routing to '$displayLabel' ($lat, $lon)...")
        currentInstruction = "Finding route..."
        currentSummary = "To $displayLabel"
        notifyUi()

        thread(name = "AtherRouteFetch") {
            try {
                val lm = appCtx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                val origin = acquireOriginLocation(appCtx, lm, gen)
                if (isStaleGeneration(gen)) return@thread

                if (origin == null) {
                    synchronized(stateLock) {
                        if (gen != routeGeneration) return@thread
                        currentInstruction = "Waiting for GPS"
                        currentSummary = "Turn on Location and step outdoors for a fix"
                    }
                    AtherBleService.log("Nav: waiting for GPS fix (enable Location)")
                    notifyUi()
                    return@thread
                }

                startRouteWithCoordinates(lm, origin, lat, lon, displayLabel, gen)
            } catch (e: Exception) {
                if (isStaleGeneration(gen)) return@thread
                val msg = friendlyError(e)
                AtherBleService.log("Nav error: $msg")
                synchronized(stateLock) {
                    if (gen != routeGeneration) return@thread
                    currentInstruction = "Could not start route"
                    currentSummary = msg
                }
                notifyUi()
            }
        }
    }

    private fun friendlyError(e: Throwable): String = when (e) {
        is java.net.UnknownHostException -> "No internet connection — check data or Wi-Fi"
        is java.net.SocketTimeoutException -> "Route server took too long — try again"
        is java.net.ConnectException -> "Could not reach route server — try again"
        is SecurityException -> "Location permission is needed for navigation"
        else -> e.message?.takeIf { it.isNotBlank() && !it.contains("Exception") } ?: "Unable to fetch route — try again"
    }

    private fun acquireOriginLocation(
        @Suppress("UNUSED_PARAMETER") appCtx: Context,
        lm: LocationManager,
        gen: Long
    ): Location? {
        var origin = try {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        } catch (_: Exception) {
            null
        }

        if (origin == null && !isStaleGeneration(gen)) {
            synchronized(stateLock) {
                if (gen != routeGeneration) return null
                currentInstruction = "Waiting for GPS/Network fix..."
                currentSummary = "Acquiring current location"
            }
            notifyUi()
            val latch = java.util.concurrent.CountDownLatch(1)
            var freshLoc: Location? = null
            val tempListener = object : LocationListener {
                override fun onLocationChanged(loc: Location) {
                    freshLoc = loc
                    latch.countDown()
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }
            mainHandler.post {
                if (isStaleGeneration(gen)) return@post
                try {
                    lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 0L, 0f, tempListener, Looper.getMainLooper())
                } catch (_: Exception) {
                }
                try {
                    lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0L, 0f, tempListener, Looper.getMainLooper())
                } catch (_: Exception) {
                }
            }
            latch.await(10, java.util.concurrent.TimeUnit.SECONDS)
            mainHandler.post {
                try {
                    lm.removeUpdates(tempListener)
                } catch (_: Exception) {
                }
            }
            origin = freshLoc
        }
        return origin
    }

    private fun startRouteWithCoordinates(
        lm: LocationManager,
        origin: Location,
        destLat: Double,
        destLon: Double,
        destLabel: String,
        gen: Long
    ) {
        val route = fetchOsrmRoute(origin.latitude, origin.longitude, destLat, destLon)
        synchronized(stateLock) {
            if (gen != routeGeneration) return
            if (route.steps.isEmpty()) {
                AtherBleService.log("Nav: OSRM returned no route")
                currentInstruction = "Route fetch failed"
                currentSummary = ""
                notifyUi()
                return
            }

            activeDestLat = destLat
            activeDestLon = destLon
            activeDestLabel = destLabel
            installRouteLocked(route)
            isRerouting = false
            lastSentAt = 0L
            lastSentTbtKey = ""
            rideStartedAtMs = System.currentTimeMillis()
            lastTrafficRefreshAtMs = rideStartedAtMs
            rideTotalDistM = route.steps.sumOf { it.distanceMeters }
            routeTracker.reset()
            isNavigating = true
            locationManager = lm
        }

        mainHandler.post {
            val active = synchronized(stateLock) { isNavigating && gen == routeGeneration }
            if (!active) return@post
            val svc = AtherBleService.instance
            if (svc != null) {
                try {
                    val pm = svc.getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
                    if (pm != null && wakeLock == null) {
                        wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "Pillion:NavWakeLock").apply {
                            setReferenceCounted(false)
                            acquire(4 * 60 * 60 * 1000L) // 4h safety cap
                        }
                    }
                } catch (_: Exception) {
                }
            }
            if (svc != null && AtherBleService.isScooterConnected) {
                val initData = org.json.JSONObject().apply {
                    put("i", 0)
                    put("state", 1)
                }
                svc.enqueue(6, initData)
                mainHandler.postDelayed({
                    val stillActive = synchronized(stateLock) { isNavigating && gen == routeGeneration }
                    if (stillActive) {
                        updateProgress(origin)
                    }
                }, 350L)
            } else {
                updateProgress(origin)
            }
            try {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 2f, locationListener, Looper.getMainLooper())
            } catch (_: Exception) {
            }
            try {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000L, 15f, locationListener, Looper.getMainLooper())
            } catch (_: Exception) {
            }
        }
        AtherBleService.log("Nav started ($destLabel): ${route.steps.size} steps, ${route.polyline.size} pts. You can close Maps!")
    }

    fun stopNavigation() = stopNavigationInternal(sendClearPacket = true, shutdownTts = true)

    private fun stopNavigationInternal(sendClearPacket: Boolean, shutdownTts: Boolean = true) {
        val wasNavigating = synchronized(stateLock) {
            currentInstruction = ""
            currentSummary = ""
            resetRouteStateLocked()
        }
        if (wasNavigating) {
            val hadBanner = lastBannerOverride != null
            lastBannerOverride = null
            isNavBannerOverrideActive = false
            val svc = AtherBleService.instance
            if (svc != null) {
                val durMin = (((System.currentTimeMillis() - rideStartedAtMs).coerceAtLeast(60_000L)) / 60_000L).toInt()
                RideHistoryStore.recordRide(svc, activeDestLabel, rideTotalDistM, durMin)
            }
            if (sendClearPacket && svc != null && AtherBleService.isScooterConnected) {
                val stopData = org.json.JSONObject().apply {
                    put("i", 0)
                    put("state", 0)
                }
                svc.enqueue(6, stopData)
                if (hadBanner) {
                    AtherNotificationListener.syncCurrentMedia()
                }
            }
            if (shutdownTts) {
                VoiceAlertManager.shutdown()
            }
            AtherBleService.log("Nav stopped (GPS released)")
        }
        notifyUi()
    }

    fun onScooterReconnected() {
        val loc = lastSentLocation
        val shouldResync = synchronized(stateLock) {
            if (!isNavigating || steps.isEmpty()) {
                false
            } else {
                lastSentTbtKey = ""
                lastSentAt = 0L
                lastBannerOverride = null
                isNavBannerOverrideActive = false
                true
            }
        }
        if (!shouldResync) return
        val svc = AtherBleService.instance ?: return
        if (!AtherBleService.isScooterConnected) return
        AtherBleService.log("Nav: re-syncing active route to scooter after reconnect...")
        val initData = org.json.JSONObject().apply {
            put("i", 0)
            put("state", 1)
        }
        svc.enqueue(6, initData)
        if (loc != null) {
            mainHandler.postDelayed({
                if (isNavigating && AtherBleService.isScooterConnected) {
                    updateProgress(loc)
                }
            }, 350)
        }
    }

    @Volatile
    private var lastGpsFixAtMs = 0L

    private fun updateProgress(loc: Location) {
        val now = System.currentTimeMillis()
        if (loc.provider == LocationManager.GPS_PROVIDER) {
            lastGpsFixAtMs = now
        } else if (loc.provider == LocationManager.NETWORK_PROVIDER && now - lastGpsFixAtMs < 10_000L) {
            // Ignore noisy cell/Wi-Fi jumps when fresh GPS fixes are arriving
            return
        }
        val accOk = !loc.hasAccuracy() || loc.accuracy <= 40f
        val highAccOk = !loc.hasAccuracy() || loc.accuracy <= 25f
        val isMoving = !loc.hasSpeed() || loc.speed >= 2.0f
        if (accOk) {
            lastSentLocation = loc
        }

        val gen: Long
        val snapshotSteps: List<NavStep>
        val snapshotPolyline: List<LatLon>
        val snap: RouteProgressMath.ProgressSnapshot
        val movingBackward: Boolean
        synchronized(stateLock) {
            if (!isNavigating || steps.isEmpty()) return
            snap = RouteProgressMath.computeProgress(
                lat = loc.latitude,
                lon = loc.longitude,
                stepPoints = stepPoints,
                stepIcons = stepIcons,
                polyline = routePolyline,
                cumArc = routeCumArc,
                stepArcMeters = stepArcMeters,
                currentStepIdx = stepIdx,
                accOk = accOk,
                lastSegmentIndex = lastSegmentIndex
            )
            stepIdx = snap.stepIdx
            lastSegmentIndex = snap.segmentIndex
            if (highAccOk && isMoving && snap.crossTrackMeters <= 45.0) {
                if (snap.riderArcMeters > maxRiderArcMeters) {
                    maxRiderArcMeters = snap.riderArcMeters
                    consecutiveBackwardCount = 0
                }
                val backwardNow = snap.riderArcMeters + 50.0 < maxRiderArcMeters
                val cooldownDone = now - lastBackwardRerouteAtMs >= 20_000L
                if (backwardNow && cooldownDone) {
                    consecutiveBackwardCount++
                    if (consecutiveBackwardCount >= 2) {
                        consecutiveBackwardCount = 0
                        lastBackwardRerouteAtMs = now
                        movingBackward = true
                    } else {
                        movingBackward = false
                    }
                } else {
                    if (!backwardNow) consecutiveBackwardCount = 0
                    movingBackward = false
                }
            } else {
                movingBackward = false
            }
            gen = routeGeneration
            snapshotSteps = steps
            snapshotPolyline = routePolyline
        }

        val current = snapshotSteps[snap.stepIdx]
        val next = snapshotSteps[snap.nextStepIdx]
        val distToTurn = snap.distToTurnMeters
        val roundedDistToTurn = DashFormatter.roundAtherDistance(distToTurn)
        val remDist = snap.remainingMeters

        var remSec = if (current.distanceMeters > 0) {
            current.durationSec * (distToTurn.toDouble() / current.distanceMeters.toDouble()).coerceIn(0.0, 1.0)
        } else {
            current.durationSec
        }
        for (i in snap.nextStepIdx until snapshotSteps.size) {
            remSec += snapshotSteps[i].durationSec
        }
        val effectiveSec = when {
            usingLiveTraffic && remSec > 0.0 -> remSec
            else -> maxOf(remSec * 1.65, remDist / 7.5)
        }
        val etaMin = ceil(effectiveSec / 60.0).toInt().coerceAtLeast(1)

        if (snap.isArrived) {
            AtherBleService.log("Nav: Arrived at destination!")
            appContext?.let { VoiceAlertManager.speakArrival(it, activeDestLabel) }
            val svc = AtherBleService.instance
            if (svc != null && AtherBleService.isScooterConnected) {
                svc.enqueue(6, AtherBleProtocol.buildTbtData(2, 0, 0, 0, 0))
                svc.enqueue(2, AtherBleProtocol.buildMediaData("ARRIVED", "", true, 100f, 1f))
                mainHandler.postDelayed({
                    if (!isNavigating && AtherBleService.isScooterConnected) {
                        val stopData = org.json.JSONObject().apply {
                            put("i", 0)
                            put("state", 0)
                        }
                        svc.enqueue(6, stopData)
                        AtherNotificationListener.syncCurrentMedia()
                    }
                    if (!isNavigating) {
                        VoiceAlertManager.shutdown()
                    }
                }, 6000L)
            } else {
                mainHandler.postDelayed({ if (!isNavigating) VoiceAlertManager.shutdown() }, 6000L)
            }
            stopNavigationInternal(sendClearPacket = false, shutdownTts = false)
            return
        }
        var rerouteTarget: Triple<Long, Double, Double>? = null
        var rerouteLabel = ""
        val reroutingActive: Boolean
        synchronized(stateLock) {
            if (!isNavigating || gen != routeGeneration) return
            val accuracy = if (loc.hasAccuracy()) loc.accuracy else null
            val decision = routeTracker.evaluateLocation(
                lat = loc.latitude,
                lon = loc.longitude,
                accuracyMeters = accuracy,
                nowMs = now,
                polyline = snapshotPolyline,
                isRerouting = isRerouting
            )
            val dLat = activeDestLat
            val dLon = activeDestLon
            if ((decision == RerouteDecision.TRIGGER_REROUTE || movingBackward) && dLat != null && dLon != null && !isRerouting) {
                isRerouting = true
                rerouteTarget = Triple(routeGeneration, dLat, dLon)
                rerouteLabel = activeDestLabel
            }
            reroutingActive = isRerouting
        }

        val target = rerouteTarget
        if (target != null) {
            launchReroute(loc, target.first, target.second, target.third, rerouteLabel)
            return
        }
        if (reroutingActive) {
            return
        }

        val refreshTarget: Triple<Long, Double, Double>? = synchronized(stateLock) {
            val dLat = activeDestLat
            val dLon = activeDestLon
            if (isNavigating && gen == routeGeneration && usingLiveTraffic &&
                dLat != null && dLon != null && now - lastTrafficRefreshAtMs >= 180_000L
            ) {
                lastTrafficRefreshAtMs = now
                Triple(gen, dLat, dLon)
            } else {
                null
            }
        }
        if (refreshTarget != null) {
            refreshTomTomTraffic(loc, refreshTarget.first, refreshTarget.second, refreshTarget.third)
        }

        currentInstruction = "${next.instruction} (${roundedDistToTurn}m)"
        currentSummary = "ETA ${etaMin}m • ${String.format(Locale.US, "%.1f", remDist / 1000f)} km left"
        currentIconId = snap.displayIcon
        currentDistMeters = roundedDistToTurn
        currentEtaMin = etaMin
        notifyUi()
        appContext?.let {
            VoiceAlertManager.onNavProgress(
                context = it,
                instruction = next.instruction,
                distanceMeters = roundedDistToTurn,
                speedMps = loc.speed,
                hasSpeed = loc.hasSpeed()
            )
        }

        val iconToSend = snap.displayIcon
        val tbtKey = "$iconToSend|$roundedDistToTurn|$etaMin|${DashFormatter.roundAtherDistance(remDist)}|${next.exit}"
        val shouldSendBle = synchronized(stateLock) {
            if (!isNavigating || gen != routeGeneration) {
                false
            } else if (tbtKey != lastSentTbtKey && now - lastSentAt >= 1500L) {
                lastSentAt = now
                lastSentTbtKey = tbtKey
                true
            } else if (now - lastSentAt >= 10_000L) {
                lastSentAt = now
                lastSentTbtKey = tbtKey
                true
            } else {
                false
            }
        }
        if (shouldSendBle) {
            val svc = AtherBleService.instance
            if (svc != null && AtherBleService.isScooterConnected) {
                svc.enqueue(6, AtherBleProtocol.buildTbtData(iconToSend, roundedDistToTurn, etaMin, remDist, next.exit))
                val bannerEnabled = appContext?.let { ExperimentalPrefs.isNavBannerMusicEnabled(it) } ?: true
                val banner = if (bannerEnabled) {
                    DashFormatter.formatNavMusicBanner(iconToSend, next.exit, roundedDistToTurn, next.instruction)
                } else {
                    null
                }
                if (banner != null) {
                    if (banner != lastBannerOverride) {
                        lastBannerOverride = banner
                        isNavBannerOverrideActive = true
                        svc.enqueue(2, AtherBleProtocol.buildMediaData(banner, "", true, 100f, 1f))
                    }
                } else if (lastBannerOverride != null) {
                    lastBannerOverride = null
                    isNavBannerOverrideActive = false
                    AtherNotificationListener.syncCurrentMedia()
                }
            }
        }
    }

    private fun launchReroute(
        originLoc: Location,
        gen: Long,
        destLat: Double,
        destLon: Double,
        destLabel: String
    ) {
        AtherBleService.log("Nav: Off route — rerouting to ${destLabel.ifBlank { "destination" }}...")
        currentInstruction = "Off route — rerouting..."
        currentSummary = "Recalculating to ${destLabel.ifBlank { "destination" }}"
        currentIconId = 3
        val svc = AtherBleService.instance
        if (svc != null && AtherBleService.isScooterConnected) {
            svc.enqueue(6, AtherBleProtocol.buildTbtData(3, 0, 0, 0, 0))
        }
        notifyUi()

        thread(name = "AtherReroute") {
            try {
                val route = fetchOsrmRoute(originLoc.latitude, originLoc.longitude, destLat, destLon)
                synchronized(stateLock) {
                    if (!isNavigating || gen != routeGeneration) return@thread
                    if (route.steps.isEmpty()) {
                        isRerouting = false
                        currentSummary = "No internet / route — keeping current path"
                        AtherBleService.log("Nav: Reroute returned empty steps, keeping current route")
                        notifyUi()
                        return@thread
                    }
                    installRouteLocked(route)
                    isRerouting = false
                    lastSentAt = 0L
                    lastSentTbtKey = ""
                    lastBannerOverride = null
                    isNavBannerOverrideActive = false
                }
                AtherBleService.log("Nav: Rerouted (${route.steps.size} steps, ${route.polyline.size} pts)")
                mainHandler.post {
                    val active = synchronized(stateLock) { isNavigating && gen == routeGeneration }
                    if (active) {
                        updateProgress(lastSentLocation ?: originLoc)
                    }
                }
            } catch (e: Exception) {
                synchronized(stateLock) {
                    if (gen == routeGeneration) {
                        isRerouting = false
                        currentSummary = "No internet — keeping current route"
                    }
                }
                notifyUi()
                AtherBleService.log("Nav reroute error: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    private fun refreshTomTomTraffic(
        originLoc: Location,
        gen: Long,
        destLat: Double,
        destLon: Double
    ) {
        val ttKey = AtherBleService.instance
            ?.getSharedPreferences("ather_companion", Context.MODE_PRIVATE)
            ?.getString("tomtom_api_key", "")
            ?.trim()
            .orEmpty()
        if (ttKey.isEmpty()) return
        thread(name = "AtherTrafficRefresh", isDaemon = true) {
            val route = fetchTomTomRoute(originLoc.latitude, originLoc.longitude, destLat, destLon, ttKey)
                ?: return@thread
            synchronized(stateLock) {
                if (!isNavigating || gen != routeGeneration || isRerouting) return@thread
                installRouteLocked(route)
                lastSentTbtKey = ""
            }
            AtherBleService.log("Nav: TomTom live traffic & ETA refreshed")
            mainHandler.post {
                val active = synchronized(stateLock) { isNavigating && gen == routeGeneration }
                if (active) updateProgress(lastSentLocation ?: originLoc)
            }
        }
    }

    private fun resolveDestination(input: String, origin: Location?): Pair<Double, Double>? {
        var text = input.trim()

        // 1. Follow Google Maps short link redirect (maps.app.goo.gl / goo.gl) + inspect HTML
        val urlMatch = Regex("""https?://\S+""").find(text)
        if (urlMatch != null) {
            text = expandUrl(urlMatch.value)
        }

        // 2. Extract coordinates from URL/text
        val patterns = listOf(
            Regex("""!3d(-?\d+\.\d+)!4d(-?\d+\.\d+)"""),
            Regex("""@(-?\d+\.\d+),(-?\d+\.\d+)"""),
            Regex("""(?:geo:|q=|ll=|center=)(-?\d+\.\d+)(?:,|%2C)(-?\d+\.\d+)"""),
            Regex("""(-?\d+\.\d+)\s*,\s*(-?\d+\.\d+)""")
        )
        for (p in patterns) {
            val m = p.find(text)
            if (m != null) {
                val lat = m.groupValues[1].toDoubleOrNull()
                val lon = m.groupValues[2].toDoubleOrNull()
                if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    return lat to lon
                }
            }
        }

        // 3. Extract clean place query from Maps URL or raw text
        val placeMatch = Regex("""/maps/place/([^/]+)""").find(text)
        val rawQuery = when {
            placeMatch != null -> java.net.URLDecoder.decode(placeMatch.groupValues[1], "UTF-8").replace('+', ' ')
            text.contains("?q=") -> java.net.URLDecoder.decode(text.substringAfter("?q=").substringBefore("&"), "UTF-8").replace('+', ' ')
            else -> input.lines().firstOrNull { !it.trim().startsWith("http") && it.isNotBlank() }?.trim() ?: input.trim()
        }
        if (rawQuery.isBlank()) return null

        // 4. Try ArcGIS World Geocoder (best POI coverage for malls/shops/colleges)
        try {
            val encoded = URLEncoder.encode(rawQuery, "UTF-8")
            val locParam = if (origin != null) "&location=${origin.longitude},${origin.latitude}" else ""
            val url = "https://geocode.arcgis.com/arcgis/rest/services/World/GeocodeServer/findAddressCandidates?SingleLine=$encoded$locParam&f=json&maxLocations=1"
            var conn: HttpURLConnection? = null
            val body = try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "AtherCompanion/2.0")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                conn.inputStream.bufferedReader().readText()
            } finally {
                conn?.disconnect()
            }
            val cands = JSONObject(body).optJSONArray("candidates")
            if (cands != null && cands.length() > 0) {
                val c = cands.getJSONObject(0)
                val loc = c.getJSONObject("location")
                val lat = loc.getDouble("y")
                val lon = loc.getDouble("x")
                AtherBleService.log("Nav (ArcGIS): ${c.optString("address")} ($lat, $lon)")
                return lat to lon
            }
        } catch (e: Exception) {
            AtherBleService.log("ArcGIS err: ${e.message}")
        }

        // 5. Try Photon (OSM fuzzy + location-biased search)
        try {
            val encoded = URLEncoder.encode(rawQuery, "UTF-8")
            val bias = if (origin != null) "&lat=${origin.latitude}&lon=${origin.longitude}" else ""
            var conn: HttpURLConnection? = null
            val body = try {
                conn = (URL("https://photon.komoot.io/api/?q=$encoded$bias&limit=1").openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "AtherCompanion/2.0")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                conn.inputStream.bufferedReader().readText()
            } finally {
                conn?.disconnect()
            }
            val features = JSONObject(body).optJSONArray("features")
            if (features != null && features.length() > 0) {
                val coords = features.getJSONObject(0).getJSONObject("geometry").getJSONArray("coordinates")
                return coords.getDouble(1) to coords.getDouble(0)
            }
        } catch (_: Exception) {
        }

        // 6. Fallback: Nominatim text search
        return try {
            val encoded = URLEncoder.encode(rawQuery, "UTF-8")
            var conn: HttpURLConnection? = null
            val body = try {
                conn = (URL("https://nominatim.openstreetmap.org/search?q=$encoded&format=json&limit=1").openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "AtherCompanion/2.0")
                    connectTimeout = 8000
                    readTimeout = 8000
                }
                conn.inputStream.bufferedReader().readText()
            } finally {
                conn?.disconnect()
            }
            val arr = org.json.JSONArray(body)
            if (arr.length() == 0) null else arr.getJSONObject(0).let { it.getDouble("lat") to it.getDouble("lon") }
        } catch (_: Exception) {
            null
        }
    }

    private fun expandUrl(shortUrl: String): String {
        var current = shortUrl
        repeat(6) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(current).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36")
                    connectTimeout = 7000
                    readTimeout = 7000
                }
                val code = conn.responseCode
                val loc = conn.getHeaderField("Location")
                if (code in 300..399 && !loc.isNullOrBlank()) {
                    current = loc
                } else {
                    val body = try {
                        conn.inputStream.bufferedReader().readText()
                    } catch (_: Exception) {
                        ""
                    }
                    val coordInHtml = Regex("""(!3d-?\d+\.\d+!4d-?\d+\.\d+|@-?\d+\.\d+,-?\d+\.\d+|center=-?\d+\.\d+(?:,|%2C)-?\d+\.\d+)""").find(body)
                    return if (coordInHtml != null) "$current ${coordInHtml.value}" else current
                }
            } finally {
                conn?.disconnect()
            }
        }
        return current
    }

    private fun fetchTomTomRoute(lat1: Double, lon1: Double, lat2: Double, lon2: Double, apiKey: String): OsrmRouteResult? {
        var conn: HttpURLConnection? = null
        return try {
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val url = "https://api.tomtom.com/routing/1/calculateRoute/$lat1,$lon1:$lat2,$lon2/json?key=$encodedKey&traffic=true&travelMode=motorcycle&instructionsType=tagged&language=en-GB"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "Pillion-Android/2.0")
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode != 200) return null
            val root = JSONObject(conn.inputStream.bufferedReader().readText())
            val route0 = root.optJSONArray("routes")?.optJSONObject(0) ?: return null
            val leg0 = route0.optJSONArray("legs")?.optJSONObject(0) ?: return null

            val polyline = mutableListOf<LatLon>()
            val pts = leg0.optJSONArray("points")
            if (pts != null) {
                for (i in 0 until pts.length()) {
                    val p = pts.optJSONObject(i) ?: continue
                    val lat = p.optDouble("latitude", Double.NaN)
                    val lon = p.optDouble("longitude", Double.NaN)
                    if (lat.isFinite() && lon.isFinite()) polyline += LatLon(lat, lon)
                }
            }

            val summary = route0.optJSONObject("summary")
            val totalSummaryLen = summary?.optInt("lengthInMeters", 0) ?: 0
            val totalSummaryTime = summary?.optInt("travelTimeInSeconds", 0) ?: 0

            val instrs = route0.optJSONObject("guidance")?.optJSONArray("instructions") ?: return null
            val outSteps = mutableListOf<NavStep>()
            for (i in 0 until instrs.length()) {
                val ins = instrs.optJSONObject(i) ?: continue
                val pt = ins.optJSONObject("point") ?: continue
                val lat = pt.optDouble("latitude", Double.NaN)
                val lon = pt.optDouble("longitude", Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue

                val nextIns = if (i + 1 < instrs.length()) instrs.optJSONObject(i + 1) else null
                val curOffset = ins.optInt("routeOffsetInMeters", 0)
                val nextOffset = nextIns?.optInt("routeOffsetInMeters", totalSummaryLen.coerceAtLeast(curOffset)) ?: curOffset
                val stepDist = (nextOffset - curOffset).coerceAtLeast(0)

                val curTime = ins.optInt("travelTimeInSeconds", 0)
                val nextTime = nextIns?.optInt("travelTimeInSeconds", curTime) ?: curTime
                val rawDur = (nextTime - curTime).coerceAtLeast(0).toDouble()
                val stepDur = if (rawDur > 0.0 || totalSummaryLen <= 0 || totalSummaryTime <= 0 || stepDist <= 0) {
                    rawDur
                } else {
                    totalSummaryTime * (stepDist.toDouble() / totalSummaryLen.toDouble())
                }

                val man = ins.optString("maneuver", "")
                val exit = ins.optInt("roundaboutExitNumber", 0).coerceIn(0, 7)
                val msg = ins.optString("message", man).replace(Regex("<[^>]+>"), "").trim()
                val icon = mapTomTomManeuver(man)
                outSteps += NavStep(lat, lon, icon, exit, stepDist, stepDur, msg)
            }
            if (outSteps.isEmpty()) null else OsrmRouteResult(outSteps, if (polyline.isNotEmpty()) polyline else outSteps.map { LatLon(it.lat, it.lon) })
        } catch (e: Exception) {
            AtherBleService.log("TomTom fallback to OSRM: ${e.message}")
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun mapTomTomManeuver(man: String): Int = when (man) {
        "ARRIVE", "ARRIVE_LEFT", "ARRIVE_RIGHT" -> 2
        "ROUNDABOUT_LEFT" -> 13
        "ROUNDABOUT_RIGHT" -> 14
        "ROUNDABOUT_CROSS", "ROUNDABOUT_BACK", "EXIT_ROUNDABOUT" -> 12
        "TURN_LEFT" -> 10
        "TURN_RIGHT" -> 11
        "KEEP_LEFT", "BEAR_LEFT" -> 17
        "KEEP_RIGHT", "BEAR_RIGHT" -> 18
        "SHARP_LEFT" -> 19
        "SHARP_RIGHT" -> 20
        "FORK_LEFT" -> 21
        "FORK_RIGHT" -> 22
        "MAKE_UTURN" -> 15
        "TAKE_EXIT", "MOTORWAY_EXIT_LEFT" -> 23
        "MOTORWAY_EXIT_RIGHT" -> 24
        "MERGE", "ENTER_MOTORWAY", "ENTER_FREEWAY" -> 25
        else -> 9
    }

    private fun fetchOsrmRoute(lat1: Double, lon1: Double, lat2: Double, lon2: Double): OsrmRouteResult {
        val ttKey = AtherBleService.instance
            ?.getSharedPreferences("ather_companion", Context.MODE_PRIVATE)
            ?.getString("tomtom_api_key", "")
            ?.trim()
            .orEmpty()
        if (ttKey.isNotEmpty()) {
            val ttRoute = fetchTomTomRoute(lat1, lon1, lat2, lon2, ttKey)
            if (ttRoute != null) {
                usingLiveTraffic = true
                AtherBleService.log("Nav: TomTom live-traffic route ready")
                return ttRoute
            }
        }
        usingLiveTraffic = false
        val urls = listOf(
            "https://router.project-osrm.org/route/v1/driving/$lon1,$lat1;$lon2,$lat2?steps=true&overview=full&geometries=geojson",
            "https://routing.openstreetmap.de/routed-car/route/v1/driving/$lon1,$lat1;$lon2,$lat2?steps=true&overview=full&geometries=geojson"
        )
        var json: JSONObject? = null
        var lastErr: Exception? = null
        for (url in urls) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "AtherCompanion/2.0")
                    connectTimeout = 10000
                    readTimeout = 10000
                }
                json = JSONObject(conn.inputStream.bufferedReader().readText())
                break
            } catch (e: Exception) {
                lastErr = e
                AtherBleService.log("OSRM try failed ($url): ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                conn?.disconnect()
            }
        }
        if (json == null) throw (lastErr ?: RuntimeException("All routing servers failed"))
        val routes = json.optJSONArray("routes") ?: return OsrmRouteResult(emptyList(), emptyList())
        if (routes.length() == 0) return OsrmRouteResult(emptyList(), emptyList())

        val route0 = routes.getJSONObject(0)
        val legs = route0.getJSONArray("legs")
        val outSteps = mutableListOf<NavStep>()
        for (l in 0 until legs.length()) {
            val stepsArr = legs.getJSONObject(l).getJSONArray("steps")
            for (s in 0 until stepsArr.length()) {
                val st = stepsArr.getJSONObject(s)
                val man = st.getJSONObject("maneuver")
                val locArr = man.getJSONArray("location")
                val lon = locArr.getDouble(0)
                val lat = locArr.getDouble(1)
                val type = man.optString("type", "")
                val mod = man.optString("modifier", "")
                val exit = man.optInt("exit", 0).coerceIn(0, 7)
                val dist = st.optDouble("distance", 0.0).toInt()
                val dur = st.optDouble("duration", 0.0)
                val name = st.optString("name", "").ifBlank { type }
                val icon = mapOsrmManeuver(type, mod)
                outSteps += NavStep(lat, lon, icon, exit, dist, dur, "$type $mod $name".trim())
            }
        }
        if (outSteps.isEmpty()) return OsrmRouteResult(emptyList(), emptyList())

        val polyline = mutableListOf<LatLon>()
        val coordsArr = route0.optJSONObject("geometry")?.optJSONArray("coordinates")
        if (coordsArr != null) {
            for (i in 0 until coordsArr.length()) {
                val coord = coordsArr.optJSONArray(i) ?: continue
                if (coord.length() < 2) continue
                val lon = coord.optDouble(0, Double.NaN)
                val lat = coord.optDouble(1, Double.NaN)
                if (lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    polyline += LatLon(lat, lon)
                }
            }
        }

        val finalPolyline = if (polyline.isNotEmpty()) {
            polyline
        } else {
            outSteps.map { LatLon(it.lat, it.lon) }
        }
        return OsrmRouteResult(outSteps, finalPolyline)
    }

    private fun mapOsrmManeuver(type: String, mod: String): Int = when {
        type == "arrive" -> 2
        type == "roundabout" || type == "rotary" || type == "exit roundabout" -> when {
            mod.contains("left") -> 13
            mod.contains("right") -> 14
            else -> 12
        }
        type == "fork" -> when {
            mod.contains("left") -> 21
            mod.contains("right") -> 22
            else -> 9
        }
        type == "off ramp" || type == "on ramp" -> when {
            mod.contains("left") -> 23
            mod.contains("right") -> 24
            else -> 9
        }
        type == "merge" -> 25
        mod == "uturn" -> 15
        mod == "sharp left" -> 19
        mod == "sharp right" -> 20
        mod == "slight left" -> 17
        mod == "slight right" -> 18
        mod == "left" -> 10
        mod == "right" -> 11
        else -> 9
    }

    /**
     * Searches ArcGIS and Photon for up to [limit] matching places within India.
     * Prioritizes a ~50 km local box around [biasLat],[biasLon] first so nearby
     * Pune/city results are never crowded out by matches 1000+ km away.
     */
    fun searchCandidates(
        query: String,
        biasLat: Double? = null,
        biasLon: Double? = null,
        limit: Int = 5,
        allowTomTom: Boolean = false
    ): List<PlaceCandidate> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()

        if (allowTomTom) {
            val ttKey = AtherBleService.instance
                ?.getSharedPreferences("ather_companion", Context.MODE_PRIVATE)
                ?.getString("tomtom_api_key", "")
                ?.trim()
                .orEmpty()
            if (ttKey.isNotEmpty()) {
                val ttHits = queryTomTomSearch(q, biasLat, biasLon, limit, ttKey)
                if (ttHits.isNotEmpty()) {
                    return if (biasLat != null && biasLon != null) {
                        rankAndFormat(ttHits, biasLat, biasLon, limit)
                    } else {
                        ttHits.take(limit)
                    }
                }
            }
        }

        val gmapHits = queryGoogleMapsTbm(q, biasLat, biasLon, limit)
        if (gmapHits.isNotEmpty()) {
            return if (biasLat != null && biasLon != null) {
                rankAndFormat(gmapHits, biasLat, biasLon, limit)
            } else {
                gmapHits.take(limit)
            }
        }

        if (biasLat != null && biasLon != null) {
            val delta = 0.45 // ~50 km radius
            val minLat = MapTileMath.clampIndiaLat(biasLat - delta)
            val maxLat = MapTileMath.clampIndiaLat(biasLat + delta)
            val minLon = MapTileMath.clampIndiaLon(biasLon - delta)
            val maxLon = MapTileMath.clampIndiaLon(biasLon + delta)

            val local = queryArcGisAndPhoton(q, biasLat, biasLon, minLat, minLon, maxLat, maxLon, fetchLimit = 10)
            if (local.isNotEmpty()) {
                return rankAndFormat(local, biasLat, biasLon, limit)
            }

            // Token fallback within the SAME 50 km local box (e.g. "city engineering college" -> "city college", "city")
            val words = q.split(Regex("\\s+")).filter { it.length >= 2 }
            if (words.size >= 2) {
                val subQueries = linkedSetOf(
                    "${words.first()} ${words.last()}",
                    words.take(2).joinToString(" "),
                    words.first()
                )
                val tokenHits = mutableListOf<PlaceCandidate>()
                for (sq in subQueries) {
                    val hits = queryArcGisAndPhoton(sq, biasLat, biasLon, minLat, minLon, maxLat, maxLon, fetchLimit = 6)
                    for (h in hits) {
                        val dup = tokenHits.any { kotlin.math.abs(it.lat - h.lat) < 0.0005 && kotlin.math.abs(it.lon - h.lon) < 0.0005 }
                        if (!dup) tokenHits += h
                    }
                    if (tokenHits.size >= limit) break
                }
                if (tokenHits.isNotEmpty()) {
                    return rankAndFormat(tokenHits, biasLat, biasLon, limit)
                }
            }
        }

        val indiaWide = queryArcGisAndPhoton(
            q,
            biasLat,
            biasLon,
            MapTileMath.INDIA_MIN_LAT,
            MapTileMath.INDIA_MIN_LON,
            MapTileMath.INDIA_MAX_LAT,
            MapTileMath.INDIA_MAX_LON,
            fetchLimit = 10
        )
        return if (biasLat != null && biasLon != null) {
            rankAndFormat(indiaWide, biasLat, biasLon, limit)
        } else {
            indiaWide.take(limit)
        }
    }

    private fun rankAndFormat(
        raw: List<PlaceCandidate>,
        biasLat: Double,
        biasLon: Double,
        limit: Int
    ): List<PlaceCandidate> {
        fun distM(lat: Double, lon: Double): Float {
            val out = FloatArray(1)
            Location.distanceBetween(biasLat, biasLon, lat, lon, out)
            return out[0]
        }
        return raw
            .sortedBy { distM(it.lat, it.lon) }
            .take(limit)
            .map { c ->
                val m = distM(c.lat, c.lon)
                val distStr = if (m < 1000f) "${m.toInt()} m" else String.format(Locale.US, "%.1f km", m / 1000f)
                c.copy(label = "${c.label} ($distStr)")
            }
    }

    private fun queryArcGisAndPhoton(
        q: String,
        biasLat: Double?,
        biasLon: Double?,
        minLat: Double,
        minLon: Double,
        maxLat: Double,
        maxLon: Double,
        fetchLimit: Int
    ): List<PlaceCandidate> {
        val results = mutableListOf<PlaceCandidate>()
        val encoded = URLEncoder.encode(q, "UTF-8")

        // 1. ArcGIS World Geocoder
        try {
            val locParam = if (biasLat != null && biasLon != null) "&location=$biasLon,$biasLat" else ""
            val extent = "&searchExtent=$minLon,$minLat,$maxLon,$maxLat"
            val url = "https://geocode.arcgis.com/arcgis/rest/services/World/GeocodeServer/findAddressCandidates?SingleLine=$encoded$locParam$extent&countryCode=IND&outFields=Place_addr,City,Region&f=json&maxLocations=$fetchLimit"
            var conn: HttpURLConnection? = null
            val body = try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "Pillion-Android/2.0")
                    connectTimeout = 4500
                    readTimeout = 4500
                }
                conn.inputStream.bufferedReader().readText()
            } finally {
                conn?.disconnect()
            }
            val cands = JSONObject(body).optJSONArray("candidates")
            if (cands != null) {
                for (i in 0 until cands.length()) {
                    val c = cands.optJSONObject(i) ?: continue
                    val loc = c.optJSONObject("location") ?: continue
                    val lat = loc.optDouble("y", Double.NaN)
                    val lon = loc.optDouble("x", Double.NaN)
                    val addr = c.optString("address", "").trim()
                    val attrs = c.optJSONObject("attributes")
                    val placeAddr = attrs?.optString("Place_addr", "")?.trim().orEmpty()
                    val city = attrs?.optString("City", "")?.trim().orEmpty()
                    val region = attrs?.optString("Region", "")?.trim().orEmpty()
                    val fullDetail = listOf(placeAddr, city, region)
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .joinToString(", ")
                        .ifEmpty { addr }
                    if (lat.isFinite() && lon.isFinite() &&
                        lat in minLat..maxLat &&
                        lon in minLon..maxLon &&
                        addr.isNotEmpty()
                    ) {
                        val label = addr.substringBefore(",").take(28).trim().ifEmpty { addr.take(28) }
                        results += PlaceCandidate(label, fullDetail, lat, lon)
                    }
                }
            }
        } catch (_: Exception) {
        }

        // 2. Photon (OSM)
        try {
            val bias = if (biasLat != null && biasLon != null) "&lat=$biasLat&lon=$biasLon" else ""
            val bbox = "&bbox=$minLon,$minLat,$maxLon,$maxLat"
            var conn: HttpURLConnection? = null
            val body = try {
                conn = (URL("https://photon.komoot.io/api/?q=$encoded$bias$bbox&limit=$fetchLimit").openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "Pillion-Android/2.0")
                    connectTimeout = 4500
                    readTimeout = 4500
                }
                conn.inputStream.bufferedReader().readText()
            } finally {
                conn?.disconnect()
            }
            val feats = JSONObject(body).optJSONArray("features")
            if (feats != null) {
                for (i in 0 until feats.length()) {
                    val f = feats.optJSONObject(i) ?: continue
                    val coords = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                    if (coords.length() < 2) continue
                    val lon = coords.optDouble(0, Double.NaN)
                    val lat = coords.optDouble(1, Double.NaN)
                    if (!lat.isFinite() || !lon.isFinite()) continue
                    if (lat !in minLat..maxLat || lon !in minLon..maxLon) continue
                    val props = f.optJSONObject("properties")
                    val name = props?.optString("name", "")?.trim().orEmpty()
                    val street = props?.optString("street", "")?.trim().orEmpty()
                    val city = props?.optString("city", "")?.trim().orEmpty()
                    val state = props?.optString("state", "")?.trim().orEmpty()
                    val detail = listOf(name, street, city, state).filter { it.isNotEmpty() }.distinct().joinToString(", ")
                    val label = name.ifEmpty { street }.ifEmpty { city }.ifEmpty { "Pinned Place" }.take(28)
                    val duplicate = results.any { kotlin.math.abs(it.lat - lat) < 0.0005 && kotlin.math.abs(it.lon - lon) < 0.0005 }
                    if (!duplicate && detail.isNotEmpty()) {
                        results += PlaceCandidate(label, detail, lat, lon)
                    }
                }
            }
        } catch (_: Exception) {
        }

        return results
    }

    private fun queryGoogleMapsTbm(
        q: String,
        biasLat: Double?,
        biasLon: Double?,
        limit: Int
    ): List<PlaceCandidate> {
        val results = mutableListOf<PlaceCandidate>()
        try {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val sll = if (biasLat != null && biasLon != null) "&sll=$biasLat,$biasLon" else ""
            val url = "https://www.google.com/search?tbm=map&hl=en&gl=in&q=$encoded$sll"
            var conn: HttpURLConnection? = null
            val body = try {
                conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
                    )
                    connectTimeout = 4500
                    readTimeout = 4500
                }
                if (conn.responseCode != 200) return emptyList()
                conn.inputStream.bufferedReader().readText()
            } finally {
                conn?.disconnect()
            }

            val cleanJson = body.removePrefix(")]}'").trimStart()
            val root = org.json.JSONArray(cleanJson)
            val items = root.optJSONArray(0)?.optJSONArray(1) ?: return emptyList()
            for (i in 0 until items.length()) {
                if (results.size >= limit) break
                val entry = items.optJSONArray(i) ?: continue
                val place = entry.optJSONArray(14) ?: continue
                val coords = place.optJSONArray(9) ?: continue
                val lat = coords.optDouble(2, Double.NaN)
                val lon = coords.optDouble(3, Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                if (lat !in MapTileMath.INDIA_MIN_LAT..MapTileMath.INDIA_MAX_LAT ||
                    lon !in MapTileMath.INDIA_MIN_LON..MapTileMath.INDIA_MAX_LON
                ) continue

                val addrArr = place.optJSONArray(2)
                val addrParts = mutableListOf<String>()
                if (addrArr != null) {
                    for (j in 0 until addrArr.length()) {
                        val part = addrArr.optString(j, "").trim()
                        if (part.isNotEmpty()) addrParts += part
                    }
                }
                val detail = addrParts.joinToString(", ")
                val rawName = place.optString(11, "").trim()
                val label = rawName.ifEmpty { addrParts.firstOrNull().orEmpty() }.ifEmpty { "Pinned Place" }.take(34)
                val duplicate = results.any { kotlin.math.abs(it.lat - lat) < 0.0003 && kotlin.math.abs(it.lon - lon) < 0.0003 }
                if (!duplicate) {
                    results += PlaceCandidate(label, detail.ifEmpty { label }, lat, lon)
                }
            }
        } catch (_: Exception) {
        }
        return results
    }

    private fun queryTomTomSearch(
        q: String,
        biasLat: Double?,
        biasLon: Double?,
        limit: Int,
        apiKey: String
    ): List<PlaceCandidate> {
        val results = mutableListOf<PlaceCandidate>()
        var conn: HttpURLConnection? = null
        try {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val encodedKey = URLEncoder.encode(apiKey, "UTF-8")
            val bias = if (biasLat != null && biasLon != null) "&lat=$biasLat&lon=$biasLon" else ""
            val url = "https://api.tomtom.com/search/2/search/$encoded.json?key=$encodedKey&countrySet=IN$bias&limit=$limit&typeahead=true"
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "Pillion-Android/2.0")
                connectTimeout = 4500
                readTimeout = 4500
            }
            if (conn.responseCode != 200) return emptyList()
            val body = conn.inputStream.bufferedReader().readText()
            val arr = JSONObject(body).optJSONArray("results") ?: return emptyList()
            for (i in 0 until arr.length()) {
                val r = arr.optJSONObject(i) ?: continue
                val pos = r.optJSONObject("position") ?: continue
                val lat = pos.optDouble("lat", Double.NaN)
                val lon = pos.optDouble("lon", Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                if (lat !in MapTileMath.INDIA_MIN_LAT..MapTileMath.INDIA_MAX_LAT ||
                    lon !in MapTileMath.INDIA_MIN_LON..MapTileMath.INDIA_MAX_LON
                ) continue
                val poiName = r.optJSONObject("poi")?.optString("name", "")?.trim().orEmpty()
                val freeform = r.optJSONObject("address")?.optString("freeformAddress", "")?.trim().orEmpty()
                val label = poiName.ifEmpty { freeform.substringBefore(",") }.ifEmpty { "Pinned Place" }.take(34)
                val detail = freeform.ifEmpty { label }
                val dup = results.any { kotlin.math.abs(it.lat - lat) < 0.0003 && kotlin.math.abs(it.lon - lon) < 0.0003 }
                if (!dup) results += PlaceCandidate(label, detail, lat, lon)
            }
        } catch (_: Exception) {
        } finally {
            conn?.disconnect()
        }
        return results
    }
}
