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
    private lateinit var suggestionsBox: LinearLayout
    private var selectedLabel: String = ""
    private val searchHandler = Handler(Looper.getMainLooper())
    private var pendingSearchRunnable: Runnable? = null
    private val searchSeq = java.util.concurrent.atomic.AtomicInteger(0)

    @SuppressLint("MissingPermission")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val dp = resources.displayMetrics.density
        val root = FrameLayout(this)

        val tomTomKey = getSharedPreferences("ather_companion", MODE_PRIVATE)
            .getString("tomtom_api_key", "")?.trim().orEmpty()
        val (startLat, startLon, startZoom) = resolveInitialCenter()
        mapView = SlippyMapView(this, startLat, startLon, startZoom, tomTomKey) { lat, lon ->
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

        // Top search bar + live suggestions container
        val topContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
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
            hint = "Search society, college, or street..."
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
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: android.text.Editable?) {
                    val q = s?.toString()?.trim().orEmpty()
                    pendingSearchRunnable?.let { searchHandler.removeCallbacks(it) }
                    if (q.length < 2) {
                        suggestionsBox.visibility = View.GONE
                        return
                    }
                    val r = Runnable { fetchLiveSuggestions(q) }
                    pendingSearchRunnable = r
                    searchHandler.postDelayed(r, 350L)
                }
            })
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

        suggestionsBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = 14 * dp
            }
            elevation = 6 * dp
            setPadding((12 * dp).toInt(), (4 * dp).toInt(), (12 * dp).toInt(), (4 * dp).toInt())
        }

        topContainer.addView(topBar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        topContainer.addView(
            suggestionsBox,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = (6 * dp).toInt()
            }
        )

        val topLp = FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP
            val m = (12 * dp).toInt()
            setMargins(m, (16 * dp).toInt(), m, 0)
        }
        root.addView(topContainer, topLp)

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
        pendingSearchRunnable?.let { searchHandler.removeCallbacks(it) }
        pendingSearchRunnable = null
        mapView.release()
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            mapView.trimCache()
        }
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

    private fun fetchLiveSuggestions(query: String) {
        val seq = searchSeq.incrementAndGet()
        val (biasLat, biasLon) = mapView.getCenterLatLon()
        thread(name = "pillion-map-suggest", isDaemon = true) {
            val candidates = OfflineNavEngine.searchCandidates(query, biasLat, biasLon, limit = 5)
            runOnUiThread {
                if (isFinishing || isDestroyed || seq != searchSeq.get()) return@runOnUiThread
                renderSuggestions(candidates)
            }
        }
    }

    private fun renderSuggestions(candidates: List<OfflineNavEngine.PlaceCandidate>) {
        suggestionsBox.removeAllViews()
        if (candidates.isEmpty()) {
            suggestionsBox.visibility = View.GONE
            return
        }
        val dp = resources.displayMetrics.density
        for ((idx, c) in candidates.withIndex()) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, (8 * dp).toInt(), 0, (8 * dp).toInt())
                isClickable = true
                isFocusable = true
                setOnClickListener { jumpToCandidate(c) }
            }
            val title = TextView(this).apply {
                text = c.label
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#111418"))
                maxLines = 1
            }
            val sub = TextView(this).apply {
                text = c.detail
                textSize = 11f
                setTextColor(Color.parseColor("#636C7A"))
                maxLines = 1
            }
            row.addView(title)
            if (c.detail.isNotEmpty() && c.detail != c.label) {
                row.addView(sub)
            }
            suggestionsBox.addView(row)
            if (idx < candidates.lastIndex) {
                val div = View(this).apply {
                    setBackgroundColor(Color.parseColor("#EEF1F5"))
                }
                suggestionsBox.addView(div, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (1 * dp).toInt().coerceAtLeast(1)))
            }
        }
        suggestionsBox.visibility = View.VISIBLE
    }

    private fun performSearch() {
        val query = etSearch.text.toString().trim()
        if (query.isEmpty()) return
        hideKeyboard()
        suggestionsBox.visibility = View.GONE
        val seq = searchSeq.incrementAndGet()
        val (biasLat, biasLon) = mapView.getCenterLatLon()
        tvCoords.text = "Searching '$query'..."
        thread(name = "pillion-map-search", isDaemon = true) {
            val candidates = OfflineNavEngine.searchCandidates(query, biasLat, biasLon, limit = 5, allowTomTom = true)
            runOnUiThread {
                if (isFinishing || isDestroyed || seq != searchSeq.get()) return@runOnUiThread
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
        suggestionsBox.visibility = View.GONE
        hideKeyboard()
        selectedLabel = c.label.substringBefore(" (").trim()
        mapView.setCenter(c.lat, c.lon, 17)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(etSearch.windowToken, 0)
    }

    /**
     * Minimal slippy-map View backed by a 32-tile RGB_565 LruCache (~4 MB RAM max).
     */
    private class SlippyMapView(
        context: Context,
        initLat: Double,
        initLon: Double,
        initZoom: Int,
        private val tomTomKey: String,
        private val onCenterChanged: (Double, Double) -> Unit
    ) : View(context) {

        private var zoom = initZoom.coerceIn(5, 19)
        private var centerLat = MapTileMath.clampIndiaLat(initLat)
        private var centerLon = MapTileMath.clampIndiaLon(initLon)

        private val mainHandler = Handler(Looper.getMainLooper())
        private val executor = Executors.newFixedThreadPool(4)
        private val inFlight = ConcurrentHashMap.newKeySet<String>()
        private val tileCache = LruCache<String, Bitmap>(32)
        private val srcRect = android.graphics.Rect()
        private val dstRect = android.graphics.RectF()
        private val filterPaint = Paint(Paint.FILTER_BITMAP_FLAG)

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
            zoom = newZoom.coerceIn(5, 19)
            centerLat = MapTileMath.clampIndiaLat(lat)
            centerLon = MapTileMath.clampIndiaLon(lon)
            onCenterChanged(centerLat, centerLon)
            invalidate()
        }

        fun zoomBy(delta: Int) {
            val next = (zoom + delta).coerceIn(5, 19)
            if (next != zoom) {
                zoom = next
                invalidate()
            }
        }

        fun trimCache() {
            tileCache.evictAll()
        }

        fun release() {
            mainHandler.removeCallbacksAndMessages(null)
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
                        centerLat = MapTileMath.clampIndiaLat(nLat)
                        centerLon = MapTileMath.clampIndiaLon(nLon)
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
                        val parentBmp = if (zoom > 5) {
                            tileCache.get("${zoom - 1}/${wrappedTx shr 1}/${ty shr 1}")
                        } else null
                        if (parentBmp != null && !parentBmp.isRecycled) {
                            val half = MapTileMath.TILE_SIZE / 2
                            val sx = (wrappedTx and 1) * half
                            val sy = (ty and 1) * half
                            srcRect.set(sx, sy, sx + half, sy + half)
                            dstRect.set(screenX, screenY, screenX + MapTileMath.TILE_SIZE, screenY + MapTileMath.TILE_SIZE)
                            canvas.drawBitmap(parentBmp, srcRect, dstRect, filterPaint)
                        } else {
                            canvas.drawLine(screenX, screenY, screenX + MapTileMath.TILE_SIZE, screenY, gridPaint)
                            canvas.drawLine(screenX, screenY, screenX, screenY + MapTileMath.TILE_SIZE, gridPaint)
                        }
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
                        val url = MapTileMath.tileUrl(z, x, y, tomTomKey)
                        conn = (URL(url).openConnection() as HttpURLConnection).apply {
                            setRequestProperty("User-Agent", "Pillion-Android/2.0")
                            connectTimeout = 3500
                            readTimeout = 3500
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
