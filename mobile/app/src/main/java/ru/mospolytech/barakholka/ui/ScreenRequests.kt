package ru.mospolytech.barakholka.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import ru.mospolytech.barakholka.MarketplaceApplication
import ru.mospolytech.barakholka.data.displayMessage

sealed interface RequestState<out T> {
    data object Idle : RequestState<Nothing>
    data object Loading : RequestState<Nothing>
    data class Failed(val message: String) : RequestState<Nothing>
    data class Ready<T>(val data: T) : RequestState<T>
}

class ScreenRequest<T>(private val scope: CoroutineScope) {
    private val mutable = MutableStateFlow<RequestState<T>>(RequestState.Idle)
    val state = mutable.asStateFlow()
    private var job: Job? = null

    fun run(work: suspend () -> T) {
        if (job?.isActive == true) return
        mutable.value = RequestState.Loading
        job = scope.launch {
            try {
                mutable.value = RequestState.Ready(work())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                mutable.value = RequestState.Failed(e.displayMessage())
            }
        }
    }

    fun reset() {
        mutable.value = RequestState.Idle
    }
}

open class MarketplaceModel(application: Application) : AndroidViewModel(application) {
    protected val marketplace = application as MarketplaceApplication
    protected val api get() = marketplace.api
    val currentUserId: Int get() = marketplace.sessions.session.value?.userId ?: 0
}

internal fun RequestState<*>.feedback(loading: String = "Загрузка…"): String? = when (this) {
    RequestState.Loading -> loading
    is RequestState.Failed -> message
    else -> null
}
