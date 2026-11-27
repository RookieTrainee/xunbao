package com.zengzhihui.findit

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zengzhihui.findit.data.InnerItem
import com.zengzhihui.findit.data.Item
import com.zengzhihui.findit.data.ItemDao
import com.zengzhihui.findit.data.ItemDb
import com.zengzhihui.findit.search.Pinyin
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 数据库层测试。用内存库（name = null），互不干扰、跑得快。
 */
@RunWith(AndroidJUnit4::class)
class ItemDaoTest {

    private lateinit var db: ItemDb
    private lateinit var dao: ItemDao

    @Before
    fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = ItemDb(ctx, null)
        dao = ItemDao(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun sample(name: String, time: Long = 1_000L) =
        Item(name = name, createdAt = time, pinyin = Pinyin.initials(name))

    @Test
    fun insertThenReadBack() {
        val id = dao.insert(sample("充电宝", 100L))
        assertTrue(id > 0)
        assertEquals(1, dao.count())

        val got = dao.byId(id)
        assertNotNull(got)
        assertEquals("充电宝", got!!.name)
        assertEquals(100L, got.createdAt)
        assertNull(got.imagePath)
    }

    @Test
    fun pinyinIsPersisted() {
        dao.insert(sample("充电宝"))
        val item = dao.all().first()
        assertEquals("cdb", item.pinyin)
    }

    @Test
    fun updateChangesAllFields() {
        val id = dao.insert(sample("雨伞", 100L))
        val old = dao.byId(id)!!
        val ok = dao.update(old.copy(name = "折叠雨伞", imagePath = "a.jpg", createdAt = 500L, pinyin = "zdyy"))
        assertTrue(ok)

        val now = dao.byId(id)!!
        assertEquals("折叠雨伞", now.name)
        assertEquals("a.jpg", now.imagePath)
        assertEquals(500L, now.createdAt)
        assertEquals("zdyy", now.pinyin)
    }

    @Test
    fun updateUnknownIdReturnsFalse() {
        assertFalse(dao.update(sample("x").copy(id = 9999L)))
    }

    @Test
    fun deleteRemovesRow() {
        val id = dao.insert(sample("钥匙串"))
        assertTrue(dao.delete(id))
        assertEquals(0, dao.count())
        assertNull(dao.byId(id))
        assertFalse(dao.delete(id))
    }

    @Test
    fun allSortedByPinyinAsc() {
        dao.insert(sample("雨伞", 100L))       // ys
        dao.insert(sample("充电宝", 300L))     // cdb
        dao.insert(sample("钥匙串", 200L))     // ysc
        assertEquals(listOf("充电宝", "雨伞", "钥匙串"), dao.all().map { it.name })
    }

    @Test
    fun itemsWithoutPinyinGoLast() {
        dao.insert(sample("雨伞", 100L))
        dao.insert(sample("⭐⭐", 900L))       // 没有拼音
        dao.insert(sample("充电宝", 300L))
        val names = dao.all().map { it.name }
        assertEquals("⭐⭐", names.last())
    }

    @Test
    fun sameLetterSortedByFullPinyin() {
        dao.insert(sample("充电宝", 100L))   // cdb
        dao.insert(sample("充电头", 200L))   // cdt
        dao.insert(sample("充电器", 300L))   // cdq
        // 按拼音全串的字典序：cdb < cdq < cdt
        assertEquals(listOf("充电宝", "充电器", "充电头"), dao.all().map { it.name })
    }

    @Test
    fun identicalPinyinFallsBackToNewestFirst() {
        dao.insert(sample("充电宝", 100L))
        dao.insert(sample("充电宝", 300L))
        val all = dao.all()
        assertEquals(2, all.size)
        assertEquals(300L, all[0].createdAt)
    }

    @Test
    fun bulkInsert500InOneTransaction() {
        val items = (1..500).map {
            Item(name = "物品$it", createdAt = it * 1000L, pinyin = Pinyin.initials("物品$it"))
        }
        val t0 = System.currentTimeMillis()
        val n = dao.insertAll(items)
        val cost = System.currentTimeMillis() - t0

        assertEquals(500, n)
        assertEquals(500, dao.count())
        assertTrue("插入 500 条用了 ${cost}ms，太慢", cost < 3000)
    }

    @Test
    fun queryAll500IsFast() {
        dao.insertAll((1..500).map { Item(name = "物品$it", createdAt = it.toLong(), pinyin = Pinyin.initials("物品$it")) })

        val t0 = System.nanoTime()
        val all = dao.all()
        val ms = (System.nanoTime() - t0) / 1_000_000.0

        assertEquals(500, all.size)
        assertTrue("读取 500 条耗时 ${ms}ms，超过 500ms", ms < 500)
    }

    @Test
    fun byPinyinPrefixFilters() {
        dao.insertAll(
            listOf(
                Item(name = "充电宝", createdAt = 3L, pinyin = "cdb"),
                Item(name = "雨伞", createdAt = 2L, pinyin = "ys"),
                Item(name = "车钥匙", createdAt = 1L, pinyin = "cys")
            )
        )
        val hits = dao.byPinyinPrefix("c")
        assertEquals(2, hits.size)
        assertTrue(hits.all { it.pinyin.startsWith("c") })
        assertEquals("充电宝", hits[0].name)  // 时间倒序
    }

    @Test
    fun imagePathRoundTrip() {
        val id = dao.insert(sample("身份证").copy(imagePath = "img_1.jpg"))
        assertEquals("img_1.jpg", dao.byId(id)!!.imagePath)
    }

    @Test
    fun clearEmptiesTable() {
        dao.insertAll((1..10).map { sample("x$it") })
        dao.clear()
        assertEquals(0, dao.count())
    }

    // ───────── 容器 ─────────

    private fun inner(vararg names: String) = names.map { InnerItem(it, Pinyin.initials(it)) }

    @Test
    fun containerWithInnerRoundTrip() {
        val id = dao.insertWithInner(
            sample("书桌抽屉").copy(isContainer = true),
            inner("指甲刀", "充电宝")
        )
        val got = dao.byId(id)!!
        assertTrue(got.isContainer)
        assertEquals(2, got.innerCount)
        assertEquals("指甲刀", got.innerNames[0].name)
        assertEquals("zjd", got.innerNames[0].pinyin)
    }

    @Test
    fun allLoadsInnerLists() {
        dao.insertWithInner(sample("抽屉").copy(isContainer = true), inner("a", "b"))
        dao.insert(sample("雨伞"))
        val all = dao.all()
        val drawer = all.first { it.name == "抽屉" }
        assertEquals(2, drawer.innerCount)
        val umbrella = all.first { it.name == "雨伞" }
        assertEquals(0, umbrella.innerCount)
        assertFalse(umbrella.isContainer)
    }

    @Test
    fun updateReplacesInnerList() {
        val id = dao.insertWithInner(sample("抽屉").copy(isContainer = true), inner("旧东西"))
        val old = dao.byId(id)!!
        dao.updateWithInner(old.copy(isContainer = true), inner("新东西", "再加一个"))
        val now = dao.byId(id)!!
        assertEquals(listOf("新东西", "再加一个"), now.innerNames.map { it.name })
    }

    @Test
    fun switchingToNormalClearsInner() {
        val id = dao.insertWithInner(sample("抽屉").copy(isContainer = true), inner("东西"))
        val old = dao.byId(id)!!
        dao.updateWithInner(old.copy(isContainer = false), emptyList())
        assertFalse(dao.byId(id)!!.isContainer)
        assertEquals(0, dao.innerCount())
    }

    @Test
    fun deletingContainerRemovesInnerRows() {
        val id = dao.insertWithInner(sample("抽屉").copy(isContainer = true), inner("a", "b"))
        assertEquals(2, dao.innerCount())
        dao.delete(id)
        assertEquals(0, dao.innerCount())
        assertEquals(0, dao.count())
    }

    @Test
    fun innerCountAggregates() {
        dao.insertWithInner(sample("抽屉1").copy(isContainer = true), inner("a", "b"))
        dao.insertWithInner(sample("抽屉2").copy(isContainer = true), inner("c"))
        assertEquals(3, dao.innerCount())
    }

    @Test
    fun clearRemovesInnerToo() {
        dao.insertWithInner(sample("抽屉").copy(isContainer = true), inner("a"))
        dao.clear()
        assertEquals(0, dao.count())
        assertEquals(0, dao.innerCount())
    }
}
