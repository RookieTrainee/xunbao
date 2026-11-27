package com.zengzhihui.findit.search

import com.zengzhihui.findit.data.Item
import java.util.Locale

/** 命中的方式，界面上用它显示小标签。 */
enum class MatchKind(val label: String) {
    NONE(""),
    EXACT("精确"),
    PINYIN("首字母"),
    PREFIX("前缀"),
    FUZZY("模糊"),

    /** 容器名称没命中，但容器里装的东西命中了 */
    INNER("内含")
}

data class SearchHit(
    val item: Item,
    val score: Int,
    val kind: MatchKind,
    /** 命中的容器内部物品名，用于在卡片上说明「为什么搜到了这个抽屉」 */
    val innerMatch: String? = null
)

/**
 * 搜索打分。纯函数，不碰数据库和界面，方便单元测试。
 *
 * 优先级：
 * 名称精确 100 > 首字母精确 96 > 首字母前缀 84 > 名称前缀 82 > 名称包含 64
 * > 首字母包含 56 > 容器内含（54~48）
 *
 * 同分时新录入的排前面。
 * 容器内含排在最后，是为了让「直接叫这个名字的东西」永远优先于「装着它的抽屉」。
 */
object SearchEngine {

    fun search(items: List<Item>, rawQuery: String): List<SearchHit> {
        val q = normalize(rawQuery)
        if (q.isEmpty()) return emptyList()
        return items
            .mapNotNull { hit(it, q) }
            .sortedWith(
                compareByDescending<SearchHit> { it.score }
                    .thenByDescending { it.item.createdAt }
            )
    }

    fun normalize(s: String): String =
        s.trim().lowercase(Locale.ROOT).replace(" ", "").replace("\u3000", "")

    private fun isLetterQuery(q: String): Boolean = q.all { it in 'a'..'z' || it in '0'..'9' }

    fun hit(item: Item, rawQuery: String): SearchHit? {
        val q = normalize(rawQuery)
        if (q.isEmpty()) return null

        val name = normalize(item.name)
        var best = 0
        var kind = MatchKind.NONE

        if (name == q) {
            best = 100; kind = MatchKind.EXACT
        } else if (name.startsWith(q)) {
            best = 82; kind = MatchKind.PREFIX
        } else if (name.contains(q)) {
            best = 64; kind = MatchKind.FUZZY
        }

        if (isLetterQuery(q)) {
            val py = item.pinyin.lowercase(Locale.ROOT)
            if (py.isNotEmpty()) {
                if (py == q) {
                    if (best < 96) { best = 96; kind = MatchKind.PINYIN }
                } else if (py.startsWith(q)) {
                    if (best < 84) { best = 84; kind = MatchKind.PINYIN }
                } else if (py.contains(q)) {
                    if (best < 56) { best = 56; kind = MatchKind.PINYIN }
                }
            }
        }

        // 容器：搜「充电宝」也要能翻出装着它的那个抽屉
        var innerMatch: String? = null
        if (item.innerNames.isNotEmpty()) {
            val (innerScore, matched) = bestInner(item, q)
            if (innerScore > best) {
                best = innerScore
                kind = MatchKind.INNER
                innerMatch = matched
            }
        }

        return if (kind == MatchKind.NONE) null else SearchHit(item, best, kind, innerMatch)
    }

    /** 返回 (分数, 命中的那个内部物品名)。 */
    private fun bestInner(item: Item, q: String): Pair<Int, String?> {
        var best = 0
        var matched: String? = null
        val letterQuery = isLetterQuery(q)

        for (inner in item.innerNames) {
            val n = normalize(inner.name)
            val s = when {
                n == q -> 54
                n.startsWith(q) -> 52
                n.contains(q) -> 50
                else -> if (letterQuery) {
                    val py = inner.pinyin.lowercase(Locale.ROOT)
                    when {
                        py.isEmpty() -> 0
                        py == q -> 49
                        py.startsWith(q) -> 48
                        else -> 0
                    }
                } else 0
            }
            if (s > best) {
                best = s
                matched = inner.name
            }
        }
        return best to matched
    }
}
