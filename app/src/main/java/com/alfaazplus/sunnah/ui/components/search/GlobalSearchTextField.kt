package com.alfaazplus.sunnah.ui.components.search

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.alfaazplus.sunnah.R
import com.alfaazplus.sunnah.ui.theme.alpha
import com.alfaazplus.sunnah.ui.viewModels.SearchViewModel

@Composable
fun GlobalSearchTextField(vm: SearchViewModel) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    var hasFocus by remember { mutableStateOf(false) }
    var skipNextImeHideCommit by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(imeVisible, hasFocus) {
        if (imeVisible) {
            skipNextImeHideCommit = false
            return@LaunchedEffect
        }

        if (hasFocus) {
            if (skipNextImeHideCommit) {
                skipNextImeHideCommit = false
            } else {
                vm.commitSearchQuery()
            }
        }
    }

    val searchQuery = vm.searchQuery.collectAsState().value

    OutlinedTextField(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                color = colorScheme.surfaceContainer,
            )
            .padding(horizontal = 16.dp)
            .focusRequester(focusRequester)
            .focusable()
            .onFocusChanged {
                hasFocus = it.hasFocus

                if (it.isFocused) {
                    keyboardController?.show()
                }
            },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colorScheme.background,
            unfocusedContainerColor = colorScheme.background,
            focusedBorderColor = colorScheme.primary,
            unfocusedBorderColor = colorScheme.outline.alpha(0.3f),
        ),
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                IconButton(
                    onClick = {
                        vm.onSearchQueryChanged("")
                    },
                    modifier = Modifier.size(20.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_x),
                        contentDescription = stringResource(R.string.clear),
                        tint = colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        placeholder = { Text(stringResource(R.string.search_placeholder)) },
        value = searchQuery,
        onValueChange = vm::onSearchQueryChanged,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                vm.commitSearchQuery()
                skipNextImeHideCommit = true
                keyboardController?.hide()
            },
        ),
        textStyle = MaterialTheme.typography.titleSmall,
        shape = MaterialTheme.shapes.medium,
        singleLine = true,
    )
}
