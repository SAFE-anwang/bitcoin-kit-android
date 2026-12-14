package io.horizontalsystems.bitcoincore.apisync.blockchair

import io.horizontalsystems.bitcoincore.blocks.BlockSyncer
import io.horizontalsystems.bitcoincore.blocks.Blockchain
import io.horizontalsystems.bitcoincore.core.HashBytes
import io.horizontalsystems.bitcoincore.core.IApiSyncer
import io.horizontalsystems.bitcoincore.core.IApiSyncerListener
import io.horizontalsystems.bitcoincore.core.IApiTransactionProvider
import io.horizontalsystems.bitcoincore.core.IPublicKeyManager
import io.horizontalsystems.bitcoincore.core.IStorage
import io.horizontalsystems.bitcoincore.extensions.hexToByteArray
import io.horizontalsystems.bitcoincore.extensions.toReversedByteArray
import io.horizontalsystems.bitcoincore.io.BitcoinInputMarkable
import io.horizontalsystems.bitcoincore.managers.ApiSyncStateManager
import io.horizontalsystems.bitcoincore.managers.IRestoreKeyConverter
import io.horizontalsystems.bitcoincore.models.BlockHash
import io.horizontalsystems.bitcoincore.models.BlockHashPublicKey
import io.horizontalsystems.bitcoincore.models.MerkleBlock
import io.horizontalsystems.bitcoincore.models.PublicKey
import io.horizontalsystems.bitcoincore.serializers.TransactionSerializer
import io.horizontalsystems.bitcoincore.storage.BlockHeader
import io.horizontalsystems.bitcoincore.storage.FullTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import java.util.logging.Logger

class BlockchairApiSyncer(
    private val storage: IStorage,
    private val restoreKeyConverter: IRestoreKeyConverter,
    private val transactionProvider: IApiTransactionProvider,
    private val lastBlockProvider: BlockchairLastBlockProvider,
    private val publicKeyManager: IPublicKeyManager,
    private val blockchain: Blockchain,
    private val apiSyncStateManager: ApiSyncStateManager,
    private val blockSyncer: BlockSyncer? = null,
    private val blockchairApi: BlockchairApi? = null,
    /** When true, download wallet txs via Blockchair raw hex instead of peer merkleblocks. */
    private val restoreTransactionsFromApi: Boolean = false,
) : IApiSyncer {

    private val logger = Logger.getLogger("BlockchairApiSyncer")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override var listener: IApiSyncerListener? = null

    override val willSync: Boolean = true

    override fun sync() {
        scope.launch {
            try {
                scan()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                handleError(e)
            }
        }
    }

    override fun terminate() {
        scope.coroutineContext.cancelChildren()
    }

    private fun handleError(error: Throwable) {
        logger.severe("Error: ${error.message}")
        listener?.onSyncFailed(error)
    }

    private fun fetchLastBlock() {
        val blockHeaderItem = lastBlockProvider.lastBlockHeader()
        val header = BlockHeader(
            version = 0,
            hash = blockHeaderItem.hash,
            previousBlockHeaderHash = byteArrayOf(),
            merkleRoot = byteArrayOf(),
            timestamp = blockHeaderItem.timestamp,
            bits = 0,
            nonce = 0
        )

        blockchain.insertLastBlock(header, blockHeaderItem.height)
    }

    private fun scan() {
        val allKeys = storage.getPublicKeys()
        // A height-based cutoff is only valid for incremental re-scans of a wallet
        // whose initial restore has completed. During the initial restore the storage
        // may already hold block hashes from an earlier failed attempt; using their
        // height as a cutoff would skip all older history for keys discovered later
        // (gap expansion), permanently losing transactions.
        val stopHeight = if (apiSyncStateManager.restored) {
            storage.downloadedTransactionsBestBlockHeight()
        } else {
            null
        }
        val scannedItems = fetchRecursive(allKeys, allKeys, stopHeight)
        fetchLastBlock()

        if (restoreTransactionsFromApi && scannedItems.isNotEmpty()) {
            restoreFromRawTransactions(scannedItems)
        }

        apiSyncStateManager.restored = true
        listener?.onSyncSuccess()
    }

    private fun fetchRecursive(
        keys: List<PublicKey>,
        allKeys: List<PublicKey>,
        stopHeight: Int?
    ): List<io.horizontalsystems.bitcoincore.apisync.model.TransactionItem> {
        val publicKeyMap = mutableMapOf<String, PublicKey>()
        val addresses = mutableListOf<String>()

        for (key in keys) {
            val restoreKeys = restoreKeyConverter.keysForApiRestore(key)
            for (address in restoreKeys) {
                addresses.add(address)
                publicKeyMap[address] = key
            }
        }

        val transactionItems = transactionProvider.transactions(addresses, stopHeight)
        val blockHashes = mutableListOf<BlockHash>()
        val blockHashPublicKeys = mutableListOf<BlockHashPublicKey>()

        for (transactionItem in transactionItems) {
            val hash = transactionItem.blockHash.toReversedByteArray()

            if (blockHashes.none { it.headerHash.contentEquals(hash) }) {
                BlockHash(hash, transactionItem.blockHeight).also {
                    blockHashes.add(it)
                }
            }

            transactionItem.addressItems.forEach { addressItem ->
                val publicKey = publicKeyMap[addressItem.address] ?: publicKeyMap[addressItem.script]
                if (publicKey != null) {
                    blockHashPublicKeys.add(BlockHashPublicKey(hash, publicKey.path))
                }
            }
        }

        // When restoring txs from the API we still need BlockHash rows briefly so
        // BlockSyncer can delete them after force-adding; peers will not download them.
        storage.addBlockHashes(blockHashes)
        storage.addBockHashPublicKeys(blockHashPublicKeys)
        listener?.onTransactionsFound(transactionItems.size)

        publicKeyManager.fillGap()

        val _allKeys = storage.getPublicKeys()
        val newKeys = _allKeys.minus(allKeys.toSet())

        return if (newKeys.isNotEmpty()) {
            transactionItems + fetchRecursive(newKeys, _allKeys, stopHeight)
        } else {
            transactionItems
        }
    }

    /**
     * Pull raw txs from Blockchair and force-add them as merkle blocks so balances
     * work without BIP37 peers (eCash after ABC 0.34.5).
     */
    private fun restoreFromRawTransactions(
        items: List<io.horizontalsystems.bitcoincore.apisync.model.TransactionItem>
    ) {
        val syncer = blockSyncer ?: return
        val api = blockchairApi ?: return

        data class BlockBucket(
            val blockHashHex: String,
            val height: Int,
            val txHashes: MutableSet<String> = mutableSetOf(),
        )

        val buckets = linkedMapOf<String, BlockBucket>()
        for (item in items) {
            if (item.blockHash.isEmpty() || item.transactionHashes.isEmpty()) continue
            val bucket = buckets.getOrPut(item.blockHash) {
                BlockBucket(item.blockHash, item.blockHeight)
            }
            bucket.txHashes.addAll(item.transactionHashes)
        }

        val tipHeight = try {
            lastBlockProvider.lastBlockHeader().height
        } catch (e: Exception) {
            buckets.values.maxOfOrNull { it.height } ?: 0
        }

        for (bucket in buckets.values) {
            val associated = mutableMapOf<HashBytes, Boolean>()
            val fullTxs = mutableListOf<FullTransaction>()

            for (txHash in bucket.txHashes) {
                try {
                    val rawHex = api.rawTransaction(txHash)
                    val bytes = rawHex.hexToByteArray()
                    val fullTx = TransactionSerializer.deserialize(BitcoinInputMarkable(bytes))
                    associated[HashBytes(fullTx.header.hash)] = true
                    fullTxs.add(fullTx)
                } catch (e: Exception) {
                    logger.warning("Failed to fetch raw tx $txHash: ${e.message}")
                }
            }

            if (fullTxs.isEmpty()) continue

            val headerHash = bucket.blockHashHex.toReversedByteArray()
            val header = BlockHeader(
                version = 0,
                hash = headerHash,
                previousBlockHeaderHash = byteArrayOf(),
                merkleRoot = byteArrayOf(),
                timestamp = 0,
                bits = 0,
                nonce = 0
            )
            val merkleBlock = MerkleBlock(header, associated).also {
                it.height = bucket.height
                it.associatedTransactions = fullTxs
            }
            try {
                syncer.handleMerkleBlock(merkleBlock, tipHeight)
            } catch (e: Exception) {
                logger.warning("Failed to force-add block ${bucket.height}: ${e.message}")
            }
        }

        // Clear any leftover API block hashes so SyncManager does not wait on peers
        // for filtered blocks that public eCash nodes will never send.
        storage.getBlockHashHeaderHashes().forEach { storage.deleteBlockHash(it) }
    }
}
