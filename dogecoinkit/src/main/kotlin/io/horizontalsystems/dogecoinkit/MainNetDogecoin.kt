package io.horizontalsystems.dogecoinkit

import io.horizontalsystems.bitcoincore.models.Checkpoint
import io.horizontalsystems.bitcoincore.network.Network

class MainNetDogecoin : Network() {
    override val protocolVersion: Int = 70015
    override var port: Int = 22556

    override var magic: Long = 0xc0c0c0c0
    override var bip32HeaderPub: Int = 0x02facafd   // The 4 byte header that serializes in base58 to "xpub".
    override var bip32HeaderPriv: Int = 0x02fac398  // The 4 byte header that serializes in base58 to "xprv"
    override var addressVersion: Int = 0x1e
    override var addressSegwitHrp: String = "doge"
    override var addressScriptVersion: Int = 0x16
    override var coinType: Int = 3
    override val blockchairChainId: String = "dogecoin"

    override val maxBlockSize = 1_000_000
    override val dustRelayTxFee = 3000 // https://github.com/bitcoin/bitcoin/blob/c536dfbcb00fb15963bf5d507b7017c241718bf6/src/policy/policy.h#L50

    override val syncableFromApi = false

    override var dnsSeeds = listOf(
        "seed.multidoge.org",
        "seed2.multidoge.org",
        "seed.doger.dogecoin.com"
    )

    // Hardcode asset names — Network defaults use javaClass.simpleName, which R8 renames
    // (MainNetDogecoin -> h77) and then Checkpoint looks for h77.checkpoint (missing).
    override val bip44Checkpoint = Checkpoint("MainNetDogecoin-bip44.checkpoint")
    override val lastCheckpoint = Checkpoint("MainNetDogecoin.checkpoint")
}
