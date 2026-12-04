package ru.mospolytech.barakholka.ui

import android.app.Application
import android.content.Context
import android.content.res.ColorStateList
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import coil.load
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.HttpException
import ru.mospolytech.barakholka.R
import ru.mospolytech.barakholka.data.AdPhoto
import ru.mospolytech.barakholka.data.InputError
import ru.mospolytech.barakholka.data.SaveAd
import ru.mospolytech.barakholka.data.displayMessage
import ru.mospolytech.barakholka.data.photoPart

private const val MAX_IMAGES = 10

data class AdDraft(
    var title: String = "",
    var description: String = "",
    var price: String = "",
    var categoryId: Int = 0,
    var locationId: Int = 0,
    var status: String = "active",
)

data class EditorState(val photos: List<AdPhoto> = emptyList(), val pending: List<Uri> = emptyList())

class EditorViewModel(application: Application) : MarketplaceModel(application) {
    val options = ScreenRequest<Dictionaries>(viewModelScope)
    val save = ScreenRequest<Int>(viewModelScope)
    val editPhotos = ScreenRequest<Unit>(viewModelScope)
    val statusChange = ScreenRequest<String>(viewModelScope)
    private val images = MutableStateFlow(EditorState())
    val photos = images.asStateFlow()
    val draft = AdDraft()
    var savedId = 0
        private set
    private var initialized = false

    fun load(id: Int) {
        if (options.state.value is RequestState.Ready) return
        options.run {
            coroutineScope {
                val available = async { api.dictionaries() }
                val item = if (id == 0) null else api.ad(id)
                if (item != null && (item.seller.id != currentUserId || item.status !in setOf("active", "closed"))) {
                    throw InputError("Это объявление недоступно для редактирования.")
                }
                val result = available.await()
                if (item != null && !initialized) {
                    savedId = item.id
                    draft.title = item.title
                    draft.description = item.description
                    draft.price = item.price.toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString() ?: item.price
                    draft.categoryId = item.category.id
                    draft.locationId = item.location.id
                    draft.status = item.status
                    images.value = EditorState(photos = item.images)
                }
                initialized = true
                result
            }
        }
    }

    fun addPhotos(selected: List<Uri>) {
        val state = images.value
        val pending = (state.pending + selected).distinct().take((MAX_IMAGES - state.photos.size).coerceAtLeast(0))
        images.value = state.copy(pending = pending)
    }

    fun removePending(uri: Uri) {
        if (save.state.value !is RequestState.Loading) {
            images.value = images.value.copy(pending = images.value.pending - uri)
        }
    }

    fun makePendingMain(uri: Uri) {
        val state = images.value
        if (state.photos.isNotEmpty()) return
        images.value = state.copy(pending = listOf(uri) + (state.pending - uri))
    }

    fun submit(ad: SaveAd) {
        if (editPhotos.state.value is RequestState.Loading) return
        save.run {
            val id = if (savedId == 0) api.create(ad).id else api.update(savedId, ad).id
            savedId = id
            try {
                for (uri in images.value.pending) {
                    val upload = photoPart(marketplace.contentResolver, uri)
                    val photo = api.uploadPhoto(id, upload)
                    images.value = images.value.copy(
                        photos = images.value.photos + photo,
                        pending = images.value.pending - uri,
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                throw InputError("Объявление сохранено. ${e.displayMessage()} Уберите фото или повторите сохранение.")
            }
            id
        }
    }

    fun delete(id: Int) {
        if (save.state.value is RequestState.Loading) return
        editPhotos.run {
            val response = api.deletePhoto(savedId, id)
            if (!response.isSuccessful) throw HttpException(response)
            val state = images.value
            var remaining = state.photos.filterNot { it.id == id }
            if (state.photos.any { it.id == id && it.isMain }) {
                val main = remaining.minOfOrNull { it.id }
                remaining = remaining.map { it.copy(isMain = it.id == main) }
            }
            images.value = state.copy(photos = remaining)
        }
    }

    fun makeMain(id: Int) {
        if (save.state.value is RequestState.Loading) return
        editPhotos.run {
            api.mainPhoto(savedId, id)
            val state = images.value
            images.value = state.copy(photos = state.photos.map { it.copy(isMain = it.id == id) })
        }
    }

    fun changeStatus(action: String) {
        if (savedId == 0) return
        statusChange.run {
            api.status(savedId, action)
            val next = when (action) {
                "close" -> "closed"
                "reopen" -> "active"
                "archive" -> "archived"
                else -> draft.status
            }
            draft.status = next
            next
        }
    }
}

/**
 * Экраны 06 · Новое объявление и 11 · Редактирование
 */
class EditorFragment : ScreenFragment("Новое объявление", back = true) {
    private val model by viewModels<EditorViewModel>()
    private val choosePhotos = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        model.addPhotos(uris)
    }

    private var footerInner: LinearLayout? = null
    private var footerStatusRow: LinearLayout? = null
    private var footerSubmit: PolytechButton? = null

    override fun screenTitle(): String = if (adId == 0) "Новое объявление" else "Редактирование"
    override fun showBack(): Boolean = true
    override fun useCloseIcon(): Boolean = adId == 0

    override fun createFooter(context: Context): View {
        val footer = context.pinnedFooterContainer()
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(16), context.dp(10), context.dp(16), context.dp(12))
        }
        val statusRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isVisible = false
        }
        footerStatusRow = statusRow
        inner.item(statusRow, 10)
        footerSubmit = inner.polytechButton(
            if (adId == 0) "Опубликовать" else "Сохранить",
            PolytechButtonStyle.PRIMARY,
            gap = 0,
        ) {}
        footerInner = inner
        footer.addView(inner)
        return footer
    }

    override fun onDestroyView() {
        footerInner = null
        footerStatusRow = null
        footerSubmit = null
        super.onDestroyView()
    }

    override fun render(content: LinearLayout) {
        val form = content.section(gap = 0)
        var created = false

        watch(model.options.state) { state ->
            if (created) return@watch
            form.removeAllViews()
            when (state) {
                is RequestState.Ready -> {
                    created = true
                    showForm(form, state.data)
                }
                is RequestState.Failed -> form.addView(
                    requireContext().emptyStateView(
                        iconRes = R.drawable.ic_flag,
                        title = "Не удалось открыть редактор",
                        subtitle = state.message,
                        actionLabel = "Повторить",
                        onAction = { model.load(adId) },
                    ),
                )
                else -> form.loadingView("Загружаем редактор…")
            }
        }
        watch(model.save.state) { state ->
            when (state) {
                is RequestState.Ready -> {
                    model.save.reset()
                    val navigation = findNavController()
                    if (adId != 0 && navigation.previousBackStackEntry?.destination?.id == R.id.ad) {
                        navigation.popBackStack()
                    } else {
                        navigation.navigate(
                            R.id.ad,
                            bundleOf("adId" to state.data),
                            NavOptions.Builder().setPopUpTo(R.id.editor, true).build(),
                        )
                    }
                }
                is RequestState.Failed -> {
                    showError(state.message)
                    model.save.reset()
                }
                else -> Unit
            }
        }
        watch(model.statusChange.state) { state ->
            when (state) {
                is RequestState.Ready -> {
                    val next = state.data
                    model.statusChange.reset()
                    if (next == "archived") {
                        showInfo("Объявление перенесено в архив")
                        findNavController().popBackStack()
                    } else {
                        showInfo("Статус обновлён: ${statusLabel(next)}")
                        renderFooterStatus()
                    }
                }
                is RequestState.Failed -> {
                    showError(state.message)
                    model.statusChange.reset()
                }
                else -> Unit
            }
        }
        model.load(adId)
    }

    private fun renderFooterStatus() {
        val row = footerStatusRow ?: return
        val ctx = row.context
        if (adId == 0) {
            row.isVisible = false
            return
        }
        row.isVisible = true
        row.removeAllViews()
        row.addView(TextView(ctx).apply {
            text = "Статус: "
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        })
        row.addView(ctx.statusBadge(model.draft.status))
        row.addView(View(ctx), LinearLayout.LayoutParams(0, 1, 1f))
        if (model.draft.status == "active") {
            row.addView(TextView(ctx).apply {
                text = "Закрыть"
                applyStyle(PolytechType.LABEL_CHIP, PolytechColors.TEXT_ACCENT)
                setPadding(ctx.dp(8), ctx.dp(4), ctx.dp(8), ctx.dp(4))
                setOnClickListener { confirmStatus("Закрыть объявление?", "close") }
            })
        } else if (model.draft.status == "closed") {
            row.addView(TextView(ctx).apply {
                text = "Открыть"
                applyStyle(PolytechType.LABEL_CHIP, PolytechColors.TEXT_ACCENT)
                setPadding(ctx.dp(8), ctx.dp(4), ctx.dp(8), ctx.dp(4))
                setOnClickListener { model.changeStatus("reopen") }
            })
        }
        row.addView(TextView(ctx).apply {
            text = "В архив"
            applyStyle(PolytechType.LABEL_CHIP, PolytechColors.TEXT_DANGER)
            setPadding(ctx.dp(8), ctx.dp(4), ctx.dp(2), ctx.dp(4))
            setOnClickListener { confirmStatus("Перенести объявление в архив?", "archive") }
        })
    }

    private fun confirmStatus(title: String, action: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setNegativeButton("Отмена", null)
            .setPositiveButton("Подтвердить") { _, _ -> model.changeStatus(action) }
            .show()
    }

    private fun showForm(form: LinearLayout, available: Dictionaries) = with(form) {
        val draft = model.draft
        renderFooterStatus()

        // Секция Фото (горизонтальные PhotoSlot)
        label("Фото", PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY, gap = 6)

        val slotsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(0, context.dp(8), context.dp(8), context.dp(4))
        }
        val slotsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            clipChildren = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(slotsRow, ViewGroup.LayoutParams(-2, -2))
        }
        item(slotsScroll, 4)

        label(
            if (adId == 0) "До $MAX_IMAGES фото. Первое — главное в ленте"
            else "Нажмите на фото — сделать главным; × — удалить",
            PolytechType.CAPTION_MICRO,
            PolytechColors.TEXT_MUTED,
            gap = 14,
        )

        val title = polytechInput(
            label = "Название",
            placeholder = "Например, учебник по физике",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
            value = draft.title,
            gap = 12,
        )

        val initialCategory = available.categories.find { it.id == draft.categoryId }
        lateinit var categorySelect: PolytechSelectField
        categorySelect = polytechSelect(
            label = "Категория",
            placeholder = "Выберите категорию",
            initialValue = initialCategory?.name,
            initialDotColor = initialCategory?.let { PolytechColors.categoryColor(it.name, it.id) },
            gap = 12,
        ) {
            showDarkActionSheet(
                context = requireContext(),
                title = "Категория",
                actions = available.categories.map { cat ->
                    SheetAction(
                        label = cat.name,
                        dotColor = PolytechColors.categoryColor(cat.name, cat.id),
                        selected = cat.id == draft.categoryId,
                        onClick = {
                            draft.categoryId = cat.id
                            categorySelect.setValue(cat.name, PolytechColors.categoryColor(cat.name, cat.id))
                        },
                    )
                },
            )
        }

        val price = polytechInput(
            label = "Цена, ₽",
            placeholder = "0 — отдам бесплатно",
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL,
            value = draft.price,
            gap = 12,
        )

        val description = polytechInput(
            label = "Описание",
            placeholder = "Состояние, когда и где удобно встретиться",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
            value = draft.description,
            multiline = true,
            gap = 12,
        )

        val initialLocation = available.locations.find { it.id == draft.locationId }
        lateinit var locationSelect: PolytechSelectField
        locationSelect = polytechSelect(
            label = "Место встречи",
            placeholder = "Корпус или общежитие",
            initialValue = initialLocation?.name,
            initialDotColor = initialLocation?.let { PolytechColors.locationDotColor(it.locationType) },
            gap = 12,
        ) {
            showLocationPickerSheet(
                context = requireContext(),
                locations = available.locations,
                selectedId = draft.locationId.takeIf { it > 0 },
                allowAny = false,
            ) { picked ->
                if (picked != null) {
                    draft.locationId = picked.id
                    locationSelect.setValue(picked.name, PolytechColors.locationDotColor(picked.locationType))
                }
            }
        }

        title.edit.doAfterTextChanged { draft.title = it?.toString().orEmpty() }
        description.edit.doAfterTextChanged { draft.description = it?.toString().orEmpty() }
        price.edit.doAfterTextChanged { draft.price = it?.toString().orEmpty() }

        footerSubmit?.setOnClickListener {
            val parsed = parsePrice(price.value)
            val exactPrice = parsed?.stripTrailingZeros()?.takeIf {
                it.scale() <= 2 && it <= "99999999.99".toBigDecimal()
            }
            val titleOk = title.validate(if (title.value.trim().length in 1..255) null else "Укажите название до 255 символов")
            val descOk = description.validate(if (description.value.isNotBlank()) null else "Добавьте описание")
            val priceOk = price.validate(if (exactPrice != null) null else "Укажите цену от 0 (до 2 знаков после запятой)")
            val catOk = if (draft.categoryId == 0) {
                categorySelect.setError("Выберите категорию")
                false
            } else true
            val locOk = if (draft.locationId == 0) {
                locationSelect.setError("Выберите место встречи")
                false
            } else true

            if (titleOk && descOk && priceOk && catOk && locOk && exactPrice != null) {
                model.submit(
                    SaveAd(
                        title = title.value.trim(),
                        description = description.value.trim(),
                        price = exactPrice.toPlainString(),
                        categoryId = draft.categoryId,
                        locationId = draft.locationId,
                    ),
                )
            }
        }

        fun buildPhotoSlot(
            imageData: Any,
            isMain: Boolean,
            busy: Boolean,
            onTap: () -> Unit,
            onRemove: () -> Unit,
        ): FrameLayout {
            val wrap = FrameLayout(context).apply {
                clipChildren = false
                clipToPadding = false
            }
            val box = FrameLayout(context).apply {
                background = context.roundedDrawable(
                    PolytechColors.BG_ELEVATED,
                    PolytechRadius.MD.toFloat(),
                    if (isMain) PolytechColors.TEXT_CYAN else PolytechColors.BORDER_SUBTLE,
                    if (isMain) 1.5f else 1f,
                )
                clipRounded(PolytechRadius.MD.toFloat())
                setOnClickListener { if (!busy) onTap() }
            }
            box.addView(ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                load(imageData) { crossfade(true) }
            }, FrameLayout.LayoutParams(-1, -1))
            if (isMain) {
                box.addView(
                    context.mainPhotoBadge(),
                    FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                        bottomMargin = context.dp(5)
                    },
                )
            }
            wrap.addView(box, FrameLayout.LayoutParams(context.dp(76), context.dp(76)))

            val removeBtn = ImageView(context).apply {
                setImageResource(R.drawable.ic_close)
                contentDescription = "Удалить фото"
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_PRIMARY))
                setPadding(context.dp(4), context.dp(4), context.dp(4), context.dp(4))
                background = context.circleDrawable(PolytechColors.BG_NAV, PolytechColors.BORDER_SUBTLE)
                setOnClickListener { if (!busy) onRemove() }
            }
            wrap.addView(removeBtn, FrameLayout.LayoutParams(context.dp(22), context.dp(22), Gravity.TOP or Gravity.END).apply {
                topMargin = -context.dp(6)
                marginEnd = -context.dp(6)
            })
            return wrap
        }

        fun updateControls() {
            val saving = model.save.state.value
            val modifying = model.editPhotos.state.value
            val state = model.photos.value
            val busy = saving is RequestState.Loading || modifying is RequestState.Loading
            val totalPhotos = state.photos.size + state.pending.size

            footerSubmit?.isEnabled = !busy
            footerSubmit?.text = when {
                saving is RequestState.Loading -> "Сохраняем…"
                adId != 0 || model.savedId != 0 -> "Сохранить"
                else -> "Опубликовать"
            }

            slotsRow.removeAllViews()
            if (totalPhotos < MAX_IMAGES) {
                val addSlot = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = context.clickableRoundedDrawable(
                        PolytechColors.BG_SURFACE_ALT,
                        PolytechColors.BG_ELEVATED,
                        PolytechRadius.MD.toFloat(),
                        PolytechColors.BORDER_SUBTLE,
                    )
                    isEnabled = !busy
                    setOnClickListener {
                        choosePhotos.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
                    }
                }
                addSlot.addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_camera)
                    ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_ACCENT))
                }, LinearLayout.LayoutParams(context.dp(20), context.dp(20)).apply { bottomMargin = context.dp(4) })
                addSlot.addView(TextView(context).apply {
                    text = "+ Фото"
                    applyStyle(PolytechType.CAPTION_MICRO, PolytechColors.TEXT_ACCENT)
                })
                slotsRow.addView(addSlot, LinearLayout.LayoutParams(context.dp(76), context.dp(76)).apply {
                    marginEnd = context.dp(10)
                })
            }

            state.photos.sortedByDescending { it.isMain }.forEach { photo ->
                val slot = buildPhotoSlot(
                    imageData = photo.imageUrl,
                    isMain = photo.isMain,
                    busy = busy,
                    onTap = { if (!photo.isMain) model.makeMain(photo.id) },
                    onRemove = { model.delete(photo.id) },
                )
                slotsRow.addView(slot, LinearLayout.LayoutParams(context.dp(76), context.dp(76)).apply {
                    marginEnd = context.dp(10)
                })
            }

            state.pending.forEachIndexed { idx, uri ->
                val isFirstPendingMain = state.photos.isEmpty() && idx == 0
                val slot = buildPhotoSlot(
                    imageData = uri,
                    isMain = isFirstPendingMain,
                    busy = busy,
                    onTap = { model.makePendingMain(uri) },
                    onRemove = { model.removePending(uri) },
                )
                slotsRow.addView(slot, LinearLayout.LayoutParams(context.dp(76), context.dp(76)).apply {
                    marginEnd = context.dp(10)
                })
            }
        }

        watch(model.photos) { updateControls() }
        watch(model.save.state) { updateControls() }
        watch(model.editPhotos.state) { state ->
            if (state is RequestState.Failed) {
                showError(state.message)
                model.editPhotos.reset()
            }
            updateControls()
        }
    }
}
