package au.com.receiptbudget.ui

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** 从内部存储加载小票照片；用采样避免大图 OOM。 */
@Composable
private fun rememberReceiptBitmap(path: String?, sampleSize: Int) = remember(path, sampleSize) {
    if (path.isNullOrBlank()) return@remember null
    runCatching {
        BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        )?.asImageBitmap()
    }.getOrNull()
}

/** 账目列表中的照片缩略图，点击可打开大图。 */
@Composable
fun ReceiptThumbnail(
    path: String?,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null
) {
    val bitmap = rememberReceiptBitmap(path, sampleSize = 4) ?: return
    Card(
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.size(56.dp).then(if (onOpen != null) Modifier.clickable { onOpen() } else Modifier)
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = "小票照片",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(56.dp)
        )
    }
}

/** 确认页顶部的照片预览。 */
@Composable
fun ReceiptPhotoPreview(
    path: String?,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 260.dp,
    onOpen: (() -> Unit)? = null
) {
    val bitmap = rememberReceiptBitmap(path, sampleSize = 2) ?: return
    Card(
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth().then(if (onOpen != null) Modifier.clickable { onOpen() } else Modifier)
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = "小票照片",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight)
        )
    }
}

/**
 * 点击缩略图后的大图查看弹窗：
 * 支持双指缩放、拖动平移，右上角关闭按钮，双击复位。
 */
@Composable
fun ReceiptPhotoViewer(path: String?, onDismiss: () -> Unit) {
    if (path.isNullOrBlank()) return
    val bitmap = rememberReceiptBitmap(path, sampleSize = 1) ?: return

    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 8f)
                        if (scale <= 1f) {
                            offsetX = 0f
                            offsetY = 0f
                        } else {
                            offsetX += pan.x
                            offsetY += pan.y
                        }
                    }
                }
                .clickable { onDismiss() }
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = "小票照片大图",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    )
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .background(
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                        RoundedCornerShape(50)
                    )
            ) {
                Icon(Icons.Default.Close, contentDescription = "关闭", tint = MaterialTheme.colorScheme.onSurface)
            }

            Text(
                text = "双指缩放 · 拖动查看 · 点击空白处关闭",
                style = MaterialTheme.typography.bodySmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(20.dp)
            )
        }
    }
}
