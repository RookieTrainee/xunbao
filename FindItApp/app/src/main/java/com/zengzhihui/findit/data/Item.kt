package com.zengzhihui.findit.data

/**
 * 容器里的一件东西。不存图片、不存时间，只记名字，
 * 目的就是「一口气把抽屉里的东西都打进去」这种事能几秒完成。
 */
data class InnerItem(
    val name: String,
    val pinyin: String = ""
)

/**
 * 一件被录入的物品。
 *
 * @param imagePath 图片文件名（相对 app 私有目录 images/），没有图片时为 null
 * @param createdAt 录入时间戳（毫秒）
 * @param pinyin 名称的拼音首字母串（小写），入库时算好，搜索时不用再算
 * @param isContainer true 表示这是个「容器」（抽屉、箱子、柜子…），里面可以装别的东西
 * @param innerNames 容器内部的东西，非容器恒为空
 */
data class Item(
    val id: Long = 0L,
    val name: String,
    val imagePath: String? = null,
    val createdAt: Long,
    val pinyin: String = "",
    val isContainer: Boolean = false,
    val innerNames: List<InnerItem> = emptyList()
) {
    val innerCount: Int get() = innerNames.size
}
