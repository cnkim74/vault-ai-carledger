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
import kotlinx.serialization.json.Json
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Supabase PostgREST 로 차량/기록을 읽고 쓴다 (iOS VaultStore 대응).
 * 익명 세션 토큰(Session.token())으로 접근 → owner_id(auth.uid()) 기준 RLS 격리.
 *
 * 조회 함수는 실패하면 null을 돌려준다. 빈 목록(진짜로 없음)과 실패(네트워크·세션 문제)를 구분해야
 * 화면이 "첫 차량 등록"으로 잘못 넘어가지 않는다. 세션 토큰이 없으면 공개 키로 조회하지 않고 실패로 본다
 * (공개 키로는 RLS 때문에 항상 빈 목록이 와서 기록이 사라진 것처럼 보인다).
 */
class VaultRepository {

    /** PATCH 본문에서 null 필드를 빼기 위한 직렬화기 */
    private val patchJson = Json { ignoreUnknownKeys = true; explicitNulls = false }

    private suspend fun rawGet(path: String, query: List<Pair<String, String>>): String? {
        val token = Session.token() ?: return null
        val resp = Net.client.get("${Config.SUPABASE_URL}/$path") {
            headers {
                append("apikey", Config.SUPABASE_ANON_KEY)
                append("Authorization", "Bearer $token")
            }
            query.forEach { (k, v) -> parameter(k, v) }
        }
        return if (resp.status.isSuccess()) resp.bodyAsText() else null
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

    /** 내 차량 목록. 실패하면 null (빈 목록 = 정말 차량 없음 → 첫 차량 등록). */
    suspend fun vehicles(): List<Vehicle>? = runCatching {
        val body = rawGet("rest/v1/vehicles", listOf("select" to "*", "order" to "created_at"))
            ?: return null
        Net.json.decodeFromString<List<Vehicle>>(body)
    }.getOrNull()

    /** 최근 기록 300건. 실패하면 null. */
    suspend fun records(vehicleId: String): List<VaultRecord>? = runCatching {
        val body = rawGet(
            "rest/v1/records",
            listOf(
                "select" to "*",
                "vehicle_id" to "eq.$vehicleId",
                "order" to "occurred_at.desc",
                "limit" to "300",
            )
        ) ?: return null
        Net.json.decodeFromString<List<VaultRecord>>(body)
    }.getOrNull()

    /** 한 해 기록 전체 (결산용) — 1,000건씩 페이지를 넘긴다. 실패하면 null. */
    suspend fun records(vehicleId: String, year: Int): List<VaultRecord>? = runCatching {
        val zone = ZoneId.systemDefault()
        val from = LocalDateTime.of(year, 1, 1, 0, 0).atZone(zone).toOffsetDateTime().toString()
        val to = LocalDateTime.of(year + 1, 1, 1, 0, 0).atZone(zone).toOffsetDateTime().toString()
        val pageSize = 1000
        val out = mutableListOf<VaultRecord>()
        var offset = 0
        while (offset < 20_000) {
            val body = rawGet(
                "rest/v1/records",
                listOf(
                    "select" to "*",
                    "vehicle_id" to "eq.$vehicleId",
                    "occurred_at" to "gte.$from",
                    "and" to "(occurred_at.lt.$to)",
                    "order" to "occurred_at.asc",
                    "limit" to "$pageSize",
                    "offset" to "$offset",
                )
            ) ?: return null
            val page = Net.json.decodeFromString<List<VaultRecord>>(body)
            out += page
            if (page.size < pageSize) break
            offset += pageSize
        }
        out
    }.getOrNull()

    suspend fun addVehicle(v: NewVehicle): Boolean =
        runCatching { rawPost("rest/v1/vehicles", v) }.getOrDefault(false)

    /** 차량 정보 수정 (null 필드는 보내지 않음). */
    suspend fun updateVehicle(id: String, u: VehicleUpdate): Boolean = runCatching {
        val token = Session.token() ?: return false
        val resp = Net.client.patch("${Config.SUPABASE_URL}/rest/v1/vehicles") {
            headers {
                append("apikey", Config.SUPABASE_ANON_KEY)
                append("Authorization", "Bearer $token")
                append("Prefer", "return=minimal")
            }
            parameter("id", "eq.$id")
            contentType(ContentType.Application.Json)
            setBody(patchJson.encodeToString(VehicleUpdate.serializer(), u))
        }
        resp.status.isSuccess()
    }.getOrDefault(false)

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
