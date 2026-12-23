package com.theglobe.core.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive

/**
 * Lightweight pure-Kotlin MVI store / base controller.
 * ViewModels delegate to or inherit from this for strict unidirectional data flow.
 */
abstract class MviStore<State, Intent, Effect>(
    initialState: State,
    protected val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) {
    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _effects = MutableSharedFlow<Effect>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val effects: SharedFlow<Effect> = _effects.asSharedFlow()

    protected fun updateState(reducer: (State) -> State) {
        _state.update(reducer)
    }

    protected fun emitEffect(effect: Effect) {
        _effects.tryEmit(effect)
    }

    abstract fun onIntent(intent: Intent)

    open fun clear() {
        scope.cancel()
    }
}

/**
 * Lifecycle-friendly adaptive polling ticker.
 * Collect strictly inside `repeatOnLifecycle(STARTED)` so polling stops automatically in the background.
 */
object AdaptivePoller {
    fun ticker(
        activeIntervalMs: Long = 2_500L,
        idleIntervalMs: Long = 10_000L,
        isActiveWorkload: () -> Boolean = { true },
    ): Flow<Long> = flow {
        var tick = 0L
        while (currentCoroutineContext().isActive) {
            emit(tick++)
            val wait = if (isActiveWorkload()) activeIntervalMs else idleIntervalMs
            delay(wait.coerceAtLeast(1_000L))
        }
    }
}
