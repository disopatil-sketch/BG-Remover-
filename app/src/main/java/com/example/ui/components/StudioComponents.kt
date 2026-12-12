package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
fun CheckerboardBackground(
    modifier: Modifier = Modifier,
    cellSizeDp: Float = 14f,
    lightColor: Color = Color(0xFFF3F0FA),
    darkColor: Color = Color(0xFFE2DCF0)
) {
    Canvas(modifier = modifier) {
        val cell = cellSizeDp.dp.toPx().coerceAtLeast(8f)
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        drawRect(lightColor)
        for (r in 0..rows) {
            for (c in 0..cols) {
                if ((r + c) % 2 == 1) {
                    drawRect(
                        color = darkColor,
                        topLeft = Offset(c * cell, r * cell),
                        size = Size(cell, cell)
                    )
                }
            }
        }
    }
}

@Composable
fun BeforeAfterComparisonSlider(
    beforeBitmap: Bitmap,
    afterBitmap: Bitmap,
    modifier: Modifier = Modifier
) {
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var containerWidthPx by remember { mutableFloatStateOf(1f) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .onSizeChanged { containerWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    splitFraction = (splitFraction + dragAmount / containerWidthPx).coerceIn(0.05f, 0.95f)
                }
            }
            .testTag("before_after_slider")
    ) {
        CheckerboardBackground(modifier = Modifier.fillMaxSize())

        // After image (right side / full base)
        Image(
            bitmap = afterBitmap.asImageBitmap(),
            contentDescription = "Edited cutout preview",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )

        // Before image clipped to left fraction
        Canvas(modifier = Modifier.fillMaxSize()) {
            val splitX = size.width * splitFraction
            clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height, clipOp = ClipOp.Intersect) {
                val img = beforeBitmap.asImageBitmap()
                val imgRatio = img.width.toFloat() / img.height.toFloat()
                val boxRatio = size.width / size.height
                val drawW: Float
                val drawH: Float
                if (imgRatio > boxRatio) {
                    drawW = size.width
                    drawH = size.width / imgRatio
                } else {
                    drawH = size.height
                    drawW = size.height * imgRatio
                }
                val dx = (size.width - drawW) / 2f
                val dy = (size.height - drawH) / 2f
                drawImage(
                    image = img,
                    dstOffset = androidx.compose.ui.unit.IntOffset(dx.roundToInt(), dy.roundToInt()),
                    dstSize = androidx.compose.ui.unit.IntSize(drawW.roundToInt(), drawH.roundToInt())
                )
            }
        }

        // Divider line & handle
        val lineX = (containerWidthPx * splitFraction).roundToInt()
        Box(
            modifier = Modifier
                .offset { IntOffset(lineX - 2, 0) }
                .width(3.dp)
                .fillMaxHeight()
                .background(Color.White)
        )
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset { IntOffset(lineX - 42, 0) }
                .size(40.dp)
                .border(2.dp, Color.White, CircleShape)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.CompareArrows,
                    contentDescription = "Slide to compare before and after",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Labels
        Surface(
            color = Color.Black.copy(alpha = 0.55f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Text(
                text = "Before",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
        ) {
            Text(
                text = "After",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun CloudAiConsentDialog(
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDecline,
        icon = {
            Icon(
                imageVector = Icons.Default.PrivacyTip,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Enable Cloud AI (Gemini)?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Standard background removal and manual editing run 100% on-device. " +
                        "Photos never leave your phone unless you explicitly trigger a Cloud AI tool."
                )
                Text(
                    "Enabling Cloud AI lets you use Gemini for smart object insights and AI background replacement. " +
                        "Only the active image is transmitted securely via Firebase App Check.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(onClick = onAccept) {
                Text("Allow Cloud AI")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDecline) {
                Text("Keep On-Device Only")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyBottomSheet(
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Privacy Policy & Data Safety", style = MaterialTheme.typography.headlineMedium)
            }
            Text(
                "BG Remover – AI Background Eraser is built with privacy-first, Google Play compliant architecture:",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            PolicyBullet(
                title = "On-Device Photo & Live Video AI",
                desc = "Portrait, subject, and live camera segmentation run locally on your device using ML Kit. Your photos and live video frames are not uploaded."
            )
            PolicyBullet(
                title = "Zero Broad Storage Permissions",
                desc = "We use the Android Photo Picker and MediaStore APIs instead of requesting broad external storage permissions."
            )
            PolicyBullet(
                title = "Opt-In Cloud AI Processing",
                desc = "Cloud AI features powered by Firebase AI Logic (Gemini) are disabled by default and only process an image after your explicit consent."
            )
            PolicyBullet(
                title = "Local Project Storage",
                desc = "Saved projects and favorite backgrounds stay in your device's private storage and can be deleted anytime."
            )
            PolicyBullet(
                title = "Advertising & Premium",
                desc = "Free tiers display Google AdMob ads. Upgrading to BG Remover Pro removes all ads."
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Close")
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun PolicyBullet(title: String, desc: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleSmall)
            }
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
