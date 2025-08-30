package com.example.vfrsardegna

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.*
import com.example.vfrsardegna.data.AirportsRepository
import com.example.vfrsardegna.location.LocationService
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn

class MainActivity : ComponentActivity() {

    private lateinit var locationService: LocationService
    private var lastLat by mutableStateOf<Double?>(null)
    private var lastLon by mutableStateOf<Double?>(null)

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) startLocation()
        else Toast.makeText(this, "Permesso posizione negato", Toast.LENGTH_SHORT).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        locationService = LocationService(this)

        val airports = AirportsRepository.loadFromAssets(this)

        setContent {
            MaterialTheme {
                val lat = lastLat
                val lon = lastLon
                val sorted = remember(lat, lon) {
                    if (lat != null && lon != null) {
                        airports.sortedBy {
                            AirportsRepository.distanceMeters(lat, lon, it.lat, it.lon)
                        }
                    } else airports
                }

                Scaffold(timeText = { TimeText() }) {
                    ScalingLazyColumn(
                        modifier = Modifier.fillMaxSize().padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        item { Text("Aeroporti vicini", style = MaterialTheme.typography.title3) }
                        items(sorted.size) { idx ->
                            val a = sorted[idx]
                            val distNm = if (lat!=null && lon!=null)
                                AirportsRepository.distanceMeters(lat, lon, a.lat, a.lon) / 1852.0 else null
                            Chip(
                                label = { Text("${a.name} (${a.icao})") },
                                secondaryLabel = {
                                    Text("${a.runwayLengthM} m" + (distNm?.let { " · ${"%.1f".format(it)} NM" } ?: ""))
                                },
                                onClick = {
                                    startActivity(Intent(this@MainActivity, MapActivity::class.java).apply {
                                        putExtra("name", a.name)
                                        putExtra("lat", a.lat)
                                        putExtra("lon", a.lon)
                                        putExtra("len", a.runwayLengthM)
                                        putExtra("hdg", a.runwayHeadingDeg)
                                        putExtra("freq", a.radioFreqMhz)
                                    })
                                }
                            )
                        }
                    }
                }
            }
        }

        if (!locationService.hasPermission()) {
            permLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        } else startLocation()
    }

    private fun startLocation() {
        locationService.startUpdates { loc ->
            lastLat = loc.latitude
            lastLon = loc.longitude
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        locationService.stopUpdates()
    }
}
