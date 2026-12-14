package com.cnkim74.wheelet.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.cnkim74.wheelet.ui.addrecord.AddRecordScreen
import com.cnkim74.wheelet.ui.first.FirstVehicleScreen
import com.cnkim74.wheelet.ui.garage.GarageScreen
import com.cnkim74.wheelet.ui.home.HomeContent
import com.cnkim74.wheelet.ui.home.HomeViewModel
import com.cnkim74.wheelet.ui.paywall.PaywallScreen
import com.cnkim74.wheelet.ui.records.RecordsScreen
import com.cnkim74.wheelet.ui.stats.StatsScreen
import com.cnkim74.wheelet.ui.theme.BgTop
import com.cnkim74.wheelet.ui.theme.CardBg
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Ink
import com.cnkim74.wheelet.ui.theme.Muted

private enum class Tab(val label: String, val icon: String) {
    HOME("홈", "🏠"), RECORDS("기록", "📄"), STATS("통계", "📊"), GARAGE("차고", "🚗")
}

/** 앱 진입 화면 — 로딩 → 첫차량 등록 → 탭(홈/기록/통계/차고) + 기록추가 FAB. */
@Composable
fun RootScreen(vm: HomeViewModel = viewModel()) {
    val s by vm.state.collectAsState()
    var tab by remember { mutableStateOf(Tab.HOME) }
    var showAdd by remember { mutableStateOf(false) }
    var showAddVehicle by remember { mutableStateOf(false) }
    var editRecord by remember { mutableStateOf<com.cnkim74.wheelet.data.VaultRecord?>(null) }
    var showPaywall by remember { mutableStateOf(false) }
    var showRecap by remember { mutableStateOf(false) }
    var editVehicle by remember { mutableStateOf<com.cnkim74.wheelet.data.Vehicle?>(null) }
    var editFailed by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    when {
        showPaywall -> PaywallScreen(onClose = { showPaywall = false })

        s.loading && s.vehicles.isEmpty() -> Box(Modifier.fillMaxSize(), Alignment.Center) {
            CircularProgressIndicator(color = Gold)
        }

        // 차량 목록을 못 받았고 보여 줄 차량도 없음 → 첫 차량 등록이 아니라 다시 시도 화면
        s.loadFailed && s.vehicles.isEmpty() -> LoadFailedScreen(onRetry = { vm.load() })

        showRecap && s.selected != null -> com.cnkim74.wheelet.ui.recap.YearRecapScreen(
            vehicle = s.selected!!,
            loadRecords = { year -> vm.recordsForYear(year) },
            onClose = { showRecap = false },
        )

        editVehicle != null -> com.cnkim74.wheelet.ui.vehicle.VehicleEditScreen(
            vehicle = editVehicle!!,
            saving = saving,
            failed = editFailed,
            onClose = { editVehicle = null; editFailed = false },
            onSave = { u ->
                saving = true
                vm.updateVehicle(editVehicle!!.id, u) { ok ->
                    saving = false
                    editFailed = !ok
                    if (ok) editVehicle = null
                }
            },
        )

        s.needsFirstVehicle -> FirstVehicleScreen(
            onSave = { nv -> saving = true; vm.addVehicle(nv) { saving = false } },
            saving = saving,
        )

        showAddVehicle -> FirstVehicleScreen(
            title = "차량 추가",
            cta = "추가",
            onClose = { showAddVehicle = false },
            onSave = { nv ->
                saving = true
                vm.addVehicle(nv) { saving = false; showAddVehicle = false; tab = Tab.GARAGE }
            },
            saving = saving,
        )

        editRecord != null && s.selected != null -> AddRecordScreen(
            vehicleId = s.selected!!.id,
            initial = editRecord,
            onSave = { nr ->
                saving = true
                vm.updateRecord(editRecord!!.id, nr) { ok -> saving = false; if (ok) editRecord = null }
            },
            onClose = { editRecord = null },
            saving = saving,
        )

        showAdd && s.selected != null -> AddRecordScreen(
            vehicleId = s.selected!!.id,
            onSave = { nr ->
                saving = true
                vm.addRecord(nr) { ok -> saving = false; if (ok) { showAdd = false; tab = Tab.RECORDS } }
            },
            onClose = { showAdd = false },
            saving = saving,
        )

        else -> Scaffold(
            containerColor = BgTop,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                NavigationBar(containerColor = CardBg) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = { Text(t.icon, fontSize = 18.sp) },
                            label = { Text(t.label, fontSize = 11.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Ink,
                                indicatorColor = Gold,
                                selectedTextColor = Gold,
                                unselectedIconColor = Muted,
                                unselectedTextColor = Muted,
                            ),
                        )
                    }
                }
            },
            floatingActionButton = {
                if (tab != Tab.GARAGE) {
                    FloatingActionButton(
                        onClick = { showAdd = true },
                        containerColor = Gold,
                        contentColor = Ink,
                    ) { Text("+", fontSize = 26.sp) }
                }
            },
        ) { pad ->
            when (tab) {
                Tab.HOME -> HomeContent(
                    s, Modifier.padding(pad),
                    onOpenRecap = { showRecap = true },
                    onRetryRecords = { vm.retryRecords() },
                    onEditVehicle = { editVehicle = s.selected },
                )
                Tab.RECORDS -> Box(Modifier.padding(pad)) {
                    RecordsScreen(
                        records = s.records,
                        onDelete = { vm.deleteRecord(it) },
                        onEdit = { editRecord = it },
                        failed = s.recordsFailed,
                        onRetry = { vm.retryRecords() },
                    )
                }
                Tab.STATS -> Box(Modifier.padding(pad)) {
                    StatsScreen(
                        s.records,
                        failed = s.recordsFailed,
                        onRetry = { vm.retryRecords() },
                        onOpenRecap = { showRecap = true },
                    )
                }
                Tab.GARAGE -> Box(Modifier.padding(pad)) {
                    GarageScreen(
                        vehicles = s.vehicles,
                        selectedId = s.selected?.id,
                        onSelect = { vm.select(it); tab = Tab.HOME },
                        onAddNew = { showAddVehicle = true },
                        onReload = { vm.load() },
                        onPremium = { showPaywall = true },
                        onEdit = { editVehicle = it },
                    )
                }
            }
        }
    }
}

/** 처음 실행 때 차량 목록을 못 받은 경우. 첫 차량 등록으로 보내면 기록이 사라진 것처럼 보인다. */
@Composable
private fun LoadFailedScreen(onRetry: () -> Unit) {
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        com.cnkim74.wheelet.ui.common.BrandLogo(size = 44.sp)
        androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))
        Text("차량 정보를 불러오지 못했어요", color = com.cnkim74.wheelet.ui.theme.TextMain, fontSize = 16.sp)
        androidx.compose.foundation.layout.Spacer(Modifier.padding(4.dp))
        Text("인터넷 연결을 확인한 뒤 다시 시도해 주세요.", color = Muted, fontSize = 12.5.sp)
        androidx.compose.foundation.layout.Spacer(Modifier.padding(12.dp))
        androidx.compose.material3.Button(
            onClick = onRetry,
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
        ) { Text("다시 시도") }
    }
}
