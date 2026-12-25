package com.neu.shiheng

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.neu.shiheng.data.LocalParser
import com.neu.shiheng.llm.LlmManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** 仅 debug 构建：在模拟器/真机上用真实模型跑一组句子，把识别结果打到 logcat（tag: SH_EVAL） */
class LlmEvalActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application
        lifecycleScope.launch {
            val report = withContext(Dispatchers.IO) {
                val sb = StringBuilder()
                try {
                    val manager = LlmManager(app)
                    ensureModel(manager)
                    manager.init()
                    var waited = 0
                    while (manager.status.value != LlmManager.Status.READY && waited < 180_000) {
                        delay(500); waited += 500
                    }
                    sb.appendLine("status=${manager.status.value} waited=${waited}ms")
                    if (manager.status.value == LlmManager.Status.READY) {
                        val cases = intent.getStringArrayExtra("cases") ?: DEFAULT_CASES
                        for (s in cases) {
                            val t0 = SystemClock.elapsedRealtime()
                            val (r, src) = manager.analyze(s)
                            val ms = SystemClock.elapsedRealtime() - t0
                            val foods = r.foods.joinToString("; ") {
                                "${it.name}|${it.cat}|${it.meal}|${it.method}|${it.level}|${it.confidence}"
                            }
                            val rule = LocalParser.parse(s)
                            val ruleStr = rule.foods.joinToString("; ") { "${it.name}|${it.cat}" }
                            sb.appendLine("CASE [$s]")
                            sb.appendLine("  LLM  ${ms}ms src=$src foods=[$foods] sensory=${r.sensory}")
                            sb.appendLine("  RULE foods=[$ruleStr] sensory=${rule.sensory}")
                        }
                    }
                    manager.close()
                } catch (t: Throwable) {
                    sb.appendLine("EX: ${Log.getStackTraceString(t)}")
                }
                sb.toString()
            }
            Log.i("SH_EVAL", report)
            finish()
        }
    }

    private fun ensureModel(manager: LlmManager) {
        if (manager.modelExists()) return
        val src = File(getExternalFilesDir(null), "Qwen3-0.6B.litertlm")
        if (src.exists()) {
            manager.installModel(src.inputStream())
            Log.i("SH_EVAL", "model copied, exists=${manager.modelExists()}")
        } else {
            Log.i("SH_EVAL", "no model at ${src.absolutePath}")
        }
    }

    companion object {
        private val DEFAULT_CASES = arrayOf(
            "晚上吃了黄焖鸡米饭和清炒菜心，有点咸",
            "早上一个鸡蛋灌饼配无糖豆浆，中午一碗牛肉面",
            "下午喝了半杯珍珠奶茶，吃了几块桃酥",
            "夜宵吃了烤串和啤酒，有点辣",
            "今天不太饿，只吃了一个苹果和一盒酸奶",
            "中午酸菜鱼配两碗米饭，还有一盘蒜蓉西兰花",
            "早上全麦面包、水煮蛋、美式咖啡；晚上番茄牛腩、清蒸鲈鱼和炒青菜",
            "吃了螺蛳粉，加了炸蛋和豆泡",
            "喝了一杯温水，没吃东西",
            "米饭 排骨 菠菜 苹果"
        )
    }
}
