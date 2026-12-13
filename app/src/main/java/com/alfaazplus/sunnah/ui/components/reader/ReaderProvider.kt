package com.alfaazplus.sunnah.ui.components.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.utils.ThemeUtils
import com.alfaazplus.sunnah.ui.utils.app.LocalAppLocale
import com.alfaazplus.sunnah.ui.viewModels.HadithSetupViewModel
import com.alfaazplus.sunnah.ui.viewModels.SetupOverlayState
import kotlin.time.Duration.Companion.milliseconds


data class ReaderData(
    val containerColor: Color,
    val contentColor: Color,
)

val LocalReader = staticCompositionLocalOf<ReaderData> {
    error("LocalReader not provided")
}

@Composable
fun ReaderProvider(
    setupVm: HadithSetupViewModel = hiltViewModel(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isDark = ThemeUtils.observeDarkTheme()
    val isSettingUp by setupVm.isSettingUp.collectAsStateWithLifecycle()
    val setupOverlay by setupVm.setupOverlay.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        setupVm.initializeHadiths(context)
    }

    if (isSettingUp) {
        SettingUpOverlay(state = setupOverlay)
        return
    }

    CompositionLocalProvider(
        LocalReader provides ReaderData(
            containerColor = if (isDark) colorScheme.background
            else colorScheme.surface,
            contentColor = if (isDark) colorScheme.onBackground
            else colorScheme.onSurface,
        )
    ) {
        ActionsProvider {
            content()
        }
    }
}

@Composable
fun SettingUpOverlay(state: SetupOverlayState? = null) {
    val platformLocale = LocalAppLocale.current.platformLocale
    val messageRes = state?.messageRes ?: R.string.setting_up
    val progress = state?.progress

    val message = if (progress != null) {
        String.format(platformLocale, stringResource(messageRes), progress)
    } else {
        stringResource(messageRes)
    }

    val collections = remember {
        listOf(
            "Sahih al-Bukhari",
            "Sahih Muslim",
            "Sunan an-Nasa'i",
            "Sunan Abi Dawud",
            "Jami' at-Tirmidhi",
            "Sunan Ibn Majah",
            "Muwatta Malik",
            "Riyad as-Salihin",
            "40 Hadith Nawawi",
        )
    }
    val activeCollectionIndex = if (progress != null) {
        ((progress / 100f) * collections.size).toInt().coerceIn(0, collections.lastIndex)
    } else {
        0
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(max = 320.dp)
                .padding(horizontal = 32.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(88.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(
                            color = colorScheme.primary.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(16.dp),
                        )
                )
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .rotate(45f)
                        .background(
                            color = colorScheme.primary.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(16.dp),
                        )
                )
                Icon(
                    painter = painterResource(R.drawable.ic_book),
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(36.dp),
                )
            }

            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            if (progress != null) {
                val animatedProgress by animateFloatAsState(
                    targetValue = (progress / 100f).coerceIn(0f, 1f),
                    label = "setup_progress",
                )
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    strokeCap = StrokeCap.Round,
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceVariant,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp),
                    strokeCap = StrokeCap.Round,
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceVariant,
                )
            }

            AnimatedContent(
                targetState = collections[activeCollectionIndex],
                transitionSpec = {
                    (fadeIn() + slideInVertically { it / 2 })
                        .togetherWith(fadeOut() + slideOutVertically { -it / 2 })
                },
                label = "active_collection",
            ) { collectionName ->
                Text(
                    text = stringResource(R.string.organizing_collection, collectionName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }

            Text(
                text = stringResource(R.string.setupDontClose),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
            )
        }
    }
}
