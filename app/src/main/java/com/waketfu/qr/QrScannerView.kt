package com.waketfu.qr

import android.graphics.ImageFormat
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure open-source CameraX + ZXing QR scanner with optional torch control.
 * Processes frames strictly on-device with zero proprietary libraries (F-Droid compatible).
 */
@Composable
fun QrScannerView(
    modifier: Modifier = Modifier,
    torchEnabled: Boolean = false,
    cutoutFraction: Float = 0.68f,
    useTextureView: Boolean = false,
    onHasFlashUnit: (Boolean) -> Unit = {},
    onQrDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnQrDetected by rememberUpdatedState(onQrDetected)
    val latestOnHasFlashUnit by rememberUpdatedState(onHasFlashUnit)
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val disposed = remember { AtomicBoolean(false) }
    var cameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    val reader = remember {
        MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true
                )
            )
        }
    }
    val frameBuffers = remember { FrameBuffers() }

    LaunchedEffect(boundCamera, torchEnabled) {
        val cam = boundCamera ?: return@LaunchedEffect
        if (cam.cameraInfo.hasFlashUnit()) {
            runCatching { cam.cameraControl.enableTorch(torchEnabled) }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            runCatching {
                boundCamera?.cameraControl?.enableTorch(false)
                cameraProvider?.unbindAll()
            }
            cameraExecutor.shutdown()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                if (useTextureView) {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }
            }
            val viewDims = intArrayOf(0, 0)
            previewView.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                synchronized(viewDims) {
                    viewDims[0] = v.width
                    viewDims[1] = v.height
                }
            }
            previewView.post {
                if (previewView.width > 0 && previewView.height > 0) {
                    synchronized(viewDims) {
                        viewDims[0] = previewView.width
                        viewDims[1] = previewView.height
                    }
                }
            }
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                if (disposed.get()) return@addListener
                val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
                cameraProvider = provider

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    try {
                        if (!disposed.get()) {
                            val vw: Int
                            val vh: Int
                            synchronized(viewDims) {
                                vw = viewDims[0]
                                vh = viewDims[1]
                            }
                            val decoded = decodeQrFrame(
                                imageProxy = imageProxy,
                                reader = reader,
                                buffers = frameBuffers,
                                viewWidth = vw,
                                viewHeight = vh,
                                cutoutFraction = cutoutFraction
                            )
                            if (!decoded.isNullOrBlank()) {
                                mainExecutor.execute {
                                    if (!disposed.get()) {
                                        latestOnQrDetected(decoded)
                                    }
                                }
                            }
                        }
                    } finally {
                        reader.reset()
                        imageProxy.close()
                    }
                }

                runCatching {
                    provider.unbindAll()
                    val cam = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                    boundCamera = cam
                    latestOnHasFlashUnit(cam.cameraInfo.hasFlashUnit())
                }
            }, mainExecutor)
            previewView
        }
    )
}

/** Reusable scratch arrays owned strictly by the single-threaded camera analyzer. */
private class FrameBuffers {
    private var yData = ByteArray(0)
    private var rowBytes = ByteArray(0)
    private var rotatedData = ByteArray(0)

    fun ensureY(size: Int): ByteArray {
        if (yData.size != size) yData = ByteArray(size)
        return yData
    }

    fun ensureRow(size: Int): ByteArray {
        if (rowBytes.size < size) rowBytes = ByteArray(size)
        return rowBytes
    }

    fun ensureRotated(size: Int): ByteArray {
        if (rotatedData.size != size) rotatedData = ByteArray(size)
        return rotatedData
    }
}

private fun decodeQrFrame(
    imageProxy: ImageProxy,
    reader: MultiFormatReader,
    buffers: FrameBuffers,
    viewWidth: Int,
    viewHeight: Int,
    cutoutFraction: Float
): String? {
    if (imageProxy.format != ImageFormat.YUV_420_888) return null
    val yPlane = imageProxy.planes.firstOrNull() ?: return null
    val width = imageProxy.width
    val height = imageProxy.height
    val rowStride = yPlane.rowStride
    val pixelStride = yPlane.pixelStride
    val buffer = yPlane.buffer

    val ySize = width * height
    val yData = buffers.ensureY(ySize)
    if (buffer.position() != 0) buffer.rewind()
    val limit = buffer.limit()
    if (pixelStride == 1 && rowStride == width) {
        val copyLen = buffer.remaining().coerceAtMost(ySize)
        buffer.get(yData, 0, copyLen)
    } else {
        val rowBytes = buffers.ensureRow(rowStride)
        for (row in 0 until height) {
            val rowStart = row * rowStride
            if (rowStart >= limit) break
            buffer.position(rowStart)
            val remaining = buffer.remaining().coerceAtMost(rowStride)
            buffer.get(rowBytes, 0, remaining)
            val destOffset = row * width
            if (pixelStride == 1) {
                System.arraycopy(rowBytes, 0, yData, destOffset, width.coerceAtMost(remaining))
            } else {
                for (col in 0 until width) {
                    val srcIdx = col * pixelStride
                    if (srcIdx < remaining) {
                        yData[destOffset + col] = rowBytes[srcIdx]
                    }
                }
            }
        }
    }

    val rotated = rotateYPlane(yData, width, height, imageProxy.imageInfo.rotationDegrees, buffers)
    val rotW = rotated.width
    val rotH = rotated.height
    val clampedFraction = cutoutFraction.coerceIn(0.2f, 1.0f)
    val visibleMin = if (viewWidth > 0 && viewHeight > 0) {
        // Match PreviewView.ScaleType.FILL_CENTER uniform scaling
        val scale = maxOf(viewWidth.toFloat() / rotW, viewHeight.toFloat() / rotH)
        minOf(viewWidth / scale, viewHeight / scale)
    } else {
        minOf(rotW, rotH).toFloat()
    }
    val cropSide = (visibleMin * clampedFraction).toInt().coerceIn(1, minOf(rotW, rotH))
    val cropLeft = ((rotW - cropSide) / 2).coerceIn(0, rotW - cropSide)
    val cropTop = ((rotH - cropSide) / 2).coerceIn(0, rotH - cropSide)

    val source = PlanarYUVLuminanceSource(
        rotated.data,
        rotW,
        rotH,
        cropLeft,
        cropTop,
        cropSide,
        cropSide,
        false
    )
    return try {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: NotFoundException) {
        null
    }
}

private data class RotatedFrame(val data: ByteArray, val width: Int, val height: Int)

private fun rotateYPlane(
    data: ByteArray,
    width: Int,
    height: Int,
    degrees: Int,
    buffers: FrameBuffers
): RotatedFrame =
    when ((degrees % 360 + 360) % 360) {
        90 -> {
            val out = buffers.ensureRotated(data.size)
            for (y in 0 until height) {
                val rowOffset = y * width
                val destCol = height - 1 - y
                for (x in 0 until width) {
                    out[x * height + destCol] = data[rowOffset + x]
                }
            }
            RotatedFrame(out, height, width)
        }
        180 -> {
            val out = buffers.ensureRotated(data.size)
            val last = data.size - 1
            for (i in data.indices) {
                out[last - i] = data[i]
            }
            RotatedFrame(out, width, height)
        }
        270 -> {
            val out = buffers.ensureRotated(data.size)
            for (y in 0 until height) {
                val rowOffset = y * width
                for (x in 0 until width) {
                    out[(width - 1 - x) * height + y] = data[rowOffset + x]
                }
            }
            RotatedFrame(out, height, width)
        }
        else -> RotatedFrame(data, width, height)
    }
