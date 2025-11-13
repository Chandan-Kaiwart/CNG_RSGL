package com.apc.cng_hpcl.home.tracking

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.android.volley.Request
import com.android.volley.toolbox.JsonArrayRequest
import com.android.volley.toolbox.Volley
import com.apc.cng_hpcl.R
import org.json.JSONArray
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.*

class HistoryFragment : Fragment() {


    private lateinit var txtTrips: TextView
    private lateinit var txtOverSpeeding: TextView
    private lateinit var txtUnevenDriving: TextView
    private lateinit var txtTripDistance: TextView
    private lateinit var txtTotalTripTime: TextView
    private lateinit var txtRouteDeviation: TextView
    private lateinit var txtUndesignatedHalt: TextView

    private val decimalFormat = DecimalFormat("#.##")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val v = inflater.inflate(R.layout.fragment_history, container, false)

        initializeViews(v)
        fetchHistoricalData()

        return v
    }

    private fun initializeViews(view: View) {
        txtTrips = view.findViewById(R.id.txtTrips)
        txtOverSpeeding = view.findViewById(R.id.txtOverSpeeding)
        txtUnevenDriving = view.findViewById(R.id.txtUnevenDriving)
        txtTripDistance = view.findViewById(R.id.txtTripDistance)
        txtTotalTripTime = view.findViewById(R.id.txtTotalTripTime)
        txtRouteDeviation = view.findViewById(R.id.txtRouteDeviation)
        txtUndesignatedHalt = view.findViewById(R.id.txtUndesignatedHalt)
    }

    private fun fetchHistoricalData() {
        // Fetch last 7 days of data for historical analysis
        val calendar = Calendar.getInstance()
        val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        // Set end date to today
        val toDate = sdfDate.format(calendar.time)

        // Set start date to 7 days ago
        calendar.add(Calendar.DAY_OF_MONTH, -7)
        val fromDate = sdfDate.format(calendar.time)

        Toast.makeText(requireContext(), "Loading last 7 days data...", Toast.LENGTH_SHORT).show()

        val providerName = "SUMITGUPTA"
        val fcode = "wom"
        val vehicleId = "UP16BC1531"

        val url = "https://api.vamosys.com/mobile/getGrpDataForTrustedClients" +
                "?providerName=$providerName" +
                "&fcode=$fcode" +
                "&vehicleId=$vehicleId" +
                "&fromDate=$fromDate&fromTime=00:00:00" +
                "&toDate=$toDate&toTime=23:59:59"

        val queue = Volley.newRequestQueue(requireContext())
        val request = JsonArrayRequest(
            Request.Method.GET, url, null,
            { response ->
                analyzeHistoricalData(response)
            },
            { error ->
                Toast.makeText(
                    requireContext(),
                    "Failed to load historical data",
                    Toast.LENGTH_SHORT
                ).show()
                setDefaultHistoricalData()
            }
        )
        queue.add(request)
    }

    private fun analyzeHistoricalData(response: JSONArray) {
        try {
            val tripAnalysis = analyzeTripData(response)
            updateHistoricalUI(tripAnalysis)
        } catch (e: Exception) {
            Toast.makeText(requireContext(), "Error analyzing trip data", Toast.LENGTH_SHORT).show()
            setDefaultHistoricalData()
        }
    }

    private fun analyzeTripData(response: JSONArray): TripAnalysis {
        var totalDistance = 0.0
        var totalMovingTimeMs = 0L
        var totalIdleTimeMs = 0L
        var maxSpeedRecorded = 0
        var overSpeedingCount = 0
        var tripCount = 0
        var unevenDrivingCount = 0

        val dailyData = mutableMapOf<String, DayData>()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        println("Processing ${response.length()} data points for last 7 days")

        // Process all data points from last 7 days
        for (i in 0 until response.length()) {
            val dataPoint = response.getJSONObject(i)

            val timestamp = dataPoint.getLong("date")
            val date = Date(timestamp)
            val dateKey = sdf.format(date)

            val speed = dataPoint.getInt("speed")
            val movingTime = dataPoint.getLong("movingTime")
            val idleTime = dataPoint.getLong("idleTime")
            val parkedTime = dataPoint.getLong("parkedTime")
            val distanceCovered = dataPoint.getDouble("distanceCovered")
            val isOverSpeed = dataPoint.getString("isOverSpeed")
            val ignitionStatus = dataPoint.getString("ignitionStatus")
            val maxSpeedToday = dataPoint.getInt("maxSpeed")
            val averageSpeed = dataPoint.getInt("averageSpeed")

            // Initialize day data if not exists
            if (!dailyData.containsKey(dateKey)) {
                dailyData[dateKey] = DayData()
            }

            val dayData = dailyData[dateKey]!!

            // Update daily maximums (API gives cumulative data)
            dayData.maxDistance = maxOf(dayData.maxDistance, distanceCovered)
            dayData.maxMovingTime = maxOf(dayData.maxMovingTime, movingTime)
            dayData.maxIdleTime = maxOf(dayData.maxIdleTime, idleTime)
            dayData.maxSpeed = maxOf(dayData.maxSpeed, maxSpeedToday)
            dayData.averageSpeed = averageSpeed // Latest average

            // Count over-speeding instances
            if (isOverSpeed == "Y") {
                dayData.overSpeedCount++
            }

            // Store data points for trip analysis
            dayData.dataPoints.add(
                VehicleDataPoint(
                    speed = speed,
                    ignitionStatus = ignitionStatus,
                    distanceCovered = distanceCovered,
                    movingTime = movingTime,
                    timestamp = timestamp
                )
            )
        }

        // Analyze each day's data
        dailyData.forEach { (dateKey, dayData) ->
            println("Analyzing data for $dateKey: ${dayData.dataPoints.size} points")

            // Calculate daily trips (ignition ON to OFF cycles)
            val dailyTrips = calculateDailyTrips(dayData.dataPoints)
            tripCount += dailyTrips

            // Accumulate totals
            totalDistance += dayData.maxDistance
            totalMovingTimeMs += dayData.maxMovingTime
            totalIdleTimeMs += dayData.maxIdleTime
            overSpeedingCount += dayData.overSpeedCount
            maxSpeedRecorded = maxOf(maxSpeedRecorded, dayData.maxSpeed)

            // Calculate uneven driving for this day
            unevenDrivingCount += calculateUnevenDrivingForDay(dayData.dataPoints)

            println("Day $dateKey: Trips=$dailyTrips, Distance=${dayData.maxDistance}, OverSpeed=${dayData.overSpeedCount}")
        }

        // Estimate route deviations and undesignated halts based on patterns
        val routeDeviationCount = estimateRouteDeviations(dailyData)
        val undesignatedHaltCount = estimateUndesignatedHalts(dailyData)

        println("Final Analysis: Trips=$tripCount, Distance=$totalDistance, OverSpeed=$overSpeedingCount")

        return TripAnalysis(
            numberOfTrips = maxOf(tripCount, 1), // At least 1 if vehicle moved
            totalDistance = totalDistance,
            totalMovingTime = totalMovingTimeMs,
            totalIdleTime = totalIdleTimeMs,
            maxSpeed = maxSpeedRecorded,
            overSpeedingIncidents = overSpeedingCount,
            unevenDrivingIncidents = unevenDrivingCount,
            routeDeviations = routeDeviationCount,
            undesignatedHalts = undesignatedHaltCount
        )
    }

    private fun calculateDailyTrips(dayPoints: List<VehicleDataPoint>): Int {
        if (dayPoints.isEmpty()) return 0

        var tripCount = 0
        var wasIgnitionOn = false
        var hadMovement = false

        // Sort by timestamp to analyze chronologically
        val sortedPoints = dayPoints.sortedBy { it.timestamp }

        sortedPoints.forEach { point ->
            val isIgnitionOn = point.ignitionStatus == "ON"
            val isMoving = point.speed > 0

            if (isIgnitionOn && !wasIgnitionOn) {
                // Ignition turned ON - potential new trip
                hadMovement = false
            }

            if (isIgnitionOn && isMoving) {
                hadMovement = true
            }

            if (!isIgnitionOn && wasIgnitionOn && hadMovement) {
                // Ignition turned OFF after movement - trip completed
                tripCount++
            }

            wasIgnitionOn = isIgnitionOn
        }

        // If ignition is still ON at the end with movement, count as trip
        if (wasIgnitionOn && hadMovement) {
            tripCount++
        }

        return maxOf(tripCount, if (sortedPoints.any { it.speed > 0 }) 1 else 0)
    }

    private fun calculateUnevenDrivingForDay(dayPoints: List<VehicleDataPoint>): Int {
        if (dayPoints.size < 2) return 0

        var unevenCount = 0
        val sortedPoints = dayPoints.sortedBy { it.timestamp }

        for (i in 1 until sortedPoints.size) {
            val prevSpeed = sortedPoints[i - 1].speed
            val currentSpeed = sortedPoints[i].speed

            // Detect sudden speed changes > 25 km/h
            if (kotlin.math.abs(currentSpeed - prevSpeed) > 25) {
                unevenCount++
            }
        }

        return unevenCount
    }

    private fun estimateRouteDeviations(dailyData: Map<String, DayData>): Int {
        var deviationCount = 0

        dailyData.forEach { (_, dayData) ->
            // If vehicle traveled significant distance with many speed variations,
            // it might indicate route deviations
            if (dayData.maxDistance > 50) { // More than 50km
                val speedVariations = dayData.dataPoints.groupBy { it.speed }.size
                if (speedVariations > 20) { // Many different speeds = complex route
                    deviationCount++
                }
            }
        }

        return deviationCount
    }

    private fun estimateUndesignatedHalts(dailyData: Map<String, DayData>): Int {
        var haltCount = 0

        dailyData.forEach { (_, dayData) ->
            val points = dayData.dataPoints.sortedBy { it.timestamp }
            var consecutiveStops = 0

            points.forEach { point ->
                if (point.speed == 0 && point.ignitionStatus == "ON") {
                    consecutiveStops++
                } else {
                    if (consecutiveStops > 5) { // 5+ consecutive stop points = halt
                        haltCount++
                    }
                    consecutiveStops = 0
                }
            }
        }

        return haltCount
    }

    private fun updateHistoricalUI(analysis: TripAnalysis) {
        txtTrips.text = "No. of Trips - ${analysis.numberOfTrips} (Last Week)"
        txtOverSpeeding.text = "Over Speeding Incidents - ${analysis.overSpeedingIncidents}"
        txtUnevenDriving.text = "Uneven Driving - ${analysis.unevenDrivingIncidents}"
        txtTripDistance.text = "Total Distance - ${decimalFormat.format(analysis.totalDistance)} km"

        val totalHours = analysis.totalMovingTime / 3600000
        val totalMinutes = (analysis.totalMovingTime % 3600000) / 60000
        txtTotalTripTime.text = "Total Moving Time - ${totalHours}h ${totalMinutes}m"

        txtRouteDeviation.text = "Route Deviations - ${analysis.routeDeviations}"
        txtUndesignatedHalt.text = "Undesignated Halts - ${analysis.undesignatedHalts}"
    }

    private fun setDefaultHistoricalData() {
        // Fallback data when API fails
        txtTrips.text = "No. of Trips - Unable to load"
        txtOverSpeeding.text = "Over Speeding - Unable to load"
        txtUnevenDriving.text = "Uneven Driving - Unable to load"
        txtTripDistance.text = "Distance - Unable to load"
        txtTotalTripTime.text = "Total Time - Unable to load"
        txtRouteDeviation.text = "Route Deviation - Unable to load"
        txtUndesignatedHalt.text = "Undesignated Halt - Unable to load"
    }

    // Data classes for analysis
    data class VehicleDataPoint(
        val speed: Int,
        val ignitionStatus: String,
        val distanceCovered: Double,
        val movingTime: Long,
        val timestamp: Long
    )

    data class DayData(
        var maxDistance: Double = 0.0,
        var maxMovingTime: Long = 0L,
        var maxIdleTime: Long = 0L,
        var maxSpeed: Int = 0,
        var averageSpeed: Int = 0,
        var overSpeedCount: Int = 0,
        val dataPoints: MutableList<VehicleDataPoint> = mutableListOf()
    )

    data class TripAnalysis(
        val numberOfTrips: Int,
        val totalDistance: Double,
        val totalMovingTime: Long,
        val totalIdleTime: Long,
        val maxSpeed: Int,
        val overSpeedingIncidents: Int,
        val unevenDrivingIncidents: Int,
        val routeDeviations: Int,
        val undesignatedHalts: Int
    )
}