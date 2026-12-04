package ru.mospolytech.barakholka.ui

import android.app.Application
import android.content.Context
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import ru.mospolytech.barakholka.data.AdDetails
import ru.mospolytech.barakholka.data.SendComplaint

private val COMPLAINT_REASONS = linkedMapOf(
    "fraud" to "Мошенничество",
    "prohibited_item" to "Запрещённый товар",
    "wrong_category" to "Неверная категория",
    "spam" to "Спам или реклама",
    "other" to "Другое",
)

class ComplaintViewModel(application: Application) : MarketplaceModel(application) {
    val sending = ScreenRequest<Unit>(viewModelScope)
    val adInfo = ScreenRequest<AdDetails>(viewModelScope)
    var reason: String = COMPLAINT_REASONS.keys.first()

    fun loadAd(id: Int) = adInfo.run { api.ad(id) }

    fun submit(adId: Int, reason: String, comment: String) = sending.run {
        api.complaint(adId, SendComplaint(reason, comment.trim().ifBlank { null }))
        Unit
    }
}

/**
 * Экран 10 · Пожаловаться
 */
class ComplaintFragment : ScreenFragment("Пожаловаться", back = true, closeIcon = true) {
    private val model by viewModels<ComplaintViewModel>()
    private var submitBtn: PolytechButton? = null

    override fun createFooter(context: Context): View {
        val footer = context.pinnedFooterContainer()
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(16), context.dp(12), context.dp(16), context.dp(12))
        }
        submitBtn = inner.polytechButton("Отправить жалобу", PolytechButtonStyle.DESTRUCTIVE_SOLID, gap = 0) {}
        footer.addView(inner)
        return footer
    }

    override fun onDestroyView() {
        submitBtn = null
        super.onDestroyView()
    }

    override fun render(content: LinearLayout) = with(content) {
        // Мини-карточка объявления
        val miniHost = section(gap = 18)

        fun renderMiniCard(title: String, price: String, sellerName: String, imageUrl: String?) {
            miniHost.removeAllViews()
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(context.dp(12), context.dp(10), context.dp(12), context.dp(10))
                background = context.roundedDrawable(PolytechColors.BG_SURFACE, PolytechRadius.MD.toFloat(), PolytechColors.BORDER_SUBTLE)
            }
            row.addView(context.roundedPhotoThumb(imageUrl, 40, PolytechRadius.SM.toFloat(), 16))
            val info = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            info.addView(TextView(context).apply {
                text = title
                applyStyle(PolytechType.BODY_COMPACT, PolytechColors.TEXT_PRIMARY)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            info.addView(TextView(context).apply {
                text = "${formatPrice(price)} · $sellerName"
                applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(2) })
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = context.dp(12) })
            miniHost.addView(row, LinearLayout.LayoutParams(-1, -2))
        }

        val argTitle = arguments?.getString("adTitle")
        val argPrice = arguments?.getString("adPrice")
        val argSeller = arguments?.getString("sellerName")
        val argImage = arguments?.getString("adImageUrl")
        if (argTitle != null && argPrice != null && argSeller != null) {
            renderMiniCard(argTitle, argPrice, argSeller, argImage)
        } else if (adId > 0) {
            watch(model.adInfo.state) { state ->
                if (state is RequestState.Ready) {
                    val ad = state.data
                    val img = ad.images.sortedByDescending { it.isMain }.firstOrNull()?.imageUrl
                    renderMiniCard(ad.title, ad.price, ad.seller.fullName, img)
                }
            }
            model.loadAd(adId)
        }

        // Причины жалобы (радио-кнопки)
        sectionTitle("Что не так с объявлением?", gap = 8)
        val reasonsGroup = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        fun renderReasons() {
            reasonsGroup.removeAllViews()
            COMPLAINT_REASONS.forEach { (key, title) ->
                reasonsGroup.addView(
                    context.polytechRadioRow(title, key == model.reason) {
                        model.reason = key
                        renderReasons()
                    },
                    LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(2) },
                )
            }
        }
        renderReasons()
        item(reasonsGroup, 16)

        val comment = polytechInput(
            label = "Комментарий",
            placeholder = "Опишите проблему (необязательно)",
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,
            multiline = true,
            gap = 12,
        )

        val note = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        note.addView(View(context).apply {
            background = context.circleDrawable(PolytechColors.TEXT_WARNING)
        }, LinearLayout.LayoutParams(context.dp(6), context.dp(6)).apply { marginEnd = context.dp(8) })
        note.addView(TextView(context).apply {
            text = "Модератор проверит объявление и примет меры"
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_SECONDARY)
        })
        item(note, 12)

        submitBtn?.setOnClickListener {
            model.submit(adId, model.reason, comment.value)
        }

        watch(model.sending.state) { state ->
            val loading = state is RequestState.Loading
            submitBtn?.isEnabled = !loading
            submitBtn?.text = if (loading) "Отправляем…" else "Отправить жалобу"
            when (state) {
                is RequestState.Ready -> {
                    model.sending.reset()
                    Toast.makeText(requireContext(), "Жалоба отправлена", Toast.LENGTH_SHORT).show()
                    findNavController().popBackStack()
                }
                is RequestState.Failed -> {
                    showError(state.message)
                    model.sending.reset()
                }
                else -> Unit
            }
        }
    }
}
