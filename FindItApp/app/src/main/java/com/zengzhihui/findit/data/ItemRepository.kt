package com.zengzhihui.findit.data

import android.content.Context
import android.net.Uri
import com.zengzhihui.findit.search.Pinyin

/**
 * 业务层：把「名称 + 图片 + 时间 + 容器清单」组装成一条记录，
 * 并保证图片文件和数据库记录不脱节。
 * 内部方法都是同步阻塞的，调用方（ViewModel）放到 Dispatchers.IO 上跑。
 */
class ItemRepository(context: Context) {

    private val appContext = context.applicationContext
    private val dao = ItemDao(ItemDb(appContext))

    fun all(): List<Item> = dao.all()

    fun byId(id: Long): Item? = dao.byId(id)

    fun count(): Int = dao.count()

    fun innerCount(): Int = dao.innerCount()

    fun imageBytes(): Long = ImageStore.totalBytes(appContext)

    /**
     * 新增物品。[imageUri] 为空表示不带图。
     * @param isContainer 是否是容器（抽屉、柜子、箱子…）
     * @param innerNames 容器里装的东西，只有名字；非容器传空列表
     * @return 新记录 id，失败返回 -1
     */
    fun add(
        name: String,
        imageUri: Uri?,
        createdAt: Long = System.currentTimeMillis(),
        isContainer: Boolean = false,
        innerNames: List<String> = emptyList()
    ): Long {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return -1L

        val imageName = imageUri?.let { ImageStore.save(appContext, it) }
        val item = Item(
            name = trimmed,
            imagePath = imageName,
            createdAt = createdAt,
            pinyin = Pinyin.initials(trimmed),
            isContainer = isContainer
        )
        val inner = if (isContainer) toInnerItems(innerNames) else emptyList()

        val id = dao.insertWithInner(item, inner)
        if (id <= 0L && imageName != null) {
            ImageStore.delete(appContext, imageName)   // 入库失败别留孤儿文件
        }
        return id
    }

    /**
     * 更新物品。
     * @param newImageUri 选了新图时传入
     * @param removeImage true 表示清空图片
     * @param innerNames 容器清单，整体覆盖旧值；非容器传空列表即可
     */
    fun update(
        old: Item,
        name: String,
        newImageUri: Uri?,
        removeImage: Boolean,
        createdAt: Long,
        isContainer: Boolean,
        innerNames: List<String>
    ): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false

        var newImageName = old.imagePath
        if (newImageUri != null) {
            newImageName = ImageStore.save(appContext, newImageUri) ?: old.imagePath
        } else if (removeImage) {
            newImageName = null
        }

        val updated = old.copy(
            name = trimmed,
            imagePath = newImageName,
            createdAt = createdAt,
            pinyin = Pinyin.initials(trimmed),
            isContainer = isContainer
        )
        val inner = if (isContainer) toInnerItems(innerNames) else emptyList()

        val ok = dao.updateWithInner(updated, inner)
        if (!ok) {
            // 更新失败，把刚落盘的新图删掉，避免文件泄漏
            if (newImageUri != null && newImageName != null && newImageName != old.imagePath) {
                ImageStore.delete(appContext, newImageName)
            }
            return false
        }
        // 旧图只在确实被替换/清除时才删
        if (old.imagePath != null && old.imagePath != newImageName) {
            ImageStore.delete(appContext, old.imagePath)
        }
        return true
    }

    fun delete(item: Item): Boolean {
        val ok = dao.delete(item.id)
        if (ok) ImageStore.delete(appContext, item.imagePath)
        return ok
    }

    fun clearAll() {
        all().forEach { ImageStore.delete(appContext, it.imagePath) }
        dao.clear()
    }

    /** 测试用：直接批量灌数据（不含容器清单）。 */
    fun bulkInsert(items: List<Item>): Int = dao.insertAll(items)

    /** 名称去重、去空白，并预先把拼音算好存进库。 */
    private fun toInnerItems(names: List<String>): List<InnerItem> =
        names.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .map { InnerItem(it, Pinyin.initials(it)) }
            .toList()
}
