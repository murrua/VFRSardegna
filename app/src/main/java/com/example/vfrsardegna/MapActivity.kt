package com.example.vfrsardegna

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Bundle
import android.view.View
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Button
import androidx.activity.ComponentActivity
import androidx.core.view.isVisible
import com.example.vfrsardegna.data.AirportsRepository
import com.example.vfrsardegna.location.LocationService
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.model.*
import com.google.android.gms.maps.model.PolygonOptions

// OFFLINE CTR/ATZ
import com.example.vfrsardegna.data.Airspace
import com.example.vfrsardegna.data.AirspaceRepository

class MapActivity : ComponentActivity(), OnMapReadyCallback {

    private lateinit var mapView: MapView
    private var map: GoogleMap? = null
    private lateinit var locationService: LocationService

    private var meMarker: Marker? = null
    private var line: Polyline? = null
    private var openAipOverlay: TileOverlay? = null
    private var openAipEnabled = true

    // Offline airspaces + stato alert HUD
    private var airspaces: List<Airspace> = emptyList()
    private var lastAlertShownFor: String? = null

    // ⇩⇩ NOVITÀ: collezione dei poligoni disegnati sulla mappa
    private val airspacePolys = mutableListOf<Polygon>()
    private val polygonToAirspace = mutableMapOf<com.google.android.gms.maps.model.Polygon, com.example.vfrsardegna.data.Airspace>()

    private val dest by lazy {
        Dest(
            intent.getStringExtra("name")!!,
            intent.getDoubleExtra("lat", 0.0),
            intent.getDoubleExtra("lon", 0.0),
            intent.getIntExtra("len", 0),
            intent.getIntExtra("hdg", 0),
            intent.getDoubleExtra("freq", 0.0)
        )
    }
    // Collezione dei poligoni disegnati e mappa Polygon -> Airspace


    data class Dest(val name:String, val lat:Double, val lon:Double, val len:Int, val hdg:Int, val freq:Double)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_map)

        mapView = findViewById(R.id.mapView)
        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync(this)

        locationService = LocationService(this)

        // === Scheda info (soluzione pulita) ===
        val sheet = findViewById<View>(R.id.infoSheet)
        val txtBar = findViewById<TextView>(R.id.txtBar)

        txtBar.setOnClickListener { sheet.isVisible = true }
        findViewById<View>(R.id.closeSheet).setOnClickListener { sheet.isVisible = false }

        // ⇩⇩ Toggle overlay spazi aerei (ora controlla ANCHE i poligoni offline)
        findViewById<View>(R.id.toggleAirspace).setOnClickListener {
            openAipEnabled = !openAipEnabled
            openAipOverlay?.isVisible = openAipEnabled
            airspacePolys.forEach { it.isVisible = openAipEnabled } // NEW
        }

        // Bottone centratura
        findViewById<ImageButton>(R.id.btnCenter).setOnClickListener {
            meMarker?.position?.let { map?.animateCamera(com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(it, 13f)) }
        }

        // Testo informativo scheda
        findViewById<TextView>(R.id.txtInfo).text =
            "Dest: ${dest.name}\nPista: ${dest.len} m | QFU ${dest.hdg}°\nRADIO: ${dest.freq} MHz"



        // Carica CTR/ATZ Sardegna dal GeoJSON locale
        airspaces = AirspaceRepository.loadFromAssets(this)

        // Nuova Rotta: chiude la scheda e torna alla lista (Activity precedente)
        findViewById<Button>(R.id.btnNewRoute).setOnClickListener {
            findViewById<View>(R.id.infoSheet).isVisible = false
            finish()  // ritorna alla schermata di scelta destinazione
        }
    }

    override fun onMapReady(gm: GoogleMap) {
        map = gm.apply {
            uiSettings.isZoomControlsEnabled = false
            uiSettings.isCompassEnabled = true
            uiSettings.isMapToolbarEnabled = false
            isIndoorEnabled = false
        }

        val destLatLng = LatLng(dest.lat, dest.lon)
        map!!.addMarker(MarkerOptions().position(destLatLng).title(dest.name))
        map!!.setOnPolygonClickListener { poly ->
            val asp = polygonToAirspace[poly] ?: return@setOnPolygonClickListener
            val info = buildAirspaceInfo(asp)
            /* Mostra le info del CTR nel menu, ma non fa visualizzare la destinazione
            val sheet = findViewById<View>(R.id.infoSheet)
            val txtInfo = findViewById<TextView>(R.id.txtInfo)
            txtInfo.text = info
            sheet.isVisible = true*/
        }
        // Overlay OpenAIP (raster) - se non c'è rete, semplicemente non si vedrà
        val apiKey = BuildConfig.OPENAIP_API_KEY
        val urlProvider = object : UrlTileProvider(512, 512) {
            override fun getTileUrl(x: Int, y: Int, zoom: Int): java.net.URL {
                val url = "https://api.tiles.openaip.net/api/data/airspaces/$zoom/$x/$y.png?apiKey=$apiKey"
                return java.net.URL(url)
            }
        }
        openAipOverlay = map!!.addTileOverlay(
            TileOverlayOptions().tileProvider(urlProvider).transparency(0.35f).zIndex(0.5f)
        )
        openAipOverlay?.isVisible = openAipEnabled

        // ⇩⇩ DISEGNA SUBITO I POLIGONI OFFLINE (se presenti)
        drawOfflineAirspaces()

        // Posizione in tempo reale
        locationService.startUpdates { loc ->
            val here = LatLng(loc.latitude, loc.longitude)
            val gsKmh = loc.speed * 3.6
            val distM = AirportsRepository.distanceMeters(loc.latitude, loc.longitude, dest.lat, dest.lon)
            val distKm = distM / 1000.0
            val bearingTo = AirportsRepository.initialBearing(loc.latitude, loc.longitude, dest.lat, dest.lon)
            val etaMin = if (gsKmh > 1) (distKm / gsKmh) * 60 else Double.NaN

            if (meMarker == null) {
                val plane = createPlaneBitmap()
                meMarker = map!!.addMarker(
                    MarkerOptions()
                        .position(here)
                        .anchor(0.5f, 0.5f)
                        .flat(true)
                        .rotation(loc.bearing)
                        .icon(BitmapDescriptorFactory.fromBitmap(plane))
                )
                map!!.moveCamera(com.google.android.gms.maps.CameraUpdateFactory.newLatLngZoom(here, 10f))
            } else {
                meMarker!!.position = here
                meMarker!!.rotation = loc.bearing
            }

            if (line == null) {
                line = map!!.addPolyline(PolylineOptions().add(here, destLatLng).width(4f))
            } else {
                line!!.points = listOf(here, destLatLng)
            }

            // HUD
            val baseHud =
                "GS ${gsKmh.toInt()} km/h - DIST ${"%.1f".format(distKm)} KM\nETA ${if (etaMin.isNaN()) "--" else "%.0f".format(etaMin)} min - BRG ${bearingTo.toInt()}°"

            // OFFLINE CTR/ATZ: point-in-polygon sul GeoJSON locale
            val hits = if (airspaces.isEmpty()) emptyList() else airspaces.filter {
                AirspaceRepository.contains(it, loc.latitude, loc.longitude)
            }

            val hudText = if (hits.isNotEmpty()) {
                val a = hits.first()
                if (lastAlertShownFor != a.id) lastAlertShownFor = a.id
                "$baseHud\n⚠ ${a.type} ${a.name ?: a.id}"
            } else {
                lastAlertShownFor = null
                baseHud
            }

            findViewById<TextView>(R.id.txtBar).text = hudText
        }
    }

    /** Disegna i CTR/ATZ dal GeoJSON locale come Polygon su Google Map. */
    private fun drawOfflineAirspaces() {
        val m = map ?: return
        if (airspaces.isEmpty()) return

        // Pulisci
        airspacePolys.forEach { it.remove() }
        airspacePolys.clear()
        polygonToAirspace.clear()

        // Più trasparenza (fill ~13%, stroke ~40%)
        val fillCtr   = android.graphics.Color.parseColor("#22FF1744")
        val strokeCtr = android.graphics.Color.parseColor("#66FF1744")
        val fillAtz   = android.graphics.Color.parseColor("#223D5AFE")
        val strokeAtz = android.graphics.Color.parseColor("#663D5AFE")

        airspaces.forEach { asp ->
            asp.geometries.forEach { rings ->
                val opts = com.google.android.gms.maps.model.PolygonOptions()
                    .zIndex(0.7f)
                    .strokeWidth(2f)
                    .clickable(true) // <—

                if (asp.type.equals("CTR", ignoreCase = true)) {
                    opts.fillColor(fillCtr).strokeColor(strokeCtr)
                } else {
                    opts.fillColor(fillAtz).strokeColor(strokeAtz)
                }

                // Outer
                rings.outer.forEach { (lat, lon) -> opts.add(com.google.android.gms.maps.model.LatLng(lat, lon)) }
                // Holes
                rings.holes.forEach { hole ->
                    val holeLatLng = hole.map { com.google.android.gms.maps.model.LatLng(it.first, it.second) }
                    opts.addHole(holeLatLng)
                }

                val poly = m.addPolygon(opts)
                poly.isVisible = openAipEnabled
                airspacePolys += poly
                polygonToAirspace[poly] = asp
            }
        }
    }





    /** Aereoplanino vettoriale */
    private fun createPlaneBitmap(size: Int = 64): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = 0xFFFFFFFF.toInt() }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = size * 0.06f; color = 0xFF000000.toInt() }
        val path = Path().apply {
            moveTo(size*0.5f, size*0.05f)
            lineTo(size*0.75f, size*0.65f)
            lineTo(size*0.5f, size*0.55f)
            lineTo(size*0.25f, size*0.65f)
            close()
        }
        c.drawPath(path, fill); c.drawPath(path, stroke)
        return bmp
    }

    /*Info su spzi aerei controllati*/
    private fun buildAirspaceInfo(asp: com.example.vfrsardegna.data.Airspace): String {
        val ex = asp.extras
        fun line(label: String, key: String): String {
            val v = ex[key]?.takeIf { it.isNotBlank() } ?: return ""
            return "$label: $v\n"
        }
        val sb = StringBuilder()
        sb.append("Spazio aereo: ${asp.type} ${asp.name ?: asp.id}\n")
        sb.append(line("Classe", "class"))
        val lower = ex["lower"] ?: ""
        val upper = ex["upper"] ?: ""
        val lUom = ex["lower_uom"]?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
        val uUom = ex["upper_uom"]?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
        if (lower.isNotBlank() || upper.isNotBlank()) {
            sb.append("Verticale: ${lower.ifBlank { "?" }}$lUom → ${upper.ifBlank { "?" }}$uUom\n")
        }
        sb.append(line("Attività", "activity"))
        sb.append(line("Orari", "times"))
        sb.append(line("Unità", "unit"))
        sb.append(line("Frequenza", "frequency"))
        sb.append(line("ICAO", "icao"))
        return sb.toString().trimEnd()
    }

    // Lifecycle MapView
    override fun onResume() { super.onResume(); mapView.onResume() }
    override fun onPause() { mapView.onPause(); super.onPause() }
    override fun onDestroy() { locationService.stopUpdates(); mapView.onDestroy(); super.onDestroy() }
    override fun onLowMemory() { super.onLowMemory(); mapView.onLowMemory() }
}
