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

    // Store pressure reading, image URL, captured image, and gauge model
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
        }

        binding.lcvTv.text = lcv
        binding.stageTv.text = "Stage: $stage"

        observeStationData()
        observePhotoResult()

        // Pressure gauge image click
        binding.pressureGuage.setOnClickListener {
            navigateToPhotoFragment(type = 2)
        }

        // LP gauge click
        binding.lpGuage?.setOnClickListener {
            navigateToPhotoFragment(type = 1)
        }

        // MP gauge click
        binding.mpGuage?.setOnClickListener {
            navigateToPhotoFragment(type = 2)
        }

        // HP gauge click
        binding.hpGuage?.setOnClickListener {
            navigateToPhotoFragment(type = 3)
        }

        // Proceed button
        binding.updateBt.setOnClickListener {
            handleProceed()
        }
    }

    private fun observeStationData() {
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

            // Observe reading
            handle.getLiveData<String>("reading").observe(viewLifecycleOwner) { reading ->
                if (reading != null) {
                    pressureReading = reading
                    binding.manualPressure.setText(reading)
                    Log.d("ReadingFrag", "Received reading: $reading")
                }
            }

            // Observe image URL from API
            handle.getLiveData<String>("imageUrl").observe(viewLifecycleOwner) { imageUrl ->
                if (imageUrl != null) {
                    pressureImageUrl = imageUrl
                    Log.d("ReadingFrag", "Received imageUrl: $imageUrl")
                }
            }

            // Observe gauge model
            handle.getLiveData<String>("gaugeModel").observe(viewLifecycleOwner) { gaugeModel ->
                if (gaugeModel != null) {
                    selectedGaugeModel = gaugeModel
                    Log.d("ReadingFrag", "Received gauge model: $gaugeModel")
                }
            }

            // Observe captured image as Base64
            handle.getLiveData<String>("imageBase64").observe(viewLifecycleOwner) { imageBase64 ->
                if (imageBase64 != null) {
                    try {
                        val decodedBytes = Base64.decode(imageBase64, Base64.DEFAULT)
                        capturedImageBitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)

                        // Display captured image in pressure gauge ImageView
                        binding.pressureGuage.setImageBitmap(capturedImageBitmap)
                        binding.pressureGuage.scaleType = android.widget.ImageView.ScaleType.CENTER_CROP

                        Log.d("ReadingFrag", "Captured image displayed in pressure gauge")
                        Toast.makeText(requireContext(), "✓ Image captured", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Log.e("ReadingFrag", "Error decoding image: ${e.message}")
                    }
                }
            }

            // Observe type
            handle.getLiveData<Int>("type").observe(viewLifecycleOwner) { type ->
                Log.d("ReadingFrag", "Received type: $type")
            }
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

        // First upload the image to server, then submit residual gas data
        uploadImageToServer(gasTransferred)
    }

    private fun uploadImageToServer(gasTransferred: String) {
        val bitmap = capturedImageBitmap
        if (bitmap == null) {
            Toast.makeText(requireContext(), "No image to upload", Toast.LENGTH_SHORT).show()
            resetButton()
            return
        }

        Log.d("ReadingFrag", "Uploading image to server...")

        // Convert bitmap to JPEG bytes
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

                // Now submit residual gas data with all info
                submitResidualGas(gasTransferred, uploadedImageUrl)
            } else {
                val errorMsg = json.optString("message", "Image upload failed")
                Toast.makeText(requireContext(), errorMsg, Toast.LENGTH_LONG).show()
                resetButton()
            }
        } catch (e: Exception) {
            Log.e("ReadingFrag", "Error parsing image upload response: ${e.message}")
            // Continue with residual gas submission even if image upload parsing fails
            submitResidualGas(gasTransferred, pressureImageUrl ?: "")
        }
    }

    private fun handleImageUploadError(error: VolleyError, gasTransferred: String) {
        Log.e("ReadingFrag", "Image upload error: ${error.message}")

        // Continue with residual gas submission even if image upload fails
        Toast.makeText(requireContext(), "Image upload failed, continuing...", Toast.LENGTH_SHORT).show()
        submitResidualGas(gasTransferred, pressureImageUrl ?: "")
    }

    private fun submitResidualGas(gasTransferred: String, uploadedImageUrl: String) {
        val url = "$RESIDUAL_API_URL?action=calculate_residual"

        Log.d("ReadingFrag", "Submitting residual gas data...")
        Log.d("ReadingFrag", "Gas Transferred: $gasTransferred")
        Log.d("ReadingFrag", "LCV No: $lcv")
        Log.d("ReadingFrag", "Station ID: $nearestStationId")
        Log.d("ReadingFrag", "Gauge Model: $selectedGaugeModel")
        Log.d("ReadingFrag", "Image URL: $uploadedImageUrl")

        val request = object : VolleyMultipartRequest(
            Method.POST,
            url,
            Response.Listener<NetworkResponse> { response ->
                handleAPISuccess(String(response.data))
            },
            Response.ErrorListener { error ->
                handleAPIError(error)
            }
        ) {
            override fun getParams(): MutableMap<String, String> {
                return hashMapOf(
                    "gas_transferred" to gasTransferred,
                    "lcv_no" to lcv,
                    "station_id" to (nearestStationId ?: ""),
                    "gauge_model" to (selectedGaugeModel ?: "BAUMER"),
                    "image_url" to uploadedImageUrl,
                    "trans_id" to transId,
                    "mgs_id" to mgsId,
                    "dbs_id" to dbsId,
                    "stage" to stage.toString(),
                    "operator_id" to username
                )
            }

            override fun getHeaders(): MutableMap<String, String> {
                return hashMapOf(
                    "Content-Type" to "application/x-www-form-urlencoded",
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

        // Try to extract more error info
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
        }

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