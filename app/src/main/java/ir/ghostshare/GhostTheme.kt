package ir.ghostshare

import android.os.Build
import android.text.TextUtils
import android.view.View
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
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextDirection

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
    activeContainer = Color(0xFFC5F7D7),
    onActiveContainer = Color(0xFF002110),
    activeAccent = Color(0xFF0E7A42),
    warningContainer = Color(0xFFFFE18C),
    onWarningContainer = Color(0xFF281900),
    warningAccent = Color(0xFF8C5B00),
    inactiveContainer = Color(0xFFFFDAD6),
    onInactiveContainer = Color(0xFF410002),
    inactiveAccent = Color(0xFFBA1A1A)
)

private val DarkStatusColors = GhostStatusColors(
    activeContainer = Color(0xFF0C4A2A),
    onActiveContainer = Color(0xFFBDF5D0),
    activeAccent = Color(0xFF5CE094),
    warningContainer = Color(0xFF563D00),
    onWarningContainer = Color(0xFFFFE18C),
    warningAccent = Color(0xFFFFC247),
    inactiveContainer = Color(0xFF690005),
    onInactiveContainer = Color(0xFFFFDAD6),
    inactiveAccent = Color(0xFFFF897D)
)

val LocalGhostStatusColors = staticCompositionLocalOf { LightStatusColors }

private val ExpressiveLightColors = lightColorScheme(
    primary = Color(0xFF4355B9),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDEE1FF),
    onPrimaryContainer = Color(0xFF00105C),
    secondary = Color(0xFF006A6A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFF9CF1F0),
    onSecondaryContainer = Color(0xFF002020),
    tertiary = Color(0xFF7B4E7F),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD6FE),
    onTertiaryContainer = Color(0xFF310937),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF9F8FF),
    onBackground = Color(0xFF1A1B23),
    surface = Color(0xFFF9F8FF),
    onSurface = Color(0xFF1A1B23),
    surfaceVariant = Color(0xFFE3E1EC),
    onSurfaceVariant = Color(0xFF45464F),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF3F2FA),
    surfaceContainer = Color(0xFFEDECF5),
    surfaceContainerHigh = Color(0xFFE7E6F0),
    surfaceContainerHighest = Color(0xFFE1E0EB),
    outline = Color(0xFF767680),
    outlineVariant = Color(0xFFC6C5D0)
)

private val ExpressiveDarkColors = darkColorScheme(
    primary = Color(0xFFBAC3FF),
    onPrimary = Color(0xFF0B2089),
    primaryContainer = Color(0xFF293CA0),
    onPrimaryContainer = Color(0xFFDEE1FF),
    secondary = Color(0xFF80D5D4),
    onSecondary = Color(0xFF003737),
    secondaryContainer = Color(0xFF004F4F),
    onSecondaryContainer = Color(0xFF9CF1F0),
    tertiary = Color(0xFFEBB5ED),
    onTertiary = Color(0xFF49204E),
    tertiaryContainer = Color(0xFF613766),
    onTertiaryContainer = Color(0xFFFFD6FE),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF11121A),
    onBackground = Color(0xFFE4E4EE),
    surface = Color(0xFF11121A),
    onSurface = Color(0xFFE4E4EE),
    surfaceVariant = Color(0xFF45464F),
    onSurfaceVariant = Color(0xFFC6C5D0),
    surfaceContainerLowest = Color(0xFF0C0D14),
    surfaceContainerLow = Color(0xFF1A1B23),
    surfaceContainer = Color(0xFF1F2029),
    surfaceContainerHigh = Color(0xFF292A34),
    surfaceContainerHighest = Color(0xFF34353F),
    outline = Color(0xFF90909A),
    outlineVariant = Color(0xFF45464F)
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

@Composable
private fun expressiveColorScheme(darkTheme: Boolean): ColorScheme {
    val context = LocalContext.current
    return remember(context, darkTheme) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            if (darkTheme) ExpressiveDarkColors else ExpressiveLightColors
        }
    }
}

@Composable
fun GhostTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val locale = context.resources.configuration.locales[0]
    val isRtl = TextUtils.getLayoutDirectionFromLocale(locale) == View.LAYOUT_DIRECTION_RTL
    val direction = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val statusColors = if (darkTheme) DarkStatusColors else LightStatusColors
    val typography = if (isRtl) RtlTypography else LtrTypography

    CompositionLocalProvider(
        LocalLayoutDirection provides direction,
        LocalGhostStatusColors provides statusColors
    ) {
        MaterialTheme(
            colorScheme = expressiveColorScheme(darkTheme),
            shapes = ExpressiveShapes,
            typography = typography,
            content = content
        )
    }
}
