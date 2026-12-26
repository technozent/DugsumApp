package com.dug.sun

import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SplashActivity : BaseActivity() {

    private val splashDelayMs = 2000L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        lifecycleScope.launch {
            delay(splashDelayMs)
            if (!isFinishing && !isDestroyed) {
                val sessionManager = SessionManager(this@SplashActivity)
                val targetActivity = if (sessionManager.isLoggedIn()) {
                    MainActivity::class.java
                } else {
                    MainActivity::class.java
                }
                startActivity(Intent(this@SplashActivity, targetActivity))
                finish()
            }
        }
    }
}