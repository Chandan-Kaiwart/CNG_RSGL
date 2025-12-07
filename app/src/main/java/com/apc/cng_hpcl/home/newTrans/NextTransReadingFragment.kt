package com.apc.cng_hpcl.home.newTrans

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.Navigation
import androidx.navigation.fragment.findNavController
import com.android.volley.*
import com.android.volley.toolbox.Volley
import com.apc.cng_hpcl.ImageUpload.VolleyMultipartRequest
import com.apc.cng_hpcl.R
import com.apc.cng_hpcl.databinding.NextTransReadingFragBinding
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets

class NextTransReadingFragment : Fragment() {

    private var _binding: NextTransReadingFragBinding? = null
    private val binding get() = _binding!!

    private val vm: TransViewModel by activityViewModels()

    private var username: String = ""
    private var lcv: String = ""
    private var transId: String = ""
    private var mgsId: String = ""
    private var dbsId: String = ""
    private var stage: Int = 0
    private var cascadeCapacity: Double = 0.0 // ✅ Store capacity

    private var pressureReading: String? = null
    private var pressureImageUrl: String? = null
    private var capturedImageBitmap: Bitmap? = null
    private var selectedGaugeModel: String? = null
    private var nearestStationId: String? = null

    private val RESIDUAL_API_URL = "https://www.cng-suvidha.in/CNGPortal/staging_test_dispenser/dispenser/API/lcv_residual_gas_api.php"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = NextTransReadingFragBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        arguments?.let {
            username = it.getString("username", "") ?: ""
            lcv = it.getString("lcv", "") ?: ""
            transId = it.getString("transId", "") ?: ""
            mgsId = it.getString("mgsId", "") ?: ""
            dbsId = it.getString("dbsId", "") ?: ""
            stage = it.getInt("stage", 0)

            // ✅ Get cascade capacity
            val capacityStr = it.getString("cascade_capacity", "0")
            cascadeCapacity = capacityStr.toDoubleOrNull() ?: 0.0

            Log.d("ReadingFrag", "Cascade Capacity: $cascadeCapacity kg")
        }

        Log.d("ReadingFrag", "Arguments - mgsId: '$mgsId', transId: '$transId', dbsId: '$dbsId'")

        binding.lcvTv.text = lcv
        binding.stageTv.text = "Stage: $stage"

        // ✅ Show prev_mass layout
        binding.prevLL.visibility = View.VISIBLE

        observeStationData()
        observePhotoResult()

        binding.pressureGuage.setOnClickListener {
            navigateToPhotoFragment(type = 2)
        }

        binding.lpGuage?.setOnClickListener {
            navigateToPhotoFragment(type = 1)
        }

        binding.mpGuage?.setOnClickListener {
            navigateToPhotoFragment(type = 2)
        }

        binding.hpGuage?.setOnClickListener {
            navigateToPhotoFragment(type = 3)
        }

        binding.updateBt.setOnClickListener {
            handleProceed()
        }
    }

    private fun observeStationData() {
        vm.mgsId.observe(viewLifecycleOwner) { mgsIdValue ->
            if (!mgsIdValue.isNullOrEmpty() && mgsId.isEmpty()) {
                mgsId = mgsIdValue
                Log.d("ReadingFrag", "MGS ID from ViewModel: $mgsId")
            }
        }

        vm.dbsId.observe(viewLifecycleOwner) { dbsIdValue ->
            if (!dbsIdValue.isNullOrEmpty() && dbsId.isEmpty()) {
                dbsId = dbsIdValue
                Log.d("ReadingFrag", "DBS ID from ViewModel: $dbsId")
            }
        }

        vm.transId.observe(viewLifecycleOwner) { transIdValue ->
            if (!transIdValue.isNullOrEmpty() && transId.isEmpty()) {
                transId = transIdValue
                Log.d("ReadingFrag", "Trans ID from ViewModel: $transId")
            }
        }

        vm.stationId.observe(viewLifecycleOwner) { stationId ->
            if (!stationId.isNullOrEmpty()) {
                nearestStationId = stationId
                binding.stageTv.visibility = View.VISIBLE
                binding.stageTv.text = "स्टेशन: $stationId"
                Log.d("ReadingFrag", "Station ID: $stationId")
            }
        }
    }

    private fun observePhotoResult() {
        findNavController().currentBackStackEntry?.savedStateHandle?.let { handle ->

            handle.getLiveData<String>("reading").observe(viewLifecycleOwner) { reading ->
                if (reading != null) {
                    pressureReading = reading
                    binding.manualPressure.setText(reading)

                    // ✅ Calculate and display mass when pressure is received
                    calculateAndDisplayMass(reading)

                    Log.d("ReadingFrag", "Received reading: $reading")
                }
            }

            handle.getLiveData<String>("imageUrl").observe(viewLifecycleOwner) { imageUrl ->
                if (imageUrl != null) {
                    pressureImageUrl = imageUrl
                    Log.d("ReadingFrag", "Received imageUrl: $imageUrl")
                }
            }

            handle.getLiveData<String>("gaugeModel").observe(viewLifecycleOwner) { gaugeModel ->
                if (gaugeModel != null) {
                    selectedGaugeModel = gaugeModel
                    Log.d("ReadingFrag", "Received gauge model: $gaugeModel")
                }
            }

            handle.getLiveData<String>("imageBase64").observe(viewLifecycleOwner) { imageBase64 ->
                if (imageBase64 != null) {
                    try {
                        val decodedBytes = Base64.decode(imageBase64, Base64.DEFAULT)
                        capturedImageBitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)

                        binding.pressureGuage.setImageBitmap(capturedImageBitmap)
                        binding.pressureGuage.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP

                        Log.d("ReadingFrag", "Captured image displayed in pressure gauge")
                        Toast.makeText(requireContext(), "✓ Image captured", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Log.e("ReadingFrag", "Error decoding image: ${e.message}")
                    }
                }
            }

            handle.getLiveData<Int>("type").observe(viewLifecycleOwner) { type ->
                Log.d("ReadingFrag", "Received type: $type")
            }
        }
    }

    // ✅ Calculate and display residual gas (capacity - gas transferred)
    private fun calculateAndDisplayMass(pressureStr: String) {
        try {
            val gasTransferred = pressureStr.toDoubleOrNull() ?: 0.0

            if (cascadeCapacity <= 0.0) {
                binding.prevMass.text = "0.00"
                return
            }

            // Formula: residual_gas = capacity - gas_transferred
            // This shows how much gas will remain in LCV after transfer
            val residualGas = cascadeCapacity - gasTransferred

            // Ensure residual is not negative
            val displayValue = if (residualGas < 0.0) 0.0 else residualGas

            binding.prevMass.text = String.format("%.2f", displayValue)

            Log.d("ReadingFrag", "Residual Gas: $displayValue kg (Capacity: $cascadeCapacity kg, Transferred: $gasTransferred kg)")

        } catch (e: Exception) {
            Log.e("ReadingFrag", "Error calculating residual gas: ${e.message}")
            binding.prevMass.text = "0.00"
        }
    }

    private fun handleProceed() {
        val gasTransferred = binding.manualPressure.text.toString().trim()

        if (gasTransferred.isEmpty()) {
            Toast.makeText(requireContext(), "Please capture or enter pressure reading!", Toast.LENGTH_SHORT).show()
            return
        }

        if (capturedImageBitmap == null) {
            Toast.makeText(requireContext(), "Please capture gauge image first!", Toast.LENGTH_SHORT).show()
            return
        }

        if (lcv.isEmpty()) {
            Toast.makeText(requireContext(), "LCV number missing!", Toast.LENGTH_SHORT).show()
            return
        }

        binding.updateBt.isEnabled = false
        binding.updateBt.text = "Processing..."

        if (!pressureImageUrl.isNullOrEmpty()) {
            Log.d("ReadingFrag", "Using existing image URL: $pressureImageUrl")
            submitResidualGas(gasTransferred, pressureImageUrl!!)
        } else {
            uploadImageToServer(gasTransferred)
        }
    }

    private fun uploadImageToServer(gasTransferred: String) {
        val bitmap = capturedImageBitmap
        if (bitmap == null) {
            Toast.makeText(requireContext(), "No image to upload", Toast.LENGTH_SHORT).show()
            resetButton()
            return
        }

        Log.d("ReadingFrag", "Uploading image to server...")

        val byteArrayOutputStream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, byteArrayOutputStream)
        val imageBytes = byteArrayOutputStream.toByteArray()

        val uploadUrl = "https://www.cng-suvidha.in/CNGPortal/staging_test_dispenser/dispenser/API/upload_gauge_image.php"

        val request = object : VolleyMultipartRequest(
            Method.POST,
            uploadUrl,
            Response.Listener<NetworkResponse> { response ->
                handleImageUploadSuccess(String(response.data), gasTransferred)
            },
            Response.ErrorListener { error ->
                handleImageUploadError(error, gasTransferred)
            }
        ) {
            override fun getParams(): MutableMap<String, String> {
                return hashMapOf(
                    "lcv_no" to lcv,
                    "trans_id" to transId,
                    "gauge_model" to (selectedGaugeModel ?: "BAUMER"),
                    "station_id" to (nearestStationId ?: ""),
                    "reading" to (pressureReading ?: "")
                )
            }

            override fun getByteData(): MutableMap<String, DataPart> {
                return hashMapOf(
                    "gauge_image" to DataPart(
                        "gauge_${lcv}_${System.currentTimeMillis()}.jpg",
                        imageBytes,
                        "image/jpeg"
                    )
                )
            }

            override fun getHeaders(): MutableMap<String, String> {
                return hashMapOf(
                    "Accept" to "application/json",
                    "Connection" to "close"
                )
            }
        }

        request.retryPolicy = DefaultRetryPolicy(
            60000,
            0,
            DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
        )

        Volley.newRequestQueue(requireContext()).add(request)
    }

    private fun handleImageUploadSuccess(response: String, gasTransferred: String) {
        Log.d("ReadingFrag", "Image upload response: $response")

        try {
            val json = JSONObject(response)
            val status = json.optString("status", "")

            if (status == "success") {
                val uploadedImageUrl = json.optString("image_url", "")
                Log.d("ReadingFrag", "Image uploaded successfully: $uploadedImageUrl")
                submitResidualGas(gasTransferred, uploadedImageUrl)
            } else {
                val errorMsg = json.optString("message", "Image upload failed")
                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                resetButton()
            }
        } catch (e: Exception) {
            Log.e("ReadingFrag", "Error parsing image upload response: ${e.message}")
            val fallbackUrl = pressureImageUrl ?: ""
            if (fallbackUrl.isNotEmpty()) {
                Log.d("ReadingFrag", "Using fallback image URL: $fallbackUrl")
                submitResidualGas(gasTransferred, fallbackUrl)
            } else {
                Toast.makeText(requireContext(), "Image upload failed. Please try again.", Toast.LENGTH_SHORT).show()
                resetButton()
            }
        }
    }

    private fun handleImageUploadError(error: VolleyError, gasTransferred: String) {
        Log.e("ReadingFrag", "Image upload error: ${error.message}")

        if (error.networkResponse != null) {
            val statusCode = error.networkResponse.statusCode
            Log.e("ReadingFrag", "Upload error status code: $statusCode")
            try {
                val errorBody = String(error.networkResponse.data, StandardCharsets.UTF_8)
                Log.e("ReadingFrag", "Upload error body: $errorBody")
            } catch (e: Exception) {
                Log.e("ReadingFrag", "Could not read error body: ${e.message}")
            }
        }

        val fallbackUrl = pressureImageUrl ?: ""
        if (fallbackUrl.isNotEmpty()) {
            Log.d("ReadingFrag", "Image upload failed (404), using existing URL: $fallbackUrl")
            Toast.makeText(requireContext(), "Using existing image, continuing...", Toast.LENGTH_SHORT).show()
            submitResidualGas(gasTransferred, fallbackUrl)
        } else {
            Toast.makeText(requireContext(), "Image upload failed. Please try again.", Toast.LENGTH_SHORT).show()
            resetButton()
        }
    }

    private fun submitResidualGas(gasTransferred: String, uploadedImageUrl: String) {
        val url = "$RESIDUAL_API_URL?action=calculate_residual"

        val mgsIdToSend = if (mgsId.isEmpty() && !nearestStationId.isNullOrEmpty()) {
            nearestStationId!!
        } else {
            mgsId
        }

        Log.d("ReadingFrag", "=== Submitting residual gas data ===")
        Log.d("ReadingFrag", "Gas Transferred: $gasTransferred")
        Log.d("ReadingFrag", "LCV No: $lcv")
        Log.d("ReadingFrag", "Image URL: $uploadedImageUrl")

        // ✅ Use regular JsonObjectRequest instead of multipart
        val params = JSONObject().apply {
            put("gas_transferred", gasTransferred)
            put("lcv_no", lcv)
            put("station_id", nearestStationId ?: "")
            put("gauge_model", selectedGaugeModel ?: "BAUMER")
            put("trans_id", transId)
            put("mgs_id", mgsIdToSend)
            put("dbs_id", dbsId)
            put("stage", stage.toString())
            put("operator_id", username)
            put("pressure_image", uploadedImageUrl) // ✅ Send URL instead of bytes
        }

        Log.d("ReadingFrag", "=== Sending Parameters ===")
        Log.d("ReadingFrag", "Params: $params")

        val request = object : com.android.volley.toolbox.JsonObjectRequest(
            Method.POST,
            url,
            params,
            { response ->
                handleAPISuccess(response.toString())
            },
            { error ->
                handleAPIError(error)
            }
        ) {
            override fun getHeaders(): MutableMap<String, String> {
                return hashMapOf(
                    "Content-Type" to "application/json",
                    "Accept" to "application/json"
                )
            }
        }

        request.retryPolicy = DefaultRetryPolicy(
            30000,
            DefaultRetryPolicy.DEFAULT_MAX_RETRIES,
            DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
        )

        Volley.newRequestQueue(requireContext()).add(request)
    }

    private fun handleAPISuccess(response: String) {
        Log.d("ReadingFrag", "API Response: $response")

        try {
            val json = JSONObject(response)
            val status = json.optString("status", "")
            val message = json.optString("message", "Success")

            if (status == "success" || json.has("residual_gas")) {
                Toast.makeText(requireContext(), "✓ $message", Toast.LENGTH_SHORT).show()
                navigateToNewDash()
            } else {
                val errorMsg = json.optString("error", "Failed to submit data")
                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                resetButton()
            }
        } catch (e: Exception) {
            Log.e("ReadingFrag", "Parse error: ${e.message}")
            Toast.makeText(requireContext(), "Error processing response", Toast.LENGTH_SHORT).show()
            resetButton()
        }
    }

    private fun handleAPIError(error: VolleyError) {
        Log.e("ReadingFrag", "API Error: ${error.message}")
        error.printStackTrace()

        val errorMessage = when (error) {
            is NoConnectionError -> "No internet connection"
            is TimeoutError -> "Request timeout"
            is ServerError -> "Server error"
            else -> "Failed to submit data"
        }

        if (error.networkResponse != null) {
            try {
                val statusCode = error.networkResponse.statusCode
                val resBody = String(error.networkResponse.data, StandardCharsets.UTF_8)
                Log.e("ReadingFrag", "Error Response ($statusCode): $resBody")
            } catch (e: Exception) {
                Log.e("ReadingFrag", "Error parsing error response: ${e.message}")
            }
        }

        Toast.makeText(requireContext(), errorMessage, Toast.LENGTH_LONG).show()
        resetButton()
    }

    private fun navigateToNewDash() {
        try {
            findNavController().navigate(R.id.action_readingFragment_to_newDashFrag)
        } catch (e: Exception) {
            Log.e("ReadingFrag", "Navigation error: ${e.message}")
            Toast.makeText(requireContext(), "Navigation failed", Toast.LENGTH_SHORT).show()
            resetButton()
        }
    }

    private fun resetButton() {
        binding.updateBt.isEnabled = true
        binding.updateBt.text = "आगे बढ़ें / Proceed"
    }

    private fun navigateToPhotoFragment(type: Int) {
        val bundle = Bundle().apply {
            putString("username", username)
            putString("lcv", lcv)
            putString("transId", transId)
            putString("mgsId", mgsId)
            putString("dbsId", dbsId)
            putInt("type", type)
            putInt("stage", stage)
            putString("opId", username)
            putString("cascade_capacity", cascadeCapacity.toString()) // ✅ Pass to photo fragment
        }

        Log.d("ReadingFrag", "Navigating to photo fragment with mgsId: '$mgsId', dbsId: '$dbsId'")

        Navigation.findNavController(requireView()).navigate(
            R.id.action_readingFragment_to_simplifiedPhotoFrag,
            bundle
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        capturedImageBitmap?.recycle()
        capturedImageBitmap = null
        _binding = null
    }
}