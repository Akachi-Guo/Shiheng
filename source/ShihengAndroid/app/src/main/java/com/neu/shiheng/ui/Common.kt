@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.neu.shiheng.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val MealSlots = listOf(
    com.neu.shiheng.data.Meal.BREAKFAST,
    com.neu.shiheng.data.Meal.LUNCH,
    com.neu.shiheng.data.Meal.DINNER,
    com.neu.shiheng.data.Meal.SNACK
)

val MealEmoji = mapOf(
    com.neu.shiheng.data.Meal.BREAKFAST to "☀️",
    com.neu.shiheng.data.Meal.LUNCH to "🍚",
    com.neu.shiheng.data.Meal.DINNER to "🌙",
    com.neu.shiheng.data.Meal.SNACK to "🍐",
    com.neu.shiheng.data.Meal.UNKNOWN to "🍽️"
)

/** 统一的纸感圆角卡片 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    color: Color = Card,
    borderColor: Color = Line,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(color)
            .border(1.dp, borderColor, RoundedCornerShape(22.dp))
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun CardTitle(text: String, hint: String? = null) {
    Text(text, color = Color(0xFF354B39), fontSize = 15.sp, fontWeight = FontWeight.Bold)
    if (hint != null) {
        Text(hint, color = Faint, fontSize = 11.sp, lineHeight = 16.sp)
    }
}

/** 圆角胶囊选项 */
@Composable
fun ChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    small: Boolean = false
) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (selected) Color(0xFFEAF1E7) else WarmRow)
            .border(1.dp, if (selected) Color(0xFF9EB69A) else Color(0xFFE2E8DE), shape)
            .clickable(onClick = onClick)
            .padding(
                horizontal = if (small) 9.dp else 12.dp,
                vertical = if (small) 5.dp else 7.dp
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = if (selected) Color(0xFF46664B) else Color(0xFF738071),
            fontSize = if (small) 10.sp else 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

/** 主按钮：柔和墨绿胶囊 */
@Composable
fun PrimaryPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (enabled) MainBtn else MainBtn.copy(alpha = 0.4f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** 次按钮：纸白底细边框胶囊 */
@Composable
fun SoftPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    bg: Color = Paper,
    borderColor: Color = Color(0xFFDFE5DC),
    textColor: Color = Color(0xFF63765F)
) {
    val shape = RoundedCornerShape(99.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (enabled) bg else bg.copy(alpha = 0.5f))
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) textColor else Faint, fontSize = 12.sp, maxLines = 1)
    }
}

/** 警示按钮：浅陶土色 */
@Composable
fun DangerPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    SoftPill(
        text = text,
        onClick = onClick,
        modifier = modifier,
        bg = Color(0xFFFFF8F4),
        borderColor = Color(0xFFEFD7CC),
        textColor = Color(0xFFA86F57)
    )
}

/** 小标签 */
@Composable
fun TagChip(text: String, bg: Color = Color(0xFFF0F2EB), fg: Color = Color(0xFF71806F)) {
    Box(
        Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(text, color = fg, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
fun warmFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Color(0xFF9BB39A),
    unfocusedBorderColor = FieldLine,
    disabledBorderColor = FieldLine,
    focusedContainerColor = FieldBg,
    unfocusedContainerColor = FieldBg,
    disabledContainerColor = FieldBg,
    cursorColor = MainDeep,
    focusedLabelColor = MainDeep,
    unfocusedLabelColor = Sub,
    focusedTextColor = Ink,
    unfocusedTextColor = Ink,
    focusedPlaceholderColor = Faint,
    unfocusedPlaceholderColor = Faint
)

val WarmFieldStyle = TextStyle(fontSize = 13.sp, color = Ink)
