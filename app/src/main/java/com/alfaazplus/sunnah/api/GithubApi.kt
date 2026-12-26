package com.alfaazplus.sunnah.api

import com.alfaazplus.sunnah.api.models.AppUpdate
import com.alfaazplus.sunnah.api.models.ResourceManifest
import retrofit2.http.GET

interface GithubApi {
    @GET("inventory/versions/app_updates_v2.json")
    suspend fun getAppUpdates(): List<AppUpdate>

    @GET("inventory/v2/manifest.json")
    suspend fun getResourceManifest(): ResourceManifest
}
