package io.horizontalsystems.bitcoincore.network.messages

import io.horizontalsystems.bitcoincore.exceptions.BitcoinException
import io.horizontalsystems.bitcoincore.io.BitcoinInputMarkable
import io.horizontalsystems.bitcoincore.models.NetworkAddress

class AddrMessage(var addresses: List<NetworkAddress>) : IMessage {
    override fun toString(): String {
        return "AddrMessage(count=${addresses.size})"
    }
}

class AddrMessageParser : IMessageParser {
    override val command = "addr"

    override fun parseMessage(input: BitcoinInputMarkable): IMessage {
        val count = input.readVarInt()
        // Bitcoin Core caps addr at 1_000.
        if (count < 0 || count > MAX_ADDR_SZ) {
            throw BitcoinException("Bad addr count: $count")
        }

        val addresses = List(count.toInt()) {
            NetworkAddress(input, false)
        }

        return AddrMessage(addresses)
    }

    companion object {
        private const val MAX_ADDR_SZ = 1_000L
    }
}
