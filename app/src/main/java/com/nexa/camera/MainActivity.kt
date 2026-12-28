package com.nexa.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

class MainActivity : ComponentActivity() {
    private lateinit var root: LinearLayout
    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView
    private lateinit var zoomLabel: TextView
    private var imageCapture: ImageCapture? = null
    private var activeCamera: Camera? = null
    private var currentZoom = 1f
    private var pinchDistance = 0f
    private var minZoom = 1f
    private var maxZoom = 1f

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera()
            else statusText.text = "IZIN KAMERA DIPERLUKAN"
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.rgb(8, 9, 11)
        window.navigationBarColor = Color.rgb(8, 9, 11)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = false
        buildCameraUi()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) startCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun text(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
        gravity = Gravity.CENTER
        includeFontPadding = false
    }

    private fun rounded(color: Int, radius: Int, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun buildCameraUi() {
        val cream = Color.rgb(232, 215, 178)
        val muted = Color.rgb(166, 157, 139)
        val gold = Color.rgb(214, 180, 106)

        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(8, 9, 11))
            clipToPadding = false
        }

        // Android 15 edge-to-edge: reserve the real status/navigation-bar areas.
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), 0, dp(20), 0)
        }
        val brand = text("NEXA", 19f, cream, true).apply {
            gravity = Gravity.CENTER_VERTICAL
            letterSpacing = .24f
        }
        header.addView(brand, LinearLayout.LayoutParams(0, -1, 1f))
        val live = text("●  LIVE CAMERA", 10f, gold, true).apply { letterSpacing = .08f }
        header.addView(live, LinearLayout.LayoutParams(-2, -1))
        root.addView(header, LinearLayout.LayoutParams(-1, dp(54)))

        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            setBackgroundColor(Color.rgb(12, 13, 15))
        }
        root.addView(previewView, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottomPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(12))
            background = rounded(Color.rgb(13, 14, 16), 18, Color.rgb(42, 39, 32))
        }

        statusText = text("MENYIAPKAN KAMERA", 10f, muted, true).apply {
            letterSpacing = .12f
        }
        bottomPanel.addView(statusText, LinearLayout.LayoutParams(-1, dp(22)))

        val zoomRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }
        val zoomStops = listOf(1f, 2f, 3f)
        zoomStops.forEach { stop ->
            val chip = text(if (stop == 1f) "1×" else "${stop.toInt()}×", 13f, cream, true).apply {
                background = rounded(Color.rgb(35, 33, 29), 22)
                setOnClickListener { setZoomDirect(stop) }
            }
            val params = LinearLayout.LayoutParams(dp(58), dp(38))
            params.marginStart = dp(5)
            params.marginEnd = dp(5)
            zoomRow.addView(chip, params)
        }
        bottomPanel.addView(zoomRow, LinearLayout.LayoutParams(-1, dp(48)))

        val shutterRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }
        val galleryHint = text("NEXA", 10f, muted, true).apply { letterSpacing = .1f }
        shutterRow.addView(galleryHint, LinearLayout.LayoutParams(0, dp(62), 1f))

        val shutterOuter = FrameLayout(this).apply {
            background = rounded(Color.TRANSPARENT, 50, gold)
            setPadding(dp(5), dp(5), dp(5), dp(5))
            isClickable = true
            setOnClickListener { capturePhoto() }
        }
        val shutterInner = View(this).apply {
            background = rounded(cream, 50)
        }
        shutterOuter.addView(shutterInner, FrameLayout.LayoutParams(-1, -1))
        shutterRow.addView(shutterOuter, LinearLayout.LayoutParams(dp(62), dp(62)))

        val photoLabel = text("PHOTO", 10f, gold, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = .12f
        }
        shutterRow.addView(photoLabel, LinearLayout.LayoutParams(0, dp(62), 1f))
        bottomPanel.addView(shutterRow, LinearLayout.LayoutParams(-1, dp(66)))
        root.addView(bottomPanel, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)

        previewView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> if (event.pointerCount >= 2) {
                    pinchDistance = pointerDistance(event)
                }
                MotionEvent.ACTION_MOVE -> if (event.pointerCount >= 2 && pinchDistance > 0f) {
                    val next = pointerDistance(event)
                    val factor = (next / pinchDistance).coerceIn(.94f, 1.06f)
                    setZoomSmooth(currentZoom * factor)
                    pinchDistance = next
                }
                MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> pinchDistance = 0f
                MotionEvent.ACTION_UP -> if (event.pointerCount == 1) {
                    val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                    activeCamera?.cameraControl?.startFocusAndMetering(
                        FocusMeteringAction.Builder(point).build()
                    )
                    pinchDistance = 0f
                }
            }
            true
        }
        ViewCompat.requestApplyInsets(root)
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
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .build()
                provider.unbindAll()
                activeCamera = provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture
                )
                val state = activeCamera?.cameraInfo?.zoomState?.value
                minZoom = state?.minZoomRatio ?: 1f
                maxZoom = state?.maxZoomRatio ?: 1f
                currentZoom = minZoom
                zoomLabel.text = "1×"
                statusText.text = "KAMERA AKTIF  •  CUBIT UNTUK ZOOM  •  KETUK UNTUK FOKUS"
                updateZoomButtons()
            } catch (error: Exception) {
                statusText.text = "KAMERA GAGAL: ${error.localizedMessage ?: "UNKNOWN"}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun setZoomDirect(value: Float) {
        val state = activeCamera?.cameraInfo?.zoomState?.value ?: return
        val target = value.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        currentZoom = target
        activeCamera?.cameraControl?.setZoomRatio(target)
        statusText.text = "ZOOM  •  ${"%.1f".format(target)}×"
    }

    private fun setZoomSmooth(requested: Float) {
        val state = activeCamera?.cameraInfo?.zoomState?.value ?: return
        val target = requested.coerceIn(state.minZoomRatio, state.maxZoomRatio)
        currentZoom = exp(ln(currentZoom.coerceAtLeast(.01f)) * .72f + ln(target) * .28f)
        activeCamera?.cameraControl?.setZoomRatio(currentZoom)
        statusText.text = "ZOOM  •  ${"%.1f".format(currentZoom)}×"
    }

    private fun updateZoomButtons() {
        // Fixed quick zoom controls remain available; CameraX clamps requests to device capability.
    }

    private fun capturePhoto() {
        val capture = imageCapture ?: run {
            Toast.makeText(this, "KAMERA BELUM SIAP", Toast.LENGTH_SHORT).show()
            return
        }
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
                    Toast.makeText(this@MainActivity, "FOTO TERSIMPAN • Pictures/NexaCamera", Toast.LENGTH_SHORT).show()
                }
                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(this@MainActivity, "GAGAL MEMOTRET: ${exception.message}", Toast.LENGTH_LONG).show()
                }
            })
    }
}
