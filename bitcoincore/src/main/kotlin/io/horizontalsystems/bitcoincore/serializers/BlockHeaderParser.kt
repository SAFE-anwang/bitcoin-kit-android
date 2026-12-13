package io.horizontalsystems.bitcoincore.serializers

import io.horizontalsystems.bitcoincore.core.IHasher
import io.horizontalsystems.bitcoincore.io.BitcoinInputMarkable
import io.horizontalsystems.bitcoincore.storage.BlockHeader

class BlockHeaderParser(private val hasher: IHasher) {

    fun parse(input: BitcoinInputMarkable): BlockHeader {
        input.mark()
        // Always hash the first 80 bytes; only Dogecoin auxpow needs the rest of the payload.
        val payload = input.readBytes(80)
        val hash = hasher.hash(payload)
        input.reset()
        val version = input.readInt()
        val previousBlockHeaderHash = input.readBytes(32)
        val merkleRoot = input.readBytes(32)
        val timestamp = input.readUnsignedInt()
        val bits = input.readUnsignedInt()
        val nonce = input.readUnsignedInt()

        // Dogecoin merged-mining marker in version bytes — skip auxpow without
        // copying the full merkle payload on SAFE/BTC/BCH paths.
        if (payload.size >= 4 &&
            payload[1] == 0x01.toByte() &&
            payload[2] == 0x62.toByte() &&
            payload[3] == 0x00.toByte()
        ) {
            input.reset()
            val bytes = input.readBytes(input.count)
            val headerOffset = DogeHeaderParser.decodeHeader(bytes)
            input.reset()
            if (headerOffset != -1 && headerOffset in 80 until input.count) {
                input.readBytes(headerOffset)
            } else {
                input.readBytes(80)
            }
        }
        return BlockHeader(version, previousBlockHeaderHash, merkleRoot, timestamp, bits, nonce, hash)
    }

    /*fun parseDoge(input: BitcoinInputMarkable): BlockHeader {

    }*/

}
