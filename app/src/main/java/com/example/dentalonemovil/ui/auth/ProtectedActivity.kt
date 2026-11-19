package com.example.dentalonemovil.ui.auth

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import com.example.dentalonemovil.data.auth.session

abstract class ProtectedActivity : AppCompatActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val expiryCheck = Runnable { enforceSession() }

    override fun onCreate(savedInstanceState: Bundle?) {
        val authenticated = session.accountId() != null
        super.onCreate(if (authenticated) savedInstanceState else null)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (!authenticated) returnToLogin()
    }

    override fun onResume() {
        super.onResume()
        enforceSession()
    }

    override fun onPause() {
        handler.removeCallbacks(expiryCheck)
        super.onPause()
    }

    private fun enforceSession() {
        if (isFinishing) return
        val remaining = session.remainingMillis()
        if (remaining == 0L) returnToLogin()
        else handler.postDelayed(expiryCheck, remaining)
    }

    protected fun returnToLogin() {
        session.clear()
        startActivity(Intent(this, LoginActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }
}
