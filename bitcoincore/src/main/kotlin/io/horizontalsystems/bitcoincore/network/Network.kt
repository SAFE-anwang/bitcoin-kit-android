package io.horizontalsystems.bitcoincore.network

import io.horizontalsystems.bitcoincore.models.Checkpoint
import io.horizontalsystems.bitcoincore.transactions.scripts.Sighash
import io.horizontalsystems.bitcoincore.utils.HashUtils

abstract class Network {

    open val protocolVersion = 70014
    open val syncableFromApi = true
    val bloomFilterVersion = 70000
    open val noBloomVersion = 70011
    /**
     * When false, peers that do not advertise NODE_BLOOM are still accepted.
     * Bitcoin ABC 0.34.5+ (eCash) disables bloom by default, so filtered-block
     * IBD is no longer viable on public peers — use Blockchair API restore instead.
     */
    open val requireBloomFilterPeers: Boolean = true
    val networkServices = 0L
    val serviceFullNode = 1L
    val serviceBloomFilter = 4L
    val zeroHashBytes = HashUtils.toBytesAsLE("0000000000000000000000000000000000000000000000000000000000000000")

    abstract val blockchairChainId: String

    abstract val maxBlockSize: Int
    abstract val dustRelayTxFee: Int

    abstract var port: Int
    abstract var magic: Long
    abstract var bip32HeaderPub: Int
    abstract var bip32HeaderPriv: Int
    abstract var coinType: Int
    open var coinTypeAnBao: Int = -1
    abstract var dnsSeeds: List<String>
    abstract var addressVersion: Int
    abstract var addressSegwitHrp: String
    abstract var addressScriptVersion: Int

    // Checkpoint asset file names are derived from the Network subclass simpleName
    // (e.g. MainNetDogecoin.checkpoint). R8 must NOT rename those subclasses, OR
    // the subclass must override these with hardcoded filenames — otherwise release
    // sync fails looking for e.g. h77.checkpoint. See app/proguard-rules.pro kit keeps.
    open val bip44Checkpoint = Checkpoint("${javaClass.simpleName}-bip44.checkpoint")
    open val lastCheckpoint = Checkpoint("${javaClass.simpleName}.checkpoint")

    open val sigHashForked: Boolean = false
    open val sigHashValue = Sighash.ALL

    open fun isMainNode(ip: String?): Boolean {
        return true
    }

    open fun getMainNodeIp(list: List<String>): String? {
        return ""
    }

    open fun markedFailed(ip: String?) {

    }

    open fun isSafe(): Boolean {
        return false
    }
}
