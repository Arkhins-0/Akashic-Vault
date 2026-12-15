package com.arkhins.akashic.sync

/**
 * libsodium's crypto_box_seal, which GitHub asks for when a secret is set through its API: the
 * value is encrypted to the repo's public key with a throwaway key pair, so only GitHub can read it.
 */
expect object SealedBox {
    /** [recipientPublicKey] is a 32-byte X25519 key. Returns ephemeral key (32) || tag (16) || ciphertext. */
    fun seal(message: ByteArray, recipientPublicKey: ByteArray): ByteArray
}
