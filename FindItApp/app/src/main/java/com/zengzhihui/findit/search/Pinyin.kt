package com.zengzhihui.findit.search

import java.text.Collator
import java.util.Locale

/**
 * 汉字 → 拼音首字母。
 *
 * 不依赖任何第三方拼音库，也不往 APK 里塞字典：利用系统 ICU 的中文排序规则，
 * 把汉字和若干「声母代表字」（阿、八、擦……）做比较，落在哪个区间就是哪个声母。
 *
 * 这样做的代价是要依赖系统中文排序按拼音（ICU 的 zh 默认 collation 就是 pinyin），
 * 所以提供一个 [isSupported] 自检，运行环境不满足时可以降级成只做中文匹配。
 */
object Pinyin {

    private val collator: Collator? = runCatching {
        Collator.getInstance(Locale.CHINA).apply { strength = Collator.PRIMARY }
    }.getOrNull()

    /** 每个声母对应一个「该声母下拼音最小」的汉字，用来做区间下界。 */
    private val BOUNDS: Array<Pair<Char, Char>> = arrayOf(
        'a' to '阿', 'b' to '八', 'c' to '擦', 'd' to '搭', 'e' to '蛾',
        'f' to '发', 'g' to '噶', 'h' to '哈', 'j' to '击', 'k' to '喀',
        'l' to '垃', 'm' to '妈', 'n' to '拿', 'o' to '哦', 'p' to '啪',
        'q' to '期', 'r' to '然', 's' to '撒', 't' to '塌', 'w' to '挖',
        'x' to '昔', 'y' to '压', 'z' to '匝'
    )

    /** 单个字符的首字母；非汉字返回自身（字母/数字小写化），其它返回空格表示「跳过」。 */
    fun firstLetter(ch: Char): Char {
        if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9') return ch.lowercaseChar()
        if (ch !in '\u4e00'..'\u9fa5') return ' '
        val c = collator ?: return ' '
        if (c.compare(ch.toString(), "阿") < 0) return ' '
        var letter = 'a'
        for ((alpha, rep) in BOUNDS) {
            if (c.compare(ch.toString(), rep.toString()) >= 0) letter = alpha else break
        }
        return letter
    }

    /** 整串的首字母，例如「充电宝」→ "cdb"。只保留字母数字。 */
    fun initials(text: String): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder(text.length)
        for (ch in text) {
            val l = firstLetter(ch)
            if (l != ' ') sb.append(l)
        }
        return sb.toString()
    }

    /**
     * 当前环境的中文排序是否真的按拼音。
     * 不满足时 [initials] 会产出错乱结果，调用方应关闭拼音搜索而不是给出错误答案。
     */
    fun isSupported(): Boolean = runCatching {
        initials("中") == "z" &&
            initials("北") == "b" &&
            initials("上") == "s" &&
            initials("伞") == "s" &&
            initials("充电宝") == "cdb" &&
            initials("身份证") == "sfz"
    }.getOrDefault(false)
}
