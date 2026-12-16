package com.rubengb.kalena.ui.components

import com.rubengb.kalena.core.AppError
import com.rubengb.kalena.core.Outcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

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

/**
 * Pull down to read the page again from Jellyfin (Jorge's note of 19-oct, point 1: a change made
 * in Jellyfin could be fetched by hand). The spinner goes when [refreshedWith] (the page's data)
 * comes back, or after a few seconds at most.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@androidx.compose.runtime.Composable
fun PullToRefresh(onRefresh: () -> Unit, refreshedWith: Any?, content: @androidx.compose.runtime.Composable () -> Unit) {
    var refreshing by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(refreshedWith) { refreshing = false }
    androidx.compose.runtime.LaunchedEffect(refreshing) {
        if (refreshing) {
            kotlinx.coroutines.delay(8_000)
            refreshing = false
        }
    }
    val pull = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        state = pull,
        indicator = { RefreshIndicator(pull, refreshing) },
        onRefresh = {
            refreshing = true
            onRefresh()
        },
        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
    ) { content() }
}
