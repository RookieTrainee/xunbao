package com.zengzhihui.findit.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * items / inner_items 两张表的读写。全部同步方法，调用方负责放到 IO 线程。
 */
class ItemDao(private val helper: SQLiteOpenHelper) {

    private val table = ItemDb.TABLE
    private val innerTable = ItemDb.INNER_TABLE

    // ────────────────────────── 写 ──────────────────────────

    fun insert(item: Item): Long {
        val db = helper.writableDatabase
        return db.insert(table, null, item.toValues())
    }

    /** 新增物品，容器的内部清单在同一个事务里写入。 */
    fun insertWithInner(item: Item, inner: List<InnerItem>): Long {
        val db = helper.writableDatabase
        db.beginTransaction()
        return try {
            val id = db.insert(table, null, item.toValues())
            if (id > 0 && inner.isNotEmpty()) insertInnerRows(db, id, inner)
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
        }
    }

    /** 批量写入，放在一个事务里，500 条也只要几十毫秒。 */
    fun insertAll(items: List<Item>): Int {
        if (items.isEmpty()) return 0
        val db = helper.writableDatabase
        var n = 0
        db.beginTransaction()
        try {
            val sql = "INSERT INTO $table(${ItemDb.COL_NAME},${ItemDb.COL_IMAGE},${ItemDb.COL_TIME},${ItemDb.COL_PINYIN},${ItemDb.COL_CONTAINER}) VALUES(?,?,?,?,?)"
            val stmt = db.compileStatement(sql)
            for (item in items) {
                stmt.clearBindings()
                stmt.bindString(1, item.name)
                if (item.imagePath == null) stmt.bindNull(2) else stmt.bindString(2, item.imagePath)
                stmt.bindLong(3, item.createdAt)
                stmt.bindString(4, item.pinyin)
                stmt.bindLong(5, if (item.isContainer) 1L else 0L)
                stmt.executeInsert()
                n++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return n
    }

    fun update(item: Item): Boolean {
        if (item.id <= 0L) return false
        val db = helper.writableDatabase
        return db.update(table, item.toValues(), "${ItemDb.COL_ID} = ?", arrayOf(item.id.toString())) > 0
    }

    /** 更新物品，容器清单整体覆盖（先删后插）。 */
    fun updateWithInner(item: Item, inner: List<InnerItem>): Boolean {
        if (item.id <= 0L) return false
        val db = helper.writableDatabase
        db.beginTransaction()
        return try {
            val ok = db.update(
                table, item.toValues(),
                "${ItemDb.COL_ID} = ?", arrayOf(item.id.toString())
            ) > 0
            if (ok) {
                db.delete(innerTable, "${ItemDb.INNER_CONTAINER} = ?", arrayOf(item.id.toString()))
                if (inner.isNotEmpty()) insertInnerRows(db, item.id, inner)
            }
            db.setTransactionSuccessful()
            ok
        } finally {
            db.endTransaction()
        }
    }

    /**
     * 删除物品。inner_items 上是 ON DELETE CASCADE，
     * 只要 foreign_keys 打开（ItemDb.onConfigure 已开），子记录会一起没。
     */
    fun delete(id: Long): Boolean {
        val db = helper.writableDatabase
        val ok = db.delete(table, "${ItemDb.COL_ID} = ?", arrayOf(id.toString())) > 0
        // 兜底：某些设备上外键可能没生效，显式再删一次，避免残留
        db.delete(innerTable, "${ItemDb.INNER_CONTAINER} = ?", arrayOf(id.toString()))
        return ok
    }

    fun clear() {
        val db = helper.writableDatabase
        db.delete(innerTable, null, null)
        db.delete(table, null, null)
    }

    // ────────────────────────── 读 ──────────────────────────

    fun count(): Int {
        val db = helper.readableDatabase
        return db.rawQuery("SELECT COUNT(*) FROM $table", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    /** 容器内部条目总数，用于统计展示。 */
    fun innerCount(): Int {
        val db = helper.readableDatabase
        return db.rawQuery("SELECT COUNT(*) FROM $innerTable", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    /**
     * 默认顺序：按拼音首字母的 ASCII 升序，同字母内新录入的在前。
     * 没有拼音的（纯符号/表情名称）排到最后，界面上归入「#」组。
     */
    fun all(): List<Item> {
        val db = helper.readableDatabase
        val order = "CASE WHEN ${ItemDb.COL_PINYIN} = '' THEN 1 ELSE 0 END ASC, " +
            "${ItemDb.COL_PINYIN} ASC, ${ItemDb.COL_TIME} DESC, ${ItemDb.COL_ID} DESC"
        val items = db.query(table, null, null, null, null, null, order).use { c -> c.toItems() }
        if (items.isEmpty()) return items
        val inner = innerByContainer(db)
        return items.map { item ->
            val list = inner[item.id]
            if (list.isNullOrEmpty()) item else item.copy(innerNames = list)
        }
    }

    fun byId(id: Long): Item? {
        val db = helper.readableDatabase
        val item = db.query(table, null, "${ItemDb.COL_ID} = ?", arrayOf(id.toString()), null, null, null)
            .use { c -> if (c.moveToFirst()) c.toItem() else null } ?: return null
        val inner = innerByContainer(db)[id].orEmpty()
        return if (inner.isEmpty()) item else item.copy(innerNames = inner)
    }

    /** 用 pinyin 前缀做一次 SQL 层过滤，数据量大时可以少捞一些回内存。 */
    fun byPinyinPrefix(prefix: String, limit: Int = 200): List<Item> {
        if (prefix.isEmpty()) return emptyList()
        val db = helper.readableDatabase
        return db.query(
            table, null, "${ItemDb.COL_PINYIN} LIKE ?",
            arrayOf("$prefix%"), null, null,
            "${ItemDb.COL_TIME} DESC", limit.toString()
        ).use { c -> c.toItems() }
    }

    // ────────────────────────── 内部实现 ──────────────────────────

    private fun insertInnerRows(db: SQLiteDatabase, containerId: Long, inner: List<InnerItem>) {
        val sql = "INSERT INTO $innerTable(${ItemDb.INNER_CONTAINER},${ItemDb.INNER_NAME},${ItemDb.INNER_PINYIN}) VALUES(?,?,?)"
        val stmt = db.compileStatement(sql)
        for (n in inner) {
            stmt.clearBindings()
            stmt.bindLong(1, containerId)
            stmt.bindString(2, n.name)
            stmt.bindString(3, n.pinyin)
            stmt.executeInsert()
        }
    }

    private fun innerByContainer(db: SQLiteDatabase): Map<Long, List<InnerItem>> {
        val out = HashMap<Long, MutableList<InnerItem>>()
        db.query(innerTable, null, null, null, null, null, "${ItemDb.INNER_ID} ASC").use { c ->
            val cidIdx = c.getColumnIndexOrThrow(ItemDb.INNER_CONTAINER)
            val nameIdx = c.getColumnIndexOrThrow(ItemDb.INNER_NAME)
            val pyIdx = c.getColumnIndex(ItemDb.INNER_PINYIN)
            while (c.moveToNext()) {
                val cid = c.getLong(cidIdx)
                val name = c.getString(nameIdx).orEmpty()
                val py = if (pyIdx < 0 || c.isNull(pyIdx)) "" else c.getString(pyIdx).orEmpty()
                out.getOrPut(cid) { ArrayList() }.add(InnerItem(name, py))
            }
        }
        return out
    }

    private fun Cursor.toItems(): List<Item> {
        val out = ArrayList<Item>(count)
        while (moveToNext()) out.add(read(this))
        return out
    }

    private fun Cursor.toItem(): Item = read(this)

    private fun read(c: Cursor): Item {
        val idIdx = c.getColumnIndexOrThrow(ItemDb.COL_ID)
        val nameIdx = c.getColumnIndexOrThrow(ItemDb.COL_NAME)
        val imgIdx = c.getColumnIndexOrThrow(ItemDb.COL_IMAGE)
        val timeIdx = c.getColumnIndexOrThrow(ItemDb.COL_TIME)
        val pyIdx = c.getColumnIndex(ItemDb.COL_PINYIN)
        val containerIdx = c.getColumnIndex(ItemDb.COL_CONTAINER)
        return Item(
            id = c.getLong(idIdx),
            name = c.getString(nameIdx).orEmpty(),
            imagePath = if (c.isNull(imgIdx)) null else c.getString(imgIdx),
            createdAt = c.getLong(timeIdx),
            pinyin = if (pyIdx < 0 || c.isNull(pyIdx)) "" else c.getString(pyIdx).orEmpty(),
            isContainer = containerIdx >= 0 && !c.isNull(containerIdx) && c.getInt(containerIdx) != 0
        )
    }

    private fun Item.toValues(): ContentValues = ContentValues().apply {
        put(ItemDb.COL_NAME, name)
        put(ItemDb.COL_IMAGE, imagePath)
        put(ItemDb.COL_TIME, createdAt)
        put(ItemDb.COL_PINYIN, pinyin)
        put(ItemDb.COL_CONTAINER, if (isContainer) 1 else 0)
    }
}
