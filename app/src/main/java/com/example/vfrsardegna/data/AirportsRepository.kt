package com.example.vfrsardegna.data

import android.content.Context
import com.example.vfrsardegna.model.Airport
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.*

object AirportsRepository {

    fun loadFromAssets(context: Context, assetName: String = "airports_sardegna.csv"): List<Airport> {
        val isr = InputStreamReader(context.assets.open(assetName))
        val reader = BufferedReader(isr)
        val list = mutableListOf<Airport>()
        reader.readLine() // header
        reader.forEachLine { line ->
            val p = line.split(",")
            if (p.size >= 7) {
                list += Airport(
                    name = p[0].trim(),
                    icao = p[1].trim(),
                    lat = p[2].toDouble(),
                    lon = p[3].toDouble(),
                    runwayLengthM = p[4].toInt(),
                    runwayHeadingDeg = p[5].toInt(),
                    radioFreqMhz = p[6].toDouble()
                )
            }
        }
        return list
    }

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val R = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat/2)*sin(dLat/2) + cos(Math.toRadians(lat1))*cos(Math.toRadians(lat2))*sin(dLon/2)*sin(dLon/2)
        return 2*R*atan2(sqrt(a), sqrt(1-a))
    }

    fun initialBearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
        val φ1 = Math.toRadians(lat1)
        val φ2 = Math.toRadians(lat2)
        val λ = Math.toRadians(lon2 - lon1)
        val y = sin(λ) * cos(φ2)
        val x = cos(φ1)*sin(φ2) - sin(φ1)*cos(φ2)*cos(λ)
        val θ = Math.toDegrees(atan2(y, x))
        return ((θ + 360) % 360).toFloat()
    }
}
