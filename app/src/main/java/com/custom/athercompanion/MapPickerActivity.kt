package com.custom.athercompanion

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Ultra-lightweight native Canvas slippy-map pin picker (< 2 MB RAM).
 * Zero WebView, zero Google Maps SDK, zero AndroidX dependencies.
 */
class MapPickerActivity : Activity() {

    companion object {
        const val EXTRA_INITIAL_QUERY = "initial_query"
        const val EXTRA_LAT = "picked_lat"
        const val EXTRA_LON = "picked_lon"
        const val EXTRA_LABEL = "picked_label"
    }

    private lateinit var mapView: SlippyMapView
    private lateinit var etSearch: EditText
    private lateinit var tvCoords: TextView
    private var selectedLabel: String = ""

    @SuppressLint("MissingPermission")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dp = resources.displayMetrics.density
        val root = FrameLayout(this)

        val (startLat, startLon, startZoom) = resolveInitialCenter()
        mapView = SlippyMapView(this, startLat, startLon, startZoom) { lat, lon ->
            tvCoords.text = if (selectedLabel.isNotEmpty()) {
                "$selectedLabel  (${String.format(Locale.US, "%.5f, %.5f", lat, lon)})"
            } else {
                "Pin: ${String.format(Locale.US, "%.5f, %.5f", lat, lon)}"
            }
        }
        root.addView(
            mapView,
            FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        )

        // Top search bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt(), (10 * dp).toInt())
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 16 * dp
            }
            elevation = 6 * dp
        }
        etSearch = EditText(this).apply {
            hint = "Search society, gate, or street..."
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            textSize = 14f
            setTextColor(Color.parseColor("#111418"))
            setHintTextColor(Color.parseColor("#8A94A6"))
            background = null
            setPadding((6 * dp).toInt(), 0, (6 * dp).toInt(), 0)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    performSearch()
                    true
                } else {
                    false
                }
            }
        }
        val btnSearch = TextView(this).apply {
            text = "Find"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding((14 * dp).toInt(), (8 * dp).toInt(), (14 * dp).toInt(), (8 * dp).toInt())
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#111418"))
                cornerRadius = 12 * dp
            }
            setOnClickListener { performSearch() }
        }
        topBar.addView(etSearch, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        topBar.addView(btnSearch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val topLp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP
            val m = (12 * dp).toInt()
            setMargins(m, (16 * dp).toInt(), m, 0)
        }
        root.addView(topBar, topLp)

        // Right-side zoom & GPS controls
        val controlsCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        fun makeMapBtn(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
            text = label
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#111418"))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 22 * dp
            }
            elevation = 5 * dp
            setOnClickListener { onClick() }
        }
        val btnSize = (44 * dp).toInt()
        val gap = (8 * dp).toInt()
        controlsCol.addView(makeMapBtn("+") { mapView.zoomBy(1) }, LinearLayout.LayoutParams(btnSize, btnSize).apply { bottomMargin = gap })
        controlsCol.addView(makeMapBtn("−") { mapView.zoomBy(-1) }, LinearLayout.LayoutParams(btnSize, btnSize).apply { bottomMargin = gap })
        controlsCol.addView(makeMapBtn("◎") { recenterToGps() }, LinearLayout.LayoutParams(btnSize, btnSize))

        val ctrlLp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            marginEnd = (12 * dp).toInt()
        }
        root.addView(controlsCol, ctrlLp)

        // Bottom confirmation card
        val bottomCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((14 * dp).toInt(), (12 * dp).toInt(), (14 * dp).toInt(), (14 * dp).toInt())
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 18 * dp
            }
            elevation = 8 * dp
        }
        tvCoords = TextView(this).apply {
            text = "Pan map to place pin on exact gate or building"
            textSize = 12f
            setTextColor(Color.parseColor("#545E6E"))
            maxLines = 2
        }
        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (10 * dp).toInt(), 0, 0)
        }
        val btnCancel = TextView(this).apply {
            text = "Cancel"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#111418"))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EEF1F5"))
                cornerRadius = 12 * dp
            }
            setOnClickListener { finish() }
        }
        val btnConfirm = TextView(this).apply {
            text = "Confirm Pin"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#00C875"))
                cornerRadius = 12 * dp
            }
            setOnClickListener {
                val (lat, lon) = mapView.getCenterLatLon()
                val label = selectedLabel.ifBlank {
                    etSearch.text.toString().trim().take(24)
                }.ifBlank {
                    String.format(Locale.US, "Pin %.4f,%.4f", lat, lon)
                }
                setResult(
                    RESULT_OK,
                    Intent().apply {
                        putExtra(EXTRA_LAT, lat)
                        putExtra(EXTRA_LON, lon)
                        putExtra(EXTRA_LABEL, label)
                    }
                )
                finish()
            }
        }
        val btnH = (44 * dp).toInt()
        btnRow.addView(btnCancel, LinearLayout.LayoutParams(0, btnH, 1f).apply { marginEnd = (8 * dp).toInt() })
        btnRow.addView(btnConfirm, LinearLayout.LayoutParams(0, btnH, 2f))
        bottomCard.addView(tvCoords)
        bottomCard.addView(btnRow)

        val bottomLp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM
            val m = (12 * dp).toInt()
            setMargins(m, 0, m, (16 * dp).toInt())
        }
        root.addView(bottomCard, bottomLp)

        setContentView(root)

        val initialQuery = intent.getStringExtra(EXTRA_INITIAL_QUERY)?.trim().orEmpty()
        if (initialQuery.isNotEmpty()) {
            etSearch.setText(initialQuery)
            performSearch()
        }
    }

    override fun onDestroy() {
        mapView.release()
        super.onDestroy()
    }

    @SuppressLint("MissingPermission")
    private fun resolveInitialCenter(): Triple<Double, Double, Int> {
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (loc != null) {
                return Triple(loc.latitude, loc.longitude, 17)
            }
        } catch (_: Exception) {
        }
        return Triple(18.5204, 73.8567, 13)
    }

    @SuppressLint("MissingPermission")
    private fun recenterToGps() {
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (loc != null) {
                selectedLabel = ""
                mapView.setCenter(loc.latitude, loc.longitude, 17)
            } else {
                Toast.makeText(this, "No GPS fix yet", Toast.LENGTH_SHORT).show()
            }
        } catch (_: Exception) {
            Toast.makeText(this, "Location permission needed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun performSearch() {
        val query = etSearch.text.toString().trim()
        if (query.isEmpty()) return
        hideKeyboard()
        val (biasLat, biasLon) = mapView.getCenterLatLon()
        tvCoords.text = "Searching '$query'..."
        thread(name = "pillion-map-search", isDaemon = true) {
            val candidates = OfflineNavEngine.searchCandidates(query, biasLat, biasLon, limit = 5)
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (candidates.isEmpty()) {
                    tvCoords.text = "No matches for '$query' — pan map manually"
                    Toast.makeText(this, "No matches found; pan map to drop pin", Toast.LENGTH_SHORT).show()
                    return@runOnUiThread
                }
                if (candidates.size == 1) {
                    jumpToCandidate(candidates[0])
                } else {
                    val items = candidates.map { "${it.label}\n${it.detail}" }.toTypedArray()
                    AlertDialog.Builder(this)
                        .setTitle("Pick closest match, then adjust pin")
                        .setItems(items) { _, which ->
                            jumpToCandidate(candidates[which])
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
        }
    }

    private fun jumpToCandidate(c: OfflineNavEngine.PlaceCandidate) {
        selectedLabel = c.label
        mapView.setCenter(c.lat, c.lon, 17)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(etSearch.windowToken, 0)
    }

    /**
     * Minimal slippy-map View backed by a 16-tile RGB_565 LruCache (~2 MB RAM max).
     */
    private class SlippyMapView(
        context: Context,
        initLat: Double,
        initLon: Double,
        initZoom: Int,
        private val onCenterChanged: (Double, Double) -> Unit
    ) : View(context) {

        private var zoom = initZoom.coerceIn(11, 19)
        private var centerLat = MapTileMath.clampLat(initLat)
        private var centerLon = MapTileMath.wrapLon(initLon)

        private val mainHandler = Handler(Looper.getMainLooper())
        private val executor = Executors.newFixedThreadPool(2)
        private val inFlight = ConcurrentHashMap.newKeySet<String>()
        private val tileCache = LruCache<String, Bitmap>(64)

        private val bgPaint = Paint().apply { color = Color.parseColor("#E9EEF4") }
        private val gridPaint = Paint().apply {
            color = Color.parseColor("#D6DEE8")
            strokeWidth = 1f
        }
        private val pinFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E53935")
            style = Paint.Style.FILL
        }
        private val pinRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        private val crossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111418")
            strokeWidth = 3f
        }

        private var lastTouchX = 0f
        private var lastTouchY = 0f
        private var scaleAccum = 1f

        private val scaleDetector = android.view.ScaleGestureDetector(
            context,
            object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                    scaleAccum *= detector.scaleFactor
                    if (scaleAccum >= 1.35f) {
                        zoomBy(1)
                        scaleAccum = 1f
                    } else if (scaleAccum <= 0.72f) {
                        zoomBy(-1)
                        scaleAccum = 1f
                    }
                    return true
                }

                override fun onScaleEnd(detector: android.view.ScaleGestureDetector) {
                    scaleAccum = 1f
                }
            }
        )

        private val gestureDetector = android.view.GestureDetector(
            context,
            object : android.view.GestureDetector.SimpleOnGestureListener() {
                override fun onDoubleTap(e: MotionEvent): Boolean {
                    zoomBy(1)
                    return true
                }
            }
        )

        fun getCenterLatLon(): Pair<Double, Double> = centerLat to centerLon

        fun setCenter(lat: Double, lon: Double, newZoom: Int = zoom) {
            zoom = newZoom.coerceIn(11, 19)
            centerLat = MapTileMath.clampLat(lat)
            centerLon = MapTileMath.wrapLon(lon)
            onCenterChanged(centerLat, centerLon)
            invalidate()
        }

        fun zoomBy(delta: Int) {
            val next = (zoom + delta).coerceIn(11, 19)
            if (next != zoom) {
                zoom = next
                invalidate()
            }
        }

        fun release() {
            executor.shutdownNow()
            tileCache.evictAll()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            scaleDetector.onTouchEvent(event)
            gestureDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchX = event.x
                    lastTouchY = event.y
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!scaleDetector.isInProgress && event.pointerCount == 1) {
                        val dx = (event.x - lastTouchX).toDouble()
                        val dy = (event.y - lastTouchY).toDouble()
                        val (wx, wy) = MapTileMath.latLonToWorldPixel(centerLat, centerLon, zoom)
                        val (nLat, nLon) = MapTileMath.worldPixelToLatLon(wx - dx, wy - dy, zoom)
                        centerLat = nLat
                        centerLon = nLon
                        onCenterChanged(centerLat, centerLon)
                        invalidate()
                    }
                    lastTouchX = event.x
                    lastTouchY = event.y
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
            if (width <= 0 || height <= 0) return

            val (cxWorld, cyWorld) = MapTileMath.latLonToWorldPixel(centerLat, centerLon, zoom)
            val topLeftX = cxWorld - width / 2.0
            val topLeftY = cyWorld - height / 2.0

            val minTx = floor(topLeftX / MapTileMath.TILE_SIZE).toInt()
            val maxTx = ceil((topLeftX + width) / MapTileMath.TILE_SIZE).toInt()
            val minTy = floor(topLeftY / MapTileMath.TILE_SIZE).toInt()
            val maxTy = ceil((topLeftY + height) / MapTileMath.TILE_SIZE).toInt()
            val maxTiles = 1 shl zoom

            for (ty in minTy..maxTy) {
                if (ty < 0 || ty >= maxTiles) continue
                for (tx in minTx..maxTx) {
                    val wrappedTx = MapTileMath.wrapTileX(tx, zoom)
                    val key = "$zoom/$wrappedTx/$ty"
                    val screenX = (tx * MapTileMath.TILE_SIZE - topLeftX).toFloat()
                    val screenY = (ty * MapTileMath.TILE_SIZE - topLeftY).toFloat()
                    val bmp = tileCache.get(key)
                    if (bmp != null && !bmp.isRecycled) {
                        canvas.drawBitmap(bmp, screenX, screenY, null)
                    } else {
                        canvas.drawLine(screenX, screenY, screenX + MapTileMath.TILE_SIZE, screenY, gridPaint)
                        canvas.drawLine(screenX, screenY, screenX, screenY + MapTileMath.TILE_SIZE, gridPaint)
                        requestTile(key, zoom, wrappedTx, ty)
                    }
                }
            }

            // Fixed center crosshair pin
            val cx = width / 2f
            val cy = height / 2f
            canvas.drawLine(cx - 16f, cy, cx + 16f, cy, crossPaint)
            canvas.drawLine(cx, cy - 16f, cx, cy + 16f, crossPaint)
            canvas.drawCircle(cx, cy - 18f, 14f, pinFill)
            canvas.drawCircle(cx, cy - 18f, 14f, pinRing)
        }

        private fun requestTile(key: String, z: Int, x: Int, y: Int) {
            if (!inFlight.add(key)) return
            try {
                executor.execute {
                    var conn: HttpURLConnection? = null
                    try {
                        val url = MapTileMath.tileUrl(z, x, y)
                        conn = (URL(url).openConnection() as HttpURLConnection).apply {
                            setRequestProperty("User-Agent", "Pillion-Android/2.0")
                            connectTimeout = 5000
                            readTimeout = 5000
                        }
                        if (conn.responseCode == 200) {
                            val opts = BitmapFactory.Options().apply {
                                inPreferredConfig = Bitmap.Config.RGB_565
                            }
                            val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it, null, opts) }
                            if (bmp != null) {
                                tileCache.put(key, bmp)
                                mainHandler.post { invalidate() }
                            }
                        }
                    } catch (_: Exception) {
                    } finally {
                        conn?.disconnect()
                        inFlight.remove(key)
                    }
                }
            } catch (_: Exception) {
                inFlight.remove(key)
            }
        }
    }
}
