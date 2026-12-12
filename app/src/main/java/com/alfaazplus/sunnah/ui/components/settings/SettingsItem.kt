package com.alfaazplus.sunnah.ui.components.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.components.common.ListItem


@Composable
fun SettingsItem(
    modifier: Modifier = Modifier,
    title: Int,
    subtitle: Int? = null,
    subtitleStr: String? = null,
    icon: Int? = null,
    iconImage: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = modifier,
        leading = {
            if (icon != null) Icon(
                painter = painterResource(id = icon),
                contentDescription = stringResource(title),
            )
            else if (iconImage != null) iconImage()
        },
        trailing = {
            SettingsItemArrow()
        },
        title = title,
        subtitle = subtitle,
        subtitleStr = subtitleStr,
        onClick = onClick,
    )
}


@Composable
fun SettingsItemArrow() {
    Icon(
        painter = painterResource(id = R.drawable.ic_chevron_right),
        contentDescription = null,
        modifier = Modifier.padding(start = 15.dp),
    )
}
