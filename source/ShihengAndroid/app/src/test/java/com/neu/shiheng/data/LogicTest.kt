package com.neu.shiheng.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {

    private var seq = 0
    private fun food(
        name: String,
        cat: Cat,
        meal: Meal = Meal.LUNCH,
        level: Level = Level.NORMAL,
        method: String = "",
        conf: String = "high"
    ) = FoodItem("t${seq++}", name, cat, meal, level, method, conf)

    private fun day(
        foods: List<FoodItem> = emptyList(),
        water: List<Int> = emptyList(),
        sensory: Map<String, String> = emptyMap()
    ) = DayJournal(
        foods = foods.toMutableList(),
        sensory = sensory.toMutableMap(),
        waterEvents = water.mapIndexed { i, ml -> WaterEvent("w$i", ml, 0L) }.toMutableList()
    )

    // ---------- LocalParser ----------

    @Test
    fun parser_extracts_foods_by_meal_and_sensory() {
        val r = LocalParser.parse("早上吃了一个鸡蛋和一碗小米粥，中午吃了米饭、红烧排骨和炒菠菜，晚上吃了一个苹果，整体偏咸，菜有点油，口味偏重")
        val byName = r.foods.associateBy { it.name }

        assertEquals(Cat.EGG, byName["鸡蛋"]?.cat)
        assertEquals(Meal.BREAKFAST, byName["鸡蛋"]?.meal)
        assertEquals(Cat.GRAIN, byName["小米粥"]?.cat)
        assertEquals(Meal.BREAKFAST, byName["小米粥"]?.meal)

        assertEquals(Cat.GRAIN, byName["米饭"]?.cat)
        assertEquals(Meal.LUNCH, byName["米饭"]?.meal)
        assertEquals(Cat.MEAT, byName["红烧排骨"]?.cat)
        assertEquals(Meal.LUNCH, byName["红烧排骨"]?.meal)
        assertEquals(Cat.VEG, byName["菠菜"]?.cat)
        assertEquals(Meal.LUNCH, byName["菠菜"]?.meal)
        assertEquals("炒", byName["菠菜"]?.method)

        assertEquals(Cat.FRUIT, byName["苹果"]?.cat)
        assertEquals(Meal.DINNER, byName["苹果"]?.meal)

        // 不应出现由“小米粥”内部再截出的重复短词
        assertFalse(r.foods.any { it.name == "米粥" || it.name == "粥" })
        assertFalse(r.foods.any { it.name == "蛋" })

        assertEquals("偏咸", r.sensory["salty"])
        assertEquals("油腻", r.sensory["oily"])
        assertEquals("重口味", r.sensory["taste"])
    }

    @Test
    fun parser_does_not_infer_oily_from_food_name() {
        val r = LocalParser.parse("早上吃了油条和豆浆")
        val names = r.foods.map { it.name }
        assertTrue(names.contains("油条"))
        assertTrue(names.contains("豆浆"))
        assertEquals(Cat.GRAIN, r.foods.first { it.name == "油条" }.cat)
        assertEquals(Cat.SOY, r.foods.first { it.name == "豆浆" }.cat)
        assertNull("油条不应被误判为油腻感受", r.sensory["oily"])
        assertNull("甜瓜类不应被误判", LocalParser.parse("下午吃了甜瓜").sensory["sweet"])
    }

    @Test
    fun parser_level_and_method() {
        assertEquals(Level.MORE, LocalParser.parse("中午吃了一大碗米饭").foods.first { it.name == "米饭" }.level)
        assertEquals(Level.FEW, LocalParser.parse("晚上吃了半碗米饭").foods.first { it.name == "米饭" }.level)
        val fried = LocalParser.parse("中午吃了油炸排骨").foods.first { it.name == "排骨" }
        assertEquals("油炸", fried.method)
    }

    @Test
    fun parser_unknown_time_is_preserved() {
        val r = LocalParser.parse("吃了一碗米饭和青菜")
        assertTrue(r.foods.all { it.meal == Meal.UNKNOWN })
        assertTrue(r.foods.any { it.name == "米饭" })
        assertTrue(r.foods.any { it.name == "青菜" })
    }

    @Test
    fun parser_empty_and_text_without_food() {
        val r = LocalParser.parse("今天心情不错")
        assertTrue(r.foods.isEmpty())
        assertTrue(r.sensory.isEmpty())
    }

    @Test
    fun fooddict_is_expanded_and_has_no_duplicates() {
        val all = FoodDict.flat
        assertTrue("食物库应不少于 800 条", all.size >= 800)
        assertEquals("同一关键词不应被重复收录", all.size, all.map { it.second }.toSet().size)
        Cat.entries.forEach { c ->
            assertTrue("类别 ${c.name} 应有词条", FoodDict.keywords[c].orEmpty().isNotEmpty())
        }
    }

    @Test
    fun parser_recognizes_expanded_foods_by_category() {
        val r = LocalParser.parse("早上喝了无糖豆浆、吃了一个水煮蛋和全麦面包，中午吃了牛肉面和清炒西兰花，下午喝了珍珠奶茶吃了薯片，晚上吃了三文鱼、烤红薯和宫保鸡丁")
        val byName = r.foods.associateBy { it.name }

        assertEquals(Cat.SOY, byName["无糖豆浆"]?.cat)
        assertEquals(Meal.BREAKFAST, byName["无糖豆浆"]?.meal)
        assertEquals(Cat.EGG, byName["水煮蛋"]?.cat)
        assertEquals(Cat.GRAIN, byName["全麦面包"]?.cat)
        assertEquals(Cat.GRAIN, byName["牛肉面"]?.cat)
        assertEquals(Meal.LUNCH, byName["牛肉面"]?.meal)
        assertEquals(Cat.VEG, byName["西兰花"]?.cat)
        assertEquals("炒", byName["西兰花"]?.method)
        assertEquals(Cat.DRINK, byName["珍珠奶茶"]?.cat)
        assertEquals(Cat.SNACK, byName["薯片"]?.cat)
        assertEquals(Meal.SNACK, byName["薯片"]?.meal)
        assertEquals(Cat.MEAT, byName["三文鱼"]?.cat)
        assertEquals(Cat.GRAIN, byName["红薯"]?.cat)
        assertEquals(Cat.MEAT, byName["宫保鸡丁"]?.cat)

        // 整词命中后不再拆出内部短词（牛肉面不再产出牛肉，宫保鸡丁不再产出鸡丁）
        assertFalse(r.foods.any { it.name == "牛肉" || it.name == "鸡丁" })
    }

    @Test
    fun parser_prefers_whole_dish_over_embedded_keywords() {
        val r = LocalParser.parse("晚上吃了啤酒鸭、可乐鸡翅和素鸡，下午吃了杏鲍菇、蟹味菇和魔芋爽")
        val names = r.foods.map { it.name }
        assertEquals(Cat.MEAT, r.foods.first { it.name == "啤酒鸭" }.cat)
        assertEquals(Cat.MEAT, r.foods.first { it.name == "可乐鸡翅" }.cat)
        assertEquals(Cat.SOY, r.foods.first { it.name == "素鸡" }.cat)
        assertEquals(Cat.VEG, r.foods.first { it.name == "杏鲍菇" }.cat)
        assertEquals(Cat.VEG, r.foods.first { it.name == "蟹味菇" }.cat)
        assertEquals(Cat.SNACK, r.foods.first { it.name == "魔芋爽" }.cat)

        // 不应被拆成 啤酒/可乐/鸡翅/鸡/蟹/杏 等错误条目
        assertFalse(names.any { it in listOf("啤酒", "可乐", "鸡翅", "鸡", "蟹", "杏", "魔芋") })
        assertEquals(6, r.foods.size)
    }

    // ---------- 端侧小模型输出解析 ----------

    @Test
    fun model_output_parses_fenced_array_and_fuses_with_dict() {
        val raw = """
            ```json
            [
              {"name":"黄焖鸡米饭","cat":"GRAIN","meal":"DINNER","level":"MORE","method":"","quantity":"","confidence":"medium"},
              {"name":"清炒菜心","cat":"VEG","meal":"LUNCH","level":"NORMAL","method":"炒","quantity":"","confidence":"high"}
            ]
            ```
        """.trimIndent()
        val r = ModelOutput.parse(raw, "晚上吃了黄焖鸡米饭和清炒菜心，有点咸")
        assertNotNull("带代码围栏的顶层数组应能解析", r)
        val names = r!!.foods.map { it.name }
        assertEquals(listOf("黄焖鸡", "米饭", "菜心"), names) // 不重复记整道“黄焖鸡米饭/清炒菜心”
        assertTrue(r.foods.all { it.meal == Meal.DINNER })
        assertEquals("炒", r.foods.first { it.name == "菜心" }.method)
        assertEquals("偏咸", r.sensory["salty"])
    }

    @Test
    fun model_output_object_form_synonyms_and_quantity() {
        val raw = """
            {"foods":[
              {"name":"烤串","cat":"SNACK","meal":"DINNER","level":"LOW","method":"","quantity":"","confidence":"medium"},
              {"name":"啤酒","cat":"DRINK","meal":"DINNER","level":"LOW","method":"","quantity":"","confidence":"low"},
              {"name":"炸蛋","cat":"MEAT","meal":"DINNER","level":"NORMAL","method":"","quantity":"","confidence":"high"},
              {"name":"豆泡","cat":"DRINK","meal":"DINNER","level":"NORMAL","method":"","quantity":"","confidence":"high"},
              {"name":"珍珠奶茶","cat":"DRINK","meal":"DINNER","level":"LOW","method":"","quantity":"半杯","confidence":"low"}
            ]}
        """.trimIndent()
        val r = ModelOutput.parse(raw, "夜宵吃了烤串、炸蛋、豆泡，喝了半杯珍珠奶茶和啤酒")
        assertNotNull(r)
        val foods = r!!.foods
        assertEquals(5, foods.size)
        assertEquals(setOf("烤串", "啤酒", "炸蛋", "豆泡", "珍珠奶茶"), foods.map { it.name }.toSet())
        // 小模型类别写错时由词库校准
        assertEquals(Cat.MEAT, foods.first { it.name == "烤串" }.cat)
        assertEquals(Cat.EGG, foods.first { it.name == "炸蛋" }.cat)
        assertEquals(Cat.SOY, foods.first { it.name == "豆泡" }.cat)
        // LOW 映射为少量；半杯 → 少量
        assertEquals(Level.FEW, foods.first { it.name == "啤酒" }.level)
        assertEquals(Level.FEW, foods.first { it.name == "珍珠奶茶" }.level)
        // 夜宵归到加餐
        assertTrue(foods.all { it.meal == Meal.SNACK })
    }

    @Test
    fun model_output_adds_long_tail_dish_not_in_dict() {
        val raw = """
            [
              {"name":"佛跳墙","cat":"MEAT","meal":"DINNER","level":"NORMAL","method":"炖","quantity":"","confidence":"medium"},
              {"name":"舒芙蕾","cat":"SNACK","meal":"DINNER","level":"NORMAL","method":"","quantity":"","confidence":"medium"},
              {"name":"米饭","cat":"GRAIN","meal":"DINNER","level":"NORMAL","method":"","quantity":"两碗","confidence":"high"}
            ]
        """.trimIndent()
        val r = ModelOutput.parse(raw, "晚上吃了佛跳墙、舒芙蕾和两碗米饭")
        assertNotNull(r)
        val foods = r!!.foods
        assertEquals(setOf("米饭", "佛跳墙", "舒芙蕾"), foods.map { it.name }.toSet())
        assertEquals(Cat.MEAT, foods.first { it.name == "佛跳墙" }.cat)
        assertEquals(Cat.SNACK, foods.first { it.name == "舒芙蕾" }.cat)
        assertEquals("两碗应判为较多", Level.MORE, foods.first { it.name == "米饭" }.level)
    }

    @Test
    fun model_output_tolerates_garbage_water_and_string_array() {
        assertNull("纯文字应返回 null 触发降级", ModelOutput.parse("我这边看不到图片，稍后再试", "中午吃了米饭"))
        assertTrue(ModelOutput.parse("{\"foods\":[]}", "没吃东西")!!.foods.isEmpty())

        val water = ModelOutput.parse(
            """[{"name":"温水","cat":"DRINK","meal":"UNKNOWN","level":"NORMAL","method":"","quantity":"","confidence":"low"},
                {"name":"苹果","cat":"FRUIT","meal":"UNKNOWN","level":"NORMAL","method":"","quantity":"","confidence":"high"}]""",
            "喝了一杯温水，吃了一个苹果"
        )
        assertEquals(listOf("苹果"), water!!.foods.map { it.name }) // 白水不计入食物

        val strings = ModelOutput.parse("""["米饭", "菠菜"]""", "吃了米饭和菠菜")
        assertEquals(setOf("米饭", "菠菜"), strings!!.foods.map { it.name }.toSet())
    }

    @Test
    fun model_method_must_be_real_and_from_sentence() {
        val raw = """
            [{"name":"牛肉面","cat":"GRAIN","meal":"LUNCH","level":"NORMAL","method":"蒸","quantity":"","confidence":"high"},
             {"name":"酸奶","cat":"DAIRY","meal":"LUNCH","level":"NORMAL","method":"酸奶","quantity":"","confidence":"high"},
             {"name":"清蒸鲈鱼","cat":"MEAT","meal":"DINNER","level":"NORMAL","method":"","quantity":"","confidence":"high"}]
        """.trimIndent()
        val r = ModelOutput.parse(raw, "中午吃了牛肉面和一盒酸奶，晚上吃了清蒸鲈鱼")!!
        assertEquals("原句没有“蒸”，应丢弃臆测的做法", "", r.foods.first { it.name == "牛肉面" }.method)
        assertEquals("非做法词的字段应丢弃", "", r.foods.first { it.name == "酸奶" }.method)
        assertEquals("做法缺省时从菜名识别", "清蒸", r.foods.first { it.name == "鲈鱼" }.method)
    }

    @Test
    fun rule_method_and_quantity_stay_with_their_own_food() {
        val r = LocalParser.parse("中午酸菜鱼配两碗米饭，还有一盘蒜蓉西兰花，晚上喝了水煮蛋汤和一杯美式咖啡")
        assertEquals(Level.MORE, r.foods.first { it.name == "米饭" }.level)
        assertEquals("两碗不应算到酸菜头上", Level.NORMAL, r.foods.first { it.name == "酸菜" }.level)
        assertEquals("做法不应跨食物传递", "", r.foods.first { it.name == "美式咖啡" }.method)
    }

    // ---------- 本地知识库兜底 ----------

    private fun memKb(vararg pairs: Pair<String, Cat>): KbDictionary = object : KbDictionary {
        override fun entries() =
            pairs.map { (term, cat) -> KbDictionary.Hit(term, cat, "kb-$term", "kb-name") }
    }

    @Test
    fun parser_falls_back_to_kb_for_long_tail_entries() {
        LocalParser.kb = memKb(
            "芭蕉" to Cat.FRUIT,
            "白瓜" to Cat.VEG,
            "赤豆" to Cat.SOY,
            "白果" to Cat.NUTS
        )
        val r = LocalParser.parse("中午吃了芭蕉和白瓜，配赤豆，下午又吃了白果")
        val by = r.foods.associateBy { it.name }
        assertEquals(Cat.FRUIT, by["芭蕉"]?.cat)
        assertEquals(Cat.VEG, by["白瓜"]?.cat)
        assertEquals(Cat.SOY, by["赤豆"]?.cat)
        assertEquals(Cat.NUTS, by["白果"]?.cat)
        assertTrue("知识库命中条目应携带条目 ID 与命中通道",
            by.values.all { it.channel == "kb-name" && it.foodId.isNotEmpty() })
        LocalParser.kb = null
    }

    @Test
    fun kb_does_not_override_human_checked_dict() {
        // 本地人工校验词库已收录的条目，类别不被知识库标注覆盖
        LocalParser.kb = memKb("米饭" to Cat.MEAT)
        val r = LocalParser.parse("中午吃了一碗米饭")
        val rice = r.foods.first { it.name == "米饭" }
        assertEquals(Cat.GRAIN, rice.cat)
        assertEquals("rule-dict", rice.channel)
        LocalParser.kb = null
    }

    @Test
    fun parser_without_kb_stays_on_local_dict() {
        LocalParser.kb = null
        val r = LocalParser.parse("中午吃了一碗米饭和青菜")
        assertTrue(r.foods.any { it.name == "米饭" })
        assertTrue(r.foods.any { it.name == "青菜" })
    }

    // ---------- 首次启动 / 示例数据 ----------
    @Test
    fun first_run_state_is_a_clean_ledger() {
        val empty = SeedData.empty()
        assertFalse(empty.isSample)
        assertTrue(empty.journals.isEmpty())
        assertEquals("balance", empty.mode)
        assertEquals(1500, empty.waterGoal)
        assertTrue(empty.cups.isNotEmpty())   // 杯具是默认设置，不是记录
        assertTrue(empty.habits.isNotEmpty()) // 小习惯同理
    }

    @Test
    fun sample_ledger_is_only_built_on_explicit_request() {
        val sample = SeedData.build()
        assertTrue(sample.isSample)
        assertEquals(7, sample.journals.size)
        assertTrue(sample.journals.values.any { d ->
            d.foods.any { it.meal == Meal.BREAKFAST } && d.foods.any { it.meal == Meal.LUNCH }
        })
    }

    // ---------- Radar ----------

    @Test
    fun radar_empty_day_is_pending_not_zero() {
        val r = Radar.calc(DayJournal(), 1500)
        assertEquals("low", r.confidence)
        assertTrue(r.scores.values.all { it == null })
        assertEquals(Radar.axes.size, r.scores.size)
    }

    @Test
    fun radar_scores_balanced_day() {
        val d = day(
            foods = listOf(
                food("米饭", Cat.GRAIN),
                food("菠菜", Cat.VEG),
                food("苹果", Cat.FRUIT),
                food("红烧肉", Cat.MEAT, method = "红烧"),
                food("牛奶", Cat.DAIRY)
            ),
            water = listOf(750, 750)
        )
        val r = Radar.calc(d, 1500)
        assertEquals(3, r.scores["diversity"])
        assertEquals(5, r.scores["vegfruit"])
        assertEquals(3, r.scores["grain"])
        assertEquals(2, r.scores["protein"])
        assertEquals(1, r.scores["dairysoy"])
        assertEquals(5, r.scores["oilsalt"])
        assertEquals(5, r.scores["drink"])
        assertEquals("high", r.confidence)
    }

    @Test
    fun radar_missing_water_and_medium_confidence() {
        val d = day(
            foods = listOf(
                food("米饭", Cat.GRAIN, conf = "medium"),
                food("青菜", Cat.VEG, conf = "medium")
            )
        )
        val r = Radar.calc(d, 1500)
        assertNull("无饮水记录应为待确认，不补 0 分", r.scores["drink"])
        assertEquals("low", r.confidence) // medium 占比 > 50%

        val d2 = day(foods = listOf(food("米饭", Cat.GRAIN, conf = "medium"), food("青菜", Cat.VEG)))
        assertEquals("mid", Radar.calc(d2, 1500).confidence) // medium 占比 = 50%
    }

    @Test
    fun radar_oil_salt_clamped() {
        val d = day(
            foods = listOf(
                food("炸鸡", Cat.MEAT, method = "油炸"),
                food("奶茶", Cat.DRINK)
            ),
            sensory = mapOf("oily" to "很油", "salty" to "很咸")
        )
        // 5 - 2(炸) - 2(很油) - 2(很咸) - 1(奶茶) => 0
        assertEquals(0, Radar.calc(d, 1500).scores["oilsalt"])
    }

    // ---------- Rules ----------

    @Test
    fun rules_empty_state_only_coverage_hint() {
        val hits = Rules.run(AppState(), 7)
        assertEquals(listOf("R-COVERAGE-01"), hits.map { it.ruleId })
        assertTrue(hits[0].trace.containsKey("有效记录日"))
    }

    @Test
    fun rules_7day_threshold_and_evidence() {
        val state = AppState(mode = "balance", waterGoal = 1500)
        val days = Store.lastNDays(7)
        for (i in 0 until 4) {
            state.journals[days[i]] = day(
                foods = listOf(food("米饭", Cat.GRAIN), food("白菜", Cat.VEG)),
                water = listOf(300)
            )
        }
        val hits = Rules.run(state, 7)
        val ids = hits.map { it.ruleId }
        assertFalse("有效 4 天达到门槛，不应再提示覆盖不足", ids.contains("R-COVERAGE-01"))
        assertTrue(ids.contains("R-FRUIT-01"))
        assertTrue(ids.contains("R-WATER-01"))
        assertTrue(ids.contains("R-GOOD-01"))
        assertFalse(ids.contains("R-VEG-01")) // 蔬菜 4/4 天
        hits.forEach { assertTrue(it.trace.isNotEmpty()) }
    }

    @Test
    fun rules_three_valid_days_is_not_enough() {
        val state = AppState()
        val days = Store.lastNDays(7)
        for (i in 0 until 3) state.journals[days[i]] = day(foods = listOf(food("米饭", Cat.GRAIN)))
        val ids = Rules.run(state, 7).map { it.ruleId }
        assertEquals(listOf("R-COVERAGE-01"), ids)
    }

    @Test
    fun rules_period_thresholds() {
        assertEquals(4, Rules.threshold(7))
        assertEquals(8, Rules.threshold(14))
        assertEquals(17, Rules.threshold(30))

        val state = AppState(mode = "balance")
        val days = Store.lastNDays(14)
        // 填最近 7 天（days 的后 7 个），这样 7 天窗口有 7 天有效、14 天窗口有 7 天有效
        for (i in 7 until 14) state.journals[days[i]] = day(foods = listOf(food("米饭", Cat.GRAIN), food("青菜", Cat.VEG)))
        // 7 天满足 7 天门槛
        assertFalse(Rules.run(state, 7).any { it.ruleId == "R-COVERAGE-01" })
        // 7 天不满足 14 天门槛（需 8 天）
        assertTrue(Rules.run(state, 14).any { it.ruleId == "R-COVERAGE-01" })
    }

    @Test
    fun rules_sweet_drink_frequency() {
        val state = AppState(mode = "glucose")
        val days = Store.lastNDays(7)
        for (i in 0 until 5) {
            state.journals[days[i]] = day(
                foods = listOf(food("米饭", Cat.GRAIN), food("青菜", Cat.VEG), food("奶茶", Cat.DRINK)),
                water = listOf(1500)
            )
        }
        val hit = Rules.run(state, 7).firstOrNull { it.ruleId == "R-SWEET-01" }
        assertNotNull(hit)
        assertEquals("5 次", hit!!.trace["含糖饮品"])
    }

    @Test
    fun rules_missing_days_are_not_treated_as_zero_intake() {
        val state = AppState(mode = "balance")
        val days = Store.lastNDays(14)
        // 只有 4 天记录，其他日期留空
        for (i in 0 until 4) {
            state.journals[days[i]] = day(
                foods = listOf(food("米饭", Cat.GRAIN), food("青菜", Cat.VEG), food("苹果", Cat.FRUIT)),
                water = listOf(1500)
            )
        }
        val hits = Rules.run(state, 14)
        assertTrue(hits.any { it.ruleId == "R-COVERAGE-01" })
        assertFalse(hits.any { it.ruleId == "R-FRUIT-01" })
    }
}
