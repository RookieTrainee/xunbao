package com.zengzhihui.findit

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.zengzhihui.findit.search.Pinyin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 在真机/模拟器上验证「靠系统排序规则推拼音首字母」这条路能不能走通。
 * 这个测试挂了，就说明拼音搜索必须换成内置字典方案。
 */
@RunWith(AndroidJUnit4::class)
class PinyinInstrumentedTest {

    @Test
    fun collatorSupportsPinyin() {
        assertTrue("当前设备的中文排序不是拼音序，首字母功能不可用", Pinyin.isSupported())
    }

    @Test
    fun initialsOfCommonItems() {
        assertEquals("cdb", Pinyin.initials("充电宝"))
        assertEquals("ys", Pinyin.initials("雨伞"))
        assertEquals("sfz", Pinyin.initials("身份证"))
        assertEquals("ysc", Pinyin.initials("钥匙串"))
        assertEquals("lsdtz", Pinyin.initials("螺丝刀套装"))
        assertEquals("bj", Pinyin.initials("北京"))
        assertEquals("sh", Pinyin.initials("上海"))
        assertEquals("zg", Pinyin.initials("中国"))
    }

    @Test
    fun mixedTextKeepsLettersAndDigits() {
        assertEquals("usbsjx", Pinyin.initials("USB数据线"))
        assertEquals("a3z", Pinyin.initials("A3纸"))
    }

    @Test
    fun punctuationAndSpacesAreDropped() {
        assertEquals("sjx", Pinyin.initials("数据-线 "))
    }

    @Test
    fun emptyInputGivesEmptyOutput() {
        assertEquals("", Pinyin.initials(""))
    }
}
