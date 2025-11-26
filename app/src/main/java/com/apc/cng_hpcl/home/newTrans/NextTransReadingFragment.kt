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
import com.android.volley.toolbox.StringRequest
import com.android.volley.toolbox.Volley
import com.apc.cng_hpcl.R
import com.apc.cng_hpcl.databinding.NextTransReadingFragBinding
import org.json.JSONObject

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

    // Store pressure reading, image URL, and captured image
    private var pressureReading: String? = null
    private var pressureImageUrl: String? = null
    private var capturedImageBitmap: Bitmap? = null

    private val RESIDUAL_API_URL = "https://www.cng-suvidha.in/CNGPortal/staging_test_dispenser/dispenser/API/lcv_residual_gas_api.php?action=calculate_residual"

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

            // Observe image URL
            handle.getLiveData<String>("imageUrl").observe(viewLifecycleOwner) { imageUrl ->
                if (imageUrl != null) {
                    pressureImageUrl = imageUrl
                    Log.d("ReadingFrag", "Received imageUrl: $imageUrl")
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

                        Log.d("ReadingFrag", "Captured image displayed")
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

        if (lcv.isEmpty()) {
            Toast.makeText(requireContext(), "LCV number missing!", Toast.LENGTH_SHORT).show()
            return
        }

        binding.updateBt.isEnabled = false
        binding.updateBt.text = "Processing..."

        submitResidualGas(gasTransferred, lcv)
    }

    private fun submitResidualGas(gasTransferred: String, lcvNo: String) {
        val url = "$RESIDUAL_API_URL&gas_transferred=$gasTransferred&lcv_no=$lcvNo"

        Log.d("ReadingFrag", "API URL: $url")

        val request = object : StringRequest(
            Method.POST,
            url,
            Response.Listener { response ->
                handleAPISuccess(response)
            },
            Response.ErrorListener { error ->
                handleAPIError(error)
            }
        ) {
            override fun getParams(): MutableMap<String, String> {
                return hashMapOf(
                    "gas_transferred" to gasTransferred,
                    "lcv_no" to lcvNo
                )
            }

            override fun getHeaders(): MutableMap<String, String> {
                return hashMapOf(
                    "Content-Type" to "application/x-www-form-urlencoded"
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
                Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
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

        val errorMessage = when (error) {
            is NoConnectionError -> "No internet connection"
            is TimeoutError -> "Request timeout"
            is ServerError -> "Server error"
            else -> "Failed to submit data"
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