package ru.mospolytech.barakholka

import android.app.Application
import kotlinx.coroutines.flow.MutableStateFlow
import ru.mospolytech.barakholka.data.SessionStore
import ru.mospolytech.barakholka.data.createApi

class MarketplaceApplication : Application() {
    val sessions by lazy { SessionStore(this) }
    val api by lazy { createApi(BuildConfig.API_BASE_URL, sessions) }
    val unreadChatsCount = MutableStateFlow(0)
}
