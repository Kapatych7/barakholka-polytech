package ru.mospolytech.barakholka.ui

import android.app.Application
import android.text.InputType
import android.util.Patterns
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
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

/**
 * Экран 01 · Вход
 */
class LoginFragment : ScreenFragment("Вход") {
    private val model by viewModels<LoginViewModel>()

    override fun topPaddingDp(): Int = 36
    override fun bottomPaddingDp(): Int = 24

    override fun render(content: LinearLayout) = with(content) {
        val hero = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val logoWrap = FrameLayout(context).apply {
            background = context.logoGlowDrawable()
        }
        logoWrap.addView(ImageView(context).apply {
            setImageResource(R.drawable.mospolytech_logo_ring)
            contentDescription = "Логотип Московского Политеха"
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, FrameLayout.LayoutParams(context.dp(68), context.dp(68), Gravity.CENTER))
        hero.addView(logoWrap, LinearLayout.LayoutParams(context.dp(120), context.dp(120)).apply {
            bottomMargin = context.dp(8)
        })

        hero.addView(TextView(context).apply {
            text = "Барахолка Политех"
            applyStyle(PolytechType.HEADING_H1, PolytechColors.TEXT_PRIMARY)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = context.dp(6) })

        hero.addView(TextView(context).apply {
            text = "Объявления студентов Московского Политеха"
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = context.dp(24) })

        item(hero, 4)

        val email = polytechInput(
            label = "Email",
            placeholder = "example@mail.ru",
            inputType = emailType,
            gap = 12,
        )
        val password = polytechInput(
            label = "Пароль",
            placeholder = "••••••••",
            inputType = passwordType,
            passwordToggle = true,
            gap = 18,
        )

        val submit = polytechButton("Войти", PolytechButtonStyle.PRIMARY, gap = 14) {
            val mail = email.value.trim()
            val mailValid = email.validate(if (Patterns.EMAIL_ADDRESS.matcher(mail).matches()) null else "Укажите корректную почту")
            val passwordValid = password.validate(if (password.value.isNotEmpty()) null else "Введите пароль")
            if (mailValid && passwordValid) model.submit(mail, password.value)
        }

        item(
            context.infoBannerView(
                "Сделки между студентами — встречи в корпусах и 11 общежитиях Политеха",
                PolytechColors.TEXT_CYAN,
            ),
            gap = 16,
        )

        // Spacer pushes footer link to bottom on tall screens
        addView(View(context), LinearLayout.LayoutParams(-1, 0, 1f))

        val registerLink = TextView(context).apply {
            text = accentSpan("Нет аккаунта? Зарегистрироваться", "Зарегистрироваться")
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
            gravity = Gravity.CENTER
            setPadding(context.dp(8), context.dp(12), context.dp(8), context.dp(4))
            setOnClickListener { go(R.id.register) }
        }
        addView(registerLink, LinearLayout.LayoutParams(-1, -2))

        watch(model.login.state) { state ->
            val loading = state is RequestState.Loading
            submit.isEnabled = !loading
            submit.text = if (loading) "Входим…" else "Войти"
            registerLink.isEnabled = !loading
            if (state is RequestState.Failed) {
                showError(state.message)
                model.login.reset()
            }
        }
    }
}

/**
 * Экран 02 · Регистрация
 */
class RegisterFragment : ScreenFragment("Регистрация", back = true) {
    private val model by viewModels<RegisterViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        label(
            "Создайте аккаунт, чтобы подавать объявления и писать продавцам",
            PolytechType.CAPTION_REGULAR,
            PolytechColors.TEXT_SECONDARY,
            gap = 16,
        )

        val first = polytechInput(
            label = "Имя",
            placeholder = "Как к вам обращаться",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS,
            gap = 12,
        )
        val last = polytechInput(
            label = "Фамилия",
            placeholder = "Укажите вашу фамилию",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS,
            gap = 12,
        )
        val email = polytechInput(
            label = "Email",
            placeholder = "example@mail.ru",
            inputType = emailType,
            gap = 12,
        )
        val password = polytechInput(
            label = "Пароль",
            placeholder = "Не менее 8 символов",
            inputType = passwordType,
            passwordToggle = true,
            gap = 12,
        )
        val confirmPassword = polytechInput(
            label = "Повторите пароль",
            placeholder = "••••••••",
            inputType = passwordType,
            passwordToggle = false,
            gap = 10,
        )

        val rulesCheck = PolytechCheckbox(
            context,
            accentSpan("Принимаю правила площадки", "правила площадки"),
            initial = false,
        )
        item(rulesCheck, 4)

        val rulesError = TextView(context).apply {
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_DANGER)
            visibility = View.GONE
        }
        item(rulesError, 14)

        val submit = polytechButton("Зарегистрироваться", PolytechButtonStyle.PRIMARY, gap = 14) {
            val mail = email.value.trim()
            val rulesOk = rulesCheck.isChecked
            rulesError.text = "Подтвердите согласие с правилами площадки"
            rulesError.visibility = if (rulesOk) View.GONE else View.VISIBLE
            val validators = listOf(
                first.validate(if (first.value.trim().length in 1..100) null else "Укажите имя"),
                last.validate(if (last.value.trim().length in 1..100) null else "Укажите фамилию"),
                email.validate(if (Patterns.EMAIL_ADDRESS.matcher(mail).matches()) null else "Укажите корректную почту"),
                password.validate(if (password.value.length in 8..128) null else "От 8 до 128 символов"),
                confirmPassword.validate(
                    when {
                        confirmPassword.value.isEmpty() -> "Повторите пароль"
                        confirmPassword.value != password.value -> "Пароли не совпадают"
                        else -> null
                    },
                ),
                rulesOk,
            )
            if (validators.all { it }) {
                model.submit(mail, password.value, first.value.trim(), last.value.trim())
            }
        }

        addView(View(context), LinearLayout.LayoutParams(-1, 0, 1f))

        val loginLink = TextView(context).apply {
            text = accentSpan("Уже есть аккаунт? Войти", "Войти")
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
            gravity = Gravity.CENTER
            setPadding(context.dp(8), context.dp(10), context.dp(8), context.dp(4))
            setOnClickListener { findNavController().popBackStack() }
        }
        addView(loginLink, LinearLayout.LayoutParams(-1, -2))

        watch(model.register.state) { state ->
            val loading = state is RequestState.Loading
            submit.isEnabled = !loading
            submit.text = if (loading) "Создаём аккаунт…" else "Зарегистрироваться"
            if (state is RequestState.Failed) {
                showError(state.message)
                model.register.reset()
            }
        }
    }
}
