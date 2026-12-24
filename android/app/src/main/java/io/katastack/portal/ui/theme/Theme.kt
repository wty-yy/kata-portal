package io.katastack.portal.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalPortalColors = staticCompositionLocalOf { LightPortalColors }

object PortalTheme {
    val colors: PortalColors
        @Composable
        @ReadOnlyComposable
        get() = LocalPortalColors.current
}

private const val THEME_ANIM_MS = 220

@Composable
private fun animateThemeColor(target: Color): Color =
    animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = THEME_ANIM_MS),
        label = "portalThemeColor",
    ).value

@Composable
fun KataPortalTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val target = if (darkTheme) DarkPortalColors else LightPortalColors

    val animatedPortalColors = PortalColors(
        isDark = darkTheme,
        bg = animateThemeColor(target.bg),
        bar = animateThemeColor(target.bar),
        surface = animateThemeColor(target.surface),
        pinnedSurface = animateThemeColor(target.pinnedSurface),
        divider = animateThemeColor(target.divider),
        textPrimary = animateThemeColor(target.textPrimary),
        textSecondary = animateThemeColor(target.textSecondary),
        textTertiary = animateThemeColor(target.textTertiary),
        accent = animateThemeColor(target.accent),
        accentSoft = animateThemeColor(target.accentSoft),
        onlineGreen = animateThemeColor(target.onlineGreen),
        onlineGreenSoft = animateThemeColor(target.onlineGreenSoft),
        offlineRed = animateThemeColor(target.offlineRed),
        offlineRedSoft = animateThemeColor(target.offlineRedSoft),
        warningAmber = animateThemeColor(target.warningAmber),
        warningAmberSoft = animateThemeColor(target.warningAmberSoft),
        pillBg = animateThemeColor(target.pillBg),
        scrim = target.scrim,
    )

    val materialColorScheme = if (darkTheme) {
        darkColorScheme(
            primary = animatedPortalColors.accent,
            onPrimary = Color.White,
            primaryContainer = animatedPortalColors.accentSoft,
            onPrimaryContainer = animatedPortalColors.accent,
            secondary = animatedPortalColors.onlineGreen,
            onSecondary = Color.White,
            background = animatedPortalColors.bg,
            onBackground = animatedPortalColors.textPrimary,
            surface = animatedPortalColors.surface,
            onSurface = animatedPortalColors.textPrimary,
            surfaceVariant = animatedPortalColors.bar,
            onSurfaceVariant = animatedPortalColors.textSecondary,
            outline = animatedPortalColors.divider,
            outlineVariant = animatedPortalColors.divider,
            error = animatedPortalColors.offlineRed,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = animatedPortalColors.accent,
            onPrimary = Color.White,
            primaryContainer = animatedPortalColors.accentSoft,
            onPrimaryContainer = animatedPortalColors.accent,
            secondary = animatedPortalColors.onlineGreen,
            onSecondary = Color.White,
            background = animatedPortalColors.bg,
            onBackground = animatedPortalColors.textPrimary,
            surface = animatedPortalColors.surface,
            onSurface = animatedPortalColors.textPrimary,
            surfaceVariant = animatedPortalColors.bar,
            onSurfaceVariant = animatedPortalColors.textSecondary,
            outline = animatedPortalColors.divider,
            outlineVariant = animatedPortalColors.divider,
            error = animatedPortalColors.offlineRed,
            onError = Color.White,
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context.findActivity()
            if (activity != null) {
                val controller = WindowCompat.getInsetsController(activity.window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalPortalColors provides animatedPortalColors) {
        MaterialTheme(
            colorScheme = materialColorScheme,
            typography = PortalTypography,
            content = content,
        )
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
