package com.zengzhihui.findit.ui

import android.app.DatePickerDialog as AndroidDatePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zengzhihui.findit.data.ImageStore
import com.zengzhihui.findit.data.Item
import java.io.File
import java.util.Calendar

/**
 * 新增 / 编辑物品的底部弹层。
 *
 * 有两种形态：
 * - 普通物品：图片 + 名称 + 时间
 * - 容器：多一块「容器内部」，把里面装的东西按名字批量记下来，不用一个个拍照
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ItemEditorSheet(
    initial: Item?,
    onDismiss: () -> Unit,
    onSave: (ItemDraft) -> Unit,
    onDelete: (() -> Unit)?
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var createdAt by remember { mutableLongStateOf(initial?.createdAt ?: System.currentTimeMillis()) }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var removeImage by remember { mutableStateOf(false) }
    var isContainer by remember { mutableStateOf(initial?.isContainer ?: false) }
    var innerInput by remember { mutableStateOf("") }
    var armedDelete by remember { mutableStateOf(false) }

    val innerNames = remember {
        mutableStateListOf<String>().apply {
            initial?.innerNames?.forEach { add(it.name) }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            pickedUri = uri
            removeImage = false
        }
    }

    val hasImage = pickedUri != null || (!removeImage && !initial?.imagePath.isNullOrBlank())

    // 把输入框里的内容按顿号/逗号/空格拆成多条，支持一次录一串
    fun commitInnerInput() {
        val parts = innerInput
            .split('、', ',', '，', ';', '；', ' ', '\u3000', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        parts.forEach { p -> if (innerNames.none { it == p }) innerNames.add(p) }
        innerInput = ""
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Surface,
        scrimColor = Scrim,
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 6.dp)) {
                Box(
                    Modifier
                        .size(width = 38.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(DragHandle)
                )
            }
        },
        modifier = Modifier.testTag("editor_sheet")
    ) {
        Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Text(
                if (initial == null) "添加物品" else "编辑物品",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Ink
            )

            Spacer(Modifier.height(16.dp))

            // ---- 图片 ----
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(FieldBg)
                    .drawBehind {
                        val stroke = 1.5.dp.toPx()
                        drawRoundRect(
                            color = DashedBorder,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(size.width - stroke, size.height - stroke),
                            cornerRadius = CornerRadius(14.dp.toPx()),
                            style = Stroke(
                                width = stroke,
                                pathEffect = PathEffect.dashPathEffect(
                                    floatArrayOf(9.dp.toPx(), 6.dp.toPx()), 0f
                                )
                            )
                        )
                    }
                    .clickable {
                        picker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    .testTag("image_picker")
            ) {
                if (hasImage) {
                    val model: Any? = pickedUri
                        ?: initial?.imagePath?.let { File(ImageStore.dir(context), it) }
                    AsyncImage(
                        model = model,
                        contentDescription = "物品图片",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.AddPhotoAlternate,
                            contentDescription = null,
                            tint = Ink3,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text("从图库选择图片（可不加）", fontSize = 12.5.sp, color = Ink3)
                    }
                }

                if (hasImage) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(26.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(Ink.copy(alpha = 0.66f))
                            .clickable {
                                pickedUri = null
                                removeImage = true
                            }
                            .testTag("btn_remove_image"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "移除图片",
                            tint = OnAccent,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ---- 名称 ----
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(40) },
                label = { Text(if (isContainer) "容器名称" else "物品名称") },
                placeholder = {
                    Text(if (isContainer) "比如：床头柜抽屉、储物箱" else "比如：充电宝、身份证、雨伞")
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_name")
            )

            Spacer(Modifier.height(14.dp))

            // ---- 类型 ----
            Text("类型", fontSize = 12.sp, color = Ink2, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(7.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TypeChip(
                    label = "普通物品",
                    icon = Icons.Rounded.Category,
                    selected = !isContainer,
                    onClick = { isContainer = false },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("type_item")
                )
                TypeChip(
                    label = "容器",
                    icon = Icons.Rounded.Inventory2,
                    selected = isContainer,
                    onClick = { isContainer = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("type_container")
                )
            }

            if (isContainer) {
                Spacer(Modifier.height(14.dp))
                ContainerSection(
                    innerNames = innerNames,
                    input = innerInput,
                    onInputChange = { innerInput = it },
                    onCommit = { commitInnerInput() },
                    onRemove = { innerNames.remove(it) }
                )
            }

            Spacer(Modifier.height(14.dp))

            // ---- 录入时间 ----
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(FieldBg)
                    .drawBehind {
                        val stroke = 1.dp.toPx()
                        drawRoundRect(
                            color = Line,
                            topLeft = Offset(stroke / 2f, stroke / 2f),
                            size = Size(size.width - stroke, size.height - stroke),
                            cornerRadius = CornerRadius(12.dp.toPx()),
                            style = Stroke(width = stroke)
                        )
                    }
                    .clickable {
                        Calendar.getInstance().apply { timeInMillis = createdAt }.let { cal ->
                            AndroidDatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    Calendar.getInstance().apply {
                                        timeInMillis = createdAt
                                        set(Calendar.YEAR, y)
                                        set(Calendar.MONTH, m)
                                        set(Calendar.DAY_OF_MONTH, d)
                                    }.let { createdAt = it.timeInMillis }
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        }
                    }
                    .padding(horizontal = 14.dp)
                    .testTag("row_time"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Rounded.Event,
                    contentDescription = null,
                    tint = Ink2,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text("录入时间", fontSize = 13.sp, color = Ink2)
                Spacer(Modifier.weight(1f))
                Text(formatDateTime(createdAt), fontSize = 13.5.sp, color = Ink)
            }

        }

        // ---- 操作：固定在弹层底部，不随内容滚动 ----
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 26.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
                if (onDelete != null) {
                    TextButton(
                        onClick = { if (armedDelete) onDelete() else armedDelete = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.textButtonColors(
                            containerColor = if (armedDelete) Danger else DangerSoft,
                            contentColor = if (armedDelete) OnDanger else Danger
                        ),
                        modifier = Modifier
                            .height(46.dp)
                            .testTag("btn_delete")
                    ) {
                        Text(
                            if (armedDelete) "确认删除？" else "删除",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                }

                Spacer(Modifier.weight(1f))

                TextButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = ChipBg,
                        contentColor = Ink2
                    ),
                    modifier = Modifier.height(46.dp)
                ) {
                    Text("取消", fontSize = 14.sp)
                }

                Spacer(Modifier.width(10.dp))

                Button(
                    onClick = {
                        onSave(
                            ItemDraft(
                                name = name.trim(),
                                imageUri = pickedUri,
                                removeImage = removeImage,
                                createdAt = createdAt,
                                isContainer = isContainer,
                                innerNames = if (isContainer) innerNames.toList() else emptyList()
                            )
                        )
                    },
                    enabled = name.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = OnAccent,
                        disabledContainerColor = DisabledBg,
                        disabledContentColor = Ink3
                    ),
                    modifier = Modifier
                        .height(46.dp)
                        .testTag("btn_save")
                ) {
                    Text("保存", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** 容器内部清单：输入框 + 已添加的条目。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContainerSection(
    innerNames: List<String>,
    input: String,
    onInputChange: (String) -> Unit,
    onCommit: () -> Unit,
    onRemove: (String) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(ChipBg.copy(alpha = 0.55f))
            .padding(12.dp)
            .testTag("container_section")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.Inventory2,
                contentDescription = null,
                tint = AccentDark,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "容器内部",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = AccentDark
            )
            Spacer(Modifier.weight(1f))
            Text("${innerNames.size} 件", fontSize = 11.5.sp, color = Ink2)
        }

        Spacer(Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = onInputChange,
                placeholder = { Text("充电宝、数据线、耳机…", fontSize = 13.5.sp, color = Ink3) },
                singleLine = true,
                shape = RoundedCornerShape(11.dp),
                colors = fieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onCommit() }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_inner")
            )
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (input.isBlank()) DisabledBg else Accent)
                    .clickable(enabled = input.isNotBlank()) { onCommit() }
                    .testTag("btn_add_inner"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = "添加",
                    tint = if (input.isBlank()) Ink3 else OnAccent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Text(
            "多个物品用顿号或逗号隔开，可以一次加完",
            fontSize = 10.5.sp,
            color = Ink3,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp)
        )

        if (innerNames.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                innerNames.forEach { n ->
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Surface)
                            .padding(start = 9.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(n, fontSize = 12.5.sp, color = Ink)
                        Spacer(Modifier.width(3.dp))
                        Box(
                            Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { onRemove(n) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "移除 $n",
                                tint = Ink3,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypeChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) AccentSoft else FieldBg)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    color = if (selected) Accent.copy(alpha = 0.55f) else Line,
                    topLeft = Offset(stroke / 2f, stroke / 2f),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = CornerRadius(11.dp.toPx()),
                    style = Stroke(width = stroke)
                )
            }
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) AccentDark else Ink2,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            fontSize = 13.5.sp,
            color = if (selected) AccentDark else Ink2,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Accent.copy(alpha = 0.55f),
    unfocusedBorderColor = Line,
    focusedContainerColor = FieldBg,
    unfocusedContainerColor = FieldBg,
    focusedTextColor = Ink,
    unfocusedTextColor = Ink,
    focusedLabelColor = Accent,
    unfocusedLabelColor = Ink2,
    cursorColor = Accent
)
