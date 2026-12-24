package io.katastack.portal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.katastack.portal.ui.theme.PortalTheme

val PORTAL_ICON_IDS = listOf(
    "terminal",
    "activity",
    "chart",
    "calendar",
    "mail",
    "monitor",
    "globe",
    "server",
    "cpu",
    "database",
    "code",
    "folder",
    "wrench",
)

private data class IconTilePalette(
    val lightStart: Color,
    val lightEnd: Color,
    val darkStart: Color,
    val darkEnd: Color,
)

private fun tilePaletteFor(iconId: String): IconTilePalette = when (iconId.lowercase()) {
    "terminal" -> IconTilePalette(
        lightStart = Color(0xFF334155),
        lightEnd = Color(0xFF1E293B),
        darkStart = Color(0xFF3B4B61),
        darkEnd = Color(0xFF253244),
    )
    "activity" -> IconTilePalette(
        lightStart = Color(0xFF10B981),
        lightEnd = Color(0xFF059669),
        darkStart = Color(0xFF0E9F6E),
        darkEnd = Color(0xFF047857),
    )
    "chart" -> IconTilePalette(
        lightStart = Color(0xFF3B82F6),
        lightEnd = Color(0xFF2563EB),
        darkStart = Color(0xFF3573DC),
        darkEnd = Color(0xFF1D4ED8),
    )
    "calendar" -> IconTilePalette(
        lightStart = Color(0xFF6366F1),
        lightEnd = Color(0xFF4F46E5),
        darkStart = Color(0xFF5659D6),
        darkEnd = Color(0xFF4338CA),
    )
    "mail" -> IconTilePalette(
        lightStart = Color(0xFF0EA5E9),
        lightEnd = Color(0xFF0284C7),
        darkStart = Color(0xFF0D92CE),
        darkEnd = Color(0xFF0369A1),
    )
    "monitor" -> IconTilePalette(
        lightStart = Color(0xFF8B5CF6),
        lightEnd = Color(0xFF7C3AED),
        darkStart = Color(0xFF7B50DF),
        darkEnd = Color(0xFF6D28D9),
    )
    "globe" -> IconTilePalette(
        lightStart = Color(0xFF06B6D4),
        lightEnd = Color(0xFF0891B2),
        darkStart = Color(0xFF089DB8),
        darkEnd = Color(0xFF0E7490),
    )
    "server" -> IconTilePalette(
        lightStart = Color(0xFF47698A),
        lightEnd = Color(0xFF334F6B),
        darkStart = Color(0xFF436485),
        darkEnd = Color(0xFF2C455E),
    )
    "cpu" -> IconTilePalette(
        lightStart = Color(0xFFF59E0B),
        lightEnd = Color(0xFFD97706),
        darkStart = Color(0xFFD98B0A),
        darkEnd = Color(0xFFB45309),
    )
    "database" -> IconTilePalette(
        lightStart = Color(0xFF64748B),
        lightEnd = Color(0xFF475569),
        darkStart = Color(0xFF5B6B82),
        darkEnd = Color(0xFF3F4D63),
    )
    "code" -> IconTilePalette(
        lightStart = Color(0xFF14B8A6),
        lightEnd = Color(0xFF0D9488),
        darkStart = Color(0xFF119F90),
        darkEnd = Color(0xFF0F766E),
    )
    "folder" -> IconTilePalette(
        lightStart = Color(0xFFEA8A3C),
        lightEnd = Color(0xFFC86A21),
        darkStart = Color(0xFFD17A34),
        darkEnd = Color(0xFFA85719),
    )
    "wrench" -> IconTilePalette(
        lightStart = Color(0xFF71717A),
        lightEnd = Color(0xFF52525B),
        darkStart = Color(0xFF65656E),
        darkEnd = Color(0xFF46464F),
    )
    else -> IconTilePalette(
        lightStart = Color(0xFF3B82F6),
        lightEnd = Color(0xFF2563EB),
        darkStart = Color(0xFF3573DC),
        darkEnd = Color(0xFF1D4ED8),
    )
}

@Composable
fun ServiceIconTile(
    iconId: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 10.dp,
    contentDescription: String? = null,
) {
    val isDark = PortalTheme.colors.isDark
    val palette = tilePaletteFor(iconId)
    val start = if (isDark) palette.darkStart else palette.lightStart
    val end = if (isDark) palette.darkEnd else palette.lightEnd
    val iconSize = size * 0.52f

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(Brush.linearGradient(colors = listOf(start, end))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = portalIconVector(iconId),
            contentDescription = contentDescription,
            tint = Color.White.copy(alpha = 0.96f),
            modifier = Modifier.size(iconSize),
        )
    }
}

fun portalIconVector(iconId: String): ImageVector = when (iconId.lowercase()) {
    "terminal" -> TerminalIcon
    "activity" -> ActivityIcon
    "chart" -> ChartIcon
    "calendar" -> CalendarIcon
    "mail" -> MailIcon
    "monitor" -> MonitorIcon
    "globe" -> GlobeIcon
    "server" -> ServerIcon
    "cpu" -> CpuIcon
    "database" -> DatabaseIcon
    "code" -> CodeIcon
    "folder" -> FolderIcon
    "wrench" -> WrenchIcon
    else -> GlobeIcon
}

private fun buildStrokeIcon(
    name: String,
    block: PathBuilder.() -> Unit,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(
        fill = null,
        stroke = SolidColor(Color.White),
        strokeLineWidth = 1.9f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = block,
    )
}.build()

private fun PathBuilder.roundedRect(x: Float, y: Float, w: Float, h: Float, r: Float) {
    moveTo(x + r, y)
    lineTo(x + w - r, y)
    quadTo(x + w, y, x + w, y + r)
    lineTo(x + w, y + h - r)
    quadTo(x + w, y + h, x + w - r, y + h)
    lineTo(x + r, y + h)
    quadTo(x, y + h, x, y + h - r)
    lineTo(x, y + r)
    quadTo(x, y, x + r, y)
    close()
}

private val TerminalIcon: ImageVector by lazy {
    buildStrokeIcon("portal_terminal") {
        moveTo(4f, 17f)
        lineTo(10f, 11f)
        lineTo(4f, 5f)
        moveTo(12f, 19f)
        lineTo(20f, 19f)
    }
}

private val ActivityIcon: ImageVector by lazy {
    buildStrokeIcon("portal_activity") {
        moveTo(22f, 12f)
        lineTo(18f, 12f)
        lineTo(15f, 21f)
        lineTo(9f, 3f)
        lineTo(6f, 12f)
        lineTo(2f, 12f)
    }
}

private val ChartIcon: ImageVector by lazy {
    buildStrokeIcon("portal_chart") {
        moveTo(18f, 20f)
        lineTo(18f, 10f)
        moveTo(12f, 20f)
        lineTo(12f, 4f)
        moveTo(6f, 20f)
        lineTo(6f, 14f)
        moveTo(2f, 20f)
        lineTo(22f, 20f)
    }
}

private val CalendarIcon: ImageVector by lazy {
    buildStrokeIcon("portal_calendar") {
        roundedRect(3f, 4f, 18f, 18f, 2f)
        moveTo(16f, 2f)
        lineTo(16f, 6f)
        moveTo(8f, 2f)
        lineTo(8f, 6f)
        moveTo(3f, 10f)
        lineTo(21f, 10f)
    }
}

private val MailIcon: ImageVector by lazy {
    buildStrokeIcon("portal_mail") {
        roundedRect(2f, 4f, 20f, 16f, 2f)
        moveTo(22f, 7f)
        lineTo(12f, 13.5f)
        lineTo(2f, 7f)
    }
}

private val MonitorIcon: ImageVector by lazy {
    buildStrokeIcon("portal_monitor") {
        roundedRect(2f, 3f, 20f, 14f, 2f)
        moveTo(8f, 21f)
        lineTo(16f, 21f)
        moveTo(12f, 17f)
        lineTo(12f, 21f)
    }
}

private val GlobeIcon: ImageVector by lazy {
    buildStrokeIcon("portal_globe") {
        // Outer circle (cx=12, cy=12, r=10)
        moveTo(22f, 12f)
        arcTo(10f, 10f, 0f, true, true, 2f, 12f)
        arcTo(10f, 10f, 0f, true, true, 22f, 12f)
        // Equator
        moveTo(2f, 12f)
        lineTo(22f, 12f)
        // Meridian ellipse
        moveTo(12f, 2f)
        curveTo(15f, 5.2f, 16f, 8.5f, 16f, 12f)
        curveTo(16f, 15.5f, 15f, 18.8f, 12f, 22f)
        curveTo(9f, 18.8f, 8f, 15.5f, 8f, 12f)
        curveTo(8f, 8.5f, 9f, 5.2f, 12f, 2f)
    }
}

private val ServerIcon: ImageVector by lazy {
    buildStrokeIcon("portal_server") {
        roundedRect(2f, 3f, 20f, 8f, 2f)
        roundedRect(2f, 13f, 20f, 8f, 2f)
        moveTo(6f, 7f)
        lineTo(6.1f, 7f)
        moveTo(6f, 17f)
        lineTo(6.1f, 17f)
    }
}

private val CpuIcon: ImageVector by lazy {
    buildStrokeIcon("portal_cpu") {
        roundedRect(4f, 4f, 16f, 16f, 2f)
        roundedRect(9f, 9f, 6f, 6f, 1f)
        moveTo(9f, 1f); lineTo(9f, 4f)
        moveTo(15f, 1f); lineTo(15f, 4f)
        moveTo(9f, 20f); lineTo(9f, 23f)
        moveTo(15f, 20f); lineTo(15f, 23f)
        moveTo(20f, 9f); lineTo(23f, 9f)
        moveTo(20f, 15f); lineTo(23f, 15f)
        moveTo(1f, 9f); lineTo(4f, 9f)
        moveTo(1f, 15f); lineTo(4f, 15f)
    }
}

private val DatabaseIcon: ImageVector by lazy {
    buildStrokeIcon("portal_database") {
        // Top ellipse (cx=12, cy=5, rx=9, ry=3)
        moveTo(21f, 5f)
        arcTo(9f, 3f, 0f, true, true, 3f, 5f)
        arcTo(9f, 3f, 0f, true, true, 21f, 5f)
        // Side walls + bottom arc
        moveTo(3f, 5f)
        lineTo(3f, 19f)
        arcTo(9f, 3f, 0f, false, false, 21f, 19f)
        lineTo(21f, 5f)
        // Middle ring
        moveTo(3f, 12f)
        arcTo(9f, 3f, 0f, false, false, 21f, 12f)
    }
}

private val CodeIcon: ImageVector by lazy {
    buildStrokeIcon("portal_code") {
        moveTo(16f, 18f)
        lineTo(22f, 12f)
        lineTo(16f, 6f)
        moveTo(8f, 6f)
        lineTo(2f, 12f)
        lineTo(8f, 18f)
    }
}

private val FolderIcon: ImageVector by lazy {
    buildStrokeIcon("portal_folder") {
        moveTo(22f, 19f)
        quadTo(22f, 21f, 20f, 21f)
        lineTo(4f, 21f)
        quadTo(2f, 21f, 2f, 19f)
        lineTo(2f, 5f)
        quadTo(2f, 3f, 4f, 3f)
        lineTo(9f, 3f)
        lineTo(11f, 6f)
        lineTo(20f, 6f)
        quadTo(22f, 6f, 22f, 8f)
        close()
    }
}

private val WrenchIcon: ImageVector by lazy {
    buildStrokeIcon("portal_wrench") {
        moveTo(14.7f, 6.3f)
        arcTo(1f, 1f, 0f, false, false, 14.7f, 7.7f)
        lineTo(16.3f, 9.3f)
        arcTo(1f, 1f, 0f, false, false, 17.7f, 9.3f)
        lineTo(21.47f, 5.53f)
        arcTo(6f, 6f, 0f, false, true, 13.53f, 13.47f)
        lineTo(6.62f, 20.38f)
        arcTo(2.12f, 2.12f, 0f, false, true, 3.62f, 17.38f)
        lineTo(10.53f, 10.47f)
        arcTo(6f, 6f, 0f, false, true, 18.47f, 2.53f)
        lineTo(14.7f, 6.3f)
        close()
    }
}
