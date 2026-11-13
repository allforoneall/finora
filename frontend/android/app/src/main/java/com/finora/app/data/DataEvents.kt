package com.finora.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** Bumped after any change to the user's tax data, so screens further back in the stack reload. */
@Singleton
class DataEvents @Inject constructor() {
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version

    fun changed() = _version.update { it + 1 }
}

sealed interface Remote<out T> {
    data object Loading : Remote<Nothing>
    data class Ready<T>(val value: T) : Remote<T>
    data class Failed(val message: String, val notFound: Boolean = false) : Remote<Nothing>
}

fun <T> ApiResult<T>.toRemote(): Remote<T> = when (this) {
    is ApiResult.Ok -> Remote.Ready(value)
    is ApiResult.Failed -> Remote.Failed(message, notFound)
}
