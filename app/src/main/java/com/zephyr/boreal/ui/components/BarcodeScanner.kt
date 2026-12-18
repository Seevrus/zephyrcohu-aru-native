package com.zephyr.boreal.ui.components

import android.Manifest
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.zephyr.boreal.R
import com.zephyr.boreal.ui.theme.BorealColors
import kotlinx.coroutines.delay

internal const val BARCODE_CAPTURE_TAG = "barcode_capture"

private const val FREEZE_MILLIS = 400L
private const val FOCUS_RING_MILLIS = 600L
private const val DISABLED_SHUTTER_ALPHA = 0.4f
private const val SHUTTER_RING_ALPHA = 0.9f
private val NEAREST_BARCODE_THRESHOLD = 40.dp
private val TAP_SLOP = 16.dp

/**
 * The camera, with the barcodes in view outlined: the user aims the cross at one and taps, and only
 * then is [onBarcodeScanned] called, once, with that code.
 */
@Composable
fun BarcodeScanner(
  onBarcodeScanned: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  var hasCameraPermission by remember { mutableStateOf(false) }

  val cameraPermissionLauncher =
    rememberLauncherForActivityResult(
      contract = ActivityResultContracts.RequestPermission(),
      onResult = { granted ->
        hasCameraPermission = granted
      },
    )

  LaunchedEffect(Unit) {
    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
      android.content.pm.PackageManager.PERMISSION_GRANTED
    ) {
      hasCameraPermission = true
    } else {
      cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  if (hasCameraPermission) {
    CameraWithCapture(onBarcodeScanned = onBarcodeScanned, modifier = modifier)
  } else {
    Column(
      modifier = modifier.fillMaxSize().padding(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      ErrorCard(
        message = stringResource(R.string.scanner_permission_required),
        modifier = Modifier.fillMaxWidth(),
      )
      Spacer(modifier = Modifier.height(16.dp))
      BorealButton(
        text = stringResource(R.string.scanner_open_settings),
        variant = ButtonVariant.NEUTRAL,
        onClick = {
          val intent =
            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
              data = android.net.Uri.fromParts("package", context.packageName, null)
            }
          context.startActivity(intent)
        },
      )
    }
  }
}

@Composable
private fun CameraWithCapture(
  onBarcodeScanned: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  var candidates by remember { mutableStateOf<List<BarcodeCandidate>>(emptyList()) }
  val previewView = remember { PreviewView(context) }
  val controller = remember { LifecycleCameraController(context) }
  val barcodeScanner =
    remember {
      BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS).build(),
      )
    }

  DisposableEffect(controller) {
    controller.isTapToFocusEnabled = false
    controller.setImageAnalysisAnalyzer(
      ContextCompat.getMainExecutor(context),
      MlKitAnalyzer(
        listOf(barcodeScanner),
        ImageAnalysis.COORDINATE_SYSTEM_VIEW_REFERENCED,
        ContextCompat.getMainExecutor(context),
      ) { result ->
        val barcodes = result.getValue(barcodeScanner)
        val failure = result.getThrowable(barcodeScanner)

        if (failure != null) {
          Log.e("BarcodeScanner", "Barcode scanning failed", failure)
        }

        candidates = barcodes.orEmpty().mapNotNull { it.toCandidate() }
      },
    )
    controller.bindToLifecycle(lifecycleOwner)
    previewView.controller = controller

    onDispose {
      controller.unbind()
      barcodeScanner.close()
    }
  }

  Box(modifier = modifier) {
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
    BarcodeCaptureContent(
      candidates = candidates,
      onBarcodeScanned = onBarcodeScanned,
      onFocusAt = { point ->
        val meteringPoint = previewView.meteringPointFactory.createPoint(point.x, point.y)
        controller.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(meteringPoint).build())
      },
      modifier = Modifier.fillMaxSize(),
    )
  }
}

private fun Barcode.toCandidate(): BarcodeCandidate? {
  val value = rawValue
  val box = boundingBox

  return if (value != null && box != null) BarcodeCandidate(value, box.toComposeRect()) else null
}

private class FocusRing(
  val at: Offset,
)

/**
 * What the user sees and does over the camera picture: the cross to aim with, an outline around every
 * barcode in view (thick around the one the cross is on), a shutter, and the value about to be taken.
 * Nothing is committed before a tap; the commit freezes the outline for a moment, then reports once.
 */
@Composable
internal fun BarcodeCaptureContent(
  candidates: List<BarcodeCandidate>,
  onBarcodeScanned: (String) -> Unit,
  onFocusAt: (Offset) -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val currentCandidates by rememberUpdatedState(candidates)
  val currentOnBarcodeScanned by rememberUpdatedState(onBarcodeScanned)
  val currentOnFocusAt by rememberUpdatedState(onFocusAt)
  val latch = remember { BarcodeCommitLatch() }
  var chosen by remember { mutableStateOf<BarcodeCandidate?>(null) }
  var focusRing by remember { mutableStateOf<FocusRing?>(null) }
  var size by remember { mutableStateOf(IntSize.Zero) }

  val reticle = Offset(size.width / 2f, size.height / 2f)
  val selected =
    chosen ?: BarcodeSelection.select(candidates, reticle, with(density) { NEAREST_BARCODE_THRESHOLD.toPx() })

  fun commit(candidate: BarcodeCandidate) {
    if (latch.tryCommit()) {
      chosen = candidate
    }
  }

  LaunchedEffect(chosen) {
    chosen?.let {
      delay(FREEZE_MILLIS)
      currentOnBarcodeScanned(it.value)
    }
  }

  LaunchedEffect(focusRing) {
    if (focusRing != null) {
      delay(FOCUS_RING_MILLIS)
      focusRing = null
    }
  }

  Box(
    modifier =
      modifier
        .testTag(BARCODE_CAPTURE_TAG)
        .pointerInput(Unit) {
          detectTapGestures { point ->
            if (chosen == null) {
              val hit = BarcodeSelection.hit(currentCandidates, point, TAP_SLOP.toPx())

              if (hit != null) {
                commit(hit)
              } else {
                focusRing = FocusRing(point)
                currentOnFocusAt(point)
              }
            }
          }
        }.onSizeChanged { size = it },
  ) {
    OutlinesAndReticle(
      candidates = if (chosen != null) emptyList() else candidates,
      selected = selected,
      reticle = reticle,
      focusRing = focusRing,
    )

    AimHint(modifier = Modifier.align(Alignment.TopCenter))

    ShutterControls(
      value = selected?.value,
      isEnabled = selected != null && chosen == null,
      onShutter = { selected?.let(::commit) },
      modifier = Modifier.align(Alignment.BottomCenter),
    )
  }
}

@Composable
private fun AimHint(modifier: Modifier = Modifier) {
  Text(
    text = stringResource(R.string.scanner_aim_hint),
    color = Color.White,
    style = MaterialTheme.typography.bodySmall,
    modifier =
      modifier
        .padding(8.dp)
        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
        .padding(horizontal = 8.dp, vertical = 4.dp),
  )
}

/** The value about to be taken, above a large round shutter (it is used with gloves, in a moving van). */
@Composable
private fun ShutterControls(
  value: String?,
  isEnabled: Boolean,
  onShutter: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shutterLabel = stringResource(R.string.scanner_shutter)

  Column(
    modifier = modifier.padding(bottom = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    value?.let {
      Text(
        text = it,
        color = Color.White,
        style = MaterialTheme.typography.bodyMedium,
        modifier =
          Modifier
            .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 4.dp),
      )
      Spacer(modifier = Modifier.height(8.dp))
    }

    Box(
      modifier =
        Modifier
          .size(72.dp)
          .alpha(if (isEnabled) 1f else DISABLED_SHUTTER_ALPHA)
          .background(Color.White.copy(alpha = SHUTTER_RING_ALPHA), CircleShape)
          .padding(6.dp)
          .background(BorealColors.Warning, CircleShape)
          .semantics { contentDescription = shutterLabel }
          .clickable(enabled = isEnabled, role = Role.Button, onClick = onShutter),
    )
  }
}

@Composable
private fun OutlinesAndReticle(
  candidates: List<BarcodeCandidate>,
  selected: BarcodeCandidate?,
  reticle: Offset,
  focusRing: FocusRing?,
) {
  Canvas(modifier = Modifier.fillMaxSize()) {
    candidates.filter { it != selected }.forEach {
      drawRect(
        color = BorealColors.Gray200,
        topLeft = it.box.topLeft,
        size = Size(it.box.width, it.box.height),
        style = Stroke(width = 2.dp.toPx()),
      )
    }

    selected?.let {
      drawRect(
        color = BorealColors.Warning,
        topLeft = it.box.topLeft,
        size = Size(it.box.width, it.box.height),
        style = Stroke(width = 5.dp.toPx()),
      )
    }

    val arm = 14.dp.toPx()
    val reticleColor = Color.White
    drawLine(reticleColor, Offset(reticle.x - arm, reticle.y), Offset(reticle.x + arm, reticle.y), 2.dp.toPx())
    drawLine(reticleColor, Offset(reticle.x, reticle.y - arm), Offset(reticle.x, reticle.y + arm), 2.dp.toPx())

    focusRing?.let {
      drawCircle(Color.White, radius = 28.dp.toPx(), center = it.at, style = Stroke(width = 2.dp.toPx()))
    }
  }
}
