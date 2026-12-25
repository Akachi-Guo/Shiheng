package com.neu.shiheng.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreExportTest {

    private fun sampleState(): AppState {
        val day = DayJournal()
        day.raw.add(RawText("中午吃了米饭和炒菠菜，菜有点油", "12:30"))
        day.foods.add(FoodItem("f1", "米饭", Cat.GRAIN, Meal.LUNCH, Level.NORMAL, "", "high"))
        day.foods.add(FoodItem("f2", "菠菜", Cat.VEG, Meal.LUNCH, Level.NORMAL, "炒", "medium"))
        day.sensory["oily"] = "油腻"
        day.waterEvents.add(WaterEvent("w1", 250, 1700000000000L))
        return AppState(
            mode = "light",
            waterGoal = 1700,
            cups = mutableListOf(Cup("c1", "玻璃杯", 250), Cup("c2", "随行杯", 500)),
            habits = mutableListOf(Habit("h1", "少喝奶茶")),
            habitRecords = mutableMapOf("h1" to mutableSetOf("2026-12-20", "2026-12-21")),
            journals = mutableMapOf("2026-12-20" to day),
            isSample = false
        )
    }

    @Test
    fun export_has_version_metadata_and_roundtrips() {
        val state = sampleState()
        val json = Store.exportJson(state)
        val root = JSONObject(json)
        assertEquals("1.1", root.getString("schema_version"))
        assertEquals("食衡", root.getString("app"))
        assertEquals(Store.RULE_VERSION, root.getString("rule_version"))
        assertEquals(Store.MODEL_VERSION, root.getString("model_version"))
        assertTrue(root.getString("export_time").matches(Regex("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}.*")))
        assertTrue(root.has("data"))

        val restored = Store.importJson(json).getOrThrow()
        assertEquals(state.mode, restored.mode)
        assertEquals(state.waterGoal, restored.waterGoal)
        assertEquals(state.cups, restored.cups)
        assertEquals(state.habits, restored.habits)
        assertEquals(state.habitRecords, restored.habitRecords)
        assertEquals(state.journals, restored.journals)
        assertEquals(state.isSample, restored.isSample)
    }

    @Test
    fun import_accepts_bare_state_without_envelope() {
        val bare = JSONObject(Store.exportJson(sampleState())).getJSONObject("data").toString()
        val restored = Store.importJson(bare).getOrThrow()
        assertEquals(1, restored.journals.size)
        assertEquals(2, restored.journals["2026-12-20"]!!.foods.size)
    }

    @Test
    fun import_rejects_invalid_or_foreign_files() {
        assertTrue(Store.importJson("not a json").isFailure)
        assertTrue(Store.importJson("{}").isFailure)
        assertTrue(Store.importJson("{\"hello\":\"world\"}").isFailure)
        assertTrue(Store.importJson("{\"data\":{\"foo\":1}}").isFailure)
        assertTrue(Store.importJson("[1,2,3]").isFailure)
    }

    @Test
    fun import_clamps_and_sanitizes_hostile_values() {
        val hostile = """
            {"data":{
              "mode":"hacker",
              "waterGoal":9999999,
              "cups":[{"id":"c","name":"x","ml":999999}],
              "habits":[{"id":"h1","name":"ok"}],
              "habitRecords":{"h1":["2026-12-20","not-a-date"]},
              "journals":{
                "../../evil":{},
                "2026-12-20":{
                  "raw":[{"text":"a\u0000b","time":"xx"}],
                  "foods":[{"id":"1","name":"<b>name</b>","cat":"NOPE","meal":"BAD","level":"???","confidence":"whatever","method":"m"}],
                  "sensory":{"oily":"not-an-option","evil":"1"},
                  "waterEvents":[{"id":"w","ml":-5,"time":1}]
                }
              }
            }}
        """.trimIndent()
        val s = Store.importJson(hostile).getOrThrow()
        assertEquals("balance", s.mode)
        assertEquals(5000, s.waterGoal)
        assertEquals(3000, s.cups[0].ml)
        assertEquals(setOf("2026-12-20"), s.journals.keys)
        val f = s.journals["2026-12-20"]!!.foods[0]
        assertEquals(Cat.VEG, f.cat)
        assertEquals(Meal.UNKNOWN, f.meal)
        assertEquals(Level.NORMAL, f.level)
        assertEquals("medium", f.confidence)
        assertFalse(s.journals["2026-12-20"]!!.raw[0].text.contains('\u0000'))
        assertTrue(s.journals["2026-12-20"]!!.sensory.isEmpty())
        assertEquals(10, s.journals["2026-12-20"]!!.waterEvents[0].ml)
        assertEquals(setOf("2026-12-20"), s.habitRecords["h1"])
    }

    @Test
    fun import_rejects_oversized_text() {
        val big = "{\"data\":{\"mode\":\"balance\",\"journals\":{}}}" + " ".repeat(2_000_001)
        assertTrue(Store.importJson(big).isFailure)
    }

    @Test
    fun csv_export_escapes_formula_and_contains_water_and_sensory() {
        val state = AppState()
        val d = DayJournal()
        d.foods.add(FoodItem("f1", "=1+1", Cat.GRAIN, Meal.LUNCH, Level.NORMAL, "油炸", "high"))
        d.sensory["oily"] = "油腻"
        d.waterEvents.add(WaterEvent("w1", 250, 0L))
        state.journals["2026-12-20"] = d
        // 仅饮水/感受、无食物的日子
        val d2 = DayJournal()
        d2.sensory["salty"] = "偏咸"
        d2.waterEvents.add(WaterEvent("w2", 300, 0L))
        state.journals["2026-12-21"] = d2

        val csv = Exporter.buildCsv(state)
        assertTrue(csv.startsWith("\uFEFF日期,餐次,食物名称"))
        assertTrue("公式注入需转义", csv.contains(",'=1+1,"))
        assertTrue(csv.contains("油炸"))
        assertTrue(csv.contains("油腻"))
        assertTrue(csv.contains(",250"))
        assertTrue(csv.contains("2026-12-21"))
        assertTrue(csv.contains(",300"))
        val lines = csv.trim().split("\n")
        assertEquals(3, lines.size)

        assertEquals(1, Exporter.buildCsv(AppState()).trim().lines().size)
    }
}
