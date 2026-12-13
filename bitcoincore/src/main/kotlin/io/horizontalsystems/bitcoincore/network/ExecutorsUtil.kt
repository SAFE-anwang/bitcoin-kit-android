package io.horizontalsystems.bitcoincore.network

import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

object ExecutorsUtil {
    /*val executorService = Executors.newFixedThreadPool(30)
    val peerThreadPool = Executors.newFixedThreadPool(100)*/

    // Bounded pools: keepAlive + allowCoreThreadTimeOut so idle kit peers don't pin 200 threads.
    private val executorService = ThreadPoolExecutor(
        8, 30,
        60L, TimeUnit.SECONDS,
        LinkedBlockingQueue()
    ).also { it.allowCoreThreadTimeOut(true) }

    // ~several kits × 10 peers; 200 fixed threads was excessive process-wide stack/heap pressure.
    private val peerThreadPool = ThreadPoolExecutor(
        16, 64,
        60L, TimeUnit.SECONDS,
        LinkedBlockingQueue()
    ).also { it.allowCoreThreadTimeOut(true) }

    fun getExecutorService():ThreadPoolExecutor {
        return executorService
    }

    fun getPeerThreadPool():ThreadPoolExecutor {
        return peerThreadPool
    }
}