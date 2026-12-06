package ir.nexa.messenger.security

import org.junit.Assert.*
import org.junit.Test
import javax.crypto.AEADBadTagException

class PeerSessionCryptoTest {
    @Test
    fun bothPeersDeriveSameKeyAndAuthenticateBeforeUse() {
        val aliceKeys = PeerSessionCrypto.createEphemeralKeyPair()
        val bobKeys = PeerSessionCrypto.createEphemeralKeyPair()
        val alice = PeerSessionCrypto.establish(aliceKeys, bobKeys.public.encoded)
        val bob = PeerSessionCrypto.establish(bobKeys, aliceKeys.public.encoded)

        assertEquals(alice.verificationCode(), bob.verificationCode())
        try {
            alice.encrypt("blocked".toByteArray(), byteArrayOf())
            fail("Messages must remain blocked before peer verification")
        } catch (_: IllegalStateException) {
            // Expected.
        }
        assertFalse(alice.confirmPeerVerification("000000000000"))
        assertTrue(alice.confirmPeerVerification(bob.verificationCode()))
        assertTrue(bob.confirmPeerVerification(alice.verificationCode()))

        val message = "NEXA آفلاین".toByteArray(Charsets.UTF_8)
        val aad = "conversation-1".toByteArray(Charsets.UTF_8)
        val envelope = alice.encrypt(message, aad)
        assertArrayEquals(message, bob.decrypt(envelope, aad))
    }

    @Test
    fun associatedDataAndCiphertextAreAuthenticated() {
        val leftKeys = PeerSessionCrypto.createEphemeralKeyPair()
        val rightKeys = PeerSessionCrypto.createEphemeralKeyPair()
        val left = PeerSessionCrypto.establish(leftKeys, rightKeys.public.encoded)
        val right = PeerSessionCrypto.establish(rightKeys, leftKeys.public.encoded)
        val code = left.verificationCode()
        assertTrue(left.confirmPeerVerification(code))
        assertTrue(right.confirmPeerVerification(code))
        val envelope = left.encrypt(byteArrayOf(1, 2, 3), "thread-a".toByteArray())

        try {
            right.decrypt(envelope, "thread-b".toByteArray())
            fail("Different associated data must fail authentication")
        } catch (_: AEADBadTagException) {
            // Expected: AES-GCM authenticates both data and associated metadata.
        }

        val modified = envelope.copy(ciphertext = envelope.ciphertext.clone().also { it[0] = (it[0].toInt() xor 1).toByte() })
        try {
            right.decrypt(modified, "thread-a".toByteArray())
            fail("Tampered ciphertext must fail authentication")
        } catch (_: AEADBadTagException) {
            // Expected.
        }
    }
}
