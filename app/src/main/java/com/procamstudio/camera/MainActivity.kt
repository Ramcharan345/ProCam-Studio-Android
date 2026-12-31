
package com.procamstudio.camera

import android.Manifest
import android.app.Dialog
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.min

class MainActivity : ComponentActivity() {

    private lateinit var root: FrameLayout
    private lateinit var previewView: PreviewView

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
    private var aiEnhance = false
    private var timerSeconds = 0

    private var selectedLook = "Natural"
    private var selectedRatio = "4:3"

    private var brightness = 0f
    private var contrast = 1f
    private var saturation = 1f
    private var exposure = 0f

    private var gridView: GridOverlay? = null
    private var tintView: View? = null
    private var statusText: TextView? = null
    private var shutter: TextView? = null
    private var timerText: TextView? = null

    private val brown = Color.rgb(112, 74, 48)
    private val brownDark = Color.rgb(66, 43, 29)
    private val cream = Color.rgb(245, 233, 220)
    private val white = Color.rgb(255, 250, 245)
    private val pale = Color.rgb(224, 205, 188)
    private val dark = Color.rgb(12, 10, 9)
    private val red = Color.rgb(235, 15, 25)

    private val handler = Handler(Looper.getMainLooper())

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) {
            if (hasCameraPermission()) {
                startCamera()
            } else {
                message("Camera permission required")
            }
        }

    private val galleryLauncher =
        registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri ->
            uri?.let {
                try {
                    startActivity(
                        Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(it, "image/*")
                            addFlags(
                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                            )
                        }
                    )
                } catch (e: Exception) {
                    message("Cannot open gallery")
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
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY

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

    private fun dp(v: Int): Int {
        return (v * resources.displayMetrics.density).toInt()
    }

    private fun rounded(
        color: Int,
        radius: Int = 100
    ): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun circleButton(
        text: String,
        action: () -> Unit,
        size: Int = 42
    ): TextView {

        return TextView(this).apply {
            this.text = text
            textSize = if (text.length > 3) 10f else 16f
            gravity = Gravity.CENTER
            setTextColor(brownDark)
            background = rounded(cream)
            elevation = dp(3).toFloat()

            setOnClickListener {
                action()
            }

            layoutParams = LinearLayout.LayoutParams(
                dp(size),
                dp(size)
            ).apply {
                setMargins(dp(3), dp(4), dp(3), dp(4))
            }
        }
    }

    // MAIN INTERFACE

    private fun createInterface() {

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(12), dp(12), dp(8))
        }

        val brand = TextView(this).apply {
            text = "PROCAM STUDIO\nPROFESSIONAL CAMERA"
            textSize = 14f
            letterSpacing = 0.12f
            setTextColor(white)
        }

        top.addView(
            brand,
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        // Corrected button call
        top.addView(
            circleButton("⚙", { showSettings() })
        )

        root.addView(
            top,
            FrameLayout.LayoutParams(-1, -2, Gravity.TOP)
        )

        // Preview overlay

        val tint = View(this).apply {
            isClickable = false
        }

        tintView = tint

        root.addView(
            tint,
            FrameLayout.LayoutParams(-1, -1)
        )

        // RIGHT CONTROLS

        val side = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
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

        controls.forEach {
            side.addView(
                circleButton(it.first, it.second, 40)
            )
        }

        root.addView(
            side,
            FrameLayout.LayoutParams(
                dp(53),
                -2,
                Gravity.END or Gravity.CENTER_VERTICAL
            ).apply {
                rightMargin = dp(5)
            }
        )

        // BOTTOM CONTROLS

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(5), dp(5), dp(12))
        }

        statusText = TextView(this).apply {
            text = "NATURAL"
            textSize = 11f
            setTextColor(white)
            gravity = Gravity.CENTER
        }

        bottom.addView(statusText)

        timerText = TextView(this).apply {
            textSize = 12f
            setTextColor(white)
            gravity = Gravity.CENTER
        }

        bottom.addView(timerText)

        // ZOOM

        val zoomRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        listOf(1f, 2f, 3f).forEach { value ->
            zoomRow.addView(
                circleButton(
                    "${value.toInt()}×",
                    { setZoom(value) },
                    43
                )
            )
        }

        bottom.addView(zoomRow)

        // MODES

        val modes = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        listOf("PHOTO", "VIDEO", "PORTRAIT").forEach { mode ->

            val button = TextView(this).apply {
                text = mode
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(white)
                setPadding(dp(13), dp(11), dp(13), dp(11))

                setOnClickListener {

                    if (recording != null) {
                        message("Stop recording first")
                        return@setOnClickListener
                    }

                    videoMode = mode == "VIDEO"
                    portraitMode = mode == "PORTRAIT"

                    updateMode()
                }
            }

            modes.addView(
                button,
                LinearLayout.LayoutParams(-2, -2).apply {
                    setMargins(dp(4), dp(5), dp(4), dp(5))
                }
            )
        }

        bottom.addView(modes)

        // SHUTTER

        val captureRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        captureRow.addView(
            circleButton("▣", {
                galleryLauncher.launch("image/*")
            }, 52)
        )

        shutter = TextView(this).apply {
            text = "●"
            textSize = 40f
            gravity = Gravity.CENTER
            setTextColor(brown)
            background = rounded(white)
            elevation = dp(5).toFloat()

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
                dp(78),
                dp(78)
            ).apply {
                setMargins(dp(25), dp(5), dp(25), dp(5))
            }
        )

        captureRow.addView(
            circleButton("▶", {
                galleryLauncher.launch("video/*")
            }, 52)
        )

        bottom.addView(captureRow)

        root.addView(
            bottom,
            FrameLayout.LayoutParams(
                -1,
                -2,
                Gravity.BOTTOM
            )
        )

        updateMode()

        // TAP TO FOCUS

        previewView.setOnTouchListener { _, event ->

            if (event.action == MotionEvent.ACTION_UP) {

                try {
                    val point =
                        previewView.meteringPointFactory
                            .createPoint(event.x, event.y)

                    val action =
                        FocusMeteringAction.Builder(point)
                            .setAutoCancelDuration(
                                3,
                                TimeUnit.SECONDS
                            )
                            .build()

                    camera?.cameraControl
                        ?.startFocusAndMetering(action)

                } catch (_: Exception) {
                }
            }

            true
        }
    }

    // MODE DISPLAY

    private fun updateMode() {

        val mode = when {
            videoMode -> "VIDEO MODE"
            portraitMode -> "PORTRAIT MODE"
            else -> "PHOTO MODE"
        }

        statusText?.text = "$mode • $selectedLook"

        shutter?.apply {
            text = if (recording != null) "■" else "●"
            setTextColor(if (videoMode) red else brown)
        }
    }

    // CAMERA INITIALIZATION

    private fun startCamera() {

        val future = ProcessCameraProvider.getInstance(this)

        future.addListener({

            try {
                val provider = future.get()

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

                provider.unbindAll()

                camera = provider.bindToLifecycle(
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

    // FRONT / BACK CAMERA

    private fun switchCamera() {

        if (recording != null) {
            message("Stop recording first")
            return
        }

        lens = if (
            lens == CameraSelector.LENS_FACING_BACK
        ) {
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

        message("$zoom× zoom")
    }

    // FLASH

    private fun toggleFlash() {

        val current = camera ?: run {
            message("Camera not ready")
            return
        }

        if (!current.cameraInfo.hasFlashUnit()) {
            message("Flash not available")
            return
        }

        flashOn = !flashOn

        current.cameraControl.enableTorch(flashOn)

        message(
            if (flashOn) "Flash ON" else "Flash OFF"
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

        } else {

            gridView?.let {
                root.removeView(it)
            }

            gridView = null
        }

        message(if (gridOn) "Grid ON" else "Grid OFF")
    }

    // PHOTO CAPTURE

    private fun takePhoto() {

        val capture = imageCapture ?: run {
            message("Camera not ready")
            return
        }

        if (timerSeconds > 0) {

            var remaining = timerSeconds

            val task = object : Runnable {

                override fun run() {

                    timerText?.text = "Capture in $remaining"

                    if (remaining <= 0) {
                        timerText?.text = ""
                        performPhotoCapture(capture)
                    } else {
                        remaining--
                        handler.postDelayed(this, 1000)
                    }
                }
            }

            handler.post(task)

        } else {
            performPhotoCapture(capture)
        }
    }

    private fun performPhotoCapture(capture: ImageCapture) {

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

                    val uri = result.savedUri ?: run {
                        message("Photo saved")
                        return
                    }

                    val look = selectedLook
                    val ratio = selectedRatio
                    val enhance = aiEnhance
                    val bright = brightness + exposure * 10f
                    val cont = contrast
                    val sat = saturation

                    Thread {
                        processPhoto(
                            uri,
                            look,
                            ratio,
                            enhance,
                            bright,
                            cont,
                            sat
                        )

                        runOnUiThread {
                            message("Photo saved!")
                        }
                    }.start()
                }

                override fun onError(
                    exception: ImageCaptureException
                ) {
                    message("Photo failed: ${exception.message}")
                }
            }
        )
    }

    // PHOTO PROCESSING

    private fun processPhoto(
        uri: Uri,
        look: String,
        ratio: String,
        enhance: Boolean,
        brightnessValue: Float,
        contrastValue: Float,
        saturationValue: Float
    ) {

        try {

            val input = contentResolver.openInputStream(uri)
                ?: return

            val original = input.use {
                BitmapFactory.decodeStream(it)
            } ?: return

            val crop = cropForRatio(original, ratio)

            val width = crop.width
            val height = crop.height

            val pixels = IntArray(width * height)

            crop.getPixels(
                pixels,
                0,
                width,
                0,
                0,
                width,
                height
            )

            var warmth = 0f
            var sat = saturationValue
            var cont = contrastValue
            var bright = brightnessValue

            when {

                look.contains("Vivid") ||
                look.contains("Dynamic") ||
                look.contains("Velvia") -> {
                    sat *= 1.25f
                    cont *= 1.08f
                }

                look.contains("Warm") ||
                look.contains("Golden") -> {
                    warmth += 15f
                    sat *= 1.08f
                }

                look.contains("Cool") -> {
                    warmth -= 12f
                }

                look.contains("Vintage") ||
                look.contains("Film") ||
                look.contains("Chrome") -> {
                    warmth += 10f
                    sat *= 0.85f
                    cont *= 0.92f
                }

                look.contains("Black") ||
                look.contains("Acros") ||
                look.contains("Monochrome") -> {
                    sat = 0f
                    cont *= 1.12f
                }

                look.contains("Cinematic") ||
                look.contains("Cinema") ||
                look.contains("Hollywood") -> {
                    sat *= 0.9f
                    cont *= 1.15f
                }

                look.contains("Night") -> {
                    bright += 10f
                    cont *= 1.08f
                }

                look.contains("Portrait") -> {
                    sat *= 0.95f
                }

                look.contains("Brown & Cream") -> {
                    warmth += 18f
                    sat *= 0.82f
                }
            }

            if (enhance) {
                cont *= 1.12f
                sat *= 1.08f
                bright += 5f
            }

            for (i in pixels.indices) {

                val color = pixels[i]

                val gray =
                    0.299f * Color.red(color) +
                    0.587f * Color.green(color) +
                    0.114f * Color.blue(color)

                var r = gray +
                    (Color.red(color) - gray) * sat

                var g = gray +
                    (Color.green(color) - gray) * sat

                var b = gray +
                    (Color.blue(color) - gray) * sat

                r = (r - 128f) * cont + 128f + warmth + bright
                g = (g - 128f) * cont + 128f + bright
                b = (b - 128f) * cont + 128f - warmth + bright

                pixels[i] = Color.rgb(
                    r.toInt().coerceIn(0, 255),
                    g.toInt().coerceIn(0, 255),
                    b.toInt().coerceIn(0, 255)
                )
            }

            crop.setPixels(
                pixels,
                0,
                width,
                0,
                0,
                width,
                height
            )

            contentResolver.openOutputStream(uri, "w")?.use {
                crop.compress(
                    Bitmap.CompressFormat.JPEG,
                    95,
                    it
                )
            }

            if (crop !== original) {
                original.recycle()
            }

            crop.recycle()

        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun cropForRatio(
        bitmap: Bitmap,
        ratio: String
    ): Bitmap {

        val parts = ratio.split(":")

        if (parts.size != 2) return bitmap

        val target =
            parts[0].toFloat() / parts[1].toFloat()

        val current =
            bitmap.width.toFloat() / bitmap.height

        if (kotlin.math.abs(current - target) < 0.01f) {
            return bitmap
        }

        val width: Int
        val height: Int

        if (current > target) {
            height = bitmap.height
            width = (height * target).toInt()
        } else {
            width = bitmap.width
            height = (width / target).toInt()
        }

        return Bitmap.createBitmap(
            bitmap,
            (bitmap.width - width) / 2,
            (bitmap.height - height) / 2,
            width,
            height
        )
    }

    // VIDEO RECORDING

    private fun toggleRecording() {

        if (recording != null) {
            recording?.stop()
            message("Stopping video...")
            return
        }

        val video = videoCapture ?: run {
            message("Camera not ready")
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
                .start(
                    ContextCompat.getMainExecutor(this)
                ) { event ->

                    when (event) {

                        is VideoRecordEvent.Start -> {
                            updateMode()
                            message("Recording...")
                        }

                        is VideoRecordEvent.Finalize -> {

                            recording = null
                            updateMode()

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

    // CUSTOM PANEL

    private fun createPanel(
        title: String,
        content: LinearLayout
    ): Dialog {

        val dialog = Dialog(this)

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(cream, 22)
            setPadding(
                dp(16),
                dp(14),
                dp(16),
                dp(16)
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        header.addView(
            TextView(this).apply {
                text = title
                textSize = 16f
                setTextColor(brownDark)
                setTypeface(null, Typeface.BOLD)
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        header.addView(
            TextView(this).apply {
                text = "×"
                textSize = 23f
                gravity = Gravity.CENTER
                setTextColor(white)
                background = rounded(brown, 10)

                setOnClickListener {
                    dialog.dismiss()
                }
            },
            LinearLayout.LayoutParams(dp(38), dp(38))
        )

        outer.addView(header)

        val scroll = ScrollView(this).apply {
            isFillViewport = false
            addView(content)
        }

        outer.addView(
            scroll,
            LinearLayout.LayoutParams(-1, 0, 1f).apply {
                topMargin = dp(12)
            }
        )

        dialog.setContentView(outer)

        dialog.show()

        dialog.window?.apply {

            setBackgroundDrawableResource(
                android.R.color.transparent
            )

            setLayout(
                (resources.displayMetrics.widthPixels * 0.94).toInt(),
                (resources.displayMetrics.heightPixels * 0.82).toInt()
            )

            addFlags(
                WindowManager.LayoutParams.FLAG_DIM_BEHIND
            )

            attributes = attributes.apply {
                dimAmount = 0.65f
            }
        }

        return dialog
    }

    private fun section(
        parent: LinearLayout,
        title: String
    ) {

        parent.addView(
            TextView(this).apply {
                text = title
                textSize = 12f
                setTextColor(brown)
                setTypeface(null, Typeface.BOLD)
                setPadding(0, dp(12), 0, dp(7))
            }
        )
    }

    // SETTINGS SLIDERS

    private fun settingSlider(
        parent: LinearLayout,
        name: String,
        initial: Int,
        minValue: Int,
        maxValue: Int,
        suffix: String,
        changed: (Int) -> Unit
    ) {

        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
        }

        val label = TextView(this).apply {
            text = name
            textSize = 12f
            setTextColor(brownDark)
        }

        val value = TextView(this).apply {
            text = "$initial$suffix"
            textSize = 12f
            gravity = Gravity.END
            setTextColor(brownDark)
        }

        row.addView(
            label,
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        row.addView(value)
        parent.addView(row)

        val slider = SeekBar(this).apply {

            max = maxValue - minValue
            progress = initial - minValue

            progressTintList =
                android.content.res.ColorStateList.valueOf(brown)

            thumbTintList =
                android.content.res.ColorStateList.valueOf(brown)

            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {

                    override fun onProgressChanged(
                        seekBar: SeekBar?,
                        progress: Int,
                        fromUser: Boolean
                    ) {

                        val result = progress + minValue

                        value.text = "$result$suffix"
                        changed(result)
                    }

                    override fun onStartTrackingTouch(
                        seekBar: SeekBar?
                    ) {}

                    override fun onStopTrackingTouch(
                        seekBar: SeekBar?
                    ) {}
                }
            )
        }

        parent.addView(slider)
    }

    // PRO SETTINGS

    private fun showSettings() {

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        section(content, "IMAGE SETTINGS")

        settingSlider(
            content, "Brightness",
            (brightness + 100).toInt(), 0, 200, "%"
        ) {
            brightness = (it - 100).toFloat()
        }

        settingSlider(
            content, "Contrast",
            (contrast * 100).toInt(), 0, 200, "%"
        ) {
            contrast = it / 100f
        }

        settingSlider(
            content, "Saturation",
            (saturation * 100).toInt(), 0, 200, "%"
        ) {
            saturation = it / 100f
        }

        settingSlider(
            content, "Exposure",
            exposure.toInt(), -10, 10, ""
        ) {
            exposure = it.toFloat()
        }

        section(content, "PHOTO RATIOS")

        val ratios = listOf(
            "4:3 - Standard",
            "16:9 - Widescreen",
            "1:1 - Square",
            "9:16 - Vertical",
            "3:4 - Portrait",
            "4:5 - Social",
            "2:3 - Classic",
            "3:2 - Camera",
            "5:4 - Landscape",
            "21:9 - Cinema"
        )

        val spinner = Spinner(this)

        spinner.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            ratios
        )

        val current = ratios.indexOfFirst {
            it.startsWith(selectedRatio)
        }

        spinner.setSelection(
            if (current >= 0) current else 0
        )

        spinner.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) {}

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {

                    selectedRatio =
                        ratios[position].substringBefore(" -")

                }
            }

        content.addView(
            spinner,
            LinearLayout.LayoutParams(-1, dp(48))
        )

        section(content, "OTHER SETTINGS")

        val actions = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        val timerButton = TextView(this).apply {

            text = "TIMER OFF"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(white)
            background = rounded(brown, 12)
            setPadding(dp(10), dp(12), dp(10), dp(12))

            setOnClickListener {

                timerSeconds = when (timerSeconds) {
                    0 -> 3
                    3 -> 10
                    else -> 0
                }

                text = when (timerSeconds) {
                    3 -> "TIMER 3s"
                    10 -> "TIMER 10s"
                    else -> "TIMER OFF"
                }
            }
        }

        val focusButton = TextView(this).apply {

            text = "AUTO FOCUS"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(white)
            background = rounded(brown, 12)
            setPadding(dp(10), dp(12), dp(10), dp(12))

            setOnClickListener {
                camera?.cameraControl?.cancelFocusAndMetering()
                message("Auto focus enabled")
            }
        }

        val resetButton = TextView(this).apply {

            text = "RESET"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(white)
            background = rounded(brown, 12)
            setPadding(dp(10), dp(12), dp(10), dp(12))

            setOnClickListener {

                brightness = 0f
                contrast = 1f
                saturation = 1f
                exposure = 0f
                selectedRatio = "4:3"
                selectedLook = "Natural"
                aiEnhance = false

                message("Settings reset")
                updateMode()
            }
        }

        listOf(
            timerButton,
            focusButton,
            resetButton
        ).forEach {

            actions.addView(
                it,
                LinearLayout.LayoutParams(0, -2, 1f).apply {
                    setMargins(dp(2), dp(5), dp(2), dp(5))
                }
            )
        }

        content.addView(actions)

        content.addView(
            TextView(this).apply {
                text = "Image adjustments and aspect ratio are applied to saved photos. Hardware features depend on device support."
                textSize = 11f
                setTextColor(Color.DKGRAY)
                setPadding(0, dp(10), 0, dp(5))
            }
        )

        createPanel("PRO CAMERA SETTINGS", content)
    }

    // PHONE PRESETS

    private val phoneGroups = linkedMapOf(
        "APPLE IPHONE" to listOf(
            "iPhone Natural",
            "iPhone Vivid",
            "iPhone Warm",
            "iPhone Cool",
            "iPhone Rich",
            "iPhone Cinematic",
            "iPhone Portrait",
            "iPhone Night"
        ),

        "SAMSUNG GALAXY" to listOf(
            "Galaxy Natural",
            "Galaxy Vivid",
            "Galaxy Warm",
            "Galaxy Cool",
            "Galaxy Portrait",
            "Galaxy Landscape",
            "Galaxy Night"
        ),

        "GOOGLE PIXEL" to listOf(
            "Pixel Natural",
            "Pixel HDR",
            "Pixel Warm",
            "Pixel Cool",
            "Pixel Portrait",
            "Pixel Night"
        ),

        "XIAOMI / REDMI / POCO" to listOf(
            "Xiaomi Vivid",
            "Xiaomi Natural",
            "Redmi Standard",
            "Redmi Vivid",
            "POCO Dynamic",
            "POCO Cinema"
        ),

        "ONEPLUS / OPPO / VIVO / REALME" to listOf(
            "OnePlus Hasselblad",
            "OPPO Natural",
            "Vivo ZEISS",
            "Realme Vivid"
        ),

        "MOTOROLA / SONY" to listOf(
            "Motorola Natural",
            "Sony Xperia Natural"
        )
    )

    // CAMERA PRESETS

    private val cameraGroups = linkedMapOf(
        "SONY" to listOf(
            "Sony Standard",
            "Sony Vivid",
            "Sony S-Cinetone Look",
            "Sony S-Log Look",
            "Sony Portrait"
        ),

        "CANON" to listOf(
            "Canon Neutral",
            "Canon Standard",
            "Canon Portrait",
            "Canon Landscape",
            "Canon Cinema"
        ),

        "NIKON" to listOf(
            "Nikon Standard",
            "Nikon Neutral",
            "Nikon Vivid",
            "Nikon Portrait",
            "Nikon Landscape"
        ),

        "FUJIFILM" to listOf(
            "Fuji Provia Look",
            "Fuji Velvia Look",
            "Fuji Astia Look",
            "Fuji Classic Chrome",
            "Fuji Acros"
        ),

        "LEICA / PANASONIC" to listOf(
            "Leica Natural",
            "Leica Monochrome",
            "Leica Rich",
            "Panasonic Cinema"
        ),

        "CREATIVE LOOKS" to listOf(
            "Cinematic",
            "Hollywood",
            "Teal & Orange",
            "Golden Hour",
            "Vintage Film",
            "Black & White",
            "Brown & Cream",
            "Portrait Soft",
            "Landscape Vivid"
        )
    )

    private fun showPhonePresets() {
        showPresetPanel("PHONE CAMERA PRESETS", phoneGroups)
    }

    private fun showCameraPresets() {
        showPresetPanel("CAMERA PRESETS", cameraGroups)
    }

    private fun showPresetPanel(
        title: String,
        groups: Map<String, List<String>>
    ) {

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        groups.forEach { (group, presets) ->

            section(content, group)

            val grid = GridLayout(this).apply {
                columnCount = 3
                useDefaultMargins = false
            }

            presets.forEach { preset ->

                val button = TextView(this).apply {

                    text = preset
                    textSize = 10f
                    gravity = Gravity.CENTER
                    setPadding(
                        dp(5), dp(12), dp(5), dp(12)
                    )

                    background = rounded(
                        if (selectedLook == preset) brown else pale,
                        12
                    )

                    setTextColor(
                        if (selectedLook == preset) white else brownDark
                    )

                    setOnClickListener {

                        selectedLook = preset

                        updatePreviewLook()
                        updateMode()

                        message("$preset selected")
                    }
                }

                grid.addView(
                    button,
                    GridLayout.LayoutParams().apply {
                        width = 0
                        height = dp(51)

                        columnSpec = GridLayout.spec(
                            GridLayout.UNDEFINED,
                            1f
                        )

                        setMargins(
                            dp(3), dp(3), dp(3), dp(3)
                        )
                    }
                )
            }

            content.addView(grid)
        }

        createPanel(title, content)
    }

    // PREVIEW LOOK

    private fun updatePreviewLook() {

        val color = when {

            selectedLook.contains("Warm") ||
            selectedLook.contains("Golden") ->
                Color.rgb(255, 165, 80)

            selectedLook.contains("Cool") ->
                Color.rgb(100, 160, 255)

            selectedLook.contains("Vivid") ||
            selectedLook.contains("Dynamic") ->
                Color.rgb(100, 200, 130)

            selectedLook.contains("Vintage") ||
            selectedLook.contains("Film") ->
                Color.rgb(170, 120, 70)

            selectedLook.contains("Black") ||
            selectedLook.contains("Monochrome") ->
                Color.GRAY

            selectedLook.contains("Cinematic") ||
            selectedLook.contains("Cinema") ->
                Color.rgb(30, 100, 130)

            else -> Color.TRANSPARENT
        }

        tintView?.setBackgroundColor(
            if (color == Color.TRANSPARENT) {
                Color.TRANSPARENT
            } else {
                Color.argb(
                    22,
                    Color.red(color),
                    Color.green(color),
                    Color.blue(color)
                )
            }
        )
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

                updatePreviewLook()
                updateMode()

                message("White balance: ${options[index]}")
            }
            .setNegativeButton("CLOSE", null)
            .show()
    }

    // AI PHOTO ENHANCEMENT

    private fun showAiOptions() {

        android.app.AlertDialog.Builder(this)
            .setTitle("AI PHOTO ENHANCE")
            .setMessage(
                "Apply automatic brightness, contrast and colour enhancement to saved photos?"
            )
            .setPositiveButton("ENABLE") { _, _ ->
                aiEnhance = true
                message("Enhancement ON")
            }
            .setNeutralButton("DISABLE") { _, _ ->
                aiEnhance = false
                message("Enhancement OFF")
            }
            .setNegativeButton("CLOSE", null)
            .show()
    }

    // HDR EXPOSURE ASSIST

    private fun toggleHdr() {

        val current = camera ?: run {
            message("Camera not ready")
            return
        }

        val range = current.cameraInfo.exposureState
            .exposureCompensationRange

        if (range.upper < 1) {
            message("HDR exposure assist unavailable")
            return
        }

        hdrOn = !hdrOn

        current.cameraControl.setExposureCompensationIndex(
            if (hdrOn) min(1, range.upper) else 0
        )

        message(
            if (hdrOn) "HDR assist ON" else "HDR assist OFF"
        )
    }

    // MESSAGES

    private fun message(text: String) {
        Toast.makeText(
            this,
            text,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        recording?.stop()
        camera?.cameraControl?.enableTorch(false)
        super.onDestroy()
    }

    // CAMERA GRID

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
