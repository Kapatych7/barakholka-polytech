package ru.mospolytech.barakholka.ui

import android.view.View
import android.widget.LinearLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.mospolytech.barakholka.data.Page
import ru.mospolytech.barakholka.data.displayMessage

data class ListPage<T>(
    val items: List<T> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = false,
    val error: String? = null,
) {
    val hasMore: Boolean get() = items.size < total
}

class PagedList<T>(private val scope: CoroutineScope, private val key: (T) -> Int) {
    private val mutable = MutableStateFlow(ListPage<T>())
    val state = mutable.asStateFlow()
    private var job: Job? = null

    fun load(reset: Boolean, fetch: suspend (offset: Int) -> Page<T>) {
        if (!reset && (job?.isActive == true || !mutable.value.hasMore)) return
        if (reset) job?.cancel()
        val previous = mutable.value
        val offset = if (reset) 0 else previous.items.size
        mutable.value = previous.copy(loading = true, error = null)
        job = scope.launch {
            try {
                val page = fetch(offset)
                val combined = if (offset == 0) page.items else previous.items + page.items
                mutable.value = ListPage(
                    items = combined.distinctBy(key),
                    total = if (page.items.isEmpty() && offset > 0) offset else page.pagination.total,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                mutable.value = previous.copy(loading = false, error = e.displayMessage())
            }
        }
    }
}

internal fun <T> LinearLayout.listPage(
    page: ListPage<T>,
    empty: String,
    reload: () -> Unit,
    more: () -> Unit,
    show: LinearLayout.(T) -> Unit,
) {
    removeAllViews()
    if (page.items.isEmpty()) {
        label(when {
            page.loading -> "Загрузка…"
            page.error != null -> page.error
            else -> empty
        }).accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    page.items.forEach { show(it) }
    if (page.error != null) {
        if (page.items.isNotEmpty()) label(page.error)
        action("Повторить", secondary = true, click = reload)
    } else if (page.hasMore) {
        action(if (page.loading) "Загрузка…" else "Показать ещё", secondary = true, click = more)
            .isEnabled = !page.loading
    }
}
