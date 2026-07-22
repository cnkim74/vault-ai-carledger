package com.cnkim74.wheelet.data

import android.content.Context
import android.content.SharedPreferences
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.Serializable

/**
 * 소비자(개인) 데이터 격리를 위한 익명 세션 — iOS ConsumerSession 대응.
 * 첫 실행 시 Supabase 익명 로그인 → 기기별 고유 owner_id(auth.uid()) 확보.
 * vehicles/records는 이 토큰으로 접근되어 owner_id 기준으로 자동 격리된다.
 * (owner_id 컬럼 기본값이 auth.uid() 이므로 insert 시 별도로 보낼 필요 없음)
 */
object Session {
    private lateinit var prefs: SharedPreferences

    var uid: String? = null
        private set
    private var accessToken: String? = null
    private var refreshToken: String? = null
    private var expiresAtSec: Long = 0

    /** 앱 시작 시 1회 (동기) — 저장된 세션 복원. */
    fun init(ctx: Context) {
        prefs = ctx.applicationContext.getSharedPreferences("wheelet.session", Context.MODE_PRIVATE)
        uid = prefs.getString("uid", null)
        accessToken = prefs.getString("access", null)
        refreshToken = prefs.getString("refresh", null)
        expiresAtSec = prefs.getLong("expires", 0)
    }

    /** 세션 없으면 익명 로그인, 있으면 유효 토큰 확보. */
    suspend fun start() {
        if (refreshToken == null) signInAnonymously() else token()
    }

    /** 유효한 액세스 토큰 (만료 임박 시 갱신, 세션 없으면 익명 로그인). */
    suspend fun token(): String? {
        val now = System.currentTimeMillis() / 1000
        if (refreshToken != null && expiresAtSec - now < 60) refresh()
        if (accessToken == null && refreshToken == null) signInAnonymously()
        return accessToken
    }

    @Serializable
    private data class SessionResp(
        val access_token: String? = null,
        val refresh_token: String? = null,
        val expires_in: Long? = null,
        val user: UserObj? = null,
    )

    @Serializable
    private data class UserObj(val id: String? = null)

    private suspend fun signInAnonymously() {
        runCatching {
            val resp = Net.client.post("${Config.SUPABASE_URL}/auth/v1/signup") {
                headers { append("apikey", Config.SUPABASE_ANON_KEY) }
                contentType(ContentType.Application.Json)
                setBody(emptyMap<String, String>())   // 직렬화되어 {} 전송
            }
            if (resp.status.isSuccess()) apply(Net.json.decodeFromString(resp.bodyAsText()))
        }
    }

    private suspend fun refresh() {
        val rt = refreshToken ?: return
        runCatching {
            val resp = Net.client.post("${Config.SUPABASE_URL}/auth/v1/token?grant_type=refresh_token") {
                headers { append("apikey", Config.SUPABASE_ANON_KEY) }
                contentType(ContentType.Application.Json)
                setBody(mapOf("refresh_token" to rt))
            }
            if (resp.status.isSuccess()) apply(Net.json.decodeFromString(resp.bodyAsText()))
            else signInAnonymously()   // refresh 실패 → 새 익명 세션
        }.onFailure { signInAnonymously() }
    }

    private fun apply(s: SessionResp) {
        val at = s.access_token ?: return
        accessToken = at
        refreshToken = s.refresh_token ?: refreshToken
        uid = s.user?.id ?: uid
        expiresAtSec = System.currentTimeMillis() / 1000 + (s.expires_in ?: 3600)
        prefs.edit()
            .putString("access", accessToken)
            .putString("refresh", refreshToken)
            .putString("uid", uid)
            .putLong("expires", expiresAtSec)
            .apply()
    }
}
