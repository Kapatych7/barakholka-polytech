package ru.mospolytech.barakholka.ui

import android.widget.LinearLayout
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.navigation.fragment.findNavController
import ru.mospolytech.barakholka.R

open class PlaceholderViewModel(val title: String) : ViewModel()
class ComplaintViewModel : PlaceholderViewModel("Жалоба")

class ComplaintFragment : ScreenFragment("Жалоба", back = true) {
    private val model by viewModels<ComplaintViewModel>()
    override fun render(content: LinearLayout) {
        content.heading(model.title)
        content.action("Отправить") { findNavController().popBackStack() }
    }
}
