package com.zengzhihui.findit

import com.zengzhihui.findit.data.InnerItem
import com.zengzhihui.findit.data.Item
import com.zengzhihui.findit.search.MatchKind
import com.zengzhihui.findit.search.Pinyin
import com.zengzhihui.findit.search.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * 搜索打分逻辑的单元测试（纯 JVM，不依赖 Android）。
 */
class SearchEngineTest {

    private fun item(name: String, id: Long = 0L, time: Long = 1_000L): Item =
        Item(id = id, name = name, createdAt = time, pinyin = Pinyin.initials(name))

    private fun names(items: List<Item>, q: String): List<String> =
        SearchEngine.search(items, q).map { it.item.name }

    @Test
    fun exactMatchComesFirst() {
        val items = listOf(
            item("充电宝数据线", 1, 300),
            item("充电宝", 2, 200),
            item("充电", 3, 100)
        )
        val hits = SearchEngine.search(items, "充电宝")
        assertEquals("充电宝", hits[0].item.name)
        assertEquals(MatchKind.EXACT, hits[0].kind)
        assertEquals(100, hits[0].score)
    }

    @Test
    fun prefixBeatsContains() {
        val items = listOf(item("大充电宝", 1), item("充电宝", 2))
        val hits = SearchEngine.search(items, "充电")
        assertEquals("充电宝", hits[0].item.name)
        assertEquals(MatchKind.PREFIX, hits[0].kind)
        assertEquals(MatchKind.FUZZY, hits[1].kind)
    }

    @Test
    fun singleCharFuzzyMatch() {
        val hits = SearchEngine.search(listOf(item("充电宝")), "宝")
        assertEquals(1, hits.size)
        assertEquals(MatchKind.FUZZY, hits[0].kind)
    }

    @Test
    fun pinyinInitialsMatch() {
        assumeTrue("当前 JVM 的中文排序不支持拼音，跳过", Pinyin.isSupported())
        val hits = SearchEngine.search(listOf(item("充电宝")), "cdb")
        assertEquals(1, hits.size)
        assertEquals(MatchKind.PINYIN, hits[0].kind)
        assertEquals(96, hits[0].score)
    }

    @Test
    fun pinyinPrefixMatch() {
        assumeTrue(Pinyin.isSupported())
        val hits = SearchEngine.search(listOf(item("充电宝")), "cd")
        assertEquals(1, hits.size)
        assertEquals(MatchKind.PINYIN, hits[0].kind)
        assertEquals(84, hits[0].score)
    }

    @Test
    fun pinyinInnerMatchHasLowestScore() {
        assumeTrue(Pinyin.isSupported())
        val hits = SearchEngine.search(listOf(item("充电宝")), "db")
        assertEquals(1, hits.size)
        assertEquals(56, hits[0].score)
    }

    @Test
    fun pinyinBeatsNamePrefixOnlyWhenStronger() {
        assumeTrue(Pinyin.isSupported())
        // 名称精确命中（100）不应该被首字母（96）盖掉
        val hits = SearchEngine.search(listOf(item("cdb")), "cdb")
        assertEquals(MatchKind.EXACT, hits[0].kind)
        assertEquals(100, hits[0].score)
    }

    @Test
    fun noMatchReturnsEmpty() {
        assertTrue(SearchEngine.search(listOf(item("充电宝")), "zzzz").isEmpty())
    }

    @Test
    fun blankQueryReturnsEmpty() {
        assertTrue(SearchEngine.search(listOf(item("充电宝")), "").isEmpty())
        assertTrue(SearchEngine.search(listOf(item("充电宝")), "   ").isEmpty())
    }

    @Test
    fun queryIsCaseInsensitiveAndSpaceTrimmed() {
        val items = listOf(item("USB 数据线"))
        assertEquals(1, SearchEngine.search(items, "usb 数据线").size)
        assertEquals(1, SearchEngine.search(items, "  USB数据线  ").size)
    }

    @Test
    fun sameScoreSortedByNewestFirst() {
        val items = listOf(
            Item(1, "雨伞", null, 1_000L, Pinyin.initials("雨伞")),
            Item(2, "雨伞", null, 9_000L, Pinyin.initials("雨伞"))
        )
        val hits = SearchEngine.search(items, "雨伞")
        assertEquals(2L, hits[0].item.id)
        assertEquals(1L, hits[1].item.id)
    }

    @Test
    fun hitReturnsNullForBlankQuery() {
        assertNull(SearchEngine.hit(item("充电宝"), " "))
        assertNotNull(SearchEngine.hit(item("充电宝"), "充电"))
    }

    @Test
    fun normalizeCollapsesSpaces() {
        assertEquals("usb", SearchEngine.normalize(" U S B "))
        assertEquals("充电宝", SearchEngine.normalize("充电宝　"))  // 全角空格
    }

    @Test
    fun searchOver500ItemsIsFast() {
        val items = (1..500).map { i ->
            Item(i.toLong(), "物品$i", null, i * 1000L, Pinyin.initials("物品$i"))
        }
        val t0 = System.nanoTime()
        repeat(20) { SearchEngine.search(items, "物") }
        val avgMs = (System.nanoTime() - t0) / 20 / 1_000_000.0
        assertTrue("单次搜索耗时 ${avgMs}ms，超过 50ms", avgMs < 50)
        assertEquals(500, SearchEngine.search(items, "物").size)
    }

    // ───────── 容器内含 ─────────

    private fun container(
        name: String,
        inner: List<String>,
        id: Long = 0L,
        time: Long = 1_000L
    ) = Item(
        id = id,
        name = name,
        createdAt = time,
        pinyin = Pinyin.initials(name),
        isContainer = true,
        innerNames = inner.map { InnerItem(it, Pinyin.initials(it)) }
    )

    @Test
    fun searchFindsContainerByInnerName() {
        val hits = SearchEngine.search(listOf(container("书桌抽屉", listOf("指甲刀", "充电宝"))), "指甲刀")
        assertEquals(1, hits.size)
        assertEquals(MatchKind.INNER, hits[0].kind)
        assertEquals("指甲刀", hits[0].innerMatch)
    }

    @Test
    fun innerMatchBySingleChar() {
        val hits = SearchEngine.search(listOf(container("书桌抽屉", listOf("指甲刀"))), "甲")
        assertEquals(MatchKind.INNER, hits[0].kind)
        assertEquals("指甲刀", hits[0].innerMatch)
    }

    @Test
    fun innerMatchByPinyin() {
        assumeTrue(Pinyin.isSupported())
        val hits = SearchEngine.search(listOf(container("书桌抽屉", listOf("充电宝"))), "cdb")
        assertEquals(MatchKind.INNER, hits[0].kind)
        assertEquals("充电宝", hits[0].innerMatch)
    }

    @Test
    fun directNameBeatsInnerMatch() {
        // 容器名本身跟查询无关，只有「内含」能命中
        val drawer = container("书桌抽屉", listOf("充电宝"), id = 1, time = 9_000)
        val real = item("充电宝", id = 2, time = 1_000)
        val hits = SearchEngine.search(listOf(drawer, real), "充电宝")
        assertEquals("充电宝", hits[0].item.name)
        assertEquals(MatchKind.EXACT, hits[0].kind)
        assertEquals("书桌抽屉", hits[1].item.name)
        assertEquals(MatchKind.INNER, hits[1].kind)
    }

    @Test
    fun containerNameStillWinsOverItsOwnInner() {
        val drawer = container("充电宝盒", listOf("充电宝"))
        val hits = SearchEngine.search(listOf(drawer), "充电宝盒")
        assertEquals(MatchKind.EXACT, hits[0].kind)
        assertNull(hits[0].innerMatch)
    }

    @Test
    fun nonContainerNeverMatchesInner() {
        val plain = Item(1, "雨伞", null, 1_000L, Pinyin.initials("雨伞"))
        assertTrue(SearchEngine.search(listOf(plain), "指甲刀").isEmpty())
    }
}
