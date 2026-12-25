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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neu.shiheng.JournalViewModel
import com.neu.shiheng.data.FoodDict
import com.neu.shiheng.data.Radar

@Composable
fun WaterCard(vm: JournalViewModel) {
    // 直接订阅版本快照状态：即使父级重组时跳过本函数，数值变化也能即时刷新
    vm.version
    val total = vm.todayWater()
    val goal = vm.state.waterGoal
    val shape = RoundedCornerShape(22.dp)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(WaterBg)
            .border(1.dp, Color(0xFFE1EBEA), shape)
            .padding(18.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("喝水小记", color = Color(0xFF35595C), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text("按常用的杯子，点一下记一杯", color = Color(0xFF8FA9A8), fontSize = 11.sp)
            }
            if (total > 0) {
                Text(
                    "撤销",
                    color = WaterDeep,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { vm.undoWater() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                "$total",
                color = WaterDeep,
                fontFamily = Serif,
                fontSize = 34.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 38.sp
            )
            Spacer(Modifier.width(6.dp))
            Text("ml / 今日", color = Color(0xFF8AA2A0), fontSize = 11.sp, modifier = Modifier.padding(bottom = 5.dp))
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(WaterLine)
        ) {
            Box(
                Modifier
                    .fillMaxWidth((total.toFloat() / goal).coerceIn(0f, 1f))
                    .height(8.dp)
                    .background(Color(0xFF6EA3A4))
            )
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            vm.state.cups.forEach { cup ->
                val pill = RoundedCornerShape(99.dp)
                Row(
                    Modifier
                        .clip(pill)
                        .background(Color(0xFFF8FBF9))
                        .border(1.dp, Color(0xFFD8E6E3), pill)
                        .clickable { vm.addWater(cup) }
                        .padding(horizontal = 11.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("＋ ${cup.name}", color = Color(0xFF527D7E), fontSize = 11.sp)
                    Spacer(Modifier.width(4.dp))
                    Text("${cup.ml}ml", color = Color(0xFF87A5A4), fontSize = 10.sp)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("参考目标 $goal ml，按自己的节奏来就好。", color = Color(0xFF93AAA8), fontSize = 10.sp)
    }
}

/** 小习惯打卡：独立于营养画像，只做行为记录 */
@Composable
fun HabitCard(vm: JournalViewModel, onManage: () -> Unit = {}) {
    vm.version
    val habits = vm.state.habits
    if (habits.isEmpty()) return
    AppCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CardTitle("最近的小习惯", "点一下就算做到啦")
            }
            Text(
                "管理",
                color = MainDeep,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(99.dp))
                    .clickable(onClick = onManage)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            habits.forEach { h ->
                val done = vm.isHabitDoneToday(h.id)
                val shape = RoundedCornerShape(13.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(if (done) Color(0xFFF1F5EC) else SoftRow)
                        .clickable { vm.toggleHabitToday(h.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(if (done) MainSoft else Color.White)
                            .border(1.dp, if (done) Main else Color(0xFFD8DED2), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (done) Text("✓", color = MainDeep, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        h.name,
                        color = if (done) Color(0xFF3F5A45) else Color(0xFF63735F),
                        fontSize = 12.sp,
                        fontWeight = if (done) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f)
                    )
                    if (done) Text("今天做到了", color = Color(0xFF7E9A82), fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
fun RadarCard(vm: JournalViewModel) {
    vm.version
    val result: Radar.Result = vm.radar()
    val day = vm.today()
    var showSensory by remember { mutableStateOf(false) }

    AppCard {
        CardTitle("今天的饮食画像", "0–5 级，越均衡越靠外")
        Spacer(Modifier.height(4.dp))
        RadarChart(result.scores)
        Spacer(Modifier.height(6.dp))
        Radar.axes.forEach { (key, label) ->
            val v = result.scores[key]
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = Color(0xFF556452), fontSize = 11.sp, modifier = Modifier.width(72.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color(0xFFEFF1EA))
                ) {
                    if (v != null) {
                        Box(
                            Modifier
                                .fillMaxWidth((v / 5f).coerceIn(0f, 1f))
                                .height(5.dp)
                                .background(Color(0xFF91AA88))
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (v == null) "—" else "$v",
                    color = if (v == null) Faint else Color(0xFF4C6A52),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(16.dp)
                )
            }
        }
        if (result.confidence != "high") {
            Spacer(Modifier.height(6.dp))
            Text(
                if (result.confidence == "low") "记录还不多，画像先看个大概。"
                else "有些份量是按常规估的，点开账本可以改。",
                color = Faint,
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        val sensoryText = if (day.sensory.isEmpty()) "还没记" else day.sensory.values.joinToString("、")
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { showSensory = !showSensory }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "口感：$sensoryText",
                color = Sub,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(if (showSensory) "收起" else "记一下", color = MainDeep, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        if (showSensory) {
            FoodDict.sensoryDef.forEach { (key, def) ->
                Text(def.label, color = Sub, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    def.options.forEach { opt ->
                        val active = day.sensory[key] == opt
                        ChoiceChip(
                            opt,
                            selected = active,
                            onClick = { vm.setSensory(key, if (active) null else opt) },
                            small = true
                        )
                    }
                }
            }
        }
    }
}
