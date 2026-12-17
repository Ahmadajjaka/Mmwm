package com.example.core.security

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.coroutines.resume

object SecurityCameraCaptureManager {

    private const val TAG = "SecurityCameraCapture"
    const val SECURITY_CAPTURES_DIR = "security_captures"
    private const val MAX_STORED_CAPTURES = 50
    private const val MAX_IMAGE_DIMENSION_PX = 960

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun getCapturesDirectory(context: Context): File {
        return File(context.filesDir, SECURITY_CAPTURES_DIR).apply { mkdirs() }
    }

    /**
     * Captures a single silent front-camera JPEG when permission is granted, saves it into
     * app-private `filesDir/security_captures/`, downscales it to save storage, and returns the
     * absolute file path or `null` if camera/permission is unavailable or times out.
     */
    suspend fun captureFrontPhotoOnce(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        timeoutMs: Long = 3_500L
    ): String? {
        if (!hasCameraPermission(context)) return null

        return withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.Main.immediate) {
                captureInternal(context.applicationContext, lifecycleOwner)
            }
        }
    }

    private suspend fun captureInternal(
        appContext: Context,
        lifecycleOwner: LifecycleOwner
    ): String? = suspendCancellableCoroutine { cont ->
        val mainExecutor = ContextCompat.getMainExecutor(appContext)
        val cameraProviderFuture = ProcessCameraProvider.getInstance(appContext)
        val captureExecutor = Executors.newSingleThreadExecutor()
        var boundProvider: ProcessCameraProvider? = null
        var boundCapture: ImageCapture? = null

        fun cleanupCamera() {
            mainExecutor.execute {
                runCatching {
                    val cap = boundCapture
                    if (cap != null) {
                        boundProvider?.unbind(cap)
                    } else {
                        boundProvider?.unbindAll()
                    }
                }
            }
            runCatching { captureExecutor.shutdown() }
        }

        cont.invokeOnCancellation {
            cleanupCamera()
        }

        cameraProviderFuture.addListener({
            if (!cont.isActive) {
                runCatching { captureExecutor.shutdown() }
                return@addListener
            }
            try {
                val cameraProvider = cameraProviderFuture.get()
                boundProvider = cameraProvider

                val hasFront = runCatching {
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                }.getOrDefault(false)
                if (!hasFront) {
                    cleanupCamera()
                    if (cont.isActive) cont.resume(null)
                    return@addListener
                }

                val imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                boundCapture = imageCapture

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    imageCapture
                )

                val outFile = File(
                    getCapturesDirectory(appContext),
                    "pin_alert_${System.currentTimeMillis()}.jpg"
                )
                val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()

                imageCapture.takePicture(
                    outputOptions,
                    captureExecutor,
                    object : ImageCapture.OnImageSavedCallback {
                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                            val finalPath = runCatching {
                                if (!outFile.exists() || outFile.length() == 0L) {
                                    outFile.delete()
                                    null
                                } else {
                                    optimizeSavedJpeg(outFile)
                                    pruneOldCaptures(appContext, MAX_STORED_CAPTURES)
                                    outFile.absolutePath
                                }
                            }.onFailure { err ->
                                Log.w(TAG, "Failed post-processing captured security photo", err)
                            }.getOrNull()

                            cleanupCamera()
                            if (cont.isActive) cont.resume(finalPath)
                        }

                        override fun onError(exception: ImageCaptureException) {
                            Log.w(TAG, "Silent front-camera security capture failed", exception)
                            runCatching { outFile.delete() }
                            cleanupCamera()
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Security camera initialization error", t)
                cleanupCamera()
                if (cont.isActive) cont.resume(null)
            }
        }, mainExecutor)
    }

    private fun optimizeSavedJpeg(file: File) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return

        var sampleSize = 1
        while (
            (bounds.outWidth / sampleSize) > MAX_IMAGE_DIMENSION_PX ||
            (bounds.outHeight / sampleSize) > MAX_IMAGE_DIMENSION_PX
        ) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return
        val rotationDegrees = readExifRotationDegrees(file)
        val finalBitmap = if (rotationDegrees != 0f) {
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it != decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val tempFile = File(file.parentFile, "${file.name}.tmp")
        try {
            FileOutputStream(tempFile).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, 80, fos)
            }
            if (tempFile.exists() && tempFile.length() > 0L) {
                tempFile.copyTo(file, overwrite = true)
            }
        } finally {
            runCatching { tempFile.delete() }
            finalBitmap.recycle()
        }
    }

    private fun readExifRotationDegrees(file: File): Float {
        return runCatching {
            val exif = ExifInterface(file.absolutePath)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }.getOrDefault(0f)
    }

    fun pruneOldCaptures(context: Context, maxFiles: Int = MAX_STORED_CAPTURES) {
        runCatching {
            val files = getCapturesDirectory(context)
                .listFiles { f -> f.isFile && f.extension.equals("jpg", ignoreCase = true) }
                ?.sortedByDescending { it.lastModified() }
                ?: return
            if (files.size > maxFiles) {
                files.drop(maxFiles).forEach { runCatching { it.delete() } }
            }
        }
    }

    fun deleteCaptureFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val f = File(path)
            if (f.exists()) f.delete()
        }
    }
}
