package com.cnkim74.wheelet

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.cnkim74.wheelet.data.Billing
import com.cnkim74.wheelet.data.Session
import com.cnkim74.wheelet.data.TeslaState
import com.cnkim74.wheelet.ui.RootScreen
import com.cnkim74.wheelet.ui.theme.BgTop
import com.cnkim74.wheelet.ui.theme.WheeletTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 디버그 빌드 전용 샘플 모드 (--es sample 1). 릴리스 빌드에서는 무시된다.
        if (BuildConfig.DEBUG && intent?.getStringExtra("sample") == "1") {
            com.cnkim74.wheelet.data.SampleData.enabled = true
        }
        Session.init(applicationContext)   // 저장된 익명 세션 복원 (네트워크는 VM에서)
        Billing.start(applicationContext)  // Play Billing 연결 + 구독 상품/보유상태 조회
        handleDeepLink(intent)
        enableEdgeToEdge()
        setContent {
            WheeletTheme {
                Surface(
                    color = BgTop,
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing),
                ) {
                    RootScreen()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleDeepLink(intent)
    }

    /** vault://tesla?ok=1 콜백 → 연결 성공 표시. (토큰은 edge function이 이미 저장) */
    private fun handleDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "vault" && data.host == "tesla") {
            TeslaState.connected = data.getQueryParameter("ok") == "1"
        }
    }
}
