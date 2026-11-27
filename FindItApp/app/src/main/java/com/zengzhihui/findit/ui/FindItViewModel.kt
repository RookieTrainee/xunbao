package com.zengzhihui.findit.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zengzhihui.findit.data.Item
import com.zengzhihui.findit.data.ItemRepository
import com.zengzhihui.findit.search.MatchKind
import com.zengzhihui.findit.search.SearchEngine
import com.zengzhihui.findit.search.SearchHit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UiState(
    val query: String = "",
    val rows: List<SearchHit> = emptyList(),
    val total: Int = 0,
    val containerCount: Int = 0,
    val innerCount: Int = 0,
    val loading: Boolean = true,
    val imageBytes: Long = 0L
)

/** 编辑弹层提交上来的内容。 */
data class ItemDraft(
    val name: String,
    val imageUri: Uri?,
    val removeImage: Boolean,
    val createdAt: Long,
    val isContainer: Boolean,
    val innerNames: List<String>
)

class FindItViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = ItemRepository(app)

    private val _query = MutableStateFlow("")
    private val _all = MutableStateFlow<List<Item>>(emptyList())
    private val _loading = MutableStateFlow(true)
    private val _imageBytes = MutableStateFlow(0L)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    val state: StateFlow<UiState> =
        combine(_query, _all, _loading, _imageBytes) { q, all, loading, bytes ->
            val rows = if (q.isBlank()) {
                all.map { SearchHit(it, 0, MatchKind.NONE) }
            } else {
                SearchEngine.search(all, q)
            }
            UiState(
                query = q,
                rows = rows,
                total = all.size,
                containerCount = all.count { it.isContainer },
                innerCount = all.sumOf { it.innerCount },
                loading = loading,
                imageBytes = bytes
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val (items, bytes) = withContext(Dispatchers.IO) {
                repo.all() to repo.imageBytes()
            }
            _all.value = items
            _imageBytes.value = bytes
            _loading.value = false
        }
    }

    fun setQuery(q: String) {
        _query.value = q
    }

    fun save(existing: Item?, draft: ItemDraft, onDone: (Boolean) -> Unit) {
        if (draft.name.isBlank()) {
            onDone(false)
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                if (existing == null) {
                    repo.add(
                        name = draft.name,
                        imageUri = draft.imageUri,
                        createdAt = draft.createdAt,
                        isContainer = draft.isContainer,
                        innerNames = draft.innerNames
                    ) > 0
                } else {
                    repo.update(
                        old = existing,
                        name = draft.name,
                        newImageUri = draft.imageUri,
                        removeImage = draft.removeImage,
                        createdAt = draft.createdAt,
                        isContainer = draft.isContainer,
                        innerNames = draft.innerNames
                    )
                }
            }
            refresh()
            val msg = when {
                !ok -> "保存失败"
                existing == null -> if (draft.isContainer) "容器已收录" else "已收进「寻宝」"
                else -> "已更新"
            }
            _messages.tryEmit(msg)
            onDone(ok)
        }
    }

    fun delete(item: Item, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { repo.delete(item) }
            refresh()
            _messages.tryEmit(if (ok) "已删除" else "删除失败")
            onDone(ok)
        }
    }
}
