package com.biomebot.posecam

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Bundle
import android.os.SystemClock
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.preference.PreferenceManager
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import java.util.concurrent.Executors

/** Camera -> MediaPipe pose -> skeleton overlay + UDP to the PC. */
class MainActivity : AppCompatActivity() {
    private lateinit var preview: PreviewView
    private lateinit var skeleton: SkeletonView
    private lateinit var status: TextView
    private val analysis = Executors.newSingleThreadExecutor()
    private var landmarker: PoseLandmarker? = null
    private var sender: UdpSender? = null
    private var tuning: Tuning? = null
    private var front = true
    private var streaming = false
    private var target = ""
    private var frames = 0; private var fps = 0; private var fpsAt = 0L
    private var imgW = 1; private var imgH = 1

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        setContentView(R.layout.main)
        preview = findViewById(R.id.preview)
        skeleton = findViewById(R.id.skeleton)
        status = findViewById(R.id.status)
        findViewById<Button>(R.id.flip).setOnClickListener { front = !front; startCamera() }
        findViewById<Button>(R.id.settings).setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        findViewById<Button>(R.id.stream).setOnClickListener {
            streaming = !streaming
            (it as Button).text = if (streaming) "Stop" else "Start"
            if (streaming) openSender() else { sender?.close(); sender = null }
        }
        landmarker = PoseLandmarker.createFromOptions(this, PoseLandmarker.PoseLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("pose_landmarker_full.task").build())
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setResultListener(::onResult)
            .build())
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
            if (ok) startCamera() else status.text = "Camera permission is needed"
        }.launch(Manifest.permission.CAMERA)
        if (b == null) Updater(this).check(manual = false)
    }

    override fun onResume() {
        super.onResume()
        readSettings()
        if (streaming) openSender()   // settings may have changed the target
    }

    private fun readSettings() {
        val p = PreferenceManager.getDefaultSharedPreferences(this)
        tuning = Tuning(p.getInt("smoothing", 30) / 100f, p.getInt("sensitivity", 100) / 100f, p.getInt("deadzone", 5) / 1000f,
            p.getBoolean("mirror", false), booleanArrayOf(p.getBoolean("invertX", false), p.getBoolean("invertY", false), p.getBoolean("invertZ", false)))
        target = "${p.getString("ip", "")}:${p.getString("port", "7777")}"
    }

    private fun openSender() {
        sender?.close()
        val (host, port) = target.split(":")
        sender = UdpSender(host, port.toIntOrNull() ?: 7777)
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val pv = Preview.Builder().build().also { it.surfaceProvider = preview.surfaceProvider }
            val an = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            an.setAnalyzer(analysis) { img ->
                // upright bitmap, so landmarks match what the user sees (minus the front camera mirror)
                val m = Matrix().apply { postRotate(img.imageInfo.rotationDegrees.toFloat()) }
                val raw = img.toBitmap()
                val bmp = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
                imgW = bmp.width; imgH = bmp.height
                landmarker?.detectAsync(BitmapImageBuilder(bmp).build(), SystemClock.uptimeMillis())
                img.close()
            }
            provider.unbindAll()
            provider.bindToLifecycle(this, if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, pv, an)
        }, ContextCompat.getMainExecutor(this))
    }

    private fun onResult(r: PoseLandmarkerResult, input: com.google.mediapipe.framework.image.MPImage) {
        frames++
        val now = SystemClock.uptimeMillis()
        if (now - fpsAt >= 1000) { fps = frames; frames = 0; fpsAt = now }
        val img = r.landmarks().firstOrNull()
        val world = r.worldLandmarks().firstOrNull()
        skeleton.show(img?.let { l -> FloatArray(33 * 3).also { a -> l.forEachIndexed { i, p -> a[i * 3] = p.x(); a[i * 3 + 1] = p.y(); a[i * 3 + 2] = p.visibility().orElse(0f) } } },
            imgW, imgH, front)
        if (world != null && streaming) {
            val lm = FloatArray(33 * 4)
            world.forEachIndexed { i, p -> lm[i * 4] = p.x(); lm[i * 4 + 1] = p.y(); lm[i * 4 + 2] = p.z(); lm[i * 4 + 3] = p.visibility().orElse(0f) }
            tuning?.let { sender?.send(it.apply(lm)) }
        }
        val s = sender
        val line = when {
            target.startsWith(":") -> "Set your PC's IP in Settings"
            !streaming -> "Not sending (press Start)"
            s?.error != null -> "Error: ${s.error}"
            else -> "Sending to $target (${s?.sent ?: 0} packets)"
        }
        runOnUiThread { status.text = "$line\nPose: ${if (world != null) "tracked" else "no person"}   FPS: $fps" }
    }

    override fun onDestroy() {
        super.onDestroy()
        sender?.close()
        landmarker?.close()
        analysis.shutdown()
    }
}
