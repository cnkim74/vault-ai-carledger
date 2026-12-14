package com.cnkim74.wheelet.ui.home

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cnkim74.wheelet.data.Insight
import com.cnkim74.wheelet.data.NewRecord
import com.cnkim74.wheelet.data.NewVehicle
import com.cnkim74.wheelet.data.Session
import com.cnkim74.wheelet.data.Vehicle
import com.cnkim74.wheelet.data.VehicleUpdate
import com.cnkim74.wheelet.data.VaultRecord
import com.cnkim74.wheelet.data.VaultRepository
import com.cnkim74.wheelet.widget.WidgetBridge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val loading: Boolean = true,
    /** 차량 목록을 불러오지 못함 (네트워크·세션 문제). 이때는 첫 차량 등록으로 보내지 않는다. */
    val loadFailed: Boolean = false,
    val vehicles: List<Vehicle> = emptyList(),
    val selected: Vehicle? = null,
    val records: List<VaultRecord> = emptyList(),
    /** 선택 차량의 기록을 불러오지 못함 */
    val recordsFailed: Boolean = false,
    val insight: String? = null,
    val insightLoading: Boolean = false,
) {
    /** 차량 목록을 정상으로 받았는데 하나도 없을 때만 첫차량 등록 화면으로. */
    val needsFirstVehicle: Boolean get() = !loading && !loadFailed && vehicles.isEmpty()
}

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = VaultRepository()
    private val prefs = app.getSharedPreferences("carage.ui", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(HomeUiState())
    val state = _state.asStateFlow()

    init { load() }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true, loadFailed = false) }
        Session.start()   // 익명 세션 확보 (없으면 Block Store 확인 → 로그인)
        val vs = repo.vehicles()
        if (vs == null) {
            // 이전에 받은 목록이 있으면 그대로 두고 실패만 알린다.
            _state.update { it.copy(loading = false, loadFailed = true) }
            return@launch
        }
        if (vs.isEmpty() && com.cnkim74.wheelet.data.SampleData.enabled) {
            // 디버그 빌드 샘플 모드: 서버에 쓰지 않고 메모리에만 둔다
            val v = com.cnkim74.wheelet.data.SampleData.vehicle()
            val recs = com.cnkim74.wheelet.data.SampleData.records()
            _state.value = HomeUiState(loading = false, vehicles = listOf(v), selected = v, records = recs)
            publishWidget()
            loadInsight(v, recs)
            return@launch
        }
        val savedId = prefs.getString("selectedVehicle", null)
        val sel = vs.firstOrNull { it.id == savedId } ?: vs.firstOrNull()
        val recs = sel?.let { repo.records(it.id) }
        _state.value = HomeUiState(
            loading = false, vehicles = vs, selected = sel,
            records = recs ?: emptyList(), recordsFailed = sel != null && recs == null,
        )
        publishWidget()
        if (sel != null && recs != null) loadInsight(sel, recs)
    }

    fun select(v: Vehicle) = viewModelScope.launch {
        prefs.edit().putString("selectedVehicle", v.id).apply()
        _state.update { it.copy(selected = v, records = emptyList(), insight = null) }
        reloadRecords(withInsight = true)
    }

    /** 기록 다시 읽기 (실패 상태에서 다시 시도). */
    fun retryRecords() = viewModelScope.launch { reloadRecords(withInsight = true) }

    private suspend fun reloadRecords(withInsight: Boolean) {
        val sel = _state.value.selected ?: return
        val recs = repo.records(sel.id)
        _state.update {
            if (recs == null) it.copy(recordsFailed = true)
            else it.copy(records = recs, recordsFailed = false)
        }
        publishWidget()
        if (withInsight && recs != null) loadInsight(sel, recs)
    }

    /** 차량 등록 → 성공 시 재로드. */
    fun addVehicle(v: NewVehicle, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = repo.addVehicle(v)
        if (ok) load()
        onDone(ok)
    }

    /** 차량 정보 수정 → 성공 시 목록 재로드(선택 유지). */
    fun updateVehicle(id: String, u: VehicleUpdate, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = repo.updateVehicle(id, u)
        if (ok) {
            repo.vehicles()?.let { vs ->
                val sel = vs.firstOrNull { it.id == _state.value.selected?.id } ?: vs.firstOrNull()
                _state.update { it.copy(vehicles = vs, selected = sel) }
                publishWidget()
            }
        }
        onDone(ok)
    }

    /** 기록 추가 → 성공 시 현재 차량 기록 갱신. */
    fun addRecord(r: NewRecord, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = repo.addRecord(r)
        if (ok) reloadRecords(withInsight = true)
        onDone(ok)
    }

    /** 기록 수정 → 목록/인사이트 갱신. */
    fun updateRecord(id: String, r: NewRecord, onDone: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = repo.updateRecord(id, r)
        if (ok) reloadRecords(withInsight = true)
        onDone(ok)
    }

    /** 기록 삭제 → 목록 갱신. */
    fun deleteRecord(id: String) = viewModelScope.launch {
        if (repo.deleteRecord(id)) reloadRecords(withInsight = false)
    }

    /** 결산용 한 해 기록. 실패하면 이미 불러온 기록으로 계산한다(iOS와 같음). */
    suspend fun recordsForYear(year: Int): List<VaultRecord> {
        val sel = _state.value.selected ?: return emptyList()
        if (sel.id == "sample-vehicle") return _state.value.records
        return repo.records(sel.id, year) ?: _state.value.records
    }

    private fun publishWidget() {
        val s = _state.value
        WidgetBridge.publish(getApplication(), s.selected, s.records, recordsOk = !s.recordsFailed)
    }

    private fun loadInsight(v: Vehicle, records: List<VaultRecord>) = viewModelScope.launch {
        _state.update { it.copy(insightLoading = true) }
        val tip = Insight.generate(v, records)
        _state.update { it.copy(insight = tip, insightLoading = false) }
    }
}
