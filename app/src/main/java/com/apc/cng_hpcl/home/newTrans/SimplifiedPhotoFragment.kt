package com.apc.cng_hpcl.home.newTrans

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.Toast
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.navigation.fragment.findNavController
import com.android.volley.*
import com.android.volley.toolbox.Volley
import com.apc.cng_hpcl.ImageUpload.EndPoints
import com.apc.cng_hpcl.ImageUpload.VolleyMultipartRequest
import com.apc.cng_hpcl.R
import com.apc.cng_hpcl.databinding.NewTransPhotoFragBinding
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executor

class SimplifiedPhotoFragment : Fragment() {

    private var _binding: NewTransPhotoFragBinding? = null
    private val binding get() = _binding!!

    private val vm: TransViewModel by activityViewModels()

    private lateinit var imageCapture: ImageCapture
    private lateinit var cameraProvider: ProcessCameraProvider
    private var camera: Camera? = null
    private var preview: Preview? = null

    // Store captured bitmap for preview and upload
    private var capturedBitmap: Bitmap? = null
    private var imageRotationDegrees: Int = 0

    private var username: String = ""
    private var lcv: String = ""
    private var transId: String = ""
    private var mgsId: String = ""
    private var dbsId: String = ""
    private var stage: Int = 0
    private var type: Int = -1
    private var url: String = ""

    // Selected gauge model
    private var selectedGaugeModel: String = "BAUMER"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = NewTransPhotoFragBinding.inflate(inflater, container, false)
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
            type = it.getInt("type", -1)
            stage = it.getInt("stage", 0)
        }

        // Default URL (will be updated based on selection)
        url = EndPoints.UPLOAD_URL_PRESSURE_BAUMER

        initializeViews()
        setupGaugeModelSpinner()
        setupCamera()
    }

    private fun setupGaugeModelSpinner() {
        val gaugeModels = arrayOf("BAUMER", "RADIX", "WIKA")

        val adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_item,
            gaugeModels
        )
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)

        binding.gaugeModelSpinner.adapter = adapter

        binding.gaugeModelSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedGaugeModel = gaugeModels[position]

                // Update URL based on selected model
                url = when (selectedGaugeModel) {
                    "BAUMER" -> EndPoints.UPLOAD_URL_PRESSURE_BAUMER
                    "RADIX" -> EndPoints.UPLOAD_URL_PRESSURE_RADIX
                    "WIKA" -> EndPoints.UPLOAD_URL_PRESSURE_WIKA
                    else -> EndPoints.UPLOAD_URL_PRESSURE_BAUMER
                }

                Log.d("PhotoFrag", "Selected Model: $selectedGaugeModel, URL: $url")
                Toast.makeText(requireContext(), "Model: $selectedGaugeModel", Toast.LENGTH_SHORT).show()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {
                // Default to BAUMER
                selectedGaugeModel = "BAUMER"
                url = EndPoints.UPLOAD_URL_PRESSURE_BAUMER
            }
        }
    }

    private fun initializeViews() {
        // Hide unnecessary UI elements
        binding.caNumber.visibility = View.GONE
        binding.presSpin.visibility = View.GONE
        binding.tempSpin.visibility = View.GONE
        binding.lls.visibility = View.GONE
        binding.pb.visibility = View.GONE

        // Initially show capture mode
        showCaptureMode()

        // Torch button
        binding.torchFab.visibility = View.VISIBLE
        binding.torchFab.setOnClickListener {
            toggleTorch()
        }

        // Capture button - capture image only
        binding.capBt.setOnClickListener {
            captureImage()
        }

        // Submit button - upload captured image to API
        binding.subBt.setOnClickListener {
            uploadCapturedImageToAPI()
        }

        // Retake button - restart camera
        binding.prevTv.setOnClickListener {
            retakeImage()
        }
    }

    private fun showCaptureMode() {
        binding.verTv.text = "Focus on gauge numbers clearly"
        binding.capBt.visibility = View.VISIBLE
        binding.capBt.text = "📷 Capture Photo"
        binding.capBt.isEnabled = true
        binding.subBt.visibility = View.GONE
        binding.prevTv.visibility = View.GONE
        binding.previewView.visibility = View.VISIBLE
        capturedBitmap = null
    }

    private fun showPreviewMode() {
        binding.verTv.text = "✓ Image captured! Review and submit"
        binding.capBt.visibility = View.GONE
        binding.subBt.visibility = View.VISIBLE
        binding.subBt.text = "✓ Submit & Process"
        binding.subBt.isEnabled = true
        binding.prevTv.visibility = View.VISIBLE
        binding.prevTv.text = "🔄 Retake Photo"
    }

    private fun setupCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireContext())

        cameraProviderFuture.addListener({
            cameraProvider = cameraProviderFuture.get()
            bindCamera()
        }, ContextCompat.getMainExecutor(requireContext()))
    }

    private fun bindCamera() {
        preview = Preview.Builder()
            .build()

        imageCapture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setFlashMode(ImageCapture.FLASH_MODE_OFF)
            .setTargetRotation(binding.previewView.display.rotation)
            .build()

        val cameraSelector = CameraSelector.Builder()
            .requireLensFacing(CameraSelector.LENS_FACING_BACK)
            .build()

        preview?.setSurfaceProvider(binding.previewView.surfaceProvider)

        try {
            cameraProvider.unbindAll()
            camera = cameraProvider.bindToLifecycle(
                viewLifecycleOwner,
                cameraSelector,
                preview,
                imageCapture
            )
        } catch (e: Exception) {
            Log.e("PhotoFrag", "Camera binding failed", e)
            Toast.makeText(requireContext(), "Camera error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleTorch() {
        camera?.let {
            val currentState = it.cameraInfo.torchState.value ?: TorchState.OFF
            it.cameraControl.enableTorch(currentState == TorchState.OFF)
        }
    }

    private fun captureImage() {
        binding.capBt.isEnabled = false
        binding.capBt.text = "Capturing..."

        val timestamp = System.currentTimeMillis()
        val contentValues = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "gauge_$timestamp")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        }

        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(
                requireContext().contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            ).build(),
            getExecutor(),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    try {
                        val savedUri = outputFileResults.savedUri!!

                        // Read EXIF data to get proper rotation
                        val exifRotation = getExifRotation(savedUri)
                        imageRotationDegrees = exifRotation

                        Log.d("PhotoFrag", "EXIF rotation: $exifRotation degrees")

                        if (Build.VERSION.SDK_INT >= 28) {
                            val source = android.graphics.ImageDecoder.createSource(
                                requireContext().contentResolver,
                                savedUri
                            )
                            val bitmap = android.graphics.ImageDecoder.decodeBitmap(source)

                            Log.d("PhotoFrag", "Original bitmap: ${bitmap.width}x${bitmap.height}")

                            // Apply proper rotation based on EXIF
                            val rotatedBitmap = if (exifRotation != 0) {
                                rotateBitmap(bitmap, exifRotation.toFloat())
                            } else {
                                bitmap
                            }

                            Log.d("PhotoFrag", "Rotated bitmap: ${rotatedBitmap.width}x${rotatedBitmap.height}")

                            // Resize to optimal size for API (not too small, not too large)
                            capturedBitmap = resizeForAPI(rotatedBitmap)

                            Log.d("PhotoFrag", "Final bitmap: ${capturedBitmap?.width}x${capturedBitmap?.height}")

                            // Stop camera preview and show captured image
                            stopCameraAndShowPreview()

                            Toast.makeText(
                                requireContext(),
                                "Photo captured! Review and submit",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } catch (e: Exception) {
                        Log.e("PhotoFrag", "Image processing error", e)
                        showError("Image processing failed: ${e.message}")
                        binding.capBt.isEnabled = true
                        binding.capBt.text = "📷 Capture Photo"
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e("PhotoFrag", "Capture error", exception)
                    showError("Capture error: ${exception.message}")
                    binding.capBt.isEnabled = true
                    binding.capBt.text = "📷 Capture Photo"
                }
            }
        )
    }

    private fun getExifRotation(uri: android.net.Uri): Int {
        return try {
            requireContext().contentResolver.openInputStream(uri)?.use { inputStream ->
                val exif = ExifInterface(inputStream)
                when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            } ?: 0
        } catch (e: Exception) {
            Log.e("PhotoFrag", "Error reading EXIF", e)
            0
        }
    }

    private fun rotateBitmap(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return bitmap

        val matrix = Matrix()
        matrix.postRotate(degrees)
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun resizeForAPI(bitmap: Bitmap): Bitmap {
        val maxDimension = 2048 // Good balance between quality and file size
        val minDimension = 1024 // Ensure minimum quality

        val width = bitmap.width
        val height = bitmap.height
        val maxSize = maxOf(width, height)
        val minSize = minOf(width, height)

        return when {
            // Image too large - scale down
            maxSize > maxDimension -> {
                val scale = maxDimension.toFloat() / maxSize
                scaleBitmap(bitmap, scale)
            }
            // Image too small - scale up
            minSize < minDimension -> {
                val scale = minDimension.toFloat() / minSize
                scaleBitmap(bitmap, scale)
            }
            // Perfect size
            else -> bitmap
        }
    }

    private fun scaleBitmap(bitmap: Bitmap, scale: Float): Bitmap {
        val matrix = Matrix()
        matrix.postScale(scale, scale)
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun stopCameraAndShowPreview() {
        try {
            // Unbind camera to stop live preview
            cameraProvider.unbindAll()
            camera = null

            // Clear the surface provider
            preview?.setSurfaceProvider(null)

            // Show captured bitmap in PreviewView
            binding.previewView.post {
                showCapturedImageInPreview(capturedBitmap)
            }

            // Switch to preview mode UI
            showPreviewMode()

        } catch (e: Exception) {
            Log.e("PhotoFrag", "Error stopping camera: ${e.message}")
        }
    }

    private fun showCapturedImageInPreview(bitmap: Bitmap?) {
        bitmap?.let {
            val imageView = binding.root.findViewById<ImageView>(R.id.capturedImageView)
                ?: ImageView(requireContext()).also { iv ->
                    iv.id = R.id.capturedImageView
                    iv.layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    iv.scaleType = ImageView.ScaleType.FIT_CENTER
                    (binding.previewView.parent as? ViewGroup)?.addView(iv)
                }

            imageView.setImageBitmap(it)
            imageView.visibility = View.VISIBLE
            imageView.bringToFront()
        }
    }

    private fun retakeImage() {
        // Hide captured image preview
        val imageView = binding.root.findViewById<ImageView>(R.id.capturedImageView)
        imageView?.visibility = View.GONE

        // Clear captured bitmap
        capturedBitmap?.recycle()
        capturedBitmap = null

        // Restart camera
        showCaptureMode()
        bindCamera()

        Toast.makeText(requireContext(), "Ready to capture again", Toast.LENGTH_SHORT).show()
    }

    private fun uploadCapturedImageToAPI() {
        val bitmap = capturedBitmap
        if (bitmap == null) {
            showError("No image captured!")
            return
        }

        showLoading(true)
        binding.subBt.text = "Processing..."
        binding.subBt.isEnabled = false
        binding.prevTv.isEnabled = false

        Log.d("PhotoFrag", "Uploading to: $url")
        Log.d("PhotoFrag", "Selected Model: $selectedGaugeModel")
        Log.d("PhotoFrag", "Uploading bitmap: ${bitmap.width}x${bitmap.height}")

        // Convert bitmap to high-quality JPEG bytes
        val byteArrayOutputStream = ByteArrayOutputStream()
        // Use high quality compression (90-95) for better API recognition
        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, byteArrayOutputStream)
        val imageBytes = byteArrayOutputStream.toByteArray()

        Log.d("PhotoFrag", "Image size: ${imageBytes.size / 1024}KB")

        val request = object : VolleyMultipartRequest(
            Method.POST,
            url,
            Response.Listener<NetworkResponse> { response ->
                handleAPIResponse(String(response.data), bitmap)
            },
            Response.ErrorListener { error ->
                handleAPIError(error)
            }
        ) {
            override fun getParams(): MutableMap<String, String>? {
                return null
            }

            override fun getByteData(): MutableMap<String, DataPart> {
                // IMPORTANT: Use new constructor with byte array (not bitmap)
                // This prevents double compression and maintains quality
                return hashMapOf(
                    "img" to DataPart(
                        "gauge_${selectedGaugeModel.lowercase()}_${System.currentTimeMillis()}.jpg",
                        imageBytes,  // Pre-compressed bytes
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
            60000, // 60 seconds timeout
            0, // No retries
            DefaultRetryPolicy.DEFAULT_BACKOFF_MULT
        )

        Volley.newRequestQueue(requireContext()).add(request)
    }

    private fun handleAPIResponse(response: String, bitmap: Bitmap) {
        showLoading(false)
        binding.subBt.text = "✓ Submit & Process"
        binding.subBt.isEnabled = true
        binding.prevTv.isEnabled = true

        try {
            Log.d("PhotoFrag", "Full Response: $response")

            val idx = response.indexOf("{")
            val jsonString = if (idx != -1) response.substring(idx) else response
            val json = JSONObject(jsonString)

            val status = json.optString("status", "")
            val error = json.optBoolean("error", false)
            val message = json.optString("message", "")

            if (error || status == "error") {
                showError(message.ifEmpty { "Failed to read gauge. Please try again." })
                Toast.makeText(
                    requireContext(),
                    "Tip: Retake with better lighting and focus on gauge numbers",
                    Toast.LENGTH_LONG
                ).show()
                return
            }

            val reading = json.optString("meter_reading", "")
            val imageUrl = json.optString("url", "")

            Log.d("PhotoFrag", "Reading: $reading, ImageUrl: $imageUrl")

            if (reading.isNotEmpty() && reading != "0") {
                Toast.makeText(requireContext(), "✓ Reading captured: $reading", Toast.LENGTH_SHORT).show()
                navigateBackWithData(reading, imageUrl, bitmap)
            } else {
                showError("Could not detect reading. Please retake clearly.")
            }
        } catch (e: Exception) {
            Log.e("PhotoFrag", "Parse error", e)
            showError("Error processing response!")
        }
    }

    private fun handleAPIError(error: VolleyError) {
        showLoading(false)
        binding.subBt.text = "✓ Submit & Process"
        binding.subBt.isEnabled = true
        binding.prevTv.isEnabled = true

        Log.e("PhotoFrag", "Volley Error: ${error.message}")
        error.printStackTrace()

        if (error is NoConnectionError) {
            showError("No Internet Available!")
        } else if (error.networkResponse != null) {
            try {
                val statusCode = error.networkResponse.statusCode
                val resBody = String(error.networkResponse.data, StandardCharsets.UTF_8)
                Log.e("PhotoFrag", "Error Response (${statusCode}): $resBody")

                val data = JSONObject(resBody)
                showError(data.optString("message", "Upload failed"))
            } catch (e: Exception) {
                showError("Upload failed with code: ${error.networkResponse.statusCode}")
            }
        } else {
            showError("Upload failed! Please try again.")
        }
    }

    private fun navigateBackWithData(reading: String?, imageUrl: String?, bitmap: Bitmap) {
        try {
            // Convert bitmap to base64
            val byteArrayOutputStream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, byteArrayOutputStream)
            val imageBytes = byteArrayOutputStream.toByteArray()
            val imageBase64 = android.util.Base64.encodeToString(imageBytes, android.util.Base64.DEFAULT)

            findNavController().previousBackStackEntry?.savedStateHandle?.apply {
                set("reading", reading)
                set("imageUrl", imageUrl)
                set("imageBase64", imageBase64)
                set("type", type)
                set("gaugeModel", selectedGaugeModel) // Pass selected gauge model
            }

            findNavController().popBackStack()

        } catch (e: Exception) {
            Log.e("PhotoFrag", "Navigation error", e)
            Toast.makeText(requireContext(), "Navigation failed", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showLoading(show: Boolean) {
        binding.pb.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun showError(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show()
    }

    private fun getExecutor(): Executor {
        return ContextCompat.getMainExecutor(requireContext())
    }

    override fun onDestroyView() {
        super.onDestroyView()
        camera?.cameraControl?.enableTorch(false)
        if (::cameraProvider.isInitialized) {
            cameraProvider.unbindAll()
        }
        capturedBitmap?.recycle()
        capturedBitmap = null
        _binding = null
    }
}