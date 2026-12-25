package com.neu.shiheng.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import java.io.File

/**
 * 端侧本地知识库字典：把内置 SQLite 中的规范名、别名加载到内存，供规则引擎在本地词库
 * 未命中时兜底匹配。知识库只提供事实条目与类别，不产出营养数值；加载失败时回落空字典，
 * 不影响现有本地词库链路。
 */
object KbDatabase : KbDictionary {

    private const val DB_ASSET = "shiheng_kb.db"
    private const val DB_FILE = "shiheng_kb.db"

    @Volatile private var loaded = false
    private var dict: List<Hit> = emptyList()

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        try {
            val target = File(context.filesDir, DB_FILE)
            if (!target.exists()) {
                context.assets.open(DB_ASSET).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
            val db = SQLiteDatabase.openDatabase(target.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            val map = mutableMapOf<String, Hit>()

            db.rawQuery("SELECT food_id, name_std, category_code FROM food", null).use { c ->
                while (c.moveToNext()) {
                    val cat = mapCode(c.getString(2)) ?: continue
                    map.putIfAbsent(c.getString(1), Hit(c.getString(1), cat, c.getString(0), "kb-name"))
                }
            }
            db.rawQuery(
                "SELECT a.alias, a.food_id, f.category_code FROM food_alias a " +
                    "JOIN food f ON a.food_id = f.food_id", null
            ).use { c ->
                while (c.moveToNext()) {
                    val cat = mapCode(c.getString(2)) ?: continue
                    map.putIfAbsent(c.getString(0), Hit(c.getString(0), cat, c.getString(1), "kb-alias"))
                }
            }
            db.close()

            dict = map.values.sortedByDescending { it.term.length }
            loaded = true
        } catch (e: Exception) {
            Log.w("SH_KB", "知识库加载失败，回落本地词库", e)
            dict = emptyList()
            loaded = true
        }
    }

    override fun entries(): List<Hit> = dict

    private fun mapCode(code: String?): Cat? = when (code) {
        "grain_staple" -> Cat.GRAIN
        "vegetable" -> Cat.VEG
        "fruit" -> Cat.FRUIT
        "meat_livestock", "meat_poultry", "aquatic" -> Cat.MEAT
        "egg" -> Cat.EGG
        "milk" -> Cat.DAIRY
        "legume" -> Cat.SOY
        "nut" -> Cat.NUTS
        "processed_sweet" -> Cat.SNACK
        "beverage" -> Cat.DRINK
        // 调味品、待分类条目不在端侧十类画像内，不参与归类
        "condiment", "other" -> null
        else -> null
    }
}
