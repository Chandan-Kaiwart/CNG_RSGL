package com.apc.cng_hpcl.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.apc.cng_hpcl.R
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.*

class CreateChallanFragment : Fragment() {
    private lateinit var challanGenerator: ChallanNumberGenerator

    private lateinit var spinnerLCV: Spinner
    private lateinit var spinnerDBS: Spinner
    private lateinit var layoutTransactionCheckBoxes: LinearLayout
    private lateinit var tvSelectedCount: TextView
    private lateinit var cardSummary: MaterialCardView
    private lateinit var tvSummary: TextView
    private lateinit var btnSelectAll: Button
    private lateinit var btnClearAll: Button
    private lateinit var btnView: Button

    private val lcvList = mutableListOf<LCVData>()
    private val stationList = mutableListOf<StationData>()
    private val allStationList = mutableListOf<StationData>() // All stations including MGS
    private val transactionList = mutableListOf<TransactionData>()
    private val selectedTransactions = mutableListOf<TransactionData>()

    // API URLs
    private val LCV_API_URL = "https://www.cng-suvidha.in/CNGPortal/staging_test_dispenser/dispenser//API/lcv_api.php?apicall=readLCV"
    private val STATION_API_URL = "https://www.cng-suvidha.in/CNGPortal/staging_test_dispenser/dispenser/API/station_master.php?apicall=read_station"
    private val TRANSACTION_API_URL = "https://www.cng-suvidha.in/CNGPortal/staging_test_dispenser/dispenser/API/challan_api.php?apicall=get_pending_transactions"
    private val SAVE_CHALLAN_API_URL = "https://www.cng-suvidha.in/CNGPortal/staging_test_dispenser/dispenser//API/challan_api.php?apicall=save_challan"
    private val TRANSACTION_DETAILS_API_URL = "https://www.cng-suvidha.in/CNGPortal/staging_test_dispenser/dispenser/API/challan_api.php?apicall=get_transaction_details"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.create_challan, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        challanGenerator = ChallanNumberGenerator(requireContext())

        initializeViews(view)
        setupListeners()
        loadData()
    }

    private fun initializeViews(view: View) {
        spinnerLCV = view.findViewById(R.id.spinnerLCV)
        spinnerDBS = view.findViewById(R.id.spinnerDBS)
        layoutTransactionCheckBoxes = view.findViewById(R.id.layoutTransactionCheckBoxes)
        tvSelectedCount = view.findViewById(R.id.tvSelectedCount)
        cardSummary = view.findViewById(R.id.cardSummary)
        tvSummary = view.findViewById(R.id.tvSummary)
        btnSelectAll = view.findViewById(R.id.btnSelectAll)
        btnClearAll = view.findViewById(R.id.btnClearAll)
        btnView = view.findViewById(R.id.btnView)
    }

    private fun setupListeners() {
        btnSelectAll.setOnClickListener {
            selectAllTransactions(true)
        }

        btnClearAll.setOnClickListener {
            selectAllTransactions(false)
        }

        btnView.setOnClickListener {
            saveChallan()
        }

        spinnerDBS.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position > 0) {
                    val selectedStation = stationList[position - 1]
                    loadTransactionsForStation(selectedStation.stationId)
                } else {
                    transactionList.clear()
                    updateTransactionCheckboxes()
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
    }

    private fun loadData() {
        lifecycleScope.launch {
            try {
                showLoading(true)

                val lcvDeferred = async(Dispatchers.IO) { fetchLCVData() }
                val stationDeferred = async(Dispatchers.IO) { fetchStationData() }

                lcvDeferred.await()
                stationDeferred.await()

                setupLCVSpinner()
                setupStationSpinner()

                showLoading(false)
            } catch (e: Exception) {
                showLoading(false)
                showToast("Error loading data: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    private suspend fun fetchLCVData() {
        try {
            val response = makeGetRequest(LCV_API_URL)
            val jsonObject = JSONObject(response)
            val dataArray = jsonObject.getJSONArray("data")

            lcvList.clear()
            for (i in 0 until dataArray.length()) {
                val item = dataArray.getJSONObject(i)
                lcvList.add(
                    LCVData(
                        lcvNum = item.getString("Lcv_Num"),
                        registeredTo = item.getString("Lcv_Registered_To"),
                        capacity = item.getString("Cascade_Capacity")
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
            throw Exception("Failed to fetch LCV data")
        }
    }

    private suspend fun fetchStationData() {
        try {
            val response = makeGetRequest(STATION_API_URL)
            val jsonObject = JSONObject(response)
            val dataArray = jsonObject.getJSONArray("data")

            stationList.clear()
            allStationList.clear()

            for (i in 0 until dataArray.length()) {
                val item = dataArray.getJSONObject(i)
                val stationData = StationData(
                    stationId = item.getString("Station_Id"),
                    stationName = item.getString("Station_Name"),
                    stationType = item.getString("Station_type"),
                    stationAddress = item.optString("Station_Address", ""),
                    inChargeName = item.optString("Station_In_Charge_Name", ""),
                    inChargeContact = item.optString("Station_In_Charge_Contact_Number", ""),
                    mgsId = item.optString("mgsId", ""),
                    geographicalArea = item.optString("Geographical_Area", "")
                )

                // Add all stations to allStationList
                allStationList.add(stationData)

                // Only add DBS to the spinner list
                if (item.getString("Station_type") == "Daughter Booster Station") {
                    stationList.add(stationData)
                }
            }

            android.util.Log.d("CreateChallan", "Total stations loaded: ${allStationList.size}, DBS stations: ${stationList.size}")
        } catch (e: Exception) {
            e.printStackTrace()
            throw Exception("Failed to fetch station data")
        }
    }

    private fun loadTransactionsForStation(stationId: String) {
        lifecycleScope.launch {
            try {
                showLoading(true)

                withContext(Dispatchers.IO) {
                    fetchTransactionData(stationId)
                }

                updateTransactionCheckboxes()
                showLoading(false)
            } catch (e: Exception) {
                showLoading(false)
                showToast("Error loading transactions: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    private suspend fun fetchTransactionData(stationId: String) {
        try {
            val response = makeGetRequest(TRANSACTION_API_URL)
            android.util.Log.d("CreateChallan", "API Response: $response")
            val jsonObject = JSONObject(response)
            val dataArray = jsonObject.getJSONArray("data")

            transactionList.clear()
            android.util.Log.d("CreateChallan", "Selected Station ID: $stationId")

            for (i in 0 until dataArray.length()) {
                val item = dataArray.getJSONObject(i)
                transactionList.add(
                    TransactionData(
                        transactionId = item.getString("transaction_id"),
                        stationId = item.getString("station_id"),
                        dateTime = item.getString("date_time"),
                        gasTransferred = item.getString("gas_transferred")
                    )
                )
            }

            android.util.Log.d("CreateChallan", "Total transactions loaded: ${transactionList.size}")
        } catch (e: Exception) {
            e.printStackTrace()
            android.util.Log.e("CreateChallan", "Error: ${e.message}")
            throw Exception("Failed to fetch transaction data")
        }
    }

    private suspend fun fetchTransactionDetails(transactionId: String): TransactionDetails? {
        return try {
            android.util.Log.d("CreateChallan", "Fetching transaction details for: $transactionId")

            // Add transaction_id to URL as query parameter AND in form-data
            val urlWithParams = "$TRANSACTION_DETAILS_API_URL&transaction_id=$transactionId"
            android.util.Log.d("CreateChallan", "Request URL: $urlWithParams")

            // POST request with form-data (matching Postman exactly)
            val response = makePostRequestFormData(urlWithParams, transactionId)

            android.util.Log.d("CreateChallan", "Transaction Details Response: $response")

            val jsonObject = JSONObject(response)
            if (jsonObject.optBoolean("success", false)) {
                val data = jsonObject.getJSONObject("data")
                val details = TransactionDetails(
                    startReading = data.optString("start_reading", "0.00"),
                    closeReading = data.optString("close_reading", "0.00")
                )
                android.util.Log.d("CreateChallan", "MFM Before: ${details.startReading}, MFM After: ${details.closeReading}")
                details
            } else {
                android.util.Log.e("CreateChallan", "API returned success=false: ${jsonObject.optString("message")}")
                null
            }
        } catch (e: Exception) {
            android.util.Log.e("CreateChallan", "Error fetching transaction details: ${e.message}")
            e.printStackTrace()
            null
        }
    }

    private fun setupLCVSpinner() {
        val lcvNames = mutableListOf("-- Select LCV --")
        lcvNames.addAll(lcvList.map { "${it.lcvNum} (${it.registeredTo})" })

        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, lcvNames)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerLCV.adapter = adapter
    }

    private fun setupStationSpinner() {
        val stationNames = mutableListOf("-- Select DBS Station --")
        stationNames.addAll(stationList.map { it.stationName })

        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, stationNames)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerDBS.adapter = adapter
    }

    private fun updateTransactionCheckboxes() {
        layoutTransactionCheckBoxes.removeAllViews()
        selectedTransactions.clear()

        if (transactionList.isEmpty()) {
            val noDataText = TextView(requireContext())
            noDataText.text = "No pending transactions available"
            noDataText.textSize = 14f
            noDataText.setTextColor(resources.getColor(android.R.color.darker_gray))
            noDataText.setPadding(16, 16, 16, 16)
            layoutTransactionCheckBoxes.addView(noDataText)
            updateSelectedCount()
            return
        }

        for (transaction in transactionList) {
            val checkBox = CheckBox(requireContext())
            checkBox.text = "${transaction.transactionId}\n${transaction.dateTime} | ${transaction.gasTransferred} kg"
            checkBox.textSize = 12f
            checkBox.setPadding(8, 12, 8, 12)

            checkBox.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked) {
                    if (!selectedTransactions.contains(transaction)) {
                        selectedTransactions.add(transaction)
                    }
                } else {
                    selectedTransactions.remove(transaction)
                }
                updateSelectedCount()
                updateSummary()
            }

            layoutTransactionCheckBoxes.addView(checkBox)
        }

        updateSelectedCount()
    }

    private fun selectAllTransactions(select: Boolean) {
        selectedTransactions.clear()

        for (i in 0 until layoutTransactionCheckBoxes.childCount) {
            val view = layoutTransactionCheckBoxes.getChildAt(i)
            if (view is CheckBox) {
                view.isChecked = select
                if (select) {
                    val transaction = transactionList[i]
                    selectedTransactions.add(transaction)
                }
            }
        }

        updateSelectedCount()
        updateSummary()
    }

    private fun updateSelectedCount() {
        tvSelectedCount.text = selectedTransactions.size.toString()
    }

    private fun updateSummary() {
        if (selectedTransactions.isEmpty()) {
            cardSummary.visibility = View.GONE
            return
        }

        cardSummary.visibility = View.VISIBLE
        val totalGas = selectedTransactions.sumOf { it.gasTransferred.toDoubleOrNull() ?: 0.0 }

        val summaryText = """
            Total Transactions: ${selectedTransactions.size}
            Total Gas: ${String.format("%.2f", totalGas)} kg
        """.trimIndent()

        tvSummary.text = summaryText
    }

    private fun saveChallan() {
        if (spinnerLCV.selectedItemPosition == 0) {
            showToast("Please select an LCV")
            return
        }

        if (spinnerDBS.selectedItemPosition == 0) {
            showToast("Please select a DBS Station")
            return
        }

        if (selectedTransactions.isEmpty()) {
            showToast("Please select at least one transaction")
            return
        }

        lifecycleScope.launch {
            try {
                showLoading(true)

                val selectedLCV = lcvList[spinnerLCV.selectedItemPosition - 1]
                val selectedStation = stationList[spinnerDBS.selectedItemPosition - 1]
                val challanNumber = challanGenerator.generateRandomChallanNumber()

                // Get MGS station details - find by mgsId first, then fallback to any MGS
                val mgsStation = if (selectedStation.mgsId.isNotEmpty() && selectedStation.mgsId != "NA") {
                    allStationList.find { it.stationId == selectedStation.mgsId }
                } else {
                    allStationList.find { it.stationType == "Mother Gas Station" }
                }

                android.util.Log.d("CreateChallan", "DBS: ${selectedStation.stationName}, MGS: ${mgsStation?.stationName ?: "Not found"}")

                val result = withContext(Dispatchers.IO) {
                    postChallanData(
                        challanNumber,
                        selectedLCV,
                        selectedStation,
                        mgsStation,
                        selectedTransactions
                    )
                }

                showLoading(false)

                if (result) {
                    showToast("Challan saved successfully! Challan No: $challanNumber")
                    resetForm()
                } else {
                    showToast("Failed to save challan")
                }
            } catch (e: Exception) {
                showLoading(false)
                showToast("Error saving challan: ${e.message}")
                e.printStackTrace()
            }
        }
    }

    private suspend fun postChallanData(
        challanNumber: String,
        lcv: LCVData,
        dbsStation: StationData,
        mgsStation: StationData?,
        transactions: List<TransactionData>
    ): Boolean {
        return try {
            // First, fetch all transaction details before saving any challan
            val transactionDetailsMap = mutableMapOf<String, TransactionDetails?>()

            for (transaction in transactions) {
                val details = fetchTransactionDetails(transaction.transactionId)
                transactionDetailsMap[transaction.transactionId] = details
                android.util.Log.d("CreateChallan", "Fetched details for ${transaction.transactionId}: ${details != null}")
            }

            // Now save challans with fetched details
            for (transaction in transactions) {
                val transactionDetails = transactionDetailsMap[transaction.transactionId]

                val gas = transaction.gasTransferred.toDoubleOrNull() ?: 0.0
                val rate = 93.50
                val amount = gas * rate
                val tax = amount * 0.18
                val totalAmount = amount + tax

                val dataObj = JSONObject().apply {
                    // Basic Info
                    put("challan_no", challanNumber)
                    put("lcv_id", lcv.lcvNum)
                    put("cascade_capacity", lcv.capacity)
                    put("station_id", dbsStation.stationId)
                    put("dbs_station_id_ref", dbsStation.stationId)
                    put(
                        "date_reading",
                        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                    )

                    // MFM Readings from transaction details
                    if (transactionDetails != null) {
                        val beforeReading = transactionDetails.startReading.toDoubleOrNull()
                        val afterReading = transactionDetails.closeReading.toDoubleOrNull()

                        if (beforeReading != null && afterReading != null) {
                            put("before_mfm_reading", beforeReading)
                            put("after_mfm_reading", afterReading)
                            android.util.Log.d("CreateChallan", "MFM Readings set - Before: $beforeReading, After: $afterReading")
                        } else {
                            put("before_mfm_reading", JSONObject.NULL)
                            put("after_mfm_reading", JSONObject.NULL)
                            android.util.Log.w("CreateChallan", "MFM readings could not be parsed as numbers")
                        }
                    } else {
                        put("before_mfm_reading", JSONObject.NULL)
                        put("after_mfm_reading", JSONObject.NULL)
                        android.util.Log.w("CreateChallan", "Transaction details not found for ${transaction.transactionId}")
                    }

                    // Gas Values
                    put("filled_gas_kg", gas)
                    put("primary_dbs", gas)
                    put("secondary_dbs", 0.0)

                    // Billing
                    put("rate", rate)
                    put("amount", amount)
                    put("tax", tax)
                    put("total_amount", totalAmount)

                    put("transaction_id", transaction.transactionId)

                    // MGS Data (complete details)
                    if (mgsStation != null) {
                        put("mgs_station_name", mgsStation.stationName)
                        put("mgs_station_id", mgsStation.stationId)
                        put("mgs_station_type", mgsStation.stationType)
                        put("mgs_station_address", mgsStation.stationAddress)
                    } else {
                        put("mgs_station_name", "")
                        put("mgs_station_id", "")
                        put("mgs_station_type", "Mother Gas Station")
                        put("mgs_station_address", "")
                    }

                    // DBS Data (complete details)
                    put("dbs_station_name", dbsStation.stationName)
                    put("dbs_station_id", dbsStation.stationId)
                    put("dbs_station_type", dbsStation.stationType)
                    put("dbs_station_address", dbsStation.stationAddress)
                }

                val wrapper = JSONObject().apply {
                    put("apicall", "save_challan")
                    put("data", dataObj)
                }

                val saveUrl = SAVE_CHALLAN_API_URL.replace("//API", "/API")
                val response = makePostRequest(saveUrl, wrapper.toString())

                android.util.Log.d(
                    "CreateChallan",
                    "SAVE response for ${transaction.transactionId}: $response"
                )

                val responseJson = JSONObject(response)
                val ok = responseJson.optBoolean("success", false)

                if (!ok) {
                    android.util.Log.e(
                        "CreateChallan",
                        "Save failed for ${transaction.transactionId}: ${responseJson.optString("message")}"
                    )
                    return false
                }
            }

            true

        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun makeGetRequest(urlString: String): String {
        val url = URL(urlString)
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "GET"
        connection.connectTimeout = 15000
        connection.readTimeout = 15000

        return try {
            val responseCode = connection.responseCode
            if (responseCode == HttpURLConnection.HTTP_OK) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                throw Exception("HTTP Error: $responseCode")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun makePostRequest(urlString: String, jsonData: String): String {
        val url = URL(urlString)
        val connection = url.openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.setRequestProperty("Content-Type", "application/json")
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.doOutput = true

        return try {
            connection.outputStream.use { os ->
                val input = jsonData.toByteArray(Charsets.UTF_8)
                os.write(input, 0, input.size)
            }

            val responseCode = connection.responseCode
            val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
            stream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun makePostRequestFormData(urlString: String, transactionId: String): String {
        val boundary = "----WebKitFormBoundary" + System.currentTimeMillis()
        val url = URL(urlString)
        val connection = url.openConnection() as HttpURLConnection

        connection.requestMethod = "POST"
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        connection.setRequestProperty("Accept", "application/json")
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        connection.doOutput = true
        connection.doInput = true

        return try {
            connection.outputStream.use { os ->
                val writer = OutputStreamWriter(os, Charsets.UTF_8).buffered()
                // field
                writer.append("--$boundary").append("\r\n")
                writer.append("Content-Disposition: form-data; name=\"transaction_id\"").append("\r\n")
                writer.append("\r\n")
                writer.append(transactionId).append("\r\n")   // <- NO extra quotes
                // optional: other fields here
                writer.append("--$boundary--").append("\r\n")
                writer.flush()
            }

            val responseCode = connection.responseCode
            val stream = if (responseCode in 200..299) connection.inputStream else connection.errorStream
            stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }


    private fun resetForm() {
        spinnerLCV.setSelection(0)
        spinnerDBS.setSelection(0)
        selectedTransactions.clear()
        transactionList.clear()
        layoutTransactionCheckBoxes.removeAllViews()
        tvSelectedCount.text = "0"
        cardSummary.visibility = View.GONE
    }

    private fun showLoading(show: Boolean) {
        btnView.isEnabled = !show
        btnView.text = if (show) "LOADING..." else "SAVE CHALLANS"
    }

    private fun showToast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
    }

    // Data classes
    data class LCVData(
        val lcvNum: String,
        val registeredTo: String,
        val capacity: String
    )

    data class StationData(
        val stationId: String,
        val stationName: String,
        val stationType: String,
        val stationAddress: String = "",
        val inChargeName: String = "",
        val inChargeContact: String = "",
        val mgsId: String = "",
        val geographicalArea: String = ""
    )

    data class TransactionData(
        val transactionId: String,
        val stationId: String,
        val dateTime: String,
        val gasTransferred: String
    )

    data class TransactionDetails(
        val startReading: String,
        val closeReading: String
    )
}