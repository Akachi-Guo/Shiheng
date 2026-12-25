@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.neu.shiheng.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.neu.shiheng.JournalViewModel
import com.neu.shiheng.R
import com.neu.shiheng.data.Cup
import com.neu.shiheng.llm.LlmManager

@Composable
fun SettingsScreen(vm: JournalViewModel) {
    vm.version
    val context = LocalContext.current
    var habitText by remember { mutableStateOf("") }
    var cupName by remember { mutableStateOf("") }
    var cupMl by remember { mutableStateOf("300") }
    var customGoal by remember { mutableStateOf(vm.state.waterGoal.toString()) }
    var dataMsg by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmSample by remember { mutableStateOf(false) }
    var editingCup by remember { mutableStateOf<Cup?>(null) }

    fun writeToUri(uri: Uri, text: String, okMsg: String) {
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("无法打开输出文件")
        }.isSuccess
        dataMsg = if (ok) okMsg else "导出失败：这个位置写不进去，换个目录再试一次。"
    }

    fun importFromUri(uri: Uri) {
        val result = runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = CharArray(8192)
                val sb = StringBuilder()
                val reader = input.reader(Charsets.UTF_8)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    sb.append(buf, 0, n)
                    if (sb.length > 2_000_000) error("文件超过 2MB 上限")
                }
                sb.toString()
            } ?: error("无法读取所选文件")
            vm.importJsonText(text).getOrThrow()
        }
        dataMsg = if (result.isSuccess) {
            vm.lastNotice.ifBlank { "已从备份恢复。" }
        } else {
            "恢复失败：${result.exceptionOrNull()?.message ?: "文件格式不正确"}，原有记录没有动。"
        }
    }

    val createJson = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) writeToUri(uri, vm.exportJsonText(), "已导出备份文件。") }

    val createCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri -> if (uri != null) writeToUri(uri, vm.exportCsvText(), "已导出表格文件，可用 Excel 打开。") }

    val openJson = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) importFromUri(uri) }

    val openModel = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) vm.importModel(uri) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 26.dp)
    ) {
        Text(
            "让账本更像你的。",
            color = Color(0xFF2F4234),
            fontFamily = Serif,
            fontSize = 25.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text("只留真正有用的设置，其他都保持简单。", color = Sub, fontSize = 12.sp)
        Spacer(Modifier.height(14.dp))

        // 饮食目标与饮水
        AppCard {
            CardTitle("我的饮食目标", "换个观察角度，以前的记录不会变")
            Spacer(Modifier.height(10.dp))
            val modes = listOf(
                "balance" to "日常均衡",
                "weight" to "体重管理",
                "glucose" to "血糖友好",
                "light" to "清淡饮食"
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                modes.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (key, label) ->
                            val selected = vm.state.mode == key
                            val shape = RoundedCornerShape(14.dp)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .clip(shape)
                                    .background(if (selected) Color(0xFFEAF1E7) else WarmRow)
                                    .border(1.dp, if (selected) Color(0xFF9EB69A) else Color(0xFFE2E8DE), shape)
                                    .clickable { vm.setMode(key) }
                                    .padding(vertical = 11.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    color = if (selected) Color(0xFF46664B) else Color(0xFF738071),
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("饮水参考目标", color = Color(0xFF566A55), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(7.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                listOf(1200, 1500, 1700, 2000).forEach { g ->
                    ChoiceChip(
                        "$g ml",
                        selected = vm.state.waterGoal == g,
                        onClick = { vm.setWaterGoal(g); customGoal = g.toString() }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customGoal,
                    onValueChange = { customGoal = it.filter { c -> c.isDigit() }.take(4) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("自定义 300–5000", fontSize = 12.sp, color = Faint) },
                    shape = RoundedCornerShape(14.dp),
                    colors = warmFieldColors(),
                    textStyle = WarmFieldStyle
                )
                Spacer(Modifier.width(8.dp))
                SoftPill("设定", onClick = {
                    val v = customGoal.toIntOrNull()
                    if (v != null) {
                        vm.setWaterGoal(v)
                        dataMsg = "饮水目标改成 ${v.coerceIn(300, 5000)} ml 了。"
                    }
                })
            }
        }

        Spacer(Modifier.height(14.dp))

        // 常用杯具
        AppCard {
            CardTitle("常用杯具", "改容量只影响以后的记录")
            Spacer(Modifier.height(6.dp))
            vm.state.cups.forEach { c ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(c.name, color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Text("${c.ml} ml", color = Sub, fontSize = 12.sp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "改",
                        color = MainDeep,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(99.dp))
                            .clickable { editingCup = c }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                    if (vm.state.cups.size > 1) {
                        Text(
                            "删",
                            color = Color(0xFFA9958A),
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .clickable { vm.removeCup(c.id) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = cupName,
                    onValueChange = { if (it.length <= 12) cupName = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("新杯子", fontSize = 12.sp, color = Faint) },
                    shape = RoundedCornerShape(14.dp),
                    colors = warmFieldColors(),
                    textStyle = WarmFieldStyle
                )
                Spacer(Modifier.width(6.dp))
                OutlinedTextField(
                    value = cupMl,
                    onValueChange = { cupMl = it.filter { c -> c.isDigit() }.take(4) },
                    modifier = Modifier.width(72.dp),
                    singleLine = true,
                    placeholder = { Text("毫升", fontSize = 12.sp, color = Faint) },
                    shape = RoundedCornerShape(14.dp),
                    colors = warmFieldColors(),
                    textStyle = WarmFieldStyle
                )
                Spacer(Modifier.width(6.dp))
                SoftPill("添加", onClick = {
                    if (cupName.isNotBlank() && vm.state.cups.size < 10) {
                        vm.addCup(cupName, cupMl.toIntOrNull()?.coerceIn(10, 3000) ?: 300)
                        cupName = ""; cupMl = "300"
                    }
                })
            }
            if (vm.state.cups.size >= 10) {
                Spacer(Modifier.height(4.dp))
                Text("最多放 10 个杯子。", color = Faint, fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(14.dp))

        // 小习惯
        AppCard {
            CardTitle("我的小习惯", "在“今日”页点一下就能打卡")
            Spacer(Modifier.height(6.dp))
            if (vm.state.habits.isEmpty()) {
                Text("还没有习惯，写一个想坚持的小事吧。", color = Faint, fontSize = 11.sp)
            } else {
                vm.state.habits.forEach { h ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(h.name, color = Ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        Text(
                            "移除",
                            color = Color(0xFFA9958A),
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(99.dp))
                                .clickable { vm.removeHabit(h.id) }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = habitText,
                    onValueChange = { if (it.length <= 20) habitText = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("比如：少喝奶茶、按时吃早餐", fontSize = 12.sp, color = Faint) },
                    shape = RoundedCornerShape(14.dp),
                    colors = warmFieldColors(),
                    textStyle = WarmFieldStyle
                )
                Spacer(Modifier.width(6.dp))
                SoftPill("添加", onClick = {
                    if (habitText.isNotBlank() && vm.state.habits.size < 20) {
                        vm.addHabit(habitText); habitText = ""
                    }
                })
            }
        }

        Spacer(Modifier.height(14.dp))

        // 数据与备份
        AppCard {
            CardTitle("数据与备份", "记录只在这台手机里，导出就是一份备份")
            Spacer(Modifier.height(8.dp))
            val dayCount = vm.state.journals.count { it.value.foods.isNotEmpty() || it.value.waterEvents.isNotEmpty() }
            val foodCount = vm.state.journals.values.sumOf { it.foods.size }
            Text(
                (if (vm.state.isSample) "示例账本" else "我的账本") + " · 记了 $dayCount 天 · $foodCount 条食物",
                color = Color(0xFF4C6A52),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftPill("导出备份", onClick = { createJson.launch(vm.suggestedExportName("backup", "json")) })
                SoftPill("导出表格", onClick = { createCsv.launch(vm.suggestedExportName("records", "csv")) })
                SoftPill("恢复备份", onClick = { openJson.launch(arrayOf("application/json", "text/plain", "*/*")) })
                SoftPill("示例数据", onClick = { confirmSample = true })
                DangerPill("清空记录", onClick = { confirmClear = true })
            }
            if (dataMsg.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    dataMsg,
                    color = if (dataMsg.startsWith("恢复失败") || dataMsg.startsWith("导出失败")) Warn else MainDeep,
                    fontSize = 11.sp,
                    lineHeight = 17.sp
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // 关于
        AppCard {
            val modelStatus by vm.llm.status.collectAsState()
            val modelText = when (modelStatus) {
                LlmManager.Status.READY -> "端侧模型已就绪"
                LlmManager.Status.LOADING -> "端侧模型加载中…"
                LlmManager.Status.ERROR -> "端侧模型没加载成，继续用本地规则"
                else -> "本地规则引擎"
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.brand_logo),
                    contentDescription = null,
                    modifier = Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        "食衡",
                        color = Color(0xFF354B39),
                        fontFamily = Serif,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp
                    )
                    Text("${com.neu.shiheng.BuildConfig.VERSION_NAME} · $modelText", color = Sub, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            SoftPill(
                text = if (vm.modelImporting) "模型导入中…" else "导入端侧模型（可选）",
                onClick = { openModel.launch(arrayOf("*/*")) },
                enabled = !vm.modelImporting
            )
            if (vm.modelMsg.isNotBlank()) {
                val shownMsg = when {
                    vm.modelMsg.startsWith("模型已导入") && modelStatus == LlmManager.Status.READY -> "端侧小模型已就绪，记一餐时会先请它理解你的话。"
                    vm.modelMsg.startsWith("模型已导入") && modelStatus == LlmManager.Status.ERROR -> "模型没加载成功，已自动改用本地词库，功能照常。"
                    vm.modelMsg.startsWith("模型已导入") && modelStatus != LlmManager.Status.LOADING -> "模型已导入，正在加载…"
                    else -> vm.modelMsg
                }
                val isError = vm.modelMsg.startsWith("模型导入失败") || shownMsg.startsWith("模型没加载")
                Spacer(Modifier.height(6.dp))
                Text(shownMsg, color = if (isError) Warn else Sub, fontSize = 11.sp, lineHeight = 17.sp)
            } else if (modelStatus != LlmManager.Status.READY && modelStatus != LlmManager.Status.LOADING) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "可选的小模型（约 600MB，自行准备 .litertlm 文件，如 Qwen3-0.6B）。导入后记一餐时会先用它理解你的话（一句通常几秒到几十秒），认不出的长尾菜名也能记；不导入也能用本地词库记录。",
                    color = Faint,
                    fontSize = 11.sp,
                    lineHeight = 17.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "不联网、无账号、无广告，记录只留在这台手机。它是个饮食小账本，不替代医生或营养师的意见。",
                color = Faint,
                fontSize = 11.sp,
                lineHeight = 17.sp
            )
        }
    }

    editingCup?.let { cup ->
        var name by remember(cup.id) { mutableStateOf(cup.name) }
        var mlText by remember(cup.id) { mutableStateOf(cup.ml.toString()) }
        Dialog(
            onDismissRequest = { editingCup = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 26.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Paper)
                    .border(1.dp, Line, RoundedCornerShape(22.dp))
                    .padding(20.dp)
            ) {
                Text(
                    "改一下这个杯子",
                    color = Color(0xFF3D5D42),
                    fontFamily = Serif,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 12) name = it },
                    label = { Text("名字", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = warmFieldColors(),
                    textStyle = WarmFieldStyle
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = mlText,
                    onValueChange = { mlText = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("容量（毫升）", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = warmFieldColors(),
                    textStyle = WarmFieldStyle
                )
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (vm.state.cups.size > 1) {
                        DangerPill("删除", onClick = { vm.removeCup(cup.id); editingCup = null })
                        Spacer(Modifier.width(8.dp))
                    }
                    PrimaryPill(
                        text = "保存",
                        onClick = {
                            vm.updateCup(cup.id, name, mlText.toIntOrNull() ?: cup.ml)
                            editingCup = null
                        },
                        enabled = name.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = Paper,
            title = { Text("清空所有记录？", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "清空后不能恢复，建议先导出备份。杯子和习惯会留着。",
                    color = Sub, fontSize = 13.sp, lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; vm.clearAll(); dataMsg = "记录已清空。" }) {
                    Text("清空", color = Color(0xFFA86F57), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消", color = Sub) } }
        )
    }

    if (confirmSample) {
        AlertDialog(
            onDismissRequest = { confirmSample = false },
            containerColor = Paper,
            title = {
                Text(
                    if (vm.state.isSample) "恢复示例数据？" else "换成示例账本？",
                    color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    if (vm.state.isSample) {
                        "现在的示例内容会恢复成初始的 7 天样子。"
                    } else {
                        "会暂时换成 7 天示例账本，你现在的记录会被覆盖。想保留的话先导出备份；点首页「开始记我的」就能回到空白账本。"
                    },
                    color = Sub, fontSize = 13.sp, lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val wasSample = vm.state.isSample
                    confirmSample = false
                    vm.loadSample()
                    dataMsg = if (wasSample) "已恢复 7 天示例数据。" else "已载入示例账本，点首页「开始记我的」可回到空白账本。"
                }) {
                    Text(if (vm.state.isSample) "恢复" else "换一换", color = MainDeep, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { confirmSample = false }) { Text("取消", color = Sub) } }
        )
    }
}
