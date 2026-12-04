package ru.mospolytech.barakholka.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.snackbar.Snackbar
import ru.mospolytech.barakholka.R

object PolytechColors {
    // Поверхности и границы (Soft Graphite)
    const val BG_NAV = 0xFF141417.toInt()
    const val BG_CANVAS = 0xFF1B1B1F.toInt()
    const val BG_SURFACE = 0xFF232329.toInt()
    const val BG_SURFACE_ALT = 0xFF2C2C34.toInt()
    const val BG_ELEVATED = 0xFF35353F.toInt()
    const val BORDER_SUBTLE = 0xFF3E3E4A.toInt()
    const val BORDER_ACCENT = 0xFF5E6CEB.toInt()
    const val BORDER_DANGER = 0xFFEC5B67.toInt()

    // Текст и иконки
    const val TEXT_PRIMARY = 0xFFF4F4F7.toInt()
    const val TEXT_SECONDARY = 0xFF9B9BAA.toInt()
    const val TEXT_MUTED = 0xFF727282.toInt()
    const val TEXT_PLACEHOLDER = 0xA69B9BAA.toInt() // #9B9BAA alpha 0.65
    const val TEXT_ON_ACCENT = 0xFFFFFFFF.toInt()
    const val TEXT_ACCENT = 0xFF7B88F5.toInt()

    // Акценты и семантика
    const val BG_ACCENT = 0xFF5E6CEB.toInt()
    const val BG_ACCENT_PRESSED = 0xFF4C59D8.toInt()
    const val BG_ACCENT_SOFT = 0xFF262A4A.toInt()

    const val TEXT_CYAN = 0xFF3BC6C9.toInt()
    const val BG_CYAN_SOFT = 0xFF1B373A.toInt()

    const val TEXT_SUCCESS = 0xFF34C77B.toInt()
    const val BG_SUCCESS_SOFT = 0xFF1A3528.toInt()

    const val BG_DANGER = 0xFFEC5B67.toInt()
    const val BG_DANGER_PRESSED = 0xFFD44A56.toInt()
    const val TEXT_DANGER = 0xFFEC5B67.toInt()
    const val BG_DANGER_SOFT = 0xFF3D2126.toInt()

    const val TEXT_WARNING = 0xFFF29F3D.toInt()
    const val BG_WARNING_SOFT = 0xFF3A2D1D.toInt()

    const val TEXT_VIOLET = 0xFFA875F7.toInt()
    const val BG_VIOLET_SOFT = 0xFF2F2542.toInt()

    const val TEXT_PINK = 0xFFE659A1.toInt()
    const val BG_PINK_SOFT = 0xFF3B2132.toInt()

    const val PHOTO_BADGE_OVERLAY = 0xCC141417.toInt()
    const val OUTGOING_TIME = 0xCCFFFFFF.toInt()

    fun categoryColor(name: String, id: Int = 0): Int {
        val lower = name.lowercase()
        return when {
            "учеб" in lower || "книг" in lower -> BG_ACCENT
            "техн" in lower || "электр" in lower -> TEXT_CYAN
            "одежд" in lower || "обув" in lower -> TEXT_PINK
            "услуг" in lower -> TEXT_SUCCESS
            "друг" in lower -> TEXT_VIOLET
            else -> when (Math.floorMod(id, 5)) {
                0 -> BG_ACCENT
                1 -> TEXT_CYAN
                2 -> TEXT_PINK
                3 -> TEXT_SUCCESS
                else -> TEXT_VIOLET
            }
        }
    }

    fun categoryPlaceholderColors(name: String, id: Int = 0): Pair<Int, Int> {
        val lower = name.lowercase()
        return when {
            "учеб" in lower || "книг" in lower -> 0xFF1E223F.toInt() to 0xFF191C30.toInt()
            "техн" in lower || "электр" in lower -> 0xFF192B34.toInt() to 0xFF17222B.toInt()
            "одежд" in lower || "обув" in lower -> 0xFF1A332A.toInt() to 0xFF172622.toInt()
            "услуг" in lower -> 0xFF1B3328.toInt() to 0xFF16241E.toInt()
            "друг" in lower -> 0xFF29213D.toInt() to 0xFF201A30.toInt()
            else -> when (Math.floorMod(id, 4)) {
                0 -> 0xFF1E223F.toInt() to 0xFF191C30.toInt()
                1 -> 0xFF192B34.toInt() to 0xFF17222B.toInt()
                2 -> 0xFF1A332A.toInt() to 0xFF172622.toInt()
                else -> 0xFF29213D.toInt() to 0xFF201A30.toInt()
            }
        }
    }

    fun locationDotColor(locationType: String?): Int =
        if (locationType == "dormitory") TEXT_CYAN else BG_ACCENT
}

object PolytechRadius {
    const val XS = 6
    const val SM = 10
    const val MD = 14
    const val LG = 18
    const val XL = 24
    const val FULL = 999
}

enum class PolytechType(
    val fontRes: Int,
    val sizeSp: Float,
    val lineHeightSp: Float,
    val letterSpacingEm: Float,
) {
    DISPLAY_PRICE_LARGE(R.font.geologica_bold, 24f, 30f, -0.01f),
    HEADING_H1(R.font.geologica_bold, 22f, 28f, -0.01f),
    HEADING_H2(R.font.geologica_semibold, 18f, 24f, -0.005f),
    HEADING_PRICE_CARD(R.font.geologica_bold, 16f, 20f, 0f),
    BODY_MEDIUM(R.font.geologica_medium, 15f, 21f, 0f),
    BODY_REGULAR(R.font.geologica_regular, 15f, 21f, 0f),
    BODY_COMPACT(R.font.geologica_medium, 14f, 19f, 0f),
    LABEL_BUTTON(R.font.geologica_semibold, 15f, 20f, 0f),
    LABEL_CHIP(R.font.geologica_medium, 13f, 16f, 0f),
    CAPTION_REGULAR(R.font.geologica_regular, 12f, 16f, 0f),
    CAPTION_MICRO(R.font.geologica_medium, 11f, 14f, 0.005f),
}

private val typefaceCache = mutableMapOf<Int, Typeface>()

fun Context.polytechFont(fontRes: Int): Typeface =
    typefaceCache.getOrPut(fontRes) {
        ResourcesCompat.getFont(this, fontRes) ?: Typeface.DEFAULT
    }

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dpF(value: Float): Float = value * resources.displayMetrics.density
fun Context.spPx(value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics).toInt()

fun TextView.applyStyle(style: PolytechType, color: Int = PolytechColors.TEXT_PRIMARY): TextView {
    typeface = context.polytechFont(style.fontRes)
    setTextSize(TypedValue.COMPLEX_UNIT_SP, style.sizeSp)
    letterSpacing = style.letterSpacingEm
    setTextColor(color)
    includeFontPadding = false
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        lineHeight = context.spPx(style.lineHeightSp)
    }
    return this
}

fun Context.roundedDrawable(
    fillColor: Int,
    radiusDp: Float,
    strokeColor: Int? = null,
    strokeWidthDp: Float = 1f,
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    cornerRadius = dpF(radiusDp)
    setColor(fillColor)
    if (strokeColor != null) {
        setStroke(dpF(strokeWidthDp).toInt().coerceAtLeast(1), strokeColor)
    }
}

fun Context.topRoundedDrawable(
    fillColor: Int,
    radiusDp: Float,
): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    val r = dpF(radiusDp)
    cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
    setColor(fillColor)
}

fun Context.clickableRoundedDrawable(
    fillColor: Int,
    pressedColor: Int,
    radiusDp: Float,
    strokeColor: Int? = null,
    strokeWidthDp: Float = 1f,
    disabledColor: Int? = null,
): Drawable {
    val normal = roundedDrawable(fillColor, radiusDp, strokeColor, strokeWidthDp)
    val pressed = roundedDrawable(pressedColor, radiusDp, strokeColor, strokeWidthDp)
    val states = StateListDrawable().apply {
        if (disabledColor != null) {
            addState(intArrayOf(-android.R.attr.state_enabled), roundedDrawable(disabledColor, radiusDp, strokeColor?.let { PolytechColors.BORDER_SUBTLE }, strokeWidthDp))
        }
        addState(intArrayOf(android.R.attr.state_pressed), pressed)
        addState(intArrayOf(), normal)
    }
    val mask = roundedDrawable(Color.WHITE, radiusDp)
    return RippleDrawable(ColorStateList.valueOf(0x26FFFFFF), states, mask)
}

fun Context.circleDrawable(fillColor: Int, strokeColor: Int? = null, strokeWidthDp: Float = 1f): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(fillColor)
        if (strokeColor != null) {
            setStroke(dpF(strokeWidthDp).toInt().coerceAtLeast(1), strokeColor)
        }
    }

fun Context.avatarGradientDrawable(): GradientDrawable = GradientDrawable(
    GradientDrawable.Orientation.TL_BR,
    intArrayOf(PolytechColors.TEXT_CYAN, PolytechColors.BG_ACCENT),
).apply {
    shape = GradientDrawable.OVAL
}

fun Context.logoGlowDrawable(): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    gradientType = GradientDrawable.RADIAL_GRADIENT
    gradientRadius = dpF(68f)
    colors = intArrayOf(
        0x333BC6C9,
        0x265E6CEB,
        0x001B1B1F,
    )
}

fun Context.bubbleDrawable(outgoing: Boolean): GradientDrawable = GradientDrawable().apply {
    shape = GradientDrawable.RECTANGLE
    setColor(if (outgoing) PolytechColors.BG_ACCENT else PolytechColors.BG_SURFACE_ALT)
    val r = dpF(16f)
    val tail = dpF(4f)
    cornerRadii = if (outgoing) {
        floatArrayOf(r, r, r, r, tail, tail, r, r)
    } else {
        floatArrayOf(r, r, r, r, r, r, tail, tail)
    }
}

fun View.showStyledSnackbar(message: String, isError: Boolean = true) {
    val bar = Snackbar.make(this, message, Snackbar.LENGTH_LONG)
    val bgColor = PolytechColors.BG_SURFACE
    val strokeColor = if (isError) PolytechColors.BORDER_DANGER else PolytechColors.BORDER_ACCENT
    bar.view.background = context.roundedDrawable(bgColor, 14f, strokeColor, 1f)
    val tv = bar.view.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)
    tv?.apply {
        applyStyle(PolytechType.BODY_COMPACT, PolytechColors.TEXT_PRIMARY)
        maxLines = 4
    }
    bar.show()
}
