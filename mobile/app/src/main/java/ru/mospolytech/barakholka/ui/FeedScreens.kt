package ru.mospolytech.barakholka.ui

import android.app.Application
import android.os.Bundle
import android.text.InputType
import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import ru.mospolytech.barakholka.R
import ru.mospolytech.barakholka.data.AdDetails
import ru.mospolytech.barakholka.data.Offer
import ru.mospolytech.barakholka.data.Option

internal const val FILTERS = "feed_filters"
private val SORT_ORDER = linkedMapOf(
    "created_at_desc" to "Сначала новые",
    "price_asc" to "Сначала дешевле",
    "price_desc" to "Сначала дороже",
)
private val PRICE_INPUT = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL

data class FeedFilters(
    val category: Int? = null,
    val location: Int? = null,
    val low: String? = null,
    val high: String? = null,
    val sort: String? = null,
) {
    fun bundle(): Bundle = bundleOf(
        "category_id" to (category ?: 0), "location_id" to (location ?: 0),
        "min_price" to low, "max_price" to high, "sort" to sort,
    )

    fun query(text: String): Map<String, String> = buildMap {
        category?.let { put("category_id", it.toString()) }
        location?.let { put("location_id", it.toString()) }
        low?.let { put("min_price", it) }
        high?.let { put("max_price", it) }
        sort?.let { put("sort", it) }
        text.takeIf { it.isNotBlank() }?.let { put("q", it) }
    }

    companion object {
        fun from(bundle: Bundle) = FeedFilters(
            bundle.getInt("category_id").takeIf { it != 0 },
            bundle.getInt("location_id").takeIf { it != 0 },
            bundle.getString("min_price"),
            bundle.getString("max_price"),
            bundle.getString("sort"),
        )
    }
}

data class Dictionaries(val categories: List<Option>, val locations: List<Option>)

private suspend fun ru.mospolytech.barakholka.data.MarketplaceApi.dictionaries(): Dictionaries = coroutineScope {
    val categories = async { categories().items }
    val locations = async { locations().items }
    Dictionaries(categories.await(), locations.await())
}

internal fun loadDictionaries(
    request: ScreenRequest<Dictionaries>,
    service: ru.mospolytech.barakholka.data.MarketplaceApi,
) = request.run { service.dictionaries() }

class FeedViewModel(application: Application) : MarketplaceModel(application) {
    val page = PagedList<Offer>(viewModelScope, Offer::id)
    var search = ""
        private set
    var filters = FeedFilters()
        private set

    fun applyFilters(next: FeedFilters) {
        filters = next
        load()
    }

    fun search(query: String) {
        search = query
        load()
    }

    fun load(reset: Boolean = true) = page.load(reset) { offset -> api.feed(filters.query(search), offset) }
}

class FiltersViewModel(application: Application) : MarketplaceModel(application) {
    val options = ScreenRequest<Dictionaries>(viewModelScope)
    fun load() = loadDictionaries(options, api)
}

class AdViewModel(application: Application) : MarketplaceModel(application) {
    val details = ScreenRequest<AdDetails>(viewModelScope)
    val thread = ScreenRequest<Int>(viewModelScope)
    val updated = ScreenRequest<Unit>(viewModelScope)

    fun load(id: Int) = details.run { api.ad(id) }
    fun openChat(id: Int) = thread.run { api.openChat(id).id }
    fun changeStatus(id: Int, action: String) = updated.run { api.status(id, action); Unit }
}

class FeedFragment : ScreenFragment("Лента") {
    private val model by viewModels<FeedViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        heading("Лента")
        val search = input("Найти объявление", value = model.search)
        action("Найти") { model.search(search.value.trim()) }
        action("Фильтры", secondary = true) { go(R.id.filters, bundleOf(FILTERS to model.filters.bundle())) }
        val results = section()
        val filters = findNavController().getBackStackEntry(R.id.feed).savedStateHandle
        watch(filters.getStateFlow(FILTERS, Bundle())) { model.applyFilters(FeedFilters.from(it)) }
        watch(model.page.state) { page ->
            results.listPage(page, "По этому запросу объявлений нет.", { model.load() }, { model.load(false) }) {
                offerCard(it) { go(R.id.ad, bundleOf("adId" to it.id)) }
            }
        }
    }
}

class FiltersFragment : ScreenFragment("Фильтры", back = true) {
    private val model by viewModels<FiltersViewModel>()

    override fun render(content: LinearLayout) {
        val filters = FeedFilters.from(arguments?.getBundle(FILTERS) ?: Bundle())
        watch(model.options.state) { state ->
            content.removeAllViews()
            when (state) {
                is RequestState.Ready -> showFilters(content, state.data, filters)
                is RequestState.Failed -> {
                    content.label(state.message)
                    content.action("Повторить") { model.load() }
                }
                else -> content.label("Загружаем фильтры…")
            }
        }
        if (model.options.state.value !is RequestState.Ready) model.load()
    }

    private fun showFilters(content: LinearLayout, options: Dictionaries, active: FeedFilters) = with(content) {
        val categories = listOf(Option(0, "Все категории", null)) + options.categories
        val locations = listOf(Option(0, "Все места", null)) + options.locations
        var category = categories.find { it.id == active.category } ?: categories.first()
        var location = locations.find { it.id == active.location } ?: locations.first()
        var sort = active.sort ?: SORT_ORDER.keys.first()
        choice("Категория", categories, category, Option::name) { category = it }
        choice("Место встречи", locations, location, Option::name) { location = it }
        choice("Сортировка", SORT_ORDER.keys.toList(), sort, { SORT_ORDER.getValue(it) }) { sort = it }
        val low = input("Цена от", PRICE_INPUT, active.low.orEmpty())
        val high = input("Цена до", PRICE_INPUT, active.high.orEmpty())
        action("Применить") {
            val minimum = parsePrice(low.value)
            val maximum = parsePrice(high.value)
            val leftOk = low.validate(if (low.value.isBlank() || minimum != null) null else "Укажите цену от 0")
            val rightOk = high.validate(when {
                high.value.isNotBlank() && maximum == null -> "Укажите цену от 0"
                minimum != null && maximum != null && maximum < minimum -> "Цена до меньше цены от"
                else -> null
            })
            if (leftOk && rightOk) {
                apply(FeedFilters(
                    category.id.takeIf { it > 0 }, location.id.takeIf { it > 0 },
                    minimum?.toPlainString(), maximum?.toPlainString(), sort,
                ))
            }
        }
        action("Сбросить", secondary = true) { apply(FeedFilters()) }
    }

    private fun apply(value: FeedFilters) {
        val navigation = findNavController()
        navigation.previousBackStackEntry?.savedStateHandle?.set(FILTERS, value.bundle())
        navigation.popBackStack()
    }
}

class AdFragment : ScreenFragment("Объявление", back = true) {
    private val model by viewModels<AdViewModel>()

    override fun render(content: LinearLayout) {
        val details = content.section()
        val notice = content.notice()
        watch(model.details.state) { state ->
            details.removeAllViews()
            when (state) {
                is RequestState.Ready -> showAd(details, state.data)
                is RequestState.Failed -> {
                    details.label(state.message)
                    details.action("Повторить") { model.load(adId) }
                }
                else -> details.label("Загружаем объявление…")
            }
        }
        watch(model.thread.state) { state ->
            if (state is RequestState.Ready) {
                model.thread.reset()
                go(R.id.thread, bundleOf("chatId" to state.data))
            } else if (state !is RequestState.Idle) notice.notice(state.feedback("Открываем чат…"))
        }
        watch(model.updated.state) { state ->
            if (state is RequestState.Ready) {
                model.updated.reset()
                notice.notice(null)
                model.load(adId)
            } else if (state !is RequestState.Idle) notice.notice(state.feedback("Обновляем объявление…"))
        }
        model.load(adId)
    }

    private fun showAd(content: LinearLayout, ad: AdDetails) = with(content) {
        heading(ad.title)
        label(formatPrice(ad.price), 24f)
        if (ad.status != "active") label(statusLabel(ad.status))
        ad.images.sortedByDescending { it.isMain }.forEach { picture(it.imageUrl, "Фотография объявления") }
        card {
            label(ad.description)
            label(ad.category.name)
        }
        card {
            label("Место встречи", 18f)
            label(ad.location.name)
            ad.location.address?.let { label(it) }
        }
        label("Продавец: ${ad.seller.fullName}")
        if (model.currentUserId == ad.seller.id) {
            if (ad.status in setOf("active", "closed")) {
                action("Редактировать") { go(R.id.editor, bundleOf("adId" to ad.id)) }
                if (ad.status == "active") {
                    action("Закрыть", secondary = true) { confirm("Закрыть объявление?", "close") }
                } else {
                    action("Открыть снова", secondary = true) { model.changeStatus(adId, "reopen") }
                }
                action("В архив", secondary = true) { confirm("Перенести объявление в архив?", "archive") }
            }
        } else if (ad.status == "active") {
            action("Написать продавцу") { model.openChat(adId) }
            action("Пожаловаться", secondary = true) { go(R.id.complaint, bundleOf("adId" to ad.id)) }
        }
    }

    private fun confirm(title: String, action: String) {
        MaterialAlertDialogBuilder(requireContext()).setTitle(title)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Подтвердить") { _, _ -> model.changeStatus(adId, action) }
            .show()
    }
}

internal fun LinearLayout.offerCard(offer: Offer, open: () -> Unit) = card {
    offer.mainImageUrl?.let { picture(it, "Фото объявления", 150) }
    label(formatPrice(offer.price), 20f)
    if (offer.status != "active") label(statusLabel(offer.status), 14f)
    action(offer.title, secondary = true, click = open)
}
