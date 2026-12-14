package com.cnkim74.wheelet.ui.vehicle

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cnkim74.wheelet.data.Vehicle
import com.cnkim74.wheelet.data.VehicleUpdate
import com.cnkim74.wheelet.ui.common.PillGroup
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Ink
import com.cnkim74.wheelet.ui.theme.Muted
import com.cnkim74.wheelet.ui.theme.Red
import com.cnkim74.wheelet.ui.theme.TextMain
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

private val FUELS = listOf(
    "전기차" to "전기", "가솔린" to "가솔린", "디젤" to "디젤",
    "하이브리드" to "하이브리드", "LPG" to "LPG", "수소" to "수소",
)
private val OWNERSHIPS = listOf("purchase" to "구매", "lease" to "리스", "rent" to "렌트")

/**
 * 차량 정보 수정 (iOS VehicleEditView의 수정 모드).
 * 렌트·리스는 약정거리·초과 요금·계약 기간을 넣으면 홈에 약정거리 예측과 대응 가이드가 보인다.
 * 빈 칸은 보내지 않아 서버의 기존 값이 지워지지 않는다(iOS와 같음).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleEditScreen(
    vehicle: Vehicle,
    saving: Boolean,
    onSave: (VehicleUpdate) -> Unit,
    onClose: () -> Unit,
    failed: Boolean = false,
) {
    BackHandler { onClose() }
    var name by remember { mutableStateOf(vehicle.name) }
    var plate by remember { mutableStateOf(vehicle.plate.orEmpty()) }
    var fuel by remember { mutableStateOf(vehicle.fuelType) }
    var odo by remember { mutableStateOf(vehicle.odometerKm.takeIf { it > 0 }?.toString().orEmpty()) }
    var battery by remember { mutableStateOf(vehicle.battery.toString()) }
    var ownership by remember { mutableStateOf(vehicle.ownership ?: "purchase") }
    var purchasePrice by remember { mutableStateOf(vehicle.purchasePriceWon?.toString().orEmpty()) }
    var leaseLimit by remember { mutableStateOf(vehicle.leaseLimitKm?.toString().orEmpty()) }
    var overFee by remember { mutableStateOf(vehicle.leaseOverFeeWon?.toString().orEmpty()) }
    var monthlyFee by remember { mutableStateOf(vehicle.monthlyFeeWon?.toString().orEmpty()) }
    var odoStart by remember { mutableStateOf(vehicle.odometerStartKm?.toString().orEmpty()) }
    var contractStart by remember { mutableStateOf(vehicle.contractStart?.let(Vehicle::parseDay)) }
    var contractEnd by remember { mutableStateOf(vehicle.contractEnd?.let(Vehicle::parseDay)) }
    var picking by remember { mutableStateOf<String?>(null) }   // "start" / "end"
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("차량 정보 수정", color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f))
            TextButton(onClick = onClose) { Text("닫기", color = Gold) }
        }
        Spacer(Modifier.height(16.dp))

        Label("차량 이름"); Field(name, { name = it }, "예: 내 모델3")
        Gap()
        Label("차량 번호"); Field(plate, { plate = it }, "예: 62가 3817")
        Gap()
        Label("연료"); PillGroup(FUELS, fuel, { fuel = it })
        Gap()
        Label("누적 주행거리 (km)"); Field(odo, { odo = digits(it) }, "0", number = true)
        if (fuel == "전기차") {
            Gap()
            Label("배터리 (%)"); Field(battery, { battery = digits(it).take(3) }, "0~100", number = true)
        }
        Gap()
        Label("소유 형태"); PillGroup(OWNERSHIPS, ownership, { ownership = it })
        Gap()
        if (ownership == "purchase") {
            Label("구매가 (원)"); Field(purchasePrice, { purchasePrice = digits(it) }, "선택", number = true)
        } else {
            Label("약정거리 (km)"); Field(leaseLimit, { leaseLimit = digits(it) }, "예: 60000", number = true)
            Gap()
            Label("약정 초과 요금 (원/km)"); Field(overFee, { overFee = digits(it) }, "계약서 기준, 모르면 비워 두세요", number = true)
            Gap()
            Label("월 납입금 (원)"); Field(monthlyFee, { monthlyFee = digits(it) }, "선택", number = true)
            Gap()
            Label("계약 시작 시 주행거리 (신차면 0)"); Field(odoStart, { odoStart = digits(it) }, "0", number = true)
            Gap()
            Label("계약 시작일"); DateField(contractStart) { picking = "start" }
            Gap()
            Label("계약 종료일"); DateField(contractEnd) { picking = "end" }
            Spacer(Modifier.height(6.dp))
            Text("계약 기간과 약정거리가 있으면 홈에 만료 시 예상 주행과 대응 가이드가 보여요.",
                color = Muted, fontSize = 11.sp)
        }

        (error ?: if (failed) "저장하지 못했어요. 연결을 확인하고 다시 시도해 주세요." else null)?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = Red, fontSize = 12.sp)
        }
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                val b = battery.toIntOrNull()
                if (fuel == "전기차" && b != null && b > 100) { error = "배터리는 0~100% 사이로 입력해 주세요."; return@Button }
                val s = contractStart
                val e = contractEnd
                if (s != null && e != null && !e.isAfter(s)) { error = "계약 종료일은 시작일 뒤여야 해요."; return@Button }
                error = null
                val contract = ownership != "purchase"
                onSave(
                    VehicleUpdate(
                        name = name.trim().ifEmpty { vehicle.name },
                        plate = plate.trim().ifEmpty { null },
                        fuelType = fuel,
                        odometerKm = odo.toIntOrNull(),
                        battery = if (fuel == "전기차") b else null,
                        ownership = ownership,
                        purchasePriceWon = if (!contract) purchasePrice.toIntOrNull() else null,
                        leaseLimitKm = if (contract) leaseLimit.toIntOrNull() else null,
                        leaseOverFeeWon = if (contract) overFee.toIntOrNull() else null,
                        monthlyFeeWon = if (contract) monthlyFee.toIntOrNull() else null,
                        odometerStartKm = if (contract) (odoStart.toIntOrNull() ?: 0) else null,
                        contractStart = if (contract) s?.toString() else null,
                        contractEnd = if (contract) e?.toString() else null,
                    )
                )
            },
            enabled = !saving,
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) { Text(if (saving) "저장 중…" else "저장", fontWeight = FontWeight.SemiBold) }
        Spacer(Modifier.height(24.dp))
    }

    picking?.let { which ->
        val initial = if (which == "start") contractStart else contractEnd
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (initial ?: LocalDate.now()).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        val d = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        if (which == "start") contractStart = d else contractEnd = d
                    }
                    picking = null
                }) { Text("확인", color = Gold) }
            },
            dismissButton = { TextButton(onClick = { picking = null }) { Text("취소", color = Muted) } },
        ) { DatePicker(state = state) }
    }
}

private fun digits(s: String) = s.filter(Char::isDigit).take(9)

@Composable private fun Gap() = Spacer(Modifier.height(16.dp))

@Composable
private fun Label(t: String) {
    Text(t, color = Muted, fontSize = 12.sp)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, number: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        placeholder = { Text(hint, color = Muted) },
        singleLine = true,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextMain, unfocusedTextColor = TextMain,
            focusedBorderColor = Gold, unfocusedBorderColor = Muted, cursorColor = Gold,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 누르면 날짜 선택창이 뜨는 읽기 전용 칸 */
@Composable
private fun DateField(value: LocalDate?, onClick: () -> Unit) {
    Box {
        OutlinedTextField(
            value = value?.toString().orEmpty(),
            onValueChange = {},
            readOnly = true,
            placeholder = { Text("날짜 선택", color = Muted) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextMain, unfocusedTextColor = TextMain,
                focusedBorderColor = Gold, unfocusedBorderColor = Muted,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Box(Modifier.matchParentSize().clickable { onClick() })
    }
}
