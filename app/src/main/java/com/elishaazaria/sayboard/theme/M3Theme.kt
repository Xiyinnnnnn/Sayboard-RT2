package com.elishaazaria.sayboard.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val BrandLight = lightColorScheme(
    primary = Green700,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB7F397),
    onPrimaryContainer = Color(0xFF062100),
    secondary = Color(0xFF55624C),
    secondaryContainer = Color(0xFFD8E7CD),
    onSecondaryContainer = Color(0xFF131F0D),
    tertiary = Orange700,
    tertiaryContainer = Color(0xFFFFDCC2),
    onTertiaryContainer = Color(0xFF2E1500),
)

private val BrandDark = darkColorScheme(
    primary = Color(0xFF9CD67D),
    onPrimary = Color(0xFF0A3900),
    primaryContainer = Color(0xFF1F5200),
    onPrimaryContainer = Color(0xFFB7F397),
    secondary = Color(0xFFBCCBB1),
    secondaryContainer = Color(0xFF3E4A37),
    onSecondaryContainer = Color(0xFFD8E7CD),
    tertiary = Color(0xFFFFB784),
    tertiaryContainer = Color(0xFF6C3A00),
    onTertiaryContainer = Color(0xFFFFDCC2),
)

/**
 * 设置页用 M3 主题：Android 12+ 走动态取色（Material You），低版本回落品牌绿色板。
 * 键盘（ViewManager / MyIconButton / MyTextButton）仍走老的 M2 [AppTheme]，不受影响。
 */
@Composable
fun SayboardM3Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)

        darkTheme -> BrandDark
        else -> BrandLight
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
