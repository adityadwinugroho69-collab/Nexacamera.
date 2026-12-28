package com.nexa.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

class MainActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView
    private var imageCapture: ImageCapture? = null
    private var activeCamera: Camera? = null
    private var currentZoom = 1f
    private var pinchDistance = 0f

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera()
            else statusText.text = "CAMERA PERMISSION REQUIRED"
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildCameraUi()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) startCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun buildCameraUi() {
        window.statusBarColor = android.graphics.Color.rgb(9, 10, 12)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 12)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF090A0C.toInt())
        }
        val header = TextView(this).apply {
            text = "N E X A   /   CAMERA"
            setTextColor(0xFFE8D7B2.toInt())
            textSize = 15f
            letterSpacing = 0.12f
            gravity = Gravity.CENTER_VERTICAL
            setPadding(22, 12, 22, 12)
        }
        root.addView(header, LinearLayout.LayoutParams(-1, 58))
        previewView = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        root.addView(previewView, LinearLayout.LayoutParams(-1, 0, 1f))
        statusText = TextView(this).apply {
            text = "INITIALIZING CAMERA"
            setTextColor(0xFFB5A98F.toInt())
            textSize = 11f
            letterSpacing = 0.09f
            gravity = Gravity.CENTER
        }
        root.addView(statusText, LinearLayout.LayoutParams(-1, 42))
        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(12, 8, 12, 24)
        }
        val mode = TextView(this).apply {
            text = "PHOTO"
            textSize = 12f
            letterSpacing = 0.18f
            gravity = Gravity.CENTER
            setTextColor(0xFFE8D7B2.toInt())
            setPadding(20, 18, 20, 18)
        }
        val shutter = TextView(this).apply {
            text = "  ◉  "
            textSize = 34f
            gravity = Gravity.CENTER
            setTextColor(0xFFE8D7B2.toInt())
            setOnClickListener { capturePhoto() }
        }
        controls.addView(mode)
        controls.addView(shutter)
        root.addView(controls, LinearLayout.LayoutParams(-1, 86))
        setContentView(root)

        previewView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> if (event.pointerCount >= 2) {
                    pinchDistance = pointerDistance(event)
                }
                MotionEvent.ACTION_MOVE -> if (event.pointerCount >= 2 && pinchDistance > 0f) {
                    val next = pointerDistance(event)
                    val factor = (next / pinchDistance).coerceIn(0.94f, 1.06f)
                    applyZoom(currentZoom * factor)
                    pinchDistance = next
                }
                MotionEvent.ACTION_POINTER_UP -> pinchDistance = 0f
                MotionEvent.ACTION_UP -> if (event.pointerCount == 1) {
                    val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                    activeCamera?.cameraControl?.startFocusAndMetering(
                        FocusMeteringAction.Builder(point).build()
                    )
                }
            }
            true
        }
    }

    private fun pointerDistance(event: MotionEvent): Float {
        val dx = event.getX(0) - event.getX(1)
        val dy = event.getY(0) - event.getY(1)
        return sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            try {
                val provider = future.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                provider.unbindAll()
                activeCamera = provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture
                )
                val maxZoom = activeCamera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
                statusText.text = "BACK CAMERA  •  MAX ${"%.1f".format(maxZoom)}X  •  PINCH TO ZOOM"
            } catch (error: Exception) {
                statusText.text = "CAMERA ERROR: ${error.localizedMessage ?: "UNKNOWN"}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun applyZoom(requested: Float) {
        val state = activeCamera?.cameraInfo?.zoomState?.value ?: return
        val target = requested.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        val smoothed = exp(ln(currentZoom) * 0.62f + ln(target) * 0.38f)
        currentZoom = smoothed
        activeCamera?.cameraControl?.setZoomRatio(smoothed)
        statusText.text = "LENS RAMP  •  ${"%.1f".format(smoothed)}X"
    }

    private fun capturePhoto() {
        val capture = imageCapture ?: return
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "NEXA_${System.currentTimeMillis()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NexaCamera")
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        capture.takePicture(output, ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    Toast.makeText(this@MainActivity, "SAVED TO Pictures/NexaCamera", Toast.LENGTH_SHORT).show()
                }
                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(this@MainActivity, "CAPTURE FAILED: ${exception.message}", Toast.LENGTH_LONG).show()
                }
            })
    }
}
