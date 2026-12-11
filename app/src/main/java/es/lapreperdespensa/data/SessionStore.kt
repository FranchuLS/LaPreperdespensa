package es.lapreperdespensa.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.sessionDataStore by preferencesDataStore("session")

class SessionStore(private val context: Context, private val repository: InventoryRepository) {
    private val sessionKey = stringPreferencesKey("member_name")
    val activeName: Flow<String?> = context.sessionDataStore.data.map { it[sessionKey] }

    suspend fun register(name: String, pin: String, loginAfter: Boolean = true): Member {
        require(name.trim().length >= 2 && pin.length in 4..8 && pin.all(Char::isDigit))
        require(repository.memberByName(name) == null) { "Ya existe ese miembro" }
        val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val pinHash = withContext(Dispatchers.Default) { hash(pin, salt) }
        val member = Member(UUID.randomUUID().toString(), name.trim(), Base64.getEncoder().encodeToString(salt), pinHash)
        repository.register(member)
        if (loginAfter) context.sessionDataStore.edit { it[sessionKey] = member.name }
        return member
    }

    /** Client chooses only a PIN; the member ID and name came from the central. */
    suspend fun registerPaired(identity: PairingResult, pin: String): Member {
        require(identity.memberId.isNotBlank() && identity.memberName.trim().length >= 2 &&
            pin.length in 4..8 && pin.all(Char::isDigit))
        require(repository.memberByName(identity.memberName) == null)
        val salt = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val pinHash = withContext(Dispatchers.Default) { hash(pin, salt) }
        val member = Member(identity.memberId, identity.memberName.trim(),
            Base64.getEncoder().encodeToString(salt), pinHash)
        repository.register(member)
        context.sessionDataStore.edit { it[sessionKey] = member.name }
        return member
    }

    suspend fun registerRemoteMember(name: String, settings: SyncSettings): Member {
        require(settings.configuration.first().role == "central")
        val trimmed = name.trim()
        require(trimmed.length >= 2 && repository.memberByName(trimmed) == null)
        // Empty hash is deliberately impossible to log in with on the central.
        // The member sets a different, private PIN on their own phone.
        return Member(UUID.randomUUID().toString(), trimmed, "", "").also { repository.register(it) }
    }

    suspend fun login(name: String, pin: String): Member? {
        val member = repository.memberByName(name) ?: return null
        if (member.salt.isBlank() || member.pinHash.isBlank()) return null
        val expected = Base64.getDecoder().decode(member.pinHash)
        val actual = withContext(Dispatchers.Default) {
            Base64.getDecoder().decode(hash(pin, Base64.getDecoder().decode(member.salt)))
        }
        if (!MessageDigest.isEqual(expected, actual)) return null
        context.sessionDataStore.edit { it[sessionKey] = member.name }
        return member
    }

    suspend fun logout() { context.sessionDataStore.edit { it.remove(sessionKey) } }

    // PIN local doméstico, no autenticación de servidor. PBKDF2 evita almacenar el PIN en claro.
    private fun hash(pin: String, salt: ByteArray): String {
        val spec = javax.crypto.spec.PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return try {
            Base64.getEncoder().encodeToString(
                javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            )
        } finally { spec.clearPassword() }
    }
}
