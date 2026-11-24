package com.example.dentalonemovil.ui.auth

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import com.example.dentalonemovil.MainActivity
import com.example.dentalonemovil.R
import com.example.dentalonemovil.data.auth.AuthClient
import com.example.dentalonemovil.data.auth.LoginRejected
import com.example.dentalonemovil.data.auth.session
import com.example.dentalonemovil.databinding.ActivityLoginBinding
import com.example.dentalonemovil.ui.applySystemBarsPadding
import com.example.dentalonemovil.ui.enableLightEdgeToEdge
import java.util.concurrent.Executors

class LoginActivity : AppCompatActivity() {
    private lateinit var binding: ActivityLoginBinding
    private val executor = Executors.newSingleThreadExecutor()
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (session.accountId() != null) {
            openHome()
            return
        }
        enableLightEdgeToEdge()
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarsPadding()
        binding.signIn.setOnClickListener { signIn() }
    }

    private fun signIn() {
        if (busy) return
        val email = binding.email.text.toString().trim()
        val password = binding.password.text.toString()
        if (email.length > 254 || !Patterns.EMAIL_ADDRESS.matcher(email).matches()
            || password.isBlank() || password.length > 1024) {
            binding.status.setText(R.string.login_invalid_input)
            return
        }
        busy = true
        binding.signIn.isEnabled = false
        binding.password.text?.clear()
        binding.status.setText(R.string.login_working)

        executor.execute {
            val result = runCatching { AuthClient().login(email, password) }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                result.onSuccess {
                    session.start(it.id, it.token, it.email, it.name, it.validForMillis)
                    openHome()
                }.onFailure {
                    binding.status.setText(when {
                        it is LoginRejected && it.throttled -> R.string.login_throttled
                        it is LoginRejected -> R.string.login_rejected
                        else -> R.string.login_connection_error
                    })
                    busy = false
                    binding.signIn.isEnabled = true
                }
            }
        }
    }

    private fun openHome() {
        startActivity(Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        finish()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }
}
