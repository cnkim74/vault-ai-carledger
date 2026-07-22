package com.cnkim74.wheelet.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

/** 테슬라 연결 상태(딥링크 콜백 vault://tesla?ok=1 로 갱신). */
object TeslaState {
    var connected by mutableStateOf(false)
}

/**
 * 테슬라 Fleet 연동 (iOS TeslaService 대응) — 백엔드 edge function 공유.
 * 연결: tesla-oauth?action=authurl → 브라우저 로그인 → edge function이 토큰 저장.
 * 충전이력: tesla-charging 이 records 를 직접 삽입 → { imported } 반환.
 */
object TeslaService {

    @Serializable private data class AuthUrlResp(val url: String? = null, val error: String? = null)
    @Serializable private data class ChargeResp(
        val imported: Int? = null,
        val error: String? = null,
        val message: String? = null,
    )

    /** 브라우저로 열 인증 URL (세션 토큰의 uid 를 state 로 사용). */
    suspend fun authUrl(): String? = runCatching {
        val token = Session.token() ?: return null
        val resp = Net.client.get("${Config.SUPABASE_URL}/functions/v1/tesla-oauth?action=authurl") {
            headers {
                append("apikey", Config.SUPABASE_ANON_KEY)
                append("Authorization", "Bearer $token")
            }
        }
        Net.json.decodeFromString<AuthUrlResp>(resp.bodyAsText()).url
    }.getOrNull()

    data class ImportResult(val imported: Int?, val error: String?, val message: String?)

    /** 선택 차량으로 충전 이력 가져오기. edge function 이 기록을 직접 삽입한다. */
    suspend fun importCharging(vehicleId: String): ImportResult = runCatching {
        val token = Session.token() ?: return ImportResult(null, "no_session", "세션 없음")
        val resp = Net.client.post("${Config.SUPABASE_URL}/functions/v1/tesla-charging") {
            headers {
                append("apikey", Config.SUPABASE_ANON_KEY)
                append("Authorization", "Bearer $token")
            }
            contentType(ContentType.Application.Json)
            setBody(mapOf("vehicleId" to vehicleId))
        }
        val r = Net.json.decodeFromString<ChargeResp>(resp.bodyAsText())
        ImportResult(r.imported, r.error, r.message)
    }.getOrElse { ImportResult(null, "network", "네트워크 오류") }
}
