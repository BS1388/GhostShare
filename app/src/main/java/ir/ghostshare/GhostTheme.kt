package ir.ghostshare

import android.text.TextUtils
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class GhostStatusColors(
    val activeContainer: Color,
    val onActiveContainer: Color,
    val activeAccent: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val warningAccent: Color,
    val inactiveContainer: Color,
    val onInactiveContainer: Color,
    val inactiveAccent: Color
)

private val LightStatusColors = GhostStatusColors(
    activeContainer = Color(0xFFD2F4E5),
    onActiveContainer = Color(0xFF042C1D),
    activeAccent = Color(0xFF188F63),
    warningContainer = Color(0xFFFCEFC7),
    onWarningContainer = Color(0xFF2F2100),
    warningAccent = Color(0xFF9A6700),
    inactiveContainer = Color(0xFFFDE4E6),
    onInactiveContainer = Color(0xFF4A090F),
    inactiveAccent = Color(0xFFB53640)
)

private val DarkStatusColors = GhostStatusColors(
    activeContainer = Color(0xFF0E2D22),
    onActiveContainer = Color(0xFF96DEC1),
    activeAccent = Color(0xFF24B882),
    warningContainer = Color(0xFF33270D),
    onWarningContainer = Color(0xFFFFE082),
    warningAccent = Color(0xFFFFC247),
    inactiveContainer = Color(0xFF2F1417),
    onInactiveContainer = Color(0xFFF2C0C4),
    inactiveAccent = Color(0xFFD95862)
)

val LocalGhostStatusColors = staticCompositionLocalOf { LightStatusColors }

private val ExpressiveLightColors = lightColorScheme(
    primary = Color(0xFF0B8F63),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCDEFE1),
    onPrimaryContainer = Color(0xFF042C1D),
    secondary = Color(0xFF475A69),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCE5EC),
    onSecondaryContainer = Color(0xFF14222C),
    tertiary = Color(0xFF1C7C85),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCEE9EC),
    onTertiaryContainer = Color(0xFF082A2E),
    error = Color(0xFFB8323E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE2E2),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF5F8FA),
    onBackground = Color(0xFF10171D),
    surface = Color(0xFFF5F8FA),
    onSurface = Color(0xFF10171D),
    surfaceVariant = Color(0xFFDDE5EB),
    onSurfaceVariant = Color(0xFF4E5E6A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF3F6),
    surfaceContainer = Color(0xFFE8EEF2),
    surfaceContainerHigh = Color(0xFFE1E8ED),
    surfaceContainerHighest = Color(0xFFD9E2E8),
    outline = Color(0xFF7A8A96),
    outlineVariant = Color(0xFFC7D2DA)
)

private val ExpressiveDarkColors = darkColorScheme(
    primary = Color(0xFF34BD8B),
    onPrimary = Color(0xFF06291D),
    primaryContainer = Color(0xFF1B3B31),
    onPrimaryContainer = Color(0xFF96DEC1),
    secondary = Color(0xFF9DB0BE),
    onSecondary = Color(0xFF17242E),
    secondaryContainer = Color(0xFF24313B),
    onSecondaryContainer = Color(0xFFD6E2EB),
    tertiary = Color(0xFF73C7CE),
    onTertiary = Color(0xFF0B282C),
    tertiaryContainer = Color(0xFF1C363B),
    onTertiaryContainer = Color(0xFFBDEAEF),
    error = Color(0xFFDC5B63),
    onError = Color(0xFF3D080D),
    errorContainer = Color(0xFF2F1417),
    onErrorContainer = Color(0xFFF2C0C4),
    background = Color(0xFF0D1114),
    onBackground = Color(0xFFEDF2F5),
    surface = Color(0xFF0D1114),
    onSurface = Color(0xFFEDF2F5),
    surfaceVariant = Color(0xFF222B32),
    onSurfaceVariant = Color(0xFF97A6B2),
    surfaceContainerLowest = Color(0xFF0A0D10),
    surfaceContainerLow = Color(0xFF12171B),
    surfaceContainer = Color(0xFF171D22),
    surfaceContainerHigh = Color(0xFF1E262C),
    surfaceContainerHighest = Color(0xFF263038),
    outline = Color(0xFF4A5863),
    outlineVariant = Color(0xFF2B363F)
)

private val ExpressiveLightDisconnectedColors = lightColorScheme(
    primary = Color(0xFFB8323E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFDE0E3),
    onPrimaryContainer = Color(0xFF3F060D),
    secondary = Color(0xFF564A4F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE5DCE0),
    onSecondaryContainer = Color(0xFF21171A),
    tertiary = Color(0xFFA6414B),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF7DCE0),
    onTertiaryContainer = Color(0xFF380A10),
    error = Color(0xFFB8323E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFDE2E2),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF5F8FA),
    onBackground = Color(0xFF10171D),
    surface = Color(0xFFF5F8FA),
    onSurface = Color(0xFF10171D),
    surfaceVariant = Color(0xFFDDE5EB),
    onSurfaceVariant = Color(0xFF4E5E6A),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF3F6),
    surfaceContainer = Color(0xFFE8EEF2),
    surfaceContainerHigh = Color(0xFFE1E8ED),
    surfaceContainerHighest = Color(0xFFD9E2E8),
    outline = Color(0xFF7A8A96),
    outlineVariant = Color(0xFFC7D2DA)
)

private val ExpressiveDarkDisconnectedColors = darkColorScheme(
    primary = Color(0xFFDC5B63),
    onPrimary = Color(0xFF38070B),
    primaryContainer = Color(0xFF3A191D),
    onPrimaryContainer = Color(0xFFF2C0C4),
    secondary = Color(0xFF9DB0BE),
    onSecondary = Color(0xFF17242E),
    secondaryContainer = Color(0xFF24313B),
    onSecondaryContainer = Color(0xFFD6E2EB),
    tertiary = Color(0xFFD88A90),
    onTertiary = Color(0xFF380A0E),
    tertiaryContainer = Color(0xFF361B1F),
    onTertiaryContainer = Color(0xFFF8CFD2),
    error = Color(0xFFDC5B63),
    onError = Color(0xFF3D080D),
    errorContainer = Color(0xFF2F1417),
    onErrorContainer = Color(0xFFF2C0C4),
    background = Color(0xFF0D1114),
    onBackground = Color(0xFFEDF2F5),
    surface = Color(0xFF0D1114),
    onSurface = Color(0xFFEDF2F5),
    surfaceVariant = Color(0xFF222B32),
    onSurfaceVariant = Color(0xFF97A6B2),
    surfaceContainerLowest = Color(0xFF0A0D10),
    surfaceContainerLow = Color(0xFF12171B),
    surfaceContainer = Color(0xFF171D22),
    surfaceContainerHigh = Color(0xFF1E262C),
    surfaceContainerHighest = Color(0xFF263038),
    outline = Color(0xFF4A5863),
    outlineVariant = Color(0xFF2B363F)
)

val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

private val LtrTypography = buildExpressiveTypography(isRtl = false)
private val RtlTypography = buildExpressiveTypography(isRtl = true)

private fun buildExpressiveTypography(isRtl: Boolean): Typography {
    val tight = if (isRtl) 0.sp else (-0.4).sp
    val subtle = if (isRtl) 0.sp else (-0.2).sp
    val labelTrack = if (isRtl) 0.sp else 0.15.sp
    val textDir = if (isRtl) TextDirection.Rtl else TextDirection.Ltr

    return Typography(
        displaySmall = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 34.sp,
            lineHeight = 40.sp,
            letterSpacing = tight
        ),
        headlineLarge = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            letterSpacing = tight
        ),
        headlineMedium = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 30.sp,
            letterSpacing = subtle
        ),
        headlineSmall = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = subtle
        ),
        titleLarge = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 26.sp,
            letterSpacing = 0.sp
        ),
        titleMedium = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp
        ),
        titleSmall = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = labelTrack
        ),
        bodyLarge = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.Normal,
            fontSize = 15.5.sp,
            lineHeight = 23.sp,
            letterSpacing = 0.sp
        ),
        bodyMedium = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.Normal,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
            letterSpacing = 0.sp
        ),
        bodySmall = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.Normal,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            letterSpacing = 0.sp
        ),
        labelLarge = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            letterSpacing = labelTrack
        ),
        labelMedium = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            letterSpacing = labelTrack
        ),
        labelSmall = TextStyle(
            textDirection = textDir,
            fontWeight = FontWeight.SemiBold,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            letterSpacing = labelTrack
        )
    )
}

object GhostMotion {
    val SpatialPlayfulFloat = spring<Float>(
        dampingRatio = 0.54f,
        stiffness = Spring.StiffnessMediumLow
    )
    val SpatialFastFloat = spring<Float>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )
    val SpatialDefaultFloat = spring<Float>(
        dampingRatio = 0.74f,
        stiffness = Spring.StiffnessMediumLow
    )
    val SpatialDp = spring<Dp>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMedium
    )
    val SpatialInt = spring<Int>(
        dampingRatio = 0.82f,
        stiffness = Spring.StiffnessLow
    )
    val SpatialOffset = spring<IntOffset>(
        dampingRatio = 0.80f,
        stiffness = 380f
    )
    val SpatialSize = spring<IntSize>(
        dampingRatio = 0.76f,
        stiffness = Spring.StiffnessMediumLow
    )
    val EffectsFloat = spring<Float>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )
    val ColorSpring = spring<Color>(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    val ListFadeIn = tween<Float>(
        durationMillis = 200,
        easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    )
    val ListFadeOut = tween<Float>(
        durationMillis = 160,
        easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    )
    val ListPlacement = spring<IntOffset>(
        dampingRatio = 0.90f,
        stiffness = 520f
    )
}

private fun expressiveColorScheme(darkTheme: Boolean, isConnected: Boolean): ColorScheme =
    when {
        darkTheme && isConnected -> ExpressiveDarkColors
        darkTheme -> ExpressiveDarkDisconnectedColors
        isConnected -> ExpressiveLightColors
        else -> ExpressiveLightDisconnectedColors
    }

@Composable
private fun animatedColorScheme(target: ColorScheme): ColorScheme {
    val spec = GhostMotion.ColorSpring
    val primary by animateColorAsState(target.primary, spec, label = "cs-primary")
    val onPrimary by animateColorAsState(target.onPrimary, spec, label = "cs-onPrimary")
    val primaryContainer by animateColorAsState(target.primaryContainer, spec, label = "cs-primaryContainer")
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec, label = "cs-onPrimaryContainer")
    val secondary by animateColorAsState(target.secondary, spec, label = "cs-secondary")
    val onSecondary by animateColorAsState(target.onSecondary, spec, label = "cs-onSecondary")
    val secondaryContainer by animateColorAsState(target.secondaryContainer, spec, label = "cs-secondaryContainer")
    val onSecondaryContainer by animateColorAsState(target.onSecondaryContainer, spec, label = "cs-onSecondaryContainer")
    val tertiary by animateColorAsState(target.tertiary, spec, label = "cs-tertiary")
    val onTertiary by animateColorAsState(target.onTertiary, spec, label = "cs-onTertiary")
    val tertiaryContainer by animateColorAsState(target.tertiaryContainer, spec, label = "cs-tertiaryContainer")
    val onTertiaryContainer by animateColorAsState(target.onTertiaryContainer, spec, label = "cs-onTertiaryContainer")
    return target.copy(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = tertiary,
        onTertiary = onTertiary,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer
    )
}

@Composable
fun GhostTheme(
    isConnected: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val locale = context.resources.configuration.locales[0]
    val isRtl = TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL
    val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors
    val typography = if (isRtl) RtlTypography else LtrTypography
    val scheme = animatedColorScheme(expressiveColorScheme(darkTheme, isConnected))

    CompositionLocalProvider(
        LocalLayoutDirection provides direction,
        LocalGhostStatusColors provides statusColors
    ) {
        MaterialTheme(
            colorScheme = scheme,
            shapes = ExpressiveShapes,
            typography = typography,
            content = content
        )
    }
}
