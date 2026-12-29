package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ReceiptViewerDialog(
  paths: List<String>,
  initialIndex: Int = 0,
  isBn: Boolean = false,
  onDismiss: () -> Unit,
  onRemoveAt: ((Int) -> Unit)? = null,
) {
  if (paths.isEmpty()) {
    LaunchedEffect(Unit) { onDismiss() }
    return
  }

  val safeInitial = initialIndex.coerceIn(0, paths.lastIndex)
  val pagerState = rememberPagerState(initialPage = safeInitial, pageCount = { paths.size })
  val scope = rememberCoroutineScope()
  var isCurrentPageZoomed by remember { mutableStateOf(false) }

  LaunchedEffect(pagerState.currentPage) {
    isCurrentPageZoomed = false
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(
      usePlatformDefaultWidth = false,
      decorFitsSystemWindows = false,
    ),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color.Black.copy(alpha = 0.96f)),
    ) {
      HorizontalPager(
        state = pagerState,
        userScrollEnabled = !isCurrentPageZoomed && paths.size > 1,
        modifier = Modifier.fillMaxSize(),
      ) { page ->
        val path = paths.getOrNull(page) ?: return@HorizontalPager
        var scale by remember(path) { mutableFloatStateOf(1f) }
        var offset by remember(path) { mutableStateOf(Offset.Zero) }
        var containerSize by remember { mutableStateOf(IntSize.Zero) }

        LaunchedEffect(pagerState.currentPage, scale) {
          if (pagerState.currentPage == page) {
            isCurrentPageZoomed = scale > 1.02f
          } else if (scale != 1f || offset != Offset.Zero) {
            scale = 1f
            offset = Offset.Zero
          }
        }

        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(path) {
              detectTapGestures(
                onDoubleTap = {
                  if (scale > 1.1f) {
                    scale = 1f
                    offset = Offset.Zero
                  } else {
                    scale = 2.5f
                  }
                },
              )
            }
            .pointerInput(path, scale > 1.02f) {
              if (scale > 1.02f) {
                detectTransformGestures { _, pan, zoom, _ ->
                  val newScale = (scale * zoom).coerceIn(1f, 4f)
                  val maxX = ((containerSize.width * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                  val maxY = ((containerSize.height * (newScale - 1f)) / 2f).coerceAtLeast(0f)
                  scale = newScale
                  offset = if (newScale <= 1.01f) {
                    Offset.Zero
                  } else {
                    Offset(
                      x = (offset.x + pan.x).coerceIn(-maxX, maxX),
                      y = (offset.y + pan.y).coerceIn(-maxY, maxY),
                    )
                  }
                }
              } else {
                // Only capture pinch-to-zoom when starting at 1x so pager keeps smooth horizontal swipes
                awaitPointerEventScope {
                  while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.size >= 2) {
                      val changes = event.changes
                      val prevDist = if (changes.size >= 2) {
                        (changes[0].previousPosition - changes[1].previousPosition).getDistance()
                      } else 0f
                      val currDist = if (changes.size >= 2) {
                        (changes[0].position - changes[1].position).getDistance()
                      } else 0f
                      if (prevDist > 0f && currDist > 0f) {
                        val zoom = currDist / prevDist
                        if (kotlin.math.abs(zoom - 1f) > 0.02f) {
                          scale = (scale * zoom).coerceIn(1f, 4f)
                          changes.forEach { it.consume() }
                        }
                      }
                    }
                  }
                }
              }
            },
        ) {
          AsyncImage(
            model = File(path),
            contentDescription = if (isBn) "রিসিপ্টের ছবি ${page + 1}" else "Receipt photo ${page + 1}",
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxSize()
              .padding(horizontal = 8.dp, vertical = 72.dp)
              .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
              },
          )
        }
      }

      // Top overlay bar
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
          .fillMaxWidth()
          .statusBarsPadding()
          .padding(horizontal = 8.dp, vertical = 8.dp)
          .align(Alignment.TopCenter),
      ) {
        IconButton(
          onClick = onDismiss,
          modifier = Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .testTag("receipt_viewer_close"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = if (isBn) "বন্ধ করুন" else "Close",
            tint = Color.White,
          )
        }

        Surface(
          color = Color.Black.copy(alpha = 0.55f),
          shape = RoundedCornerShape(999.dp),
        ) {
          Text(
            text = if (paths.size > 1) {
              "${pagerState.currentPage + 1} / ${paths.size}"
            } else {
              if (isBn) "রিসিপ্ট" else "Receipt"
            },
            style = MaterialTheme.typography.titleSmall.copy(
              fontWeight = FontWeight.SemiBold,
              fontFeatureSettings = "tnum",
            ),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
          )
        }

        if (onRemoveAt != null) {
          IconButton(
            onClick = { onRemoveAt(pagerState.currentPage) },
            modifier = Modifier
              .clip(CircleShape)
              .background(Color.Black.copy(alpha = 0.55f))
              .testTag("receipt_viewer_delete"),
          ) {
            Icon(
              imageVector = Icons.Rounded.DeleteOutline,
              contentDescription = if (isBn) "রিসিপ্ট মুছুন" else "Remove receipt",
              tint = Color(0xFFFF8A80),
            )
          }
        } else {
          Spacer(Modifier.size(48.dp))
        }
      }

      // Bottom navigation & zoom hint
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(bottom = 16.dp)
          .align(Alignment.BottomCenter),
      ) {
        if (paths.size > 1) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            IconButton(
              onClick = {
                val target = (pagerState.currentPage - 1).coerceAtLeast(0)
                scope.launch { pagerState.animateScrollToPage(target) }
              },
              enabled = pagerState.currentPage > 0,
              modifier = Modifier
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .testTag("receipt_viewer_prev"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = if (isBn) "আগের রিসিপ্ট" else "Previous receipt",
                tint = if (pagerState.currentPage > 0) Color.White else Color.White.copy(alpha = 0.35f),
              )
            }
            IconButton(
              onClick = {
                val target = (pagerState.currentPage + 1).coerceAtMost(paths.lastIndex)
                scope.launch { pagerState.animateScrollToPage(target) }
              },
              enabled = pagerState.currentPage < paths.lastIndex,
              modifier = Modifier
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.55f))
                .testTag("receipt_viewer_next"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = if (isBn) "পরের রিসিপ্ট" else "Next receipt",
                tint = if (pagerState.currentPage < paths.lastIndex) Color.White else Color.White.copy(alpha = 0.35f),
              )
            }
          }
        }
        if (!isCurrentPageZoomed) {
          Text(
            text = if (isBn) "জুম করতে পিঞ্চ বা ডাবল-ট্যাপ করুন" else "Pinch or double-tap to zoom",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.72f),
          )
        }
      }
    }
  }
}
