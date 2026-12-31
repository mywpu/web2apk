package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.IconGlyph
import com.example.data.ProjectStatus
import com.example.ui.theme.AmberDraft
import com.example.ui.theme.EmeraldReady
import com.example.ui.theme.MatteBlack
import com.example.ui.theme.MutedGrayText
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftPillGray
import java.io.File
import java.io.FileOutputStream

val BrandColorPresets = listOf(
    "#0266A8", // Ocean Blue
    "#1B1B1B", // Matte Black
    "#0F766E", // Coastal Teal
    "#2563EB", // Royal Blue
    "#16A34A", // Forest Green
    "#EA580C", // Sunset Orange
    "#BE123C", // Berry Rose
    "#4F46E5"  // Cobalt Violet
)

fun parseHexColor(hex: String, fallback: Color = Color(0xFF0266A8)): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(hex.trim()))
    }.getOrDefault(fallback)
}

fun cardBackdropBrush(primaryHex: String): Brush {
    val base = parseHexColor(primaryHex, Color(0xFF0266A8))
    val darker = Color(
        red = (base.red * 0.34f).coerceIn(0f, 1f),
        green = (base.green * 0.38f).coerceIn(0f, 1f),
        blue = (base.blue * 0.52f).coerceIn(0f, 1f),
        alpha = 1f
    )
    val lighter = Color(
        red = (base.red + (1f - base.red) * 0.22f).coerceIn(0f, 1f),
        green = (base.green + (1f - base.green) * 0.22f).coerceIn(0f, 1f),
        blue = (base.blue + (1f - base.blue) * 0.26f).coerceIn(0f, 1f),
        alpha = 1f
    )
    return Brush.verticalGradient(colors = listOf(lighter, base, darker))
}

fun glyphVector(glyph: IconGlyph): ImageVector = when (glyph) {
    IconGlyph.GLOBE -> Icons.Rounded.Public
    IconGlyph.ROCKET -> Icons.Rounded.RocketLaunch
    IconGlyph.STORE -> Icons.Rounded.Storefront
    IconGlyph.BOLT -> Icons.Rounded.Bolt
    IconGlyph.CODE -> Icons.Rounded.Code
    IconGlyph.SPARK -> Icons.Rounded.AutoAwesome
    IconGlyph.LAYERS -> Icons.Rounded.Layers
    IconGlyph.MONOGRAM -> Icons.Rounded.Public
}

object ProjectIconStorage {
    fun iconFile(context: Context, projectKey: String): File {
        val dir = File(context.filesDir, "project_icons").apply { mkdirs() }
        val safeKey = projectKey.ifBlank { "draft_current" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(dir, "$safeKey.png")
    }

    fun savePickedIcon(context: Context, projectKey: String, uri: Uri): Boolean {
        return runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return false
            val original = input.use { BitmapFactory.decodeStream(it) } ?: return false
            val scaled = Bitmap.createScaledBitmap(original, 512, 512, true)
            val saved = saveBitmapIcon(context, projectKey, scaled)
            if (scaled != original) scaled.recycle()
            original.recycle()
            saved
        }.getOrDefault(false)
    }

    fun saveBitmapIcon(context: Context, projectKey: String, bitmap: Bitmap): Boolean {
        return runCatching {
            val target = iconFile(context, projectKey)
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            true
        }.getOrDefault(false)
    }

    fun siteIconsDir(context: Context, projectKey: String): File {
        val safeProj = projectKey.ifBlank { "draft_current" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(File(context.filesDir, "project_icons/sites"), safeProj).apply { mkdirs() }
    }

    fun siteIconFile(context: Context, projectKey: String, siteKey: String): File {
        val safeSite = siteKey.ifBlank { "site_0" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(siteIconsDir(context, projectKey), "$safeSite.png")
    }

    fun saveSiteBitmapIcon(context: Context, projectKey: String, siteKey: String, bitmap: Bitmap): Boolean {
        return runCatching {
            val target = siteIconFile(context, projectKey, siteKey)
            FileOutputStream(target).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
            true
        }.getOrDefault(false)
    }

    fun loadSiteIconPngBytes(context: Context, projectKey: String, siteKey: String): ByteArray? {
        val file = siteIconFile(context, projectKey, siteKey)
        return if (file.exists() && file.length() > 0L) {
            runCatching { file.readBytes() }.getOrNull()
        } else {
            null
        }
    }

    fun createBundleCollageIcon(
        context: Context,
        projectKey: String,
        siteKeys: List<String>,
        bgHex: String
    ): Boolean {
        val bitmaps = siteKeys.take(4).mapNotNull { key ->
            val f = siteIconFile(context, projectKey, key)
            if (f.exists() && f.length() > 0L) runCatching { BitmapFactory.decodeFile(f.absolutePath) }.getOrNull() else null
        }
        if (bitmaps.isEmpty()) return false
        return try {
            val size = 512
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            val bgColor = runCatching { android.graphics.Color.parseColor(bgHex.trim()) }
                .getOrDefault(android.graphics.Color.parseColor("#1B1B1B"))
            canvas.drawColor(bgColor)

            val pad = 42f
            val gap = 24f
            val tileSize = (size - pad * 2f - gap) / 2f
            val corner = 44f
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
            val tileBgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(40, 255, 255, 255)
            }

            for (i in 0 until 4) {
                val col = i % 2
                val row = i / 2
                val left = pad + col * (tileSize + gap)
                val top = pad + row * (tileSize + gap)
                val rect = android.graphics.RectF(left, top, left + tileSize, top + tileSize)
                if (i < bitmaps.size) {
                    val save = canvas.save()
                    val path = android.graphics.Path().apply {
                        addRoundRect(rect, corner, corner, android.graphics.Path.Direction.CW)
                    }
                    canvas.clipPath(path)
                    canvas.drawBitmap(bitmaps[i], null, rect, paint)
                    canvas.restoreToCount(save)
                } else {
                    canvas.drawRoundRect(rect, corner, corner, tileBgPaint)
                }
            }
            val saved = saveBitmapIcon(context, projectKey, out)
            out.recycle()
            saved
        } catch (_: Throwable) {
            false
        } finally {
            bitmaps.forEach { it.recycle() }
        }
    }

    fun migrateDraftIcon(context: Context, newProjectId: String) {
        if (newProjectId.isBlank()) return
        val draftFile = iconFile(context, "draft_current")
        val targetFile = iconFile(context, newProjectId)
        if (draftFile.exists() && draftFile.length() > 0L) {
            runCatching {
                draftFile.copyTo(targetFile, overwrite = true)
                draftFile.delete()
            }
        }
        val draftSiteDir = siteIconsDir(context, "draft_current")
        val targetSiteDir = siteIconsDir(context, newProjectId)
        draftSiteDir.listFiles()?.forEach { src ->
            if (src.isFile && src.length() > 0L) {
                runCatching {
                    src.copyTo(File(targetSiteDir, src.name), overwrite = true)
                    src.delete()
                }
            }
        }
    }

    fun clearDraftIcon(context: Context) {
        removeCustomIcon(context, "draft_current")
        siteIconsDir(context, "draft_current").listFiles()?.forEach { it.delete() }
    }

    fun removeCustomIcon(context: Context, projectKey: String) {
        val file = iconFile(context, projectKey)
        if (file.exists()) file.delete()
    }

    fun loadOrRenderSquareIconPng(
        context: Context,
        projectKey: String,
        appName: String,
        iconBgHex: String,
        sizePx: Int = 512
    ): ByteArray {
        val file = iconFile(context, projectKey)
        val baseBitmap = if (file.exists() && file.length() > 0L) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        } else {
            null
        }

        val square = if (baseBitmap != null) {
            if (baseBitmap.width == sizePx && baseBitmap.height == sizePx) {
                baseBitmap
            } else {
                Bitmap.createScaledBitmap(baseBitmap, sizePx, sizePx, true).also {
                    baseBitmap.recycle()
                }
            }
        } else {
            renderFallbackIconBitmap(appName, iconBgHex, sizePx)
        }

        val out = java.io.ByteArrayOutputStream()
        square.compress(Bitmap.CompressFormat.PNG, 95, out)
        square.recycle()
        return out.toByteArray()
    }

    fun createCircularIconPng(squarePngBytes: ByteArray, sizePx: Int = 512): ByteArray {
        val src = BitmapFactory.decodeByteArray(squarePngBytes, 0, squarePngBytes.size)
            ?: return squarePngBytes
        val scaled = if (src.width == sizePx && src.height == sizePx) src
        else Bitmap.createScaledBitmap(src, sizePx, sizePx, true).also { src.recycle() }

        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(output)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val radius = sizePx / 2f
        canvas.drawCircle(radius, radius, radius, paint)
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        scaled.recycle()

        val out = java.io.ByteArrayOutputStream()
        output.compress(Bitmap.CompressFormat.PNG, 95, out)
        output.recycle()
        return out.toByteArray()
    }

    private fun renderFallbackIconBitmap(appName: String, bgHex: String, sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        val bgColor = runCatching { android.graphics.Color.parseColor(bgHex.trim()) }
            .getOrDefault(android.graphics.Color.parseColor("#0266A8"))
        canvas.drawColor(bgColor)

        val initials = appName.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "WA" }

        val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textAlign = android.graphics.Paint.Align.CENTER
            textSize = sizePx * 0.40f
            isFakeBoldText = true
        }
        val fm = textPaint.fontMetrics
        val baseline = (sizePx / 2f) - ((fm.ascent + fm.descent) / 2f)
        canvas.drawText(initials, sizePx / 2f, baseline, textPaint)
        return bmp
    }
}

@Composable
fun AppIconBadge(
    appName: String,
    iconBgHex: String,
    iconGlyphWire: String,
    projectKey: String,
    iconVersion: Int = 0,
    size: Dp = 46.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val bgColor = remember(iconBgHex) { parseHexColor(iconBgHex) }
    val glyph = remember(iconGlyphWire) { IconGlyph.fromWire(iconGlyphWire) }
    val customBitmap = remember(projectKey, iconVersion) {
        val file = ProjectIconStorage.iconFile(context, projectKey)
        if (file.exists() && file.length() > 0L) {
            runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        if (customBitmap != null) {
            Image(
                bitmap = customBitmap,
                contentDescription = "$appName custom app icon",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else if (glyph == IconGlyph.MONOGRAM) {
            val initials = appName.trim()
                .split(Regex("\\s+"))
                .filter { it.isNotEmpty() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
                .ifEmpty { "WA" }
            Text(
                text = initials,
                color = Color.White,
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.36f).sp,
                maxLines = 1
            )
        } else {
            Icon(
                imageVector = glyphVector(glyph),
                contentDescription = "$appName icon",
                tint = Color.White,
                modifier = Modifier.size(size * 0.50f)
            )
        }
    }
}

@Composable
fun MetricBadgeChip(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(SoftPillGray),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MatteBlack,
                modifier = Modifier.size(17.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MutedGrayText,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ProjectStatusPill(
    statusWire: String,
    modifier: Modifier = Modifier
) {
    val status = ProjectStatus.fromWire(statusWire)
    val accent = if (status == ProjectStatus.READY) EmeraldReady else AmberDraft
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun GroupedSettingsCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = PureWhite,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
    showDivider: Boolean = true,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 13.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = PureWhite,
                    checkedTrackColor = MatteBlack
                ),
                modifier = Modifier.minimumInteractiveComponentSize()
            )
        }
        if (showDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HexColorSwatchRow(
    label: String,
    selectedHex: String,
    onSelectHex: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = selectedHex.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BrandColorPresets.forEach { hex ->
                val color = parseHexColor(hex)
                val isSelected = selectedHex.equals(hex, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MatteBlack else Color.Black.copy(alpha = 0.08f),
                            shape = CircleShape
                        )
                        .clickable { onSelectHex(hex) },
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected color $hex",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

fun formatFileSize(bytes: Long): String {
    return when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> String.format("%.1f KB", bytes / 1024.0)
        else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
    }
}
