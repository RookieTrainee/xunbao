package com.zengzhihui.findit

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zengzhihui.findit.data.InnerItem
import com.zengzhihui.findit.data.Item
import com.zengzhihui.findit.data.ItemDao
import com.zengzhihui.findit.data.ItemDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 老用户升级不能崩：手工造一个 v1 的库（没有 is_container 列、没有 inner_items 表），
 * 再用新版打开，验证数据还在、新功能可用。
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "migration_test.db"

    @Test
    fun upgradeFromV1KeepsDataAndAddsContainerSupport() {
        ctx.deleteDatabase(dbName)

        // 1. 造 v1 结构（与第 1 版 schema 一致）
        val file = ctx.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        val raw = SQLiteDatabase.openOrCreateDatabase(file, null)
        raw.execSQL(
            """
            CREATE TABLE items (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                image_path TEXT,
                created_at INTEGER NOT NULL,
                pinyin TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        raw.execSQL("CREATE INDEX idx_items_time ON items(created_at DESC)")
        raw.execSQL("CREATE INDEX idx_items_pinyin ON items(pinyin)")
        raw.execSQL("INSERT INTO items(name, image_path, created_at, pinyin) VALUES('旧物品', NULL, 1000, 'jiuwp')")
        raw.version = 1
        raw.close()

        // 2. 用新版打开，触发 onUpgrade
        val db = ItemDb(ctx, dbName)
        val dao = ItemDao(db)

        val all = dao.all()
        assertEquals("旧数据应该还在", 1, all.size)
        assertEquals("旧物品", all[0].name)
        assertFalse("老记录默认是普通物品", all[0].isContainer)

        // 3. 新功能可用
        val id = dao.insertWithInner(
            Item(name = "新抽屉", createdAt = 2000, pinyin = "xct", isContainer = true),
            listOf(InnerItem("东西", "dx"))
        )
        assertTrue(id > 0)
        assertEquals(1, dao.innerCount())
        assertEquals(2, dao.count())

        db.close()
        ctx.deleteDatabase(dbName)
    }
}
