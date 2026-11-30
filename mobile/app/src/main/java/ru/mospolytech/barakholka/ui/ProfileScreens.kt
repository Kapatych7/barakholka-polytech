package ru.mospolytech.barakholka.ui

import android.app.Application
import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import ru.mospolytech.barakholka.R
import ru.mospolytech.barakholka.data.Offer
import ru.mospolytech.barakholka.data.Person

class ProfileViewModel(application: Application) : MarketplaceModel(application) {
    val profile = ScreenRequest<Person>(viewModelScope)

    fun load() = profile.run { api.profile() }
    fun logout() = marketplace.sessions.clear()
}

class MyAdsViewModel(application: Application) : MarketplaceModel(application) {
    val page = PagedList<Offer>(viewModelScope, Offer::id)
    var selectedStatus: String? = null
        private set

    fun filter(status: String?) {
        selectedStatus = status
        load()
    }

    fun load(reset: Boolean = true) = page.load(reset) { offset -> api.myAds(selectedStatus, offset) }
}

class ProfileFragment : ScreenFragment("Профиль") {
    private val model by viewModels<ProfileViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        heading("Профиль")
        val about = section()
        action("Мои объявления") { go(R.id.myAds) }
        action("Выйти", secondary = true) { model.logout() }
        watch(model.profile.state) { state ->
            about.removeAllViews()
            when (state) {
                is RequestState.Ready -> about.card {
                    label(state.data.fullName, 22f)
                    state.data.email?.let { label(it) }
                }
                is RequestState.Failed -> {
                    about.label(state.message)
                    about.action("Повторить") { model.load() }
                }
                else -> about.label("Загружаем профиль…")
            }
        }
        if (model.profile.state.value !is RequestState.Ready) model.load()
    }
}

class MyAdsFragment : ScreenFragment("Мои объявления", back = true) {
    private val model by viewModels<MyAdsViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        val statuses = listOf(null, "active", "closed", "archived", "hidden")
        choice("Статус", statuses, model.selectedStatus ?: "", { it?.takeIf(String::isNotEmpty)?.let(::statusLabel) ?: "Все объявления" }) {
            model.filter(it)
        }
        action("Создать объявление") { go(R.id.editor) }
        val results = section()
        watch(model.page.state) { page ->
            results.listPage(page, "Объявлений с таким статусом пока нет.", { model.load() }, { model.load(false) }) {
                offerCard(it) { go(R.id.ad, bundleOf("adId" to it.id)) }
            }
        }
        model.load()
    }
}
