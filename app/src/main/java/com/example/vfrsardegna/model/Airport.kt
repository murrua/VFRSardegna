package com.example.vfrsardegna.model

data class Airport(
    val name: String,
    val icao: String,
    val lat: Double,
    val lon: Double,
    val runwayLengthM: Int,
    val runwayHeadingDeg: Int,
    val radioFreqMhz: Double
)
