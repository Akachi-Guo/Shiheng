package com.neu.shiheng.ui

import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

// 奶油纸感底色与柔和墨绿，取自「食衡」交互原型
val Bg = Color(0xFFF6F5EF)
val Paper = Color(0xFFFFFEFA)
val Card = Paper
val Ink = Color(0xFF28362C)
val Sub = Color(0xFF7B8679)
val Faint = Color(0xFFA0A99C)
val Line = Color(0xFFE6E8DF)
val Main = Color(0xFF66836A)
val MainDeep = Color(0xFF3F6448)
val MainSoft = Color(0xFFE6EEE3)
val MainBtn = Color(0xFF58785B)
val HeroBg = Color(0xFFE8EEE3)
val Warn = Color(0xFFD38E58)

val InsightBg = Color(0xFFFCF2E7)
val InsightLine = Color(0xFFF2E6D9)
val InsightInk = Color(0xFF765A3E)
val InsightSub = Color(0xFF8A765F)
val InsightLabel = Color(0xFF9B795A)

val Water = Color(0xFF6C9AA0)
val WaterDeep = Color(0xFF4B8188)
val WaterBg = Color(0xFFEDF4F2)
val WaterLine = Color(0xFFDCE9E7)

val SoftRow = Color(0xFFF8F9F4)
val WarmRow = Color(0xFFFBFCF8)
val FieldBg = Color(0xFFFAFBF7)
val FieldLine = Color(0xFFE2E7DE)

val Serif = FontFamily.Serif

/** 统一品牌色，避免 Material3 默认紫色控件 */
val ShihengColors = lightColorScheme(
    primary = MainBtn,
    onPrimary = Color.White,
    primaryContainer = MainSoft,
    onPrimaryContainer = MainDeep,
    secondary = Main,
    onSecondary = Color.White,
    secondaryContainer = MainSoft,
    onSecondaryContainer = MainDeep,
    background = Bg,
    onBackground = Ink,
    surface = Card,
    onSurface = Ink,
    surfaceVariant = MainSoft,
    onSurfaceVariant = Sub,
    outline = Color(0xFFC9CEC7),
    outlineVariant = Line,
    error = Color(0xFFA86F57),
    onError = Color.White
)

val CatColors = mapOf(
    com.neu.shiheng.data.Cat.GRAIN to Color(0xFFC9A063),
    com.neu.shiheng.data.Cat.VEG to Color(0xFF6F9E6A),
    com.neu.shiheng.data.Cat.FRUIT to Color(0xFFE0915A),
    com.neu.shiheng.data.Cat.MEAT to Color(0xFFC97064),
    com.neu.shiheng.data.Cat.EGG to Color(0xFFD9B85F),
    com.neu.shiheng.data.Cat.DAIRY to Color(0xFF8FB0C9),
    com.neu.shiheng.data.Cat.SOY to Color(0xFF9BB07A),
    com.neu.shiheng.data.Cat.NUTS to Color(0xFFB08D57),
    com.neu.shiheng.data.Cat.DRINK to Color(0xFFB08AC4),
    com.neu.shiheng.data.Cat.SNACK to Color(0xFFD48C8A)
)

val CatEmoji = mapOf(
    com.neu.shiheng.data.Cat.GRAIN to "🍚",
    com.neu.shiheng.data.Cat.VEG to "🥬",
    com.neu.shiheng.data.Cat.FRUIT to "🍊",
    com.neu.shiheng.data.Cat.MEAT to "🐟",
    com.neu.shiheng.data.Cat.EGG to "🥚",
    com.neu.shiheng.data.Cat.DAIRY to "🥛",
    com.neu.shiheng.data.Cat.SOY to "🫘",
    com.neu.shiheng.data.Cat.NUTS to "🥜",
    com.neu.shiheng.data.Cat.DRINK to "🫖",
    com.neu.shiheng.data.Cat.SNACK to "🍪"
)
