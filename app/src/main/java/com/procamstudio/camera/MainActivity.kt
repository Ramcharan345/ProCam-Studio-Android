
package com.procamstudio.camera

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.widget.*
import android.graphics.Typeface
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import android.widget.FrameLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var root: FrameLayout
    private var imageCapture: ImageCapture? = null
    private var camera: Camera? = null
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var flashOn = false
    private var gridOn = false
    private var zoomLevel = 1f

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) startCamera()
            else Toast.makeText(
                this, "Camera permission required",
                Toast.LENGTH_LONG
            ).show()
        }

    private val brown = Color.rgb(112, 74, 48)
    private val cream = Color.rgb(245, 233, 220)
    private val dark = Color.rgb(8, 7, 6)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = dark
        window.navigationBarColor = dark

        root = FrameLayout(this)
        root.setBackgroundColor(dark)

        previewView = PreviewView(this)
        previewView.implementationMode =
            PreviewView.ImplementationMode.COMPATIBLE

        root.addView(
            previewView,
            FrameLayout.LayoutParams(-1, -1)
        )

        createInterface()
        setContentView(root)

        if (hasCameraPermission()) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this, Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun createInterface() {

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 12, 16, 12)
            setBackgroundColor(Color.TRANSPARENT)
        }

        val brand = TextView(this).apply {
            text = "PROCAM STUDIO\nPROFESSIONAL CAMERA"
            textSize = 15f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            letterSpacing = 0.12f
        }

        top.addView(
            brand,
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        top.addView(makeButton("⚙") {
            showSettings()
        })

        root.addView(
            top,
            FrameLayout.LayoutParams(
                -1, -2, Gravity.TOP
            )
        )

        val side = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val buttons = listOf(
            "⚡" to { toggleFlash() },
            "▦" to { toggleGrid() },
            "📱" to { showPhonePresets() },
            "📷" to { showCameraPresets() },
            "AI" to { showMessage("AI effects coming next") },
            "HDR" to { showMessage("HDR effects coming next") },
            "WB" to { showMessage("White balance coming next") },
            "↻" to { switchCamera() },
            "PRO" to { showSettings() }
        )

        buttons.forEach { (label, action) ->
            side.addView(makeButton(label, action))
        }

        root.addView(
            side,
            FrameLayout.LayoutParams(
                -2, -2, Gravity.END or Gravity.CENTER_VERTICAL
            ).apply {
                rightMargin = 8
            }
        )

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 16)
            setBackgroundColor(Color.TRANSPARENT)
        }

        val modes = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        listOf("PHOTO", "VIDEO", "PORTRAIT").forEach { mode ->
            modes.addView(makeButton(mode) {
                showMessage("$mode mode selected")
            })
        }

        bottom.addView(modes)

        val zoomRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 8)
        }

        listOf(1f, 2f, 3f).forEach { value ->
            zoomRow.addView(makeButton("${value.toInt()}×") {
                setZoom(value)
            })
        }

        bottom.addView(zoomRow)

        val captureRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
        }

        captureRow.addView(makeButton("▣") {
            showMessage("Gallery feature coming next")
        })

        val capture = Button(this).apply {
            text = "●"
            textSize = 27f
            setTextColor(brown)
            setBackgroundColor(Color.WHITE)
            setOnClickListener { takePhoto() }
        }

        captureRow.addView(
            capture,
            LinearLayout.LayoutParams(75, 65).apply {
                setMargins(18, 0, 18, 0)
            }
        )

        captureRow.addView(makeButton("▶") {
            showMessage("Video recording coming next")
        })

        bottom.addView(captureRow)

        root.addView(
            bottom,
            FrameLayout.LayoutParams(
                -1, -2, Gravity.BOTTOM
            )
        )
    }

    private fun makeButton(
        label: String,
        action: () -> Unit
    ): Button {
        return Button(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(brown)
            setPadding(8, 4, 8, 4)
            setOnClickListener { action() }
        }
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)

        future.addListener({

            val provider = future.get()

            val preview = Preview.Builder().build()
            preview.setSurfaceProvider(previewView.surfaceProvider)

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(
                    ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                )
                .build()

            val selector = CameraSelector.Builder()
                .requireLensFacing(lensFacing)
                .build()

            try {
                provider.unbindAll()

                camera = provider.bindToLifecycle(
                    this,
                    selector,
                    preview,
                    imageCapture
                )

            } catch (e: Exception) {
                showMessage("Camera could not start")
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun switchCamera() {
        lensFacing =
            if (lensFacing == CameraSelector.LENS_FACING_BACK)
                CameraSelector.LENS_FACING_FRONT
            else
                CameraSelector.LENS_FACING_BACK

        startCamera()
    }

    private fun setZoom(value: Float) {
        zoomLevel = value
        camera?.cameraControl?.setZoomRatio(value)
        showMessage("${value.toInt()}× zoom")
    }

    private fun toggleFlash() {
        val info = camera?.cameraInfo ?: return

        if (!info.hasFlashUnit()) {
            showMessage("Flash not supported")
            return
        }

        flashOn = !flashOn
        camera?.cameraControl?.enableTorch(flashOn)
        showMessage(if (flashOn) "Flash ON" else "Flash OFF")
    }

    private fun toggleGrid() {
        gridOn = !gridOn

        val grid = View(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = false
        }

        if (gridOn) {
            grid.tag = "camera_grid"
            root.addView(
                grid,
                FrameLayout.LayoutParams(-1, -1)
            )
            showMessage("Grid ON")
        } else {
            for (i in root.childCount - 1 downTo 0) {
                val child = root.getChildAt(i)
                if (child.tag == "camera_grid") {
                    root.removeView(child)
                }
            }
            showMessage("Grid OFF")
        }
    }

    private fun takePhoto() {
        val capture = imageCapture ?: return

        val filename = "ProCam_" +
            SimpleDateFormat(
                "yyyyMMdd_HHmmss",
                Locale.US
            ).format(Date()) + ".jpg"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "Pictures/ProCamStudio"
            )
        }

        val options = ImageCapture.OutputFileOptions.Builder(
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
                    showMessage("Photo saved!")
                }

                override fun onError(
                    exception: ImageCaptureException
                ) {
                    showMessage("Photo capture failed")
                }
            }
        )
    }

    private fun showSettings() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
            setBackgroundColor(cream)
        }

        val title = TextView(this).apply {
            text = "PRO CAMERA SETTINGS"
            textSize = 18f
            setTextColor(Color.rgb(48, 32, 22))
            setTypeface(null, Typeface.BOLD)
        }

        panel.addView(title)

        listOf(
            "Brightness",
            "Contrast",
            "Saturation",
            "Exposure"
        ).forEach { name ->
            val label = TextView(this).apply {
                text = name
                setTextColor(Color.BLACK)
            }
            panel.addView(label)

            val slider = SeekBar(this)
            slider.max = 100
            slider.progress = 50
            panel.addView(slider)
        }

        val close = makeButton("CLOSE") {
            root.removeView(panel)
        }

        panel.addView(close)

        val params = FrameLayout.LayoutParams(
            -1, -2, Gravity.BOTTOM
        ).apply {
            setMargins(12, 12, 12, 12)
        }

        root.addView(panel, params)
    }

    private fun showPhonePresets() {
        showPresetList(
            "PHONE CAMERA PRESETS",
            listOf(
                "iPhone Natural", "iPhone Vivid",
                "Galaxy Natural", "Galaxy Vivid",
                "Pixel Natural", "Xiaomi Vivid",
                "Redmi Standard", "POCO Dynamic"
            )
        )
    }

    private fun showCameraPresets() {
        showPresetList(
            "CAMERA PRESETS",
            listOf(
                "Sony Standard", "Canon Neutral",
                "Nikon Vivid", "Fuji Classic Chrome",
                "Cinematic", "Vintage Film",
                "Black & White", "Brown & Cream"
            )
        )
    }

    private fun showPresetList(
        heading: String,
        presets: List<String>
    ) {
        val choices = presets.toTypedArray()

        android.app.AlertDialog.Builder(this)
            .setTitle(heading)
            .setItems(choices) { _, which ->
                showMessage("${choices[which]} selected")
            }
            .setNegativeButton("CLOSE", null)
            .show()
    }

    private fun showMessage(message: String) {
        Toast.makeText(
            this,
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroy() {
        camera?.cameraControl?.enableTorch(false)
        super.onDestroy()
    }
}
