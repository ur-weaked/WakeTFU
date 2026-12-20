package com.waketfu.qr

import android.graphics.ImageFormat
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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

/**
 * Pure open-source CameraX + ZXing QR scanner.
 * Processes frames strictly on-device with zero proprietary libraries (F-Droid compatible).
 */
@Composable
fun QrScannerView(
    modifier: Modifier = Modifier,
    onQrDetected: (String) -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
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

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val providerFuture = ProcessCameraProvider.getInstance(ctx)
            providerFuture.addListener({
                val provider = providerFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    try {
                        val decoded = decodeQrFrame(imageProxy, reader)
                        if (!decoded.isNullOrBlank()) {
                            onQrDetected(decoded)
                        }
                    } finally {
                        reader.reset()
                        imageProxy.close()
                    }
                }

                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis
                    )
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}

private fun decodeQrFrame(imageProxy: ImageProxy, reader: MultiFormatReader): String? {
    if (imageProxy.format != ImageFormat.YUV_420_888) return null
    val yPlane = imageProxy.planes.firstOrNull() ?: return null
    val width = imageProxy.width
    val height = imageProxy.height
    val rowStride = yPlane.rowStride
    val pixelStride = yPlane.pixelStride
    val buffer = yPlane.buffer

    val yData = ByteArray(width * height)
    if (pixelStride == 1 && rowStride == width) {
        buffer.get(yData, 0, yData.size)
    } else {
        val rowBytes = ByteArray(rowStride)
        for (row in 0 until height) {
            buffer.position(row * rowStride)
            val remaining = buffer.remaining().coerceAtMost(rowStride)
            buffer.get(rowBytes, 0, remaining)
            val destOffset = row * width
            if (pixelStride == 1) {
                System.arraycopy(rowBytes, 0, yData, destOffset, width)
            } else {
                for (col in 0 until width) {
                    yData[destOffset + col] = rowBytes[col * pixelStride]
                }
            }
        }
    }

    val rotated = rotateYPlane(yData, width, height, imageProxy.imageInfo.rotationDegrees)
    val source = PlanarYUVLuminanceSource(
        rotated.data,
        rotated.width,
        rotated.height,
        0,
        0,
        rotated.width,
        rotated.height,
        false
    )
    return try {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: NotFoundException) {
        null
    }
}

private data class RotatedFrame(val data: ByteArray, val width: Int, val height: Int)

private fun rotateYPlane(data: ByteArray, width: Int, height: Int, degrees: Int): RotatedFrame =
    when ((degrees % 360 + 360) % 360) {
        90 -> {
            val out = ByteArray(data.size)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    out[x * height + (height - 1 - y)] = data[y * width + x]
                }
            }
            RotatedFrame(out, height, width)
        }
        180 -> {
            val out = ByteArray(data.size)
            for (i in data.indices) {
                out[data.size - 1 - i] = data[i]
            }
            RotatedFrame(out, width, height)
        }
        270 -> {
            val out = ByteArray(data.size)
            for (y in 0 until height) {
                for (x in 0 until width) {
                    out[(width - 1 - x) * height + y] = data[y * width + x]
                }
            }
            RotatedFrame(out, height, width)
        }
        else -> RotatedFrame(data, width, height)
    }
