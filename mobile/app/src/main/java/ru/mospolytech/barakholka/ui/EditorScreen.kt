package ru.mospolytech.barakholka.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.text.InputType
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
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
)

data class EditorState(val photos: List<AdPhoto> = emptyList(), val pending: List<Uri> = emptyList())

class EditorViewModel(application: Application) : MarketplaceModel(application) {
    val options = ScreenRequest<Dictionaries>(viewModelScope)
    val save = ScreenRequest<Int>(viewModelScope)
    val editPhotos = ScreenRequest<Unit>(viewModelScope)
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
                    draft.price = item.price
                    draft.categoryId = item.category.id
                    draft.locationId = item.location.id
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
                        photos = images.value.photos + photo, pending = images.value.pending - uri,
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
}

class EditorFragment : ScreenFragment("Редактирование") {
    private val model by viewModels<EditorViewModel>()
    private val choosePhotos = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val resolver = context?.contentResolver ?: return@registerForActivityResult
        for (uri in uris) {
            runCatching { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
        model.addPhotos(uris)
    }

    override fun showBack(): Boolean = adId != 0

    override fun render(content: LinearLayout) {
        val form = content.section()
        val info = content.notice()
        var created = false
        watch(model.options.state) { state ->
            if (created) return@watch
            form.removeAllViews()
            when (state) {
                is RequestState.Ready -> {
                    created = true
                    showForm(form, state.data)
                }
                is RequestState.Failed -> {
                    form.label(state.message)
                    form.action("Повторить") { model.load(adId) }
                }
                else -> form.label("Загружаем редактор…")
            }
        }
        watch(model.save.state) { state ->
            info.notice(state.feedback("Сохраняем объявление…"))
            if (state is RequestState.Ready) {
                model.save.reset()
                val navigation = findNavController()
                if (adId != 0 && navigation.previousBackStackEntry?.destination?.id == R.id.ad) {
                    navigation.popBackStack()
                } else {
                    navigation.navigate(
                        R.id.ad, bundleOf("adId" to state.data),
                        NavOptions.Builder().setPopUpTo(R.id.editor, true).build(),
                    )
                }
            }
        }
        model.load(adId)
    }

    private fun showForm(form: LinearLayout, available: Dictionaries) = with(form) {
        if (adId == 0) heading("Новое объявление")
        val draft = model.draft
        val title = input("Название", value = draft.title)
        val description = input(
            "Описание",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            draft.description,
            multiline = true,
        )
        val price = input("Цена, ₽", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL, draft.price)
        title.edit.doAfterTextChanged { draft.title = it?.toString().orEmpty() }
        description.edit.doAfterTextChanged { draft.description = it?.toString().orEmpty() }
        price.edit.doAfterTextChanged { draft.price = it?.toString().orEmpty() }
        choice(
            "Категория", available.categories, available.categories.find { it.id == draft.categoryId },
            { it.name },
        ) { draft.categoryId = it.id }
        choice(
            "Место встречи", available.locations, available.locations.find { it.id == draft.locationId },
            { it.address?.let { address -> "${it.name} · $address" } ?: it.name },
        ) { draft.locationId = it.id }

        val photoArea = section()
        val photoNotice = notice()
        val selection = action("Добавить фотографии", secondary = true) {
            choosePhotos.launch(arrayOf("image/jpeg", "image/png", "image/webp"))
        }
        val formNotice = notice()
        val submit = action(if (adId == 0) "Опубликовать" else "Сохранить") {
            val parsed = parsePrice(price.value)
            val exactPrice = parsed?.stripTrailingZeros()?.takeIf {
                it.scale() <= 2 && it <= "99999999.99".toBigDecimal()
            }
            val valid = listOf(
                title.validate(if (title.value.trim().length in 1..255) null else "Укажите название до 255 символов"),
                description.validate(if (description.value.isNotBlank()) null else "Добавьте описание"),
                price.validate(if (exactPrice != null) null else "Укажите цену от 0, до двух знаков после запятой"),
            ).all { it }
            val missingOption = when {
                draft.categoryId == 0 -> "Выберите категорию."
                draft.locationId == 0 -> "Выберите место встречи."
                else -> null
            }
            formNotice.notice(missingOption)
            if (valid && exactPrice != null && missingOption == null) {
                model.submit(SaveAd(
                    title.value.trim(), description.value.trim(), exactPrice.toPlainString(), draft.categoryId,
                    draft.locationId,
                ))
            }
        }

        fun updateControls() {
            val saving = model.save.state.value
            val modifying = model.editPhotos.state.value
            val state = model.photos.value
            val busy = saving is RequestState.Loading || modifying is RequestState.Loading
            selection.isEnabled = !busy && state.photos.size + state.pending.size < MAX_IMAGES
            submit.isEnabled = !busy
            if (model.savedId != 0) submit.text = "Сохранить"
            photoArea.removeAllViews()
            photoArea.label("Фотографии · ${state.photos.size + state.pending.size} из $MAX_IMAGES")
            state.photos.sortedByDescending { it.isMain }.forEach { item ->
                photoArea.card {
                    picture(item.imageUrl, "Фотография объявления", 130)
                    if (item.isMain) label("Главная фотография", 14f)
                    else action("Сделать главной", secondary = true) { model.makeMain(item.id) }.isEnabled = !busy
                    action("Удалить фото", secondary = true) { model.delete(item.id) }.isEnabled = !busy
                }
            }
            state.pending.forEach { uri ->
                photoArea.card {
                    picture(uri, "Фото к загрузке", 130)
                    action("Убрать фото", secondary = true) { model.removePending(uri) }.isEnabled = !busy
                }
            }
        }

        watch(model.photos) { updateControls() }
        watch(model.save.state) { updateControls() }
        watch(model.editPhotos.state) { state ->
            photoNotice.notice(state.feedback("Обновляем фотографии…"))
            updateControls()
        }
    }
}
