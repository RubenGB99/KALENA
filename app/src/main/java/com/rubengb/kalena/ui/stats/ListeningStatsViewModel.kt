package com.rubengb.kalena.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rubengb.kalena.data.recap.ListeningHistory
import com.rubengb.kalena.data.recap.ListeningLog
import com.rubengb.kalena.data.recap.ListeningStats
import com.rubengb.kalena.data.recap.StatsPeriod
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/**
 * One page of «Estadísticas de escucha» (3.1.0), for both styles: the summary of a period (the
 * current one, whose week / month / year can be chosen, or an earlier one opened from its list)
 * or one of its lists. Everything comes from [ListeningHistory], read once for all the pages.
 */
class ListeningStatsViewModel(
    private val history: ListeningHistory,
    /** The period opened (an earlier one), or null: the current one of [initialKind]. */
    fixed: StatsPeriod?,
    initialKind: StatsPeriod.Kind = fixed?.kind ?: StatsPeriod.Kind.WEEK,
    private val today: LocalDate = LocalDate.now(),
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val work: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    data class UiState(
        val period: StatsPeriod,
        val today: LocalDate,
        /** Week, month and year can be chosen (the current period's page). */
        val choosable: Boolean,
        /** Nothing read yet. */
        val loading: Boolean = true,
        /** The other devices' listens are still being read (this one's are in). */
        val syncing: Boolean = false,
        val stats: ListeningStats? = null,
        /** The periods before with listening («Semanas anteriores»…), only on the current one's page. */
        val earlier: List<ListeningStats.Summary> = emptyList(),
    ) {
        /** The figures of [period] (null while those of the period chosen before are still shown). */
        val shown: ListeningStats? get() = stats?.takeIf { it.period == period }
    }

    private val period = MutableStateFlow(fixed ?: StatsPeriod.current(initialKind, today))
    private val _state = MutableStateFlow(UiState(period.value, today, choosable = fixed == null))
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(history.snapshot.filterNotNull(), period) { s, p -> s to p }.collect { (s, p) ->
                val computed = withContext(work) { work(s.plays, p) }
                _state.value = _state.value.copy(
                    period = p, loading = false, syncing = !s.complete,
                    stats = computed.first, earlier = computed.second,
                )
            }
        }
        viewModelScope.launch { history.refresh() }
    }

    private fun work(plays: List<ListeningLog.Play>, p: StatsPeriod): Pair<ListeningStats, List<ListeningStats.Summary>> =
        ListeningStats.compute(p, plays, zone) to
            (if (_state.value.choosable) ListeningStats.earlier(p.kind, plays, today, zone, max = EARLIER[p.kind] ?: 12) else emptyList())

    /** Semana, mes o año (the current one of each). */
    fun select(kind: StatsPeriod.Kind) {
        if (!_state.value.choosable || kind == period.value.kind) return
        val p = StatsPeriod.current(kind, today)
        // The tabs change at once; the figures follow as soon as they are worked out.
        _state.value = _state.value.copy(period = p)
        period.value = p
    }

    companion object {
        /** How many earlier periods the list shows: about a quarter of weeks, a year of months, every year. */
        val EARLIER = mapOf(StatsPeriod.Kind.WEEK to 12, StatsPeriod.Kind.MONTH to 12, StatsPeriod.Kind.YEAR to 20)
    }
}
