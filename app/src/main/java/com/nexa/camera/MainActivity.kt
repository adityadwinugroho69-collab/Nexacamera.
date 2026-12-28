package com.nexa.camera

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.app.AlertDialog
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
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import kotlin.math.sqrt

class MainActivity : ComponentActivity() {
    private enum class Mode { PHOTO, VIDEO, LIVE, CINEMA, PRO }

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var root: LinearLayout
    private lateinit var previewView: PreviewView
    private lateinit var statusText: TextView
    private lateinit var zoomRow: LinearLayout
    private lateinit var modeRow: LinearLayout
    private lateinit var flashButton: TextView
    private lateinit var flipButton: TextView
    private lateinit var shutterOuter: FrameLayout
    private lateinit var shutterInner: View
    private lateinit var modeLabel: TextView

    private var provider: ProcessCameraProvider? = null
    private var activeCamera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var currentMode = Mode.PHOTO
    private var currentSelector = CameraSelector.DEFAULT_BACK_CAMERA
    private var usingFrontCamera = false
    private var flashEnabled = false
    private var currentZoom = 1f
    private var pinchDistance = 0f
    private var minZoom = 1f
    private var maxZoom = 1f
    private var chosenQuality = Quality.HD
    private var qualityLabel = "HD"
    private var recording = false

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera()
            else statusText.text = "IZIN KAMERA DIPERLUKAN"
        }

    private val audioPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Video still works without audio. The user can enable microphone permission later.
            if (currentMode == Mode.VIDEO || currentMode == Mode.LIVE) statusText.text =
                if (it) "MIKROFON AKTIF" else "VIDEO TANPA AUDIO"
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

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            includeFontPadding = false
        }

    private fun rounded(color: Int, radius: Int, stroke: Int = 0) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != 0) setStroke(dp(1), stroke)
        }

    private fun buildCameraUi() {
        val cream = Color.rgb(245, 232, 202)
        val gold = Color.rgb(218, 165, 40)
        val muted = Color.rgb(171, 163, 146)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(7, 8, 10))
            clipToPadding = false
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
            insets
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), 0, dp(8), 0)
            background = NexaGlassDrawable(resources.displayMetrics.density, dp(19).toFloat())
            elevation = dp(7).toFloat()
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        brand.addView(text("NEXA CAMERA", 15f, cream, true).apply { gravity = Gravity.START; letterSpacing = .20f })
        brand.addView(text("SMOOTH GLASS  •  RUST ENGINE", 8f, muted, true).apply { gravity = Gravity.START; letterSpacing = .10f })
        header.addView(brand, LinearLayout.LayoutParams(0, -1, 1f))
        flashButton = text("ϟ", 22f, gold, true).apply { setOnClickListener { toggleFlash() } }
        header.addView(flashButton, LinearLayout.LayoutParams(dp(38), -1))
        header.addView(text("4:3", 10f, cream, true).apply {
            background = rounded(0x553A3731, 18, 0x66DAA528)
            setPadding(dp(8), dp(7), dp(8), dp(7))
            setOnClickListener { showAspectInfo() }
        }, LinearLayout.LayoutParams(-2, dp(32)))
        header.addView(text("HDR", 10f, gold, true).apply {
            setPadding(dp(8), 0, dp(8), 0)
            setOnClickListener { showComputationalInfo() }
        }, LinearLayout.LayoutParams(-2, dp(40)))
        header.addView(text("⋮", 23f, cream, true).apply { setOnClickListener { showNexaSettings() } },
            LinearLayout.LayoutParams(dp(35), -1))
        root.addView(header, LinearLayout.LayoutParams(-1, dp(60)))

        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            setBackgroundColor(Color.rgb(9, 10, 12))
        }
        root.addView(previewView, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = NexaGlassDrawable(resources.displayMetrics.density, dp(24).toFloat())
            elevation = dp(12).toFloat()
        }
        statusText = text("DEVICE ADAPTIVE  •  CAMERA READY", 9f, muted, true).apply { letterSpacing = .10f }
        bottom.addView(statusText, LinearLayout.LayoutParams(-1, dp(18)))
        val hud = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(0x55201E1A, 16, 0x44DAA528)
        }
        hud.addView(text("EV 0.0", 10f, cream, true), LinearLayout.LayoutParams(0, dp(30), 1f))
        hud.addView(text("◎ FOCUS", 10f, gold, true), LinearLayout.LayoutParams(0, dp(30), 1f))
        hud.addView(text("AF", 10f, gold, true), LinearLayout.LayoutParams(0, dp(30), 1f))
        bottom.addView(hud, LinearLayout.LayoutParams(-1, dp(34)))

        zoomRow = LinearLayout(this).apply { gravity = Gravity.CENTER }
        bottom.addView(zoomRow, LinearLayout.LayoutParams(-1, dp(42)))

        modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = rounded(0x55201E1A, 20, 0x55DAA528)
        }
        listOf(
            Mode.PHOTO to "PHOTO", Mode.VIDEO to "VIDEO", Mode.LIVE to "LIVE",
            Mode.CINEMA to "CINEMA", Mode.PRO to "PRO"
        ).forEach { pair ->
            val tab = text(pair.second, 9f, if (pair.first == currentMode) gold else muted, true).apply {
                letterSpacing = .035f
                setOnClickListener { selectMode(pair.first, this) }
            }
            modeRow.addView(tab, LinearLayout.LayoutParams(0, dp(38), 1f))
        }
        bottom.addView(modeRow, LinearLayout.LayoutParams(-1, dp(39)))

        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        controls.addView(text("▣", 22f, cream, true).apply { setOnClickListener { openGallery() } },
            LinearLayout.LayoutParams(0, dp(62), 1f))
        controls.addView(text("☷", 22f, cream, true).apply { setOnClickListener { showProPanel() } },
            LinearLayout.LayoutParams(dp(44), dp(58)))
        shutterOuter = FrameLayout(this).apply {
            background = rounded(Color.TRANSPARENT, 50, 0xFFE4BD68.toInt())
            setPadding(dp(5), dp(5), dp(5), dp(5))
            isClickable = true
            setOnClickListener { onShutterPressed() }
        }
        shutterInner = View(this).apply { background = rounded(cream, 50) }
        shutterOuter.addView(shutterInner, FrameLayout.LayoutParams(-1, -1))
        controls.addView(shutterOuter, LinearLayout.LayoutParams(dp(66), dp(66)))
        controls.addView(text("⟳", 22f, cream, true).apply { setOnClickListener { switchCamera() } },
            LinearLayout.LayoutParams(dp(48), dp(58)))
        controls.addView(text("⚙", 20f, gold, true).apply { setOnClickListener { showNexaSettings() } },
            LinearLayout.LayoutParams(0, dp(58), 1f))
        bottom.addView(controls, LinearLayout.LayoutParams(-1, dp(68)))
        modeLabel = text("PHOTO", 9f, gold, true).apply { letterSpacing = .15f }
        bottom.addView(modeLabel, LinearLayout.LayoutParams(-1, dp(15)))
        root.addView(bottom, LinearLayout.LayoutParams(-1, -2))
        setContentView(root)

        previewView.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> if (event.pointerCount >= 2) pinchDistance = pointerDistance(event)
                MotionEvent.ACTION_MOVE -> if (event.pointerCount >= 2 && pinchDistance > 0f) {
                    val next = pointerDistance(event)
                    setZoomSmooth(currentZoom * (next / pinchDistance).coerceIn(.94f, 1.06f))
                    pinchDistance = next
                }
                MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_CANCEL -> pinchDistance = 0f
                MotionEvent.ACTION_UP -> if (event.pointerCount == 1) {
                    val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                    activeCamera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                    pinchDistance = 0f
                }
            }
            true
        }
        ViewCompat.requestApplyInsets(root)
    }

    private fun openGallery() {
        val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
            setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image/*")
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Galeri tidak tersedia pada perangkat ini", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAspectInfo() {
        AlertDialog.Builder(this).setTitle("ASPECT RATIO")
            .setItems(arrayOf("4:3 sensor", "16:9 wide", "1:1 square")) { _, which ->
                Toast.makeText(this, arrayOf("4:3", "16:9", "1:1")[which] + " dipilih. Crop capture belum diterapkan.", Toast.LENGTH_SHORT).show()
            }.show()
    }

    private fun showComputationalInfo() {
        AlertDialog.Builder(this).setTitle("COMPUTATIONAL")
            .setMessage("AI depth, HDR multi-frame dan Night Stack belum aktif pada build ini. Mode Cinema saat ini merekam video dengan tap-to-focus.")
            .setPositiveButton("OK", null).show()
    }

    private fun showNexaSettings() {
        val options = arrayOf(
            "CAMERA  •  Kualitas & Resolusi",
            "CAMERA  •  RAW / DNG",
            "CAMERA  •  Stabilisasi",
            "CAMERA  •  Grid",
            "CAMERA  •  Timer",
            "CAMERA  •  Adaptive Lens",
            "PRO CONTROLS  •  ISO / Shutter / WB / EV",
            "COMPUTATIONAL  •  AI Depth / Bokeh",
            "COMPUTATIONAL  •  HDR / Night Stack",
            "COMPUTATIONAL  •  Live Photo",
            "COLOR ENGINE  •  LUT / Preset",
            "APP  •  Galeri",
            "APP  •  Profil Perangkat",
            "APP  •  Tentang NEXA"
        )
        AlertDialog.Builder(this).setTitle("NEXA  /  SETTINGS")
            .setItems(options) { _, index ->
                when (index) {
                    0 -> showQualityInfo()
                    1 -> showDeviceProfile()
                    2 -> showDeviceProfile()
                    3 -> Toast.makeText(this, "Grid belum dihubungkan pada preview.", Toast.LENGTH_SHORT).show()
                    4 -> Toast.makeText(this, "Timer belum diaktifkan.", Toast.LENGTH_SHORT).show()
                    5 -> showDeviceProfile()
                    6 -> showProPanel()
                    7 -> showComputationalInfo()
                    8 -> showComputationalInfo()
                    9 -> AlertDialog.Builder(this).setTitle("LIVE PHOTO")
                        .setMessage("Saat ini NEXA menyimpan foto dan klip setelah shutter. Buffer sebelum shutter belum tersedia.")
                        .setPositiveButton("OK", null).show()
                    10 -> AlertDialog.Builder(this).setTitle("COLOR ENGINE")
                        .setMessage("Preset dan LUT belum diproses pada preview/capture pipeline.")
                        .setPositiveButton("OK", null).show()
                    11 -> openGallery()
                    12 -> showDeviceProfile()
                    13 -> showRustInfo()
                }
            }.show()
    }

    private fun showProPanel() {
        val camera = activeCamera ?: return
        val range = camera.cameraInfo.exposureState.exposureCompensationRange
        val step = camera.cameraInfo.exposureState.exposureCompensationStep
        val current = camera.cameraInfo.exposureState.exposureCompensationIndex
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(8)) }
        val label = text("EV " + "%.2f".format(current * step.toDouble()), 14f, Color.rgb(218,165,40), true)
        box.addView(label, LinearLayout.LayoutParams(-1, dp(34)))
        val slider = android.widget.SeekBar(this).apply {
            max = (range.upper - range.lower).coerceAtLeast(1)
            progress = (current - range.lower).coerceIn(0, max)
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: android.widget.SeekBar?, progress: Int, fromUser: Boolean) {
                    val index = range.lower + progress
                    label.text = "EV " + "%.2f".format(index * step.toDouble())
                    if (fromUser) camera.cameraControl.setExposureCompensationIndex(index)
                }
                override fun onStartTrackingTouch(seekBar: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: android.widget.SeekBar?) {}
            })
        }
        box.addView(slider)
        box.addView(text("Kontrol ini mengubah exposure compensation. ISO, shutter speed, WB manual dan focus distance belum terhubung pada build ini.", 10f, Color.LTGRAY).apply { maxLines = 4 })
        AlertDialog.Builder(this).setTitle("NEXA PRO").setView(box).setPositiveButton("SELESAI", null).show()
    }

    private fun selectMode(mode: Mode, selected: TextView) {
        if (recording && mode != Mode.VIDEO) {
            Toast.makeText(this, "Hentikan rekaman terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }
        // Short fade keeps the camera preview alive; no camera rebind for a simple tab change.
        modeRow.animate().alpha(.45f).setDuration(80).withEndAction {
            currentMode = mode
            for (i in 0 until modeRow.childCount) {
                val tab = modeRow.getChildAt(i) as TextView
                tab.setTextColor(if (tab === selected) Color.rgb(214, 180, 106) else Color.rgb(166, 157, 139))
            }
            modeLabel.text = when (mode) {
                Mode.PHOTO -> "PHOTO"
                Mode.VIDEO -> "VIDEO"
                Mode.LIVE -> "LIVE MOMENT"
                Mode.CINEMA -> "CINEMA VIDEO"
                Mode.PRO -> "PRO CAMERA"
            }
            statusText.text = when (mode) {
                Mode.PHOTO -> "FOTO  •  KETUK UNTUK FOKUS"
                Mode.VIDEO -> "VIDEO $qualityLabel  •  TEKAN UNTUK REKAM"
                Mode.LIVE -> "LIVE MOMENT  •  FOTO + KLIP GERAK SINGKAT"
                Mode.CINEMA -> "CINEMA BETA  •  VIDEO DENGAN FOKUS SENTUH"
                Mode.PRO -> "PRO  •  EXPOSURE CONTROL"
            }
            modeRow.animate().alpha(1f).setDuration(130).start()
        }.start()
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
                provider = future.get()
                bindCamera()
            } catch (error: Exception) {
                statusText.text = "KAMERA GAGAL: ${error.localizedMessage ?: "UNKNOWN"}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun bindCamera() {
        val cameraProvider = provider ?: return
        try {
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                .build()

            val cameraInfo = try { cameraProvider.getCameraInfo(currentSelector) } catch (_: Exception) { null }
            val supported = try {
                if (cameraInfo != null) QualitySelector.getSupportedQualities(cameraInfo) else emptyList()
            } catch (_: Exception) {
                emptyList()
            }
            val preferred = listOf(Quality.UHD, Quality.FHD, Quality.HD, Quality.SD)
            chosenQuality = preferred.firstOrNull { it in supported } ?: Quality.HD
            qualityLabel = when (chosenQuality) {
                Quality.UHD -> "4K"
                Quality.FHD -> "1080P"
                Quality.HD -> "720P"
                else -> "480P"
            }
            val selector = QualitySelector.from(
                chosenQuality,
                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
            )
            val recorder = Recorder.Builder().setQualitySelector(selector).build()
            videoCapture = VideoCapture.withOutput(recorder)

            cameraProvider.unbindAll()
            activeCamera = cameraProvider.bindToLifecycle(
                this,
                currentSelector,
                preview,
                imageCapture,
                videoCapture
            )

            val state = activeCamera?.cameraInfo?.zoomState?.value
            minZoom = state?.minZoomRatio ?: 1f
            maxZoom = state?.maxZoomRatio ?: 1f
            currentZoom = 1f.coerceIn(minZoom, maxZoom)
            activeCamera?.cameraControl?.setZoomRatio(currentZoom)
            rebuildZoomButtons()

            flashButton.text = if (activeCamera?.cameraInfo?.hasFlashUnit() == true) {
                if (flashEnabled) "FLASH ON" else "FLASH OFF"
            } else "NO FLASH"
            flashButton.isEnabled = activeCamera?.cameraInfo?.hasFlashUnit() == true

            statusText.text = "SIAP  •  ${qualityLabel} VIDEO  •  ZOOM ${"%.1f".format(minZoom)}–${"%.1f".format(maxZoom)}×"
        } catch (error: Exception) {
            statusText.text = "KAMERA TIDAK MENDUKUNG KOMBINASI INI: ${error.localizedMessage ?: "ERROR"}"
        }
    }

    private fun showQualityInfo() {
        AlertDialog.Builder(this).setTitle("VIDEO QUALITY")
            .setMessage("Kualitas tertinggi yang dipilih CameraX untuk kamera aktif: " + qualityLabel + ". Frame rate dan codec aktual bergantung pada sensor, stream combination dan encoder perangkat. 4K/60 FPS belum dijamin atau dipilih manual pada build ini.")
            .setPositiveButton("OK", null).show()
    }

    private fun showRustInfo() {
        val state = if (NexaNative.isAvailable()) "Aktif • engine " + NexaNative.engineVersion() else "Fallback Kotlin"
        AlertDialog.Builder(this).setTitle("NEXA RUST ENGINE")
            .setMessage("Status: " + state + ". Rust menangani interpolasi zoom dan fungsi matematika scalar. CameraX/Camera2 tetap mengakses sensor dan melakukan capture/recording.")
            .setPositiveButton("OK", null).show()
    }

    private fun showDeviceProfile() {
        val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val details = StringBuilder()
        details.append("NEXA DEVICE PROFILE\n\n")
        details.append("Kualitas video aktif: ${qualityLabel}\n")
        details.append("Rentang zoom CameraX: ${"%.1f".format(minZoom)}× – ${"%.1f".format(maxZoom)}×\n")
        details.append("Flash: ${if (activeCamera?.cameraInfo?.hasFlashUnit() == true) "Tersedia" else "Tidak tersedia"}\n")
        details.append("Kamera aktif: ${if (usingFrontCamera) "Depan" else "Belakang"}\n\n")
        details.append("Kamera yang terdeteksi oleh Android:\n")
        try {
            cameraManager.cameraIdList.forEach { id ->
                val c = cameraManager.getCameraCharacteristics(id)
                val facing = when (c.get(CameraCharacteristics.LENS_FACING)) {
                    CameraCharacteristics.LENS_FACING_BACK -> "Belakang"
                    CameraCharacteristics.LENS_FACING_FRONT -> "Depan"
                    CameraCharacteristics.LENS_FACING_EXTERNAL -> "Eksternal"
                    else -> "Tidak diketahui"
                }
                val focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                details.append("• ID ${id}: ${facing}")
                if (focal != null && focal.isNotEmpty()) {
                    details.append(" • ${focal.joinToString { "%.1fmm".format(it) }}")
                }
                val caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)
                val logical = caps?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_LOGICAL_MULTI_CAMERA) == true
                if (logical) details.append(" • multi-camera")
                details.append("\n")
            }
        } catch (e: Exception) {
            details.append("Informasi kamera tidak dapat dibaca: ${e.localizedMessage}")
        }
        details.append("\nCatatan: zoom di bawah 1× hanya ditampilkan jika CameraX mengekspos zoom-out pada kamera aktif. Ini tidak selalu membuktikan adanya lensa ultra-wide fisik.")
        AlertDialog.Builder(this)
            .setTitle("Profil Perangkat")
            .setMessage(details.toString())
            .setPositiveButton("TUTUP", null)
            .show()
    }

    private fun rebuildZoomButtons() {
        zoomRow.removeAllViews()
        val stops = mutableListOf<Float>()
        if (minZoom < .95f) stops.add(minZoom)
        stops.add(1f)
        if (maxZoom >= 2f) stops.add(2f)
        if (maxZoom >= 3f) stops.add(3f)
        stops.forEach { stop ->
            val label = if (stop < .95f) "${"%.1f".format(stop)}×" else "${stop.toInt()}×"
            val chip = text(label, 13f, Color.rgb(232, 215, 178), true).apply {
                background = rounded(Color.rgb(35, 33, 29), 22)
                setOnClickListener { setZoomDirect(stop) }
            }
            val params = LinearLayout.LayoutParams(dp(62), dp(36))
            params.marginStart = dp(4)
            params.marginEnd = dp(4)
            zoomRow.addView(chip, params)
        }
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
        currentZoom = NexaNative.smoothZoom(currentZoom, target, .28f).coerceIn(state.minZoomRatio, state.maxZoomRatio)
        activeCamera?.cameraControl?.setZoomRatio(currentZoom)
        statusText.text = "ZOOM  •  ${"%.1f".format(currentZoom)}×"
    }

    private fun toggleFlash() {
        if (activeCamera?.cameraInfo?.hasFlashUnit() != true) {
            Toast.makeText(this, "Flash hardware tidak tersedia", Toast.LENGTH_SHORT).show()
            return
        }
        flashEnabled = !flashEnabled
        flashButton.text = if (flashEnabled) "FLASH ON" else "FLASH OFF"
    }

    private fun switchCamera() {
        if (recording) {
            Toast.makeText(this, "Hentikan rekaman sebelum mengganti kamera", Toast.LENGTH_SHORT).show()
            return
        }
        usingFrontCamera = !usingFrontCamera
        currentSelector = if (usingFrontCamera) CameraSelector.DEFAULT_FRONT_CAMERA
            else CameraSelector.DEFAULT_BACK_CAMERA
        flashEnabled = false
        bindCamera()
    }

    private fun onShutterPressed() {
        when (currentMode) {
            Mode.PHOTO, Mode.PRO -> capturePhotoWithFlash()
            Mode.VIDEO, Mode.CINEMA -> if (recording) stopRecording() else startVideoRecording()
            Mode.LIVE -> captureLiveMoment()
        }
    }

    private fun capturePhotoWithFlash() {
        val capture = imageCapture ?: return
        val camera = activeCamera
        if (!flashEnabled || camera?.cameraInfo?.hasFlashUnit() != true) {
            capture.setFlashMode(ImageCapture.FLASH_MODE_OFF)
            takeStill(capture)
            return
        }

        // First pulse: 1-second LED assist. Second pulse: camera HAL flash at exposure.
        statusText.text = "DUAL FLASH  •  LIGHT METERING"
        camera.cameraControl.enableTorch(true)
        mainHandler.postDelayed({
            camera.cameraControl.enableTorch(false)
            capture.setFlashMode(ImageCapture.FLASH_MODE_ON)
            takeStill(capture)
        }, 1000L)
    }

    private fun takeStill(capture: ImageCapture, onComplete: (() -> Unit)? = null) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "NEXA_${System.currentTimeMillis()}.jpg")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NexaCamera")
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ).build()

        capture.takePicture(output, ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                    capture.setFlashMode(ImageCapture.FLASH_MODE_OFF)
                    statusText.text = "FOTO TERSIMPAN"
                    Toast.makeText(this@MainActivity, "Foto tersimpan • Pictures/NexaCamera", Toast.LENGTH_SHORT).show()
                    onComplete?.invoke()
                }

                override fun onError(exception: ImageCaptureException) {
                    capture.setFlashMode(ImageCapture.FLASH_MODE_OFF)
                    statusText.text = "GAGAL MEMOTRET"
                    Toast.makeText(this@MainActivity, "Gagal memotret: ${exception.message}", Toast.LENGTH_LONG).show()
                    onComplete?.invoke()
                }
            })
    }

    private fun outputOptions(folder: String, prefix: String): MediaStoreOutputOptions {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "${prefix}_${System.currentTimeMillis()}.mp4")
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/NexaCamera/$folder")
        }
        return MediaStoreOutputOptions.Builder(
            contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build()
    }

    private fun beginRecording(folder: String, prefix: String, stopAfterMs: Long? = null) {
        val video = videoCapture ?: return
        val output = video.output.prepareRecording(this, outputOptions(folder, prefix))
        val withAudio = if (
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) output.withAudioEnabled() else output

        try {
            activeRecording = withAudio.start(ContextCompat.getMainExecutor(this)) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> {
                        recording = true
                        shutterInner.background = rounded(Color.rgb(190, 55, 55), 8)
                        statusText.text = "MEREKAM  •  $qualityLabel"
                    }
                    is VideoRecordEvent.Status -> {
                        val seconds = event.recordingStats.recordedDurationNanos / 1_000_000_000L
                        if (currentMode == Mode.VIDEO || currentMode == Mode.CINEMA) {
                            statusText.text = "REC  •  ${seconds}s  •  $qualityLabel"
                        }
                    }
                    is VideoRecordEvent.Finalize -> {
                        recording = false
                        activeRecording = null
                        shutterInner.background = rounded(Color.rgb(232, 215, 178), 50)
                        if (event.hasError()) {
                            statusText.text = "REKAMAN GAGAL"
                            Toast.makeText(this, "Video gagal: ${event.error}", Toast.LENGTH_LONG).show()
                        } else {
                            statusText.text = "VIDEO TERSIMPAN"
                            Toast.makeText(this, "Video tersimpan • Movies/NexaCamera", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            if (stopAfterMs != null) {
                mainHandler.postDelayed({ activeRecording?.stop() }, stopAfterMs)
            }
        } catch (error: Exception) {
            activeRecording = null
            recording = false
            statusText.text = "GAGAL MEMULAI VIDEO"
            Toast.makeText(this, error.localizedMessage ?: "Tidak dapat merekam", Toast.LENGTH_LONG).show()
        }
    }

    private fun startVideoRecording() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            audioPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
        beginRecording(if (currentMode == Mode.CINEMA) "Cinema" else "Video",
            if (currentMode == Mode.CINEMA) "NEXA_CINEMA" else "NEXA_VIDEO")
    }

    private fun stopRecording() {
        activeRecording?.stop()
        statusText.text = "MENYIMPAN VIDEO..."
    }

    private fun captureLiveMoment() {
        val capture = imageCapture ?: return
        // Motion companion starts at shutter and runs briefly after it. A true pre-shutter
        // Live Photo requires a continuously encoded rolling buffer and is a later upgrade.
        beginRecording("LiveMoments", "NEXA_MOTION", 2200L)
        if (flashEnabled && activeCamera?.cameraInfo?.hasFlashUnit() == true) {
            capturePhotoWithFlash()
        } else {
            capture.setFlashMode(ImageCapture.FLASH_MODE_OFF)
            takeStill(capture)
        }
        statusText.text = "LIVE MOMENT  •  FOTO + KLIP 2.2 DETIK"
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        activeRecording?.stop()
        activeCamera?.cameraControl?.enableTorch(false)
        super.onDestroy()
    }
}


/**
 * GPU-drawn frosted glass surface. API 33+ uses AGSL to paint a controlled
 * specular edge, gold light falloff and soft glass gradient. Older Android
 * devices receive a visually consistent gradient fallback.
 */
private class NexaGlassDrawable(
    private val density: Float,
    private val cornerRadius: Float
) : android.graphics.drawable.Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var runtimeShader: RuntimeShader? = null

    override fun draw(canvas: Canvas) {
        val b = bounds
        val rect = RectF(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat())
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                val shader = runtimeShader ?: RuntimeShader(AGSL).also { runtimeShader = it }
                shader.setFloatUniform("resolution", rect.width().coerceAtLeast(1f), rect.height().coerceAtLeast(1f))
                paint.shader = shader
                paint.style = Paint.Style.FILL
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
                paint.shader = null
            } catch (_: Exception) {
                drawFallback(canvas, rect)
            }
        } else {
            drawFallback(canvas, rect)
        }

        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.color = 0x66D6B46A
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
        paint.style = Paint.Style.FILL
        paint.color = 0x35FFFFFF
        canvas.drawRoundRect(RectF(rect.left + density, rect.top + density, rect.right - density, rect.top + 3f * density),
            cornerRadius, cornerRadius, paint)
    }

    private fun drawFallback(canvas: Canvas, rect: RectF) {
        paint.shader = LinearGradient(
            rect.left, rect.top, rect.left, rect.bottom,
            intArrayOf(0xE52A2A2D.toInt(), 0xD9141518.toInt(), 0xE5090A0C.toInt()),
            null, Shader.TileMode.CLAMP
        )
        paint.style = Paint.Style.FILL
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
        paint.shader = null
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        private const val AGSL = """
            uniform float2 resolution;
            half4 main(float2 p) {
                float2 size = max(resolution, float2(1.0));
                float2 uv = p / size;
                float edge = min(min(p.x, size.x - p.x), min(p.y, size.y - p.y));
                float rim = 1.0 - smoothstep(0.8, 2.8, edge);
                float topGlow = (1.0 - smoothstep(0.0, 72.0, p.y)) * 0.10;
                float band = exp(-pow((uv.y - 0.035) * 18.0, 2.0)) * 0.045;
                float sideGlow = (1.0 - smoothstep(0.0, 22.0, p.x)) * 0.018;
                half3 base = mix(half3(0.105, 0.108, 0.112), half3(0.018, 0.020, 0.024), uv.y);
                half3 gold = half3(0.84, 0.68, 0.38);
                return half4(base + gold * (rim * 0.12 + topGlow + band + sideGlow), 0.92);
            }
        """
    }
}
