package ru.mospolytech.barakholka.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.google.android.material.R as MaterialR
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

abstract class ScreenFragment(private val title: String, private val back: Boolean = false) : Fragment() {
    protected val adId: Int get() = arguments?.getInt("adId") ?: 0
    private var page: LinearLayout? = null
    protected var scrollFrame: ScrollView? = null
        private set

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val context = requireContext()
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        if (showBack()) {
            val toolbar = MaterialToolbar(context).apply {
                setTitle(this@ScreenFragment.title)
                setNavigationIcon(androidx.appcompat.R.drawable.abc_ic_ab_back_material)
                navigationContentDescription = "Назад"
                setNavigationOnClickListener { findNavController().popBackStack() }
            }
            root.addView(toolbar, LinearLayout.LayoutParams(-1, context.dp(56)))
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(20), context.dp(16), context.dp(20), context.dp(24))
        }
        val scroll = ScrollView(context).apply {
            isFillViewport = true
            addView(content, ViewGroup.LayoutParams(-1, -2))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        createFooter(context)?.let { root.addView(it, LinearLayout.LayoutParams(-1, -2)) }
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
        super.onDestroyView()
    }

    protected abstract fun render(content: LinearLayout)

    protected fun go(destination: Int, args: Bundle? = null) {
        findNavController().navigate(destination, args, NavOptions.Builder().setLaunchSingleTop(true).build())
    }

    protected open fun showBack(): Boolean = back
    protected open fun createFooter(context: Context): View? = null

    protected fun <T> watch(flow: Flow<T>, render: (T) -> Unit) {
        repeatWhenVisible { flow.collect { render(it) } }
    }

    protected fun repeatWhenVisible(action: suspend CoroutineScope.() -> Unit) {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED, action)
        }
    }

    protected fun sampleAd(destination: Int) = go(destination, bundleOf("adId" to 1))
}

fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density + 0.5f).toInt()

internal fun LinearLayout.item(view: View, gap: Int = 10) {
    addView(view, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = context.dp(gap) })
}

internal fun LinearLayout.heading(text: String): TextView = TextView(context).apply {
    this.text = text
    textSize = 30f
    setTypeface(typeface, Typeface.BOLD)
    setTextColor(MaterialColors.getColor(this@heading, MaterialR.attr.colorOnSurface))
    ViewCompat.setAccessibilityHeading(this, true)
}.also { item(it, 14) }

internal fun LinearLayout.label(text: String, size: Float = 16f): TextView = TextView(context).apply {
    this.text = text
    textSize = size
    setTextColor(MaterialColors.getColor(this@label, MaterialR.attr.colorOnSurfaceVariant))
}.also { item(it) }

internal fun LinearLayout.action(text: String, secondary: Boolean = false, click: () -> Unit): MaterialButton {
    val style = if (secondary) MaterialR.attr.materialButtonOutlinedStyle else MaterialR.attr.materialButtonStyle
    return MaterialButton(context, null, style).apply {
        this.text = text
        isAllCaps = false
        minHeight = context.dp(48)
        setOnClickListener { click() }
    }.also { item(it, 6) }
}

internal fun LinearLayout.card(build: LinearLayout.() -> Unit): MaterialCardView {
    val outer = MaterialCardView(context).apply {
        radius = context.dp(16).toFloat()
        strokeWidth = context.dp(1)
        strokeColor = MaterialColors.getColor(this@card, MaterialR.attr.colorOutlineVariant)
        setCardBackgroundColor(ColorStateList.valueOf(MaterialColors.getColor(this@card, MaterialR.attr.colorSurface)))
    }
    val contents = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(context.dp(14), context.dp(14), context.dp(14), context.dp(6))
        build()
    }
    outer.addView(contents, ViewGroup.LayoutParams(-1, -2))
    item(outer, 12)
    return outer
}
