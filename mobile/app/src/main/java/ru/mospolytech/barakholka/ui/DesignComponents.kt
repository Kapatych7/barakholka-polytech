package ru.mospolytech.barakholka.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import ru.mospolytech.barakholka.R
import ru.mospolytech.barakholka.data.Option

enum class PolytechButtonStyle {
    PRIMARY,
    SECONDARY,
    DESTRUCTIVE_OUTLINE,
    DESTRUCTIVE_SOLID,
}

class PolytechButton(context: Context, private val style: PolytechButtonStyle) : TextView(context) {
    init {
        applyStyle(PolytechType.LABEL_BUTTON, textColorFor(true))
        gravity = Gravity.CENTER
        minHeight = context.dp(48)
        minimumHeight = context.dp(48)
        setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(12))
        isClickable = true
        isFocusable = true
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        updateAppearance()
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        updateAppearance()
    }

    private fun textColorFor(enabled: Boolean): Int {
        if (!enabled) return PolytechColors.TEXT_MUTED
        return when (style) {
            PolytechButtonStyle.PRIMARY -> PolytechColors.TEXT_ON_ACCENT
            PolytechButtonStyle.SECONDARY -> PolytechColors.TEXT_PRIMARY
            PolytechButtonStyle.DESTRUCTIVE_OUTLINE -> PolytechColors.TEXT_DANGER
            PolytechButtonStyle.DESTRUCTIVE_SOLID -> PolytechColors.TEXT_ON_ACCENT
        }
    }

    private fun updateAppearance() {
        setTextColor(textColorFor(isEnabled))
        background = when (style) {
            PolytechButtonStyle.PRIMARY -> context.clickableRoundedDrawable(
                fillColor = PolytechColors.BG_ACCENT,
                pressedColor = PolytechColors.BG_ACCENT_PRESSED,
                radiusDp = PolytechRadius.MD.toFloat(),
                disabledColor = PolytechColors.BG_SURFACE_ALT,
            )
            PolytechButtonStyle.SECONDARY -> context.clickableRoundedDrawable(
                fillColor = PolytechColors.BG_SURFACE_ALT,
                pressedColor = PolytechColors.BG_ELEVATED,
                radiusDp = PolytechRadius.MD.toFloat(),
                strokeColor = PolytechColors.BORDER_SUBTLE,
                disabledColor = PolytechColors.BG_SURFACE_ALT,
            )
            PolytechButtonStyle.DESTRUCTIVE_OUTLINE -> context.clickableRoundedDrawable(
                fillColor = PolytechColors.BG_DANGER_SOFT,
                pressedColor = PolytechColors.BG_DANGER,
                radiusDp = PolytechRadius.MD.toFloat(),
                strokeColor = PolytechColors.BORDER_DANGER,
                disabledColor = PolytechColors.BG_SURFACE_ALT,
            )
            PolytechButtonStyle.DESTRUCTIVE_SOLID -> context.clickableRoundedDrawable(
                fillColor = PolytechColors.BG_DANGER,
                pressedColor = PolytechColors.BG_DANGER_PRESSED,
                radiusDp = PolytechRadius.MD.toFloat(),
                disabledColor = PolytechColors.BG_SURFACE_ALT,
            )
        }
    }
}

fun LinearLayout.polytechButton(
    text: String,
    style: PolytechButtonStyle = PolytechButtonStyle.PRIMARY,
    gap: Int = 10,
    onClick: () -> Unit,
): PolytechButton = PolytechButton(context, style).apply {
    this.text = text
    setOnClickListener { onClick() }
}.also {
    addView(it, LinearLayout.LayoutParams(-1, context.dp(48)).apply { bottomMargin = context.dp(gap) })
}

fun LinearLayout.polytechTextDangerButton(
    text: String,
    iconRes: Int? = null,
    onClick: () -> Unit,
): LinearLayout = LinearLayout(context).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER
    minimumHeight = context.dp(40)
    setPadding(context.dp(12), context.dp(8), context.dp(12), context.dp(8))
    background = context.clickableRoundedDrawable(Color.TRANSPARENT, PolytechColors.BG_DANGER_SOFT, 10f)
    if (iconRes != null) {
        addView(ImageView(context).apply {
            setImageResource(iconRes)
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_DANGER))
        }, LinearLayout.LayoutParams(context.dp(16), context.dp(16)).apply { marginEnd = context.dp(8) })
    }
    addView(TextView(context).apply {
        this.text = text
        applyStyle(PolytechType.LABEL_CHIP, PolytechColors.TEXT_DANGER)
    })
    setOnClickListener { onClick() }
}.also {
    addView(it, LinearLayout.LayoutParams(-1, -2))
}

class PolytechInputField(
    val root: LinearLayout,
    val box: LinearLayout,
    val edit: EditText,
    private val errorView: TextView,
    private val helperView: TextView,
) {
    private var hasError = false

    val value: String get() = edit.text?.toString().orEmpty()

    init {
        edit.setOnFocusChangeListener { _, _ -> refreshBorder() }
        edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                if (hasError) validate(null)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        refreshBorder()
    }

    fun validate(message: String?): Boolean {
        hasError = message != null
        errorView.text = message.orEmpty()
        errorView.isVisible = hasError
        helperView.isVisible = !hasError && helperView.text.isNotEmpty()
        refreshBorder()
        return !hasError
    }

    fun set(text: String) {
        if (text != value) edit.setText(text)
    }

    private fun refreshBorder() {
        val strokeColor = when {
            hasError -> PolytechColors.BORDER_DANGER
            edit.isFocused -> PolytechColors.BORDER_ACCENT
            else -> PolytechColors.BORDER_SUBTLE
        }
        val strokeWidth = if (hasError || edit.isFocused) 1.5f else 1f
        box.background = root.context.roundedDrawable(
            PolytechColors.BG_SURFACE_ALT,
            PolytechRadius.MD.toFloat(),
            strokeColor,
            strokeWidth,
        )
    }
}

fun LinearLayout.polytechInput(
    label: String? = null,
    placeholder: String = "",
    inputType: Int = InputType.TYPE_CLASS_TEXT,
    value: String = "",
    multiline: Boolean = false,
    passwordToggle: Boolean = false,
    helper: String? = null,
    gap: Int = 12,
): PolytechInputField {
    val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    if (label != null) {
        container.addView(TextView(context).apply {
            text = label
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(6) })
    }
    val box = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = if (multiline) Gravity.TOP else Gravity.CENTER_VERTICAL
        minimumHeight = context.dp(if (multiline) 96 else 48)
        setPadding(context.dp(14), context.dp(if (multiline) 12 else 0), context.dp(14), context.dp(if (multiline) 12 else 0))
    }
    var hidden = passwordToggle
    val edit = EditText(context).apply {
        applyStyle(PolytechType.BODY_REGULAR, PolytechColors.TEXT_PRIMARY)
        background = null
        hint = placeholder
        setHintTextColor(PolytechColors.TEXT_PLACEHOLDER)
        this.inputType = if (passwordToggle) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        } else {
            inputType
        }
        if (multiline) {
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
            setSingleLine(false)
        } else {
            setSingleLine(true)
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
        }
        setPadding(0, 0, 0, 0)
        setText(value)
    }
    box.addView(edit, LinearLayout.LayoutParams(0, if (multiline) -2 else context.dp(48), 1f))

    if (passwordToggle) {
        val toggle = TextView(context).apply {
            text = "Показать"
            applyStyle(PolytechType.LABEL_CHIP, PolytechColors.TEXT_ACCENT)
            setPadding(context.dp(8), context.dp(8), 0, context.dp(8))
            setOnClickListener {
                val cursor = edit.selectionEnd.coerceAtLeast(0)
                hidden = !hidden
                edit.inputType = if (hidden) {
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                } else {
                    InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                }
                edit.typeface = context.polytechFont(PolytechType.BODY_REGULAR.fontRes)
                edit.setSelection(cursor.coerceAtMost(edit.text?.length ?: 0))
                text = if (hidden) "Показать" else "Скрыть"
            }
        }
        box.addView(toggle, LinearLayout.LayoutParams(-2, -2))
    }
    container.addView(box, LinearLayout.LayoutParams(-1, -2))

    val errorView = TextView(context).apply {
        applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_DANGER)
        isVisible = false
    }
    container.addView(errorView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(4) })

    val helperView = TextView(context).apply {
        text = helper.orEmpty()
        applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_MUTED)
        isVisible = !helper.isNullOrBlank()
    }
    container.addView(helperView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(4) })

    addView(container, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(gap) })
    return PolytechInputField(container, box, edit, errorView, helperView)
}

class PolytechSelectField(
    val root: LinearLayout,
    private val box: LinearLayout,
    private val dot: View,
    private val valueText: TextView,
    private val errorView: TextView,
    private val placeholder: String,
) {
    fun setValue(text: String?, dotColor: Int? = null) {
        if (text.isNullOrBlank()) {
            valueText.text = placeholder
            valueText.setTextColor(PolytechColors.TEXT_PLACEHOLDER)
        } else {
            valueText.text = text
            valueText.setTextColor(PolytechColors.TEXT_PRIMARY)
        }
        if (dotColor != null) {
            dot.isVisible = true
            dot.background = root.context.circleDrawable(dotColor)
        } else {
            dot.isVisible = false
        }
        setError(null)
    }

    fun setError(message: String?) {
        val hasErr = message != null
        errorView.text = message.orEmpty()
        errorView.isVisible = hasErr
        box.background = root.context.clickableRoundedDrawable(
            fillColor = PolytechColors.BG_SURFACE_ALT,
            pressedColor = PolytechColors.BG_ELEVATED,
            radiusDp = PolytechRadius.MD.toFloat(),
            strokeColor = if (hasErr) PolytechColors.BORDER_DANGER else PolytechColors.BORDER_SUBTLE,
            strokeWidthDp = if (hasErr) 1.5f else 1f,
        )
    }
}

fun LinearLayout.polytechSelect(
    label: String? = null,
    placeholder: String,
    initialValue: String? = null,
    initialDotColor: Int? = null,
    helper: String? = null,
    gap: Int = 12,
    onClick: () -> Unit,
): PolytechSelectField {
    val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    if (label != null) {
        container.addView(TextView(context).apply {
            text = label
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(6) })
    }
    val box = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = context.dp(48)
        setPadding(context.dp(14), 0, context.dp(12), 0)
        background = context.clickableRoundedDrawable(
            PolytechColors.BG_SURFACE_ALT,
            PolytechColors.BG_ELEVATED,
            PolytechRadius.MD.toFloat(),
            PolytechColors.BORDER_SUBTLE,
        )
        setOnClickListener { onClick() }
    }
    val dot = View(context).apply { isVisible = false }
    box.addView(dot, LinearLayout.LayoutParams(context.dp(8), context.dp(8)).apply { marginEnd = context.dp(10) })

    val valueText = TextView(context).apply {
        applyStyle(PolytechType.BODY_REGULAR, PolytechColors.TEXT_PRIMARY)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    box.addView(valueText, LinearLayout.LayoutParams(0, -2, 1f))

    box.addView(ImageView(context).apply {
        setImageResource(R.drawable.ic_chevron_down)
        ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_SECONDARY))
    }, LinearLayout.LayoutParams(context.dp(20), context.dp(20)).apply { marginStart = context.dp(8) })

    container.addView(box, LinearLayout.LayoutParams(-1, context.dp(48)))

    val errorView = TextView(context).apply {
        applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_DANGER)
        isVisible = false
    }
    container.addView(errorView, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(4) })

    if (!helper.isNullOrBlank()) {
        container.addView(TextView(context).apply {
            text = helper
            applyStyle(PolytechType.CAPTION_MICRO, PolytechColors.TEXT_MUTED)
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(6) })
    }

    addView(container, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(gap) })
    return PolytechSelectField(container, box, dot, valueText, errorView, placeholder).apply {
        setValue(initialValue, initialDotColor)
    }
}

class PolytechCheckbox(context: Context, text: CharSequence, initial: Boolean = false) : LinearLayout(context) {
    private val box: FrameLayout
    private val check: ImageView
    var isChecked: Boolean = initial
        set(value) {
            field = value
            refresh()
        }

    init {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, context.dp(4), 0, context.dp(4))
        isClickable = true
        isFocusable = true

        box = FrameLayout(context)
        check = ImageView(context).apply {
            setImageResource(R.drawable.ic_check)
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_ON_ACCENT))
        }
        box.addView(check, FrameLayout.LayoutParams(context.dp(14), context.dp(14), Gravity.CENTER))
        addView(box, LayoutParams(context.dp(20), context.dp(20)).apply { marginEnd = context.dp(10) })

        addView(TextView(context).apply {
            this.text = text
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        }, LayoutParams(0, -2, 1f))

        setOnClickListener { isChecked = !isChecked }
        refresh()
    }

    private fun refresh() {
        check.isVisible = isChecked
        box.background = if (isChecked) {
            context.roundedDrawable(PolytechColors.BG_ACCENT, PolytechRadius.XS.toFloat())
        } else {
            context.roundedDrawable(PolytechColors.BG_SURFACE_ALT, PolytechRadius.XS.toFloat(), PolytechColors.BORDER_SUBTLE, 1.5f)
        }
    }
}

fun accentSpan(full: String, highlight: String): SpannableString = SpannableString(full).apply {
    val start = full.indexOf(highlight)
    if (start >= 0) {
        setSpan(
            ForegroundColorSpan(PolytechColors.TEXT_ACCENT),
            start,
            start + highlight.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
    }
}

fun Context.polytechRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    minimumHeight = dp(40)
    setPadding(dp(2), dp(6), dp(2), dp(6))
    background = clickableRoundedDrawable(Color.TRANSPARENT, PolytechColors.BG_SURFACE, 10f)

    val outer = FrameLayout(context).apply {
        background = if (selected) {
            circleDrawable(PolytechColors.BG_ACCENT_SOFT, PolytechColors.BG_ACCENT, 2f)
        } else {
            circleDrawable(PolytechColors.BG_SURFACE_ALT, PolytechColors.BORDER_SUBTLE, 1.5f)
        }
    }
    if (selected) {
        outer.addView(View(context).apply {
            background = circleDrawable(PolytechColors.BG_ACCENT)
        }, FrameLayout.LayoutParams(dp(10), dp(10), Gravity.CENTER))
    }
    addView(outer, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(12) })

    addView(TextView(context).apply {
        text = label
        applyStyle(PolytechType.BODY_COMPACT, if (selected) PolytechColors.TEXT_PRIMARY else PolytechColors.TEXT_SECONDARY)
    }, LinearLayout.LayoutParams(0, -2, 1f))

    setOnClickListener { onClick() }
}

fun Context.polytechChip(
    label: String,
    selected: Boolean = false,
    soft: Boolean = false,
    dotColor: Int? = null,
    onClick: () -> Unit,
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    minimumHeight = dp(36)
    setPadding(dp(14), dp(8), dp(14), dp(8))
    background = when {
        selected && soft -> clickableRoundedDrawable(
            PolytechColors.BG_ACCENT_SOFT, PolytechColors.BG_ELEVATED, PolytechRadius.FULL.toFloat(), PolytechColors.BORDER_ACCENT,
        )
        selected -> clickableRoundedDrawable(
            PolytechColors.BG_ACCENT, PolytechColors.BG_ACCENT_PRESSED, PolytechRadius.FULL.toFloat(),
        )
        else -> clickableRoundedDrawable(
            PolytechColors.BG_SURFACE_ALT, PolytechColors.BG_ELEVATED, PolytechRadius.FULL.toFloat(), PolytechColors.BORDER_SUBTLE,
        )
    }
    if (dotColor != null) {
        addView(View(context).apply {
            background = circleDrawable(dotColor)
        }, LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginEnd = dp(6) })
    }
    addView(TextView(context).apply {
        text = label
        applyStyle(
            PolytechType.LABEL_CHIP,
            when {
                selected && soft -> PolytechColors.TEXT_ACCENT
                selected -> PolytechColors.TEXT_ON_ACCENT
                else -> PolytechColors.TEXT_SECONDARY
            },
        )
        maxLines = 1
    })
    setOnClickListener { onClick() }
}

fun Context.polytechBadge(
    text: String,
    bgColor: Int,
    fgColor: Int,
    showDot: Boolean = true,
    horizontalPadDp: Int = 8,
    verticalPadDp: Int = 3,
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(horizontalPadDp), dp(verticalPadDp), dp(horizontalPadDp), dp(verticalPadDp))
    background = roundedDrawable(bgColor, PolytechRadius.FULL.toFloat())
    if (showDot) {
        addView(View(context).apply {
            background = circleDrawable(fgColor)
        }, LinearLayout.LayoutParams(dp(5), dp(5)).apply { marginEnd = dp(5) })
    }
    addView(TextView(context).apply {
        this.text = text
        applyStyle(PolytechType.CAPTION_MICRO, fgColor)
        maxLines = 1
    })
}

fun Context.statusBadge(status: String): LinearLayout = when (status) {
    "active" -> polytechBadge("Активно", PolytechColors.BG_SUCCESS_SOFT, PolytechColors.TEXT_SUCCESS)
    "closed" -> polytechBadge("Закрыто", PolytechColors.BG_SURFACE_ALT, PolytechColors.TEXT_SECONDARY)
    "archived" -> polytechBadge("В архиве", PolytechColors.BG_VIOLET_SOFT, PolytechColors.TEXT_VIOLET)
    "hidden" -> polytechBadge("Скрыто", PolytechColors.BG_WARNING_SOFT, PolytechColors.TEXT_WARNING)
    else -> polytechBadge(status, PolytechColors.BG_SURFACE_ALT, PolytechColors.TEXT_SECONDARY)
}

fun Context.freeBadge(): LinearLayout =
    polytechBadge("Бесплатно", PolytechColors.BG_SUCCESS_SOFT, PolytechColors.TEXT_SUCCESS)

fun Context.mainPhotoBadge(): LinearLayout =
    polytechBadge("Главное", PolytechColors.BG_CYAN_SOFT, PolytechColors.TEXT_CYAN, showDot = false, horizontalPadDp = 7, verticalPadDp = 2)

fun Context.unreadBadge(count: Int): TextView = TextView(this).apply {
    text = if (count > 99) "99+" else count.toString()
    applyStyle(PolytechType.CAPTION_MICRO, PolytechColors.TEXT_ON_ACCENT)
    typeface = context.polytechFont(R.font.geologica_bold)
    gravity = Gravity.CENTER
    minWidth = dp(20)
    minHeight = dp(20)
    setPadding(dp(5), 0, dp(5), 0)
    background = roundedDrawable(PolytechColors.BG_DANGER, PolytechRadius.FULL.toFloat())
}

fun Context.avatarView(initials: String, sizeDp: Int, gradient: Boolean = true): TextView = TextView(this).apply {
    text = initials
    typeface = polytechFont(R.font.geologica_bold)
    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, if (sizeDp >= 52) 18f else if (sizeDp >= 40) 14f else 12f)
    setTextColor(if (gradient) PolytechColors.TEXT_ON_ACCENT else PolytechColors.TEXT_ACCENT)
    gravity = Gravity.CENTER
    background = if (gradient) avatarGradientDrawable() else circleDrawable(PolytechColors.BG_ACCENT_SOFT, PolytechColors.BORDER_SUBTLE)
    layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
}

fun Context.dividerView(): View = View(this).apply {
    setBackgroundColor(PolytechColors.BORDER_SUBTLE)
    layoutParams = LinearLayout.LayoutParams(-1, dp(1).coerceAtLeast(1))
}

fun Context.pinnedFooterContainer(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    setBackgroundColor(PolytechColors.BG_NAV)
    addView(dividerView())
}

fun Context.infoBannerView(message: String, dotColor: Int = PolytechColors.TEXT_CYAN): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(10), dp(12), dp(10))
        background = roundedDrawable(PolytechColors.BG_SURFACE, PolytechRadius.MD.toFloat(), PolytechColors.BORDER_SUBTLE)
        addView(View(context).apply {
            background = circleDrawable(dotColor)
        }, LinearLayout.LayoutParams(dp(6), dp(6)).apply { marginEnd = dp(10) })
        addView(TextView(context).apply {
            text = message
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        }, LinearLayout.LayoutParams(0, -2, 1f))
    }

fun Context.emptyStateView(
    iconRes: Int,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    gravity = Gravity.CENTER_HORIZONTAL
    setPadding(dp(24), dp(48), dp(24), dp(36))
    addView(ImageView(context).apply {
        setImageResource(iconRes)
        ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_MUTED))
    }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { bottomMargin = dp(12) })
    addView(TextView(context).apply {
        text = title
        applyStyle(PolytechType.BODY_MEDIUM, PolytechColors.TEXT_PRIMARY)
        gravity = Gravity.CENTER
    }, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(6) })
    addView(TextView(context).apply {
        text = subtitle
        applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        gravity = Gravity.CENTER
    }, LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(16) })
    if (actionLabel != null && onAction != null) {
        addView(PolytechButton(context, PolytechButtonStyle.SECONDARY).apply {
            text = actionLabel
            setPadding(dp(20), dp(10), dp(20), dp(10))
            setOnClickListener { onAction() }
        }, LinearLayout.LayoutParams(-2, dp(44)))
    }
}

class PolytechTopBar(context: Context) : LinearLayout(context) {
    private val bar: LinearLayout
    private val navButton: ImageView
    private val avatarSlot: FrameLayout
    val titleView: TextView
    private val rightSlot: FrameLayout

    init {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(PolytechColors.BG_CANVAS)

        bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(8), 0, context.dp(8), 0)
        }

        navButton = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
            background = context.clickableRoundedDrawable(Color.TRANSPARENT, PolytechColors.BG_SURFACE_ALT, 20f)
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_PRIMARY))
            isVisible = false
        }
        bar.addView(navButton, LayoutParams(context.dp(44), context.dp(44)))

        avatarSlot = FrameLayout(context).apply { isVisible = false }
        bar.addView(avatarSlot, LayoutParams(-2, -2).apply { marginEnd = context.dp(10) })

        titleView = TextView(context).apply {
            applyStyle(PolytechType.HEADING_H2, PolytechColors.TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        bar.addView(titleView, LayoutParams(0, -2, 1f).apply {
            marginStart = context.dp(4)
            marginEnd = context.dp(8)
        })

        rightSlot = FrameLayout(context)
        bar.addView(rightSlot, LayoutParams(-2, -2))

        addView(bar, LayoutParams(-1, context.dp(56)))
        addView(context.dividerView())
    }

    fun setTitle(title: String) {
        titleView.text = title
    }

    fun setNavigation(iconRes: Int, description: String, onClick: () -> Unit) {
        navButton.isVisible = true
        navButton.setImageResource(iconRes)
        navButton.contentDescription = description
        navButton.setOnClickListener { onClick() }
    }

    fun setAvatar(initials: String) {
        avatarSlot.removeAllViews()
        avatarSlot.isVisible = true
        avatarSlot.addView(context.avatarView(initials, 34, gradient = false))
    }

    fun setRightText(label: String, color: Int = PolytechColors.TEXT_ACCENT, onClick: () -> Unit) {
        rightSlot.removeAllViews()
        rightSlot.addView(TextView(context).apply {
            text = label
            applyStyle(PolytechType.LABEL_CHIP, color)
            setPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(10))
            background = context.clickableRoundedDrawable(Color.TRANSPARENT, PolytechColors.BG_SURFACE_ALT, 10f)
            setOnClickListener { onClick() }
        })
    }

    fun setRightIcon(iconRes: Int, description: String, onClick: () -> Unit) {
        rightSlot.removeAllViews()
        rightSlot.addView(ImageView(context).apply {
            setImageResource(iconRes)
            contentDescription = description
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
            background = context.clickableRoundedDrawable(Color.TRANSPARENT, PolytechColors.BG_SURFACE_ALT, 20f)
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_PRIMARY))
            setOnClickListener { onClick() }
        }, FrameLayout.LayoutParams(context.dp(44), context.dp(44)))
    }
}

class PolytechSearchBar(
    context: Context,
    initialQuery: String,
    onSearch: (String) -> Unit,
    onFiltersClick: () -> Unit,
) : LinearLayout(context) {
    val edit: EditText
    private val clearBtn: ImageView
    private val filterBtn: LinearLayout
    private val filterIcon: ImageView
    private val filterText: TextView

    init {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL

        val searchBox = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(12), 0, context.dp(8), 0)
            background = context.roundedDrawable(PolytechColors.BG_SURFACE_ALT, PolytechRadius.FULL.toFloat(), PolytechColors.BORDER_SUBTLE)
        }
        searchBox.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_search)
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_SECONDARY))
        }, LayoutParams(context.dp(18), context.dp(18)).apply { marginEnd = context.dp(8) })

        edit = EditText(context).apply {
            applyStyle(PolytechType.BODY_COMPACT, PolytechColors.TEXT_PRIMARY)
            background = null
            hint = "Поиск объявлений"
            setHintTextColor(PolytechColors.TEXT_PLACEHOLDER)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setPadding(0, 0, 0, 0)
            setText(initialQuery)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                    onSearch(text?.toString().orEmpty().trim())
                    true
                } else false
            }
        }
        searchBox.addView(edit, LayoutParams(0, -1, 1f))

        clearBtn = ImageView(context).apply {
            setImageResource(R.drawable.ic_close)
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_SECONDARY))
            setPadding(context.dp(4), context.dp(4), context.dp(4), context.dp(4))
            isVisible = initialQuery.isNotBlank()
            setOnClickListener {
                edit.setText("")
                onSearch("")
            }
        }
        searchBox.addView(clearBtn, LayoutParams(context.dp(24), context.dp(24)))

        edit.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                clearBtn.isVisible = !s.isNullOrBlank()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        addView(searchBox, LayoutParams(0, context.dp(44), 1f).apply { marginEnd = context.dp(8) })

        filterBtn = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(context.dp(12), 0, context.dp(14), 0)
            setOnClickListener { onFiltersClick() }
        }
        filterIcon = ImageView(context).apply { setImageResource(R.drawable.ic_filter) }
        filterBtn.addView(filterIcon, LayoutParams(context.dp(16), context.dp(16)).apply { marginEnd = context.dp(6) })
        filterText = TextView(context).apply {
            text = "Фильтры"
            applyStyle(PolytechType.LABEL_CHIP, PolytechColors.TEXT_PRIMARY)
            maxLines = 1
        }
        filterBtn.addView(filterText)
        addView(filterBtn, LayoutParams(-2, context.dp(44)))

        setFiltersActive(false)
    }

    fun setFiltersActive(active: Boolean) {
        if (active) {
            filterBtn.background = context.clickableRoundedDrawable(
                PolytechColors.BG_ACCENT_SOFT, PolytechColors.BG_ELEVATED, PolytechRadius.FULL.toFloat(), PolytechColors.BORDER_ACCENT,
            )
            ImageViewCompat.setImageTintList(filterIcon, ColorStateList.valueOf(PolytechColors.TEXT_ACCENT))
            filterText.setTextColor(PolytechColors.TEXT_ACCENT)
        } else {
            filterBtn.background = context.clickableRoundedDrawable(
                PolytechColors.BG_SURFACE_ALT, PolytechColors.BG_ELEVATED, PolytechRadius.FULL.toFloat(), PolytechColors.BORDER_SUBTLE,
            )
            ImageViewCompat.setImageTintList(filterIcon, ColorStateList.valueOf(PolytechColors.TEXT_SECONDARY))
            filterText.setTextColor(PolytechColors.TEXT_PRIMARY)
        }
    }
}

class PolytechSegmentedTabs(
    context: Context,
    private val onSelect: (Int) -> Unit,
) : LinearLayout(context) {
    private val buttons = mutableListOf<TextView>()
    private var selectedIndex = 0

    init {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(3), context.dp(3), context.dp(3), context.dp(3))
        background = context.roundedDrawable(PolytechColors.BG_SURFACE, PolytechRadius.FULL.toFloat(), PolytechColors.BORDER_SUBTLE)
        minimumHeight = context.dp(42)

        repeat(3) { index ->
            val btn = TextView(context).apply {
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(context.dp(6), 0, context.dp(6), 0)
                setOnClickListener {
                    if (selectedIndex != index) {
                        setSelected(index)
                        onSelect(index)
                    }
                }
            }
            buttons += btn
            addView(btn, LayoutParams(0, context.dp(36), 1f))
        }
        setSelected(0)
    }

    fun setLabels(labels: List<String>) {
        labels.forEachIndexed { idx, label ->
            if (idx < buttons.size) buttons[idx].text = label
        }
    }

    fun setSelected(index: Int) {
        selectedIndex = index
        buttons.forEachIndexed { i, btn ->
            val active = i == index
            btn.applyStyle(
                if (active) PolytechType.LABEL_CHIP else PolytechType.CAPTION_REGULAR,
                if (active) PolytechColors.TEXT_ON_ACCENT else PolytechColors.TEXT_SECONDARY,
            )
            if (active) btn.typeface = context.polytechFont(R.font.geologica_semibold)
            btn.background = if (active) {
                context.roundedDrawable(PolytechColors.BG_ACCENT, PolytechRadius.FULL.toFloat())
            } else {
                null
            }
        }
    }
}

class PolytechBottomNav(
    context: Context,
    private val onTabSelected: (Int) -> Unit,
) : LinearLayout(context) {
    private data class TabHolder(
        val id: Int,
        val pill: FrameLayout,
        val icon: ImageView,
        val label: TextView,
        val isAccentPill: Boolean,
    )

    private val tabs = mutableListOf<TabHolder>()
    private var unreadBadgeView: TextView? = null
    private var selectedId: Int = R.id.feed

    init {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(PolytechColors.BG_NAV)
        clipChildren = false
        clipToPadding = false

        addView(context.dividerView())

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(context.dp(4), context.dp(6), context.dp(4), context.dp(8))
        }

        addTab(row, R.id.feed, "Лента", R.drawable.ic_home, isAccentPill = false, withBadge = false)
        addTab(row, R.id.editor, "Подать", R.drawable.ic_plus, isAccentPill = true, withBadge = false)
        addTab(row, R.id.chats, "Чаты", R.drawable.ic_chat, isAccentPill = false, withBadge = true)
        addTab(row, R.id.profile, "Профиль", R.drawable.ic_user, isAccentPill = false, withBadge = false)

        addView(row, LayoutParams(-1, context.dp(71)))
        setSelectedTab(R.id.feed)
    }

    private fun addTab(
        row: LinearLayout,
        tabId: Int,
        title: String,
        iconRes: Int,
        isAccentPill: Boolean,
        withBadge: Boolean,
    ) {
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            clipChildren = false
            clipToPadding = false
            isClickable = true
            isFocusable = true
            setOnClickListener { onTabSelected(tabId) }
        }

        val iconWrap = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }

        val pill = FrameLayout(context).apply {
            clipChildren = false
            clipToPadding = false
        }
        val icon = ImageView(context).apply { setImageResource(iconRes) }
        pill.addView(icon, FrameLayout.LayoutParams(context.dp(20), context.dp(20), Gravity.CENTER))
        iconWrap.addView(pill, FrameLayout.LayoutParams(context.dp(44), context.dp(30), Gravity.CENTER))

        if (withBadge) {
            val badge = context.unreadBadge(0).apply {
                isVisible = false
            }
            unreadBadgeView = badge
            iconWrap.addView(badge, FrameLayout.LayoutParams(-2, context.dp(18), Gravity.TOP or Gravity.END).apply {
                topMargin = -context.dp(3)
                marginEnd = -context.dp(6)
            })
        }

        column.addView(iconWrap, LayoutParams(context.dp(52), context.dp(32)))

        val label = TextView(context).apply {
            text = title
            applyStyle(PolytechType.CAPTION_MICRO, PolytechColors.TEXT_SECONDARY)
            gravity = Gravity.CENTER
            maxLines = 1
        }
        column.addView(label, LayoutParams(-2, -2).apply { topMargin = context.dp(4) })

        tabs += TabHolder(tabId, pill, icon, label, isAccentPill)
        row.addView(column, LayoutParams(0, -1, 1f))
    }

    fun setSelectedTab(id: Int) {
        selectedId = id
        tabs.forEach { tab ->
            val active = tab.id == id
            when {
                tab.isAccentPill -> {
                    tab.pill.background = context.roundedDrawable(PolytechColors.BG_ACCENT, PolytechRadius.FULL.toFloat())
                    ImageViewCompat.setImageTintList(tab.icon, ColorStateList.valueOf(PolytechColors.TEXT_ON_ACCENT))
                    tab.label.setTextColor(if (active) PolytechColors.TEXT_ACCENT else PolytechColors.TEXT_PRIMARY)
                    tab.label.typeface = context.polytechFont(R.font.geologica_semibold)
                }
                active -> {
                    tab.pill.background = context.roundedDrawable(PolytechColors.BG_ACCENT_SOFT, PolytechRadius.FULL.toFloat())
                    ImageViewCompat.setImageTintList(tab.icon, ColorStateList.valueOf(PolytechColors.TEXT_ACCENT))
                    tab.label.setTextColor(PolytechColors.TEXT_ACCENT)
                    tab.label.typeface = context.polytechFont(R.font.geologica_semibold)
                }
                else -> {
                    tab.pill.background = null
                    ImageViewCompat.setImageTintList(tab.icon, ColorStateList.valueOf(PolytechColors.TEXT_SECONDARY))
                    tab.label.setTextColor(PolytechColors.TEXT_SECONDARY)
                    tab.label.typeface = context.polytechFont(R.font.geologica_medium)
                }
            }
        }
    }

    fun setUnreadCount(count: Int) {
        unreadBadgeView?.let { badge ->
            badge.isVisible = count > 0
            badge.text = if (count > 99) "99+" else count.toString()
        }
    }
}

data class SheetAction(
    val label: String,
    val color: Int = PolytechColors.TEXT_PRIMARY,
    val dotColor: Int? = null,
    val selected: Boolean = false,
    val onClick: () -> Unit,
)

fun showDarkActionSheet(context: Context, title: String, actions: List<SheetAction>) {
    val dialog = BottomSheetDialog(context, R.style.ThemeOverlay_Barakholka_BottomSheet)
    val sheet = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(16), context.dp(10), context.dp(16), context.dp(24))
        background = context.topRoundedDrawable(PolytechColors.BG_CANVAS, PolytechRadius.XL.toFloat())
    }
    sheet.addView(View(context).apply {
        background = context.roundedDrawable(PolytechColors.BORDER_SUBTLE, 99f)
    }, LinearLayout.LayoutParams(context.dp(36), context.dp(4)).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        bottomMargin = context.dp(14)
    })

    val header = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    header.addView(TextView(context).apply {
        text = title
        applyStyle(PolytechType.HEADING_H2, PolytechColors.TEXT_PRIMARY)
    }, LinearLayout.LayoutParams(0, -2, 1f))
    header.addView(ImageView(context).apply {
        setImageResource(R.drawable.ic_close)
        ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_SECONDARY))
        setPadding(context.dp(8), context.dp(8), context.dp(8), context.dp(8))
        setOnClickListener { dialog.dismiss() }
    }, LinearLayout.LayoutParams(context.dp(36), context.dp(36)))
    sheet.addView(header, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(12) })

    actions.forEach { item ->
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(48)
            setPadding(context.dp(14), context.dp(12), context.dp(14), context.dp(12))
            background = context.clickableRoundedDrawable(
                fillColor = if (item.selected) PolytechColors.BG_ACCENT_SOFT else PolytechColors.BG_SURFACE,
                pressedColor = PolytechColors.BG_ELEVATED,
                radiusDp = PolytechRadius.MD.toFloat(),
                strokeColor = if (item.selected) PolytechColors.BORDER_ACCENT else PolytechColors.BORDER_SUBTLE,
            )
            setOnClickListener {
                dialog.dismiss()
                item.onClick()
            }
        }
        if (item.dotColor != null) {
            row.addView(View(context).apply {
                background = context.circleDrawable(item.dotColor)
            }, LinearLayout.LayoutParams(context.dp(8), context.dp(8)).apply { marginEnd = context.dp(10) })
        }
        row.addView(TextView(context).apply {
            text = item.label
            applyStyle(
                PolytechType.BODY_MEDIUM,
                if (item.selected) PolytechColors.TEXT_ACCENT else item.color,
            )
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (item.selected) {
            row.addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_check)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_ACCENT))
            }, LinearLayout.LayoutParams(context.dp(18), context.dp(18)))
        }
        sheet.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(8) })
    }

    dialog.setContentView(sheet)
    dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    dialog.show()
}

/**
 * Экран 04b · Выбор места встречи (переиспользуется в 04 Фильтры, 06 Новое объявление и 11 Редактирование).
 */
fun showLocationPickerSheet(
    context: Context,
    locations: List<Option>,
    selectedId: Int?,
    allowAny: Boolean,
    onSelect: (Option?) -> Unit,
) {
    val dialog = BottomSheetDialog(context, R.style.ThemeOverlay_Barakholka_BottomSheet)
    val root = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = context.topRoundedDrawable(PolytechColors.BG_CANVAS, PolytechRadius.XL.toFloat())
        setPadding(0, context.dp(10), 0, 0)
    }

    root.addView(View(context).apply {
        background = context.roundedDrawable(PolytechColors.BORDER_SUBTLE, 99f)
    }, LinearLayout.LayoutParams(context.dp(36), context.dp(4)).apply {
        gravity = Gravity.CENTER_HORIZONTAL
        bottomMargin = context.dp(12)
    })

    val header = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(16), 0, context.dp(8), context.dp(12))
    }
    header.addView(TextView(context).apply {
        text = "Место встречи"
        applyStyle(PolytechType.HEADING_H2, PolytechColors.TEXT_PRIMARY)
    }, LinearLayout.LayoutParams(0, -2, 1f))
    header.addView(ImageView(context).apply {
        setImageResource(R.drawable.ic_close)
        contentDescription = "Закрыть"
        ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_SECONDARY))
        setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
        background = context.clickableRoundedDrawable(Color.TRANSPARENT, PolytechColors.BG_SURFACE_ALT, 20f)
        setOnClickListener { dialog.dismiss() }
    }, LinearLayout.LayoutParams(context.dp(40), context.dp(40)))
    root.addView(header)

    val list = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(16), 0, context.dp(16), context.dp(24))
    }

    if (allowAny) {
        val isAny = selectedId == null || selectedId == 0
        val anyRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = context.dp(48)
            setPadding(context.dp(14), context.dp(12), context.dp(14), context.dp(12))
            background = context.clickableRoundedDrawable(
                fillColor = if (isAny) PolytechColors.BG_ACCENT_SOFT else PolytechColors.BG_SURFACE,
                pressedColor = PolytechColors.BG_ELEVATED,
                radiusDp = PolytechRadius.MD.toFloat(),
                strokeColor = if (isAny) PolytechColors.BORDER_ACCENT else PolytechColors.BORDER_SUBTLE,
            )
            setOnClickListener {
                dialog.dismiss()
                onSelect(null)
            }
        }
        anyRow.addView(TextView(context).apply {
            text = "Любое место (не фильтровать)"
            applyStyle(PolytechType.BODY_COMPACT, if (isAny) PolytechColors.TEXT_ACCENT else PolytechColors.TEXT_PRIMARY)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (isAny) {
            anyRow.addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_check)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_ACCENT))
            }, LinearLayout.LayoutParams(context.dp(18), context.dp(18)))
        }
        list.addView(anyRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(14) })
    }

    val buildings = locations.filter { it.locationType == "academic_building" }
    val dormitories = locations.filter { it.locationType == "dormitory" }
    val others = locations.filter { it.locationType != "academic_building" && it.locationType != "dormitory" }

    fun addGroup(title: String, dotColor: Int, items: List<Option>) {
        if (items.isEmpty()) return
        val groupHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        groupHeader.addView(View(context).apply {
            background = context.circleDrawable(dotColor)
        }, LinearLayout.LayoutParams(context.dp(6), context.dp(6)).apply { marginEnd = context.dp(6) })
        groupHeader.addView(TextView(context).apply {
            text = "$title · ${items.size}"
            applyStyle(PolytechType.CAPTION_MICRO, PolytechColors.TEXT_SECONDARY)
        })
        list.addView(groupHeader, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = context.dp(4)
            bottomMargin = context.dp(8)
        })

        items.forEach { loc ->
            val selected = loc.id == selectedId
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(context.dp(14), context.dp(10), context.dp(14), context.dp(10))
                background = context.clickableRoundedDrawable(
                    fillColor = if (selected) PolytechColors.BG_ACCENT_SOFT else Color.TRANSPARENT,
                    pressedColor = PolytechColors.BG_SURFACE_ALT,
                    radiusDp = PolytechRadius.MD.toFloat(),
                    strokeColor = if (selected) PolytechColors.BORDER_ACCENT else null,
                )
                setOnClickListener {
                    dialog.dismiss()
                    onSelect(loc)
                }
            }
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            texts.addView(TextView(context).apply {
                text = loc.name
                applyStyle(PolytechType.BODY_COMPACT, if (selected) PolytechColors.TEXT_ACCENT else PolytechColors.TEXT_PRIMARY)
            })
            loc.address?.takeIf { it.isNotBlank() }?.let { addr ->
                texts.addView(TextView(context).apply {
                    text = addr
                    applyStyle(PolytechType.CAPTION_MICRO, PolytechColors.TEXT_SECONDARY)
                }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(2) })
            }
            row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            if (selected) {
                row.addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_check)
                    ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_ACCENT))
                }, LinearLayout.LayoutParams(context.dp(18), context.dp(18)).apply { marginStart = context.dp(8) })
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(4) })
        }
    }

    addGroup("Учебные корпуса", PolytechColors.BG_ACCENT, buildings)
    addGroup("Общежития", PolytechColors.TEXT_CYAN, dormitories)
    addGroup("Другие места", PolytechColors.TEXT_SECONDARY, others)

    val scroll = ScrollView(context).apply {
        addView(list, ViewGroup.LayoutParams(-1, -2))
    }
    val maxHeight = (context.resources.displayMetrics.heightPixels * 0.72f).toInt()
    root.addView(scroll, LinearLayout.LayoutParams(-1, maxHeight))

    dialog.setContentView(root)
    dialog.window?.setDimAmount(0.65f)
    dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
    dialog.behavior.skipCollapsed = true
    dialog.show()
}
