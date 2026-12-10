package com.morsepro.app.ui

import android.util.Range
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.morsepro.app.morse.LightDetector
import java.util.concurrent.Executors

/**
 * Viseur de la réception lumineuse : l'image de la caméra du dos, avec au centre le carré
 * de visée. Seule la luminosité de ce carré est mesurée, image par image ; aucune image
 * n'est enregistrée. La caméra suit le cycle de vie de l'écran (coupée en arrière-plan).
 */
@Composable
fun LightViewfinder(
    lightOn: Boolean,
    onEdge: (on: Boolean, atMs: Long) -> Unit,
    onError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val edge by rememberUpdatedState(onEdge)
    val error by rememberUpdatedState(onError)
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(owner) {
        val analyzerThread = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false

        future.addListener({
            if (disposed) return@addListener
            val p = runCatching { future.get() }.getOrElse { error(); return@addListener }
            provider = p
            val detector = LightDetector()
            fun bind(fixedFps: Boolean) {
                // 30 images/s constantes : dans la pénombre, la caméra descendrait sinon à 15,
                // trop peu pour distinguer un point d'un trait.
                val preview = Preview.Builder()
                    .apply { if (fixedFps) setTargetFrameRate(Range(30, 30)) }
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analyzerThread) { img ->
                    val plane = img.planes[0]
                    val level = LightDetector.aimLevel(plane.buffer, img.width, img.height, plane.rowStride, plane.pixelStride)
                    val atMs = img.imageInfo.timestamp / 1_000_000
                    img.close()
                    val was = detector.on
                    val now = detector.process(level)
                    if (now != was) main.execute { if (!disposed) edge(now, atMs) }
                }
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
            try {
                bind(fixedFps = true)
            } catch (e: Exception) {
                // Cadence fixe refusée par ce téléphone : cadence automatique.
                runCatching { bind(fixedFps = false) }.onFailure { error() }
            }
        }, main)

        onDispose {
            disposed = true
            provider?.unbindAll()
            analyzerThread.shutdown()
        }
    }

    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .clip(shape)
            .background(Color.Black)
            .border(3.dp, if (lightOn) Palette.antenna else Palette.gold, shape),
        contentAlignment = Alignment.Center,
    ) {
        AndroidView({ previewView }, Modifier.fillMaxSize())
        // Carré de visée : même taille que la zone mesurée (20 % de la largeur de l'image).
        Canvas(Modifier.fillMaxSize()) {
            val side = size.width * LightDetector.AIM_FRACTION
            val tl = Offset((size.width - side) / 2, (size.height - side) / 2)
            val color = if (lightOn) Palette.antenna else Color.White
            drawRoundRect(
                color, topLeft = tl, size = Size(side, side), cornerRadius = CornerRadius(6.dp.toPx()),
                style = Stroke(if (lightOn) 4.dp.toPx() else 2.dp.toPx()),
            )
        }
        Text(
            "Visez la lumière\ndans le carré",
            color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, bottom = 8.dp)
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
