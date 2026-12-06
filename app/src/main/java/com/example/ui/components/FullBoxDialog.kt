package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LossRed

/**
 * Full-box, spacious themed modal dialog that matches the active Light / Dark / AMOLED + Accent + Font theme.
 * Designed to be clean, easy to use, and crash-safe with a pinned header, scrollable form body, and action footer.
 */
@Composable
fun FullBoxThemedDialog(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    confirmLabel: String = "Save",
    onConfirm: (() -> Unit)? = null,
    confirmTestTag: String? = null,
    deleteLabel: String? = null,
    onDelete: (() -> Unit)? = null,
    dismissLabel: String = "Cancel",
    compactHeight: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .then(
                    if (compactHeight) Modifier.wrapContentHeight().heightIn(max = 560.dp)
                    else Modifier.fillMaxHeight(0.88f)
                )
                .widthIn(max = 620.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = if (compactHeight) Modifier.fillMaxWidth() else Modifier.fillMaxSize()) {
                // Header bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close dialog",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Scrollable body
                Column(
                    modifier = Modifier
                        .then(if (compactHeight) Modifier.weight(1f, fill = false) else Modifier.weight(1f))
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Pinned bottom action bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (deleteLabel != null && onDelete != null) {
                        OutlinedButton(
                            onClick = onDelete,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = LossRed),
                            border = BorderStroke(1.dp, LossRed.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(deleteLabel, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text(dismissLabel, fontWeight = FontWeight.SemiBold)
                    }
                    if (onConfirm != null) {
                        Button(
                            onClick = onConfirm,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .then(if (confirmTestTag != null) Modifier.testTag(confirmTestTag) else Modifier)
                        ) {
                            Text(confirmLabel, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean, easy-to-scan Material 3 Tab Strip used across screens and forms.
 */
@Composable
fun CleanTabStrip(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    scrollable: Boolean = true,
    modifier: Modifier = Modifier
) {
    if (tabs.isEmpty()) return
    val safeIndex = selectedIndex.coerceIn(0, tabs.lastIndex)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        if (scrollable) {
            ScrollableTabRow(
                selectedTabIndex = safeIndex,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = 6.dp,
                indicator = {},
                divider = {}
            ) {
                tabs.forEachIndexed { idx, label ->
                    val isSelected = idx == safeIndex
                    Tab(
                        selected = isSelected,
                        onClick = { onSelect(idx) },
                        modifier = Modifier
                            .padding(vertical = 5.dp, horizontal = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent),
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            TabRow(
                selectedTabIndex = safeIndex,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                indicator = {},
                divider = {}
            ) {
                tabs.forEachIndexed { idx, label ->
                    val isSelected = idx == safeIndex
                    Tab(
                        selected = isSelected,
                        onClick = { onSelect(idx) },
                        modifier = Modifier
                            .padding(vertical = 5.dp, horizontal = 3.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent),
                        text = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Minimalist creator attribution footer pinned ONLY at the bottom of the Left Navigation Drawer.
 * Uses crisp brand logo buttons (GitHub, Instagram, Facebook) instead of raw URL text.
 */
@Composable
fun CreatorAttributionFooter(modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    fun openUrlSafe(url: String) {
        runCatching { uriHandler.openUri(url) }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = null,
                    tint = LossRed,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "App build by @ManishKRay with love.",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MinimalSocialLogoButton(
                    contentDescription = "Open GitHub profile",
                    testTag = "social_github_btn",
                    containerColor = MaterialTheme.colorScheme.surface,
                    onClick = { openUrlSafe("https://github.com/ManishKRay") }
                ) { tint ->
                    // Minimalist GitHub Octocat silhouette emblem
                    androidx.compose.foundation.Canvas(modifier = Modifier.size(20.dp)) {
                        val w = size.width
                        val h = size.height
                        drawCircle(color = tint, radius = w * 0.44f, center = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.5f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.1f))
                        // Ears
                        val earL = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.28f, h * 0.38f)
                            lineTo(w * 0.24f, h * 0.20f)
                            lineTo(w * 0.42f, h * 0.30f)
                            close()
                        }
                        val earR = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.72f, h * 0.38f)
                            lineTo(w * 0.76f, h * 0.20f)
                            lineTo(w * 0.58f, h * 0.30f)
                            close()
                        }
                        drawPath(earL, tint)
                        drawPath(earR, tint)
                        // Head / body dot
                        drawCircle(color = tint, radius = w * 0.22f, center = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.54f))
                        drawRoundRect(
                            color = tint,
                            topLeft = androidx.compose.ui.geometry.Offset(w * 0.36f, h * 0.70f),
                            size = androidx.compose.ui.geometry.Size(w * 0.28f, h * 0.22f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                        )
                    }
                }

                MinimalSocialLogoButton(
                    contentDescription = "Open Instagram profile",
                    testTag = "social_instagram_btn",
                    containerColor = MaterialTheme.colorScheme.surface,
                    onClick = { openUrlSafe("https://instagram.com/imanishkray") }
                ) { tint ->
                    // Minimalist Instagram rounded-square camera icon
                    androidx.compose.foundation.Canvas(modifier = Modifier.size(20.dp)) {
                        val w = size.width
                        val h = size.height
                        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.10f)
                        drawRoundRect(
                            color = tint,
                            topLeft = androidx.compose.ui.geometry.Offset(w * 0.12f, h * 0.12f),
                            size = androidx.compose.ui.geometry.Size(w * 0.76f, h * 0.76f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.22f, w * 0.22f),
                            style = stroke
                        )
                        drawCircle(
                            color = tint,
                            radius = w * 0.19f,
                            center = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.5f),
                            style = stroke
                        )
                        drawCircle(
                            color = tint,
                            radius = w * 0.055f,
                            center = androidx.compose.ui.geometry.Offset(w * 0.72f, h * 0.28f)
                        )
                    }
                }

                MinimalSocialLogoButton(
                    contentDescription = "Open Facebook profile",
                    testTag = "social_facebook_btn",
                    containerColor = MaterialTheme.colorScheme.surface,
                    onClick = { openUrlSafe("https://facebook.com/imanishkray") }
                ) { tint ->
                    // Minimalist Facebook circle + 'f' glyph
                    androidx.compose.foundation.Canvas(modifier = Modifier.size(20.dp)) {
                        val w = size.width
                        val h = size.height
                        drawCircle(
                            color = tint,
                            radius = w * 0.44f,
                            center = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.5f),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.095f)
                        )
                        val fPath = androidx.compose.ui.graphics.Path().apply {
                            moveTo(w * 0.52f, h * 0.88f)
                            lineTo(w * 0.52f, h * 0.54f)
                            lineTo(w * 0.65f, h * 0.54f)
                            lineTo(w * 0.67f, h * 0.43f)
                            lineTo(w * 0.52f, h * 0.43f)
                            lineTo(w * 0.52f, h * 0.35f)
                            quadraticTo(w * 0.52f, h * 0.28f, w * 0.60f, h * 0.28f)
                            lineTo(w * 0.67f, h * 0.28f)
                            lineTo(w * 0.67f, h * 0.18f)
                            lineTo(w * 0.56f, h * 0.18f)
                            quadraticTo(w * 0.41f, h * 0.18f, w * 0.41f, h * 0.34f)
                            lineTo(w * 0.41f, h * 0.43f)
                            lineTo(w * 0.32f, h * 0.43f)
                            lineTo(w * 0.32f, h * 0.54f)
                            lineTo(w * 0.41f, h * 0.54f)
                            lineTo(w * 0.41f, h * 0.88f)
                            close()
                        }
                        drawPath(fPath, tint)
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalSocialLogoButton(
    contentDescription: String,
    testTag: String,
    containerColor: Color,
    onClick: () -> Unit,
    iconContent: @Composable (Color) -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag),
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    androidx.compose.ui.Modifier.padding(0.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            // Invisible semantics holder via Tooltip/semantics
            androidx.compose.foundation.layout.Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                iconContent(MaterialTheme.colorScheme.primary)
            }
        }
    }
}
