package com.example.dentalonemovil.data.auth

/** La sesión pertenece al proceso y se mide con un reloj monotónico. */
internal class SessionStore(private val elapsedMillis: () -> Long) {
    private data class Session(
        val accountId: String,
        val token: String,
        val email: String,
        val patientName: String,
        val deadline: Long
    )
    private var session: Session? = null

    fun start(
        accountId: String,
        token: String = "",
        email: String = "",
        patientName: String = "",
        validForMillis: Long
    ) {
        require(accountId.matches(Regex("[0-9a-fA-F]{24}")))
        require(validForMillis in 1..MAX_SESSION_MILLIS)
        session = Session(accountId.lowercase(), token, email, patientName, elapsedMillis() + validForMillis)
    }

    fun accountId(): String? = active()?.accountId

    fun token(): String? = active()?.token

    fun email(): String? = active()?.email

    fun patientName(): String? = active()?.patientName

    fun remainingMillis(): Long = active()?.let { (it.deadline - elapsedMillis()).coerceAtLeast(0) } ?: 0

    fun clear() { session = null }

    private fun active(): Session? {
        val current = session ?: return null
        if (elapsedMillis() >= current.deadline) {
            clear()
            return null
        }
        return current
    }

    companion object {
        const val MAX_SESSION_MILLIS = 3_600_000L
    }
}
