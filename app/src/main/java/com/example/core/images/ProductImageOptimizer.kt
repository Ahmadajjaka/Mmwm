package com.example.core.images

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class WhiteBgStrength(
    val labelAr: String,
    val distanceThreshold: Float,
    val featherMargin: Float
) {
    GENTLE("خفيف", 30f, 14f),
    BALANCED("متوازن", 48f, 20f),
    STRONG("قوي", 70f, 26f)
}

data class OptimizedImageResult(
    val filePath: String,
    val fileUri: String,
    val originalBytes: Long,
    val compressedBytes: Long,
    val width: Int,
    val height: Int,
    val whiteBgApplied: Boolean
) {
    val savedPercent: Int
        get() = if (originalBytes > 0L && originalBytes > compressedBytes) {
            (((originalBytes - compressedBytes) * 100.0) / originalBytes).roundToInt().coerceIn(0, 99)
        } else {
            0
        }
}

data class BatchImageOptimizationSummary(
    val scannedProducts: Int,
    val optimizedCount: Int,
    val skippedCount: Int,
    val totalBeforeBytes: Long,
    val totalAfterBytes: Long
) {
    val savedBytes: Long get() = (totalBeforeBytes - totalAfterBytes).coerceAtLeast(0L)
}

object ProductImageOptimizer {

    const val PRODUCT_IMAGES_DIR = "product_images"
    const val DEFAULT_MAX_DIMENSION_PX = 720
    const val DEFAULT_WEBP_QUALITY = 78

    fun imagesDirectory(context: Context): File =
        File(context.filesDir, PRODUCT_IMAGES_DIR).apply { mkdirs() }

    suspend fun optimizeFromUri(
        context: Context,
        sourceUri: Uri,
        applyWhiteBg: Boolean,
        strength: WhiteBgStrength = WhiteBgStrength.BALANCED,
        maxDimensionPx: Int = DEFAULT_MAX_DIMENSION_PX,
        webpQuality: Int = DEFAULT_WEBP_QUALITY
    ): Result<OptimizedImageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val cachedCopy = copyUriToTempFile(context, sourceUri)
            try {
                val workingFile = cachedCopy ?: if (sourceUri.scheme == "file" && sourceUri.path != null) {
                    File(sourceUri.path!!)
                } else null

                val originalBytes = workingFile?.length()?.takeIf { it > 0L }
                    ?: measureUriBytes(context, sourceUri)

                val decoded = decodeBitmapReliably(
                    context = context,
                    sourceUri = sourceUri,
                    localFile = workingFile,
                    maxDimensionPx = maxDimensionPx
                ) ?: error("تعذر فتح أو فك تشفير الصورة المحددة. جرّب اختيار صورة بصيغة JPG أو PNG.")

                var workingBitmap: Bitmap = decoded
                var scaledBitmap: Bitmap? = null
                var whiteBgBitmap: Bitmap? = null
                var didApplyWhiteBg = false

                try {
                    if (max(workingBitmap.width, workingBitmap.height) > maxDimensionPx) {
                        scaledBitmap = scaleDownMaintainingAspectRatio(workingBitmap, maxDimensionPx)
                        workingBitmap = scaledBitmap
                    }

                    if (applyWhiteBg) {
                        val processed = runCatching { applyWhiteBackground(workingBitmap, strength) }.getOrNull()
                        if (processed != null) {
                            whiteBgBitmap = processed
                            workingBitmap = processed
                            didApplyWhiteBg = true
                        } else if (workingBitmap.hasAlpha()) {
                            whiteBgBitmap = flattenOntoWhiteBackground(workingBitmap)
                            workingBitmap = whiteBgBitmap
                        }
                    } else if (workingBitmap.hasAlpha()) {
                        whiteBgBitmap = flattenOntoWhiteBackground(workingBitmap)
                        workingBitmap = whiteBgBitmap
                    }

                    val outDir = imagesDirectory(context)
                    val suffix = if (didApplyWhiteBg) "wybg" else "opt"
                    val outFile = File(outDir, "prod_${System.currentTimeMillis()}_${suffix}_${UUID.randomUUID().toString().take(6)}.webp")

                    val compressedBytes = encodeBitmapAsWebp(workingBitmap, outFile, webpQuality)
                    val effectiveOriginal = if (originalBytes > 0L) originalBytes else compressedBytes

                    OptimizedImageResult(
                        filePath = outFile.absolutePath,
                        fileUri = Uri.fromFile(outFile).toString(),
                        originalBytes = effectiveOriginal,
                        compressedBytes = compressedBytes,
                        width = workingBitmap.width,
                        height = workingBitmap.height,
                        whiteBgApplied = didApplyWhiteBg
                    )
                } finally {
                    whiteBgBitmap?.let { if (it !== decoded && !it.isRecycled) it.recycle() }
                    scaledBitmap?.let { if (it !== decoded && !it.isRecycled) it.recycle() }
                    if (!decoded.isRecycled) decoded.recycle()
                }
            } finally {
                cachedCopy?.let { runCatching { it.delete() } }
            }
        }
    }

    private fun copyUriToTempFile(context: Context, uri: Uri): File? {
        if (uri.scheme == "file" && uri.path != null) {
            return null
        }
        return runCatching {
            val tmpDir = File(context.cacheDir, "img_picker_tmp").apply { mkdirs() }
            val tmpFile = File(tmpDir, "src_${UUID.randomUUID()}.tmp")
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { inp ->
                FileOutputStream(tmpFile).buffered().use { out ->
                    inp.copyTo(out)
                }
            }
            if (tmpFile.exists() && tmpFile.length() > 0L) tmpFile else {
                tmpFile.delete()
                null
            }
        }.getOrNull()
    }

    private fun decodeBitmapReliably(
        context: Context,
        sourceUri: Uri,
        localFile: File?,
        maxDimensionPx: Int
    ): Bitmap? {
        val decodeTarget = maxDimensionPx * 2

        // 1) Prefer ImageDecoder on API 28+ (supports HEIC/AVIF/WebP + automatic EXIF orientation)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decodedByApi28 = runCatching {
                val source = if (localFile != null && localFile.exists()) {
                    ImageDecoder.createSource(localFile)
                } else {
                    ImageDecoder.createSource(context.contentResolver, sourceUri)
                }
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                    val maxSide = max(info.size.width, info.size.height)
                    if (maxSide > decodeTarget) {
                        val ratio = decodeTarget.toFloat() / maxSide.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                            (info.size.height * ratio).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            }.getOrNull()
            if (decodedByApi28 != null) return decodedByApi28
        }

        // 2) Fallback: BitmapFactory with bounded sampling from seekable local copy or stream
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (localFile != null && localFile.exists()) {
                BitmapFactory.decodeFile(localFile.absolutePath, boundsOpts)
            } else {
                openStreamForUri(context, sourceUri)?.use { inp ->
                    BitmapFactory.decodeStream(inp, null, boundsOpts)
                }
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sampleSize = 1
            while ((srcW / sampleSize) > decodeTarget || (srcH / sampleSize) > decodeTarget) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            if (localFile != null && localFile.exists()) {
                BitmapFactory.decodeFile(localFile.absolutePath, decodeOpts)
            } else {
                openStreamForUri(context, sourceUri)?.use { inp ->
                    BitmapFactory.decodeStream(inp, null, decodeOpts)
                }
            }
        }.getOrNull()
    }

    /**
     * Removes border-connected background pixels (WhiteBG / wybg) using edge color sampling,
     * adaptive BFS flood-fill with gradient continuity, and 1px edge matting onto pure #FFFFFF.
     */
    fun applyWhiteBackground(
        source: Bitmap,
        strength: WhiteBgStrength = WhiteBgStrength.BALANCED
    ): Bitmap {
        val width = source.width
        val height = source.height
        val argbSource = if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val totalPixels = width * height
        val pixels = IntArray(totalPixels)
        argbSource.getPixels(pixels, 0, width, 0, 0, width, height)
        if (argbSource !== source && !argbSource.isRecycled) {
            argbSource.recycle()
        }

        // 1. Sample 4 perimeter borders to estimate dominant background color
        val borderColors = ArrayList<Int>(2 * (width + height))
        for (x in 0 until width) {
            borderColors.add(pixels[x])
            borderColors.add(pixels[(height - 1) * width + x])
        }
        for (y in 1 until height - 1) {
            borderColors.add(pixels[y * width])
            borderColors.add(pixels[y * width + (width - 1)])
        }

        // Find median channel values for robust outlier rejection if tool touches one edge
        val reds = IntArray(borderColors.size)
        val greens = IntArray(borderColors.size)
        val blues = IntArray(borderColors.size)
        borderColors.forEachIndexed { i, c ->
            reds[i] = Color.red(c)
            greens[i] = Color.green(c)
            blues[i] = Color.blue(c)
        }
        reds.sort()
        greens.sort()
        blues.sort()
        val mid = borderColors.size / 2
        val bgR = reds[mid]
        val bgG = greens[mid]
        val bgB = blues[mid]
        val bgLuma = (0.299f * bgR + 0.587f * bgG + 0.114f * bgB)

        // 2. Edge-seeded BFS flood-fill
        val bgMask = BooleanArray(totalPixels)
        val queue = IntArray(totalPixels)
        var head = 0
        var tail = 0

        val baseThreshold = strength.distanceThreshold
        val softStepThreshold = baseThreshold * 0.58f

        fun isLikelyBackground(idx: Int, parentIdx: Int): Boolean {
            val c = pixels[idx]
            val a = Color.alpha(c)
            if (a < 28) return true

            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)

            val distToSeed = colorDistance(r, g, b, bgR, bgG, bgB)
            if (distToSeed <= baseThreshold) return true

            // Smooth lighting gradient propagation across neutral/studio surfaces
            if (parentIdx >= 0) {
                val pc = pixels[parentIdx]
                val pr = Color.red(pc)
                val pg = Color.green(pc)
                val pb = Color.blue(pc)
                val stepDist = colorDistance(r, g, b, pr, pg, pb)
                val sat = max(r, max(g, b)) - min(r, min(g, b))
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val similarLumaZone = abs(luma - bgLuma) <= baseThreshold * 1.45f
                if (stepDist <= softStepThreshold && distToSeed <= baseThreshold * 1.75f && sat <= 46 && similarLumaZone) {
                    return true
                }
            }
            return false
        }

        fun enqueueSeed(idx: Int) {
            if (!bgMask[idx] && isLikelyBackground(idx, -1)) {
                bgMask[idx] = true
                queue[tail++] = idx
            }
        }

        for (x in 0 until width) {
            enqueueSeed(x)
            enqueueSeed((height - 1) * width + x)
        }
        for (y in 1 until height - 1) {
            enqueueSeed(y * width)
            enqueueSeed(y * width + (width - 1))
        }

        while (head < tail) {
            val curr = queue[head++]
            val cx = curr % width
            val cy = curr / width

            if (cx > 0) {
                val left = curr - 1
                if (!bgMask[left] && isLikelyBackground(left, curr)) {
                    bgMask[left] = true
                    queue[tail++] = left
                }
            }
            if (cx + 1 < width) {
                val right = curr + 1
                if (!bgMask[right] && isLikelyBackground(right, curr)) {
                    bgMask[right] = true
                    queue[tail++] = right
                }
            }
            if (cy > 0) {
                val up = curr - width
                if (!bgMask[up] && isLikelyBackground(up, curr)) {
                    bgMask[up] = true
                    queue[tail++] = up
                }
            }
            if (cy + 1 < height) {
                val down = curr + width
                if (!bgMask[down] && isLikelyBackground(down, curr)) {
                    bgMask[down] = true
                    queue[tail++] = down
                }
            }
        }

        // 3. Apply crisp pure white #FFFFFF background + 1px anti-aliased edge feathering
        val output = IntArray(totalPixels)
        val featherLimit = baseThreshold + strength.featherMargin

        for (i in 0 until totalPixels) {
            if (bgMask[i]) {
                output[i] = Color.WHITE
            } else {
                val x = i % width
                val y = i / width
                val c = pixels[i]
                val a = Color.alpha(c)
                var r = Color.red(c)
                var g = Color.green(c)
                var b = Color.blue(c)

                // Composite existing alpha onto pure white
                if (a < 255) {
                    val alphaF = a / 255f
                    r = (r * alphaF + 255f * (1f - alphaF)).roundToInt().coerceIn(0, 255)
                    g = (g * alphaF + 255f * (1f - alphaF)).roundToInt().coerceIn(0, 255)
                    b = (b * alphaF + 255f * (1f - alphaF)).roundToInt().coerceIn(0, 255)
                }

                // Softly blend foreground edge pixels adjacent to removed background
                val touchesBg = (x > 0 && bgMask[i - 1]) ||
                    (x + 1 < width && bgMask[i + 1]) ||
                    (y > 0 && bgMask[i - width]) ||
                    (y + 1 < height && bgMask[i + width])

                if (touchesBg) {
                    val dist = colorDistance(r, g, b, bgR, bgG, bgB)
                    if (dist < featherLimit) {
                        val fgWeight = ((dist - baseThreshold * 0.5f) / (featherLimit - baseThreshold * 0.5f))
                            .coerceIn(0.28f, 1f)
                        r = (r * fgWeight + 255f * (1f - fgWeight)).roundToInt().coerceIn(0, 255)
                        g = (g * fgWeight + 255f * (1f - fgWeight)).roundToInt().coerceIn(0, 255)
                        b = (b * fgWeight + 255f * (1f - fgWeight)).roundToInt().coerceIn(0, 255)
                    }
                }

                output[i] = Color.argb(255, r, g, b)
            }
        }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(output, 0, width, 0, 0, width, height)
        }
    }

    fun flattenOntoWhiteBackground(source: Bitmap): Bitmap {
        val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(source, 0f, 0f, null)
        return result
    }

    fun scaleDownMaintainingAspectRatio(source: Bitmap, maxDimensionPx: Int): Bitmap {
        val w = source.width
        val h = source.height
        val maxSide = max(w, h)
        if (maxSide <= maxDimensionPx || maxSide <= 0) return source
        val ratio = maxDimensionPx.toFloat() / maxSide.toFloat()
        val targetW = (w * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (h * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    fun encodeBitmapAsWebp(
        bitmap: Bitmap,
        outputFile: File,
        quality: Int = DEFAULT_WEBP_QUALITY
    ): Long {
        outputFile.parentFile?.mkdirs()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        FileOutputStream(outputFile).buffered().use { out ->
            val ok = bitmap.compress(format, quality.coerceIn(30, 95), out)
            check(ok) { "فشل ضغط الصورة بصيغة WebP" }
        }
        return outputFile.length()
    }

    suspend fun measureProductImagesStorage(context: Context): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val dir = imagesDirectory(context)
        val files = dir.listFiles()?.filter { it.isFile }.orEmpty()
        files.size to files.sumOf { it.length() }
    }

    suspend fun cleanupOrphanedProductImages(
        context: Context,
        activeImageUris: Set<String>
    ): Pair<Int, Long> = withContext(Dispatchers.IO) {
        val dir = imagesDirectory(context)
        val activePaths = activeImageUris.mapNotNull { raw ->
            runCatching { Uri.parse(raw).path }.getOrNull() ?: raw
        }.toSet()
        var deleted = 0
        var freed = 0L
        dir.listFiles()?.filter { it.isFile }?.forEach { f ->
            if (f.absolutePath !in activePaths) {
                val len = f.length()
                if (runCatching { f.delete() }.getOrDefault(false)) {
                    deleted++
                    freed += len
                }
            }
        }
        deleted to freed
    }

    private fun colorDistance(r1: Int, g1: Int, b1: Int, r2: Int, g2: Int, b2: Int): Float {
        val dr = (r1 - r2).toFloat()
        val dg = (g1 - g2).toFloat()
        val db = (b1 - b2).toFloat()
        // Weighted perceptual Euclidean RGB distance
        return sqrt(0.30f * dr * dr + 0.59f * dg * dg + 0.11f * db * db)
    }

    private fun openStreamForUri(context: Context, uri: Uri) =
        if (uri.scheme == "file" && uri.path != null) {
            File(uri.path!!).takeIf { it.exists() }?.inputStream()
        } else {
            context.contentResolver.openInputStream(uri)
        }

    private fun measureUriBytes(context: Context, uri: Uri): Long {
        if (uri.scheme == "file" && uri.path != null) {
            return File(uri.path!!).takeIf { it.exists() }?.length() ?: 0L
        }
        runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                if (afd.length >= 0L) return afd.length
            }
        }
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { inp ->
                val buf = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = inp.read(buf)
                    if (read <= 0) break
                    total += read
                }
                total
            } ?: 0L
        }.getOrDefault(0L)
    }
}
