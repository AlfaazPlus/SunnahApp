package com.alfaazplus.sunnah.api

import androidx.compose.runtime.Composable
import com.alfaazplus.sunnah.ui.utils.preferences.AppPreferences

enum class ResourceDownloadProxy(val value: String) {
    AUTO("auto"),
    ALFAAZ_PLUS("alfaazplus"),
    GITHUB("github"),
    JSDELIVR("jsdelivr"),
    ;

    val isConcrete: Boolean
        get() = this != AUTO

    companion object {
        val DEFAULT = AUTO
        val concreteEntries: List<ResourceDownloadProxy> = listOf(ALFAAZ_PLUS, GITHUB, JSDELIVR)

        fun fromValue(value: String): ResourceDownloadProxy {
            return entries.firstOrNull { it.value == value } ?: DEFAULT
        }

        fun fromConcreteValue(value: String): ResourceDownloadProxy? {
            return concreteEntries.firstOrNull { it.value == value }
        }
    }
}

object DownloadSourceUtils {
    @Composable
    fun observeCurrentSourceName(): String {
        val primary = AppPreferences.observeResourceDownloadProxy()
        val active = AppPreferences.observeActiveResourceDownloadProxy()
        return getDownloadSourceSummary(primary = primary, active = active)
    }

    fun getDownloadSourceName(src: ResourceDownloadProxy): String {
        return when (src) {
            ResourceDownloadProxy.AUTO -> "Auto (Fastest)"
            ResourceDownloadProxy.ALFAAZ_PLUS -> "gh-proxy.alfaazplus.com"
            ResourceDownloadProxy.GITHUB -> "raw.githubusercontent.com"
            ResourceDownloadProxy.JSDELIVR -> "cdn.jsdelivr.net"
        }
    }

    fun getDownloadSourceDisplayName(src: ResourceDownloadProxy): String {
        return when (src) {
            ResourceDownloadProxy.AUTO -> "Auto (Fastest)"
            ResourceDownloadProxy.ALFAAZ_PLUS -> "AlfaazPlus"
            ResourceDownloadProxy.GITHUB -> "GitHub Raw"
            ResourceDownloadProxy.JSDELIVR -> "JsDelivr"
        }
    }

    fun getDownloadSourceSummary(
        primary: ResourceDownloadProxy,
        active: ResourceDownloadProxy?,
    ): String {
        return when {
            primary == ResourceDownloadProxy.AUTO && active != null ->
                "Auto • ${getDownloadSourceName(active)}"
            primary == ResourceDownloadProxy.AUTO ->
                getDownloadSourceName(primary)
            active != null && active != primary ->
                "${getDownloadSourceName(primary)} → ${getDownloadSourceName(active)}"
            else ->
                getDownloadSourceName(primary)
        }
    }

    fun getEffectiveConcreteProxy(): ResourceDownloadProxy {
        return AppPreferences.getActiveResourceDownloadProxy()
            ?: AppPreferences.getResourceDownloadProxy().takeIf { it.isConcrete }
            ?: ResourceDownloadProxy.ALFAAZ_PLUS
    }

    fun getDownloadSourceRoot(src: ResourceDownloadProxy): String {
        return when (src) {
            ResourceDownloadProxy.AUTO -> getDownloadSourceRoot(getEffectiveConcreteProxy())
            ResourceDownloadProxy.ALFAAZ_PLUS -> ApiConfig.GH_PROXY_ROOT
            ResourceDownloadProxy.GITHUB -> ApiConfig.GH_RAW_ROOT
            ResourceDownloadProxy.JSDELIVR -> ApiConfig.JS_DELIVR_ROOT
        }
    }

    fun getDownloadSourceBaseUrl(src: ResourceDownloadProxy): String {
        return when (src) {
            ResourceDownloadProxy.AUTO -> getDownloadSourceBaseUrl(getEffectiveConcreteProxy())
            ResourceDownloadProxy.ALFAAZ_PLUS -> ApiConfig.GH_PROXY_BASE_URL
            ResourceDownloadProxy.GITHUB -> ApiConfig.GH_RAW_BASE_URL
            ResourceDownloadProxy.JSDELIVR -> ApiConfig.JS_DELIVR_BASE_URL
        }
    }

    fun getDownloadSourceRoot(): String {
        return getDownloadSourceRoot(getEffectiveConcreteProxy())
    }

    fun getDownloadSourceBaseUrl(): String {
        return getDownloadSourceBaseUrl(getEffectiveConcreteProxy())
    }

    suspend fun setDownloadSource(downloadSrc: ResourceDownloadProxy) {
        SmartProxySwitcher.selectPrimary(downloadSrc)
    }

    @JvmStatic
    fun resetDownloadSourceBaseUrl() {
        RetrofitInstance.githubProxyBaseUrl = getDownloadSourceBaseUrl()
        RetrofitInstance.githubLikeProxyBaseUrl = getDownloadSourceRoot()
        RetrofitInstance.resetGithubApi()
    }
}
