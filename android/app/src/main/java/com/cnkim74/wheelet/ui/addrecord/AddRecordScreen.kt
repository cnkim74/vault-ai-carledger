package com.cnkim74.wheelet.ui.addrecord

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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.cnkim74.wheelet.data.NewRecord
import com.cnkim74.wheelet.data.VaultRecord
import com.cnkim74.wheelet.ui.common.PillGroup
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Ink
import com.cnkim74.wheelet.ui.theme.Muted
import com.cnkim74.wheelet.ui.theme.TextMain
import java.time.OffsetDateTime

private val KINDS = listOf(
    "charge" to "충전", "fuel" to "주유", "maintenance" to "정비", "drive" to "주행",
)

/** 기록 추가/수정 — initial 이 있으면 수정 모드. */
@Composable
fun AddRecordScreen(
    vehicleId: String,
    initial: VaultRecord? = null,
    onSave: (NewRecord) -> Unit,
    onClose: () -> Unit,
    saving: Boolean,
) {
    var kind by remember { mutableStateOf(initial?.kind ?: "charge") }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var amount by remember { mutableStateOf(initial?.amountWon?.toString() ?: "") }
    var odo by remember { mutableStateOf(initial?.odometerKm?.toString() ?: "") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (initial != null) "기록 수정" else "기록 추가",
                color = TextMain, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClose) { Text("닫기", color = Gold) }
        }
        Spacer(Modifier.height(18.dp))

        Label("종류")
        PillGroup(KINDS, kind, { kind = it })
        Spacer(Modifier.height(18.dp))

        Label("제목")
        Field(title, { title = it }, "예: 고속충전 · 29kWh")
        Spacer(Modifier.height(18.dp))

        Label("금액 (원)")
        Field(amount, { amount = it.filter(Char::isDigit) }, "0", number = true)
        Spacer(Modifier.height(18.dp))

        Label("주행거리 (km · 선택)")
        Field(odo, { odo = it.filter(Char::isDigit) }, "정비 주기 계산에 사용", number = true)
        Spacer(Modifier.height(28.dp))

        Button(
            onClick = {
                onSave(
                    NewRecord(
                        vehicleId = vehicleId,
                        kind = kind,
                        title = title.trim().ifEmpty { KINDS.first { it.first == kind }.second },
                        occurredAt = initial?.occurredAt ?: OffsetDateTime.now().withNano(0).toString(),
                        amountWon = amount.toIntOrNull(),
                        odometerKm = odo.toIntOrNull(),
                    )
                )
            },
            enabled = !saving,
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            Text(if (saving) "저장 중…" else "저장", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Label(t: String) {
    Text(t, color = Muted, fontSize = 12.sp)
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, number: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = onChange, singleLine = true,
        placeholder = { Text(hint, color = Muted) },
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextMain, unfocusedTextColor = TextMain,
            focusedBorderColor = Gold, unfocusedBorderColor = Muted, cursorColor = Gold,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
