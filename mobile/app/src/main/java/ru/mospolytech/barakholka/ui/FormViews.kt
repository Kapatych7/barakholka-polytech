package ru.mospolytech.barakholka.ui

import android.graphics.drawable.ColorDrawable
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal class InputField(val container: TextInputLayout, val edit: TextInputEditText) {
    val value: String get() = edit.text?.toString().orEmpty()

    fun validate(message: String?): Boolean {
        container.error = message
        return message == null
    }

    fun set(value: String) {
        if (value != this.value) edit.setText(value)
    }
}

internal fun LinearLayout.input(
    label: String,
    type: Int = android.text.InputType.TYPE_CLASS_TEXT,
    value: String = "",
    multiline: Boolean = false,
    obscured: Boolean = false,
): InputField {
    val box = TextInputLayout(context).apply {
        hint = label
        if (obscured) endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
    }
    val edit = TextInputEditText(box.context).apply {
        inputType = type
        if (multiline) minLines = 3 else setSingleLine(true)
        setText(value)
    }
    box.addView(edit, LinearLayout.LayoutParams(-1, -2))
    item(box, 12)
    return InputField(box, edit)
}

internal fun LinearLayout.notice(): TextView = label("").apply {
    visibility = View.GONE
    accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
}

internal fun TextView.notice(value: String?) {
    text = value
    visibility = if (value == null) View.GONE else View.VISIBLE
}

internal fun LinearLayout.section(): LinearLayout = LinearLayout(context).apply {
    orientation = LinearLayout.VERTICAL
}.also { item(it) }

internal fun LinearLayout.picture(data: Any, description: String, height: Int = 185) {
    val view = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        contentDescription = description
        val surface = MaterialColors.getColor(this@picture, MaterialR.attr.colorSurfaceVariant)
        setBackgroundColor(surface)
        load(data) {
            crossfade(true)
            error(ColorDrawable(surface))
        }
    }
    addView(view, LinearLayout.LayoutParams(-1, context.dp(height)).apply { bottomMargin = context.dp(10) })
}

internal fun <T> LinearLayout.choice(
    title: String,
    items: List<T>,
    initially: T?,
    text: (T) -> String,
    onChoose: (T) -> Unit,
) {
    val selected = label(initially?.let(text) ?: "Не выбрано")
    action(title, secondary = true) {
        MaterialAlertDialogBuilder(context).setTitle(title)
            .setItems(items.map(text).toTypedArray()) { _, index ->
                val picked = items[index]
                selected.text = text(picked)
                onChoose(picked)
            }
            .setNegativeButton("Отмена", null)
            .show()
    }.isEnabled = items.isNotEmpty()
}

internal fun parsePrice(value: String): BigDecimal? =
    value.trim().replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() >= 0 }

internal fun formatPrice(value: String): String =
    "${value.toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString()?.replace('.', ',') ?: value} ₽"

internal fun statusLabel(status: String): String = when (status) {
    "active" -> "Активно"
    "closed" -> "Закрыто"
    "archived" -> "В архиве"
    "hidden" -> "Скрыто"
    else -> status
}

internal fun messageTime(value: String): String = runCatching {
    Instant.parse(value).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd.MM HH:mm"))
}.getOrDefault("")
