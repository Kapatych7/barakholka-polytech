package ru.mospolytech.barakholka.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import coil.load
import ru.mospolytech.barakholka.R
import ru.mospolytech.barakholka.data.ChatAd
import ru.mospolytech.barakholka.data.ChatListItem
import ru.mospolytech.barakholka.data.Offer
import ru.mospolytech.barakholka.data.Option
import ru.mospolytech.barakholka.data.Person
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RU_LOCALE = Locale.forLanguageTag("ru-RU")
private val GENITIVE_MONTHS = arrayOf(
    "января", "февраля", "марта", "апреля", "мая", "июня",
    "июля", "августа", "сентября", "октября", "ноября", "декабря",
)
private val SHORT_MONTHS = arrayOf(
    "янв", "фев", "мар", "апр", "мая", "июн",
    "июл", "авг", "сен", "окт", "ноя", "дек",
)

internal fun parsePrice(value: String): BigDecimal? =
    value.trim().replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() >= 0 }

internal fun isFreePrice(value: String): Boolean =
    value.trim().replace(',', '.').toBigDecimalOrNull()?.compareTo(BigDecimal.ZERO) == 0

internal fun formatPrice(value: String): String {
    val dec = value.trim().replace(',', '.').toBigDecimalOrNull() ?: return "$value ₽"
    if (dec.compareTo(BigDecimal.ZERO) == 0) return "Бесплатно"
    val symbols = DecimalFormatSymbols(RU_LOCALE).apply {
        groupingSeparator = ' '
        decimalSeparator = ','
    }
    val stripped = dec.stripTrailingZeros()
    val pattern = if (stripped.scale() > 0) "#,##0.00" else "#,##0"
    val formatted = DecimalFormat(pattern, symbols).format(stripped)
    return "$formatted ₽"
}

internal fun statusLabel(status: String): String = when (status) {
    "active" -> "Активно"
    "closed" -> "Закрыто"
    "archived" -> "В архиве"
    "hidden" -> "Скрыто"
    else -> status
}

internal fun pluralizeAds(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> "объявлений"
        mod10 == 1 -> "объявление"
        mod10 in 2..4 -> "объявления"
        else -> "объявлений"
    }
    return "$count $word"
}

internal fun pluralizeUnread(count: Int): String {
    val mod100 = count % 100
    val mod10 = count % 10
    val word = when {
        mod100 in 11..14 -> "непрочитанных"
        mod10 == 1 -> "непрочитанное"
        else -> "непрочитанных"
    }
    return "$count $word"
}

internal fun shortRelativeDate(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    return runCatching {
        val instant = Instant.parse(iso)
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val diff = Duration.between(instant, now)
        val date = instant.atZone(zone).toLocalDate()
        val today = LocalDate.now(zone)
        when {
            diff.toMinutes() < 60 -> "${diff.toMinutes().coerceAtLeast(1)}м"
            diff.toHours() < 24 && date == today -> "${diff.toHours()}ч"
            date == today.minusDays(1) -> "вчера"
            diff.toDays() < 7 -> "${diff.toDays()}д"
            else -> "${date.dayOfMonth} ${SHORT_MONTHS[date.monthValue - 1]}"
        }
    }.getOrDefault("")
}

internal fun publishedDateLabel(iso: String?, status: String): String {
    val formatted = runCatching {
        val instant = Instant.parse(iso ?: return@runCatching "")
        val zone = ZoneId.systemDefault()
        val date = instant.atZone(zone).toLocalDate()
        val today = LocalDate.now(zone)
        when (date) {
            today -> "сегодня"
            today.minusDays(1) -> "вчера"
            else -> "${date.dayOfMonth} ${SHORT_MONTHS[date.monthValue - 1]}"
        }
    }.getOrDefault("")
    return when (status) {
        "closed" -> if (formatted.isNotEmpty()) "Закрыто · $formatted" else "Закрыто"
        "archived" -> if (formatted.isNotEmpty()) "В архиве · $formatted" else "В архиве"
        "hidden" -> "Скрыто модератором"
        else -> if (formatted.isNotEmpty()) "Опубликовано $formatted" else "Опубликовано"
    }
}

internal fun memberSinceLabel(iso: String?): String {
    if (iso.isNullOrBlank()) return "Студент Московского Политеха"
    return runCatching {
        val date = Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate()
        "На площадке с ${GENITIVE_MONTHS[date.monthValue - 1]} ${date.year}"
    }.getOrDefault("Студент Московского Политеха")
}

internal fun chatRowTime(iso: String?): String {
    if (iso.isNullOrBlank()) return ""
    return runCatching {
        val zoned = Instant.parse(iso).atZone(ZoneId.systemDefault())
        val today = LocalDate.now(ZoneId.systemDefault())
        val date = zoned.toLocalDate()
        when {
            date == today -> zoned.format(DateTimeFormatter.ofPattern("HH:mm"))
            date == today.minusDays(1) -> "вчера"
            else -> "${date.dayOfMonth} ${SHORT_MONTHS[date.monthValue - 1]}"
        }
    }.getOrDefault("")
}

internal fun bubbleTime(iso: String): String = runCatching {
    Instant.parse(iso).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
}.getOrDefault("")

internal fun messageDayKey(iso: String): LocalDate? = runCatching {
    Instant.parse(iso).atZone(ZoneId.systemDefault()).toLocalDate()
}.getOrNull()

internal fun daySeparatorLabel(date: LocalDate): String {
    val today = LocalDate.now(ZoneId.systemDefault())
    return when (date) {
        today -> "Сегодня"
        today.minusDays(1) -> "Вчера"
        else -> "${date.dayOfMonth} ${GENITIVE_MONTHS[date.monthValue - 1]}"
    }
}

internal fun View.clipRounded(radiusDp: Float) {
    clipToOutline = true
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, view.context.dpF(radiusDp))
        }
    }
}

internal fun Context.photoPlaceholder(
    categoryName: String = "",
    categoryId: Int = 0,
    iconSizeDp: Int = 24,
): FrameLayout = FrameLayout(this).apply {
    val (c1, c2) = if (categoryName.isNotEmpty()) {
        PolytechColors.categoryPlaceholderColors(categoryName, categoryId)
    } else {
        PolytechColors.BG_SURFACE_ALT to PolytechColors.BG_SURFACE_ALT
    }
    background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(c1, c2))
    addView(ImageView(context).apply {
        setImageResource(R.drawable.ic_camera)
        ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_MUTED))
    }, FrameLayout.LayoutParams(dp(iconSizeDp), dp(iconSizeDp), Gravity.CENTER))
}

internal fun Context.roundedPhotoThumb(
    imageUrl: String?,
    sizeDp: Int,
    radiusDp: Float = PolytechRadius.SM.toFloat(),
    iconSizeDp: Int = 20,
): FrameLayout = FrameLayout(this).apply {
    clipRounded(radiusDp)
    addView(photoPlaceholder(iconSizeDp = iconSizeDp), FrameLayout.LayoutParams(-1, -1))
    if (!imageUrl.isNullOrBlank()) {
        addView(ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            load(imageUrl) { crossfade(true) }
        }, FrameLayout.LayoutParams(-1, -1))
    }
    layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
}

/**
 * Доменный компонент AdCard/Grid (2-колоночная сетка ленты).
 */
internal fun Context.adGridCard(
    offer: Offer,
    category: Option?,
    location: Option?,
    onClick: () -> Unit,
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = clickableRoundedDrawable(
        PolytechColors.BG_SURFACE,
        PolytechColors.BG_SURFACE_ALT,
        PolytechRadius.LG.toFloat(),
        PolytechColors.BORDER_SUBTLE,
    )
    clipRounded(PolytechRadius.LG.toFloat())
    setOnClickListener { onClick() }

    val photoContainer = FrameLayout(context)
    val catName = category?.name.orEmpty()
    val catId = category?.id ?: (offer.categoryId ?: 0)
    photoContainer.addView(photoPlaceholder(catName, catId, iconSizeDp = 24), FrameLayout.LayoutParams(-1, -1))

    if (!offer.mainImageUrl.isNullOrBlank()) {
        photoContainer.addView(ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = offer.title
            load(offer.mainImageUrl) { crossfade(true) }
        }, FrameLayout.LayoutParams(-1, -1))
    }

    if (catName.isNotBlank()) {
        val catColor = PolytechColors.categoryColor(catName, catId)
        val catBadge = TextView(context).apply {
            text = catName
            applyStyle(PolytechType.CAPTION_MICRO, catColor)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(context.dp(8), context.dp(3), context.dp(8), context.dp(3))
            background = context.roundedDrawable(PolytechColors.PHOTO_BADGE_OVERLAY, PolytechRadius.FULL.toFloat())
        }
        photoContainer.addView(catBadge, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            marginStart = context.dp(8)
            topMargin = context.dp(8)
            marginEnd = context.dp(8)
        })
    }
    addView(photoContainer, LinearLayout.LayoutParams(-1, dp(116)))

    val body = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(10), dp(10), dp(10), dp(10))
    }

    if (isFreePrice(offer.price)) {
        body.addView(freeBadge(), LinearLayout.LayoutParams(-2, -2).apply { bottomMargin = dp(6) })
    } else {
        body.addView(TextView(context).apply {
            text = formatPrice(offer.price)
            applyStyle(PolytechType.HEADING_PRICE_CARD, PolytechColors.TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })
    }

    body.addView(TextView(context).apply {
        text = offer.title
        applyStyle(PolytechType.BODY_COMPACT, PolytechColors.TEXT_PRIMARY)
        maxLines = 2
        minLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })

    val meta = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    val dotColor = PolytechColors.locationDotColor(location?.locationType)
    meta.addView(View(context).apply {
        background = circleDrawable(dotColor)
    }, LinearLayout.LayoutParams(dp(5), dp(5)).apply { marginEnd = dp(5) })

    val locShort = location?.name?.replace("Большая Семёновская", "Б. Семёновская")
        ?.replace("Павла Корчагина", "П. Корчагина")
        ?: "Политех"
    val time = shortRelativeDate(offer.createdAt)
    val metaText = if (time.isNotEmpty()) "$locShort · $time" else locShort
    meta.addView(TextView(context).apply {
        text = metaText
        applyStyle(PolytechType.CAPTION_MICRO, PolytechColors.TEXT_SECONDARY)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }, LinearLayout.LayoutParams(0, -2, 1f))
    body.addView(meta, LinearLayout.LayoutParams(-1, -2))

    addView(body, LinearLayout.LayoutParams(-1, -2))
}

/**
 * Доменный компонент AdCard/MyAd (Профиль).
 */
internal fun Context.myAdCard(
    offer: Offer,
    onOpen: () -> Unit,
    onMoreClick: () -> Unit,
): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(12), dp(12), dp(6), dp(12))
    background = clickableRoundedDrawable(
        PolytechColors.BG_SURFACE,
        PolytechColors.BG_SURFACE_ALT,
        PolytechRadius.LG.toFloat(),
        PolytechColors.BORDER_SUBTLE,
    )
    setOnClickListener { onOpen() }

    addView(roundedPhotoThumb(offer.mainImageUrl, 56, PolytechRadius.SM.toFloat(), 20))

    val middle = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    val topRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    topRow.addView(TextView(context).apply {
        text = formatPrice(offer.price)
        applyStyle(
            PolytechType.HEADING_PRICE_CARD,
            if (isFreePrice(offer.price)) PolytechColors.TEXT_SUCCESS else PolytechColors.TEXT_PRIMARY,
        )
        maxLines = 1
    }, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })
    topRow.addView(statusBadge(offer.status), LinearLayout.LayoutParams(-2, -2))
    middle.addView(topRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) })

    middle.addView(TextView(context).apply {
        text = offer.title
        applyStyle(PolytechType.BODY_COMPACT, PolytechColors.TEXT_PRIMARY)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(3) })

    middle.addView(TextView(context).apply {
        text = publishedDateLabel(offer.createdAt, offer.status)
        applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }, LinearLayout.LayoutParams(-1, -2))

    addView(middle, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) })

    addView(ImageView(context).apply {
        setImageResource(R.drawable.ic_more)
        contentDescription = "Действия"
        ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_SECONDARY))
        setPadding(dp(8), dp(8), dp(8), dp(8))
        background = clickableRoundedDrawable(0x00000000, PolytechColors.BG_ELEVATED, 18f)
        setOnClickListener { onMoreClick() }
    }, LinearLayout.LayoutParams(dp(36), dp(36)))
}

/**
 * Доменный компонент SellerCard (экран 05 · Объявление).
 */
internal fun Context.sellerCard(seller: Person, subtitle: String = "Студент Московского Политеха"): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = roundedDrawable(PolytechColors.BG_SURFACE, PolytechRadius.LG.toFloat(), PolytechColors.BORDER_SUBTLE)

        addView(avatarView(seller.initials, 42, gradient = true))

        val info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        info.addView(TextView(context).apply {
            text = seller.fullName
            applyStyle(PolytechType.BODY_MEDIUM, PolytechColors.TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        info.addView(TextView(context).apply {
            text = subtitle
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
        addView(info, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) })

        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_chevron_right)
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_SECONDARY))
        }, LinearLayout.LayoutParams(dp(18), dp(18)))
    }

/**
 * Доменный компонент ChatRow (экран 07 · Чаты).
 */
internal fun Context.chatRowCard(chat: ChatListItem, onClick: () -> Unit): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = clickableRoundedDrawable(
            PolytechColors.BG_SURFACE,
            PolytechColors.BG_SURFACE_ALT,
            PolytechRadius.LG.toFloat(),
            PolytechColors.BORDER_SUBTLE,
        )
        setOnClickListener { onClick() }

        addView(roundedPhotoThumb(null, 50, PolytechRadius.SM.toFloat(), 20))

        val middle = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        middle.addView(TextView(context).apply {
            text = chat.interlocutor.fullName
            applyStyle(PolytechType.BODY_MEDIUM, PolytechColors.TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        middle.addView(TextView(context).apply {
            text = chat.adTitle
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_ACCENT)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(1) })
        middle.addView(TextView(context).apply {
            text = chat.lastMessage?.text?.take(120) ?: "Сообщений пока нет"
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
        addView(middle, LinearLayout.LayoutParams(0, -2, 1f).apply {
            marginStart = dp(12)
            marginEnd = dp(8)
        })

        val right = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        right.addView(TextView(context).apply {
            text = chatRowTime(chat.lastMessage?.createdAt)
            applyStyle(PolytechType.CAPTION_MICRO, PolytechColors.TEXT_SECONDARY)
            maxLines = 1
        })
        if (chat.unreadCount > 0) {
            right.addView(unreadBadge(chat.unreadCount), LinearLayout.LayoutParams(-2, dp(20)).apply {
                topMargin = dp(6)
            })
        }
        addView(right, LinearLayout.LayoutParams(-2, -2))
    }

/**
 * Доменный компонент ChatPinnedAd (экран 08 · Переписка).
 */
internal fun Context.chatPinnedAdBar(ad: ChatAd, clickable: Boolean, onClick: () -> Unit): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(PolytechColors.BG_SURFACE)

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(10), dp(14), dp(10))
            if (clickable) {
                background = clickableRoundedDrawable(PolytechColors.BG_SURFACE, PolytechColors.BG_SURFACE_ALT, 0f)
                setOnClickListener { onClick() }
            }
        }
        row.addView(roundedPhotoThumb(null, 40, PolytechRadius.XS.toFloat(), 16))

        val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(context).apply {
            text = ad.title
            applyStyle(PolytechType.BODY_COMPACT, PolytechColors.TEXT_PRIMARY)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        })
        val priceStatus = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        priceStatus.addView(TextView(context).apply {
            text = formatPrice(ad.price)
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_PRIMARY)
        })
        val statusColor = when (ad.status) {
            "active" -> PolytechColors.TEXT_SUCCESS
            "archived" -> PolytechColors.TEXT_VIOLET
            "hidden" -> PolytechColors.TEXT_WARNING
            else -> PolytechColors.TEXT_SECONDARY
        }
        priceStatus.addView(TextView(context).apply {
            text = "  · ${statusLabel(ad.status).lowercase()}"
            applyStyle(PolytechType.CAPTION_MICRO, statusColor)
        })
        texts.addView(priceStatus, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(12) })

        if (clickable) {
            row.addView(ImageView(context).apply {
                setImageResource(R.drawable.ic_chevron_right)
                ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_SECONDARY))
            }, LinearLayout.LayoutParams(dp(18), dp(18)))
        }
        addView(row, LinearLayout.LayoutParams(-1, -2))
        addView(dividerView())
    }
