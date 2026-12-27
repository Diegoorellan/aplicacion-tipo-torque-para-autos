package cl.autoscan.app.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.autoscan.app.R

class Look(val id: String, val name: String, val bg: Color, val panel: Color, val high: Color, val ink: Color, val soft: Color, val line: Color, val needle: Color, val onNeedle: Color, val ok: Color, val warn: Color, val bad: Color, val light: Boolean = false)

private fun dark(id: String, name: String, bg: Long, panel: Long, high: Long, ink: Long, soft: Long, line: Long, needle: Long) =
    Look(id, name, Color(bg), Color(panel), Color(high), Color(ink), Color(soft), Color(line), Color(needle), Color(bg), Color(0xFF86D3AE), Color(0xFFF2C75C), Color(0xFFFF7A6B))

val LOOKS = listOf(
    dark("petroleo", "Petróleo", 0xFF0E1F26, 0xFF162D36, 0xFF21404B, 0xFFF3EAD7, 0xFFA3B7BC, 0xFF35535E, 0xFFFF9A3D),
    dark("carmin", "Carmín", 0xFF220E16, 0xFF331622, 0xFF4B2232, 0xFFFBEBE6, 0xFFCDA5AA, 0xFF653545, 0xFFFF5C5C),
    dark("glaciar", "Glaciar", 0xFF101A3A, 0xFF19264F, 0xFF26376B, 0xFFEFF5FF, 0xFFA9B8DE, 0xFF3A4D87, 0xFF6FE0F2),
    dark("oro", "Oro", 0xFF000000, 0xFF17140D, 0xFF2A2416, 0xFFF7EFDC, 0xFFB9AC8E, 0xFF483E27, 0xFFE3C27A),
    Look("dia", "Día", Color(0xFFDDE6E8), Color(0xFFF4F8F8), Color(0xFFCBD9DC), Color(0xFF10262E), Color(0xFF48616A), Color(0xFFABBFC4), Color(0xFFC2410C), Color.White, Color(0xFF17704A), Color(0xFF805600), Color(0xFFB3261E), true),
)
val LocalLook = staticCompositionLocalOf { LOOKS[0] }

@OptIn(ExperimentalTextApi::class)
private fun saira(w: Int, width: Float) = Font(R.font.saira, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w), FontVariation.width(width)))
/** Texto: ancho normal. Cifras: condensada, para que un número grande quepa sin achicarse. */
val Body = FontFamily(saira(400, 95f), saira(500, 95f), saira(600, 95f))
val Digits = FontFamily(saira(400, 72f), saira(500, 72f), saira(600, 72f))
fun digits(size: Int, w: Int = 500) = TextStyle(fontFamily = Digits, fontWeight = FontWeight(w), fontSize = size.sp, lineHeight = (size * 1.05).sp, fontFeatureSettings = "tnum",
    platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

@Composable fun AutoTheme(id: String, content: @Composable () -> Unit) {
    val k = LOOKS.firstOrNull { it.id == id } ?: LOOKS[0]
    val cs = (if (k.light) lightColorScheme() else darkColorScheme()).copy(primary = k.needle, onPrimary = k.onNeedle, background = k.bg, onBackground = k.ink, surface = k.bg, onSurface = k.ink, surfaceVariant = k.panel, onSurfaceVariant = k.soft,
        surfaceContainer = k.panel, surfaceContainerHigh = k.panel, surfaceContainerHighest = k.high, surfaceContainerLow = k.panel, secondaryContainer = k.high, onSecondaryContainer = k.ink, outline = k.line, outlineVariant = k.line, error = k.bad, onError = k.bg)
    fun t(s: Int, w: Int, lh: Int) = TextStyle(fontFamily = Body, fontWeight = FontWeight(w), fontSize = s.sp, lineHeight = lh.sp)
    val ty = Typography(headlineLarge = t(30, 600, 34), headlineMedium = t(25, 600, 30), headlineSmall = t(21, 600, 26), titleLarge = t(20, 600, 25), titleMedium = t(17, 600, 22), titleSmall = t(15, 600, 20),
        bodyLarge = t(16, 400, 23), bodyMedium = t(15, 400, 21), bodySmall = t(13, 400, 18), labelLarge = t(15, 600, 20), labelMedium = t(13, 500, 17), labelSmall = t(12, 500, 15))
    CompositionLocalProvider(LocalLook provides k) { MaterialTheme(cs, typography = ty) { Surface(color = k.bg, contentColor = k.ink, content = content) } }
}

object Ic {
    private fun ic(vararg d: String) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        d.forEach { addPath(addPathNodes(it), stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) } }.build()
    val gauge = ic("M5.6,18.4 A9,9 0 1 1 18.4,18.4", "M12,13 L16,8")
    val engine = ic("M4,10 V16 M4,13 H7 M7,9 H10 L12,7 H15 V9 H18 L20,11 V17 H16 L14,19 H9 L7,17 Z M10,4 H15 M12.5,4 V7")
    val car = ic("M4,17 V12 L6,6.5 H18 L20,12 V17 Z M4,12 H20 M7,14.8 H8.5 M15.5,14.8 H17 M6,17 V19 M18,17 V19")
    val route = ic("M6,19 H15 A3.5,3.5 0 0 0 15,12 H9 A3.5,3.5 0 0 1 9,5 H18", "M18,5 L15.5,3 M18,5 L15.5,7")
    val more = ic("M4,7 H20 M4,12 H20 M4,17 H14")
    val back = ic("M15,5 L8,12 L15,19")
    val share = ic("M12,15 V4 M8,8 L12,4 L16,8 M5,13 V20 H19 V13")
    val trash = ic("M5,7 H19 M9,7 V4 H15 V7 M7,7 L8,20 H16 L17,7")
    val plus = ic("M12,5 V19 M5,12 H19")
    val edit = ic("M5,19 L6,15 L16,5 L19,8 L9,18 Z")
    val hud = ic("M3,16 L6,6 H18 L21,16 Z M9,20 H15")
    val link = ic("M7,7 L17,17 L12,21 V3 L17,7 L7,17")
    val wifi = ic("M3,10 A13,13 0 0 1 21,10 M6.5,13.5 A8,8 0 0 1 17.5,13.5 M10,17 A3,3 0 0 1 14,17")
    val play = ic("M8,5 L19,12 L8,19 Z")
    val timer = ic("M12,21 A7.5,7.5 0 1 1 12.01,21 M12,9 V13.5 M9.5,3 H14.5")
    val term = ic("M4,6 L9,12 L4,18 M12,18 H20")
    val search = ic("M10.5,17 A6.5,6.5 0 1 1 10.51,17 M15.3,15.3 L20,20")
    val bell = ic("M6,16 V11 A6,6 0 0 1 18,11 V16 L20,18 H4 Z M10.5,21 H13.5")
    val paint = ic("M12,3 C7,9 5.5,11.5 5.5,14.5 A6.5,6.5 0 0 0 18.5,14.5 C18.5,11.5 17,9 12,3 Z")
    val down = ic("M6,9 L12,15 L18,9")
    val info = ic("M12,21 A9,9 0 1 1 12.01,21 M12,11 V16 M12,7.6 V7.7")
}
