package com.alfaazplus.sunnah.ui.components.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.WavyProgressIndicatorDefaults
import com.alfaazplus.sunnah.ui.components.common.rememberWavyStroke
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.AlertCard

@Composable
fun SearchIndexingBanner(modifier: Modifier = Modifier) {
    AlertCard(
        modifier = modifier
            .fillMaxWidth()
            .background(colorScheme.surfaceContainer)
            .padding(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val stroke = rememberWavyStroke(2.dp)
            val scale = 20.dp / WavyProgressIndicatorDefaults.CircularContainerSize

            CircularWavyProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = colorScheme.primary,
                stroke = stroke,
                trackStroke = stroke,
                wavelength = WavyProgressIndicatorDefaults.CircularWavelength * scale,
                gapSize = WavyProgressIndicatorDefaults.CircularIndicatorTrackGapSize * scale,
            )

            Text(
                text = stringResource(R.string.searchIndexingInProgress),
                modifier = Modifier.weight(1f),
                style = typography.bodyMedium,
                color = colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
