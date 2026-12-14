package com.cnkim74.wheelet.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import com.cnkim74.wheelet.data.MonthlySpend
import com.cnkim74.wheelet.data.Net
import com.cnkim74.wheelet.data.Vehicle
import com.cnkim74.wheelet.data.VaultRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/**
 * 위젯에 보여 줄 값 — 앱이 차량·기록을 불러올 때 저장한다 (iOS WidgetSnapshot 대응).
 * 위젯은 네트워크를 쓰지 않는다. 값은 앱을 마지막으로 열었을 때의 것이라 기준 시각을 함께 둔다.
 */
@Serializable
data class WidgetSnapshot(
    val version: Int = 1,
    val vehicleName: String,
    val isEv: Boolean,
    /** 전기차 배터리 % (차량 정보에 입력된 값). 0이면 표시하지 않는다. */
    val battery: Int,
    val odometerKm: Int,
    /** 지출을 집계한 달(1~12). 기록을 못 읽었으면 null → 지출 칸을 비운다. */
    val spendMonth: Int?,
    val spendWon: Int?,
    val updatedAtMillis: Long,
)

object WidgetBridge {
    private const val PREFS = "carage.widget"
    private const val KEY = "widget.snapshot"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun read(ctx: Context): WidgetSnapshot? {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return null
        return runCatching { Net.json.decodeFromString(WidgetSnapshot.serializer(), raw) }.getOrNull()
    }

    /** 스냅숏을 저장하고 내용이 바뀌었으면 위젯을 다시 그린다. */
    fun publish(ctx: Context, vehicle: Vehicle?, records: List<VaultRecord>, recordsOk: Boolean) {
        val app = ctx.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (vehicle == null) {
            if (prefs.contains(KEY)) {
                prefs.edit().remove(KEY).apply()
                scope.launch { runCatching { VehicleWidget().updateAll(app) } }
            }
            return
        }
        val spend = if (recordsOk) MonthlySpend.aggregate(records) else null
        val snap = WidgetSnapshot(
            vehicleName = vehicle.name,
            isEv = vehicle.isEv,
            battery = vehicle.battery,
            odometerKm = vehicle.odometerKm,
            spendMonth = spend?.month,
            spendWon = spend?.total,
            updatedAtMillis = System.currentTimeMillis(),
        )
        val old = read(app)
        prefs.edit().putString(KEY, Net.json.encodeToString(WidgetSnapshot.serializer(), snap)).apply()
        // 기준 시각만 바뀐 경우에도 "○시 기준" 표시가 바뀌므로 다시 그린다. 같은 분이면 생략.
        val sameContent = old != null && old.copy(updatedAtMillis = 0) == snap.copy(updatedAtMillis = 0) &&
            old.updatedAtMillis / 60_000 == snap.updatedAtMillis / 60_000
        if (!sameContent) scope.launch { runCatching { VehicleWidget().updateAll(app) } }
    }
}
