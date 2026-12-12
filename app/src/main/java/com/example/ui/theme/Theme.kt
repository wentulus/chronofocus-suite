package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.util.Calendar

/**
 * 外观：仅控制背景色与文字颜色（自动切换 / 浅色 / 深色）
 */
enum class AppearanceMode(val label: String) {
    AUTO("自动切换"),
    LIGHT("浅色"),
    DARK("深色")
}

/**
 * 主题：多种配色，仅修改应用背景和文字以外的强调色与容器色
 */
enum class AccentTheme(
    val displayName: String,
    val lightPrimary: Color,
    val lightOnPrimary: Color,
    val lightPrimaryContainer: Color,
    val lightOnPrimaryContainer: Color,
    val lightSecondary: Color,
    val lightOnSecondary: Color,
    val lightSecondaryContainer: Color,
    val lightOnSecondaryContainer: Color,
    val lightTertiary: Color,
    val lightOnTertiary: Color,
    val lightTertiaryContainer: Color,
    val lightOnTertiaryContainer: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkPrimaryContainer: Color,
    val darkOnPrimaryContainer: Color,
    val darkSecondary: Color,
    val darkOnSecondary: Color,
    val darkSecondaryContainer: Color,
    val darkOnSecondaryContainer: Color,
    val darkTertiary: Color,
    val darkOnTertiary: Color,
    val darkTertiaryContainer: Color,
    val darkOnTertiaryContainer: Color
) {
    VERMILION(
        displayName = "朱砂赤阳",
        lightPrimary = Color(0xFFC83E2B),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFFFDAD3),
        lightOnPrimaryContainer = Color(0xFF410002),
        lightSecondary = Color(0xFF9A6315),
        lightOnSecondary = Color(0xFFFFFFFF),
        lightSecondaryContainer = Color(0xFFF7E2C1),
        lightOnSecondaryContainer = Color(0xFF331D00),
        lightTertiary = Color(0xFF235D55),
        lightOnTertiary = Color(0xFFFFFFFF),
        lightTertiaryContainer = Color(0xFFCBE8E2),
        lightOnTertiaryContainer = Color(0xFF00201C),
        darkPrimary = Color(0xFFFF7560),
        darkOnPrimary = Color(0xFF3D0A03),
        darkPrimaryContainer = Color(0xFF5C1A10),
        darkOnPrimaryContainer = Color(0xFFFFDAD3),
        darkSecondary = Color(0xFFF2B84B),
        darkOnSecondary = Color(0xFF281A00),
        darkSecondaryContainer = Color(0xFF4B3508),
        darkOnSecondaryContainer = Color(0xFFFFE0A6),
        darkTertiary = Color(0xFF5BD0C1),
        darkOnTertiary = Color(0xFF003731),
        darkTertiaryContainer = Color(0xFF153D38),
        darkOnTertiaryContainer = Color(0xFFBCEEE7)
    ),
    HOROLOGY_GOLD(
        displayName = "鎏金星辰",
        lightPrimary = Color(0xFF9C6615),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFF8E1BC),
        lightOnPrimaryContainer = Color(0xFF321E00),
        lightSecondary = Color(0xFF355C7D),
        lightOnSecondary = Color(0xFFFFFFFF),
        lightSecondaryContainer = Color(0xFFD3E4F5),
        lightOnSecondaryContainer = Color(0xFF0B253A),
        lightTertiary = Color(0xFF7D4E57),
        lightOnTertiary = Color(0xFFFFFFFF),
        lightTertiaryContainer = Color(0xFFF4D9DF),
        lightOnTertiaryContainer = Color(0xFF311118),
        darkPrimary = Color(0xFFF2B84B),
        darkOnPrimary = Color(0xFF281A00),
        darkPrimaryContainer = Color(0xFF4B3508),
        darkOnPrimaryContainer = Color(0xFFFFE0A6),
        darkSecondary = Color(0xFF7BB3E0),
        darkOnSecondary = Color(0xFF08263E),
        darkSecondaryContainer = Color(0xFF1A3C58),
        darkOnSecondaryContainer = Color(0xFFD3E4F5),
        darkTertiary = Color(0xFFE09AA8),
        darkOnTertiary = Color(0xFF3E141E),
        darkTertiaryContainer = Color(0xFF572630),
        darkOnTertiaryContainer = Color(0xFFFFD9E0)
    ),
    JADE_BAMBOO(
        displayName = "苍翠竹韵",
        lightPrimary = Color(0xFF1F6E58),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFC8EFE2),
        lightOnPrimaryContainer = Color(0xFF002117),
        lightSecondary = Color(0xFF5D6D37),
        lightOnSecondary = Color(0xFFFFFFFF),
        lightSecondaryContainer = Color(0xFFE0EBC4),
        lightOnSecondaryContainer = Color(0xFF1A2304),
        lightTertiary = Color(0xFF2A617A),
        lightOnTertiary = Color(0xFFFFFFFF),
        lightTertiaryContainer = Color(0xFFCDE7F4),
        lightOnTertiaryContainer = Color(0xFF03202E),
        darkPrimary = Color(0xFF5BD0B2),
        darkOnPrimary = Color(0xFF00382B),
        darkPrimaryContainer = Color(0xFF124D3E),
        darkOnPrimaryContainer = Color(0xFFC8EFE2),
        darkSecondary = Color(0xFFB4C97E),
        darkOnSecondary = Color(0xFF232E09),
        darkSecondaryContainer = Color(0xFF3A481A),
        darkOnSecondaryContainer = Color(0xFFE0EBC4),
        darkTertiary = Color(0xFF7EC8EA),
        darkOnTertiary = Color(0xFF062C3D),
        darkTertiaryContainer = Color(0xFF184459),
        darkOnTertiaryContainer = Color(0xFFCDE7F4)
    ),
    INDIGO_SEA(
        displayName = "靛蓝深海",
        lightPrimary = Color(0xFF2456A5),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFD6E3FF),
        lightOnPrimaryContainer = Color(0xFF001B42),
        lightSecondary = Color(0xFF1F7A8C),
        lightOnSecondary = Color(0xFFFFFFFF),
        lightSecondaryContainer = Color(0xFFCBEFF6),
        lightOnSecondaryContainer = Color(0xFF002730),
        lightTertiary = Color(0xFF6B4E9B),
        lightOnTertiary = Color(0xFFFFFFFF),
        lightTertiaryContainer = Color(0xFFEADCFD),
        lightOnTertiaryContainer = Color(0xFF240B4B),
        darkPrimary = Color(0xFF82ADFF),
        darkOnPrimary = Color(0xFF002D69),
        darkPrimaryContainer = Color(0xFF153D7B),
        darkOnPrimaryContainer = Color(0xFFD6E3FF),
        darkSecondary = Color(0xFF66D0E3),
        darkOnSecondary = Color(0xFF003640),
        darkSecondaryContainer = Color(0xFF114D59),
        darkOnSecondaryContainer = Color(0xFFCBEFF6),
        darkTertiary = Color(0xFFC4A7FA),
        darkOnTertiary = Color(0xFF32165D),
        darkTertiaryContainer = Color(0xFF492C77),
        darkOnTertiaryContainer = Color(0xFFEADCFD)
    ),
    IMPERIAL_VIOLET(
        displayName = "紫微星穹",
        lightPrimary = Color(0xFF6D45A6),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFEBDCFF),
        lightOnPrimaryContainer = Color(0xFF260059),
        lightSecondary = Color(0xFFA84C7A),
        lightOnSecondary = Color(0xFFFFFFFF),
        lightSecondaryContainer = Color(0xFFFFD8E8),
        lightOnSecondaryContainer = Color(0xFF3C0023),
        lightTertiary = Color(0xFF3E689A),
        lightOnTertiary = Color(0xFFFFFFFF),
        lightTertiaryContainer = Color(0xFFD5E4F7),
        lightOnTertiaryContainer = Color(0xFF09223E),
        darkPrimary = Color(0xFFC6A5FF),
        darkOnPrimary = Color(0xFF391270),
        darkPrimaryContainer = Color(0xFF512989),
        darkOnPrimaryContainer = Color(0xFFEBDCFF),
        darkSecondary = Color(0xFFF39AC3),
        darkOnSecondary = Color(0xFF541034),
        darkSecondaryContainer = Color(0xFF72244C),
        darkOnSecondaryContainer = Color(0xFFFFD8E8),
        darkTertiary = Color(0xFF8DBBF2),
        darkOnTertiary = Color(0xFF0E2F54),
        darkTertiaryContainer = Color(0xFF244872),
        darkOnTertiaryContainer = Color(0xFFD5E4F7)
    ),
    AMBER_BRONZE(
        displayName = "琥珀松烟",
        lightPrimary = Color(0xFFB3541E),
        lightOnPrimary = Color(0xFFFFFFFF),
        lightPrimaryContainer = Color(0xFFFFDBCA),
        lightOnPrimaryContainer = Color(0xFF3A1200),
        lightSecondary = Color(0xFF6A5D4D),
        lightOnSecondary = Color(0xFFFFFFFF),
        lightSecondaryContainer = Color(0xFFEFE4D6),
        lightOnSecondaryContainer = Color(0xFF241B10),
        lightTertiary = Color(0xFF386641),
        lightOnTertiary = Color(0xFFFFFFFF),
        lightTertiaryContainer = Color(0xFFCFE8D3),
        lightOnTertiaryContainer = Color(0xFF07210D),
        darkPrimary = Color(0xFFFFA072),
        darkOnPrimary = Color(0xFF4D1C02),
        darkPrimaryContainer = Color(0xFF75310C),
        darkOnPrimaryContainer = Color(0xFFFFDBCA),
        darkSecondary = Color(0xFFD4C5B3),
        darkOnSecondary = Color(0xFF382D21),
        darkSecondaryContainer = Color(0xFF4E4234),
        darkOnSecondaryContainer = Color(0xFFEFE4D6),
        darkTertiary = Color(0xFF8ED199),
        darkOnTertiary = Color(0xFF0E3817),
        darkTertiaryContainer = Color(0xFF214E2A),
        darkOnTertiaryContainer = Color(0xFFCFE8D3)
    )
}

val ChronosShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

fun isNightTimeByClock(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Boolean {
    return hourOfDay < 6 || hourOfDay >= 18
}

fun resolveIsDark(
    appearanceMode: AppearanceMode,
    currentHour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
): Boolean {
    return when (appearanceMode) {
        AppearanceMode.AUTO -> isNightTimeByClock(currentHour)
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
}

@Composable
fun ChronosClockTheme(
    appearanceMode: AppearanceMode = AppearanceMode.AUTO,
    accentTheme: AccentTheme = AccentTheme.VERMILION,
    currentHour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    content: @Composable () -> Unit
) {
    val useDarkTheme = resolveIsDark(appearanceMode, currentHour)

    val colorScheme = if (useDarkTheme) {
        darkColorScheme(
            primary = accentTheme.darkPrimary,
            onPrimary = accentTheme.darkOnPrimary,
            primaryContainer = accentTheme.darkPrimaryContainer,
            onPrimaryContainer = accentTheme.darkOnPrimaryContainer,
            secondary = accentTheme.darkSecondary,
            onSecondary = accentTheme.darkOnSecondary,
            secondaryContainer = accentTheme.darkSecondaryContainer,
            onSecondaryContainer = accentTheme.darkOnSecondaryContainer,
            tertiary = accentTheme.darkTertiary,
            onTertiary = accentTheme.darkOnTertiary,
            tertiaryContainer = accentTheme.darkTertiaryContainer,
            onTertiaryContainer = accentTheme.darkOnTertiaryContainer,
            background = DarkBackground,
            onBackground = DarkOnBackground,
            surface = DarkSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceVariant,
            outline = DarkOutline,
            error = DarkError
        )
    } else {
        lightColorScheme(
            primary = accentTheme.lightPrimary,
            onPrimary = accentTheme.lightOnPrimary,
            primaryContainer = accentTheme.lightPrimaryContainer,
            onPrimaryContainer = accentTheme.lightOnPrimaryContainer,
            secondary = accentTheme.lightSecondary,
            onSecondary = accentTheme.lightOnSecondary,
            secondaryContainer = accentTheme.lightSecondaryContainer,
            onSecondaryContainer = accentTheme.lightOnSecondaryContainer,
            tertiary = accentTheme.lightTertiary,
            onTertiary = accentTheme.lightOnTertiary,
            tertiaryContainer = accentTheme.lightTertiaryContainer,
            onTertiaryContainer = accentTheme.lightOnTertiaryContainer,
            background = LightBackground,
            onBackground = LightOnBackground,
            surface = LightSurface,
            onSurface = LightOnSurface,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightOnSurfaceVariant,
            outline = LightOutline,
            error = LightError
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ChronosTypography,
        shapes = ChronosShapes,
        content = content
    )
}
