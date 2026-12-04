package ru.mospolytech.barakholka.ui

import android.app.Application
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.mospolytech.barakholka.R
import ru.mospolytech.barakholka.data.Offer
import ru.mospolytech.barakholka.data.Person

private val PROFILE_TABS = listOf("active", "closed", "archived")

data class TabCounts(
    val active: Int = 0,
    val closed: Int = 0,
    val archived: Int = 0,
)

class ProfileViewModel(application: Application) : MarketplaceModel(application) {
    val profile = ScreenRequest<Person>(viewModelScope)
    val adsPage = PagedList<Offer>(viewModelScope, Offer::id)
    val statusUpdate = ScreenRequest<Unit>(viewModelScope)

    private val countsFlow = MutableStateFlow(TabCounts())
    val counts = countsFlow.asStateFlow()

    var selectedTabIndex: Int = 0
        private set

    val currentStatus: String get() = PROFILE_TABS[selectedTabIndex]

    fun loadProfile() = profile.run { api.profile() }

    fun selectTab(index: Int) {
        selectedTabIndex = index.coerceIn(0, 2)
        loadAds(reset = true)
    }

    fun loadAds(reset: Boolean = true) {
        val status = currentStatus
        adsPage.load(reset) { offset ->
            val page = api.myAds(status, offset)
            if (offset == 0) {
                countsFlow.value = when (status) {
                    "active" -> countsFlow.value.copy(active = page.pagination.total)
                    "closed" -> countsFlow.value.copy(closed = page.pagination.total)
                    "archived" -> countsFlow.value.copy(archived = page.pagination.total)
                    else -> countsFlow.value
                }
            }
            page
        }
    }

    fun refreshCounts() {
        viewModelScope.launch {
            runCatching {
                coroutineScope {
                    val a = async { api.myAds("active", 0).pagination.total }
                    val c = async { api.myAds("closed", 0).pagination.total }
                    val ar = async { api.myAds("archived", 0).pagination.total }
                    TabCounts(a.await(), c.await(), ar.await())
                }
            }.onSuccess { countsFlow.value = it }
        }
    }

    fun changeAdStatus(adId: Int, action: String) = statusUpdate.run {
        api.status(adId, action)
        Unit
    }

    fun logout() = marketplace.sessions.clear()
}

class MyAdsViewModel(application: Application) : MarketplaceModel(application) {
    val page = PagedList<Offer>(viewModelScope, Offer::id)
    val statusUpdate = ScreenRequest<Unit>(viewModelScope)
    var selectedTabIndex: Int = 0
        private set

    fun selectTab(index: Int) {
        selectedTabIndex = index.coerceIn(0, 2)
        load(reset = true)
    }

    fun load(reset: Boolean = true) = page.load(reset) { offset ->
        api.myAds(PROFILE_TABS[selectedTabIndex], offset)
    }

    fun changeAdStatus(adId: Int, action: String) = statusUpdate.run {
        api.status(adId, action)
        Unit
    }
}

/**
 * Экраны 09 / 09b / 09c · Профиль
 */
class ProfileFragment : ScreenFragment("Профиль") {
    private val model by viewModels<ProfileViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        heading("Профиль", gap = 14)

        val aboutHost = section(gap = 18)

        sectionTitle("Мои объявления", gap = 10)

        val tabs = PolytechSegmentedTabs(context) { idx ->
            model.selectTab(idx)
        }
        tabs.setSelected(model.selectedTabIndex)
        tabs.setLabels(listOf("Активные · 0", "Закрытые · 0", "Архив · 0"))
        item(tabs, 12)

        val adsHost = section(gap = 12)

        val hintHost = section(gap = 16)

        // Spacer pushes logout button to the bottom when list is short
        addView(View(context), LinearLayout.LayoutParams(-1, 0, 1f))

        polytechButton("Выйти из аккаунта", PolytechButtonStyle.DESTRUCTIVE_OUTLINE, gap = 4) {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Выйти из аккаунта?")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Выйти") { _, _ -> model.logout() }
                .show()
        }

        fun updateHint() {
            hintHost.removeAllViews()
            val message = when (model.currentStatus) {
                "closed" -> "Закрытые объявления можно снова открыть или перенести в архив через меню ⋮"
                "archived" -> "Архивные объявления скрыты из ленты и сохраняются для истории переписок"
                else -> null
            }
            if (message != null) {
                hintHost.addView(
                    context.infoBannerView(message, PolytechColors.BG_ACCENT),
                    LinearLayout.LayoutParams(-1, -2),
                )
            }
        }

        fun openAdMenu(offer: Offer) {
            val actions = buildList {
                if (offer.status in setOf("active", "closed")) {
                    add(SheetAction("Редактировать") { go(R.id.editor, bundleOf("adId" to offer.id)) })
                }
                if (offer.status == "active") {
                    add(SheetAction("Закрыть объявление") { confirmStatus(offer.id, "Закрыть объявление?", "close") })
                } else if (offer.status == "closed") {
                    add(SheetAction("Открыть снова") { model.changeAdStatus(offer.id, "reopen") })
                }
                if (offer.status in setOf("active", "closed")) {
                    add(SheetAction("В архив", PolytechColors.TEXT_DANGER) {
                        confirmStatus(offer.id, "Перенести объявление в архив?", "archive")
                    })
                }
                add(SheetAction("Открыть карточку") { go(R.id.ad, bundleOf("adId" to offer.id)) })
            }
            showDarkActionSheet(requireContext(), offer.title, actions)
        }

        watch(model.profile.state) { state ->
            aboutHost.removeAllViews()
            when (state) {
                is RequestState.Ready -> {
                    val user = state.data
                    val card = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(context.dp(16), context.dp(16), context.dp(16), context.dp(16))
                        background = context.roundedDrawable(PolytechColors.BG_SURFACE, PolytechRadius.LG.toFloat(), PolytechColors.BORDER_SUBTLE)
                    }
                    card.addView(context.avatarView(user.initials, 56, gradient = true))
                    val info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                    info.addView(TextView(context).apply {
                        text = user.fullName
                        applyStyle(PolytechType.HEADING_H2, PolytechColors.TEXT_PRIMARY)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    })
                    user.email?.let { mail ->
                        info.addView(TextView(context).apply {
                            text = mail
                            applyStyle(PolytechType.BODY_COMPACT, PolytechColors.TEXT_ACCENT)
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(2) })
                    }
                    info.addView(TextView(context).apply {
                        text = memberSinceLabel(user.createdAt)
                        applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(3) })
                    card.addView(info, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = context.dp(14) })
                    aboutHost.addView(card, LinearLayout.LayoutParams(-1, -2))
                }
                is RequestState.Failed -> aboutHost.addView(
                    context.emptyStateView(
                        iconRes = R.drawable.ic_user,
                        title = "Не удалось загрузить профиль",
                        subtitle = state.message,
                        actionLabel = "Повторить",
                        onAction = { model.loadProfile() },
                    ),
                )
                else -> aboutHost.loadingView("Загружаем профиль…")
            }
        }

        watch(model.counts) { counts ->
            tabs.setLabels(
                listOf(
                    "Активные · ${counts.active}",
                    "Закрытые · ${counts.closed}",
                    "Архив · ${counts.archived}",
                ),
            )
        }

        watch(model.adsPage.state) { page ->
            updateHint()
            val (emptyTitle, emptySubtitle, actionLabel) = when (model.currentStatus) {
                "active" -> Triple(
                    "Активных объявлений нет",
                    "Разместите первое объявление для студентов Политеха",
                    "Подать объявление",
                )
                "closed" -> Triple(
                    "Закрытых объявлений нет",
                    "Сюда попадут объявления, которые вы временно сняли с публикации",
                    null,
                )
                else -> Triple(
                    "Архив пуст",
                    "Архивные объявления скрыты из ленты и сохраняются для истории переписок",
                    null,
                )
            }
            adsHost.listPage(
                page = page,
                emptyIcon = R.drawable.ic_home,
                emptyTitle = emptyTitle,
                emptySubtitle = emptySubtitle,
                emptyActionLabel = actionLabel,
                onEmptyAction = if (actionLabel != null) ({ go(R.id.editor) }) else null,
                reload = { model.loadAds(reset = true) },
                more = { model.loadAds(reset = false) },
            ) { items ->
                items.forEach { offer ->
                    addView(
                        context.myAdCard(
                            offer = offer,
                            onOpen = { go(R.id.ad, bundleOf("adId" to offer.id)) },
                            onMoreClick = { openAdMenu(offer) },
                        ),
                        LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(10) },
                    )
                }
            }
        }

        watch(model.statusUpdate.state) { state ->
            when (state) {
                is RequestState.Ready -> {
                    model.statusUpdate.reset()
                    showInfo("Статус объявления обновлён")
                    model.refreshCounts()
                    model.loadAds(reset = true)
                }
                is RequestState.Failed -> {
                    showError(state.message)
                    model.statusUpdate.reset()
                }
                else -> Unit
            }
        }

        if (model.profile.state.value !is RequestState.Ready) model.loadProfile()
        model.refreshCounts()
        model.loadAds(reset = true)
    }

    private fun confirmStatus(adId: Int, title: String, action: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Подтвердить") { _, _ -> model.changeAdStatus(adId, action) }
            .show()
    }
}

class MyAdsFragment : ScreenFragment("Мои объявления", back = true) {
    private val model by viewModels<MyAdsViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        val tabs = PolytechSegmentedTabs(context) { idx -> model.selectTab(idx) }
        tabs.setLabels(listOf("Активные", "Закрытые", "Архив"))
        tabs.setSelected(model.selectedTabIndex)
        item(tabs, 12)

        val results = section(gap = 0)
        watch(model.page.state) { page ->
            results.listPage(
                page = page,
                emptyIcon = R.drawable.ic_home,
                emptyTitle = "Объявлений нет",
                emptySubtitle = "Здесь появятся ваши объявления выбранного статуса",
                emptyActionLabel = "Подать объявление",
                onEmptyAction = { go(R.id.editor) },
                reload = { model.load() },
                more = { model.load(false) },
            ) { items ->
                items.forEach { offer ->
                    addView(
                        context.myAdCard(
                            offer = offer,
                            onOpen = { go(R.id.ad, bundleOf("adId" to offer.id)) },
                            onMoreClick = {
                                val actions = buildList {
                                    if (offer.status in setOf("active", "closed")) {
                                        add(SheetAction("Редактировать") { go(R.id.editor, bundleOf("adId" to offer.id)) })
                                    }
                                    if (offer.status == "active") {
                                        add(SheetAction("Закрыть") { model.changeAdStatus(offer.id, "close") })
                                    } else if (offer.status == "closed") {
                                        add(SheetAction("Открыть снова") { model.changeAdStatus(offer.id, "reopen") })
                                    }
                                    if (offer.status in setOf("active", "closed")) {
                                        add(SheetAction("В архив", PolytechColors.TEXT_DANGER) {
                                            model.changeAdStatus(offer.id, "archive")
                                        })
                                    }
                                }
                                showDarkActionSheet(requireContext(), offer.title, actions)
                            },
                        ),
                        LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(10) },
                    )
                }
            }
        }
        watch(model.statusUpdate.state) { state ->
            when (state) {
                is RequestState.Ready -> {
                    model.statusUpdate.reset()
                    model.load()
                }
                is RequestState.Failed -> {
                    showError(state.message)
                    model.statusUpdate.reset()
                }
                else -> Unit
            }
        }
        model.load()
    }
}
