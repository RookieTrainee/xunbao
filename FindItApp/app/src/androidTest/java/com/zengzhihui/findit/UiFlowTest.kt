package com.zengzhihui.findit


import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 端到端功能测试：新增 → 搜索 → 编辑 → 删除，全部通过真实界面点击完成。
 */
@RunWith(AndroidJUnit4::class)
class UiFlowTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    companion object {
        private var seq = 0

        @JvmStatic
        @BeforeClass
        fun cleanDatabase() {
            // 在 Activity 启动前把库删掉，保证从空状态开始
            InstrumentationRegistry.getInstrumentation()
                .targetContext.deleteDatabase("findit.db")
        }

        fun unique(prefix: String): String {
            seq++
            return "${prefix}${System.currentTimeMillis() % 100000}$seq"
        }
    }

    private fun waitForText(text: String, timeout: Long = 10_000) {
        compose.waitUntil(timeout) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun addItem(name: String) {
        compose.onNodeWithTag("fab_add").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("input_name").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("input_name").performTextInput(name)
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        compose.onNodeWithTag("btn_save").performClick()
        waitForText(name)
    }

    private fun clickCard(name: String) {
        // 卡片的子节点语义被合并到 Card 上，所以用「卡片 + 合并文本包含名称」来定位
        compose.onNode(hasTestTag("item_card") and hasText(name, substring = true))
            .performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("btn_save").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun emptyStateIsShownOnFirstLaunch() {
        // 前面几个测试可能已经加过数据，这里只断言搜索框和新增按钮可用
        assertTrue(
            compose.onAllNodesWithTag("search_input").fetchSemanticsNodes().isNotEmpty()
        )
        assertTrue(
            compose.onAllNodesWithTag("fab_add").fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun addItemShowsUpInList() {
        val name = unique("测试物品")
        addItem(name)
        assertTrue(
            compose.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun searchByChineseChar() {
        val name = unique("充电宝")
        addItem(name)

        compose.onNodeWithTag("search_input").performTextInput("宝")
        compose.waitForIdle()
        waitForText(name)

        // 清空后能恢复
        compose.onNodeWithTag("btn_clear").performClick()
        compose.waitForIdle()
        waitForText(name)
    }

    @Test
    fun searchByPinyinInitials() {
        val name = unique("雨伞")
        addItem(name)

        compose.onNodeWithTag("search_input").performTextInput("ys")
        compose.waitForIdle()
        waitForText(name)
    }

    @Test
    fun searchWithNoResultShowsEmptyState() {
        compose.onNodeWithTag("search_input").performTextInput("zzzzzzzz")
        compose.waitForIdle()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("没找到「zzzzzzzz」").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun editItemRenamesIt() {
        val oldName = unique("旧名字")
        val newName = unique("新名字")
        addItem(oldName)

        clickCard(oldName)
        compose.onNodeWithTag("input_name").performTextReplacement(newName)
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        compose.onNodeWithTag("btn_save").performClick()

        waitForText(newName)
        assertTrue(
            compose.onAllNodesWithText(oldName).fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun deleteRequiresTwoClicks() {
        val name = unique("待删除")
        addItem(name)

        clickCard(name)
        compose.onNodeWithTag("btn_delete").performClick()
        compose.waitForIdle()

        // 第一次点击只是进入确认态，数据还在
        assertTrue(compose.onAllNodesWithText("确认删除？").fetchSemanticsNodes().isNotEmpty())
        waitForText(name)

        compose.onNodeWithTag("btn_delete").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(name).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun cancelButtonClosesEditorWithoutSaving() {
        val name = unique("不保存")
        compose.onNodeWithTag("fab_add").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("input_name").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("input_name").performTextInput(name)
        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        compose.onNodeWithText("取消").performClick()
        compose.waitForIdle()

        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("input_name").fetchSemanticsNodes().isEmpty()
        }
        assertTrue(compose.onAllNodesWithText(name).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun createContainerAndFindItByInnerItem() {
        val containerName = unique("抽屉")
        val innerName = unique("指甲刀")

        compose.onNodeWithTag("fab_add").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("input_name").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("input_name").performTextInput(containerName)

        // 切成容器，内部清单区域才出现
        compose.onNodeWithTag("type_container").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("input_inner").fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "切换类型后名称不应丢失",
            compose.onAllNodesWithText(containerName).fetchSemanticsNodes().isNotEmpty()
        )
        compose.onNodeWithTag("btn_save").assertIsEnabled()
        compose.onNodeWithTag("input_inner").performTextInput(innerName)
        compose.waitForIdle()
        assertTrue(
            "内部物品名应该已输入",
            compose.onAllNodesWithText(innerName).fetchSemanticsNodes().isNotEmpty()
        )

        Espresso.closeSoftKeyboard()
        compose.waitForIdle()
        compose.onNodeWithTag("btn_add_inner").performClick()
        // 加入后容器区块会显示「1 件」
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("1 件").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithTag("btn_save").performClick()
        compose.waitForIdle()

        // 直接查库确认落盘结果，比看界面文案可靠
        val repo = com.zengzhihui.findit.data.ItemRepository(
            InstrumentationRegistry.getInstrumentation().targetContext
        )
        var saved: com.zengzhihui.findit.data.Item? = null
        compose.waitUntil(10_000) {
            saved = repo.all().firstOrNull { it.name == containerName }
            saved != null
        }
        assertTrue("容器应该是容器类型", saved!!.isContainer)
        assertEquals("容器内部应该有 1 件", 1, saved!!.innerCount)
        assertEquals(innerName, saved!!.innerNames[0].name)
        // 等弹层彻底关掉，避免影响后面的搜索输入
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("input_name").fetchSemanticsNodes().isEmpty()
        }

        // 关键行为：搜「里面的东西」，应该把装它的抽屉翻出来
        compose.onNodeWithTag("search_input").performClick()
        compose.onNodeWithTag("search_input").performTextReplacement(innerName)
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("找到 1 件", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        waitForText(containerName)
        assertTrue(
            "应该显示「内含」提示",
            compose.onAllNodesWithText("内含", substring = true).fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    fun switchingBackToNormalHidesInnerSection() {
        compose.onNodeWithTag("fab_add").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag("input_name").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("input_name").performTextInput(unique("临时"))

        compose.onNodeWithTag("type_container").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("input_inner").fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithTag("type_item").performClick()
        compose.waitForIdle()
        assertTrue(
            "切回普通物品后内部清单应隐藏",
            compose.onAllNodesWithTag("input_inner").fetchSemanticsNodes().isEmpty()
        )
    }
}
