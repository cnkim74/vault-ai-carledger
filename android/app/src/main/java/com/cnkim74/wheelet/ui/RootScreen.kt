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
    var saving by remember { mutableStateOf(false) }

    when {
        showPaywall -> PaywallScreen(onClose = { showPaywall = false })

        s.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
            CircularProgressIndicator(color = Gold)
        }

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
                Tab.HOME -> HomeContent(s, Modifier.padding(pad))
                Tab.RECORDS -> Box(Modifier.padding(pad)) {
                    RecordsScreen(
                        records = s.records,
                        onDelete = { vm.deleteRecord(it) },
                        onEdit = { editRecord = it },
                    )
                }
                Tab.STATS -> Box(Modifier.padding(pad)) { StatsScreen(s.records) }
                Tab.GARAGE -> Box(Modifier.padding(pad)) {
                    GarageScreen(
                        vehicles = s.vehicles,
                        selectedId = s.selected?.id,
                        onSelect = { vm.select(it); tab = Tab.HOME },
                        onAddNew = { showAddVehicle = true },
                        onReload = { vm.load() },
                        onPremium = { showPaywall = true },
                    )
                }
            }
        }
    }
}
