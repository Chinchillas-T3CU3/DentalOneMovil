package com.example.dentalonemovil.data.auth

internal data class SessionUser(
    val userId: String,
    val token: String,
    val nombre: String = "",
    val email: String = "",
    val numcel: String? = null,
    val patientType: String? = null,
    val canPayAtClinic: Boolean = false,
)

/** La sesión pertenece al proceso (solo en memoria) y se mide con un reloj monotónico. */
internal class SessionStore(private val elapsedMillis: () -> Long) {
    private data class Session(val user: SessionUser, val deadline: Long)
    private var session: Session? = null

    fun start(
        accountId: String,
        token: String,
        validForMillis: Long,
        nombre: String = "",
        email: String = "",
        numcel: String? = null,
        patientType: String? = null,
        canPayAtClinic: Boolean = false,
    ) {
        require(accountId.matches(Regex("[0-9a-fA-F]{24}")))
        require(token.isNotBlank())
        require(validForMillis in 1..MAX_SESSION_MILLIS)
        session = Session(
            user = SessionUser(
                userId = accountId.lowercase(),
                token = token,
                nombre = nombre.trim(),
                email = email.trim(),
                numcel = numcel?.trim()?.takeIf { it.isNotEmpty() },
                patientType = patientType?.trim()?.takeIf { it.isNotEmpty() },
                canPayAtClinic = canPayAtClinic,
            ),
            deadline = elapsedMillis() + validForMillis,
        )
    }

    fun start(account: LoginAccount) {
        start(
            accountId = account.id,
            token = account.token,
            validForMillis = account.validForMillis,
            nombre = account.nombre,
            email = account.email,
            numcel = account.numcel,
            patientType = account.patientType,
            canPayAtClinic = account.canPayAtClinic,
        )
    }

    fun updateNumcel(phone: String) {
        val current = active() ?: return
        val normalized = phone.trim().takeIf { it.isNotEmpty() } ?: return
        session = current.copy(user = current.user.copy(numcel = normalized))
    }

    fun user(): SessionUser? = active()?.user

    fun accountId(): String? = active()?.user?.userId

    fun userId(): String? = active()?.user?.userId

    fun token(): String? = active()?.user?.token

    fun nombre(): String? = active()?.user?.nombre

    fun patientName(): String? = active()?.user?.nombre

    fun email(): String? = active()?.user?.email

    fun numcel(): String? = active()?.user?.numcel

    fun patientType(): String? = active()?.user?.patientType

    fun canPayAtClinic(): Boolean = active()?.user?.canPayAtClinic ?: false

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
