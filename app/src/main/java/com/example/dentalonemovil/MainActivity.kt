package com.example.dentalonemovil

import android.os.Bundle
import androidx.fragment.app.Fragment
import com.example.dentalonemovil.databinding.ActivityMainBinding
import com.example.dentalonemovil.ui.appointments.AppointmentsFragment
import com.example.dentalonemovil.ui.applySystemBarsPadding
import com.example.dentalonemovil.ui.enableLightEdgeToEdge
import com.example.dentalonemovil.ui.payments.PaymentsFragment
import com.example.dentalonemovil.ui.auth.ProtectedActivity

/** Pantalla principal con los dos módulos: Citas y Pagos. */
class MainActivity : ProtectedActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isFinishing) return
        enableLightEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarsPadding()
        binding.signOut.setOnClickListener { returnToLogin() }

        binding.bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_appointments -> show(AppointmentsFragment())
                R.id.nav_payments -> show(PaymentsFragment())
                else -> return@setOnItemSelectedListener false
            }
            true
        }
        // Tocar la pestaña que ya está abierta no la vuelve a crear.
        binding.bottomNav.setOnItemReselectedListener { }

        if (savedInstanceState == null) {
            show(AppointmentsFragment())
        }
    }

    private fun show(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
    }
}
