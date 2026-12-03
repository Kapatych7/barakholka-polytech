package ru.mospolytech.barakholka.ui

import android.app.Application
import android.text.InputType
import android.util.Patterns
import android.widget.LinearLayout
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.mospolytech.barakholka.R
import ru.mospolytech.barakholka.data.LoginRequest
import ru.mospolytech.barakholka.data.RegisterRequest

class LoginViewModel(application: Application) : MarketplaceModel(application) {
    val login = ScreenRequest<Unit>(viewModelScope)

    fun submit(email: String, password: String) = login.run {
        val result = api.login(LoginRequest(email, password))
        withContext(Dispatchers.IO) { marketplace.sessions.save(result) }
    }
}

class RegisterViewModel(application: Application) : MarketplaceModel(application) {
    val register = ScreenRequest<Unit>(viewModelScope)

    fun submit(email: String, password: String, firstName: String, lastName: String) = register.run {
        val result = api.register(RegisterRequest(email, password, firstName, lastName))
        withContext(Dispatchers.IO) { marketplace.sessions.save(result) }
    }
}

private val emailType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
private val passwordType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD

class LoginFragment : ScreenFragment("Вход") {
    private val model by viewModels<LoginViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        heading("Барахолка Политех")
        label("Вход в аккаунт")
        val email = input("Электронная почта", emailType)
        val password = input("Пароль", passwordType, obscured = true)
        val notice = notice()
        val submit = action("Войти") {
            val mail = email.value.trim()
            val mailValid = email.validate(if (Patterns.EMAIL_ADDRESS.matcher(mail).matches()) null else "Укажите почту")
            val passwordValid = password.validate(if (password.value.isNotEmpty()) null else "Введите пароль")
            if (mailValid && passwordValid) model.submit(mail, password.value)
        }
        val register = action("Создать аккаунт", secondary = true) { go(R.id.register) }
        watch(model.login.state) { state ->
            submit.isEnabled = state !is RequestState.Loading
            register.isEnabled = submit.isEnabled
            notice.notice(state.feedback("Входим…"))
        }
    }
}

class RegisterFragment : ScreenFragment("Регистрация", back = true) {
    private val model by viewModels<RegisterViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        val first = input("Имя", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        val last = input("Фамилия", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        val email = input("Электронная почта", emailType)
        val password = input("Пароль", passwordType, obscured = true)
        val notice = notice()
        val submit = action("Зарегистрироваться") {
            val mail = email.value.trim()
            val validators = listOf(
                first.validate(if (first.value.trim().length in 1..100) null else "Укажите имя"),
                last.validate(if (last.value.trim().length in 1..100) null else "Укажите фамилию"),
                email.validate(if (Patterns.EMAIL_ADDRESS.matcher(mail).matches()) null else "Укажите почту"),
                password.validate(if (password.value.length in 8..128) null else "От 8 до 128 символов"),
            )
            if (validators.all { it }) model.submit(mail, password.value, first.value.trim(), last.value.trim())
        }
        watch(model.register.state) { state ->
            submit.isEnabled = state !is RequestState.Loading
            notice.notice(state.feedback("Создаём аккаунт…"))
        }
    }
}
