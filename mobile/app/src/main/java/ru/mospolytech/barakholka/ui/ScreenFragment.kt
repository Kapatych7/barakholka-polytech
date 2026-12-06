package ru.mospolytech.barakholka.ui

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import ru.mospolytech.barakholka.R

abstract class ScreenFragment(
    private val title: String,
    private val back: Boolean = false,
    private val closeIcon: Boolean = false,
) : Fragment() {
    protected val adId: Int get() = arguments?.getInt("adId") ?: 0
    private var page: LinearLayout? = null
    protected var scrollFrame: ScrollView? = null
        private set
    protected var topBar: PolytechTopBar? = null
        private set
    protected var headerHost: LinearLayout? = null
        private set
    protected var footerHost: LinearLayout? = null
        private set

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val context = requireContext()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(PolytechColors.BG_CANVAS)
        }
        if (showTopBar()) {
            val bar = PolytechTopBar(context).apply {
                setTitle(screenTitle())
                if (showNavIcon()) {
                    val icon = if (useCloseIcon()) R.drawable.ic_close else R.drawable.ic_back
                    val desc = if (useCloseIcon()) "Закрыть" else "Назад"
                    setNavigation(icon, desc) { onNavigateBack() }
                }
            }
            topBar = bar
            root.addView(bar, LinearLayout.LayoutParams(-1, -2))
        }
        val pinnedHeader = createHeader(context)
        if (pinnedHeader != null) {
            headerHost = pinnedHeader as? LinearLayout
            root.addView(pinnedHeader, LinearLayout.LayoutParams(-1, -2))
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val padH = context.dp(horizontalPaddingDp())
            val padTop = context.dp(topPaddingDp())
            val padBottom = context.dp(bottomPaddingDp())
            setPadding(padH, padTop, padH, padBottom)
        }
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(content, ViewGroup.LayoutParams(-1, -2))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val pinnedFooter = createFooter(context)
        if (pinnedFooter != null) {
            footerHost = pinnedFooter as? LinearLayout
            root.addView(pinnedFooter, LinearLayout.LayoutParams(-1, -2))
        }
        scrollFrame = scroll
        page = content
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        render(checkNotNull(page))
    }

    override fun onDestroyView() {
        page = null
        scrollFrame = null
        topBar = null
        headerHost = null
        footerHost = null
        super.onDestroyView()
    }

    protected abstract fun render(content: LinearLayout)

    protected fun go(destination: Int, args: Bundle? = null) {
        findNavController().navigate(destination, args, NavOptions.Builder().setLaunchSingleTop(true).build())
    }

    protected open fun screenTitle(): String = title
    protected open fun showTopBar(): Boolean = showBack()
    protected open fun showBack(): Boolean = back
    protected open fun showNavIcon(): Boolean = showBack()
    protected open fun useCloseIcon(): Boolean = closeIcon
    protected open fun onNavigateBack() {
        findNavController().popBackStack()
    }
    protected open fun horizontalPaddingDp(): Int = 16
    protected open fun topPaddingDp(): Int = 12
    protected open fun bottomPaddingDp(): Int = 20
    protected open fun createHeader(context: Context): View? = null
    protected open fun createFooter(context: Context): View? = null

    protected fun showError(message: String?) {
        val text = message?.takeIf { it.isNotBlank() } ?: return
        view?.showStyledSnackbar(text, isError = true)
    }

    protected fun showInfo(message: String) {
        view?.showStyledSnackbar(message, isError = false)
    }

    protected fun <T> watch(flow: Flow<T>, render: (T) -> Unit) {
        repeatWhenVisible { flow.collect { render(it) } }
    }

    protected fun repeatWhenVisible(action: suspend CoroutineScope.() -> Unit) {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED, action)
        }
    }
}

internal fun LinearLayout.item(view: View, gap: Int = 10) {
    addView(view, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(gap) })
}

internal fun LinearLayout.heading(text: String, gap: Int = 14): TextView = TextView(context).apply {
    this.text = text
    applyStyle(PolytechType.HEADING_H1, PolytechColors.TEXT_PRIMARY)
    ViewCompat.setAccessibilityHeading(this, true)
}.also { item(it, gap) }

internal fun LinearLayout.sectionTitle(text: String, gap: Int = 10): TextView = TextView(context).apply {
    this.text = text
    applyStyle(PolytechType.BODY_MEDIUM, PolytechColors.TEXT_PRIMARY)
}.also { item(it, gap) }

internal fun LinearLayout.label(
    text: String,
    style: PolytechType = PolytechType.BODY_REGULAR,
    color: Int = PolytechColors.TEXT_SECONDARY,
    gap: Int = 8,
): TextView = TextView(context).apply {
    this.text = text
    applyStyle(style, color)
}.also { item(it, gap) }

internal fun LinearLayout.section(gap: Int = 10): LinearLayout = LinearLayout(context).apply {
    orientation = LinearLayout.VERTICAL
}.also { item(it, gap) }

internal fun LinearLayout.surfaceCard(
    radiusDp: Float = PolytechRadius.LG.toFloat(),
    paddingDp: Int = 14,
    gap: Int = 12,
    build: LinearLayout.() -> Unit,
): LinearLayout = LinearLayout(context).apply {
    orientation = LinearLayout.VERTICAL
    setPadding(context.dp(paddingDp), context.dp(paddingDp), context.dp(paddingDp), context.dp(paddingDp))
    background = context.roundedDrawable(PolytechColors.BG_SURFACE, radiusDp, PolytechColors.BORDER_SUBTLE)
    build()
}.also { item(it, gap) }
