package ru.moypoezd.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ru.moypoezd.app.data.Repository
import ru.moypoezd.app.data.humanError
import ru.moypoezd.app.model.Segment
import ru.moypoezd.app.model.Source
import ru.moypoezd.app.model.Station
import ru.moypoezd.app.model.Trip
import ru.moypoezd.app.model.endTime
import ru.moypoezd.app.model.startTime
import ru.moypoezd.app.util.TimeFmt
import ru.moypoezd.app.util.TrainNumber
import java.time.LocalDate

sealed interface Screen {
    data object Home : Screen
    data object Results : Screen
    data object TripView : Screen
    data class Picker(val forFrom: Boolean) : Screen
}

data class UiState(
    val screen: Screen = Screen.Home,
    val from: Station? = null,
    val to: Station? = null,
    val date: LocalDate = LocalDate.now(),
    val number: String = "",
    val homeMessage: String? = null,

    val searching: Boolean = false,
    val results: List<Segment> = emptyList(),
    val totalFound: Int = 0,
    val resultsNote: String? = null,
    val error: String? = null,

    val saved: List<Trip> = emptyList(),
    val trip: Trip? = null,
    val tripLoading: Boolean = false,
    val tripNote: String? = null,

    val pickerQuery: String = "",
    val suggestions: List<Station> = emptyList(),
    val suggestLoading: Boolean = false,
    val suggestError: String? = null,
    val recent: List<Station> = emptyList(),

    val apiKey: String = "",
    val showSettings: Boolean = false,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)
    private val _s = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _s.asStateFlow()

    private var suggestJob: Job? = null
    private var searchJob: Job? = null
    private var tripJob: Job? = null
    private var tripFromResults = false

    init {
        val st = repo.storage
        _s.update {
            it.copy(
                apiKey = st.apiKey,
                from = st.lastFrom,
                to = st.lastTo,
                recent = st.recentStations(),
            )
        }
        reloadSaved(cleanup = true)
    }

    private fun reloadSaved(cleanup: Boolean = false) {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                if (cleanup) repo.storage.cleanup()
                repo.storage.trips()
            }
            val now = System.currentTimeMillis()
            val (active, past) = list.partition { it.endTime >= now }
            _s.update {
                it.copy(saved = active.sortedBy { t -> t.startTime } + past.sortedByDescending { t -> t.startTime })
            }
        }
    }

    // ---------- Выбор станций ----------

    fun openPicker(forFrom: Boolean) {
        _s.update {
            it.copy(
                screen = Screen.Picker(forFrom), pickerQuery = "", suggestions = emptyList(),
                suggestError = null, suggestLoading = false, homeMessage = null,
            )
        }
    }

    fun onPickerQuery(q: String) {
        _s.update { it.copy(pickerQuery = q) }
        suggestJob?.cancel()
        val query = q.trim()
        if (query.length < 2) {
            _s.update { it.copy(suggestions = emptyList(), suggestLoading = false, suggestError = null) }
            return
        }
        suggestJob = viewModelScope.launch {
            delay(300)
            _s.update { it.copy(suggestLoading = true) }
            try {
                val list = repo.suggest(query)
                _s.update { it.copy(suggestions = list, suggestLoading = false, suggestError = null) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val local = _s.value.recent.filter { it.title.contains(query, ignoreCase = true) }
                _s.update {
                    it.copy(
                        suggestions = local, suggestLoading = false,
                        suggestError = "Подсказки недоступны: ${humanError(e)}. Показаны недавние станции.",
                    )
                }
            }
        }
    }

    fun pickStation(st: Station) {
        val forFrom = (_s.value.screen as? Screen.Picker)?.forFrom ?: true
        val recent = repo.storage.addRecent(st)
        if (forFrom) repo.storage.lastFrom = st else repo.storage.lastTo = st
        _s.update {
            if (forFrom) it.copy(from = st, screen = Screen.Home, recent = recent)
            else it.copy(to = st, screen = Screen.Home, recent = recent)
        }
    }

    fun swap() {
        val s = _s.value
        repo.storage.lastFrom = s.to
        repo.storage.lastTo = s.from
        _s.update { it.copy(from = s.to, to = s.from) }
    }

    fun setDate(d: LocalDate) = _s.update { it.copy(date = d) }
    fun setNumber(n: String) = _s.update { it.copy(number = n) }

    // ---------- Поиск ----------

    fun search() {
        val st = _s.value
        val from = st.from
        val to = st.to
        if (from == null || to == null) {
            _s.update { it.copy(homeMessage = "Сначала выберите, откуда и куда едете") }
            return
        }
        if (from.code == to.code) {
            _s.update { it.copy(homeMessage = "Станции отправления и прибытия совпадают") }
            return
        }
        searchJob?.cancel()
        _s.update {
            it.copy(
                screen = Screen.Results, searching = true, results = emptyList(), totalFound = 0,
                resultsNote = null, error = null, homeMessage = null,
            )
        }
        searchJob = viewModelScope.launch {
            try {
                val r = repo.search(from, to, st.date)
                val filtered = r.segments.filter { TrainNumber.matches(st.number, it.number) }
                val note = when {
                    r.cachedAt != null ->
                        "Нет связи — показано расписание, сохранённое ${TimeFmt.deviceDateTime(r.cachedAt)}"
                    r.source == Source.RZD ->
                        "Данные РЖД (только поезда дальнего следования).\n${r.warning ?: ""}".trim()
                    else -> null
                }
                _s.update {
                    it.copy(searching = false, results = filtered, totalFound = r.segments.size, resultsNote = note)
                }
                if (st.number.isNotBlank() && filtered.size == 1 && _s.value.screen == Screen.Results) {
                    openSegment(filtered[0])
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _s.update { it.copy(searching = false, error = e.message ?: humanError(e)) }
            }
        }
    }

    fun clearNumberFilter() {
        _s.update { it.copy(number = "") }
        search()
    }

    // ---------- Поездка ----------

    fun openSegment(seg: Segment) {
        tripFromResults = _s.value.screen == Screen.Results
        val id = repo.tripId(seg)
        _s.update { it.copy(screen = Screen.TripView, trip = null, tripNote = null, tripLoading = true) }
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) { repo.storage.trip(id) }
            if (saved != null) _s.update { it.copy(trip = saved) }
            loadTrip(seg)
        }
    }

    fun openTrip(trip: Trip) {
        tripFromResults = false
        _s.update { it.copy(screen = Screen.TripView, trip = trip, tripNote = null, tripLoading = false) }
        if (trip.partial) loadTrip(trip.segment)
    }

    fun refreshTrip() {
        val seg = _s.value.trip?.segment ?: return
        loadTrip(seg)
    }

    private fun loadTrip(seg: Segment) {
        tripJob?.cancel()
        _s.update { it.copy(tripLoading = true) }
        tripJob = viewModelScope.launch {
            try {
                val t = repo.loadTrip(seg)
                _s.update { it.copy(trip = t, tripLoading = false, tripNote = null) }
                reloadSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = humanError(e)
                val cur = _s.value.trip
                if (cur != null && !cur.partial) {
                    _s.update {
                        it.copy(
                            tripLoading = false,
                            tripNote = "Не удалось обновить ($msg). Показано сохранённое расписание от " +
                                TimeFmt.deviceDateTime(cur.savedAt),
                        )
                    }
                } else {
                    val t = repo.partialTrip(seg)
                    _s.update {
                        it.copy(
                            trip = t, tripLoading = false,
                            tripNote = "Не удалось загрузить остановки ($msg). Пока показаны только " +
                                "отправление и прибытие — обновите, когда появится связь.",
                        )
                    }
                    reloadSaved()
                }
            }
        }
    }

    fun deleteTrip(id: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { repo.storage.deleteTrip(id) }
            reloadSaved()
        }
    }

    // ---------- Прочее ----------

    fun back() {
        when (_s.value.screen) {
            is Screen.Picker -> _s.update { it.copy(screen = Screen.Home) }
            Screen.Results -> {
                searchJob?.cancel()
                _s.update { it.copy(screen = Screen.Home, searching = false) }
            }
            Screen.TripView -> {
                tripJob?.cancel()
                _s.update {
                    it.copy(
                        screen = if (tripFromResults) Screen.Results else Screen.Home,
                        tripLoading = false,
                    )
                }
            }
            Screen.Home -> Unit
        }
    }

    fun showSettings(show: Boolean) = _s.update { it.copy(showSettings = show) }

    fun saveApiKey(key: String) {
        repo.storage.apiKey = key
        _s.update { it.copy(apiKey = key.trim(), showSettings = false) }
    }
}
