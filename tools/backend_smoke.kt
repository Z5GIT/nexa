import ir.nexa.messenger.security.PeerSessionCrypto
import ir.nexa.messenger.transport.protocol.FrameCodec
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import javax.crypto.AEADBadTagException

fun main() {
    val aKeys = PeerSessionCrypto.createEphemeralKeyPair()
    val bKeys = PeerSessionCrypto.createEphemeralKeyPair()
    val a = PeerSessionCrypto.establish(aKeys, bKeys.public.encoded)
    val b = PeerSessionCrypto.establish(bKeys, aKeys.public.encoded)
    check(a.verificationCode() == b.verificationCode()) { "ECDH session keys differ" }
    check(runCatching { a.encrypt("blocked".toByteArray(), byteArrayOf()) }.isFailure) {
        "Encryption must remain disabled before manual verification"
    }
    check(!a.confirmPeerVerification("000000000000")) { "Invalid verification code was accepted" }
    check(a.confirmPeerVerification(b.verificationCode()))
    check(b.confirmPeerVerification(a.verificationCode()))
    val plaintext = "NEXA offline Persian message".toByteArray()
    val aad = "same-conversation".toByteArray()
    val encrypted = a.encrypt(plaintext, aad)
    check(b.decrypt(encrypted, aad).contentEquals(plaintext)) { "AES-GCM round-trip failed" }
    try {
        b.decrypt(encrypted, "wrong-conversation".toByteArray())
        error("AES-GCM accepted invalid associated data")
    } catch (_: AEADBadTagException) {
        // Expected authentication rejection.
    }
    val tampered = encrypted.copy(ciphertext = encrypted.ciphertext.clone().also {
        it[0] = (it[0].toInt() xor 1).toByte()
    })
    check(runCatching { b.decrypt(tampered, aad) }.exceptionOrNull() is AEADBadTagException) {
        "AES-GCM accepted modified ciphertext"
    }

    val bytes = ByteArrayOutputStream()
    FrameCodec.writeFrame(bytes, "one".toByteArray())
    FrameCodec.writeFrame(bytes, "two".toByteArray())
    val input = ByteArrayInputStream(bytes.toByteArray())
    check(FrameCodec.readFrame(input).decodeToString() == "one")
    check(FrameCodec.readFrame(input).decodeToString() == "two")

    val tooLargeLength = ByteArrayOutputStream().also {
        DataOutputStream(it).writeInt(FrameCodec.MAX_FRAME_BYTES + 1)
    }
    val rejected = runCatching { FrameCodec.readFrame(ByteArrayInputStream(tooLargeLength.toByteArray())) }.isFailure
    check(rejected) { "Frame size guard did not reject an oversized frame" }

    println("PASS ECDH key agreement and shared verification code")
    println("PASS Manual peer verification gate and invalid-code rejection")
    println("PASS AES-GCM authenticated message round-trip")
    println("PASS AES-GCM rejects wrong associated data and modified ciphertext")
    println("PASS Length-prefixed multi-frame transport")
    println("PASS Oversized frame rejection")
}
