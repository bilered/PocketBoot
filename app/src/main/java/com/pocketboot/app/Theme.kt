package com.pocketboot.app

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ime
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BuildCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.SdStorage
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Window
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.SheetState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class SurfaceMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED")
}

data class PocketPalette(
    val isDark: Boolean,
    val bgCanvas: Color,
    val surfaceCard: Color,
    val surfaceSubtle: Color,
    val surfaceInput: Color,
    val border: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentBg: Color,
    val onAccent: Color,
    val success: Color,
    val successBg: Color,
    val warning: Color,
    val warningBg: Color,
    val onWarning: Color,
    val danger: Color,
    val dangerBg: Color,
    val onDanger: Color,
    val infoBlue: Color,
    val infoBlueBg: Color,
    val violet: Color,
    val violetBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val switchOffTrack: Color,
    val switchOffThumb: Color,
    val switchOffBorder: Color
)

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

val JetBrainsMonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium)
)

val LocalPocketPalette = staticCompositionLocalOf {
    buildPocketPalette(SurfaceMode.DARK, useMonet = false, customAccent = Color(0xFFF59E0B), monetAccent = null)
}

val LocalReducedMotion = staticCompositionLocalOf { false }

object PocketColors {
    val bgCanvas: Color @Composable get() = LocalPocketPalette.current.bgCanvas
    val surfaceCard: Color @Composable get() = LocalPocketPalette.current.surfaceCard
    val surfaceSubtle: Color @Composable get() = LocalPocketPalette.current.surfaceSubtle
    val surfaceInput: Color @Composable get() = LocalPocketPalette.current.surfaceInput
    val border: Color @Composable get() = LocalPocketPalette.current.border
    val accent: Color @Composable get() = LocalPocketPalette.current.accent
    val accentSoft: Color @Composable get() = LocalPocketPalette.current.accentSoft
    val accentBg: Color @Composable get() = LocalPocketPalette.current.accentBg
    val onAccent: Color @Composable get() = LocalPocketPalette.current.onAccent
    val success: Color @Composable get() = LocalPocketPalette.current.success
    val successBg: Color @Composable get() = LocalPocketPalette.current.successBg
    val warning: Color @Composable get() = LocalPocketPalette.current.warning
    val warningBg: Color @Composable get() = LocalPocketPalette.current.warningBg
    val onWarning: Color @Composable get() = LocalPocketPalette.current.onWarning
    val danger: Color @Composable get() = LocalPocketPalette.current.danger
    val dangerBg: Color @Composable get() = LocalPocketPalette.current.dangerBg
    val onDanger: Color @Composable get() = LocalPocketPalette.current.onDanger
    val infoBlue: Color @Composable get() = LocalPocketPalette.current.infoBlue
    val infoBlueBg: Color @Composable get() = LocalPocketPalette.current.infoBlueBg
    val violet: Color @Composable get() = LocalPocketPalette.current.violet
    val violetBg: Color @Composable get() = LocalPocketPalette.current.violetBg
    val textPrimary: Color @Composable get() = LocalPocketPalette.current.textPrimary
    val textSecondary: Color @Composable get() = LocalPocketPalette.current.textSecondary
    val textMuted: Color @Composable get() = LocalPocketPalette.current.textMuted
    val onBrightSurface: Color = Color(0xFF09090B)

    val monoStyle: TextStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 15.5.sp,
        fontFeatureSettings = "tnum"
    )
    val monoLargeStyle: TextStyle = TextStyle(
        fontFamily = JetBrainsMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 24.sp,
        fontFeatureSettings = "tnum"
    )
}

private fun blend(c1: Color, c2: Color, ratio: Float): Color {
    val inv = 1f - ratio
    return Color(
        red = c1.red * inv + c2.red * ratio,
        green = c1.green * inv + c2.green * ratio,
        blue = c1.blue * inv + c2.blue * ratio,
        alpha = 1f
    )
}

private fun wcagContrastRatio(c1: Color, c2: Color): Float {
    val l1 = c1.luminance()
    val l2 = c2.luminance()
    val hi = maxOf(l1, l2)
    val lo = minOf(l1, l2)
    return (hi + 0.05f) / (lo + 0.05f)
}

private fun ensureWcagContrast(fg: Color, bg: Color, towards: Color, minRatio: Float = 4.6f): Color {
    if (wcagContrastRatio(fg, bg) >= minRatio) return fg
    var lo = 0f
    var hi = 1f
    var best = towards
    repeat(14) {
        val mid = (lo + hi) * 0.5f
        val cand = blend(fg, towards, mid)
        if (wcagContrastRatio(cand, bg) >= minRatio) {
            best = cand
            hi = mid
        } else {
            lo = mid
        }
    }
    return best
}

fun buildPocketPalette(
    surfaceMode: SurfaceMode,
    useMonet: Boolean,
    customAccent: Color,
    monetAccent: Color?
): PocketPalette {
    val baseAccent = if (useMonet && monetAccent != null) monetAccent else customAccent
    val isDark = surfaceMode != SurfaceMode.LIGHT

    val rawAccent = if (isDark) {
        if (baseAccent.luminance() < 0.22f) blend(baseAccent, Color.White, 0.28f) else baseAccent
    } else {
        if (baseAccent.luminance() > 0.56f) blend(baseAccent, Color.Black, 0.46f) else baseAccent
    }

    val darkInk = Color(0xFF09090B)
    val contrastWithDark = wcagContrastRatio(darkInk, rawAccent)
    val contrastWithWhite = wcagContrastRatio(Color.White, rawAccent)
    val onAccent = if (contrastWithDark >= contrastWithWhite) darkInk else Color.White
    val accent = if (maxOf(contrastWithDark, contrastWithWhite) >= 4.6f) {
        rawAccent
    } else {
        ensureWcagContrast(rawAccent, onAccent, if (onAccent == darkInk) Color.White else Color.Black, 4.6f)
    }

    val lightCard = Color(0xFFFFFFFF)
    val lightAccentBg = blend(accent, Color.White, 0.87f)
    val lightAccentSoft = ensureWcagContrast(
        ensureWcagContrast(blend(accent, Color.Black, 0.14f), lightCard, Color.Black, 4.6f),
        lightAccentBg,
        Color.Black,
        4.6f
    )

    val darkCard = Color(0xFF1A1A1E)
    val darkAccentBg = blend(accent, Color(0xFF111113), 0.86f)
    val baseDarkSoft = if (accent.luminance() > 0.55f) blend(accent, Color.White, 0.12f) else blend(accent, Color.White, 0.32f)
    val darkAccentSoft = ensureWcagContrast(
        ensureWcagContrast(baseDarkSoft, darkCard, Color.White, 4.6f),
        darkAccentBg,
        Color.White,
        4.6f
    )

    val amoledCard = Color(0xFF0E0E11)
    val amoledAccentBg = blend(accent, Color(0xFF000000), 0.86f)
    val amoledAccentSoft = ensureWcagContrast(
        ensureWcagContrast(baseDarkSoft, amoledCard, Color.White, 4.6f),
        amoledAccentBg,
        Color.White,
        4.6f
    )

    return when (surfaceMode) {
        SurfaceMode.LIGHT -> PocketPalette(
            isDark = false,
            bgCanvas = Color(0xFFF4F4F5),
            surfaceCard = lightCard,
            surfaceSubtle = Color(0xFFECECEF),
            surfaceInput = Color(0xFFF7F7F8),
            border = Color(0xFFE4E4E7),
            accent = accent,
            accentSoft = lightAccentSoft,
            accentBg = lightAccentBg,
            onAccent = onAccent,
            success = Color(0xFF047857),
            successBg = Color(0xFFE7F7EE),
            warning = Color(0xFF9A4D00),
            warningBg = Color(0xFFFEF4E2),
            onWarning = Color.White,
            danger = Color(0xFFB91C1C),
            dangerBg = Color(0xFFFDECEC),
            onDanger = Color.White,
            infoBlue = Color(0xFF0369A1),
            infoBlueBg = Color(0xFFE3F1FC),
            violet = Color(0xFF6D28D9),
            violetBg = Color(0xFFEEEAFE),
            textPrimary = Color(0xFF18181B),
            textSecondary = Color(0xFF52525B),
            textMuted = Color(0xFF63636C),
            switchOffTrack = Color(0xFFD4D4D8),
            switchOffThumb = Color(0xFFFFFFFF),
            switchOffBorder = Color(0xFFA1A1AA)
        )

        SurfaceMode.DARK -> PocketPalette(
            isDark = true,
            bgCanvas = Color(0xFF111113),
            surfaceCard = Color(0xFF1A1A1E),
            surfaceSubtle = Color(0xFF222227),
            surfaceInput = Color(0xFF151518),
            border = Color(0xFF26262B),
            accent = accent,
            accentSoft = darkAccentSoft,
            accentBg = darkAccentBg,
            onAccent = onAccent,
            success = Color(0xFF22C55E),
            successBg = Color(0xFF0E2416),
            warning = Color(0xFFF59E0B),
            warningBg = Color(0xFF291D0B),
            onWarning = Color(0xFF09090B),
            danger = Color(0xFFF87171),
            dangerBg = Color(0xFF2A1416),
            onDanger = Color(0xFF09090B),
            infoBlue = Color(0xFF60A5FA),
            infoBlueBg = Color(0xFF131D2D),
            violet = Color(0xFFA78BFA),
            violetBg = Color(0xFF1E192D),
            textPrimary = Color(0xFFF4F4F5),
            textSecondary = Color(0xFFA1A1AA),
            textMuted = Color(0xFF8B8B94),
            switchOffTrack = Color(0xFF27272C),
            switchOffThumb = Color(0xFFD4D4D8),
            switchOffBorder = Color(0xFF3F3F46)
        )

        SurfaceMode.AMOLED -> PocketPalette(
            isDark = true,
            bgCanvas = Color(0xFF000000),
            surfaceCard = Color(0xFF0E0E11),
            surfaceSubtle = Color(0xFF18181C),
            surfaceInput = Color(0xFF09090B),
            border = Color(0xFF222227),
            accent = accent,
            accentSoft = amoledAccentSoft,
            accentBg = amoledAccentBg,
            onAccent = onAccent,
            success = Color(0xFF22C55E),
            successBg = Color(0xFF091910),
            warning = Color(0xFFF59E0B),
            warningBg = Color(0xFF201607),
            onWarning = Color(0xFF09090B),
            danger = Color(0xFFF87171),
            dangerBg = Color(0xFF220F11),
            onDanger = Color(0xFF09090B),
            infoBlue = Color(0xFF60A5FA),
            infoBlueBg = Color(0xFF0D1522),
            violet = Color(0xFFA78BFA),
            violetBg = Color(0xFF161222),
            textPrimary = Color(0xFFFAFAFA),
            textSecondary = Color(0xFFA1A1AA),
            textMuted = Color(0xFF878791),
            switchOffTrack = Color(0xFF1D1D22),
            switchOffThumb = Color(0xFFD4D4D8),
            switchOffBorder = Color(0xFF34343B)
        )
    }
}

private val PocketTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.3).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.5.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 17.5.sp,
        letterSpacing = (-0.1).sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.sp
    )
)

@Composable
fun PocketBootTheme(
    surfaceMode: SurfaceMode,
    useMonet: Boolean,
    accentHex: Long,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val monetAccent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (surfaceMode == SurfaceMode.LIGHT) {
            dynamicLightColorScheme(context).primary
        } else {
            dynamicDarkColorScheme(context).primary
        }
    } else {
        null
    }

    val target = remember(surfaceMode, useMonet, accentHex, monetAccent) {
        buildPocketPalette(
            surfaceMode = surfaceMode,
            useMonet = useMonet,
            customAccent = Color(accentHex),
            monetAccent = monetAccent
        )
    }

    val animSpec = tween<Color>(durationMillis = 260, easing = FastOutSlowInEasing)
    val bgCanvas by animateColorAsState(target.bgCanvas, animSpec, label = "bgCanvas")
    val surfaceCard by animateColorAsState(target.surfaceCard, animSpec, label = "surfaceCard")
    val surfaceSubtle by animateColorAsState(target.surfaceSubtle, animSpec, label = "surfaceSubtle")
    val surfaceInput by animateColorAsState(target.surfaceInput, animSpec, label = "surfaceInput")
    val border by animateColorAsState(target.border, animSpec, label = "border")
    val accent by animateColorAsState(target.accent, animSpec, label = "accent")
    val accentSoft by animateColorAsState(target.accentSoft, animSpec, label = "accentSoft")
    val accentBg by animateColorAsState(target.accentBg, animSpec, label = "accentBg")
    val onAccent by animateColorAsState(target.onAccent, animSpec, label = "onAccent")

    val palette = target.copy(
        bgCanvas = bgCanvas,
        surfaceCard = surfaceCard,
        surfaceSubtle = surfaceSubtle,
        surfaceInput = surfaceInput,
        border = border,
        accent = accent,
        accentSoft = accentSoft,
        accentBg = accentBg,
        onAccent = onAccent
    )

    val m3Scheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentBg,
            onPrimaryContainer = palette.accentSoft,
            secondary = palette.success,
            tertiary = palette.warning,
            background = palette.bgCanvas,
            onBackground = palette.textPrimary,
            surface = palette.surfaceCard,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceSubtle,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentBg,
            onPrimaryContainer = palette.accentSoft,
            secondary = palette.success,
            tertiary = palette.warning,
            background = palette.bgCanvas,
            onBackground = palette.textPrimary,
            surface = palette.surfaceCard,
            onSurface = palette.textPrimary,
            surfaceVariant = palette.surfaceSubtle,
            onSurfaceVariant = palette.textSecondary,
            outline = palette.border,
            error = palette.danger
        )
    }

    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    CompositionLocalProvider(
        LocalPocketPalette provides palette,
        LocalReducedMotion provides reducedMotion
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            typography = PocketTypography,
            content = content
        )
    }
}

/**
 * Tactile spring press scale animation for cards, tiles, chips, and pill buttons.
 */
fun Modifier.bounceClick(
    enabled: Boolean = true,
    pressedScale: Float = 0.988f,
    onClick: () -> Unit
): Modifier = composed {
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled && !reducedMotion) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "bounceScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            role = Role.Button,
            onClick = onClick
        )
}

@Composable
fun PocketSectionHeader(
    title: String,
    trailing: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = PocketColors.textMuted
        )
        if (!trailing.isNullOrBlank()) {
            Text(
                text = trailing,
                style = PocketColors.monoStyle,
                color = PocketColors.textMuted
            )
        }
    }
}

@Composable
fun PocketHairlineDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 0.5.dp,
        color = PocketColors.border
    )
}

@Composable
fun PocketSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    activeColor: Color = PocketColors.accent,
    interactive: Boolean = true
) {
    val palette = LocalPocketPalette.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) activeColor else palette.switchOffTrack,
        animationSpec = tween(180),
        label = "switchTrack"
    )
    val borderColor by animateColorAsState(
        targetValue = if (checked) activeColor else palette.switchOffBorder,
        animationSpec = tween(180),
        label = "switchBorder"
    )
    val onActiveThumb = if (activeColor.luminance() > 0.52f) Color(0xFF111214) else Color.White
    val thumbColor by animateColorAsState(
        targetValue = if (checked) onActiveThumb else palette.switchOffThumb,
        animationSpec = tween(180),
        label = "switchThumb"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "switchThumbOffset"
    )

    val trackBox: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(24.dp)
                .clip(CircleShape)
                .background(trackColor)
                .border(BorderStroke(1.dp, borderColor), CircleShape)
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(thumbOffset.roundToPx(), 0) }
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(thumbColor)
            )
        }
    }

    if (interactive) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .toggleable(
                    value = checked,
                    role = Role.Switch,
                    onValueChange = onCheckedChange
                ),
            contentAlignment = Alignment.Center
        ) {
            trackBox()
        }
    } else {
        trackBox()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PocketToggleRow(
    title: String,
    subtitle: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = Color.Unspecified,
    leadingIconBg: Color = Color.Unspecified,
    activeColor: Color = PocketColors.accent,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
) {
    val haptics = LocalHapticFeedback.current
    val interactionMod = if (onLongClick != null) {
        Modifier
            .semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            }
            .combinedClickable(
                enabled = enabled,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
    } else {
        Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = { next ->
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(next)
            }
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(interactionMod)
            .padding(padding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (leadingIcon != null) {
            val resolvedBg = if (leadingIconBg != Color.Unspecified) leadingIconBg else PocketColors.surfaceSubtle
            val resolvedTint = when {
                leadingIconTint != Color.Unspecified -> leadingIconTint
                checked -> PocketColors.accentSoft
                else -> PocketColors.textSecondary
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(resolvedBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = resolvedTint,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = if (enabled) PocketColors.textPrimary else PocketColors.textMuted
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketColors.textSecondary
                )
            }
        }
        PocketSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            activeColor = activeColor,
            interactive = false
        )
    }
}

@Composable
fun PocketScreenTopBar(
    title: String,
    subtitle: String = "",
    subtitleMono: Boolean = false,
    icon: ImageVector? = null,
    iconTint: Color = Color.Unspecified,
    iconBg: Color = Color.Unspecified,
    onBack: () -> Unit,
    backEnabled: Boolean = true,
    titleTrailing: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Surface(
        color = PocketColors.bgCanvas
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = { if (backEnabled) onBack() }, enabled = backEnabled) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = if (backEnabled) PocketColors.textPrimary else PocketColors.textMuted
                )
            }
            if (icon != null) {
                val resolvedBg = if (iconBg != Color.Unspecified) iconBg else PocketColors.accentBg
                val resolvedTint = if (iconTint != Color.Unspecified) iconTint else PocketColors.accentSoft
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(resolvedBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = resolvedTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = PocketColors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    titleTrailing?.invoke()
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = if (subtitleMono) PocketColors.monoStyle else MaterialTheme.typography.bodySmall,
                        color = PocketColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            trailing?.invoke()
        }
    }
}

@Composable
fun PocketStickyBottomBar(
    summaryText: String = "",
    summaryTint: Color = PocketColors.textSecondary,
    summaryIcon: ImageVector? = null,
    content: @Composable () -> Unit
) {
    Surface(
        color = PocketColors.surfaceCard
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            PocketHairlineDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (summaryText.isNotBlank()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (summaryIcon != null) {
                            Icon(summaryIcon, contentDescription = null, tint = summaryTint, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            text = summaryText,
                            style = PocketColors.monoStyle,
                            color = summaryTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                content()
            }
        }
    }
}

@Composable
fun <T> PocketSegmentedControl(
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabledFor: (T) -> Boolean = { true }
) {
    val haptics = LocalHapticFeedback.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PocketTokens.ButtonRadius),
        color = PocketColors.surfaceInput,
        border = BorderStroke(0.75.dp, PocketColors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            options.forEach { opt ->
                val isSel = opt == selected
                val isEnabled = enabledFor(opt)
                val segBg by animateColorAsState(
                    targetValue = if (isSel) PocketColors.surfaceSubtle else Color.Transparent,
                    animationSpec = tween(180),
                    label = "segBg"
                )
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .heightIn(min = 42.dp)
                        .bounceClick(enabled = isEnabled) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(opt)
                        },
                    shape = RoundedCornerShape(8.dp),
                    color = segBg
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .padding(horizontal = 6.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = labelFor(opt),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            color = when {
                                !isEnabled -> PocketColors.textMuted
                                isSel -> PocketColors.textPrimary
                                else -> PocketColors.textSecondary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PocketGroupedCard(
    modifier: Modifier = Modifier,
    borderColor: Color = PocketColors.border,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PocketTokens.CardRadius),
        color = PocketColors.surfaceCard,
        border = BorderStroke(0.75.dp, borderColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

data class SmartIconSpec(
    val icon: ImageVector,
    val tint: Color,
    val bg: Color
)

object PocketSmartIcons {
    @Composable
    fun forFile(osType: IsoOsType, fileName: String, isActive: Boolean = false): SmartIconSpec {
        val isIso = fileName.endsWith(".iso", ignoreCase = true)
        val low = fileName.lowercase()
        val isSecurity = low.contains("kali") || low.contains("parrot") || low.contains("tails") || low.contains("blackarch")
        val isRescue = low.contains("gparted") || low.contains("clonezilla") || low.contains("rescue") || low.contains("hiren") || low.contains("memtest")
        val isServer = low.contains("proxmox") || low.contains("truenas") || low.contains("server")
        val baseIcon = when {
            osType == IsoOsType.WINDOWS -> Icons.Rounded.Window
            osType == IsoOsType.VENTOY_IMAGE -> Icons.Rounded.Layers
            osType == IsoOsType.COMPRESSED_IMAGE -> Icons.Rounded.FolderOpen
            isSecurity -> Icons.Rounded.Security
            isRescue -> Icons.Rounded.BuildCircle
            isServer -> Icons.Rounded.Dns
            osType == IsoOsType.LINUX -> Icons.Rounded.Terminal
            isIso -> Icons.Rounded.Album
            else -> Icons.Rounded.Storage
        }
        if (isActive) {
            return SmartIconSpec(baseIcon, PocketColors.success, PocketColors.successBg)
        }
        return when {
            osType == IsoOsType.WINDOWS -> SmartIconSpec(baseIcon, PocketColors.infoBlue, PocketColors.infoBlueBg)
            osType == IsoOsType.VENTOY_IMAGE -> SmartIconSpec(baseIcon, PocketColors.violet, PocketColors.violetBg)
            osType == IsoOsType.COMPRESSED_IMAGE -> SmartIconSpec(baseIcon, PocketColors.infoBlue, PocketColors.infoBlueBg)
            isSecurity -> SmartIconSpec(baseIcon, PocketColors.danger, PocketColors.dangerBg)
            isRescue -> SmartIconSpec(baseIcon, PocketColors.warning, PocketColors.warningBg)
            isServer -> SmartIconSpec(baseIcon, PocketColors.violet, PocketColors.violetBg)
            osType == IsoOsType.LINUX -> SmartIconSpec(baseIcon, PocketColors.success, PocketColors.successBg)
            isIso -> SmartIconSpec(baseIcon, PocketColors.accentSoft, PocketColors.accentBg)
            else -> SmartIconSpec(baseIcon, PocketColors.warning, PocketColors.warningBg)
        }
    }
}

@Composable
fun PocketAnimatedScreenContent(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    var visible by remember { mutableStateOf(reducedMotion) }
    LaunchedEffect(Unit) { visible = true }
    if (reducedMotion) {
        Box(modifier = modifier) { content() }
    } else {
        AnimatedVisibility(
            visible = visible,
            modifier = modifier,
            enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 14 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { it / 16 }
        ) {
            content()
        }
    }
}

@Composable
fun PocketSourcePickerRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String = "Change",
    subtitleMono: Boolean = true,
    accentBorder: Boolean = false,
    iconTint: Color = Color.Unspecified,
    iconBg: Color = Color.Unspecified,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .bounceClick(onClick = onClick),
        shape = RoundedCornerShape(PocketTokens.CardRadius),
        color = PocketColors.surfaceCard,
        border = BorderStroke(if (accentBorder) 1.dp else 0.75.dp, if (accentBorder) PocketColors.accent.copy(alpha = 0.7f) else PocketColors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val resolvedBg = if (iconBg != Color.Unspecified) iconBg else PocketColors.accentBg
            val resolvedTint = if (iconTint != Color.Unspecified) iconTint else PocketColors.accentSoft
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(resolvedBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = resolvedTint, modifier = Modifier.size(18.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = PocketColors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = if (subtitleMono) PocketColors.monoStyle else MaterialTheme.typography.bodySmall,
                        color = PocketColors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(actionLabel, style = MaterialTheme.typography.labelMedium, color = PocketColors.accentSoft)
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = PocketColors.textMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

/**
 * Official brand vector mark with original brand colors for every distro.
 * Passes Color.Unspecified so embedded SVG fillColor values render authentically.
 */
@Composable
fun PocketOsIcon(
    osType: IsoOsType,
    fileName: String,
    tint: Color = Color.Unspecified,
    modifier: Modifier = Modifier.size(24.dp)
) {
    val low = fileName.lowercase()
    val resId: Int? = when {
        osType == IsoOsType.WINDOWS -> R.drawable.ic_os_windows
        osType == IsoOsType.VENTOY_IMAGE -> R.drawable.ic_os_ventoy
        low.contains("pop!_os") || low.contains("pop-os") || low.contains("pop_os") || low.contains("popos") -> R.drawable.ic_os_popos
        low.contains("mint") -> R.drawable.ic_os_mint
        low.contains("ubuntu") || low.contains("kubuntu") || low.contains("xubuntu") || low.contains("lubuntu") -> R.drawable.ic_os_ubuntu
        low.contains("zorin") -> R.drawable.ic_os_zorin
        low.contains("proxmox") -> R.drawable.ic_os_proxmox
        low.contains("debian") || low.contains("mx-") || low.contains("mx linux") -> R.drawable.ic_os_debian
        low.contains("fedora") || low.contains("nobara") || low.contains("bazzite") -> R.drawable.ic_os_fedora
        low.contains("manjaro") -> R.drawable.ic_os_manjaro
        low.contains("endeavour") -> R.drawable.ic_os_endeavour
        Regex("\\barch(?:linux)?\\b").containsMatchIn(low) && !low.contains("blackarch") -> R.drawable.ic_os_arch
        low.contains("opensuse") || low.contains("suse") -> R.drawable.ic_os_opensuse
        low.contains("nixos") || low.contains("nixos-") -> R.drawable.ic_os_nixos
        low.contains("alpine") -> R.drawable.ic_os_alpine
        low.contains("kali") -> R.drawable.ic_os_kali
        low.contains("parrot") -> R.drawable.ic_os_parrot
        Regex("\\btails\\b").containsMatchIn(low) -> R.drawable.ic_os_tails
        low.contains("gentoo") -> R.drawable.ic_os_gentoo
        low.contains("rocky") -> R.drawable.ic_os_rocky
        low.contains("tiny core") || low.contains("tinycore") || low.contains("corepure") -> R.drawable.ic_os_linux
        else -> null
    }
    if (resId != null) {
        Icon(
            painter = painterResource(id = resId),
            contentDescription = null,
            tint = Color.Unspecified,
            modifier = modifier
        )
    } else {
        val isLight = LocalPocketPalette.current.bgCanvas.luminance() > 0.5f
        val (fallback, fallbackTint) = when {
            osType == IsoOsType.COMPRESSED_IMAGE -> Icons.Rounded.FolderOpen to PocketColors.infoBlue
            low.contains("memtest") -> Icons.Rounded.Memory to PocketColors.success
            low.contains("gparted") -> Icons.Rounded.BuildCircle to PocketColors.warning
            low.contains("clonezilla") -> Icons.Rounded.BuildCircle to if (isLight) Color(0xFF0F766E) else Color(0xFF14B8A6)
            low.contains("rescuezilla") -> Icons.Rounded.BuildCircle to PocketColors.infoBlue
            low.contains("systemrescue") || low.contains("sysrescue") -> Icons.Rounded.BuildCircle to PocketColors.infoBlue
            low.contains("shredos") || low.contains("nwipe") -> Icons.Rounded.Security to PocketColors.danger
            low.contains("supergrub") || low.contains("super_grub") || low.contains("super grub") -> Icons.Rounded.BuildCircle to PocketColors.violet
            low.contains("netboot") || low.contains("ipxe") -> Icons.Rounded.Dns to PocketColors.infoBlue
            low.contains("hiren") -> Icons.Rounded.BuildCircle to PocketColors.warning
            low.contains("blackarch") -> Icons.Rounded.Security to PocketColors.danger
            low.contains("truenas") || low.contains("server") -> Icons.Rounded.Dns to PocketColors.infoBlue
            osType == IsoOsType.LINUX -> Icons.Rounded.Terminal to if (isLight) Color(0xFFA16207) else Color(0xFFFCC624)
            fileName.endsWith(".iso", ignoreCase = true) -> Icons.Rounded.Album to PocketColors.infoBlue
            else -> Icons.Rounded.SdStorage to PocketColors.textSecondary
        }
        Icon(
            imageVector = fallback,
            contentDescription = null,
            tint = if (tint != Color.Unspecified) tint else fallbackTint,
            modifier = modifier
        )
    }
}

object PocketTokens {
    val PrimaryButtonHeight = 48.dp
    val SecondaryButtonHeight = 42.dp
    val MinTouchTarget = 48.dp
    val CardBorderWidth = 0.75.dp
    val ActiveBorderWidth = 1.25.dp
    val HeroCardRadius = 14.dp
    val CardRadius = 14.dp
    val InnerCardRadius = 10.dp
    val ButtonRadius = 10.dp
    val CompactButtonRadius = 10.dp
    val PillRadius = 999.dp
}

@Composable
fun pocketTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = PocketColors.accent,
    unfocusedBorderColor = PocketColors.border,
    focusedContainerColor = PocketColors.surfaceInput,
    unfocusedContainerColor = PocketColors.surfaceInput,
    focusedTextColor = PocketColors.textPrimary,
    unfocusedTextColor = PocketColors.textPrimary,
    focusedLabelColor = PocketColors.accentSoft,
    unfocusedLabelColor = PocketColors.textMuted,
    cursorColor = PocketColors.accent
)

@Composable
fun PocketBuildProgressCard(
    stage: String,
    detail: String,
    progress: Float,
    indeterminate: Boolean,
    warningText: String? = null,
    cancelLabel: String? = null,
    onCancel: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(PocketTokens.CardRadius),
        color = PocketColors.surfaceInput,
        border = BorderStroke(PocketTokens.ActiveBorderWidth, PocketColors.accent.copy(alpha = 0.7f))
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stage,
                    style = MaterialTheme.typography.labelLarge,
                    color = PocketColors.accentSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (!indeterminate) {
                    Text(
                        text = "${(progress.coerceIn(0f, 1f) * 100).toInt()}%",
                        style = PocketColors.monoStyle,
                        color = PocketColors.accentSoft
                    )
                }
            }
            if (indeterminate) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(PocketTokens.PillRadius)),
                    color = PocketColors.accent,
                    trackColor = PocketColors.surfaceSubtle
                )
            } else {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(PocketTokens.PillRadius)),
                    color = PocketColors.accent,
                    trackColor = PocketColors.surfaceSubtle
                )
            }
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = PocketColors.monoStyle,
                    color = PocketColors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!warningText.isNullOrBlank()) {
                Text(
                    text = warningText,
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketColors.warning
                )
            }
            if (onCancel != null && !cancelLabel.isNullOrBlank()) {
                Button(
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth().height(PocketTokens.PrimaryButtonHeight),
                    shape = RoundedCornerShape(PocketTokens.ButtonRadius),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PocketColors.dangerBg,
                        contentColor = PocketColors.danger
                    )
                ) {
                    Text(cancelLabel, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun PocketSheetHeader(
    icon: ImageVector,
    tint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    subtitleMono: Boolean = false,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = PocketColors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = if (subtitleMono) PocketColors.monoStyle else MaterialTheme.typography.bodySmall,
                    color = PocketColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun PocketStatusBadge(
    text: String,
    tint: Color,
    background: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = background
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun PocketBanner(
    icon: ImageVector,
    text: String,
    tint: Color,
    background: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(11.dp),
        color = background,
        border = BorderStroke(0.75.dp, tint.copy(alpha = 0.65f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
            Text(text = text, style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
        }
    }
}


data class FeatureInfoSpec(
    val title: String,
    val whatItDoes: String,
    val whenToUse: String,
    val notes: String = ""
)

/**
 * Notch- and status-bar-safe Material 3 bottom sheet wrapper used app-wide.
 * Keeps the rounded sheet top and drag handle strictly below camera cutouts under edge-to-edge.
 */
/**
 * App-wide tap-outside focus dismissal: tapping empty space, labels, or non-input areas
 * clears the blinking text cursor and hides the soft keyboard without flickering when
 * switching between text fields or scrolling.
 */
fun Modifier.dismissFocusOnTap(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    pointerInput(Unit) {
        detectTapGestures(onTap = {
            focusManager.clearFocus(force = true)
            keyboard?.hide()
        })
    }
}

/**
 * Clears text-field focus whenever the soft keyboard closes (e.g. system Back gesture
 * or keyboard hide button) so the cursor never stays blinking after dismissing the IME.
 */
@Composable
fun ClearFocusOnImeHide() {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    var wasVisible by remember { mutableStateOf(false) }
    LaunchedEffect(imeVisible) {
        if (wasVisible && !imeVisible) {
            focusManager.clearFocus(force = true)
        }
        wasVisible = imeVisible
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PocketModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor: Color = PocketColors.surfaceCard,
    content: @Composable ColumnScope.() -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)),
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        containerColor = containerColor,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = PocketColors.textMuted.copy(alpha = 0.55f))
        },
        content = {
            ClearFocusOnImeHide()
            Column(modifier = Modifier.fillMaxWidth().dismissFocusOnTap()) {
                content()
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeatureInfoBottomSheet(
    info: FeatureInfoSpec,
    onDismiss: () -> Unit
) {
    PocketModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = PocketColors.surfaceCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PocketSheetHeader(
                icon = Icons.Rounded.Info,
                tint = PocketColors.infoBlue,
                iconBg = PocketColors.infoBlueBg,
                title = info.title,
                subtitle = ""
            )
            PocketGroupedCard {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("What it does", style = MaterialTheme.typography.labelSmall, color = PocketColors.textMuted)
                        Text(info.whatItDoes, style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    }
                    PocketHairlineDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("When to use it", style = MaterialTheme.typography.labelSmall, color = PocketColors.textMuted)
                        Text(info.whenToUse, style = MaterialTheme.typography.bodySmall, color = PocketColors.textPrimary)
                    }
                    if (info.notes.isNotBlank()) {
                        PocketHairlineDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Notes", style = MaterialTheme.typography.labelSmall, color = PocketColors.textMuted)
                            Text(info.notes, style = MaterialTheme.typography.bodySmall, color = PocketColors.textSecondary)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
fun PocketConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
    cancelLabel: String = "Cancel"
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PocketColors.surfaceCard,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = if (destructive) PocketColors.danger else PocketColors.textPrimary
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = PocketColors.textSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (destructive) PocketColors.danger else PocketColors.accent,
                    contentColor = if (destructive) PocketColors.onDanger else PocketColors.onAccent
                )
            ) {
                Text(confirmLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(cancelLabel, color = PocketColors.textSecondary)
            }
        }
    )
}
