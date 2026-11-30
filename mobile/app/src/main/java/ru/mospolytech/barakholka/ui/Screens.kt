package ru.mospolytech.barakholka.ui

import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.navigation.fragment.findNavController
import ru.mospolytech.barakholka.R

open class PlaceholderViewModel(val title: String) : ViewModel()
class ProfileViewModel : PlaceholderViewModel("Профиль")
class MyAdsViewModel : PlaceholderViewModel("Мои объявления")
class ChatsViewModel : PlaceholderViewModel("Чаты")
class ThreadViewModel : PlaceholderViewModel("Переписка")
class ComplaintViewModel : PlaceholderViewModel("Жалоба")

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
