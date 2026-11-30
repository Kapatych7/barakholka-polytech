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
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = true

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val contents = FragmentContainerView(this).apply { id = R.id.nav_host }
        val tabs = BottomNavigationView(this).apply {
            menu.add(0, R.id.feed, 0, "Лента").setIcon(R.drawable.ic_feed)
            menu.add(0, R.id.editor, 1, "Создать").setIcon(R.drawable.ic_add)
            menu.add(0, R.id.chats, 2, "Чаты").setIcon(R.drawable.ic_chat)
            menu.add(0, R.id.profile, 3, "Профиль").setIcon(R.drawable.ic_profile)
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
        controller.addOnDestinationChangedListener { _, destination, args ->
            val item = tabs.menu.findItem(destination.id)
            val showTab = item != null && (destination.id != R.id.editor || args?.getInt("adId", 0) == 0)
            tabs.visibility = if (showTab) View.VISIBLE else View.GONE
            if (showTab) item?.isChecked = true
        }
        val sessions = (application as MarketplaceApplication).sessions
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                sessions.session.collect { session ->
                    val current = controller.currentDestination ?: return@collect
                    val inAuth = current.hierarchy.any { it.id == R.id.auth }
                    when {
                        session != null && inAuth -> controller.navigate(
                            R.id.feed, null, NavOptions.Builder().setPopUpTo(R.id.auth, true).build(),
                        )
                        session == null && !inAuth -> controller.navigate(
                            R.id.auth, null, NavOptions.Builder().setPopUpTo(R.id.marketplace, false).build(),
                        )
                    }
                }
            }
        }
        tabs.setOnItemSelectedListener { item ->
            if (controller.currentDestination?.id != item.itemId) {
                controller.navigate(
                    item.itemId, null,
                    NavOptions.Builder().setPopUpTo(R.id.feed, false).setLaunchSingleTop(true).build(),
                )
            }
            true
        }
    }
}
