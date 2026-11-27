package com.zengzhihui.findit.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ══════════════════════════════════════════════════════════
//  Claude 配色：象牙白纸感底 + 珊瑚陶土橙。
//  整套色值只在这个文件里定义，换肤只改这一处。
// ══════════════════════════════════════════════════════════

// —— 基础层 ——
val Bg = Color(0xFFF0EEE6)          // 页面底色（象牙白）
val Surface = Color(0xFFFAF9F5)     // 卡片
val FieldBg = Color(0xFFFDFCF9)     // 输入框 / 图片区（近白但不刺眼）
val ChipBg = Color(0xFFEDEAE1)      // 小圆钮、次要按钮

// —— 文字 ——
val Ink = Color(0xFF191919)         // 正文，接近纯黑但柔和
val Ink2 = Color(0xFF6F6D66)        // 次要
val Ink3 = Color(0xFFA5A29A)        // 占位、禁用

// —— 分隔 ——
val Line = Color(0xFFE4E1D8)
val DashedBorder = Color(0xFFCFC9BC)

// —— 主色 ——
val Accent = Color(0xFFD97757)      // Claude 珊瑚橙
val AccentDark = Color(0xFFB95F3F)
val AccentSoft = Color(0xFFF6E5DC)
val OnAccent = Color(0xFFFFFDFB)

// —— 危险操作 ——
val Danger = Color(0xFFB3382C)
val DangerSoft = Color(0xFFF8E4E0)
val OnDanger = Color(0xFFFFF7F5)

// —— 其它 ——
val HighlightBg = Color(0xFFF3D6C6) // 搜索命中
val DisabledBg = Color(0xFFE7E4DB)
val DragHandle = Color(0xFFDAD5C8)
val Scrim = Color(0x66191919)

private val ClaudeScheme = lightColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    primaryContainer = AccentSoft,
    onPrimaryContainer = Color(0xFF6B3220),
    secondary = AccentDark,
    onSecondary = OnAccent,
    background = Bg,
    onBackground = Ink,
    surface = Surface,
    onSurface = Ink,
    surfaceVariant = ChipBg,
    onSurfaceVariant = Ink2,
    outline = Line,
    outlineVariant = Color(0xFFEFECE4),
    error = Danger,
    onError = OnDanger,
    errorContainer = DangerSoft,
    onErrorContainer = Color(0xFF5F1C15)
)

@Composable
fun FindItTheme(content: @Composable () -> Unit) {
    // 只做浅色一套，系统切深色时也保持同样观感，避免配色跑偏
    MaterialTheme(
        colorScheme = ClaudeScheme,
        typography = Typography(),
        content = content
    )
}
