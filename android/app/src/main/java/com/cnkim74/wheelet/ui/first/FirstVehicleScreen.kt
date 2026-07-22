package com.cnkim74.wheelet.ui.first

import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cnkim74.wheelet.data.NewVehicle
import com.cnkim74.wheelet.ui.common.PillGroup
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Ink
import com.cnkim74.wheelet.ui.theme.Muted
import com.cnkim74.wheelet.ui.theme.TextMain

private val CATEGORIES = listOf("car" to "자동차", "motorcycle" to "바이크", "scooter" to "스쿠터")
private val FUELS = listOf(
    "전기차" to "전기", "가솔린" to "가솔린", "디젤" to "디젤",
    "하이브리드" to "하이브리드", "LPG" to "LPG", "수소" to "수소",
)

@Composable
fun FirstVehicleScreen(
    onSave: (NewVehicle) -> Unit,
    saving: Boolean,
    title: String = "첫 차량을 등록해요",
    cta: String = "시작하기",
    onClose: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("car") }
    var fuel by remember { mutableStateOf("전기차") }
    var odo by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
        ) {
            Text(title, color = TextMain, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (onClose != null) {
                androidx.compose.material3.TextButton(onClick = onClose) { Text("닫기", color = Gold) }
            }
        }
        Text("이름만 입력해도 바로 시작할 수 있어요.", color = Muted, fontSize = 13.sp)
        Spacer(Modifier.height(22.dp))

        Label("차량 이름")
        Field(name, { name = it }, "예: 내 모델3")
        Spacer(Modifier.height(18.dp))

        Label("차종")
        PillGroup(CATEGORIES, category, { category = it })
        Spacer(Modifier.height(18.dp))

        Label("연료")
        PillGroup(FUELS, fuel, { fuel = it })
        Spacer(Modifier.height(18.dp))

        Label("누적 주행거리 (km)")
        Field(odo, { odo = it.filter(Char::isDigit) }, "0", number = true)
        Spacer(Modifier.height(28.dp))

        Button(
            onClick = {
                onSave(
                    NewVehicle(
                        name = name.trim().ifEmpty { "내 차" },
                        fuelType = fuel,
                        category = category,
                        odometerKm = odo.toIntOrNull() ?: 0,
                    )
                )
            },
            enabled = !saving,
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink),
            modifier = Modifier.fillMaxWidth().height(50.dp),
        ) {
            Text(if (saving) "저장 중…" else cta, fontWeight = FontWeight.SemiBold)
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
        value = value,
        onValueChange = onChange,
        placeholder = { Text(hint, color = Muted) },
        singleLine = true,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = TextMain, unfocusedTextColor = TextMain,
            focusedBorderColor = Gold, unfocusedBorderColor = Muted,
            cursorColor = Gold,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}
