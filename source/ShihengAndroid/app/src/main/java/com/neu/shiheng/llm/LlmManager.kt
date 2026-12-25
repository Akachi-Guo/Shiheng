package com.neu.shiheng.llm

import android.app.Application
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ThinkingConfig
import com.neu.shiheng.BuildConfig
import com.neu.shiheng.data.LocalParser
import com.neu.shiheng.data.ModelOutput
import com.neu.shiheng.data.ParseResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * 端侧小模型管理：封装 LiteRT-LM 引擎；模型缺失、初始化失败、推理超时或输出异常时
 * 自动降级到本地规则引擎，两条路径输出同一套结构。
 *
 * 模型文件不随安装包分发（约 600MB），由用户在「我的」里导入到应用私有目录后本地加载，全程不联网。
 */
class LlmManager(private val app: Application) {

    enum class Status { NOT_LOADED, LOADING, READY, ERROR, UNAVAILABLE }

    private val modelFile: File = File(app.filesDir, "models/Qwen3-0.6B.litertlm")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var initJob: Job? = null
    private var engine: Engine? = null
    private var convConfig: ConversationConfig? = null

    private val _status = MutableStateFlow(Status.NOT_LOADED)
    val status: StateFlow<Status> = _status

    fun modelExists(): Boolean = modelFile.exists()

    fun modelPath(): String = modelFile.absolutePath

    /** 从外部流导入模型到应用私有目录（仅接受 .litertlm，限 2GB）；成功后由调用方触发 init() */
    fun installModel(input: java.io.InputStream): Boolean {
        val dir = modelFile.parentFile ?: return false
        val tmp = File(dir, "model_import.tmp")
        return try {
            dir.mkdirs()
            input.use { src ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val n = src.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_MODEL_BYTES) error("模型文件超过 2GB 上限")
                        out.write(buf, 0, n)
                    }
                }
            }
            // 体积过小显然不是合法模型文件
            if (tmp.length() < MIN_MODEL_BYTES) {
                tmp.delete(); return false
            }
            if (modelFile.exists()) modelFile.delete()
            if (!tmp.renameTo(modelFile)) {
                tmp.delete(); return false
            }
            releaseEngine()
            _status.value = Status.NOT_LOADED
            true
        } catch (e: Exception) {
            runCatching { tmp.delete() }
            false
        }
    }

    /** 后台初始化引擎，CPU 为基线；重复调用不会重复创建引擎 */
    fun init(backend: Backend = Backend.CPU()) {
        if (!modelFile.exists()) {
            _status.value = Status.UNAVAILABLE
            return
        }
        if (_status.value == Status.LOADING || _status.value == Status.READY) return
        _status.value = Status.LOADING
        initJob?.cancel()
        initJob = scope.launch {
            try {
                val config = EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = backend,
                    cacheDir = app.cacheDir.path
                )
                val e = Engine(config).also { it.initialize() }
                engine = e
                convConfig = ConversationConfig(
                    systemInstruction = Contents.of(SYSTEM_PROMPT),
                    maxOutputToken = MAX_OUTPUT_TOKENS,
                    thinkingConfig = ThinkingConfig(false)
                )
                _status.value = Status.READY
            } catch (e: Exception) {
                releaseEngine()
                _status.value = Status.ERROR
            }
        }
    }

    /**
     * 统一解析入口，返回结构化结果与实际使用的引擎来源。
     * 小模型可用时优先用它理解自然语言；推理超时/输出无法解析/什么都没认出时降级到本地规则引擎。
     */
    suspend fun analyze(text: String): Pair<ParseResult, String> {
        val eng = engine
        val cfg = convConfig
        if (_status.value == Status.READY && eng != null && cfg != null) {
            val modelResult = runCatching {
                // 超时保护：推理卡住时自动降级规则引擎，避免界面一直“正在认”
                withTimeoutOrNull(INFER_TIMEOUT_MS) {
                    // 每次请求用全新会话：避免历史累积拖慢推理或污染后续输出
                    val conv = eng.createConversation(cfg)
                    try {
                        val sb = StringBuilder()
                        conv.sendMessageAsync(buildPrompt(text)).collect { msg ->
                            sb.append(extractText(msg))
                        }
                        if (BuildConfig.DEBUG) Log.d("SH_LLM", "raw=$sb")
                        ModelOutput.parse(sb.toString(), text)
                    } finally {
                        runCatching { conv.cancelProcess() }
                        runCatching { conv.close() }
                    }
                }
            }.getOrNull()
            if (modelResult != null && modelResult.foods.isNotEmpty()) {
                return modelResult to SOURCE_LLM
            }
        }
        // 降级：本地规则引擎
        return LocalParser.parse(text) to SOURCE_RULE
    }

    private fun extractText(msg: Message): String =
        msg.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }

    private fun releaseEngine() {
        runCatching { engine?.close() }
        engine = null
        convConfig = null
    }

    fun release() {
        initJob?.cancel()
        initJob = null
        releaseEngine()
        if (_status.value != Status.UNAVAILABLE) _status.value = Status.NOT_LOADED
    }

    fun close() {
        release()
        scope.cancel()
    }

    companion object {
        const val SOURCE_LLM = "端侧模型"
        const val SOURCE_RULE = "规则引擎"

        private const val INFER_TIMEOUT_MS = 60_000L
        private const val MAX_OUTPUT_TOKENS = 768
        private const val MAX_MODEL_BYTES = 2L * 1024 * 1024 * 1024
        private const val MIN_MODEL_BYTES = 1L * 1024 * 1024

        private const val SYSTEM_PROMPT =
            "你是中文饮食记录助手，只输出一个 JSON 数组，不要解释、不要 markdown 代码块。" +
                "把用户描述中的每种食物列为对象，字段：" +
                "name（常见菜名，保留原菜名如 黄焖鸡米饭、清炒菜心、番茄牛腩、螺蛳粉）、" +
                "cat（类别，只能取 GRAIN、VEG、FRUIT、MEAT、EGG、DAIRY、SOY、NUTS、DRINK、SNACK 之一，" +
                "依次表示主食谷薯、蔬菜、水果、鱼虾肉类、蛋类、奶类、豆制品、坚果、饮品、零食甜点）、" +
                "meal（餐次，只能取 BREAKFAST、LUNCH、DINNER、SNACK、UNKNOWN，看不出写 UNKNOWN）、" +
                "level（摄入程度，只能取 FEW 少量、NORMAL 适量、MORE 较多）、" +
                "method（烹饪方式，如 炒、蒸、炸、红烧、炖、凉拌，没有则空字符串）、" +
                "quantity（原文份量词，如 一碗、半杯、两碗，没有则空字符串）、" +
                "confidence（可信度，只能取 high、medium、low）。" +
                "白水不用列为食物；不要输出热量、克数等营养数值；同一种食物不要重复。"

        private fun buildPrompt(text: String): String =
            "示例输入：晚上吃了黄焖鸡米饭和清炒菜心，有点咸\n" +
                "示例输出：[{\"name\":\"黄焖鸡米饭\",\"cat\":\"GRAIN\",\"meal\":\"DINNER\",\"level\":\"NORMAL\",\"method\":\"\",\"quantity\":\"\",\"confidence\":\"high\"}," +
                "{\"name\":\"菜心\",\"cat\":\"VEG\",\"meal\":\"DINNER\",\"level\":\"NORMAL\",\"method\":\"炒\",\"quantity\":\"\",\"confidence\":\"high\"}]\n" +
                "现在处理：$text"
    }
}
