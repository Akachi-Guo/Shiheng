package com.neu.shiheng.data

/** 可注入的食物字典抽象，便于离线单测以内存字典替换内置知识库 */
interface KbDictionary {

    data class Hit(
        val term: String,
        val cat: Cat,
        val foodId: String,
        val channel: String
    )

    /** 按词长降序排列的候选条目，供长词优先匹配 */
    fun entries(): List<Hit>
}
