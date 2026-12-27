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
import android.content.res.Configuration
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.sp
import cl.autoscan.app.R

class Look(val id: String, val name: String, val bg: Color, val panel: Color, val high: Color, val ink: Color, val soft: Color, val line: Color, val needle: Color, val onNeedle: Color, val ok: Color, val warn: Color, val bad: Color, val light: Boolean = false)

/** Azul de testigo encendido para lo que se toca o está activo. Verde, ámbar y rojo quedan reservados para avisar. */
private fun dark(id: String, name: String, bg: Long, panel: Long, high: Long, ink: Long, soft: Long, line: Long, needle: Long) =
    Look(id, name, Color(bg), Color(panel), Color(high), Color(ink), Color(soft), Color(line), Color(needle), Color(bg), Color(0xFF6FD3A0), Color(0xFFF2BE4A), Color(0xFFFF7A6E))

val LOOKS = listOf(
    dark("grafito", "Grafito", 0xFF11161B, 0xFF1A2128, 0xFF2A3540, 0xFFF3F6F8, 0xFFA2AFBA, 0xFF2D3842, 0xFF74B4FF),
    Look("dia", "Día", Color(0xFFECF0F3), Color.White, Color(0xFFDAE2E9), Color(0xFF101820), Color(0xFF4A5763), Color(0xFFC8D1D9), Color(0xFF0A5AAB), Color.White, Color(0xFF136B45), Color(0xFF7D5300), Color(0xFFB3261E), true),
    dark("noche", "Noche", 0xFF000000, 0xFF101418, 0xFF212931, 0xFFE6EAED, 0xFF98A3AD, 0xFF29313A, 0xFF62A6F6),
    dark("petroleo", "Petróleo", 0xFF0B1C22, 0xFF122A32, 0xFF1E414C, 0xFFEAF2F3, 0xFFA1B8BF, 0xFF26454F, 0xFF7FCBE8),
)
val LocalLook = staticCompositionLocalOf { LOOKS[0] }

@OptIn(ExperimentalTextApi::class)
private fun saira(w: Int, width: Float, real: Int = w) = Font(R.font.saira, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(real), FontVariation.width(width)))
/** Texto: ancho normal. Cifras: condensada, para que un número grande quepa sin achicarse. */
private fun family(width: Float, bold: Boolean) = if (bold) FontFamily(saira(400, width, 400), saira(500, width, 420), saira(600, width, 450)) else FontFamily(saira(400, width), saira(500, width), saira(600, width))
var Body = family(95f, false); private set
var Digits = family(72f, false); private set
private var boldNow = false
/** Con la negrita del sistema, Android 16 y posteriores suman 300 al grosor pedido, y Compose sumaba lo suyo: quedaba en 900. Aquí parte más fino y queda cerca de 700. */
private fun useBold(b: Boolean) { if (b != boldNow) { boldNow = b; Body = family(95f, b); Digits = family(72f, b) } }
fun digits(size: Int, w: Int = 500) = TextStyle(fontFamily = Digits, fontWeight = FontWeight(w), fontSize = size.sp, lineHeight = (size * 1.05).sp, fontFeatureSettings = "tnum",
    platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None))

@Composable fun AutoTheme(id: String, content: @Composable () -> Unit) {
    val k = LOOKS.firstOrNull { it.id == id } ?: LOOKS[0]
    val ctx = LocalContext.current; val conf = LocalConfiguration.current
    val bold = android.os.Build.VERSION.SDK_INT >= 36 && conf.fontWeightAdjustment in 1..1000
    useBold(bold)
    val system = LocalFontFamilyResolver.current
    val resolver = remember(bold, ctx, system) { if (!bold) system else createFontFamilyResolver(ctx.createConfigurationContext(Configuration(conf).apply { fontWeightAdjustment = 0 })) }
    val cs = (if (k.light) lightColorScheme() else darkColorScheme()).copy(primary = k.needle, onPrimary = k.onNeedle, background = k.bg, onBackground = k.ink, surface = k.bg, onSurface = k.ink, surfaceVariant = k.panel, onSurfaceVariant = k.soft,
        surfaceContainer = k.panel, surfaceContainerHigh = k.panel, surfaceContainerHighest = k.high, surfaceContainerLow = k.panel, secondaryContainer = k.high, onSecondaryContainer = k.ink, outline = k.line, outlineVariant = k.line, error = k.bad, onError = k.bg)
    fun t(s: Int, w: Int, lh: Int) = TextStyle(fontFamily = Body, fontWeight = FontWeight(w), fontSize = s.sp, lineHeight = lh.sp)
    val ty = Typography(headlineLarge = t(28, 600, 33), headlineMedium = t(24, 600, 29), headlineSmall = t(19, 600, 24), titleLarge = t(17, 600, 22), titleMedium = t(16, 600, 21), titleSmall = t(14, 600, 19),
        bodyLarge = t(16, 400, 23), bodyMedium = t(14, 400, 19), bodySmall = t(13, 400, 18), labelLarge = t(15, 600, 20), labelMedium = t(13, 500, 17), labelSmall = t(12, 500, 15))
    CompositionLocalProvider(LocalLook provides k, LocalFontFamilyResolver provides resolver) { MaterialTheme(cs, typography = ty) { Surface(color = k.bg, contentColor = k.ink, content = content) } }
}

/** Dos radios: lo que contiene y lo que se toca. */
val Round = androidx.compose.foundation.shape.RoundedCornerShape(18.dp)
val Touch = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)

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
    val next = ic("M9,6 L15,12 L9,18")
    val check = ic("M5,12.5 L10,17.5 L19,7")
    val warn = ic("M12,4 L21,19.5 H3 Z M12,10 V14 M12,16.8 V16.9")
    val book = ic("M5,4 H17 V20 H7 A2,2 0 0 1 5,18 Z M5,18 A2,2 0 0 1 7,16 H17 M9,8 H13")
    val down = ic("M6,9 L12,15 L18,9")
    val info = ic("M12,21 A9,9 0 1 1 12.01,21 M12,11 V16 M12,7.6 V7.7")
}
