@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.neu.shiheng.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.neu.shiheng.JournalViewModel
import com.neu.shiheng.data.Cat
import com.neu.shiheng.data.DayJournal
import com.neu.shiheng.data.FoodItem
import com.neu.shiheng.data.Level
import com.neu.shiheng.data.Meal
import java.util.Calendar

private data class ModeInfo(val label: String, val title: String, val note: String, val emoji: String)

private val Modes = listOf(
    "balance" to ModeInfo("日常均衡", "今天，也好好吃饭。", "不用精确到每一口，记下来就很好。", "🥗"),
    "weight" to ModeInfo("体重管理", "关注习惯，不必苛求数字。", "留意零食和含糖饮料，用小的调整代替硬撑。", "🍽️"),
    "glucose" to ModeInfo("血糖友好", "让每一餐搭配得更从容。", "留意含糖饮料、主食和进餐规律，慢慢来。", "🌾"),
    "light" to ModeInfo("清淡饮食", "给餐桌多一点清爽。", "留意偏咸、偏油和加工食品，找到舒服的节奏。", "🥬")
)

@Composable
fun TodayScreen(vm: JournalViewModel, onOpenSettings: () -> Unit = {}) {
    vm.version
    var sheetMeal by remember { mutableStateOf<Meal?>(null) }
    var editingFood by remember { mutableStateOf<FoodItem?>(null) }
    var addForMeal by remember { mutableStateOf<Meal?>(null) }
    val day = vm.today()
    val modeInfo = Modes.firstOrNull { it.first == vm.state.mode }?.second ?: Modes[0].second

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 26.dp)
    ) {
        HeroBanner(modeInfo)
        Spacer(Modifier.height(12.dp))
        ModeSwitcher(vm.state.mode) { vm.setMode(it) }
        if (vm.state.isSample) {
            Spacer(Modifier.height(10.dp))
            DemoNotice(onStart = { vm.clearAll() })
        }
        Spacer(Modifier.height(14.dp))
        StatRow(vm, day)
        Spacer(Modifier.height(14.dp))
        LedgerCard(day, onOpenMeal = { sheetMeal = it }, onAddMeal = { sheetMeal = guessMeal() })
        Spacer(Modifier.height(14.dp))
        InsightCard(buildInsight(vm, day), modeInfo.label)
        Spacer(Modifier.height(14.dp))
        WaterCard(vm)
        Spacer(Modifier.height(14.dp))
        HabitCard(vm, onManage = onOpenSettings)
        Spacer(Modifier.height(14.dp))
        RadarCard(vm)
        Spacer(Modifier.height(6.dp))
    }

    sheetMeal?.let { meal ->
        MealSheet(
            vm = vm,
            initialMeal = meal,
            onDismiss = { sheetMeal = null; vm.clearNotice() },
            onEdit = { editingFood = it },
            onManualAdd = { addForMeal = it }
        )
    }

    editingFood?.let { food ->
        FoodEditDialog(
            title = "改一下这条",
            initial = food,
            presetMeal = if (food.meal == Meal.UNKNOWN) guessMeal() else food.meal,
            onDismiss = { editingFood = null },
            onConfirm = { name, cat, method, meal, level ->
                vm.updateFood(food.id, name, cat, method, meal, level)
                editingFood = null
            },
            onDelete = {
                vm.deleteFood(food.id)
                editingFood = null
            }
        )
    }

    addForMeal?.let { meal ->
        FoodEditDialog(
            title = "给${meal.label}加一条",
            initial = null,
            presetMeal = meal,
            onDismiss = { addForMeal = null },
            onConfirm = { name, cat, method, chosenMeal, level ->
                vm.addManual(name, cat, chosenMeal, level, method)
                addForMeal = null
            }
        )
    }
}

@Composable
private fun HeroBanner(info: ModeInfo) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(HeroBg)
            .drawBehind {
                drawCircle(
                    color = Color.White.copy(alpha = 0.30f),
                    radius = 92.dp.toPx(),
                    center = Offset(size.width - 38.dp.toPx(), -46.dp.toPx())
                )
            }
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("今天的小提醒", color = Color(0xFF71866E), fontSize = 10.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    info.title,
                    color = Color(0xFF314B37),
                    fontFamily = Serif,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 31.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(info.note, color = Color(0xFF70806F), fontSize = 12.sp, lineHeight = 18.sp)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFBFAF4))
                    .border(7.dp, Color(0xFFF4F0E5), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(info.emoji, fontSize = 32.sp)
            }
        }
    }
}

@Composable
private fun ModeSwitcher(current: String, onPick: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(99.dp))
            .background(Color(0xFFEEEFE8))
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Modes.forEach { (key, info) ->
            val active = current == key
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(99.dp))
                    .background(if (active) Paper else Color.Transparent)
                    .clickable { onPick(key) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    info.label,
                    color = if (active) MainDeep else Color(0xFF788476),
                    fontSize = 11.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DemoNotice(onStart: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFF3F1E6))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "现在看的是 7 天示例账本，不是你的记录。",
            color = Color(0xFF8E886F),
            fontSize = 11.sp,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "开始记我的",
            color = MainDeep,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .clip(RoundedCornerShape(99.dp))
                .clickable(onClick = onStart)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun StatRow(vm: JournalViewModel, day: DayJournal) {
    val mealsDone = MealSlots.count { m -> day.foods.any { it.meal == m } }
    val catCount = day.foods.map { it.cat }.toSet().size
    val water = vm.todayWater()
    val goal = vm.state.waterGoal

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatCard(
            modifier = Modifier.weight(1f),
            label = "已记餐次",
            emoji = "☀️",
            value = "$mealsDone / 4",
            foot = "四餐里记了几餐"
        )
        // 白水
        Column(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(WaterBg)
                .border(1.dp, Color(0xFFE1EBEA), RoundedCornerShape(18.dp))
                .padding(horizontal = 11.dp, vertical = 13.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("白水", color = Color(0xFF5B8588), fontSize = 10.sp, maxLines = 1)
                Text("💧", fontSize = 12.sp)
            }
            Spacer(Modifier.height(7.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text("$water", color = WaterDeep, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Spacer(Modifier.width(2.dp))
                Text("ml", color = Color(0xFF7FA3A5), fontSize = 10.sp, modifier = Modifier.padding(bottom = 3.dp))
            }
            Spacer(Modifier.height(5.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(WaterLine)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth((water.toFloat() / goal).coerceIn(0f, 1f))
                        .height(5.dp)
                        .background(Color(0xFF6EA3A4))
                )
            }
            Spacer(Modifier.height(5.dp))
            Text("目标 $goal", color = Color(0xFF8FA9A8), fontSize = 9.sp, maxLines = 1)
        }
        StatCard(
            modifier = Modifier.weight(1f),
            label = "食物类别",
            emoji = "✳️",
            value = "$catCount 种",
            foot = "今天记到的"
        )
    }
}

@Composable
private fun StatCard(
    modifier: Modifier,
    label: String,
    emoji: String,
    value: String,
    foot: String
) {
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Card)
            .border(1.dp, Line, RoundedCornerShape(18.dp))
            .padding(horizontal = 11.dp, vertical = 13.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color(0xFF8B9689), fontSize = 10.sp, maxLines = 1)
            Text(emoji, fontSize = 12.sp)
        }
        Spacer(Modifier.height(7.dp))
        Text(value, color = Color(0xFF3E6147), fontSize = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(foot, color = Color(0xFF9AA397), fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun LedgerCard(day: DayJournal, onOpenMeal: (Meal) -> Unit, onAddMeal: () -> Unit) {
    AppCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardTitle("今天的饮食账本", "点开一餐，能看到吃了什么")
            }
            Text(
                "＋ 记一餐",
                color = MainDeep,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .clickable(onClick = onAddMeal)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MealSlots.forEach { meal ->
                MealRow(meal, day.foods.filter { it.meal == meal }) { onOpenMeal(meal) }
            }
            val others = day.foods.filter { it.meal == Meal.UNKNOWN }
            if (others.isNotEmpty()) {
                MealRow(Meal.UNKNOWN, others) { onOpenMeal(Meal.UNKNOWN) }
            }
        }
    }
}

@Composable
private fun MealRow(meal: Meal, foods: List<FoodItem>, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(WarmRow)
            .border(1.dp, Color(0xFFEEF0E9), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(Color(0xFFF1EEE3)),
            contentAlignment = Alignment.Center
        ) {
            Text(MealEmoji[meal] ?: "🍽️", fontSize = 18.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(meal.label, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text(
                mealSummary(foods),
                color = Color(0xFF909B8E),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        if (foods.isEmpty()) {
            Text("去记录 ›", color = Color(0xFF9AA396), fontSize = 11.sp)
        } else {
            Box(
                Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color(0xFFEDF3E9))
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text("已记录", color = Color(0xFF628069), fontSize = 10.sp)
            }
        }
    }
}

private fun mealSummary(foods: List<FoodItem>): String {
    if (foods.isEmpty()) return "还没记，点开写一句"
    return foods.joinToString("、") { f ->
        if (f.method.isNotBlank()) "${f.name}·${f.method}" else "${f.name}·${f.level.label}"
    }
}

private data class Insight(val title: String, val body: String, val hint: String)

private fun buildInsight(vm: JournalViewModel, day: DayJournal): Insight {
    val foods = day.foods
    val water = vm.todayWater()
    val goal = vm.state.waterGoal
    if (foods.isEmpty()) {
        val body = if (water > 0) {
            "白水已经记了 $water ml。吃了什么也随手记一笔吧。"
        } else {
            "吃了什么随手记一笔，不用称重，也不用精确到每一口。"
        }
        return Insight("今天想吃什么？", body, "先记下第一餐")
    }
    val sweetDrink = foods.any {
        it.cat == Cat.DRINK && listOf("奶茶", "果汁", "可乐", "汽水", "含糖").any { k -> it.name.contains(k) }
    } || day.sensory["sweet"] in listOf("偏甜", "很甜")
    val hasFruit = foods.any { it.cat == Cat.FRUIT }
    var title: String
    var body: String
    var hint: String
    when {
        sweetDrink -> {
            title = "含糖饮品今天出场了"
            body = "喝一杯没关系，下一杯换成白水或无糖茶也不错。"
            hint = "下一杯换白水试试"
        }
        hasFruit -> {
            title = "今天的搭配挺不错"
            body = "已经记到水果和正餐，照自己的节奏来就好。"
            hint = "保持这个节奏"
        }
        else -> {
            title = "给餐桌添点颜色"
            body = "今天的记录里还没看到水果，下一餐或加餐加一份新鲜水果吧。"
            hint = "下一餐加份水果"
        }
    }
    if (water < goal / 2) {
        body += "白水也还可以再补几口。"
        if (hint == "保持这个节奏") hint = "顺手再喝几口水"
    }
    return Insight(title, body, hint)
}

@Composable
private fun InsightCard(insight: Insight, modeLabel: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(InsightBg)
            .border(1.dp, InsightLine, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Text(
            "🌿 今日观察 · $modeLabel",
            color = InsightLabel,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
        Spacer(Modifier.height(7.dp))
        Text(insight.title, color = InsightInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Text(insight.body, color = InsightSub, fontSize = 12.sp, lineHeight = 19.sp)
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.55f))
                .padding(horizontal = 11.dp, vertical = 9.dp)
        ) {
            Text("→ ${insight.hint}", color = Color(0xFF745F48), fontSize = 12.sp)
        }
    }
}

/** 一餐的详情：看这一餐记了什么、改条目、用一句话补记 */
@Composable
private fun MealSheet(
    vm: JournalViewModel,
    initialMeal: Meal,
    onDismiss: () -> Unit,
    onEdit: (FoodItem) -> Unit,
    onManualAdd: (Meal) -> Unit
) {
    vm.version
    var meal by remember(initialMeal) { mutableStateOf(initialMeal) }
    var input by remember { mutableStateOf("") }
    val day = vm.today()
    val foods = day.foods.filter { it.meal == meal }
    val choices = if (day.foods.any { it.meal == Meal.UNKNOWN } || meal == Meal.UNKNOWN) {
        MealSlots + Meal.UNKNOWN
    } else {
        MealSlots
    }

    LaunchedEffect(meal) { vm.clearNotice() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 20.dp)
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(Paper)
                .border(1.dp, Line, RoundedCornerShape(26.dp))
                .padding(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Color(0xFFF1EEE3)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(MealEmoji[meal] ?: "🍽️", fontSize = 19.sp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${meal.label}吃了什么",
                        color = Color(0xFF3D5D42),
                        fontFamily = Serif,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(if (foods.isEmpty()) "还没有记录" else "记了 ${foods.size} 样", color = Faint, fontSize = 11.sp)
                }
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF1F3ED))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = Color(0xFF748271), modifier = Modifier.size(17.dp))
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                choices.forEach { m ->
                    ChoiceChip(m.label, selected = m == meal, onClick = { meal = m }, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                if (foods.isEmpty()) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("这一餐还没记", color = Sub, fontSize = 12.sp)
                        Spacer(Modifier.height(3.dp))
                        Text("在下面写一句，或者手动加一条", color = Faint, fontSize = 11.sp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        foods.forEach { f -> FoodRow(f) { onEdit(f) } }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = input,
                onValueChange = { if (it.length <= 200) input = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 3,
                placeholder = { Text("比如：一碗米饭、清炒菠菜和两块排骨", fontSize = 12.sp, color = Faint) },
                shape = RoundedCornerShape(16.dp),
                colors = warmFieldColors(),
                textStyle = WarmFieldStyle
            )
            if (vm.lastNotice.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                val isWarn = vm.lastNotice.startsWith("没") || vm.lastNotice.startsWith("先写")
                Text(vm.lastNotice, color = if (isWarn) Warn else MainDeep, fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                PrimaryPill(
                    text = if (vm.busy) (if (vm.llmReady()) "小模型正在认…" else "正在记…") else "记下这一餐",
                    onClick = {
                        if (!vm.busy) {
                            val text = input
                            vm.parse(text, meal) { ok -> if (ok && input == text) input = "" }
                        }
                    },
                    enabled = !vm.busy,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                SoftPill(text = "手动加一条", onClick = { onManualAdd(meal) })
            }
        }
    }
}

@Composable
private fun FoodRow(food: FoodItem, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFFFBFCF8))
            .border(1.dp, Color(0xFFEEF0E9), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(CatColors[food.cat] ?: Main)
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(food.name, color = Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            val meta = buildString {
                append(food.cat.label)
                if (food.method.isNotBlank()) append(" · ").append(food.method)
                append(" · ").append(food.level.label)
            }
            Text(meta, color = Sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("编辑", color = MainDeep, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

private fun guessMeal(): Meal {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h in 5..9 -> Meal.BREAKFAST
        h in 10..13 -> Meal.LUNCH
        h in 14..16 -> Meal.SNACK
        else -> Meal.DINNER
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        color = Color(0xFF566A55),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

/** 添加 / 编辑共用对话框：只改食物事实，不改分数 */
@Composable
private fun FoodEditDialog(
    title: String,
    initial: FoodItem?,
    presetMeal: Meal,
    onDismiss: () -> Unit,
    onConfirm: (String, Cat, String, Meal, Level) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var method by remember { mutableStateOf(initial?.method ?: "") }
    var cat by remember { mutableStateOf(initial?.cat ?: Cat.VEG) }
    var meal by remember { mutableStateOf(presetMeal) }
    var level by remember { mutableStateOf(initial?.level ?: Level.NORMAL) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 24.dp)
                .heightIn(max = 600.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Paper)
                .border(1.dp, Line, RoundedCornerShape(24.dp))
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
        ) {
            Text(
                title,
                color = Color(0xFF3D5D42),
                fontFamily = Serif,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 20) name = it },
                label = { Text("叫什么", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = warmFieldColors(),
                textStyle = WarmFieldStyle
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = method,
                onValueChange = { if (it.length <= 6) method = it },
                label = { Text("怎么做的（选填，如红烧、清蒸）", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = warmFieldColors(),
                textStyle = WarmFieldStyle
            )
            Spacer(Modifier.height(14.dp))
            FieldLabel("是哪一类")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Cat.entries.forEach { c ->
                    ChoiceChip("${CatEmoji[c] ?: ""} ${c.label}", selected = cat == c, onClick = { cat = c }, small = true)
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel("哪一餐")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MealSlots.forEach { m ->
                    ChoiceChip(m.label, selected = meal == m, onClick = { meal = m }, small = true)
                }
            }
            Spacer(Modifier.height(14.dp))
            FieldLabel("吃了多少")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Level.entries.forEach { l ->
                    ChoiceChip(l.label, selected = level == l, onClick = { level = l }, small = true)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onDelete != null) {
                    DangerPill("删除这条", onClick = onDelete)
                    Spacer(Modifier.width(8.dp))
                }
                PrimaryPill(
                    text = "保存",
                    onClick = { if (name.isNotBlank()) onConfirm(name.trim(), cat, method.trim(), meal, level) },
                    enabled = name.isNotBlank(),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(2.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(99.dp))
                    .clickable(onClick = onDismiss)
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("取消", color = Sub, fontSize = 12.sp)
            }
        }
    }
}
