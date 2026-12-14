package com.cnkim74.wheelet.ui.records

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cnkim74.wheelet.data.VaultRecord
import com.cnkim74.wheelet.ui.common.grouped
import com.cnkim74.wheelet.ui.common.kindLabel
import com.cnkim74.wheelet.ui.theme.CardBg
import com.cnkim74.wheelet.ui.theme.CardBorder
import com.cnkim74.wheelet.ui.theme.Gold
import com.cnkim74.wheelet.ui.theme.Muted
import com.cnkim74.wheelet.ui.theme.Red
import com.cnkim74.wheelet.ui.theme.TextMain

@Composable
fun RecordsScreen(
    records: List<VaultRecord>,
    onDelete: (String) -> Unit,
    onEdit: (VaultRecord) -> Unit,
    failed: Boolean = false,
    onRetry: () -> Unit = {},
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("기록", color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Bold)

        if (failed) {
            Spacer(Modifier.height(10.dp))
            com.cnkim74.wheelet.ui.common.LoadFailedBanner("기록을 불러오지 못했어요. 연결을 확인해 주세요.", onRetry)
            if (records.isEmpty()) return@Column
        }

        if (records.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                Text("아직 기록이 없어요\n우측 하단 + 로 추가해요", color = Muted, fontSize = 13.sp)
            }
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(records, key = { it.id }) { r -> RecordRow(r, onDelete, onEdit) }
        }
    }
}

@Composable
private fun RecordRow(r: VaultRecord, onDelete: (String) -> Unit, onEdit: (VaultRecord) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(CardBg)
            .border(1.dp, CardBorder, RoundedCornerShape(14.dp))
            .clickable { onEdit(r) }
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            kindLabel(r.kind),
            color = Gold, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(end = 10.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(r.title, color = TextMain, fontSize = 13.sp)
            Text(com.cnkim74.wheelet.ui.common.recordTime(r), color = Muted, fontSize = 11.sp)
        }
        r.amountWon?.let {
            Text("₩${grouped(it)}", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        TextButton(onClick = { onDelete(r.id) }) { Text("✕", color = Red, fontSize = 14.sp) }
    }
}
