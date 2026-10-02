package com.rubengb.kalena.ui.components

import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Generic state of a detail screen: cached data is kept while a refresh fails. */
data class DetailState<T>(
    val data: T? = null,
    val loading: Boolean = true,
    val error: AppError? = null,
)

/** Collects a stale-while-revalidate flow into a [DetailState]. */
fun <T> CoroutineScope.loadInto(
    target: MutableStateFlow<DetailState<T>>,
    previous: Job?,
    source: () -> Flow<Outcome<T>>,
): Job {
    previous?.cancel()
    return launch {
        target.update { it.copy(loading = it.data == null) }
        source().collect { result ->
            when (result) {
                is Outcome.Success -> target.update { DetailState(result.value, loading = false, error = null) }
                is Outcome.Failure -> target.update { it.copy(loading = false, error = result.error) }
            }
        }
    }
}
