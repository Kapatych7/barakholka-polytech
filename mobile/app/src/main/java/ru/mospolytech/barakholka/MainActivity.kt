package ru.mospolytech.barakholka

import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commitNow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import kotlinx.coroutines.launch
import ru.mospolytech.barakholka.ui.PolytechBottomNav
import ru.mospolytech.barakholka.ui.PolytechColors

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.isAppearanceLightStatusBars = false
        insetsController.isAppearanceLightNavigationBars = false

        val app = application as MarketplaceApplication
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(PolytechColors.BG_CANVAS)
            clipChildren = false
            clipToPadding = false
        }
        val contents = FragmentContainerView(this).apply { id = R.id.nav_host }

        var navController: androidx.navigation.NavController? = null
        val tabs = PolytechBottomNav(this) { tabId ->
            val nav = navController ?: return@PolytechBottomNav
            if (nav.currentDestination?.id == tabId) return@PolytechBottomNav
            if (tabId == R.id.editor) {
                nav.navigate(
                    R.id.editor,
                    null,
                    NavOptions.Builder().setLaunchSingleTop(true).build(),
                )
            } else {
                nav.navigate(
                    tabId,
                    null,
                    NavOptions.Builder().setPopUpTo(R.id.feed, false).setLaunchSingleTop(true).build(),
                )
            }
        }

        root.addView(contents, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(tabs, LinearLayout.LayoutParams(-1, -2))
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.setPadding(safe.left, safe.top, safe.right, maxOf(safe.bottom, keyboard.bottom))
            WindowInsetsCompat.CONSUMED
        }
        setContentView(root)

        val host = (supportFragmentManager.findFragmentById(R.id.nav_host) as? NavHostFragment)
            ?: NavHostFragment.create(R.navigation.marketplace).also { fragment ->
                supportFragmentManager.commitNow {
                    replace(R.id.nav_host, fragment)
                    setPrimaryNavigationFragment(fragment)
                }
            }
        val controller = host.navController
        navController = controller

        val topLevelTabs = setOf(R.id.feed, R.id.chats, R.id.profile)
        controller.addOnDestinationChangedListener { _, destination, _ ->
            val showTab = destination.id in topLevelTabs
            tabs.visibility = if (showTab) View.VISIBLE else View.GONE
            if (showTab) {
                tabs.setSelectedTab(destination.id)
                refreshUnreadBadge(app)
            }
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    app.sessions.session.collect { session ->
                        val current = controller.currentDestination ?: return@collect
                        val inAuth = current.hierarchy.any { it.id == R.id.auth }
                        when {
                            session != null && inAuth -> {
                                refreshUnreadBadge(app)
                                controller.navigate(
                                    R.id.feed, null, NavOptions.Builder().setPopUpTo(R.id.auth, true).build(),
                                )
                            }
                            session == null && !inAuth -> {
                                app.unreadChatsCount.value = 0
                                controller.navigate(
                                    R.id.auth, null, NavOptions.Builder().setPopUpTo(R.id.marketplace, false).build(),
                                )
                            }
                        }
                    }
                }
                launch {
                    app.unreadChatsCount.collect { count ->
                        tabs.setUnreadCount(count)
                    }
                }
            }
        }
    }

    private fun refreshUnreadBadge(app: MarketplaceApplication) {
        if (app.sessions.session.value == null) return
        lifecycleScope.launch {
            runCatching {
                val page = app.api.chats(0)
                app.unreadChatsCount.value = page.items.sumOf { it.unreadCount }
            }
        }
    }
}
