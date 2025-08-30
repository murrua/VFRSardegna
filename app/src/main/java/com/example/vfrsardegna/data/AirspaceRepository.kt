package com.example.vfrsardegna.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.abs

/** Un poligono con anelli: 1 outer + N holes */
data class PolygonRings(
    val outer: List<Pair<Double, Double>>,                // (lat, lon)
    val holes: List<List<Pair<Double, Double>>> = emptyList()
)

data class Airspace(
    val id: String,
    val name: String?,
    val type: String,                                     // "CTR", "ATZ"
    val geometries: List<PolygonRings>,                   // Polygon e MultiPolygon con holes
    val extras: Map<String,String> = emptyMap()           // class, lower/upper, unit, freq, ecc.
)

object AirspaceRepository {

    fun loadFromAssets(context: Context, assetName: String = "airspaces_sardegna.geojson"): List<Airspace> {
        return try {
            val isr = InputStreamReader(context.assets.open(assetName))
            val txt = BufferedReader(isr).readText()
            parseGeoJson(txt)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseGeoJson(geo: String): List<Airspace> {
        val root = JSONObject(geo)
        val feats = root.optJSONArray("features") ?: return emptyList()
        val out = mutableListOf<Airspace>()
        for (i in 0 until feats.length()) {
            val f = feats.getJSONObject(i)
            val props = f.optJSONObject("properties") ?: JSONObject()
            val geom  = f.optJSONObject("geometry") ?: continue

            val type  = props.optString("type", "").uppercase()
            if (type !in setOf("CTR", "ATZ")) continue

            val id   = props.optString("id", "asp_$i")
            val name = props.optString("name", null)

            val geoms: List<PolygonRings> = when (geom.optString("type")) {
                "Polygon" -> listOf(readPolygon(geom.getJSONArray("coordinates")))
                "MultiPolygon" -> {
                    val mp = geom.getJSONArray("coordinates")
                    (0 until mp.length()).map { idx ->
                        readPolygon(mp.getJSONArray(idx))
                    }
                }
                else -> emptyList()
            }
            if (geoms.isEmpty()) continue

            // raccogli alcuni extra utili (se presenti nel file)
            val extras = buildMap {
                fun putIfNonEmpty(key: String, vararg aliases: String) {
                    val v = (sequenceOf(key) + aliases.asSequence())
                        .map { props.optString(it, "") }
                        .firstOrNull { it.isNotBlank() } ?: ""
                    if (v.isNotBlank()) put(key, v)
                }
                putIfNonEmpty("class", "CLASS","Class")
                putIfNonEmpty("lower", "LOWER","Lower","lower_limit","BOTTOM_ALTITUDE")
                putIfNonEmpty("lower_uom", "lower_limit_uom")
                putIfNonEmpty("upper", "UPPER","Upper","upper_limit","TOP_ALTITUDE")
                putIfNonEmpty("upper_uom", "upper_limit_uom")
                putIfNonEmpty("activity", "ACTIVITY","Activity")
                putIfNonEmpty("times", "TIMES","schedule","SCHEDULE")
                putIfNonEmpty("unit", "UNIT","controlling_unit","authority","AUTHORITY")
                putIfNonEmpty("frequency", "FREQUENCY","freq","FREQ","radio")
                putIfNonEmpty("icao", "ICAO","designator","DESIGNATOR","identifier","IDENTIFIER","codeId","code")
            }

            out += Airspace(id, name, type, geoms, extras)
        }
        return out
    }

    /** Legge un Polygon GeoJSON: array di linear rings: [ outer, hole1, hole2, ... ] */
    private fun readPolygon(coords: JSONArray): PolygonRings {
        if (coords.length() == 0) return PolygonRings(emptyList(), emptyList())
        val outer = readRing(coords.getJSONArray(0))
        val holes = mutableListOf<List<Pair<Double, Double>>>()
        for (i in 1 until coords.length()) {
            holes += readRing(coords.getJSONArray(i))
        }
        return PolygonRings(outer = outer, holes = holes)
    }

    /** Converte un linear ring in lista (lat,lon) e rimuove eventuale punto dup di chiusura */
    private fun readRing(ringArr: JSONArray): List<Pair<Double, Double>> {
        val list = mutableListOf<Pair<Double, Double>>()
        for (i in 0 until ringArr.length()) {
            val c = ringArr.getJSONArray(i)
            val lon = c.getDouble(0)
            val lat = c.getDouble(1)
            list += lat to lon
        }
        if (list.size > 2) {
            val f = list.first(); val l = list.last()
            if (abs(f.first - l.first) < 1e-9 && abs(f.second - l.second) < 1e-9) {
                list.removeAt(list.lastIndex)
            }
        }
        return list
    }

    /** even-odd PIP su un singolo ring */
    private fun pointInRing(lat: Double, lon: Double, ring: List<Pair<Double,Double>>): Boolean {
        var inside = false
        var j = ring.size - 1
        for (i in ring.indices) {
            val xi = ring[i].second; val yi = ring[i].first
            val xj = ring[j].second; val yj = ring[j].first
            val intersect = ((yi > lat) != (yj > lat)) &&
                    (lon < (xj - xi) * (lat - yi) / (yj - yi + 1e-12) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    /** PIP su poligono con holes */
    private fun pointInPolygon(lat: Double, lon: Double, poly: PolygonRings): Boolean {
        if (!pointInRing(lat, lon, poly.outer)) return false
        for (h in poly.holes) if (pointInRing(lat, lon, h)) return false
        return true
    }

    /** True se (lat,lon) dentro QUALSIASI geometria dell’airspace */
    fun contains(asp: Airspace, lat: Double, lon: Double): Boolean {
        for (g in asp.geometries) if (pointInPolygon(lat, lon, g)) return true
        return false
    }
}
