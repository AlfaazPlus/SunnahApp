package com.alfaazplus.sunnah.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.api.DownloadSourceUtils
import com.alfaazplus.sunnah.ui.LocalNavHostController
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.settings.ResourceDownloadSrcSheet
import com.alfaazplus.sunnah.ui.components.settings.SettingsItem
import com.alfaazplus.sunnah.ui.utils.keys.Routes

@Composable
fun AdvancedSettingsScreen() {
    val navController = LocalNavHostController.current
    var showResourceDownloadSrcSheet by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { AppBar(title = stringResource(R.string.advanced_settings)) },
    ) { paddingValues ->
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxHeight()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 150.dp),
        ) {
            SettingsItem(
                title = R.string.resource_download_source,
                icon = R.drawable.ic_download,
                subtitleStr = DownloadSourceUtils.observeCurrentSourceName(),
            ) {
                showResourceDownloadSrcSheet = true
            }

            SettingsItem(
                title = R.string.app_logs,
                icon = R.drawable.bug,
                subtitle = R.string.app_logs_desc,
            ) {
                navController.navigate(Routes.APP_LOGS)
            }
        }
    }

    ResourceDownloadSrcSheet(isOpen = showResourceDownloadSrcSheet) {
        showResourceDownloadSrcSheet = false
    }
}
