package com.zengzhihui.findit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zengzhihui.findit.data.ImageStore
import com.zengzhihui.findit.data.Item
import com.zengzhihui.findit.data.ItemRepository
import com.zengzhihui.findit.search.Pinyin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 往真实数据库里灌 500 条带图的物品，用于人工验收（容量、滚动、搜索手感）。
 * 不是断言型测试，验收完可以用 clearAll 或卸载重装恢复。
 */
@RunWith(AndroidJUnit4::class)
class Seed500Test {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val names = listOf(
        "充电宝", "折叠雨伞", "钥匙串", "身份证", "螺丝刀套装",
        "Type-C数据线", "蓝牙耳机", "无线鼠标", "机械键盘", "保温水杯",
        "口罩", "护手霜", "创可贴", "订书机", "剪刀",
        "胶带", "记号笔", "内存卡", "读卡器", "移动硬盘"
    )

    @Test
    fun seed500ItemsWithPhotos() {
        val repo = ItemRepository(ctx)
        repo.clearAll()

        // 造一张有内容的源图，压缩一次后复制 500 份，模拟「每件都有照片」
        val bmp = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(242, 239, 229))
        val paint = Paint().apply { color = Color.rgb(168, 97, 63); isAntiAlias = true }
        canvas.drawCircle(800f, 600f, 420f, paint)
        paint.color = Color.rgb(255, 253, 246)
        canvas.drawCircle(800f, 600f, 180f, paint)

        val tmp = File(ctx.cacheDir, "seed_src.png")
        tmp.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        val baseName = ImageStore.save(ctx, Uri.fromFile(tmp))
        assertTrue("源图导入失败", baseName != null)
        val bytes = File(ImageStore.dir(ctx), baseName!!).readBytes()
        tmp.delete()

        val now = System.currentTimeMillis()
        val items = (1..500).map { i ->
            val name = "${names[(i - 1) % names.size]}$i"
            val fileName = "seed_$i.jpg"
            File(ImageStore.dir(ctx), fileName).writeBytes(bytes)
            Item(
                name = name,
                imagePath = fileName,
                createdAt = now - i * 3_600_000L,   // 每件差 1 小时，时间轴铺开
                pinyin = Pinyin.initials(name)
            )
        }

        val t0 = System.currentTimeMillis()
        val n = repo.bulkInsert(items)
        val cost = System.currentTimeMillis() - t0

        assertEquals(500, repo.count())
        assertEquals(500, n)
        android.util.Log.e("SEED", "插入 500 条耗时 ${cost}ms，图片总大小 ${ImageStore.totalBytes(ctx) / 1024}KB")
    }
}
