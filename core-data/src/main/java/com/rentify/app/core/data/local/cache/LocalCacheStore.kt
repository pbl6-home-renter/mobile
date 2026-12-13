package com.rentify.app.core.data.local.cache

import android.content.Context
import com.rentify.app.core.network.client.NetworkClient
import com.squareup.moshi.Moshi
import java.io.File
import java.lang.reflect.Type
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CacheEnvelope(
    val cachedAt: Long,
    val payload: String
)

class LocalCacheStore(
    context: Context,
    private val moshi: Moshi = NetworkClient.createMoshi()
) {
    private val cacheRoot = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
    private val envelopeAdapter = moshi.adapter(CacheEnvelope::class.java)
    private val mutex = Mutex()

    suspend fun <T> get(
        key: String,
        type: Type,
        scopeUserId: String? = null,
        ttlMillis: Long = DEFAULT_TTL_MILLIS
    ): T? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = fileFor(key, scopeUserId)
            if (!file.exists()) return@withContext null

            val envelope = runCatching { envelopeAdapter.fromJson(file.readText()) }.getOrNull()
            if (envelope == null) {
                file.delete()
                return@withContext null
            }

            val age = System.currentTimeMillis() - envelope.cachedAt
            if (age < 0L || age > ttlMillis) {
                file.delete()
                return@withContext null
            }

            val adapter = moshi.adapter<T>(type)
            val parsed = runCatching { adapter.fromJson(envelope.payload) }.getOrNull()
            if (parsed == null) {
                file.delete()
            } else {
                file.setLastModified(System.currentTimeMillis())
            }
            parsed
        }
    }

    suspend fun <T> put(
        key: String,
        value: T,
        type: Type,
        scopeUserId: String? = null
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!cacheRoot.exists()) {
                cacheRoot.mkdirs()
            }
            val adapter = moshi.adapter<T>(type)
            val payloadJson = runCatching { adapter.toJson(value) }.getOrNull() ?: return@withContext
            val envelopeJson = envelopeAdapter.toJson(
                CacheEnvelope(
                    cachedAt = System.currentTimeMillis(),
                    payload = payloadJson
                )
            )
            val file = fileFor(key, scopeUserId)
            runCatching {
                file.writeText(envelopeJson)
                enforceLimitsLocked()
            }
        }
    }

    suspend fun remove(key: String, scopeUserId: String? = null) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val file = fileFor(key, scopeUserId)
            if (file.exists()) {
                file.delete()
            }
        }
    }

    private fun fileFor(key: String, scopeUserId: String?): File {
        val scopedKey = "${scopeUserId.orEmpty()}:$key"
        val digest = MessageDigest.getInstance("SHA-256").digest(scopedKey.toByteArray())
        val hex = digest.joinToString("") { "%02x".format(it) }
        return File(cacheRoot, "$hex.json")
    }

    private fun enforceLimitsLocked() {
        val files = cacheRoot.listFiles()?.filter { it.isFile }?.toMutableList() ?: return
        var totalBytes = files.sumOf { it.length() }
        if (files.size <= MAX_ENTRIES && totalBytes <= MAX_TOTAL_BYTES) return

        files.sortBy { it.lastModified() }
        val iterator = files.iterator()
        while (iterator.hasNext() && (files.size > MAX_ENTRIES || totalBytes > MAX_TOTAL_BYTES)) {
            val oldest = iterator.next()
            val len = oldest.length()
            if (oldest.delete()) {
                totalBytes -= len
                iterator.remove()
            }
        }
    }

    companion object {
        private const val CACHE_DIR_NAME = "rentify_cache"
        private const val MAX_ENTRIES = 30
        private const val MAX_TOTAL_BYTES = 3L * 1024L * 1024L
        const val DEFAULT_TTL_MILLIS = 24L * 60L * 60L * 1000L

        suspend fun clearAll(context: Context) = withContext(Dispatchers.IO) {
            val dir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }
}
