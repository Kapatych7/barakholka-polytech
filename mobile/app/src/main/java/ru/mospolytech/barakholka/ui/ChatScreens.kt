package ru.mospolytech.barakholka.ui

import android.app.Application
import android.content.Context
import android.content.res.ColorStateList
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.viewModels
import androidx.lifecycle.viewModelScope
import com.google.android.material.R as MaterialR
import com.google.android.material.color.MaterialColors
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

private const val POLL_MS = 5_000L

class ChatsViewModel(application: Application) : MarketplaceModel(application) {
    val page = PagedList<ChatListItem>(viewModelScope, ChatListItem::id)

    fun load(reset: Boolean = true) = page.load(reset) { offset -> api.chats(offset) }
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
                        // Recover messages between polls when a full page arrived while the app was away.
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
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Retry when a later fetch or scroll confirms the messages are visible.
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

class ChatsFragment : ScreenFragment("Чаты") {
    private val model by viewModels<ChatsViewModel>()

    override fun render(content: LinearLayout) = with(content) {
        heading("Чаты")
        action("Обновить", secondary = true) { model.load() }
        val results = section()
        watch(model.page.state) { page ->
            results.listPage(page, "Чатов пока нет.", { model.load() }, { model.load(false) }) { chat ->
                card {
                    label(chat.adTitle)
                    val preview = chat.lastMessage?.text?.take(140) ?: "Сообщений пока нет"
                    label(preview)
                    chat.lastMessage?.let { label(messageTime(it.createdAt), 13f) }
                    if (chat.unreadCount > 0) label("Непрочитанных: ${chat.unreadCount}")
                    action(chat.interlocutor.fullName, secondary = true) {
                        go(R.id.thread, bundleOf("chatId" to chat.id))
                    }
                }
            }
        }
        model.load()
    }
}

class ThreadFragment : ScreenFragment("Переписка", back = true) {
    private val model by viewModels<ThreadViewModel>()
    private val chatId get() = requireArguments().getInt("chatId")
    private var footer: LinearLayout? = null

    override fun createFooter(context: Context): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(20), context.dp(5), context.dp(20), 0)
        footer = this
    }

    override fun onDestroyView() {
        footer = null
        super.onDestroyView()
    }

    override fun render(content: LinearLayout) {
        val composer = checkNotNull(footer)
        val warning = composer.notice()
        val input = composer.input("Сообщение", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, model.draft)
        val submit = composer.action("Отправить") {
            if (input.validate(if (input.value.isNotBlank()) null else "Напишите сообщение")) {
                model.send(chatId, input.value)
            }
        }
        input.edit.doAfterTextChanged { model.draft = it?.toString().orEmpty() }

        val scroll = checkNotNull(scrollFrame)
        fun atBottom(): Boolean = !scroll.canScrollVertically(1)
        fun markIfVisible() {
            if (scroll.isAttachedToWindow && viewLifecycleOwner.lifecycle.currentState
                    .isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) && atBottom()) {
                model.markVisible(chatId)
            }
        }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> markIfVisible() }
        var priorMessages = emptyList<ChatMessage>()
        var followLatest = true

        fun composerState() {
            val details = model.thread.value.details
            val blocked = details?.ad?.status == "hidden"
            val sending = model.sending.state.value
            composer.visibility = if (details != null) View.VISIBLE else View.GONE
            input.container.visibility = if (blocked) View.GONE else View.VISIBLE
            submit.visibility = if (blocked) View.GONE else View.VISIBLE
            input.edit.isEnabled = sending !is RequestState.Loading
            submit.isEnabled = sending !is RequestState.Loading
            warning.notice(if (blocked) "Чат доступен только для чтения." else sending.feedback("Отправляем…"))
        }

        watch(model.thread) { state ->
            val y = scroll.scrollY
            val beforeHeight = content.height
            val foundOlder = state.messages.firstOrNull()?.id != priorMessages.firstOrNull()?.id &&
                priorMessages.isNotEmpty() && state.messages.size > priorMessages.size
            val shouldFollow = followLatest || (atBottom() && !foundOlder)
            redraw(content, state)
            composerState()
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
            if (state is RequestState.Ready) {
                model.sending.reset()
                input.set("")
                input.validate(null)
                scroll.post { scroll.scrollTo(0, content.height) }
            }
            composerState()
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
            label(state.error ?: "Загружаем переписку…")
            if (state.error != null) action("Повторить") { model.fetch(chatId) }
            return
        }

        val ownId = model.currentUserId
        val peer = if (ownId == details.buyer.id) details.seller else details.buyer
        label(peer.fullName, 22f)
        label("${details.ad.title} · ${formatPrice(details.ad.price)}")
        if (details.ad.status == "active" || ownId == details.seller.id) {
            action("К объявлению", secondary = true) { go(R.id.ad, bundleOf("adId" to details.ad.id)) }
        }
        if (state.messages.isEmpty()) label("Сообщений пока нет.")
        if (state.error != null) label(state.error)
        if (state.messages.size < state.total) {
            action(if (state.loading) "Загрузка…" else "Загрузить более ранние", secondary = true) {
                model.fetch(chatId, older = true)
            }.isEnabled = !state.loading
        }
        state.messages.forEach { message ->
            val outgoing = ownId == message.senderId
            val bubble = card {
                label(message.text)
                val status = if (!outgoing) "" else if (message.isRead) " · Прочитано" else " · Отправлено"
                label(messageTime(message.createdAt) + status, 13f)
            }
            bubble.layoutParams = (bubble.layoutParams as LinearLayout.LayoutParams).apply {
                marginStart = if (outgoing) context.dp(36) else 0
                marginEnd = if (outgoing) 0 else context.dp(36)
                gravity = if (outgoing) Gravity.END else Gravity.START
            }
            if (outgoing) bubble.setCardBackgroundColor(ColorStateList.valueOf(
                MaterialColors.getColor(this, MaterialR.attr.colorSecondaryContainer),
            ))
        }
    }
}
