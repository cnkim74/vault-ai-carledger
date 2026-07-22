package com.cnkim74.wheelet.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cnkim74.wheelet.data.Insight
import com.cnkim74.wheelet.data.NewRecord
import com.cnkim74.wheelet.data.NewVehicle
import com.cnkim74.wheelet.data.Session
import com.cnkim74.wheelet.data.Vehicle
import com.cnkim74.wheelet.data.VaultRecord
import com.cnkim74.wheelet.data.VaultRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val loading: Boolean = true,
    val vehicles: List<Vehicle> = emptyList(),
    val selected: Vehicle? = null,
    val records: List<VaultRecord> = emptyList(),
    val insight: String? = null,
    val insightLoading: Boolean = false,
) {
    /** 차량이 하나도 없으면 첫차량 등록 화면으로. */
    val needsFirstVehicle: Boolean get() = !loading && vehicles.isEmpty()
}

class HomeViewModel(
    private val repo: VaultRepository = VaultRepository(),
) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state = _state.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true) }
        Session.start()   // 익명 세션 확보 (없으면 로그인)
        val vs = repo.vehicles()
        val sel = vs.firstOrNull()
        val recs = sel?.let { repo.records(it.id) } ?: emptyList()
        _state.value = HomeUiState(loading = false, vehicles = vs, selected = sel, records = recs)
        sel?.let { loadInsight(it, recs) }
    }

    fun select(v: Vehicle) = viewModelScope.launch {
        val recs = repo.records(v.id)
        _state.update { it.copy(selected = v, records = recs, insight = null) }
        loadInsight(v, recs)
    }

    /** 첫 차량 등록 → 성공 시 재로드. */
    fun addVehicle(v: NewVehicle, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = repo.addVehicle(v)
        if (ok) load()
        onDone(ok)
    }

    /** 기록 추가 → 성공 시 현재 차량 기록 갱신. */
    fun addRecord(r: NewRecord, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = repo.addRecord(r)
        if (ok) {
            val sel = _state.value.selected
            val recs = sel?.let { repo.records(it.id) } ?: emptyList()
            _state.update { it.copy(records = recs) }
            sel?.let { loadInsight(it, recs) }
        }
        onDone(ok)
    }

    /** 기록 수정 → 목록/인사이트 갱신. */
    fun updateRecord(id: String, r: NewRecord, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = repo.updateRecord(id, r)
        if (ok) {
            val sel = _state.value.selected
            val recs = sel?.let { repo.records(it.id) } ?: emptyList()
            _state.update { it.copy(records = recs) }
            sel?.let { loadInsight(it, recs) }
        }
        onDone(ok)
    }

    /** 기록 삭제 → 목록 갱신. */
    fun deleteRecord(id: String) = viewModelScope.launch {
        if (repo.deleteRecord(id)) {
            val sel = _state.value.selected
            val recs = sel?.let { repo.records(it.id) } ?: emptyList()
            _state.update { it.copy(records = recs) }
        }
    }

    private fun loadInsight(v: Vehicle, records: List<VaultRecord>) = viewModelScope.launch {
        _state.update { it.copy(insightLoading = true) }
        val tip = Insight.generate(v, records)
        _state.update { it.copy(insight = tip, insightLoading = false) }
    }
}
