package com.cnkim74.wheelet.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.google.android.gms.auth.blockstore.Blockstore
import com.google.android.gms.auth.blockstore.BlockstoreClient
import com.google.android.gms.auth.blockstore.RetrieveBytesRequest
import com.google.android.gms.auth.blockstore.StoreBytesData
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable

/**
 * 소비자(개인) 데이터 격리를 위한 익명 세션 — iOS ConsumerSession 대응.
 * 첫 실행 시 Supabase 익명 로그인 → 기기별 고유 owner_id(auth.uid()) 확보.
 * vehicles/records는 이 토큰으로 접근되어 owner_id 기준으로 격리된다.
 *
 * 기록과의 연결을 잃지 않기 위한 규칙 (iOS b87408e와 같은 원칙):
 * - 새 익명 계정은 서버가 refresh 토큰을 거부했을 때(400/401/403)만 만든다.
 *   네트워크 오류·429·5xx에서는 기존 토큰을 지키고 다음에 다시 시도한다.
 * - refresh 토큰은 쓸 때마다 바뀌므로(Supabase 회전) 갱신은 한 번에 하나만 한다(Mutex).
 * - 앱을 지웠다 다시 설치하면 SharedPreferences가 사라진다. 최신 refresh 토큰을 Google Play 서비스의
 *   Block Store에도 넣어 두고, 저장된 세션이 없을 때 거기서 되찾는다.
 *   (자동 백업에서는 세션 파일을 뺀다: 하루 전 백업의 refresh 토큰은 이미 교체돼 서버가 거부한다.)
 */
object Session {
    private const val TAG = "Session"
    private const val BLOCKSTORE_KEY = "carage.session.refresh"

    private lateinit var prefs: SharedPreferences
    private var blockstore: BlockstoreClient? = null
    private val lock = Mutex()

    var uid: String? = null
        private set
    private var accessToken: String? = null
    private var refreshToken: String? = null
    private var expiresAtSec: Long = 0
    private var triedBlockstore = false

    /** Block Store에서 세션을 되찾았는지 (진단·안내용). */
    var restoredFromBlockstore = false
        private set

    /** 앱 시작 시 1회 (동기) — 저장된 세션 복원. */
    fun init(ctx: Context) {
        if (::prefs.isInitialized) return
        prefs = ctx.applicationContext.getSharedPreferences("wheelet.session", Context.MODE_PRIVATE)
        blockstore = runCatching { Blockstore.getClient(ctx.applicationContext) }.getOrNull()
        uid = prefs.getString("uid", null)
        accessToken = prefs.getString("access", null)
        refreshToken = prefs.getString("refresh", null)
        expiresAtSec = prefs.getLong("expires", 0)
        // 이전 버전(1.0)에서 쓰던 세션도 Block Store에 한 번 넣어 둔다.
        if (refreshToken != null) saveToBlockstore()
    }

    /** 세션 없으면 (Block Store 확인 후) 익명 로그인, 있으면 유효 토큰 확보. */
    suspend fun start() {
        token()
    }

    /**
     * 유효한 액세스 토큰. 액세스 토큰이 없거나 만료가 임박하면 refresh로 갱신하고,
     * 세션이 전혀 없을 때만 익명 로그인한다. 네트워크가 안 되면 null일 수 있다.
     */
    suspend fun token(): String? = lock.withLock {
        if (refreshToken == null) restoreFromBlockstore()
        val now = System.currentTimeMillis() / 1000
        if (refreshToken != null && (accessToken == null || expiresAtSec - now < 60)) refresh()
        if (accessToken == null && refreshToken == null) signInAnonymously()
        accessToken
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

    @Serializable
    private data class Saved(val refresh: String, val uid: String? = null)

    /** 재설치 등으로 저장된 세션이 없을 때 Block Store에서 최신 refresh 토큰을 찾는다 (실행당 1회). */
    private suspend fun restoreFromBlockstore() {
        if (triedBlockstore) return
        triedBlockstore = true
        val client = blockstore ?: return
        val bytes = runCatching {
            withTimeoutOrNull(5_000) {
                val req = RetrieveBytesRequest.Builder().setKeys(listOf(BLOCKSTORE_KEY)).build()
                client.retrieveBytes(req).await().blockstoreDataMap[BLOCKSTORE_KEY]?.bytes
            }
        }.onFailure { Log.w(TAG, "blockstore retrieve failed: ${it.javaClass.simpleName}") }.getOrNull()
        val saved = bytes?.let { runCatching { Net.json.decodeFromString<Saved>(it.decodeToString()) }.getOrNull() }
            ?: return
        refreshToken = saved.refresh
        uid = saved.uid ?: uid
        accessToken = null
        expiresAtSec = 0
        restoredFromBlockstore = true
        Log.i(TAG, "session restored from blockstore")
    }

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
        val resp = runCatching {
            Net.client.post("${Config.SUPABASE_URL}/auth/v1/token?grant_type=refresh_token") {
                headers { append("apikey", Config.SUPABASE_ANON_KEY) }
                contentType(ContentType.Application.Json)
                setBody(mapOf("refresh_token" to rt))
            }
        }.getOrNull() ?: return   // 네트워크 오류: 기존 토큰을 지키고 다음에 다시 시도

        when {
            resp.status.isSuccess() ->
                runCatching { apply(Net.json.decodeFromString(resp.bodyAsText())) }
            resp.status.value in listOf(400, 401, 403) -> {
                // 서버가 refresh 토큰을 거부 → 이 토큰으로는 기존 계정에 다시 들어갈 수 없다.
                Log.w(TAG, "refresh rejected (${resp.status.value}); starting new anonymous session")
                clear()
                signInAnonymously()
            }
            else -> Unit   // 429·5xx 등: 일시적 오류로 보고 토큰 유지
        }
    }

    private fun clear() {
        accessToken = null
        refreshToken = null
        expiresAtSec = 0
        prefs.edit().remove("access").remove("refresh").remove("expires").apply()
    }

    private fun apply(s: SessionResp) {
        val at = s.access_token ?: return
        accessToken = at
        refreshToken = s.refresh_token ?: refreshToken
        uid = s.user?.id ?: uid
        expiresAtSec = System.currentTimeMillis() / 1000 + (s.expires_in ?: 3600)
        // refresh 토큰이 바뀌는 즉시 디스크에 쓴다 (commit: 앱이 곧 종료돼도 남도록)
        prefs.edit()
            .putString("access", accessToken)
            .putString("refresh", refreshToken)
            .putString("uid", uid)
            .putLong("expires", expiresAtSec)
            .commit()
        saveToBlockstore()
    }

    private fun saveToBlockstore() {
        val client = blockstore ?: return
        val rt = refreshToken ?: return
        val bytes = Net.json.encodeToString(Saved.serializer(), Saved(rt, uid)).encodeToByteArray()
        runCatching {
            val data = StoreBytesData.Builder()
                .setKey(BLOCKSTORE_KEY)
                .setBytes(bytes)
                .setShouldBackupToCloud(true)   // 종단 간 암호화가 가능한 기기에서만 클라우드에도 백업됨
                .build()
            client.storeBytes(data)
                .addOnFailureListener { Log.w(TAG, "blockstore store failed: ${it.javaClass.simpleName}") }
        }
    }
}
