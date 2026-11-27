package com.zengzhihui.findit

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zengzhihui.findit.data.ImageStore
import com.zengzhihui.findit.data.Item
import com.zengzhihui.findit.data.ItemDao
import com.zengzhihui.findit.data.ItemDb
import com.zengzhihui.findit.search.Pinyin
import com.zengzhihui.findit.search.SearchEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 容量与性能验收：验证 500 个带图片的物品能存能查，以及大图压缩是否真的把体积压下来。
 */
@RunWith(AndroidJUnit4::class)
class CapacityTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: ItemDb
    private lateinit var dao: ItemDao

    private val testDbName = "findit_capacity_test.db"

    @Before
    fun setUp() {
        ctx.deleteDatabase(testDbName)
        db = ItemDb(ctx, testDbName)
        dao = ItemDao(db)
        dao.clear()
    }

    @After
    fun tearDown() {
        dao.clear()
        db.close()
        ctx.deleteDatabase(testDbName)
        ImageStore.dir(ctx).listFiles()
            ?.filter { it.name.startsWith("cap_") }
            ?.forEach { it.delete() }
    }

    private fun tinyJpeg(): ByteArray {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(168, 97, 63))
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
        bmp.recycle()
        return out.toByteArray()
    }


    @Test
    fun holds500ItemsEachWithImage() {
        val dir = ImageStore.dir(ctx)
        val bytes = tinyJpeg()

        val items = (1..500).map { i ->
            val fileName = "cap_$i.jpg"
            File(dir, fileName).writeBytes(bytes)
            Item(
                name = "物品$i",
                imagePath = fileName,
                createdAt = i.toLong() * 1000L,
                pinyin = Pinyin.initials("物品$i")
            )
        }

        val t0 = System.currentTimeMillis()
        dao.insertAll(items)
        val insertMs = System.currentTimeMillis() - t0

        assertEquals("应该能存下 500 条", 500, dao.count())
        assertTrue("插入 500 条耗时 ${insertMs}ms", insertMs < 5000)

        val all = dao.all()
        assertEquals(500, all.size)
        assertTrue("图片文件应该都在", all.all { it.imagePath != null && File(dir, it.imagePath!!).exists() })
        assertTrue("图片总大小应大于 0", ImageStore.totalBytes(ctx) > 0)
    }

    @Test
    fun searchAmong500IsFastAndCorrect() {
        dao.insertAll((1..500).map {
            Item(name = "物品$it", createdAt = it.toLong() * 1000L, pinyin = Pinyin.initials("物品$it"))
        })
        val all = dao.all()

        val t0 = System.nanoTime()
        val hits = SearchEngine.search(all, "物品123")
        val ms = (System.nanoTime() - t0) / 1_000_000.0

        assertEquals(1, hits.size)
        assertEquals("物品123", hits[0].item.name)
        assertTrue("500 条里搜索耗时 ${ms}ms，超过 200ms", ms < 200)

        // 拼音首字母也要能命中
        val py = SearchEngine.search(all, "wp123")
        assertTrue("首字母 wp123 应命中物品123", py.any { it.item.name == "物品123" })
    }

    @Test
    fun deleteAndReinsertKeepsCountConsistent() {
        dao.insertAll((1..500).map {
            Item(name = "物品$it", createdAt = it.toLong(), pinyin = Pinyin.initials("物品$it"))
        })
        assertEquals(500, dao.count())

        val first = dao.all().first()
        assertTrue(dao.delete(first.id))
        assertEquals(499, dao.count())

        dao.insert(Item(name = "补一个", createdAt = 9_999L, pinyin = Pinyin.initials("补一个")))
        assertEquals(500, dao.count())
    }

    @Test
    fun largePhotoIsCompressedOnImport() {
        // 造一张 2400x1600、带细节噪点的「照片」，模拟手机原图。
        // 纯色图 PNG 本身就很小，测不出压缩效果，所以用噪点。
        val w = 2400
        val h = 1600
        val pixels = IntArray(w * h)
        val rnd = java.util.Random(42L)
        for (i in pixels.indices) {
            pixels[i] = (0xFF shl 24) or rnd.nextInt(0xFFFFFF)
        }
        val src = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)

        val tmp = File(ctx.cacheDir, "cap_src.png")
        tmp.outputStream().use { src.compress(Bitmap.CompressFormat.PNG, 100, it) }
        src.recycle()
        val srcSize = tmp.length()

        val name = ImageStore.save(ctx, Uri.fromFile(tmp))
        assertTrue("导入失败", name != null)

        val saved = File(ImageStore.dir(ctx), name!!)
        assertTrue("文件没落盘", saved.exists())
        val savedSize = saved.length()

        // 解码出来检查长边被限制在 1280，且体积显著变小
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(saved.absolutePath, opts)
        assertEquals(1280, maxOf(opts.outWidth, opts.outHeight))

        assertTrue(
            "压缩后 $savedSize 字节，原图 $srcSize 字节，压缩效果不明显",
            savedSize < srcSize / 5 && savedSize < 800_000
        )

        saved.delete()
        tmp.delete()
    }
}
