package ru.mospolytech.barakholka.ui

import android.app.Application
import android.text.InputType
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import ru.mospolytech.barakholka.data.SendComplaint

private val reasons = linkedMapOf(
    "spam" to "Спам",
    "fraud" to "Мошенничество",
    "prohibited_item" to "Запрещённый товар",
    "wrong_category" to "Неверная категория",
    "other" to "Другое",
)

class ComplaintViewModel(application: Application) : MarketplaceModel(application) {
    val sending = ScreenRequest<Unit>(viewModelScope)
    var reason: String? = null

    fun submit(adId: Int, reason: String, comment: String) = sending.run {
        api.complaint(adId, SendComplaint(reason, comment.trim().ifBlank { null }))
        Unit
    }
}

class ComplaintFragment : ScreenFragment("Жалоба на объявление", back = true) {
    private val model by viewModels<ComplaintViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        choice("Причина жалобы", reasons.keys.toList(), model.reason, { reasons.getValue(it) }) { model.reason = it }
        val comment = input("Комментарий (необязательно)", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            multiline = true)
        val feedback = notice()
        val button = action("Отправить жалобу") {
            val selected = model.reason
            if (selected == null) feedback.notice("Выберите причину жалобы.")
            else model.submit(adId, selected, comment.value)
        }
        watch(model.sending.state) { state ->
            button.isEnabled = state !is RequestState.Loading
            if (state is RequestState.Ready) {
                model.sending.reset()
                Toast.makeText(requireContext(), "Жалоба отправлена", Toast.LENGTH_SHORT).show()
                findNavController().popBackStack()
            } else {
                feedback.notice(state.feedback("Отправляем жалобу…"))
            }
        }
    }
}
