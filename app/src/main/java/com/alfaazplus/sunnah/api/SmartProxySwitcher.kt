package com.alfaazplus.sunnah.api

import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.ui.utils.preferences.AppPreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.HttpException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

class ProxyHttpException(val code: Int) : Exception("HTTP $code")

sealed interface ProxyProbeResult {
    data object Idle : ProxyProbeResult
    data object Testing : ProxyProbeResult
    data class Reachable(val latencyMs: Long) : ProxyProbeResult
    data class Failed(val reason: String) : ProxyProbeResult
}

sealed interface MirrorTarget {
    data class Repo(val relativePath: String) : MirrorTarget
    data class Root(val relativePath: String) : MirrorTarget
}

interface ProxyStateStore {
    fun getPrimary(): ResourceDownloadProxy
    suspend fun setPrimary(proxy: ResourceDownloadProxy)
    fun getActive(): ResourceDownloadProxy?
    suspend fun setActive(proxy: ResourceDownloadProxy?)
    fun getFallbackReason(): String?
    suspend fun setFallbackReason(reason: String?)
    fun onActiveProxyChanged() {}
}

interface ProxyProber {
    suspend fun probe(url: String, timeoutMs: Long): Long
}

private object AppPreferencesProxyStateStore : ProxyStateStore {
    override fun getPrimary(): ResourceDownloadProxy = AppPreferences.getResourceDownloadProxy()

    override suspend fun setPrimary(proxy: ResourceDownloadProxy) {
        AppPreferences.setResourceDownloadProxy(proxy)
    }

    override fun getActive(): ResourceDownloadProxy? = AppPreferences.getActiveResourceDownloadProxy()

    override suspend fun setActive(proxy: ResourceDownloadProxy?) {
        AppPreferences.setActiveResourceDownloadProxy(proxy)
    }

    override fun getFallbackReason(): String? = AppPreferences.getProxyFallbackReason()

    override suspend fun setFallbackReason(reason: String?) {
        AppPreferences.setProxyFallbackReason(reason)
    }

    override fun onActiveProxyChanged() {
        DownloadSourceUtils.resetDownloadSourceBaseUrl()
    }
}

private class OkHttpProxyProber(private val clientProvider: () -> OkHttpClient) : ProxyProber {
    override suspend fun probe(url: String, timeoutMs: Long): Long = withContext(Dispatchers.IO) {
        val requestSentNanos = AtomicLong(0L)
        val responseStartNanos = AtomicLong(0L)

        val listener = object : EventListener() {
            override fun requestHeadersEnd(call: Call, request: Request) {
                requestSentNanos.compareAndSet(0L, System.nanoTime())
            }

            override fun responseHeadersStart(call: Call) {
                responseStartNanos.compareAndSet(0L, System.nanoTime())
            }
        }

        val mark = TimeSource.Monotonic.markNow()
        val client = clientProvider().newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .eventListener(listener)
            .build()

        val request = Request.Builder()
            .url(url)
            .head()
            .build()

        client.newCall(request).execute().use { response ->
            val code = response.code
            val isReachable = response.isSuccessful || code in 300..399 || code == 404 || code == 405
            if (!isReachable) {
                throw ProxyHttpException(code)
            }
        }

        val sent = requestSentNanos.get()
        val received = responseStartNanos.get()
        val rttMs = if (sent > 0L && received > sent) {
            TimeUnit.NANOSECONDS.toMillis(received - sent)
        } else {
            mark.elapsedNow().inWholeMilliseconds
        }

        rttMs.coerceAtLeast(1L)
    }
}

class SmartProxyEngine(
    private val store: ProxyStateStore,
    private val prober: ProxyProber,
    private val slowThresholdMs: Long = DEFAULT_SLOW_THRESHOLD_MS,
    private val probeTimeoutMs: Long = DEFAULT_PROBE_TIMEOUT_MS,
    private val log: (String) -> Unit = { Logger.d(it) },
) {
    private val switchMutex = Mutex()
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isBackgroundSwitchRunning = AtomicBoolean(false)
    private var selectionGeneration: Long = 0L

    private val _probeResults = MutableStateFlow<Map<ResourceDownloadProxy, ProxyProbeResult>>(emptyMap())
    val probeResults: StateFlow<Map<ResourceDownloadProxy, ProxyProbeResult>> = _probeResults.asStateFlow()

    private val _isProbing = MutableStateFlow(false)
    val isProbing: StateFlow<Boolean> = _isProbing.asStateFlow()

    fun getEffectiveConcreteProxy(): ResourceDownloadProxy {
        return store.getActive()
            ?: store.getPrimary().takeIf { it.isConcrete }
            ?: ResourceDownloadProxy.ALFAAZ_PLUS
    }

    suspend fun selectPrimary(proxy: ResourceDownloadProxy) {
        switchMutex.withLock {
            selectionGeneration++
            store.setPrimary(proxy)
            store.setActive(null)
            store.setFallbackReason(null)
            store.onActiveProxyChanged()
        }
    }

    suspend fun resetToPrimary() {
        switchMutex.withLock {
            selectionGeneration++
            store.setActive(null)
            store.setFallbackReason(null)
            store.onActiveProxyChanged()
        }
    }

    suspend fun probeAllMirrors(): Map<ResourceDownloadProxy, ProxyProbeResult> {
        _isProbing.value = true
        val initial = ResourceDownloadProxy.concreteEntries.associateWith { ProxyProbeResult.Testing }
        _probeResults.value = initial

        return try {
            val entries = coroutineScope {
                ResourceDownloadProxy.concreteEntries.map { proxy ->
                    async {
                        val result = probeSingle(proxy)
                        _probeResults.value += (proxy to result)
                        proxy to result
                    }
                }.awaitAll()
            }
            entries.toMap()
        } finally {
            _isProbing.value = false
        }
    }

    private suspend fun probeSingle(proxy: ResourceDownloadProxy): ProxyProbeResult {
        return try {
            val url = resolveUrl(MirrorTarget.Repo("inventory/versions/app_updates_v2.json"), proxy)
            val latencyMs = prober.probe(url, probeTimeoutMs)
            ProxyProbeResult.Reachable(latencyMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            ProxyProbeResult.Failed(formatReason(e))
        }
    }

    suspend fun <T> executeWithFailover(
        url: String,
        timeoutMs: Long,
        block: suspend (resolvedUrl: String) -> T,
    ): T {
        val target = parseMirrorTarget(url) ?: return block(url)

        val generationAtStart = switchMutex.withLock { selectionGeneration }
        val primary = store.getPrimary()
        val storedActive = store.getActive()

        if (primary == ResourceDownloadProxy.AUTO && storedActive == null) {
            val fastest = raceFirstReachable(target, ResourceDownloadProxy.concreteEntries)
            if (fastest != null) {
                switchMutex.withLock {
                    if (selectionGeneration == generationAtStart && store.getPrimary() == ResourceDownloadProxy.AUTO) {
                        store.setActive(fastest)
                        store.setFallbackReason(null)
                        store.onActiveProxyChanged()
                    }
                }
                val resolvedUrl = resolveUrl(target, fastest)
                try {
                    return block(resolvedUrl)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    if (!isProxyFailure(e)) throw e
                    return failoverAndRetry(
                        target = target,
                        failedProxy = fastest,
                        failure = e,
                        generationAtStart = generationAtStart,
                        block = block,
                    )
                }
            }
        }

        val currentProxy = storedActive
            ?: primary.takeIf { it.isConcrete }
            ?: ResourceDownloadProxy.ALFAAZ_PLUS

        val resolvedUrl = resolveUrl(target, currentProxy)
        val mark = TimeSource.Monotonic.markNow()

        var slowTriggerFired = false
        val result: T = try {
            val callResult = block(resolvedUrl)
            val elapsedMs = mark.elapsedNow().inWholeMilliseconds
            if (elapsedMs > slowThresholdMs) {
                slowTriggerFired = true
                log("SmartProxySwitcher: $currentProxy responded in ${elapsedMs}ms (> ${slowThresholdMs}ms); will switch in background if faster mirror exists")
            }
            callResult
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            if (!isProxyFailure(e)) throw e
            log("SmartProxySwitcher: $currentProxy failed (${formatReason(e)}), racing fallback mirrors")
            return failoverAndRetry(
                target = target,
                failedProxy = currentProxy,
                failure = e,
                generationAtStart = generationAtStart,
                block = block,
            )
        }

        if (slowTriggerFired && isBackgroundSwitchRunning.compareAndSet(false, true)) {
            backgroundScope.launch {
                try {
                    maybeSwitchToFasterMirror(currentProxy, target, generationAtStart)
                } finally {
                    isBackgroundSwitchRunning.set(false)
                }
            }
        }

        return result
    }

    private suspend fun maybeSwitchToFasterMirror(
        currentProxy: ResourceDownloadProxy,
        target: MirrorTarget,
        generationAtStart: Long,
    ) {
        val candidates = ResourceDownloadProxy.concreteEntries.filter { it != currentProxy }
        val faster = raceFirstReachable(target, candidates) ?: return
        switchToMirror(
            winner = faster,
            reason = "Switched from slow ${DownloadSourceUtils.getDownloadSourceDisplayName(currentProxy)}",
            generationAtStart = generationAtStart,
        )
    }

    private suspend fun <T> failoverAndRetry(
        target: MirrorTarget,
        failedProxy: ResourceDownloadProxy,
        failure: Throwable,
        generationAtStart: Long,
        block: suspend (resolvedUrl: String) -> T,
    ): T {
        val candidates = ResourceDownloadProxy.concreteEntries.filter { it != failedProxy }
        val reason = "${DownloadSourceUtils.getDownloadSourceDisplayName(failedProxy)} failed (${formatReason(failure)})"

        val winner = raceFirstReachable(target, candidates)
        if (winner != null) {
            switchToMirror(winner, reason, generationAtStart)
            return block(resolveUrl(target, winner))
        }

        for (candidate in candidates) {
            try {
                val value = block(resolveUrl(target, candidate))
                switchToMirror(candidate, reason, generationAtStart)
                return value
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (!isProxyFailure(e)) throw e
                log("SmartProxySwitcher: sequential fallback $candidate also failed (${formatReason(e)})")
            }
        }

        throw failure
    }

    private suspend fun switchToMirror(
        winner: ResourceDownloadProxy,
        reason: String,
        generationAtStart: Long,
    ) {
        switchMutex.withLock {
            if (selectionGeneration != generationAtStart) return
            store.setActive(winner)
            store.setFallbackReason(reason)
            store.onActiveProxyChanged()
            log("SmartProxySwitcher: switched to $winner (reason=$reason)")
        }
    }

    private suspend fun raceFirstReachable(
        target: MirrorTarget,
        candidates: List<ResourceDownloadProxy>,
    ): ResourceDownloadProxy? {
        if (candidates.isEmpty()) return null
        return withTimeoutOrNull(probeTimeoutMs.milliseconds) {
            supervisorScope {
                val winnerSignal = CompletableDeferred<ResourceDownloadProxy>()
                val jobs = candidates.map { proxy ->
                    async {
                        try {
                            val probeUrl = resolveUrl(target, proxy)
                            prober.probe(probeUrl, probeTimeoutMs)
                            winnerSignal.complete(proxy)
                            proxy
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            null
                        }
                    }
                }

                val firstWinner = select {
                    winnerSignal.onAwait { it }
                    async {
                        jobs.joinAll()
                        null
                    }.onAwait { it }
                }

                jobs.forEach { it.cancel() }
                firstWinner
            }
        }
    }

    companion object {
        const val DEFAULT_SLOW_THRESHOLD_MS = 3_000L
        const val DEFAULT_PROBE_TIMEOUT_MS = 5_000L
        const val DEFAULT_TEXT_TIMEOUT_MS = 15_000L
        const val DEFAULT_STREAM_TIMEOUT_MS = 30_000L

        fun parseMirrorTarget(url: String): MirrorTarget? {
            return when {
                url.startsWith("ghraw://") -> {
                    MirrorTarget.Root(url.removePrefix("ghraw://").trimStart('/'))
                }
                url.startsWith(ApiConfig.GH_PROXY_BASE_URL) -> {
                    MirrorTarget.Repo(url.removePrefix(ApiConfig.GH_PROXY_BASE_URL).trimStart('/'))
                }
                url.startsWith(ApiConfig.GH_RAW_BASE_URL) -> {
                    MirrorTarget.Repo(url.removePrefix(ApiConfig.GH_RAW_BASE_URL).trimStart('/'))
                }
                url.startsWith(ApiConfig.JS_DELIVR_BASE_URL) -> {
                    MirrorTarget.Repo(url.removePrefix(ApiConfig.JS_DELIVR_BASE_URL).trimStart('/'))
                }
                url.startsWith(ApiConfig.GH_PROXY_ROOT) -> {
                    MirrorTarget.Root(url.removePrefix(ApiConfig.GH_PROXY_ROOT).trimStart('/'))
                }
                url.startsWith(ApiConfig.GH_RAW_ROOT) -> {
                    MirrorTarget.Root(url.removePrefix(ApiConfig.GH_RAW_ROOT).trimStart('/'))
                }
                url.startsWith(ApiConfig.JS_DELIVR_ROOT) -> {
                    MirrorTarget.Root(
                        normalizeJsDelivrRootPath(url.removePrefix(ApiConfig.JS_DELIVR_ROOT).trimStart('/')),
                    )
                }
                else -> null
            }
        }

        fun resolveUrl(target: MirrorTarget, proxy: ResourceDownloadProxy): String {
            val resolvedProxy = if (proxy == ResourceDownloadProxy.AUTO) {
                ResourceDownloadProxy.ALFAAZ_PLUS
            } else {
                proxy
            }
            return when (target) {
                is MirrorTarget.Repo -> {
                    val base = when (resolvedProxy) {
                        ResourceDownloadProxy.ALFAAZ_PLUS -> ApiConfig.GH_PROXY_BASE_URL
                        ResourceDownloadProxy.GITHUB -> ApiConfig.GH_RAW_BASE_URL
                        ResourceDownloadProxy.JSDELIVR -> ApiConfig.JS_DELIVR_BASE_URL
                        ResourceDownloadProxy.AUTO -> ApiConfig.GH_PROXY_BASE_URL
                    }
                    base.trimEnd('/') + "/" + target.relativePath.trimStart('/')
                }
                is MirrorTarget.Root -> {
                    val root = when (resolvedProxy) {
                        ResourceDownloadProxy.ALFAAZ_PLUS -> ApiConfig.GH_PROXY_ROOT
                        ResourceDownloadProxy.GITHUB -> ApiConfig.GH_RAW_ROOT
                        ResourceDownloadProxy.JSDELIVR -> ApiConfig.JS_DELIVR_ROOT
                        ResourceDownloadProxy.AUTO -> ApiConfig.GH_PROXY_ROOT
                    }
                    val path = if (resolvedProxy == ResourceDownloadProxy.JSDELIVR) {
                        formatRootPathForJsDelivr(target.relativePath.trimStart('/'))
                    } else {
                        target.relativePath.trimStart('/')
                    }
                    root.trimEnd('/') + "/" + path
                }
            }
        }

        private fun formatRootPathForJsDelivr(canonicalPath: String): String {
            val parts = canonicalPath.split('/', limit = 4)
            if (parts.size < 4) return canonicalPath
            val owner = parts[0]
            val repo = parts[1]
            val branch = parts[2]
            val rest = parts[3]
            if (repo.contains('@')) return canonicalPath
            return "$owner/$repo@$branch/$rest"
        }

        private fun normalizeJsDelivrRootPath(jsDelivrPath: String): String {
            val parts = jsDelivrPath.split('/', limit = 3)
            if (parts.size < 3) return jsDelivrPath
            val owner = parts[0]
            val repoAndBranch = parts[1]
            val rest = parts[2]
            val atIndex = repoAndBranch.indexOf('@')
            if (atIndex <= 0 || atIndex >= repoAndBranch.lastIndex) return jsDelivrPath
            val repo = repoAndBranch.substring(0, atIndex)
            val branch = repoAndBranch.substring(atIndex + 1)
            return "$owner/$repo/$branch/$rest"
        }

        fun isProxyFailure(error: Throwable): Boolean {
            return when (error) {
                is ProxyHttpException -> error.code != 404
                is HttpException -> error.code() != 404
                else -> true
            }
        }

        fun formatReason(error: Throwable): String {
            return when (error) {
                is ProxyHttpException -> "HTTP ${error.code}"
                is HttpException -> "HTTP ${error.code()}"
                else -> error.message?.takeIf { it.isNotBlank() }?.take(60)
                    ?: error::class.simpleName
                    ?: "Connection error"
            }
        }
    }
}

object SmartProxySwitcher {
    private val engine = SmartProxyEngine(
        store = AppPreferencesProxyStateStore,
        prober = OkHttpProxyProber { RetrofitInstance.client },
    )

    val probeResults: StateFlow<Map<ResourceDownloadProxy, ProxyProbeResult>> = engine.probeResults
    val isProbing: StateFlow<Boolean> = engine.isProbing

    fun resolveUrl(target: MirrorTarget, proxy: ResourceDownloadProxy): String =
        SmartProxyEngine.resolveUrl(target, proxy)

    fun getEffectiveConcreteProxy(): ResourceDownloadProxy = engine.getEffectiveConcreteProxy()

    suspend fun selectPrimary(proxy: ResourceDownloadProxy) = engine.selectPrimary(proxy)

    suspend fun resetToPrimary() = engine.resetToPrimary()

    suspend fun probeAllMirrors(): Map<ResourceDownloadProxy, ProxyProbeResult> = engine.probeAllMirrors()

    suspend fun <T> executeWithFailover(
        url: String,
        timeoutMs: Long = SmartProxyEngine.DEFAULT_STREAM_TIMEOUT_MS,
        block: suspend (resolvedUrl: String) -> T,
    ): T = engine.executeWithFailover(url, timeoutMs, block)
}
