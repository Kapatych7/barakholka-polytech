package ru.mospolytech.barakholka.ui

import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.navigation.fragment.findNavController
import ru.mospolytech.barakholka.R

open class PlaceholderViewModel(val title: String) : ViewModel()
class ChatsViewModel : PlaceholderViewModel("Чаты")
class ThreadViewModel : PlaceholderViewModel("Переписка")
class ComplaintViewModel : PlaceholderViewModel("Жалоба")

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
