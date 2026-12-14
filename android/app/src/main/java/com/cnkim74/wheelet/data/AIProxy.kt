package com.cnkim74.wheelet.data

import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

/** Claude 호출 (iOS AIProxy 대응). Supabase Edge Function `ai-proxy` 경유 — 키는 서버 시크릿. */
object AIProxy {

    @Serializable private data class Req(val model: String, val max_tokens: Int, val system: String, val messages: List<Msg>)
    @Serializable private data class Msg(val role: String, val content: String)
    @Serializable private data class Resp(val content: List<Block>? = null, val stop_reason: String? = null)
    @Serializable private data class Block(val type: String, val text: String? = null)

    suspend fun complete(system: String, user: String, maxTokens: Int = 300): String? = runCatching {
        val body = Req("claude-opus-4-8", maxTokens, system, listOf(Msg("user", user)))
        val resp = Net.client.post("${Config.SUPABASE_URL}/functions/v1/ai-proxy") {
            headers {
                append("apikey", Config.SUPABASE_ANON_KEY)
                append("Authorization", "Bearer ${Config.SUPABASE_ANON_KEY}")
            }
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        val parsed = Net.json.decodeFromString<Resp>(resp.bodyAsText())
        if (parsed.stop_reason == "refusal") return null
        parsed.content?.firstOrNull { it.type == "text" }?.text?.trim()
    }.getOrNull()
}

/** 홈 AI 인사이트 생성 (iOS InsightService 대응) */
object Insight {
    private val SYSTEM = listOf(
        "너는 차계부 앱 카라지의 차량 관리 전문 상담가다. 사용자의 차량 정보와 최근 기록을 근거로 ",
        "비용 절약이나 차량 관리에 실질적으로 도움이 되는 인사이트를 한국어로 제안한다. ",
        "형식: 1~2문장. 먼저 기록에서 확인한 사실을 구체적인 숫자(금액·거리·비율)로 밝히고, 이어서 권장 조치와 그 이유를 제시한다. ",
        "어조: 정중하고 차분한 합쇼체(\"~입니다\", \"~하시기 바랍니다\")를 쓴다. 감탄사·이모지·과장 표현은 쓰지 않는다. ",
        "금액·거리 등 네 자리 이상 숫자는 천단위 쉼표를 넣는다 (예: 38,200원, 12,000km). 단 연도에는 넣지 않는다. ",
        "중요: 잔여 계약기간·잔여 거리·적정 대비·만료 예상 등의 수치는 아래 컨텍스트에 계산되어 제공되므로, ",
        "날짜나 기간을 스스로 계산하지 말고 제공된 값을 그대로 사용한다. ",
        "제공되지 않은 수치(단가·초과 요금·절감액·주행거리 등)는 지어내지 않고, 기록으로 확인되지 않는 효과는 단정하지 않는다. ",
        "기록이 없으면 기록을 남기면 볼 수 있는 것을 안내하고 수치를 만들지 않는다. ",
        "인사말·머리말 없이 본문만 출력한다.",
    ).joinToString("")

    suspend fun generate(v: Vehicle, records: List<VaultRecord>): String? {
        val ctx = buildString {
            appendLine("오늘: ${java.time.LocalDate.now()}")
            appendLine("차량: ${v.name} (${v.fuelType}, ${ownershipLabel(v.ownership)})")
            appendLine("누적 주행: ${v.odometerKm}km")
            // 약정거리 수치는 코드에서 계산해 넘긴다 (AI 재계산 방지)
            val p = if (v.isContract) v.leaseProjection() else null
            if (p != null) {
                val remainKm = maxOf(0, p.limitKm - p.drivenKm)
                val dr = maxOf(0, p.daysRemaining)
                val yrs = dr / 365
                val mos = (dr % 365) / 30
                val period = if (yrs > 0) "약 ${yrs}년 ${mos}개월" else "약 ${mos}개월"
                appendLine("약정거리: ${p.drivenKm}/${p.limitKm}km (계약 시작 후 주행)")
                appendLine("잔여 약정거리: ${remainKm}km")
                appendLine("잔여 계약기간: ${dr}일 ($period)" + (v.contractEnd?.let { ", 종료 $it" } ?: ""))
                appendLine("오늘 기준 적정 대비: ${p.paceRatioPct}% (${if (p.isOverPace) "초과 페이스" else "여유 페이스"})")
                appendLine(
                    "만료 시 예상 총주행: ${p.projectedTotalKm}km (" +
                        (if (p.overageKm > 0) "예상 초과 ${p.overageKm}km" else "예상 여유 ${-p.overageKm}km") + ")"
                )
            } else if (v.isContract && v.leaseLimitKm != null) {
                appendLine("약정거리: ${v.leaseDriven}/${v.leaseLimitKm}km")
            }
            v.leaseOverFeeWon?.let { appendLine("약정 초과 요금: km당 ${it}원") }
            v.monthlyFeeWon?.let { appendLine("월 납입금: ${it}원") }
            appendLine()
            if (records.isEmpty()) {
                appendLine("최근 기록: 없음")
            } else {
                appendLine("최근 기록:")
                records.take(10).forEach { r ->
                    val parts = mutableListOf("[${r.occurredLocal?.let { "${it.monthValue}/${it.dayOfMonth}" } ?: ""}] ${r.title}")
                    r.amountWon?.let { parts += "${it}원" }
                    r.distanceKm?.let { parts += "${it}km" }
                    r.location?.let { parts += it }
                    appendLine(parts.joinToString(" · "))
                }
            }
        }
        var text = AIProxy.complete(SYSTEM, ctx, maxTokens = 512)
        if (text.isNullOrBlank()) text = AIProxy.complete(SYSTEM, ctx, maxTokens = 512)
        return text?.takeIf { it.isNotBlank() }
    }
}
