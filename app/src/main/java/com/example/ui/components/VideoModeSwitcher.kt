package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.media.VideoEditorMode
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioGold
import com.example.ui.theme.StudioMagenta
import com.example.ui.theme.StudioViolet
import com.example.ui.theme.StudioVioletBright

/**
 * Custom crisp vector emblem for Reel Mode (9:16 vertical short-form reel frame + neon play).
 */
@Composable
fun ReelModeIcon(
    isSelected: Boolean = true,
    iconSize: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val activeAlpha = if (isSelected) 1f else 0.72f
    Canvas(modifier = modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val frameW = w * 0.62f
        val frameH = h * 0.88f
        val left = (w - frameW) / 2f
        val top = (h - frameH) / 2f

        val frameBrush = Brush.linearGradient(
            colors = listOf(
                StudioVioletBright.copy(alpha = activeAlpha),
                StudioMagenta.copy(alpha = activeAlpha),
                StudioCyan.copy(alpha = activeAlpha)
            )
        )

        if (isSelected) {
            drawRoundRect(
                color = StudioViolet.copy(alpha = 0.22f),
                topLeft = Offset(left, top),
                size = Size(frameW, frameH),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
            )
        }

        drawRoundRect(
            brush = frameBrush,
            topLeft = Offset(left, top),
            size = Size(frameW, frameH),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f),
            style = Stroke(width = w * 0.085f)
        )

        // Subtle film sprocket ticks on top and bottom
        val tickY1 = top + frameH * 0.16f
        val tickY2 = top + frameH * 0.84f
        drawLine(
            color = StudioCyan.copy(alpha = 0.75f * activeAlpha),
            start = Offset(left + frameW * 0.22f, tickY1),
            end = Offset(left + frameW * 0.78f, tickY1),
            strokeWidth = w * 0.055f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = StudioMagenta.copy(alpha = 0.75f * activeAlpha),
            start = Offset(left + frameW * 0.24f, tickY2),
            end = Offset(left + frameW * 0.76f, tickY2),
            strokeWidth = w * 0.055f,
            cap = StrokeCap.Round
        )

        // Center Reel Play Triangle
        val playPath = Path().apply {
            moveTo(w * 0.43f, h * 0.38f)
            lineTo(w * 0.63f, h * 0.50f)
            lineTo(w * 0.43f, h * 0.62f)
            close()
        }
        drawPath(
            path = playPath,
            color = if (isSelected) Color.White else StudioVioletBright.copy(alpha = 0.85f)
        )
    }
}

/**
 * Custom crisp vector emblem for Pro Mode (16:9 widescreen studio frame + royal crown + dual tracks).
 */
@Composable
fun ProModeIcon(
    isSelected: Boolean = true,
    iconSize: Dp = 24.dp,
    modifier: Modifier = Modifier
) {
    val activeAlpha = if (isSelected) 1f else 0.72f
    Canvas(modifier = modifier.size(iconSize)) {
        val w = size.width
        val h = size.height
        val frameW = w * 0.90f
        val frameH = h * 0.58f
        val left = (w - frameW) / 2f
        val top = h * 0.28f

        val frameBrush = Brush.linearGradient(
            colors = listOf(
                StudioBlue.copy(alpha = activeAlpha),
                StudioCyan.copy(alpha = activeAlpha),
                StudioGold.copy(alpha = activeAlpha)
            )
        )

        if (isSelected) {
            drawRoundRect(
                color = StudioBlue.copy(alpha = 0.22f),
                topLeft = Offset(left, top),
                size = Size(frameW, frameH),
                cornerRadius = CornerRadius(w * 0.12f, w * 0.12f)
            )
        }

        drawRoundRect(
            brush = frameBrush,
            topLeft = Offset(left, top),
            size = Size(frameW, frameH),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(width = w * 0.085f)
        )

        // Royal 3-peak mini crown above screen
        val crownPath = Path().apply {
            moveTo(w * 0.28f, top - h * 0.03f)
            lineTo(w * 0.34f, h * 0.08f)
            lineTo(w * 0.44f, h * 0.17f)
            lineTo(w * 0.50f, h * 0.06f)
            lineTo(w * 0.56f, h * 0.17f)
            lineTo(w * 0.66f, h * 0.08f)
            lineTo(w * 0.72f, top - h * 0.03f)
            close()
        }
        drawPath(
            path = crownPath,
            color = StudioGold.copy(alpha = activeAlpha),
            style = Stroke(width = w * 0.06f, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )

        // Widescreen Play & Pro Timeline Bars inside frame
        val playPath = Path().apply {
            moveTo(w * 0.43f, top + frameH * 0.24f)
            lineTo(w * 0.59f, top + frameH * 0.44f)
            lineTo(w * 0.43f, top + frameH * 0.64f)
            close()
        }
        drawPath(
            path = playPath,
            color = if (isSelected) Color.White else StudioCyan.copy(alpha = 0.85f)
        )

        // Pro multi-track bar inside bottom of widescreen frame
        drawLine(
            color = StudioGold.copy(alpha = 0.85f * activeAlpha),
            start = Offset(left + frameW * 0.18f, top + frameH * 0.80f),
            end = Offset(left + frameW * 0.82f, top + frameH * 0.80f),
            strokeWidth = w * 0.055f,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Interactive Reel Mode <-> Pro Mode toggle dock with custom emblems and a central quick-flip switch icon.
 */
@Composable
fun StudioModeSwitchToggleBar(
    selectedMode: VideoEditorMode,
    onSelectMode: (VideoEditorMode) -> Unit,
    reelTestTag: String,
    flipTestTag: String,
    proTestTag: String,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isReel = selectedMode == VideoEditorMode.REELS_SHORTS
    val flipRotation by animateFloatAsState(
        targetValue = if (isReel) 0f else 180f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "mode_flip_rotation"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.42f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ModeOptionPill(
                title = "Reel Mode",
                ratioBadge = "9:16",
                selected = isReel,
                accentColor = StudioViolet,
                modifier = Modifier
                    .weight(1f)
                    .testTag(reelTestTag),
                icon = {
                    ReelModeIcon(isSelected = isReel, iconSize = 22.dp)
                },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectMode(VideoEditorMode.REELS_SHORTS)
                }
            )

            // Center Dedicated Mode Switch Icon Button
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            if (isReel) {
                                listOf(StudioViolet, StudioCyan)
                            } else {
                                listOf(StudioBlue, StudioGold)
                            }
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val nextMode = if (isReel) {
                            VideoEditorMode.YOUTUBE_LONG
                        } else {
                            VideoEditorMode.REELS_SHORTS
                        }
                        onSelectMode(nextMode)
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .minimumInteractiveComponentSize()
                        .testTag(flipTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = if (isReel) {
                            "Switch to Pro Mode"
                        } else {
                            "Switch to Reel Mode"
                        },
                        tint = Color.White,
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(flipRotation)
                    )
                }
            }

            ModeOptionPill(
                title = "Pro Mode",
                ratioBadge = "16:9",
                selected = !isReel,
                accentColor = StudioBlue,
                modifier = Modifier
                    .weight(1f)
                    .testTag(proTestTag),
                icon = {
                    ProModeIcon(isSelected = !isReel, iconSize = 22.dp)
                },
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectMode(VideoEditorMode.YOUTUBE_LONG)
                }
            )
        }
    }
}

@Composable
private fun ModeOptionPill(
    title: String,
    ratioBadge: String,
    selected: Boolean,
    accentColor: Color,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (selected) {
            accentColor.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        label = "mode_pill_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor else Color.Transparent,
        label = "mode_pill_border"
    )

    Surface(
        shape = RoundedCornerShape(13.dp),
        color = containerColor,
        border = BorderStroke(width = if (selected) 1.3.dp else 0.dp, color = borderColor),
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            icon()
            Spacer(Modifier.width(6.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = ratioBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) StudioGold else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
