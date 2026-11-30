package ru.mospolytech.barakholka.ui

import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.navigation.fragment.findNavController
import ru.mospolytech.barakholka.R

open class PlaceholderViewModel(val title: String) : ViewModel()
class LoginViewModel : PlaceholderViewModel("Вход")
class RegisterViewModel : PlaceholderViewModel("Регистрация")
class FeedViewModel : PlaceholderViewModel("Лента")
class FiltersViewModel : PlaceholderViewModel("Фильтры")
class AdViewModel : PlaceholderViewModel("Объявление")
class EditorViewModel : PlaceholderViewModel("Объявление")
class ProfileViewModel : PlaceholderViewModel("Профиль")
class MyAdsViewModel : PlaceholderViewModel("Мои объявления")
class ChatsViewModel : PlaceholderViewModel("Чаты")
class ThreadViewModel : PlaceholderViewModel("Переписка")
class ComplaintViewModel : PlaceholderViewModel("Жалоба")

class LoginFragment : ScreenFragment("Вход") {
    private val model by viewModels<LoginViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
        content.action("Войти") { enterMarketplace() }
        content.action("Регистрация", secondary = true) { go(R.id.register) }
    }
}

class RegisterFragment : ScreenFragment("Регистрация", back = true) {
    private val model by viewModels<RegisterViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
        content.action("Создать аккаунт") { enterMarketplace() }
    }
}

class FeedFragment : ScreenFragment("Лента") {
    private val model by viewModels<FeedViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
        content.action("Фильтры", secondary = true) { go(R.id.filters) }
        content.action("Открыть объявление") { sampleAd(R.id.ad) }
    }
}

class FiltersFragment : ScreenFragment("Фильтры", back = true) {
    private val model by viewModels<FiltersViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
        content.action("Применить") { findNavController().popBackStack() }
    }
}

class AdFragment : ScreenFragment("Объявление", back = true) {
    private val model by viewModels<AdViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
        content.action("Написать продавцу") { go(R.id.thread, bundleOf("chatId" to 1)) }
        content.action("Пожаловаться", secondary = true) { sampleAd(R.id.complaint) }
        content.action("Редактировать", secondary = true) { sampleAd(R.id.editor) }
    }
}

class EditorFragment : ScreenFragment("Редактор") {
    private val model by viewModels<EditorViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(if (adId == 0) "Новое объявление" else "Редактирование")
        content.action("Сохранить") {
            if (adId == 0) sampleAd(R.id.ad) else findNavController().popBackStack()
        }
    }
}

class ProfileFragment : ScreenFragment("Профиль") {
    private val model by viewModels<ProfileViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
        content.action("Мои объявления") { go(R.id.myAds) }
        content.action("Выйти", secondary = true) {
            findNavController().popBackStack(R.id.feed, true)
            go(R.id.auth)
        }
    }
}

class MyAdsFragment : ScreenFragment("Мои объявления", back = true) {
    private val model by viewModels<MyAdsViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
        content.action("Открыть объявление") { sampleAd(R.id.ad) }
    }
}

class ChatsFragment : ScreenFragment("Чаты") {
    private val model by viewModels<ChatsViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
        content.action("Открыть переписку") { go(R.id.thread, bundleOf("chatId" to 1)) }
    }
}

class ThreadFragment : ScreenFragment("Переписка", back = true) {
    private val model by viewModels<ThreadViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
    }
}

class ComplaintFragment : ScreenFragment("Жалоба", back = true) {
    private val model by viewModels<ComplaintViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
        content.action("Отправить") { findNavController().popBackStack() }
    }
}
