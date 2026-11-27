package com.zengzhihui.findit.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * 物品表 + 容器内容表。
 *
 * 图片本身不存数据库，只存文件名，二进制放 filesDir/images/——
 * 这样 500 条记录的查询依然是一次轻量的全表扫描，不会因为带大 BLOB 而变慢。
 *
 * 「容器内部的东西」单独一张表：它们只有名字，没有图片和时间，
 * 混在 items 表里会污染所有查询，也会让人误以为它们是独立物品。
 */
class ItemDb(context: Context, name: String? = DB_NAME) :
    SQLiteOpenHelper(context.applicationContext, name, null, DB_VERSION) {

    companion object {
        const val DB_NAME = "findit.db"
        const val DB_VERSION = 2

        const val TABLE = "items"
        const val COL_ID = "id"
        const val COL_NAME = "name"
        const val COL_IMAGE = "image_path"
        const val COL_TIME = "created_at"
        const val COL_PINYIN = "pinyin"
        const val COL_CONTAINER = "is_container"

        const val INNER_TABLE = "inner_items"
        const val INNER_ID = "id"
        const val INNER_CONTAINER = "container_id"
        const val INNER_NAME = "name"
        const val INNER_PINYIN = "pinyin"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_NAME TEXT NOT NULL,
                $COL_IMAGE TEXT,
                $COL_TIME INTEGER NOT NULL,
                $COL_PINYIN TEXT NOT NULL DEFAULT '',
                $COL_CONTAINER INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_items_time ON $TABLE($COL_TIME DESC)")
        db.execSQL("CREATE INDEX idx_items_pinyin ON $TABLE($COL_PINYIN)")
        createInnerTable(db)
    }

    private fun createInnerTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $INNER_TABLE (
                $INNER_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $INNER_CONTAINER INTEGER NOT NULL,
                $INNER_NAME TEXT NOT NULL,
                $INNER_PINYIN TEXT NOT NULL DEFAULT '',
                FOREIGN KEY ($INNER_CONTAINER) REFERENCES $TABLE($COL_ID) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_inner_container ON $INNER_TABLE($INNER_CONTAINER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN $COL_CONTAINER INTEGER NOT NULL DEFAULT 0")
            createInnerTable(db)
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        // 容器被删时，里面的记录跟着级联删除，避免留下孤儿数据
        db.setForeignKeyConstraintsEnabled(true)
    }
}
