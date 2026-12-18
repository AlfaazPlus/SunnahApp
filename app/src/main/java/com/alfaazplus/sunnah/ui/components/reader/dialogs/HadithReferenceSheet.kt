package com.alfaazplus.sunnah.ui.components.reader.dialogs

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.v2.HadithReferenceEntity
import com.alfaazplus.sunnah.db.entities.v2.HadithReferenceType
import com.alfaazplus.sunnah.helpers.HadithGradeText
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.components.dialogs.BottomSheet
import com.alfaazplus.sunnah.ui.components.reader.HadithReferenceRequest
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.utils.extension.copyToClipboard
import com.alfaazplus.sunnah.ui.utils.message.MessageUtils
import com.alfaazplus.sunnah.ui.viewModels.AppViewModel
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

private const val COPY_FEEDBACK_DURATION_MS = 1500L

private val referenceDisplayOrder = listOf(
    HadithReferenceType.SUNNAHCOM_REFERENCE,
    HadithReferenceType.APP_REFERENCE,
    HadithReferenceType.IN_BOOK_REFERENCE,
    HadithReferenceType.ENGLISH_TRANSLATION,
    HadithReferenceType.ARABIC_ENGLISH_BOOK_REFERENCE,
    HadithReferenceType.ARABIC_REFERENCE,
    HadithReferenceType.US_MSA_REFERENCE,
)

@Composable
fun HadithReferenceSheet(
    request: HadithReferenceRequest?,
    onClose: () -> Unit,
) {
    BottomSheet(
        isOpen = request != null,
        onDismiss = onClose,
        title = stringResource(R.string.hadith_references),
    ) {
        if (request != null) {
            Content(
                hadithId = request.hadithId,
                gradeInfo = request.gradeInfo,
            )
        }
    }
}

@Composable
private fun Content(
    hadithId: String,
    gradeInfo: HadithGradeText?,
    appVm: AppViewModel = hiltViewModel(),
) {
    val references by produceState<List<HadithReferenceEntity>?>(
        null,
        hadithId
    ) {
        val raw = appVm.repo.dao.getReferencesForHadith(hadithId)
        value = referenceDisplayOrder.mapNotNull { type ->
            raw.firstOrNull { it.type == type }
        }
    }

    val context = LocalContext.current
    val resources = LocalResources.current
    var copiedType by remember(hadithId) { mutableStateOf<HadithReferenceType?>(null) }

    LaunchedEffect(copiedType) {
        if (copiedType != null) {
            delay(COPY_FEEDBACK_DURATION_MS.milliseconds)
            copiedType = null
        }
    }

    when (val ordered = references) {
        null -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Loader()
        }

        else -> {
            SelectionContainer {

                Column(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 28.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (ordered.isEmpty()) {
                        Text(
                            text = stringResource(R.string.no_references),
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shapes.medium)
                                .background(colorScheme.surfaceContainerLow),
                        ) {
                            ordered.forEachIndexed { index, ref ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = colorScheme.outlineVariant.alpha(0.35f),
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }

                                val deprecated = ref.isDeprecated()
                                ReferenceRow(
                                    title = ref.label(),
                                    value = ref.value,
                                    isDeprecated = deprecated,
                                    isCopied = copiedType == ref.type,
                                    onCopy = {
                                        if (context.copyToClipboard(ref.value)) {
                                            copiedType = ref.type
                                            MessageUtils.showClipboardMessage(
                                                context,
                                                resources.getString(R.string.copied_to_clipboard),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }

                    if (gradeInfo != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shapes.medium)
                                .background(colorScheme.surfaceContainerLow)
                                .padding(16.dp),
                        ) {
                            HadithGradeInfoContent(gradeInfo)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReferenceRow(
    title: String,
    value: String,
    isDeprecated: Boolean,
    isCopied: Boolean,
    onCopy: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCopy)
            .padding(
                horizontal = 16.dp,
                vertical = 12.dp,
            ),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .then(if (isDeprecated) Modifier.alpha(0.6f) else Modifier),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = typography.labelMedium,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(
                        1f,
                        fill = false
                    ),
                )

                if (isDeprecated) {
                    Text(
                        text = stringResource(R.string.ref_deprecated),
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant.alpha(0.8f),
                    )
                }
            }

            Text(
                text = value,
                style = typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onSurface,
            )
        }

        Icon(
            painter = painterResource(
                if (isCopied) R.drawable.check else R.drawable.ic_clipboard,
            ),
            contentDescription = stringResource(R.string.copy),
            tint = if (isCopied) colorScheme.primary else colorScheme.onSurfaceVariant.alpha(0.6f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun HadithReferenceEntity.label(): String = when (type) {
    HadithReferenceType.SUNNAHCOM_REFERENCE -> stringResource(R.string.ref_type_sunnahcom)
    HadithReferenceType.APP_REFERENCE -> stringResource(R.string.ref_type_app)
    HadithReferenceType.IN_BOOK_REFERENCE -> stringResource(R.string.ref_type_in_book)
    HadithReferenceType.ENGLISH_TRANSLATION -> stringResource(R.string.ref_type_english_translation)
    HadithReferenceType.ARABIC_ENGLISH_BOOK_REFERENCE -> stringResource(R.string.ref_type_arabic_english_book)
    HadithReferenceType.ARABIC_REFERENCE -> stringResource(R.string.ref_type_arabic)
    HadithReferenceType.US_MSA_REFERENCE -> stringResource(R.string.ref_type_us_msa)
}

private fun HadithReferenceEntity.isDeprecated(): Boolean {
    return type == HadithReferenceType.US_MSA_REFERENCE
}
