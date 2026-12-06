package ir.nexa.messenger.security

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Ephemeral P-256 ECDH + HKDF-SHA-256 + AES-256-GCM for an in-memory peer session. */
class PeerSessionCrypto private constructor(
    private val aesKey: ByteArray
) {
    data class Envelope(val nonce: ByteArray, val ciphertext: ByteArray)

    @Volatile
    private var peerVerified: Boolean = false

    val isPeerVerified: Boolean get() = peerVerified

    /** Call only after users compare the same verification code on both devices. */
    fun confirmPeerVerification(codeShownOnOtherDevice: String): Boolean {
        val expected = verificationCode()
        val supplied = codeShownOnOtherDevice.filterNot(Char::isWhitespace).uppercase()
        val matches = MessageDigest.isEqual(
            expected.toByteArray(Charsets.US_ASCII),
            supplied.toByteArray(Charsets.US_ASCII)
        )
        peerVerified = matches
        return matches
    }

    fun encrypt(plainText: ByteArray, associatedData: ByteArray): Envelope {
        check(peerVerified) { "Peer identity must be verified before sending messages" }
        val nonce = ByteArray(GCM_NONCE_BYTES).also(secureRandom::nextBytes)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        cipher.updateAAD(associatedData)
        return Envelope(nonce, cipher.doFinal(plainText))
    }

    fun decrypt(envelope: Envelope, associatedData: ByteArray): ByteArray {
        check(peerVerified) { "Peer identity must be verified before decrypting messages" }
        require(envelope.nonce.size == GCM_NONCE_BYTES) { "Invalid AES-GCM nonce length" }
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(aesKey, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, envelope.nonce)
        )
        cipher.updateAAD(associatedData)
        return cipher.doFinal(envelope.ciphertext)
    }

    /** Short authentication string. Compare it on both devices before sending private messages. */
    fun verificationCode(): String = sha256(aesKey).take(6).joinToString("") {
        "%02X".format(it.toInt() and 0xFF)
    }

    fun clear() {
        peerVerified = false
        aesKey.fill(0)
    }

    companion object {
        private const val CURVE = "secp256r1"
        private const val AGREEMENT = "ECDH"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val GCM_NONCE_BYTES = 12
        private const val GCM_TAG_BITS = 128
        private const val KEY_LENGTH_BYTES = 32
        private val secureRandom = SecureRandom()

        fun createEphemeralKeyPair(): KeyPair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec(CURVE), secureRandom)
        }.generateKeyPair()

        fun establish(
            localKeyPair: KeyPair,
            remotePublicKeyEncoded: ByteArray
        ): PeerSessionCrypto {
            require(remotePublicKeyEncoded.size in 64..512) { "Invalid peer public key size" }
            val remotePublicKey: PublicKey = KeyFactory.getInstance("EC")
                .generatePublic(X509EncodedKeySpec(remotePublicKeyEncoded))

            val agreement = KeyAgreement.getInstance(AGREEMENT)
            agreement.init(localKeyPair.private)
            agreement.doPhase(remotePublicKey, true)
            val sharedSecret = agreement.generateSecret()

            val localPublic = localKeyPair.public.encoded
            val orderedKeys = listOf(localPublic, remotePublicKeyEncoded).sortedWith(::compareUnsigned)
            val salt = sha256(orderedKeys[0] + orderedKeys[1])
            val derived = hkdfSha256(
                inputKeyMaterial = sharedSecret,
                salt = salt,
                info = "NEXA peer session v1".toByteArray(Charsets.UTF_8),
                outputLength = KEY_LENGTH_BYTES
            )
            sharedSecret.fill(0)
            return PeerSessionCrypto(derived)
        }

        private fun compareUnsigned(a: ByteArray, b: ByteArray): Int {
            val limit = minOf(a.size, b.size)
            for (index in 0 until limit) {
                val left = a[index].toInt() and 0xFF
                val right = b[index].toInt() and 0xFF
                if (left != right) return left.compareTo(right)
            }
            return a.size.compareTo(b.size)
        }

        private fun hkdfSha256(
            inputKeyMaterial: ByteArray,
            salt: ByteArray,
            info: ByteArray,
            outputLength: Int
        ): ByteArray {
            val prk = hmacSha256(salt, inputKeyMaterial)
            val output = ByteArray(outputLength)
            var previous = ByteArray(0)
            var offset = 0
            var counter = 1
            while (offset < outputLength) {
                val blockInput = previous + info + byteArrayOf(counter.toByte())
                previous = hmacSha256(prk, blockInput)
                val take = minOf(previous.size, outputLength - offset)
                previous.copyInto(output, offset, 0, take)
                offset += take
                counter++
            }
            prk.fill(0)
            previous.fill(0)
            return output
        }

        private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(key, "HmacSHA256"))
            return mac.doFinal(data)
        }

        private fun sha256(input: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(input)
    }
}
