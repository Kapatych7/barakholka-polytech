package ru.mospolytech.barakholka.ui

import android.app.Application
import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import coil.load
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.mospolytech.barakholka.R
import ru.mospolytech.barakholka.data.AdDetails
import ru.mospolytech.barakholka.data.AdPhoto
import ru.mospolytech.barakholka.data.MarketplaceApi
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
    val hasActiveFilters: Boolean
        get() = category != null || location != null || !low.isNullOrBlank() || !high.isNullOrBlank() ||
            (sort != null && sort != "created_at_desc")

    fun bundle(): Bundle = bundleOf(
        "category_id" to (category ?: 0),
        "location_id" to (location ?: 0),
        "min_price" to low,
        "max_price" to high,
        "sort" to sort,
    )

    fun query(text: String): Map<String, String> = buildMap {
        category?.let { put("category_id", it.toString()) }
        location?.let { put("location_id", it.toString()) }
        low?.takeIf { it.isNotBlank() }?.let { put("min_price", it) }
        high?.takeIf { it.isNotBlank() }?.let { put("max_price", it) }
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

internal suspend fun MarketplaceApi.dictionaries(): Dictionaries = coroutineScope {
    val categories = async { categories().items }
    val locations = async { locations().items }
    Dictionaries(categories.await(), locations.await())
}

class FeedViewModel(application: Application) : MarketplaceModel(application) {
    val page = PagedList<Offer>(viewModelScope, Offer::id)
    private val dictsFlow = MutableStateFlow<Dictionaries?>(null)
    val dicts = dictsFlow.asStateFlow()

    var search = ""
        private set
    var filters = FeedFilters()
        private set

    fun ensureDictionaries() {
        if (dictsFlow.value != null) return
        viewModelScope.launch {
            runCatching { api.dictionaries() }.onSuccess { dictsFlow.value = it }
        }
    }

    fun applyFilters(next: FeedFilters) {
        filters = next
        load()
    }

    fun setCategory(categoryId: Int?) {
        filters = filters.copy(category = categoryId)
        load()
    }

    fun clearLocation() {
        filters = filters.copy(location = null)
        load()
    }

    fun setSort(sort: String) {
        filters = filters.copy(sort = sort)
        load()
    }

    fun resetAll() {
        search = ""
        filters = FeedFilters()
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
    private val previewTotal = MutableStateFlow<Int?>(null)
    val matchingCount = previewTotal.asStateFlow()
    private var previewJob: Job? = null

    fun load() = options.run { api.dictionaries() }

    fun previewCount(filters: FeedFilters) {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            delay(200)
            try {
                previewTotal.value = api.feed(filters.query(""), 0).pagination.total
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                previewTotal.value = null
            }
        }
    }
}

class AdViewModel(application: Application) : MarketplaceModel(application) {
    val details = ScreenRequest<AdDetails>(viewModelScope)
    val thread = ScreenRequest<Int>(viewModelScope)
    val updated = ScreenRequest<Unit>(viewModelScope)

    fun load(id: Int) = details.run { api.ad(id) }
    fun openChat(id: Int) = thread.run { api.openChat(id).id }
    fun changeStatus(id: Int, action: String) = updated.run { api.status(id, action); Unit }
}

/**
 * Экраны 03 · Лента объявлений и 03b · Фильтры выключены
 */
class FeedFragment : ScreenFragment("Лента") {
    private val model by viewModels<FeedViewModel>()

    override fun topPaddingDp(): Int = 10

    override fun render(content: LinearLayout) = with(content) {
        val savedFilters = findNavController().getBackStackEntry(R.id.feed).savedStateHandle

        val searchBar = PolytechSearchBar(
            context = context,
            initialQuery = model.search,
            onSearch = { model.search(it) },
            onFiltersClick = { go(R.id.filters, bundleOf(FILTERS to model.filters.bundle())) },
        )
        item(searchBar, 10)

        val chipsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val chipsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(chipsRow, ViewGroup.LayoutParams(-2, -2))
        }
        item(chipsScroll, 10)

        val metaRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val countLabel = TextView(context).apply {
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        }
        metaRow.addView(countLabel, LinearLayout.LayoutParams(0, -2, 1f))

        val sortBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(8), context.dp(4), context.dp(4), context.dp(4))
            background = context.clickableRoundedDrawable(0x00000000, PolytechColors.BG_SURFACE_ALT, 8f)
        }
        val sortText = TextView(context).apply {
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_ACCENT)
        }
        sortBtn.addView(sortText)
        sortBtn.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_chevron_down)
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_ACCENT))
        }, LinearLayout.LayoutParams(context.dp(14), context.dp(14)).apply { marginStart = context.dp(4) })
        metaRow.addView(sortBtn)
        item(metaRow, 10)

        val results = section(gap = 0)

        fun renderControls() {
            val activeFilters = model.filters
            searchBar.setFiltersActive(activeFilters.hasActiveFilters)
            val currentSort = activeFilters.sort ?: SORT_ORDER.keys.first()
            sortText.text = SORT_ORDER[currentSort] ?: "Сначала новые"

            sortBtn.setOnClickListener {
                showDarkActionSheet(
                    context = requireContext(),
                    title = "Сортировка",
                    actions = SORT_ORDER.entries.map { (key, title) ->
                        SheetAction(
                            label = title,
                            selected = key == currentSort,
                            onClick = {
                                model.setSort(key)
                                savedFilters[FILTERS] = model.filters.bundle()
                                renderControls()
                            },
                        )
                    },
                )
            }

            val dicts = model.dicts.value
            chipsRow.removeAllViews()
            chipsRow.addView(
                context.polytechChip("Все", selected = activeFilters.category == null) {
                    model.setCategory(null)
                    savedFilters[FILTERS] = model.filters.bundle()
                    renderControls()
                },
                LinearLayout.LayoutParams(-2, -2).apply { marginEnd = context.dp(8) },
            )
            dicts?.categories?.forEach { cat ->
                val selected = activeFilters.category == cat.id
                chipsRow.addView(
                    context.polytechChip(cat.name, selected = selected) {
                        model.setCategory(if (selected) null else cat.id)
                        savedFilters[FILTERS] = model.filters.bundle()
                        renderControls()
                    },
                    LinearLayout.LayoutParams(-2, -2).apply { marginEnd = context.dp(8) },
                )
            }
            activeFilters.location?.let { locId ->
                val loc = dicts?.locations?.find { it.id == locId }
                if (loc != null) {
                    val short = loc.name.replace("Большая Семёновская", "Б. Семёновская")
                        .replace("Павла Корчагина", "П. Корчагина")
                    chipsRow.addView(
                        context.polytechChip(
                            label = short,
                            selected = true,
                            soft = true,
                            dotColor = PolytechColors.locationDotColor(loc.locationType),
                        ) {
                            model.clearLocation()
                            savedFilters[FILTERS] = model.filters.bundle()
                            renderControls()
                        },
                        LinearLayout.LayoutParams(-2, -2).apply { marginEnd = context.dp(8) },
                    )
                }
            }
        }

        fun renderPage(page: ListPage<Offer>) {
            countLabel.text = if (page.total > 0 || !page.loading) pluralizeAds(page.total) else "Загрузка…"
            val dicts = model.dicts.value
            val catMap = dicts?.categories?.associateBy { it.id }.orEmpty()
            val locMap = dicts?.locations?.associateBy { it.id }.orEmpty()
            val hasFilterOrSearch = model.filters.hasActiveFilters || model.search.isNotBlank()
            results.listPage(
                page = page,
                emptyIcon = R.drawable.ic_search,
                emptyTitle = "Ничего не найдено",
                emptySubtitle = if (hasFilterOrSearch) {
                    "Попробуйте изменить запрос или сбросить фильтры"
                } else {
                    "Объявлений пока нет — станьте первым!"
                },
                emptyActionLabel = if (hasFilterOrSearch) "Сбросить фильтры" else "Подать объявление",
                onEmptyAction = {
                    if (hasFilterOrSearch) {
                        searchBar.edit.setText("")
                        model.resetAll()
                        savedFilters[FILTERS] = FeedFilters().bundle()
                        renderControls()
                    } else {
                        go(R.id.editor)
                    }
                },
                reload = { model.load() },
                more = { model.load(false) },
            ) { items ->
                items.chunked(2).forEach { pair ->
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }
                    val left = pair[0]
                    row.addView(
                        context.adGridCard(left, catMap[left.categoryId], locMap[left.locationId]) {
                            go(R.id.ad, bundleOf("adId" to left.id))
                        },
                        LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = context.dp(4) },
                    )
                    if (pair.size > 1) {
                        val right = pair[1]
                        row.addView(
                            context.adGridCard(right, catMap[right.categoryId], locMap[right.locationId]) {
                                go(R.id.ad, bundleOf("adId" to right.id))
                            },
                            LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = context.dp(4) },
                        )
                    } else {
                        row.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = context.dp(4) })
                    }
                    addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(8) })
                }
            }
        }

        model.ensureDictionaries()
        watch(savedFilters.getStateFlow(FILTERS, Bundle())) { bundle ->
            model.applyFilters(FeedFilters.from(bundle))
            renderControls()
        }
        watch(model.dicts) {
            renderControls()
            renderPage(model.page.state.value)
        }
        watch(model.page.state) { page ->
            renderPage(page)
        }
    }
}

/**
 * Экран 04 · Фильтры (+ модальная шторка 04b · Выбор места встречи)
 */
class FiltersFragment : ScreenFragment("Фильтры", back = true, closeIcon = true) {
    private val model by viewModels<FiltersViewModel>()
    private var footerButton: PolytechButton? = null

    override fun createFooter(context: Context): View {
        val footer = context.pinnedFooterContainer()
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(12))
        }
        footerButton = inner.polytechButton("Показать объявления", PolytechButtonStyle.PRIMARY, gap = 0) {}
        footer.addView(inner)
        return footer
    }

    override fun onDestroyView() {
        footerButton = null
        super.onDestroyView()
    }

    override fun render(content: LinearLayout) {
        val initial = FeedFilters.from(arguments?.getBundle(FILTERS) ?: Bundle())
        topBar?.setRightText("Сбросить") { apply(FeedFilters()) }

        watch(model.options.state) { state ->
            content.removeAllViews()
            when (state) {
                is RequestState.Ready -> showFilters(content, state.data, initial)
                is RequestState.Failed -> content.addView(
                    requireContext().emptyStateView(
                        iconRes = R.drawable.ic_filter,
                        title = "Не удалось загрузить фильтры",
                        subtitle = state.message,
                        actionLabel = "Повторить",
                        onAction = { model.load() },
                    ),
                )
                else -> content.loadingView("Загружаем фильтры…")
            }
        }
        watch(model.matchingCount) { total ->
            footerButton?.text = if (total != null) {
                "Показать ${pluralizeAds(total)}"
            } else {
                "Показать объявления"
            }
        }
        if (model.options.state.value !is RequestState.Ready) model.load()
    }

    private fun showFilters(content: LinearLayout, options: Dictionaries, active: FeedFilters) = with(content) {
        var selectedCategoryId: Int? = active.category
        var selectedLocation: Option? = options.locations.find { it.id == active.location }
        var selectedSort: String = active.sort ?: SORT_ORDER.keys.first()
        var lowInput: PolytechInputField? = null
        var highInput: PolytechInputField? = null

        fun currentDraft(): FeedFilters = FeedFilters(
            category = selectedCategoryId,
            location = selectedLocation?.id,
            low = parsePrice(lowInput?.value.orEmpty())?.toPlainString(),
            high = parsePrice(highInput?.value.orEmpty())?.toPlainString(),
            sort = selectedSort,
        )

        fun triggerPreview() = model.previewCount(currentDraft())

        // Категория (вертикальный список из БД)
        sectionTitle("Категория", gap = 8)
        val catCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(4), context.dp(4), context.dp(4), context.dp(4))
            background = context.roundedDrawable(PolytechColors.BG_SURFACE, PolytechRadius.MD.toFloat(), PolytechColors.BORDER_SUBTLE)
        }
        fun renderCategories() {
            catCard.removeAllViews()
            val all = listOf(Option(0, "Все категории")) + options.categories
            all.forEachIndexed { idx, option ->
                val isSelected = (option.id == 0 && selectedCategoryId == null) || (option.id != 0 && selectedCategoryId == option.id)
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = context.dp(42)
                    setPadding(context.dp(12), context.dp(8), context.dp(12), context.dp(8))
                    background = context.clickableRoundedDrawable(
                        fillColor = if (isSelected) PolytechColors.BG_ACCENT_SOFT else 0x00000000,
                        pressedColor = PolytechColors.BG_SURFACE_ALT,
                        radiusDp = PolytechRadius.SM.toFloat(),
                    )
                    setOnClickListener {
                        selectedCategoryId = option.id.takeIf { it > 0 }
                        renderCategories()
                        triggerPreview()
                    }
                }
                val dotColor = if (option.id == 0) PolytechColors.BG_ACCENT else PolytechColors.categoryColor(option.name, option.id)
                row.addView(View(context).apply {
                    background = context.circleDrawable(dotColor)
                }, LinearLayout.LayoutParams(context.dp(6), context.dp(6)).apply { marginEnd = context.dp(10) })
                row.addView(TextView(context).apply {
                    text = option.name
                    applyStyle(
                        PolytechType.BODY_COMPACT,
                        if (isSelected) PolytechColors.TEXT_ACCENT else PolytechColors.TEXT_PRIMARY,
                    )
                }, LinearLayout.LayoutParams(0, -2, 1f))
                if (isSelected) {
                    row.addView(ImageView(context).apply {
                        setImageResource(R.drawable.ic_check)
                        ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_ACCENT))
                    }, LinearLayout.LayoutParams(context.dp(16), context.dp(16)))
                }
                catCard.addView(row, LinearLayout.LayoutParams(-1, -2))
                if (idx < all.lastIndex) {
                    catCard.addView(View(context).apply {
                        setBackgroundColor(0x553E3E4A)
                    }, LinearLayout.LayoutParams(-1, context.dp(1).coerceAtLeast(1)).apply {
                        marginStart = context.dp(12)
                        marginEnd = context.dp(12)
                    })
                }
            }
        }
        renderCategories()
        item(catCard, 18)

        // Цена, ₽
        sectionTitle("Цена, ₽", gap = 8)
        val priceRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val leftWrap = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val rightWrap = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        lowInput = leftWrap.polytechInput(placeholder = "от", inputType = PRICE_INPUT, value = active.low.orEmpty(), gap = 0)
        highInput = rightWrap.polytechInput(placeholder = "до", inputType = PRICE_INPUT, value = active.high.orEmpty(), gap = 0)
        lowInput.edit.doAfterTextChanged { triggerPreview() }
        highInput.edit.doAfterTextChanged { triggerPreview() }
        priceRow.addView(leftWrap, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = context.dp(6) })
        priceRow.addView(rightWrap, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = context.dp(6) })
        item(priceRow, 18)

        // Место встречи (открывает 04b)
        val buildingsCount = options.locations.count { it.locationType == "academic_building" }
        val dormsCount = options.locations.count { it.locationType == "dormitory" }
        val locationHelper = if (buildingsCount > 0 || dormsCount > 0) {
            "$buildingsCount учебных корпусов и $dormsCount общежитий Политеха"
        } else {
            "Корпуса и общежития Политеха"
        }
        sectionTitle("Место встречи", gap = 8)
        lateinit var locationSelect: PolytechSelectField
        locationSelect = polytechSelect(
            placeholder = "Любое место встречи",
            initialValue = selectedLocation?.name,
            initialDotColor = selectedLocation?.let { PolytechColors.locationDotColor(it.locationType) }
                ?: PolytechColors.BG_ACCENT,
            helper = locationHelper,
            gap = 18,
        ) {
            showLocationPickerSheet(
                context = requireContext(),
                locations = options.locations,
                selectedId = selectedLocation?.id,
                allowAny = true,
            ) { picked ->
                selectedLocation = picked
                locationSelect.setValue(
                    picked?.name,
                    picked?.let { PolytechColors.locationDotColor(it.locationType) } ?: PolytechColors.BG_ACCENT,
                )
                triggerPreview()
            }
        }

        // Сортировка (радио)
        sectionTitle("Сортировка", gap = 6)
        val sortGroup = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fun renderSort() {
            sortGroup.removeAllViews()
            SORT_ORDER.forEach { (key, title) ->
                sortGroup.addView(
                    context.polytechRadioRow(title, key == selectedSort) {
                        selectedSort = key
                        renderSort()
                        triggerPreview()
                    },
                    LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(2) },
                )
            }
        }
        renderSort()
        item(sortGroup, 16)

        footerButton?.setOnClickListener {
            val lowField = checkNotNull(lowInput)
            val highField = checkNotNull(highInput)
            val minimum = parsePrice(lowField.value)
            val maximum = parsePrice(highField.value)
            val leftOk = lowField.validate(if (lowField.value.isBlank() || minimum != null) null else "Укажите цену от 0")
            val rightOk = highField.validate(when {
                highField.value.isNotBlank() && maximum == null -> "Укажите цену от 0"
                minimum != null && maximum != null && maximum < minimum -> "Цена до меньше цены от"
                else -> null
            })
            if (leftOk && rightOk) {
                apply(FeedFilters(
                    category = selectedCategoryId,
                    location = selectedLocation?.id,
                    low = minimum?.toPlainString(),
                    high = maximum?.toPlainString(),
                    sort = selectedSort,
                ))
            }
        }

        triggerPreview()
    }

    private fun apply(value: FeedFilters) {
        val navigation = findNavController()
        navigation.previousBackStackEntry?.savedStateHandle?.set(FILTERS, value.bundle())
        navigation.popBackStack()
    }
}

/**
 * Экран 05 · Объявление
 */
class AdFragment : ScreenFragment("Объявление", back = true) {
    private val model by viewModels<AdViewModel>()
    private var footerInner: LinearLayout? = null

    override fun topPaddingDp(): Int = 0
    override fun horizontalPaddingDp(): Int = 0

    override fun createFooter(context: Context): View {
        val footer = context.pinnedFooterContainer().apply { isVisible = false }
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(10))
        }
        footerInner = inner
        footer.addView(inner)
        return footer
    }

    override fun onDestroyView() {
        footerInner = null
        super.onDestroyView()
    }

    override fun render(content: LinearLayout) {
        val details = content.section(gap = 0)
        watch(model.details.state) { state ->
            details.removeAllViews()
            footerInner?.removeAllViews()
            footerHost?.isVisible = false
            when (state) {
                is RequestState.Ready -> showAd(details, state.data)
                is RequestState.Failed -> details.addView(
                    requireContext().emptyStateView(
                        iconRes = R.drawable.ic_flag,
                        title = "Не удалось загрузить объявление",
                        subtitle = state.message,
                        actionLabel = "Повторить",
                        onAction = { model.load(adId) },
                    ),
                )
                else -> details.loadingView("Загружаем объявление…")
            }
        }
        watch(model.thread.state) { state ->
            when (state) {
                is RequestState.Ready -> {
                    model.thread.reset()
                    go(R.id.thread, bundleOf("chatId" to state.data))
                }
                is RequestState.Failed -> {
                    showError(state.message)
                    model.thread.reset()
                }
                else -> Unit
            }
        }
        watch(model.updated.state) { state ->
            when (state) {
                is RequestState.Ready -> {
                    model.updated.reset()
                    showInfo("Статус объявления обновлён")
                    model.load(adId)
                }
                is RequestState.Failed -> {
                    showError(state.message)
                    model.updated.reset()
                }
                else -> Unit
            }
        }
        model.load(adId)
    }

    private fun showAd(container: LinearLayout, ad: AdDetails) {
        val ctx = container.context
        val isOwn = model.currentUserId == ad.seller.id
        val photos = ad.images.sortedByDescending { it.isMain }
        val mainImageUrl = photos.firstOrNull()?.imageUrl

        topBar?.setRightIcon(R.drawable.ic_more, "Меню") {
            val actions = buildList {
                if (isOwn && ad.status in setOf("active", "closed")) {
                    add(SheetAction("Редактировать") { go(R.id.editor, bundleOf("adId" to ad.id)) })
                    if (ad.status == "active") {
                        add(SheetAction("Закрыть объявление") { confirm("Закрыть объявление?", "close") })
                    } else {
                        add(SheetAction("Открыть снова") { model.changeStatus(adId, "reopen") })
                    }
                    add(SheetAction("В архив", PolytechColors.TEXT_DANGER) {
                        confirm("Перенести объявление в архив?", "archive")
                    })
                } else if (!isOwn && ad.status == "active") {
                    add(SheetAction("Пожаловаться на объявление", PolytechColors.TEXT_DANGER) {
                        openComplaint(ad, mainImageUrl)
                    })
                }
                add(SheetAction("Обновить") { model.load(adId) })
            }
            showDarkActionSheet(requireContext(), "Объявление", actions)
        }

        // Карусель фото 1/N
        container.addView(buildCarousel(ctx, photos, ad.category), LinearLayout.LayoutParams(-1, ctx.dp(240)))

        val body = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ctx.dp(16), ctx.dp(16), ctx.dp(16), ctx.dp(16))
        }

        // Цена + статус
        val priceRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (isFreePrice(ad.price)) {
            priceRow.addView(
                ctx.polytechBadge("Бесплатно", PolytechColors.BG_SUCCESS_SOFT, PolytechColors.TEXT_SUCCESS, horizontalPadDp = 12, verticalPadDp = 6),
                LinearLayout.LayoutParams(-2, -2),
            )
            priceRow.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        } else {
            priceRow.addView(TextView(ctx).apply {
                text = formatPrice(ad.price)
                applyStyle(PolytechType.DISPLAY_PRICE_LARGE, PolytechColors.TEXT_PRIMARY)
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        priceRow.addView(ctx.statusBadge(ad.status))
        body.item(priceRow, 8)

        // Заголовок
        body.addView(TextView(ctx).apply {
            text = ad.title
            applyStyle(PolytechType.HEADING_H2, PolytechColors.TEXT_PRIMARY)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ctx.dp(8) })

        // Локация + дата
        val locRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        locRow.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.ic_map_pin)
            ImageViewCompat.setImageTintList(
                this,
                ColorStateList.valueOf(PolytechColors.locationDotColor(ad.location.locationType)),
            )
        }, LinearLayout.LayoutParams(ctx.dp(14), ctx.dp(14)).apply { marginEnd = ctx.dp(6) })
        val locText = buildString {
            append(ad.location.name)
            ad.createdAt?.let {
                append(" · ")
                append(publishedDateLabel(it, "active").lowercase())
            }
        }
        locRow.addView(TextView(ctx).apply {
            text = locText
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        body.item(locRow, 16)

        // Описание
        body.addView(TextView(ctx).apply {
            text = "Описание"
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ctx.dp(6) })
        body.addView(TextView(ctx).apply {
            text = ad.description
            applyStyle(PolytechType.BODY_REGULAR, PolytechColors.TEXT_PRIMARY)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = ctx.dp(18) })

        // Место встречи (адрес, если есть)
        ad.location.address?.takeIf { it.isNotBlank() }?.let { addr ->
            body.item(
                ctx.infoBannerView("${ad.location.name} · $addr", PolytechColors.locationDotColor(ad.location.locationType)),
                gap = 14,
            )
        }

        // SellerCard
        body.item(ctx.sellerCard(ad.seller), gap = 8)

        container.addView(body, LinearLayout.LayoutParams(-1, -2))

        // Закреплённый футер
        val footer = footerInner ?: return
        footer.removeAllViews()
        if (isOwn) {
            if (ad.status in setOf("active", "closed")) {
                footerHost?.isVisible = true
                val statusRow = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                statusRow.addView(TextView(ctx).apply {
                    text = "Статус: "
                    applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
                })
                statusRow.addView(ctx.statusBadge(ad.status))
                statusRow.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
                if (ad.status == "active") {
                    statusRow.addView(TextView(ctx).apply {
                        text = "Закрыть"
                        applyStyle(PolytechType.LABEL_CHIP, PolytechColors.TEXT_ACCENT)
                        setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(8), ctx.dp(6))
                        setOnClickListener { confirm("Закрыть объявление?", "close") }
                    })
                } else {
                    statusRow.addView(TextView(ctx).apply {
                        text = "Открыть"
                        applyStyle(PolytechType.LABEL_CHIP, PolytechColors.TEXT_ACCENT)
                        setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(8), ctx.dp(6))
                        setOnClickListener { model.changeStatus(adId, "reopen") }
                    })
                }
                statusRow.addView(TextView(ctx).apply {
                    text = "В архив"
                    applyStyle(PolytechType.LABEL_CHIP, PolytechColors.TEXT_DANGER)
                    setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(2), ctx.dp(6))
                    setOnClickListener { confirm("Перенести объявление в архив?", "archive") }
                })
                footer.item(statusRow, 10)
                footer.polytechButton("Редактировать", PolytechButtonStyle.PRIMARY, gap = 0) {
                    go(R.id.editor, bundleOf("adId" to ad.id))
                }
            }
        } else if (ad.status == "active") {
            footerHost?.isVisible = true
            footer.polytechButton("Написать продавцу", PolytechButtonStyle.PRIMARY, gap = 4) {
                model.openChat(adId)
            }
            footer.polytechTextDangerButton("Пожаловаться на объявление", R.drawable.ic_flag) {
                openComplaint(ad, mainImageUrl)
            }
        }
    }

    private fun openComplaint(ad: AdDetails, mainImageUrl: String?) {
        go(
            R.id.complaint,
            bundleOf(
                "adId" to ad.id,
                "adTitle" to ad.title,
                "adPrice" to ad.price,
                "sellerName" to ad.seller.fullName,
                "adImageUrl" to mainImageUrl,
            ),
        )
    }

    private fun buildCarousel(context: Context, photos: List<AdPhoto>, category: Option): FrameLayout {
        val frame = FrameLayout(context)
        if (photos.isEmpty()) {
            frame.addView(context.photoPlaceholder(category.name, category.id, iconSizeDp = 36), FrameLayout.LayoutParams(-1, -1))
        } else {
            val pager = ViewPager2(context).apply {
                adapter = PhotoPagerAdapter(photos, category)
            }
            frame.addView(pager, FrameLayout.LayoutParams(-1, -1))

            val counter = TextView(context).apply {
                text = "1/${photos.size}"
                applyStyle(PolytechType.CAPTION_MICRO, PolytechColors.TEXT_PRIMARY)
                setPadding(context.dp(9), context.dp(4), context.dp(9), context.dp(4))
                background = context.roundedDrawable(PolytechColors.PHOTO_BADGE_OVERLAY, PolytechRadius.FULL.toFloat())
            }
            frame.addView(counter, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
                topMargin = context.dp(12)
                marginEnd = context.dp(12)
            })

            val dots = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            fun updateDots(position: Int) {
                counter.text = "${position + 1}/${photos.size}"
                dots.removeAllViews()
                if (photos.size <= 1) return
                photos.indices.forEach { idx ->
                    val active = idx == position
                    dots.addView(
                        View(context).apply {
                            background = context.roundedDrawable(
                                if (active) PolytechColors.BG_ACCENT else PolytechColors.TEXT_MUTED,
                                PolytechRadius.FULL.toFloat(),
                            )
                        },
                        LinearLayout.LayoutParams(context.dp(if (active) 16 else 6), context.dp(6)).apply {
                            marginStart = context.dp(3)
                            marginEnd = context.dp(3)
                        },
                    )
                }
            }
            updateDots(0)
            frame.addView(dots, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = context.dp(12)
            })
            pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) = updateDots(position)
            })
        }

        // Тег категории слева сверху
        val catColor = PolytechColors.categoryColor(category.name, category.id)
        val catTag = TextView(context).apply {
            text = category.name
            applyStyle(PolytechType.CAPTION_MICRO, catColor)
            setPadding(context.dp(10), context.dp(4), context.dp(10), context.dp(4))
            background = context.roundedDrawable(PolytechColors.PHOTO_BADGE_OVERLAY, PolytechRadius.FULL.toFloat())
        }
        frame.addView(catTag, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            topMargin = context.dp(12)
            marginStart = context.dp(12)
        })

        return frame
    }

    private fun confirm(title: String, action: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Подтвердить") { _, _ -> model.changeStatus(adId, action) }
            .show()
    }
}

private class PhotoPagerAdapter(
    private val photos: List<AdPhoto>,
    private val category: Option,
) : RecyclerView.Adapter<PhotoPagerAdapter.Holder>() {
    class Holder(val frame: FrameLayout, val image: ImageView) : RecyclerView.ViewHolder(frame)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val ctx = parent.context
        val frame = FrameLayout(ctx).apply {
            layoutParams = ViewGroup.LayoutParams(-1, -1)
            addView(ctx.photoPlaceholder(category.name, category.id, 32), FrameLayout.LayoutParams(-1, -1))
        }
        val image = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Фотография объявления"
        }
        frame.addView(image, FrameLayout.LayoutParams(-1, -1))
        return Holder(frame, image)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.image.load(photos[position].imageUrl) { crossfade(true) }
    }

    override fun getItemCount(): Int = photos.size
}
