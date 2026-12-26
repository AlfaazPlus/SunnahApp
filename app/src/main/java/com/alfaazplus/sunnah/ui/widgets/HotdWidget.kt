package com.alfaazplus.sunnah.ui.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontFamily
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.v2.HadithBlockType
import com.alfaazplus.sunnah.helpers.DeviceProfile
import com.alfaazplus.sunnah.helpers.DeviceTier
import com.alfaazplus.sunnah.helpers.HadithHelper
import com.alfaazplus.sunnah.repository.explanations.ExplanationsRepository
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.activities.MainActivity
import com.alfaazplus.sunnah.ui.models.HadithOfTheDay
import com.alfaazplus.sunnah.ui.navigation.AppRoute
import com.alfaazplus.sunnah.ui.theme.FontRole
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.ThemeUtils
import com.alfaazplus.sunnah.ui.utils.app.appLocaleFlow
import com.alfaazplus.sunnah.ui.utils.keys.Keys
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.shared_preference.DataStoreManager
import com.alfaazplus.sunnah.ui.utils.text.metricsForLang
import com.alfaazplus.sunnah.ui.utils.text.stripHtml
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

@EntryPoint
@InstallIn(SingletonComponent::class)
interface HotdWidgetEntryPoint {
    fun explanationsRepository(): ExplanationsRepository
    fun hadithRepository(): HadithRepository
}

private data class HotdWidgetPalette(
    val background: ColorProvider,
    val primaryText: ColorProvider,
    val secondaryText: ColorProvider,
    val sourceText: ColorProvider,
    val accent: ColorProvider,
    val rule: ColorProvider,
)

private data class HotdWidgetContentState(
    val arabicText: String?,
    val bodyText: String,
    val isBodyArabic: Boolean,
    val isSourceRtl: Boolean,
    val sourceLabel: String?,
    val openIntent: Intent,
    val palette: HotdWidgetPalette,
)

class HotdWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HotdGlanceWidget()

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)

        val manager = GlanceAppWidgetManager(context)
        val glanceId = manager.getGlanceIdBy(appWidgetId)

        widgetScope.launch {
            try {
                glanceAppWidget.update(context, glanceId)
            } catch (_: Exception) {
            }
        }
    }
}

private class HotdGlanceWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadWidgetState(context.applicationContext)

        provideContent {
            val size = LocalSize.current
            HotdQuietAttributionContent(
                context = context,
                state = state,
                size = size,
            )
        }
    }
}

@Composable
private fun HotdQuietAttributionContent(
    context: Context,
    state: HotdWidgetContentState?,
    size: DpSize,
) {
    val palette = state?.palette ?: resolvePalette(context)
    val isCompact = size.height < 168.dp || size.width < 220.dp
    val isLarge = size.height >= 248.dp

    val horizontalPadding = when {
        isCompact -> 16.dp
        isLarge -> 24.dp
        else -> 20.dp
    }
    val verticalPadding = when {
        isCompact -> 12.dp
        isLarge -> 22.dp
        else -> 16.dp
    }
    val spacing = when {
        isCompact -> 8.dp
        isLarge -> 14.dp
        else -> 10.dp
    }
    val ruleLineWidth = when {
        isCompact -> 18.dp
        isLarge -> 32.dp
        else -> 24.dp
    }

    val openIntent = state?.openIntent ?: Intent(context, MainActivity::class.java)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(24.dp)
            .background(palette.background)
            .clickable(onClick = actionStartActivity(openIntent))
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        if (state == null) {
            Column(
                modifier = GlanceModifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LogoDivider(
                    ruleColor = palette.rule,
                    accentColor = palette.accent,
                    lineWidth = ruleLineWidth,
                )

                Spacer(modifier = GlanceModifier.height(10.dp))

                Text(
                    text = context.getString(R.string.widget_empty_hint),
                    style = TextStyle(
                        color = palette.secondaryText,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = 2,
                )
            }

            return@Box
        }

        val showArabic = !isCompact && !state.arabicText.isNullOrBlank()
        val arabicMaxLines = if (isLarge) 3 else 2
        val bodyMaxLines = when {
            isCompact -> 3
            isLarge && showArabic -> 4
            isLarge -> 6
            showArabic -> 3
            else -> 4
        }
        val arabicMetrics = metricsForLang("ar", FontRole.BODY)
        val bodyMetrics = if (state.isBodyArabic) {
            arabicMetrics
        } else {
            metricsForLang("en", FontRole.BODY_SERIF)
        }
        val arabicFontSizeSp = (if (isLarge) 15.5f else 14f) * arabicMetrics.opticalScale
        val bodyFontSizeSp = when {
            isCompact -> 13.5f
            showArabic -> if (isLarge) 14.5f else 13.5f
            isLarge -> 15.5f
            else -> 14.5f
        } * bodyMetrics.opticalScale

        val maxTextWidthDp = (size.width - horizontalPadding * 2).coerceAtLeast(120.dp)
        val arabicBitmap = if (showArabic) {
            renderTextMaskBitmap(
                context = context,
                text = state.arabicText,
                fontRes = R.font.kfgqpc_uthman_taha_naskh,
                textSizeSp = arabicFontSizeSp,
                maxWidthDp = maxTextWidthDp,
                maxLines = arabicMaxLines,
                isRtl = true,
                lineSpacingMultiplier = 1.25f,
            )
        } else {
            null
        }
        val bodyBitmap = renderTextMaskBitmap(
            context = context,
            text = state.bodyText,
            fontRes = if (state.isBodyArabic) R.font.kfgqpc_uthman_taha_naskh else R.font.literata_medium,
            textSizeSp = bodyFontSizeSp,
            maxWidthDp = maxTextWidthDp,
            maxLines = bodyMaxLines,
            isRtl = state.isBodyArabic,
            lineSpacingMultiplier = if (state.isBodyArabic) 1.25f else 1.2f,
        )

        Column(
            modifier = GlanceModifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (arabicBitmap != null) {
                val arabicHeightDp = (arabicBitmap.height / context.resources.displayMetrics.density).dp
                Image(
                    provider = ImageProvider(arabicBitmap),
                    contentDescription = state.arabicText,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(palette.primaryText),
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(arabicHeightDp),
                )

                Spacer(modifier = GlanceModifier.height(spacing))
            }

            if (bodyBitmap != null) {
                val bodyHeightDp = (bodyBitmap.height / context.resources.displayMetrics.density).dp
                Image(
                    provider = ImageProvider(bodyBitmap),
                    contentDescription = state.bodyText,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(
                        if (showArabic) palette.secondaryText else palette.primaryText,
                    ),
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .height(bodyHeightDp),
                )
            } else {
                Text(
                    text = state.bodyText,
                    style = TextStyle(
                        color = if (showArabic) palette.secondaryText else palette.primaryText,
                        fontSize = bodyFontSizeSp.sp,
                        fontFamily = if (state.isBodyArabic) FontFamily.SansSerif else FontFamily.Serif,
                        textAlign = TextAlign.Center,
                    ),
                    maxLines = bodyMaxLines,
                )
            }

            Spacer(modifier = GlanceModifier.height(spacing))

            LogoDivider(
                ruleColor = palette.rule,
                accentColor = palette.accent,
                lineWidth = ruleLineWidth,
            )

            if (!state.sourceLabel.isNullOrBlank()) {
                Spacer(modifier = GlanceModifier.height(if (isCompact) 6.dp else 8.dp))

                val sourceOpticalScale = if (state.isSourceRtl) arabicMetrics.opticalScale else 1f
                val sourceBitmap = renderTextMaskBitmap(
                    context = context,
                    text = state.sourceLabel,
                    fontRes = if (state.isSourceRtl) R.font.kfgqpc_uthman_taha_naskh else R.font.dm_sans_medium,
                    textSizeSp = 12f * sourceOpticalScale,
                    maxWidthDp = maxTextWidthDp,
                    maxLines = 1,
                    isRtl = state.isSourceRtl,
                    lineSpacingMultiplier = 1.1f,
                )

                if (sourceBitmap != null) {
                    val sourceHeightDp = (sourceBitmap.height / context.resources.displayMetrics.density).dp
                    Image(
                        provider = ImageProvider(sourceBitmap),
                        contentDescription = state.sourceLabel,
                        contentScale = ContentScale.Fit,
                        colorFilter = ColorFilter.tint(palette.sourceText),
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(sourceHeightDp),
                    )
                } else {
                    Text(
                        text = state.sourceLabel,
                        style = TextStyle(
                            color = palette.sourceText,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun LogoDivider(
    ruleColor: ColorProvider,
    accentColor: ColorProvider,
    lineWidth: androidx.compose.ui.unit.Dp,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = GlanceModifier
                .width(lineWidth)
                .height(1.dp)
                .background(ruleColor),
        ) {}

        Spacer(modifier = GlanceModifier.width(8.dp))

        Image(
            provider = ImageProvider(R.drawable.logo_icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(accentColor),
            modifier = GlanceModifier.size(16.dp),
        )

        Spacer(modifier = GlanceModifier.width(8.dp))

        Box(
            modifier = GlanceModifier
                .width(lineWidth)
                .height(1.dp)
                .background(ruleColor),
        ) {}
    }
}

private suspend fun loadWidgetState(context: Context): HotdWidgetContentState? {
    return try {
        val entryPoint = EntryPointAccessors.fromApplication(
            context,
            HotdWidgetEntryPoint::class.java,
        )
        val hotd = HadithHelper.getHadithOfTheDay(
            repo = entryPoint.explanationsRepository(),
            hadithRepo = entryPoint.hadithRepository(),
        ) ?: return null

        val hideTashkeel = ReaderPreferences.getHideTashkeel()
        val [rawArabic, rawBody] = extractWidgetTexts(hotd)
        val arabic = if (hideTashkeel && rawArabic != null) {
            StringUtils.stripArabicTashkeel(rawArabic)
        } else {
            rawArabic
        }
        val isBodyArabic = (hotd.lang.startsWith("ar") && !hotd.blocks.any {
            it.type == HadithBlockType.TRANSLATION && !it.text.isNullOrBlank()
        }) || containsArabicOnly(rawBody)
        val body = if (hideTashkeel && isBodyArabic) {
            StringUtils.stripArabicTashkeel(rawBody)
        } else {
            rawBody
        }

        if (body.isBlank() && arabic.isNullOrBlank()) return null

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(
                Keys.NAV_DESTINATION,
                AppRoute.explanationDetailDeepLink(hotd.explanationId),
            )
        }

        val isSourceRtl = StringUtils.isRtlLanguage(hotd.lang)

        HotdWidgetContentState(
            arabicText = arabic,
            bodyText = body.ifBlank { arabic.orEmpty() },
            isBodyArabic = isBodyArabic,
            isSourceRtl = isSourceRtl,
            sourceLabel = hotd.referenceLabel?.takeIf { it.isNotBlank() },
            openIntent = openIntent,
            palette = resolvePalette(context),
        )
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

private fun extractWidgetTexts(hotd: HadithOfTheDay): Pair<String?, String> {
    var arabicMatn: String? = null
    val translation = StringBuilder()

    for (block in hotd.blocks) {
        val clean = block.text?.stripHtml()?.trim()?.takeIf { it.isNotEmpty() } ?: continue

        when (block.type) {
            HadithBlockType.MATN -> {
                arabicMatn = if (arabicMatn == null) clean else "$arabicMatn $clean"
            }
            HadithBlockType.TRANSLATION -> {
                if (translation.isNotEmpty()) translation.append(' ')
                translation.append(clean)
            }
            else -> Unit
        }
    }

    val bodyText = if (translation.isNotEmpty()) {
        translation.toString()
    } else {
        hotd.mainHadithText().stripHtml().trim()
    }

    // Avoid showing the same Arabic text twice when there is no separate translation block.
    val showSeparateArabic = !arabicMatn.isNullOrBlank() && translation.isNotEmpty()

    return (if (showSeparateArabic) arabicMatn else null) to bodyText
}

private fun containsArabicOnly(text: String): Boolean {
    var hasArabic = false
    for (ch in text) {
        if (ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\u08A0'..'\u08FF') {
            hasArabic = true
        } else if (ch in 'A'..'Z' || ch in 'a'..'z') {
            return false
        }
    }
    return hasArabic
}

private val widgetTypefaceCache = mutableMapOf<Int, Typeface?>()

private fun loadWidgetTypeface(context: Context, fontRes: Int): Typeface? {
    synchronized(widgetTypefaceCache) {
        if (widgetTypefaceCache.containsKey(fontRes)) {
            return widgetTypefaceCache[fontRes]
        }
    }

    val loaded = ResourcesCompat.getFont(context, fontRes)
    synchronized(widgetTypefaceCache) {
        widgetTypefaceCache[fontRes] = loaded
    }

    return loaded
}

private fun renderTextMaskBitmap(
    context: Context,
    text: String,
    fontRes: Int,
    textSizeSp: Float,
    maxWidthDp: Dp,
    maxLines: Int,
    isRtl: Boolean,
    lineSpacingMultiplier: Float,
): Bitmap? {
    if (text.isBlank() || maxLines <= 0) return null

    val metrics = context.resources.displayMetrics
    val maxBitmapWidthPx = when (DeviceProfile.of(context).tier) {
        DeviceTier.LOW -> 720
        DeviceTier.MEDIUM -> 960
        DeviceTier.HIGH -> 1200
    }
    val maxWidthPx = (maxWidthDp.value * metrics.density).toInt().coerceIn(64, maxBitmapWidthPx)
    val textSizePx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, textSizeSp, metrics)
    val typeface: Typeface? = loadWidgetTypeface(context, fontRes)

    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = textSizePx
        this.typeface = typeface
    }

    val layout = StaticLayout.Builder
        .obtain(text, 0, text.length, paint, maxWidthPx)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setTextDirection(
            if (isRtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR,
        )
        .setLineSpacing(0f, lineSpacingMultiplier)
        .setIncludePad(true)
        .setMaxLines(maxLines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .build()

    val heightPx = layout.height.coerceIn(1, 900)
    val bitmap = createBitmap(maxWidthPx, heightPx)
    val canvas = Canvas(bitmap)
    layout.draw(canvas)

    return bitmap
}

private fun resolvePalette(context: Context): HotdWidgetPalette {
    val themeMode = ThemeUtils.getThemeMode()
    val lightScheme = ThemeUtils.colorSchemeFromPreferences(
        context,
        isDark = themeMode == ThemeUtils.THEME_MODE_DARK,
    )
    val darkScheme = ThemeUtils.colorSchemeFromPreferences(
        context,
        isDark = themeMode != ThemeUtils.THEME_MODE_LIGHT,
    )

    return HotdWidgetPalette(
        background = ColorProvider(
            day = lightScheme.surfaceContainerLow,
            night = darkScheme.surfaceContainerLow,
        ),
        primaryText = ColorProvider(
            day = lightScheme.onSurface,
            night = darkScheme.onSurface,
        ),
        secondaryText = ColorProvider(
            day = lightScheme.onSurfaceVariant,
            night = darkScheme.onSurfaceVariant,
        ),
        sourceText = ColorProvider(
            day = lightScheme.onSurface.alpha(0.76f),
            night = darkScheme.onSurface.alpha(0.76f),
        ),
        accent = ColorProvider(
            day = lightScheme.primary,
            night = darkScheme.primary,
        ),
        rule = ColorProvider(
            day = lightScheme.outlineVariant.alpha(0.55f),
            night = darkScheme.outlineVariant.alpha(0.55f),
        ),
    )
}

private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
private val observerStarted = AtomicBoolean(false)

object HotdWidgetUpdater {
    private val KEY_LAST_UPDATE = longPreferencesKey("hotd_widget_last_update")
    private val KEY_HOTD = stringPreferencesKey(Keys.HADITH_OF_THE_DAY)

    fun updateAll(context: Context) {
        val app = context.applicationContext
        val manager = GlanceAppWidgetManager(app)
        val widget = HotdGlanceWidget()

        widgetScope.launch {
            try {
                val glanceIds = manager.getGlanceIds(widget.javaClass)

                glanceIds.forEach { glanceId ->
                    updateAppWidgetState(app, PreferencesGlanceStateDefinition, glanceId) { prefs ->
                        prefs.toMutablePreferences().apply {
                            this[KEY_LAST_UPDATE] = System.currentTimeMillis()
                        }
                    }

                    widget.update(app, glanceId)
                }
            } catch (_: Exception) {
            }
        }
    }

    @OptIn(FlowPreview::class)
    fun startObserver(context: Context) {
        if (!observerStarted.compareAndSet(false, true)) return

        val app = context.applicationContext

        widgetScope.launch {
            combine(
                ThemeUtils.themeFlow(),
                DataStoreManager.flow(KEY_HOTD, ""),
                appLocaleFlow,
                ReaderPreferences.hideTashkeelFlow(),
            ) { theme, hotd, locale, hideTashkeel ->
                "$theme|$hotd|${locale.rawLanguageTag}|${locale.numeralSystem}|$hideTashkeel"
            }
                .distinctUntilChanged()
                .debounce(80.milliseconds)
                .collect {
                    updateAll(app)
                }
        }
    }

    /**
     * Requests the launcher to pin the HOTD widget to the home screen.
     * Returns true if the request was handed off to the launcher.
     */
    fun requestPin(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false

        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false

        val provider = ComponentName(context, HotdWidgetReceiver::class.java)
        return manager.requestPinAppWidget(provider, null, null)
    }
}
