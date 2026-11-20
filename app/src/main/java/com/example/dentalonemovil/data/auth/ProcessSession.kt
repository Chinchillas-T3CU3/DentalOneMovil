package com.example.dentalonemovil.data.auth

import android.os.SystemClock

internal val session = SessionStore(SystemClock::elapsedRealtime)
