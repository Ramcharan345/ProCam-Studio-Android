
package com.procamstudio.camera

import android.Manifest
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

class MainActivity : ComponentActivity() {

    private lateinit var root: FrameLayout
    private lateinit var previewView: PreviewView

    // Explicit CameraX Camera type fixes the build error.
    private var camera: Camera? = null

    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null

    private var lens = CameraSelector.LENS_FACING_BACK
    private var flashOn = false
    private var gridOn = false
    private var videoMode = false
    private var portraitMode = false
    private var hdrOn = false
    private var zoom = 1f
    private var selectedLook = "Natural"
    private var aiEnhance = false

    private var gridView: GridOverlay? = null
    private var statusText: TextView? = null
    private var shutter: TextView? = null

    private val brown = Color.rgb(112, 74, 48)
    private val cream = Color.rgb(245, 233, 220)
    private val white = Color.rgb(255, 250, 245)
    private val dark = Color.rgb(15, 12, 10)

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->
            if (result[Manifest.permission.CAMERA] == true) {
                startCamera()
            } else {
                message("Camera permission required")
            }
        }

    private val galleryLauncher =
        registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri != null) {
                try {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "image/*")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    message("Cannot open image")
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = dark
        window.navigationBarColor = dark

        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE

        root = FrameLayout(this)
        root.setBackgroundColor(dark)

        previewView = PreviewView(this).apply {
            implementationMode =
                PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }

        root.addView(
            previewView,
            FrameLayout.LayoutParams(-1, -1)
        )

        createInterface()
        setContentView(root)

        if (hasCameraPermission()) {
            startCamera()
        } else {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA)
            )
        }
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    // MAIN INTERFACE

    private fun createInterface() {

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(12), dp(12))
        }

        val brand = TextView(this).apply {
            text = "PROCAM STUDIO\nPROFESSIONAL CAMERA"
            textSize = 16f
            setTextColor(white)
            letterSpacing = 0.13f
            setTypeface(null, Typeface.BOLD)
        }

        top.addView(
            brand,
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        top.addView(control("⚙", 42) {
            showSettings()
        })

        root.addView(
            top,
            FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
        )

        // RIGHT CONTROLS

        val side = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(8), dp(5), dp(8))
            setBackgroundColor(brown)
        }

        val controls = listOf(
            "⚡" to { toggleFlash() },
            "▦" to { toggleGrid() },
            "📱" to { showPhonePresets() },
            "📷" to { showCameraPresets() },
            "AI" to { showAiOptions() },
            "HDR" to { toggleHdr() },
            "WB" to { showWhiteBalance() },
            "↻" to { switchCamera() },
            "PRO" to { showSettings() }
        )

        controls.forEach { item ->
            side.addView(
                control(item.first, 42, item.second)
            )
        }

        root.addView(
            side,
            FrameLayout.LayoutParams(
                dp(66),
                -2,
                Gravity.END or Gravity.CENTER_VERTICAL
            ).apply {
                rightMargin = dp(7)
            }
        )

        // BOTTOM CONTROLS

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(14))
        }

        statusText = TextView(this).apply {
            text = "PHOTO MODE"
            textSize = 11f
            setTextColor(white)
            gravity = Gravity.CENTER
        }

        bottom.addView(
            statusText,
            LinearLayout.LayoutParams(-1, dp(25))
        )

        val modes = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        listOf("PHOTO", "VIDEO", "PORTRAIT").forEach { mode ->
            modes.addView(
                control(mode, 48) {
                    when (mode) {
                        "PHOTO" -> {
                            videoMode = false
                            portraitMode = false
                        }

                        "VIDEO" -> {
                            videoMode = true
                            portraitMode = false
                        }

                        "PORTRAIT" -> {
                            videoMode = false
                            portraitMode = true
                        }
                    }

                    updateMode()
                }
            )
        }

        bottom.addView(modes)

        // ZOOM

        val zoomRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }

        listOf(1f, 2f, 3f).forEach { value ->
            zoomRow.addView(
                control("${value.toInt()}×", 48) {
                    setZoom(value)
                }
            )
        }

        bottom.addView(zoomRow)

        // SHUTTER

        val captureRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        captureRow.addView(
            control("▣", 55) {
                galleryLauncher.launch("image/*")
            }
        )

        shutter = TextView(this).apply {
            text = "●"
            textSize = 36f
            gravity = Gravity.CENTER
            setTextColor(brown)
            setBackgroundColor(white)

            setOnClickListener {
                if (videoMode) {
                    toggleRecording()
                } else {
                    takePhoto()
                }
            }
        }

        captureRow.addView(
            shutter,
            LinearLayout.LayoutParams(
                dp(76),
                dp(76)
            ).apply {
                setMargins(dp(18), 0, dp(18), 0)
            }
        )

        captureRow.addView(
            control("▶", 55) {
                if (videoMode) {
                    toggleRecording()
                } else {
                    galleryLauncher.launch("image/*")
                }
            }
        )

        bottom.addView(captureRow)

        root.addView(
            bottom,
            FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
        )
    }

    private fun control(
        text: String,
        size: Int,
        action: () -> Unit
    ): TextView {

        return TextView(this).apply {
            this.text = text
            textSize = if (text.length > 3) 11f else 16f
            gravity = Gravity.CENTER
            setTextColor(white)
            setBackgroundColor(brown)
            setPadding(dp(5), dp(5), dp(5), dp(5))
            setOnClickListener { action() }

            layoutParams = LinearLayout.LayoutParams(
                dp(size),
                dp(size)
            ).apply {
                setMargins(dp(3), dp(3), dp(3), dp(3))
            }
        }
    }

    // CAMERA INITIALIZATION

    private fun startCamera() {

        val future = ProcessCameraProvider.getInstance(this)

        future.addListener({

            try {
                val cameraProvider = future.get()

                val preview = Preview.Builder()
                    .build()
                    .also {
                        it.setSurfaceProvider(
                            previewView.surfaceProvider
                        )
                    }

                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(
                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                    )
                    .build()

                val recorder = Recorder.Builder()
                    .setQualitySelector(
                        QualitySelector.from(Quality.HD)
                    )
                    .build()

                videoCapture = VideoCapture.withOutput(recorder)

                val selector = CameraSelector.Builder()
                    .requireLensFacing(lens)
                    .build()

                cameraProvider.unbindAll()

                camera = cameraProvider.bindToLifecycle(
                    this,
                    selector,
                    preview,
                    imageCapture,
                    videoCapture
                )

                camera?.cameraControl?.setZoomRatio(zoom)

                message("Camera ready")

            } catch (e: Exception) {
                message("Camera error: ${e.message}")
            }

        }, ContextCompat.getMainExecutor(this))
    }

    // CAMERA SWITCH

    private fun switchCamera() {

        if (recording != null) {
            message("Stop recording first")
            return
        }

        lens =
            if (lens == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }

        flashOn = false
        startCamera()
    }

    // ZOOM

    private fun setZoom(value: Float) {

        val state = camera?.cameraInfo?.zoomState?.value

        if (state == null) {
            message("Camera not ready")
            return
        }

        zoom = value.coerceIn(
            state.minZoomRatio,
            state.maxZoomRatio
        )

        camera?.cameraControl?.setZoomRatio(zoom)
        message("${zoom}× zoom")
    }

    // FLASH

    private fun toggleFlash() {

        val info = camera?.cameraInfo ?: return

        if (!info.hasFlashUnit()) {
            message("Flash not available")
            return
        }

        flashOn = !flashOn

        camera?.cameraControl?.enableTorch(flashOn)

        message(
            if (flashOn) "Torch ON" else "Torch OFF"
        )
    }

    // GRID

    private fun toggleGrid() {

        gridOn = !gridOn

        if (gridOn) {

            val grid = GridOverlay(this)
            gridView = grid

            root.addView(
                grid,
                1,
                FrameLayout.LayoutParams(-1, -1)
            )

            message("Grid ON")

        } else {

            gridView?.let {
                root.removeView(it)
            }

            gridView = null
            message("Grid OFF")
        }
    }

    // PHOTO CAPTURE

    private fun takePhoto() {

        val capture = imageCapture ?: run {
            message("Camera not ready")
            return
        }

        val filename = "ProCam_" +
            SimpleDateFormat(
                "yyyyMMdd_HHmmss",
                Locale.US
            ).format(Date()) + ".jpg"

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "Pictures/ProCamStudio"
            )
        }

        val options =
            ImageCapture.OutputFileOptions.Builder(
                contentResolver,
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values
            ).build()

        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(this),

            object : ImageCapture.OnImageSavedCallback {

                override fun onImageSaved(
                    result: ImageCapture.OutputFileResults
                ) {

                    val uri = result.savedUri

                    if (uri != null &&
                        (selectedLook != "Natural" || aiEnhance)
                    ) {

                        val look = selectedLook
                        val enhance = aiEnhance

                        Thread {
                            processPhoto(uri, look, enhance)

                            runOnUiThread {
                                message("Enhanced photo saved")
                            }
                        }.start()

                    } else {
                        message("Photo saved!")
                    }
                }

                override fun onError(
                    exception: ImageCaptureException
                ) {
                    message("Photo failed: ${exception.message}")
                }
            }
        )
    }

    // PHOTO COLOUR PROCESSING

    private fun processPhoto(
        uri: Uri,
        look: String,
        enhance: Boolean
    ) {

        try {

            val input = contentResolver.openInputStream(uri)
                ?: return

            val original = input.use {
                BitmapFactory.decodeStream(it)
            } ?: return

            val width = original.width
            val height = original.height

            val pixels = IntArray(width * height)

            original.getPixels(
                pixels,
                0,
                width,
                0,
                0,
                width,
                height
            )

            var warmth = 0f
            var saturation = 1f
            var contrast = 1f
            var brightness = 0f

            when {

                look.contains("Vivid") ||
                look.contains("Dynamic") -> {
                    saturation = 1.25f
                    contrast = 1.08f
                }

                look.contains("Warm") ||
                look.contains("Golden") -> {
                    warmth = 15f
                    saturation = 1.08f
                }

                look.contains("Cool") -> {
                    warmth = -12f
                }

                look.contains("Vintage") ||
                look.contains("Film") -> {
                    warmth = 10f
                    saturation = 0.85f
                    contrast = 0.92f
                }

                look.contains("Black & White") -> {
                    saturation = 0f
                    contrast = 1.12f
                }

                look.contains("Cinematic") ||
                look.contains("Hollywood") -> {
                    saturation = 0.9f
                    contrast = 1.15f
                }

                look.contains("Brown & Cream") -> {
                    warmth = 18f
                    saturation = 0.82f
                }
            }

            if (enhance) {
                contrast *= 1.12f
                saturation *= 1.08f
                brightness += 5f
            }

            for (i in pixels.indices) {

                val c = pixels[i]

                var r = Color.red(c).toFloat()
                var g = Color.green(c).toFloat()
                var b = Color.blue(c).toFloat()

                val gray = 0.299f * r +
                    0.587f * g +
                    0.114f * b

                r = gray + (r - gray) * saturation
                g = gray + (g - gray) * saturation
                b = gray + (b - gray) * saturation

                r = (r - 128f) * contrast +
                    128f + warmth + brightness

                g = (g - 128f) * contrast +
                    128f + brightness

                b = (b - 128f) * contrast +
                    128f - warmth + brightness

                pixels[i] = Color.rgb(
                    r.toInt().coerceIn(0, 255),
                    g.toInt().coerceIn(0, 255),
                    b.toInt().coerceIn(0, 255)
                )
            }

            val output = Bitmap.createBitmap(
                width,
                height,
                Bitmap.Config.ARGB_8888
            )

            output.setPixels(
                pixels,
                0,
                width,
                0,
                0,
                width,
                height
            )

            original.recycle()

            contentResolver.openOutputStream(uri, "w")?.use {
                output.compress(
                    Bitmap.CompressFormat.JPEG,
                    95,
                    it
                )
            }

            output.recycle()

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // VIDEO RECORDING

    private fun toggleRecording() {

        if (recording != null) {
            recording?.stop()
            message("Stopping video...")
            return
        }

        val video = videoCapture ?: run {
            message("Video camera not ready")
            return
        }

        val filename = "ProCam_Video_" +
            SimpleDateFormat(
                "yyyyMMdd_HHmmss",
                Locale.US
            ).format(Date()) + ".mp4"

        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, filename)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(
                MediaStore.Video.Media.RELATIVE_PATH,
                "Movies/ProCamStudio"
            )
        }

        val options =
            MediaStoreOutputOptions.Builder(
                contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            ).setContentValues(values).build()

        try {

            recording = video.output
                .prepareRecording(this, options)
                .start(ContextCompat.getMainExecutor(this)) { event ->

                    when (event) {

                        is VideoRecordEvent.Start -> {
                            shutter?.text = "■"
                            message("Recording...")
                        }

                        is VideoRecordEvent.Finalize -> {

                            recording = null
                            shutter?.text = "●"

                            if (!event.hasError()) {
                                message("Video saved!")
                            } else {
                                message("Video recording failed")
                            }
                        }
                    }
                }

        } catch (e: Exception) {
            recording = null
            message("Video error: ${e.message}")
        }
    }

    // HDR EXPOSURE ASSIST

    private fun toggleHdr() {

        val currentCamera = camera ?: return

        val range = currentCamera.cameraInfo
            .exposureState.exposureCompensationRange

        if (range.upper < 1) {
            message("HDR exposure assist unavailable")
            return
        }

        hdrOn = !hdrOn

        val index = if (hdrOn) {
            min(1, range.upper)
        } else {
            0
        }

        currentCamera.cameraControl
            .setExposureCompensationIndex(index)

        message(
            if (hdrOn) {
                "HDR exposure assist ON"
            } else {
                "HDR exposure assist OFF"
            }
        )
    }

    // PHONE PRESETS

    private fun showPhonePresets() {

        showPresets(
            "PHONE CAMERA PRESETS",
            listOf(
                "iPhone Natural",
                "iPhone Vivid",
                "iPhone Warm",
                "iPhone Cool",
                "iPhone Rich",
                "iPhone Cinematic",
                "iPhone Portrait",
                "iPhone Night",
                "Galaxy Natural",
                "Galaxy Vivid",
                "Galaxy Warm",
                "Galaxy Cool",
                "Galaxy Portrait",
                "Galaxy Night",
                "Pixel Natural",
                "Pixel HDR Inspired",
                "Pixel Portrait",
                "Pixel Night",
                "Xiaomi Leica Natural",
                "Xiaomi Vivid",
                "Redmi Standard",
                "POCO Dynamic",
                "OnePlus Hasselblad",
                "OPPO Natural",
                "Vivo ZEISS",
                "Realme Vivid",
                "Motorola Natural",
                "Sony Xperia Natural",
                "Bright Day",
                "Deep Night",
                "Soft Look"
            )
        )
    }

    // CAMERA PRESETS

    private fun showCameraPresets() {

        showPresets(
            "CAMERA PRESETS",
            listOf(
                "Sony Standard",
                "Sony S-Cinetone Inspired",
                "Canon Neutral",
                "Canon Portrait",
                "Nikon Vivid",
                "Nikon Natural",
                "Fujifilm Classic Chrome",
                "Fujifilm Vintage Film",
                "Leica Natural",
                "Panasonic Cinema",
                "Cinema Standard",
                "Hollywood",
                "Teal & Orange",
                "Golden Hour",
                "Vintage Film",
                "Black & White",
                "Brown & Cream",
                "Cinematic",
                "Portrait Soft",
                "Landscape Vivid"
            )
        )
    }

    private fun showPresets(
        title: String,
        presets: List<String>
    ) {

        android.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(presets.toTypedArray()) { _, index ->

                selectedLook = presets[index]
                statusText?.text = selectedLook

                message("$selectedLook selected")
            }
            .setNegativeButton("CLOSE", null)
            .show()
    }

    // WHITE BALANCE

    private fun showWhiteBalance() {

        val options = arrayOf(
            "Auto / Natural",
            "Warm",
            "Cool",
            "Daylight",
            "Vintage",
            "Neutral"
        )

        android.app.AlertDialog.Builder(this)
            .setTitle("WHITE BALANCE")
            .setItems(options) { _, index ->

                selectedLook = when (index) {
                    1 -> "Warm"
                    2 -> "Cool"
                    3 -> "Golden Hour"
                    4 -> "Vintage Film"
                    else -> "Natural"
                }

                statusText?.text = "WB: ${options[index]}"
                message("WB: ${options[index]}")
            }
            .setNegativeButton("CLOSE", null)
            .show()
    }

    // AI PHOTO ENHANCEMENT

    private fun showAiOptions() {

        android.app.AlertDialog.Builder(this)
            .setTitle("AI PHOTO ENHANCE")
            .setMessage(
                "Enable automatic photo colour, contrast and brightness enhancement after capture?"
            )
            .setPositiveButton("ENABLE") { _, _ ->
                aiEnhance = true
                message("Photo enhancement ON")
            }
            .setNeutralButton("DISABLE") { _, _ ->
                aiEnhance = false
                message("Photo enhancement OFF")
            }
            .setNegativeButton("CLOSE", null)
            .show()
    }

    // PRO SETTINGS

    private fun showSettings() {

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(cream)
        }

        val title = TextView(this).apply {
            text = "PRO CAMERA SETTINGS"
            textSize = 20f
            setTextColor(Color.rgb(66, 43, 29))
            setTypeface(null, Typeface.BOLD)
        }

        panel.addView(title)

        val info = TextView(this).apply {

            text = """
                ProCam Studio
                Native CameraX Edition

                Resolution: HD video
                Camera: Front / Rear
                Zoom: Hardware supported
                Photo: JPEG
                Video: MP4

                Selected look: $selectedLook
            """.trimIndent()

            textSize = 14f
            setTextColor(Color.BLACK)
            setPadding(0, dp(15), 0, dp(15))
        }

        panel.addView(info)

        val close = TextView(this).apply {
            text = "CLOSE"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(white)
            setBackgroundColor(brown)
            setPadding(dp(15), dp(12), dp(15), dp(12))

            setOnClickListener {
                root.removeView(panel)
            }
        }

        panel.addView(close)

        root.addView(
            panel,
            FrameLayout.LayoutParams(
                -1,
                -2,
                Gravity.CENTER
            ).apply {
                setMargins(dp(20), dp(20), dp(20), dp(20))
            }
        )
    }

    // MODE DISPLAY

    private fun updateMode() {

        shutter?.text = "●"

        statusText?.text = when {
            videoMode -> "VIDEO MODE"
            portraitMode -> "PORTRAIT MODE"
            else -> "PHOTO MODE"
        }

        message(statusText?.text.toString())
    }

    private fun message(text: String) {

        Toast.makeText(
            this,
            text,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroy() {
        recording?.stop()
        camera?.cameraControl?.enableTorch(false)
        super.onDestroy()
    }

    // CAMERA GRID OVERLAY

    private class GridOverlay(
        context: android.content.Context
    ) : View(context) {

        private val paint = Paint().apply {
            color = Color.WHITE
            alpha = 150
            strokeWidth = 1.5f
            style = Paint.Style.STROKE
        }

        override fun onDraw(canvas: Canvas) {

            super.onDraw(canvas)

            val w = width.toFloat()
            val h = height.toFloat()

            canvas.drawLine(
                w / 3, 0f,
                w / 3, h,
                paint
            )

            canvas.drawLine(
                2 * w / 3, 0f,
                2 * w / 3, h,
                paint
            )

            canvas.drawLine(
                0f, h / 3,
                w, h / 3,
                paint
            )

            canvas.drawLine(
                0f, 2 * h / 3,
                w, 2 * h / 3,
                paint
            )
        }
    }
}
