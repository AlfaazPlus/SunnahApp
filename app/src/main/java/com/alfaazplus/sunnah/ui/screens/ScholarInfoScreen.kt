package com.alfaazplus.sunnah.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.db.entities.scholars.Scholar
import com.alfaazplus.sunnah.helpers.ScholarsHelper
import com.alfaazplus.sunnah.ui.components.common.AppBar
import com.alfaazplus.sunnah.ui.components.common.Loader
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.theme.LanguageFontRegistry
import com.alfaazplus.sunnah.ui.utils.StringUtils
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import com.alfaazplus.sunnah.ui.utils.text.toAnnotatedString
import com.alfaazplus.sunnah.ui.viewModels.ScholarInfoViewModel

private data class ScholarSections(
    val interests: List<String>,
    val academic: List<Pair<Int, String>>,
    val lifespan: List<Pair<Int, String>>,
    val family: List<Pair<Int, String>>,
)

private fun buildScholarSections(scholar: Scholar): ScholarSections {
    val interestsText = ScholarsHelper.getInterestNames(scholar.interests)
    val interests = if (interestsText.isBlank() || interestsText == "—") {
        emptyList()
    } else {
        interestsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }

    val academic = buildList {
        scholar.teachers?.takeIf { it.isNotBlank() }?.let { add(R.string.scholar_teachers to it) }
        scholar.students?.takeIf { it.isNotBlank() }?.let { add(R.string.scholar_students to it) }
    }

    val birth = scholar.birthDate?.takeIf { it.isNotBlank() }?.let { date ->
        val place = scholar.birthPlace?.takeIf { it.isNotBlank() }
        if (place != null) "$date ($place)" else date
    } ?: scholar.birthPlace?.takeIf { it.isNotBlank() }

    val death = scholar.deathDate?.takeIf { it.isNotBlank() }?.let { date ->
        val place = scholar.deathPlace?.takeIf { it.isNotBlank() }
        if (place != null) "$date ($place)" else date
    } ?: scholar.deathPlace?.takeIf { it.isNotBlank() }

    val lifespan = buildList {
        birth?.let { add(R.string.scholar_birth to it) }
        death?.let { add(R.string.scholar_death to it) }
        scholar.deathCause?.takeIf { it.isNotBlank() }?.let { add(R.string.scholar_death_cause to it) }
        scholar.city?.takeIf { it.isNotBlank() }?.let { add(R.string.scholar_places_of_stay to it) }
    }

    val parents = listOfNotNull(
        scholar.fatherName?.takeIf { it.isNotBlank() },
        scholar.motherName?.takeIf { it.isNotBlank() },
    ).joinToString(" / ")

    val family = buildList {
        if (parents.isNotEmpty()) add(R.string.scholar_parents to parents)
        scholar.siblings?.takeIf { it.isNotBlank() }?.let { add(R.string.scholar_siblings to it) }
        scholar.spouses?.takeIf { it.isNotBlank() }?.let { add(R.string.scholar_spouses to it) }
        scholar.children?.takeIf { it.isNotBlank() }?.let { add(R.string.scholar_children to it) }
    }

    return ScholarSections(
        interests = interests,
        academic = academic,
        lifespan = lifespan,
        family = family,
    )
}

@Composable
private fun Header(scholar: Scholar) {
    val rankColor = ScholarsHelper.getScholarRankColor(scholar.rank)
    val rankName = ScholarsHelper.getScholarRankName(scholar.rank)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (!rankName.isNullOrBlank()) {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = rankColor.alpha(0.15f),
                    contentColor = MaterialTheme.colorScheme.onBackground,
                ),
                border = BorderStroke(
                    color = rankColor.alpha(0.5f),
                    width = 1.dp,
                ),
            ) {
                Text(
                    text = rankName,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }

        if (!scholar.shortName.isNullOrBlank()) {
            Text(
                text = scholar.shortName,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        if (!scholar.arabic.isNullOrBlank()) {
            val hideTashkeel = ReaderPreferences.observeHideTashkeel()
            val arabicName = if (hideTashkeel) {
                StringUtils.stripArabicTashkeel(scholar.arabic)
            } else {
                scholar.arabic
            }

            Text(
                text = arabicName,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = LanguageFontRegistry.bodyFont("ar"),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!scholar.fullName.isNullOrBlank() && scholar.fullName != scholar.shortName) {
            Text(
                text = scholar.fullName,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!scholar.kunya.isNullOrBlank()) {
            Text(
                text = stringResource(R.string.scholar_kunya, scholar.kunya),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InterestsCard(interests: List<String>) {
    SectionCard(title = stringResource(R.string.interests)) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            interests.forEach { interest ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = interest,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun KeyValueSectionCard(
    title: String,
    rows: List<Pair<Int, String>>,
) {
    SectionCard(title = title) {
        rows.forEachIndexed { index, [@StringRes labelRes, value] ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    modifier = Modifier.weight(2f),
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (index < rows.lastIndex) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.alpha(0.6f),
                    thickness = 1.dp,
                )
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.outlinedCardColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        border = CardDefaults.outlinedCardBorder(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
                text = title,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.alpha(0.6f),
                thickness = 1.dp,
            )
            content()
        }
    }
}

@Composable
fun BiographySection(title: String, content: String) {
    var expanded by remember(content) { mutableStateOf(false) }
    val isLong = content.length > 400

    SectionCard(title = title) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            Text(
                text = content
                    .replace("\n", "<br/>")
                    .toAnnotatedString(),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    lineHeight = 22.sp,
                ),
                maxLines = if (isLong && !expanded) 8 else Int.MAX_VALUE,
                overflow = TextOverflow.Ellipsis,
            )

            if (isLong) {
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(
                        stringResource(
                            if (expanded) R.string.show_less else R.string.read_more,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ScholarInfo(scholar: Scholar) {
    val sections = remember(scholar) { buildScholarSections(scholar) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 14.dp,
            end = 14.dp,
            top = 16.dp,
            bottom = 80.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Header(scholar)
        }

        if (sections.interests.isNotEmpty()) {
            item(key = "interests") {
                InterestsCard(sections.interests)
            }
        }

        if (sections.lifespan.isNotEmpty()) {
            item(key = "lifespan") {
                KeyValueSectionCard(
                    title = stringResource(R.string.scholar_lifespan_places),
                    rows = sections.lifespan,
                )
            }
        }

        if (sections.academic.isNotEmpty()) {
            item(key = "academic") {
                KeyValueSectionCard(
                    title = stringResource(R.string.scholar_academic_lineage),
                    rows = sections.academic,
                )
            }
        }

        if (sections.family.isNotEmpty()) {
            item(key = "family") {
                KeyValueSectionCard(
                    title = stringResource(R.string.scholar_family),
                    rows = sections.family,
                )
            }
        }

        if (!scholar.bio.isNullOrBlank()) {
            item(key = "biography") {
                BiographySection(
                    title = stringResource(R.string.scholar_biography),
                    content = scholar.bio,
                )
            }
        }
    }
}

@Composable
fun ScholarInfoScreen(
    scholarId: Int,
    vm: ScholarInfoViewModel = hiltViewModel(),
) {
    val scholar by vm.scholar.collectAsState()

    LaunchedEffect(scholarId) {
        vm.setScholarId(scholarId)
    }

    Scaffold(
        topBar = { AppBar(title = stringResource(R.string.scholar_info)) },
    ) { paddingValues ->
        SelectionContainer {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues),
            ) {
                if (scholar != null) {
                    ScholarInfo(scholar!!)
                } else {
                    Loader(true)
                }
            }
        }
    }
}
