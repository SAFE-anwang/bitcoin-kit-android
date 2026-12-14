package io.horizontalsystems.bitcoincore.apisync.model

data class TransactionItem(
    val blockHash: String,
    val blockHeight: Int,
    val addressItems: MutableList<AddressItem>,
    /** Individual tx hashes from the address dashboard (used for API-only restore). */
    val transactionHashes: MutableSet<String> = mutableSetOf(),
)
