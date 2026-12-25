package com.neu.shiheng.data

/** 七天演示数据，结构与真实记录完全一致，可一键清空 */
object SeedData {

    fun defaultCups(): MutableList<Cup> = mutableListOf(
        Cup("c1", "玻璃杯", 250),
        Cup("c2", "随行杯", 500),
        Cup("c3", "小茶杯", 150)
    )

    fun defaultHabits(): MutableList<Habit> = mutableListOf(
        Habit("h1", "按时吃早餐"),
        Habit("h2", "少喝奶茶")
    )

    /** 空白账本（无演示数据），用于数据文件损坏兜底或用户清空后 */
    fun empty(): AppState = AppState(
        mode = "balance",
        waterGoal = 1500,
        cups = defaultCups(),
        habits = defaultHabits(),
        journals = mutableMapOf(),
        isSample = false
    )

    private data class Plan(
        val breakfast: List<Triple<Cat, String, Level>>,
        val lunch: List<Triple<Cat, String, Level>>,
        val dinner: List<Triple<Cat, String, Level>>,
        val water: Int,
        val sensory: Map<String, String>,
        val snack: List<Triple<Cat, String, Level>> = emptyList()
    )

    private val plans = listOf(
        Plan(
            listOf(
                Triple(Cat.GRAIN, "米饭", Level.NORMAL),
                Triple(Cat.DAIRY, "牛奶", Level.NORMAL),
                Triple(Cat.GRAIN, "面包", Level.FEW)
            ),
            listOf(
                Triple(Cat.GRAIN, "米饭", Level.NORMAL),
                Triple(Cat.VEG, "菠菜", Level.NORMAL),
                Triple(Cat.MEAT, "排骨", Level.NORMAL),
                Triple(Cat.VEG, "白菜", Level.FEW)
            ),
            listOf(
                Triple(Cat.VEG, "黄瓜", Level.NORMAL),
                Triple(Cat.SOY, "豆腐", Level.NORMAL)
            ),
            6, emptyMap()
        ),
        Plan(
            listOf(
                Triple(Cat.GRAIN, "粥", Level.NORMAL),
                Triple(Cat.EGG, "鸡蛋", Level.NORMAL)
            ),
            listOf(
                Triple(Cat.GRAIN, "米饭", Level.NORMAL),
                Triple(Cat.VEG, "青菜", Level.NORMAL),
                Triple(Cat.MEAT, "鸡肉", Level.NORMAL)
            ),
            listOf(
                Triple(Cat.GRAIN, "面条", Level.NORMAL),
                Triple(Cat.VEG, "番茄", Level.NORMAL)
            ),
            3, mapOf("sweet" to "偏甜", "taste" to "重口味"),
            listOf(Triple(Cat.DRINK, "奶茶", Level.NORMAL))
        ),
        Plan(
            listOf(
                Triple(Cat.GRAIN, "燕麦", Level.NORMAL),
                Triple(Cat.DAIRY, "酸奶", Level.NORMAL)
            ),
            listOf(
                Triple(Cat.GRAIN, "杂粮饭", Level.NORMAL),
                Triple(Cat.VEG, "西兰花", Level.NORMAL),
                Triple(Cat.MEAT, "牛肉", Level.NORMAL),
                Triple(Cat.VEG, "胡萝卜", Level.FEW)
            ),
            listOf(
                Triple(Cat.VEG, "生菜", Level.NORMAL),
                Triple(Cat.FRUIT, "苹果", Level.NORMAL)
            ),
            7, emptyMap()
        ),
        Plan(
            listOf(
                Triple(Cat.GRAIN, "包子", Level.NORMAL),
                Triple(Cat.DAIRY, "牛奶", Level.NORMAL)
            ),
            listOf(
                Triple(Cat.GRAIN, "米饭", Level.NORMAL),
                Triple(Cat.VEG, "茄子", Level.NORMAL),
                Triple(Cat.MEAT, "鱼", Level.NORMAL)
            ),
            listOf(
                Triple(Cat.VEG, "冬瓜", Level.NORMAL),
                Triple(Cat.SOY, "豆干", Level.NORMAL)
            ),
            5, emptyMap()
        ),
        Plan(
            listOf(
                Triple(Cat.EGG, "鸡蛋", Level.NORMAL),
                Triple(Cat.GRAIN, "面包", Level.FEW)
            ),
            listOf(
                Triple(Cat.GRAIN, "米饭", Level.NORMAL),
                Triple(Cat.VEG, "芹菜", Level.NORMAL),
                Triple(Cat.MEAT, "猪肉", Level.NORMAL)
            ),
            listOf(
                Triple(Cat.GRAIN, "米饭", Level.FEW),
                Triple(Cat.VEG, "白菜", Level.NORMAL),
                Triple(Cat.MEAT, "肉丝", Level.FEW)
            ),
            4, mapOf("oily" to "油腻", "salty" to "偏咸"),
            listOf(Triple(Cat.DRINK, "奶茶", Level.NORMAL))
        ),
        Plan(
            listOf(
                Triple(Cat.GRAIN, "小米粥", Level.NORMAL),
                Triple(Cat.DAIRY, "牛奶", Level.NORMAL)
            ),
            listOf(
                Triple(Cat.GRAIN, "米饭", Level.NORMAL),
                Triple(Cat.VEG, "花菜", Level.NORMAL),
                Triple(Cat.MEAT, "虾", Level.NORMAL),
                Triple(Cat.VEG, "青椒", Level.FEW)
            ),
            listOf(Triple(Cat.VEG, "菌菇", Level.NORMAL)),
            6, emptyMap()
        ),
        Plan(
            listOf(
                Triple(Cat.GRAIN, "米饭", Level.NORMAL),
                Triple(Cat.DAIRY, "牛奶", Level.NORMAL)
            ),
            listOf(
                Triple(Cat.GRAIN, "米饭", Level.NORMAL),
                Triple(Cat.VEG, "菠菜", Level.NORMAL),
                Triple(Cat.MEAT, "排骨", Level.NORMAL)
            ),
            emptyList(),
            2, emptyMap()
        )
    )

    fun build(): AppState {
        val days = Store.lastNDays(7)
        val journals = mutableMapOf<String, DayJournal>()

        days.forEachIndexed { i, dk ->
            val p = plans[i]
            val day = DayJournal()

            fun make(
                items: List<Triple<Cat, String, Level>>,
                meal: Meal
            ): List<FoodItem> = items.mapIndexed { j, (cat, name, level) ->
                FoodItem(
                    id = "s${i}_${meal.name}_$j",
                    name = name,
                    cat = cat,
                    meal = meal,
                    level = level,
                    method = if (cat == Cat.MEAT) "红烧" else "",
                    confidence = "high"
                )
            }

            day.foods.addAll(make(p.breakfast, Meal.BREAKFAST))
            day.foods.addAll(make(p.lunch, Meal.LUNCH))
            day.foods.addAll(make(p.dinner, Meal.DINNER))
            day.foods.addAll(make(p.snack, Meal.SNACK))

            day.sensory.putAll(p.sensory)

            repeat(p.water) { c ->
                day.waterEvents.add(
                    WaterEvent("w${i}_$c", 250, System.currentTimeMillis() - (p.water - c) * 3600000L)
                )
            }
            day.raw.add(RawText("（示例）当天饮食记录", "18:00"))

            journals[dk] = day
        }

        return AppState(
            mode = "balance",
            waterGoal = 1500,
            cups = defaultCups(),
            habits = defaultHabits(),
            journals = journals,
            isSample = true
        )
    }
}
