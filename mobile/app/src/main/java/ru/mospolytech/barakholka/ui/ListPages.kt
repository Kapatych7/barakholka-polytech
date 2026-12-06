package ru.mospolytech.barakholka.ui

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.mospolytech.barakholka.R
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

internal fun LinearLayout.loadingView(text: String = "Загрузка…") {
    val box = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(context.dp(16), context.dp(36), context.dp(16), context.dp(36))
    }
    box.addView(ProgressBar(context).apply {
        indeterminateTintList = android.content.res.ColorStateList.valueOf(PolytechColors.BG_ACCENT)
    }, LinearLayout.LayoutParams(context.dp(28), context.dp(28)).apply { bottomMargin = context.dp(10) })
    box.addView(android.widget.TextView(context).apply {
        this.text = text
        applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
    })
    addView(box, LinearLayout.LayoutParams(-1, -2))
}

internal fun <T> LinearLayout.listPage(
    page: ListPage<T>,
    emptyIcon: Int = R.drawable.ic_search,
    emptyTitle: String,
    emptySubtitle: String = "",
    emptyActionLabel: String? = null,
    onEmptyAction: (() -> Unit)? = null,
    reload: () -> Unit,
    more: () -> Unit,
    show: LinearLayout.(List<T>) -> Unit,
) {
    removeAllViews()
    if (page.items.isEmpty()) {
        when {
            page.loading -> loadingView("Загрузка…")
            page.error != null -> addView(
                context.emptyStateView(
                    iconRes = R.drawable.ic_flag,
                    title = "Не удалось загрузить",
                    subtitle = page.error,
                    actionLabel = "Повторить",
                    onAction = reload,
                ),
                LinearLayout.LayoutParams(-1, -2),
            )
            else -> addView(
                context.emptyStateView(
                    iconRes = emptyIcon,
                    title = emptyTitle,
                    subtitle = emptySubtitle,
                    actionLabel = emptyActionLabel,
                    onAction = onEmptyAction,
                ),
                LinearLayout.LayoutParams(-1, -2),
            )
        }
        return
    }
    show(page.items)
    if (page.error != null) {
        addView(context.infoBannerView(page.error, PolytechColors.TEXT_DANGER), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = context.dp(8)
            bottomMargin = context.dp(8)
        })
        polytechButton("Повторить", PolytechButtonStyle.SECONDARY, gap = 8, onClick = reload)
    } else if (page.hasMore) {
        polytechButton(
            if (page.loading) "Загрузка…" else "Показать ещё",
            PolytechButtonStyle.SECONDARY,
            gap = 8,
            onClick = more,
        ).apply {
            isEnabled = !page.loading
            (layoutParams as LinearLayout.LayoutParams).topMargin = context.dp(8)
        }
    }
}
