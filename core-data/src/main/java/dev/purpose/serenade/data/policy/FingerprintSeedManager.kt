package dev.purpose.serenade.data.policy

import java.security.SecureRandom

/**
 * Session-scoped deterministic seed provider for Canvas/Audio/WebGL noise
 * (modeled after `duckduckgo-android/fingerprint-protection/.../FingerprintProtectionSeedManager.kt`).
 *
 * Keeps noise consistent within a single session so pages reading back their own pixels
 * remain unbroken, while rotating across sessions to defeat cross-session fingerprinting.
 */
class FingerprintSeedManager {
    private val random = SecureRandom()

    @Volatile
    private var sessionSeed: Long = random.nextLong()

    fun currentSeed(): Long = sessionSeed

    fun rotateSeed(): Long {
        val next = random.nextLong()
        sessionSeed = next
        return next
    }
}
