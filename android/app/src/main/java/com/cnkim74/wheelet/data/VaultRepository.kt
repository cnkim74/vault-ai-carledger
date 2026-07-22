package com.cnkim74.wheelet.data

import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess

/**
 * Supabase PostgREST 로 차량/기록을 읽고 쓴다 (iOS VaultStore 대응).
 * 익명 세션 토큰(Session.token())으로 접근 → owner_id(auth.uid()) 기준 RLS 격리.
 */
class VaultRepository {

    private suspend fun rawGet(path: String, query: Map<String, String>): String {
        val token = Session.token() ?: Config.SUPABASE_ANON_KEY
        val resp = Net.client.get("${Config.SUPABASE_URL}/$path") {
            headers {
                append("apikey", Config.SUPABASE_ANON_KEY)
                append("Authorization", "Bearer $token")
            }
            query.forEach { (k, v) -> parameter(k, v) }
        }
        return resp.bodyAsText()
    }

    private suspend fun rawPost(path: String, body: Any): Boolean {
        val token = Session.token() ?: return false
        val resp = Net.client.post("${Config.SUPABASE_URL}/$path") {
            headers {
                append("apikey", Config.SUPABASE_ANON_KEY)
                append("Authorization", "Bearer $token")
                append("Prefer", "return=minimal")
            }
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        return resp.status.isSuccess()
    }

    /** 내 차량 목록 (없으면 빈 목록 → 첫차량 등록 유도). 네트워크 실패 시에도 빈 목록. */
    suspend fun vehicles(): List<Vehicle> = runCatching {
        val body = rawGet("rest/v1/vehicles", mapOf("select" to "*", "order" to "created_at"))
        Net.json.decodeFromString<List<Vehicle>>(body)
    }.getOrElse { emptyList() }

    suspend fun records(vehicleId: String): List<VaultRecord> = runCatching {
        val body = rawGet(
            "rest/v1/records",
            mapOf(
                "select" to "*",
                "vehicle_id" to "eq.$vehicleId",
                "order" to "occurred_at.desc",
                "limit" to "300",
            )
        )
        Net.json.decodeFromString<List<VaultRecord>>(body)
    }.getOrElse { emptyList() }

    suspend fun addVehicle(v: NewVehicle): Boolean =
        runCatching { rawPost("rest/v1/vehicles", v) }.getOrDefault(false)

    suspend fun addRecord(r: NewRecord): Boolean =
        runCatching { rawPost("rest/v1/records", r) }.getOrDefault(false)

    suspend fun updateRecord(id: String, r: NewRecord): Boolean = runCatching {
        val token = Session.token() ?: return false
        val resp = Net.client.patch("${Config.SUPABASE_URL}/rest/v1/records") {
            headers {
                append("apikey", Config.SUPABASE_ANON_KEY)
                append("Authorization", "Bearer $token")
                append("Prefer", "return=minimal")
            }
            parameter("id", "eq.$id")
            contentType(ContentType.Application.Json)
            setBody(r)
        }
        resp.status.isSuccess()
    }.getOrDefault(false)

    suspend fun deleteRecord(id: String): Boolean = runCatching {
        val token = Session.token() ?: return false
        val resp = Net.client.delete("${Config.SUPABASE_URL}/rest/v1/records") {
            headers {
                append("apikey", Config.SUPABASE_ANON_KEY)
                append("Authorization", "Bearer $token")
            }
            parameter("id", "eq.$id")
        }
        resp.status.isSuccess()
    }.getOrDefault(false)
}
