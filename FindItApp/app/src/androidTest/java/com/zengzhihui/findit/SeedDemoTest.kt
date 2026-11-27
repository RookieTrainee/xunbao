package com.zengzhihui.findit

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.zengzhihui.findit.data.Item
import com.zengzhihui.findit.data.ItemRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 清空并写入几条示例，交付时打开 App 就有东西可看可搜。
 */
@RunWith(AndroidJUnit4::class)
class SeedDemoTest {

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun drawIcon(bg: Int, fg: Int, block: (Canvas, Paint) -> Unit): File {
        val bmp = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(bg)
        val paint = Paint().apply {
            color = fg
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeWidth = 46f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        block(canvas, paint)
        val f = File(ctx.cacheDir, "demo_${System.nanoTime()}.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return f
    }

    @Test
    fun seedDemoItems() {
        val repo = ItemRepository(ctx)
        repo.clearAll()

        val beige = Color.rgb(0xF3, 0xE7, 0xDE)
        val sage = Color.rgb(0xEE, 0xE9, 0xE0)
        val clay = Color.rgb(0xF6, 0xE4, 0xDA)
        val sand = Color.rgb(0xF1, 0xEC, 0xE2)
        val fg = Color.rgb(0xB9, 0x5F, 0x3F)

        // 充电宝：圆角矩形 + 电池格
        val powerBank = drawIcon(beige, fg) { c, p ->
            p.style = Paint.Style.STROKE
            c.drawRoundRect(250f, 200f, 550f, 620f, 60f, 60f, p)
            p.style = Paint.Style.FILL
            c.drawRoundRect(310f, 270f, 490f, 290f, 10f, 10f, p)
            c.drawRoundRect(310f, 320f, 420f, 340f, 10f, 10f, p)
        }

        // 雨伞：伞面 + 伞柄
        val umbrella = drawIcon(sage, fg) { c, p ->
            p.style = Paint.Style.FILL
            val path = Path().apply {
                moveTo(400f, 190f)
                cubicTo(250f, 190f, 150f, 320f, 140f, 430f)
                lineTo(660f, 430f)
                cubicTo(650f, 320f, 550f, 190f, 400f, 190f)
                close()
            }
            c.drawPath(path, p)
            p.style = Paint.Style.STROKE
            val handle = Path().apply {
                moveTo(400f, 430f)
                lineTo(400f, 590f)
                cubicTo(400f, 650f, 470f, 650f, 470f, 590f)
            }
            c.drawPath(handle, p)
        }

        // 钥匙：圆环 + 齿
        val key = drawIcon(clay, fg) { c, p ->
            c.drawCircle(300f, 400f, 110f, p)
            p.style = Paint.Style.FILL
            c.drawRoundRect(400f, 375f, 660f, 425f, 20f, 20f, p)
            c.drawRoundRect(560f, 425f, 600f, 520f, 15f, 15f, p)
            c.drawRoundRect(490f, 425f, 525f, 490f, 12f, 12f, p)
        }

        // 剪刀：两片刀刃
        val scissors = drawIcon(sand, fg) { c, p ->
            c.drawCircle(290f, 560f, 80f, p)
            c.drawCircle(290f, 250f, 80f, p)
            c.drawLine(350f, 500f, 620f, 240f, p)
            c.drawLine(350f, 310f, 620f, 570f, p)
        }

        val now = System.currentTimeMillis()
        // 故意让 C 组有 4 件，方便一眼看出「一行四个」的效果；
        // 另外放一个容器「书桌抽屉」，用来演示「搜里面的东西也能翻出抽屉」
        data class Demo(
            val name: String,
            val file: File?,
            val time: Long,
            val container: Boolean = false,
            val inner: List<String> = emptyList()
        )

        val demos = listOf(
            Demo("充电宝", powerBank, now - 1000 * 60 * 50),
            Demo("充电头", null, now - 1000 * 60 * 60 * 2),
            Demo("充电线", null, now - 1000 * 60 * 60 * 5),
            Demo("车钥匙", null, now - 1000 * 60 * 60 * 8),
            Demo("剪刀", scissors, now - 1000L * 60 * 60 * 24 * 2),
            Demo("钥匙串", key, now - 1000L * 60 * 60 * 24 * 3),
            Demo("书桌抽屉", null, now - 1000L * 60 * 60 * 24 * 4,
                container = true,
                inner = listOf("指甲刀", "备用眼镜", "发票", "创可贴", "螺丝刀", "胶带")
            ),
            Demo("折叠雨伞", umbrella, now - 1000L * 60 * 60 * 24 * 6),
            Demo("数据线", null, now - 1000L * 60 * 60 * 24 * 12)
        )

        demos.forEach { demo ->
            val uri = demo.file?.let { Uri.fromFile(it) }
            repo.add(
                name = demo.name,
                imageUri = uri,
                createdAt = demo.time,
                isContainer = demo.container,
                innerNames = demo.inner
            )
            demo.file?.delete()
        }
        assertEquals(demos.size, repo.count())
        assertEquals(1, repo.all().count { it.isContainer })
    }
}
