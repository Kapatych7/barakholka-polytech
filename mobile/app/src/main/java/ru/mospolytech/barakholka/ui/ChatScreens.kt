package ru.mospolytech.barakholka.ui

import android.app.Application
import android.content.Context
import android.content.res.ColorStateList
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ru.mospolytech.barakholka.R
import ru.mospolytech.barakholka.data.ChatDetails
import ru.mospolytech.barakholka.data.ChatListItem
import ru.mospolytech.barakholka.data.ChatMessage
import ru.mospolytech.barakholka.data.MarkRead
import ru.mospolytech.barakholka.data.SendMessage
import ru.mospolytech.barakholka.data.displayMessage
import java.time.LocalDate

private const val POLL_MS = 5_000L

class ChatsViewModel(application: Application) : MarketplaceModel(application) {
    val page = PagedList<ChatListItem>(viewModelScope, ChatListItem::id)

    fun load(reset: Boolean = true) = page.load(reset) { offset ->
        val res = api.chats(offset)
        if (offset == 0) {
            marketplace.unreadChatsCount.value = res.items.sumOf { it.unreadCount }
        }
        res
    }
}

data class ThreadState(
    val details: ChatDetails? = null,
    val messages: List<ChatMessage> = emptyList(),
    val total: Int = 0,
    val loading: Boolean = false,
    val error: String? = null,
)

private val chronological = compareBy<ChatMessage> { it.createdAt }.thenBy { it.id }

class ThreadViewModel(application: Application) : MarketplaceModel(application) {
    private val history = MutableStateFlow(ThreadState())
    val thread = history.asStateFlow()
    val sending = ScreenRequest<ChatMessage>(viewModelScope)
    var draft = ""
    private var fetching: Job? = null
    private var reading: Job? = null

    fun fetch(id: Int, older: Boolean = false, background: Boolean = false) {
        if (fetching?.isActive == true) return
        val old = history.value
        if (older && old.messages.size >= old.total) return
        if (!background) history.value = old.copy(loading = true, error = null)
        fetching = viewModelScope.launch {
            try {
                val (details, results) = coroutineScope {
                    val info = async { if (older) old.details else api.chat(id) }
                    val start = if (older) old.messages.size else 0
                    val page = api.messages(id, start)
                    val messages = page.items.toMutableList()
                    if (!older && old.messages.isNotEmpty()) {
                        val known = old.messages.mapTo(mutableSetOf(), ChatMessage::id)
                        while (messages.size < page.pagination.total && messages.none { it.id in known }) {
                            val next = api.messages(id, messages.size).items
                            if (next.isEmpty()) break
                            messages.addAll(next)
                        }
                    }
                    info.await() to (messages to page.pagination.total)
                }
                val current = history.value
                history.value = current.copy(
                    details = details ?: current.details,
                    messages = merge(current.messages, results.first),
                    total = results.second,
                    loading = false,
                    error = null,
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                if (!background || history.value.details == null) {
                    history.value = history.value.copy(error = e.displayMessage(), loading = false)
                }
            }
        }
    }

    fun send(id: Int, text: String) = sending.run {
        val message = api.send(id, SendMessage(text.trim()))
        val current = history.value
        history.value = current.copy(messages = merge(current.messages, listOf(message)), total = current.total + 1)
        message
    }

    fun markVisible(id: Int) {
        if (reading?.isActive == true) return
        val boundary = history.value.messages.findLast { !it.isRead && it.senderId != currentUserId } ?: return
        reading = viewModelScope.launch {
            try {
                api.read(id, MarkRead(boundary.id))
                val current = history.value
                history.value = current.copy(messages = current.messages.map {
                    if (it.senderId != currentUserId && chronological.compare(it, boundary) <= 0) {
                        it.copy(isRead = true)
                    } else it
                })
                runCatching {
                    marketplace.unreadChatsCount.value = api.chats(0).items.sumOf { it.unreadCount }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Retry on next poll or scroll
            }
        }
    }

    private fun merge(current: List<ChatMessage>, fetched: List<ChatMessage>): List<ChatMessage> {
        val byId = current.associateBy(ChatMessage::id).toMutableMap()
        for (message in fetched) {
            val read = byId[message.id]?.isRead == true || message.isRead
            byId[message.id] = message.copy(isRead = read)
        }
        return byId.values.sortedWith(chronological)
    }
}

/**
 * Экран 07 · Чаты
 */
class ChatsFragment : ScreenFragment("Чаты") {
    private val model by viewModels<ChatsViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = "Чаты"
            applyStyle(PolytechType.HEADING_H1, PolytechColors.TEXT_PRIMARY)
        }, LinearLayout.LayoutParams(0, -2, 1f))

        val unreadLabel = TextView(context).apply {
            applyStyle(PolytechType.CAPTION_REGULAR, PolytechColors.TEXT_ACCENT)
            isVisible = false
        }
        header.addView(unreadLabel)
        item(header, 14)

        val results = section(gap = 0)
        watch(model.page.state) { page ->
            val unreadTotal = page.items.sumOf { it.unreadCount }
            unreadLabel.isVisible = unreadTotal > 0
            unreadLabel.text = pluralizeUnread(unreadTotal)
            results.listPage(
                page = page,
                emptyIcon = R.drawable.ic_chat,
                emptyTitle = "Чатов пока нет",
                emptySubtitle = "Напишите продавцу из карточки объявления, чтобы договориться о встрече",
                emptyActionLabel = "Перейти в ленту",
                onEmptyAction = { go(R.id.feed) },
                reload = { model.load() },
                more = { model.load(false) },
            ) { items ->
                items.forEach { chat ->
                    addView(
                        context.chatRowCard(chat) {
                            go(R.id.thread, bundleOf("chatId" to chat.id))
                        },
                        LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(8) },
                    )
                }
            }
        }
        model.load()
    }
}

/**
 * Экран 08 · Переписка
 */
class ThreadFragment : ScreenFragment("Переписка", back = true) {
    private val model by viewModels<ThreadViewModel>()
    private val chatId get() = requireArguments().getInt("chatId")
    private var pinnedAdHost: LinearLayout? = null
    private var composerContainer: LinearLayout? = null
    private var messageEdit: EditText? = null
    private var sendBtn: FrameLayout? = null
    private var readOnlyBanner: LinearLayout? = null

    override fun createHeader(context: Context): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        pinnedAdHost = this
    }

    override fun createFooter(context: Context): View {
        val footer = context.pinnedFooterContainer().apply { isVisible = false }
        val inner = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(16), context.dp(10), context.dp(16), context.dp(10))
        }

        val banner = context.infoBannerView("Чат доступен только для чтения.", PolytechColors.TEXT_WARNING).apply {
            isVisible = false
        }
        readOnlyBanner = banner
        inner.addView(banner, LinearLayout.LayoutParams(-1, -2))

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val edit = EditText(context).apply {
            applyStyle(PolytechType.BODY_COMPACT, PolytechColors.TEXT_PRIMARY)
            hint = "Сообщение…"
            setHintTextColor(PolytechColors.TEXT_PLACEHOLDER)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            maxLines = 4
            minHeight = context.dp(44)
            setPadding(context.dp(16), context.dp(10), context.dp(16), context.dp(10))
            background = context.roundedDrawable(PolytechColors.BG_SURFACE_ALT, PolytechRadius.FULL.toFloat(), PolytechColors.BORDER_SUBTLE)
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        messageEdit = edit
        row.addView(edit, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = context.dp(10) })

        val btn = FrameLayout(context).apply {
            background = context.clickableRoundedDrawable(
                PolytechColors.BG_ACCENT,
                PolytechColors.BG_ACCENT_PRESSED,
                PolytechRadius.FULL.toFloat(),
                disabledColor = PolytechColors.BG_SURFACE_ALT,
            )
            isClickable = true
            isFocusable = true
        }
        btn.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_send)
            contentDescription = "Отправить"
            ImageViewCompat.setImageTintList(this, ColorStateList.valueOf(PolytechColors.TEXT_ON_ACCENT))
        }, FrameLayout.LayoutParams(context.dp(20), context.dp(20), Gravity.CENTER))
        sendBtn = btn
        row.addView(btn, LinearLayout.LayoutParams(context.dp(44), context.dp(44)))

        composerContainer = row
        inner.addView(row, LinearLayout.LayoutParams(-1, -2))
        footer.addView(inner)
        return footer
    }

    override fun onDestroyView() {
        pinnedAdHost = null
        composerContainer = null
        messageEdit = null
        sendBtn = null
        readOnlyBanner = null
        super.onDestroyView()
    }

    override fun render(content: LinearLayout) {
        val edit = checkNotNull(messageEdit)
        val btn = checkNotNull(sendBtn)
        edit.setText(model.draft)
        edit.doAfterTextChanged { model.draft = it?.toString().orEmpty() }

        fun sendCurrent() {
            val text = edit.text?.toString().orEmpty().trim()
            if (text.isNotEmpty()) {
                model.send(chatId, text)
            }
        }
        btn.setOnClickListener { sendCurrent() }
        edit.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCurrent()
                true
            } else false
        }

        val scroll = checkNotNull(scrollFrame)
        fun atBottom(): Boolean = !scroll.canScrollVertically(1)
        fun markIfVisible() {
            if (scroll.isAttachedToWindow && viewLifecycleOwner.lifecycle.currentState
                    .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) && atBottom()
            ) {
                model.markVisible(chatId)
            }
        }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> markIfVisible() }
        var priorMessages = emptyList<ChatMessage>()
        var followLatest = true

        fun updateComposer() {
            val details = model.thread.value.details
            val blocked = details?.ad?.status == "hidden"
            val sending = model.sending.state.value is RequestState.Loading
            footerHost?.isVisible = details != null
            composerContainer?.isVisible = !blocked
            readOnlyBanner?.isVisible = blocked
            edit.isEnabled = !sending
            btn.isEnabled = !sending
        }

        watch(model.thread) { state ->
            val y = scroll.scrollY
            val beforeHeight = content.height
            val foundOlder = state.messages.firstOrNull()?.id != priorMessages.firstOrNull()?.id &&
                priorMessages.isNotEmpty() && state.messages.size > priorMessages.size
            val shouldFollow = followLatest || (atBottom() && !foundOlder)
            redraw(content, state)
            updateComposer()
            scroll.post {
                if (shouldFollow) {
                    scroll.scrollTo(0, content.height)
                } else if (foundOlder) {
                    scroll.scrollTo(0, y + content.height - beforeHeight)
                } else {
                    scroll.scrollTo(0, y)
                }
                markIfVisible()
            }
            if (state.messages.isNotEmpty()) followLatest = false
            priorMessages = state.messages
        }
        watch(model.sending.state) { state ->
            when (state) {
                is RequestState.Ready -> {
                    model.sending.reset()
                    edit.setText("")
                    scroll.post { scroll.scrollTo(0, content.height) }
                }
                is RequestState.Failed -> {
                    showError(state.message)
                    model.sending.reset()
                }
                else -> Unit
            }
            updateComposer()
        }
        repeatWhenVisible {
            model.fetch(chatId)
            while (isActive) {
                delay(POLL_MS)
                model.fetch(chatId, background = true)
                markIfVisible()
            }
        }
    }

    private fun redraw(content: LinearLayout, state: ThreadState) = with(content) {
        removeAllViews()
        val details = state.details
        if (details == null) {
            if (state.error != null) {
                addView(
                    context.emptyStateView(
                        iconRes = R.drawable.ic_chat,
                        title = "Не удалось открыть переписку",
                        subtitle = state.error,
                        actionLabel = "Повторить",
                        onAction = { model.fetch(chatId) },
                    ),
                )
            } else {
                loadingView("Загружаем переписку…")
            }
            return
        }

        val ownId = model.currentUserId
        val peer = if (ownId == details.buyer.id) details.seller else details.buyer
        val canOpenAd = details.ad.status == "active" || ownId == details.seller.id

        topBar?.apply {
            setTitle(peer.fullName)
            setAvatar(peer.initials)
            setRightIcon(R.drawable.ic_more, "Меню") {
                val actions = buildList {
                    if (canOpenAd) {
                        add(SheetAction("Перейти к объявлению") {
                            go(R.id.ad, bundleOf("adId" to details.ad.id))
                        })
                    }
                    add(SheetAction("Обновить сообщения") { model.fetch(chatId) })
                }
                showDarkActionSheet(requireContext(), peer.fullName, actions)
            }
        }

        pinnedAdHost?.let { host ->
            host.removeAllViews()
            host.addView(
                context.chatPinnedAdBar(details.ad, canOpenAd) {
                    go(R.id.ad, bundleOf("adId" to details.ad.id))
                },
                LinearLayout.LayoutParams(-1, -2),
            )
        }

        if (state.error != null) {
            item(context.infoBannerView(state.error, PolytechColors.TEXT_DANGER), 8)
        }

        if (state.messages.size < state.total) {
            polytechButton(
                if (state.loading) "Загрузка…" else "Загрузить более ранние",
                PolytechButtonStyle.SECONDARY,
                gap = 12,
            ) {
                model.fetch(chatId, older = true)
            }.isEnabled = !state.loading
        }

        if (state.messages.isEmpty()) {
            addView(
                context.emptyStateView(
                    iconRes = R.drawable.ic_chat,
                    title = "Начните переписку",
                    subtitle = "Напишите первое сообщение по объявлению «${details.ad.title}»",
                ),
            )
            return
        }

        val maxBubblePx = minOf(
            context.dp(256),
            (context.resources.displayMetrics.widthPixels * 0.74f).toInt(),
        )
        var lastDay: LocalDate? = null

        state.messages.forEach { message ->
            val day = messageDayKey(message.createdAt)
            if (day != null && day != lastDay) {
                lastDay = day
                val sep = TextView(context).apply {
                    text = daySeparatorLabel(day)
                    applyStyle(PolytechType.CAPTION_MICRO, PolytechColors.TEXT_SECONDARY)
                    setPadding(context.dp(12), context.dp(4), context.dp(12), context.dp(4))
                    background = context.roundedDrawable(PolytechColors.BG_SURFACE, PolytechRadius.FULL.toFloat())
                }
                addView(sep, LinearLayout.LayoutParams(-2, -2).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    topMargin = context.dp(6)
                    bottomMargin = context.dp(10)
                })
            }

            val outgoing = ownId == message.senderId
            val bubble = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = context.bubbleDrawable(outgoing)
                // Спека: padding 10dp 14dp; время в правом нижнем углу с воздухом 10dp снизу / 14dp справа
                setPadding(context.dp(14), context.dp(10), context.dp(14), context.dp(10))
                minimumWidth = context.dp(72)
            }

            bubble.addView(TextView(context).apply {
                text = message.text
                applyStyle(
                    PolytechType.BODY_COMPACT,
                    if (outgoing) PolytechColors.TEXT_ON_ACCENT else PolytechColors.TEXT_PRIMARY,
                )
                maxWidth = maxBubblePx - context.dp(28)
            }, LinearLayout.LayoutParams(-2, -2))

            val timeText = bubbleTime(message.createdAt)
            bubble.addView(TextView(context).apply {
                text = timeText
                applyStyle(
                    PolytechType.CAPTION_MICRO,
                    if (outgoing) PolytechColors.OUTGOING_TIME else PolytechColors.TEXT_SECONDARY,
                )
                gravity = Gravity.END
            }, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = context.dp(6)
                gravity = Gravity.END
            })

            addView(bubble, LinearLayout.LayoutParams(-2, -2).apply {
                gravity = if (outgoing) Gravity.END else Gravity.START
                bottomMargin = context.dp(8)
                marginStart = if (outgoing) context.dp(48) else 0
                marginEnd = if (outgoing) 0 else context.dp(48)
            })
        }
    }
}
