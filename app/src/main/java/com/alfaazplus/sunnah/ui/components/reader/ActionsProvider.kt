package com.alfaazplus.sunnah.ui.components.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import com.alfaazplus.sunnah.Logger
import com.alfaazplus.sunnah.helpers.HadithGradeText
import com.alfaazplus.sunnah.ui.components.NoQuranAppAlert
import com.alfaazplus.sunnah.ui.components.library.AddToCollectionSheet
import com.alfaazplus.sunnah.ui.components.library.BookmarkViewerData
import com.alfaazplus.sunnah.ui.components.library.BookmarkViewerSheet
import com.alfaazplus.sunnah.ui.components.reader.dialogs.HadithCommentaryData
import com.alfaazplus.sunnah.ui.components.reader.dialogs.HadithCommentarySheet
import com.alfaazplus.sunnah.ui.components.reader.dialogs.HadithExplanationsRequest
import com.alfaazplus.sunnah.ui.components.reader.dialogs.HadithExplanationsSheet
import com.alfaazplus.sunnah.ui.components.reader.dialogs.HadithGradeInfoSheet
import com.alfaazplus.sunnah.ui.components.reader.dialogs.HadithReferenceSheet
import com.alfaazplus.sunnah.ui.components.reader.dialogs.NarratorsChainSheet
import com.alfaazplus.sunnah.ui.components.reader.dialogs.QuickReference
import com.alfaazplus.sunnah.ui.components.reader.dialogs.QuickReferenceData
import com.alfaazplus.sunnah.ui.helpers.NavigationHelper
import com.alfaazplus.sunnah.ui.models.QuranReference

data class HadithReferenceRequest(
    val hadithId: Int,
    val gradeInfo: HadithGradeText? = null,
)

data class HadithActions(
    val onHadithOption: (hadithId: Int) -> Unit,
    val onAddToCollectionRequest: (hadithId: Int) -> Unit,
    val onBookmarkViewerRequest: (BookmarkViewerData) -> Unit,
    val onNumberReferenceRequest: (hadithId: Int, gradeText: HadithGradeText?) -> Unit,
    val onQuickReferenceRequest: (hadithId: Int) -> Unit,
    val onQuranReferenceRequest: (QuranReference) -> Unit,
    val showGradeInfo: (gradeText: HadithGradeText) -> Unit,
    val showNarratorsChain: (hadithId: Int) -> Unit,
    val showCommentary: (data: HadithCommentaryData) -> Unit,
    val showExplanations: (request: HadithExplanationsRequest) -> Unit,
)

val LocalHadithActions = staticCompositionLocalOf<HadithActions> {
    error("LocalHadithActions not provided")
}

@Composable
fun ActionsProvider(
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current

    var showNoQuranAppBottomSheet by rememberSaveable { mutableStateOf(false) }
    var activeNumberReference by remember { mutableStateOf<HadithReferenceRequest?>(null) }
    var activeHadithMenuId by rememberSaveable { mutableStateOf<Int?>(null) }
    var activeGradeInfo by remember { mutableStateOf<HadithGradeText?>(null) }
    var activeNarratorsChainHadithId by rememberSaveable { mutableStateOf<Int?>(null) }
    var activeCommentary by remember { mutableStateOf<HadithCommentaryData?>(null) }
    var activeExplanationsHadithId by rememberSaveable { mutableStateOf<Int?>(null) }
    var activeExplanationsRef by rememberSaveable { mutableStateOf<String?>(null) }
    var activeQuickReference by remember { mutableStateOf<QuickReferenceData?>(null) }
    var addToCollectionRequest by remember { mutableStateOf<Int?>(null) }
    var bookmarkViewerData by remember { mutableStateOf<BookmarkViewerData?>(null) }

    CompositionLocalProvider(
        LocalHadithActions provides HadithActions(
            onHadithOption = {
                activeHadithMenuId = it
            },
            onAddToCollectionRequest = {
                addToCollectionRequest = it
            },
            onBookmarkViewerRequest = {
                bookmarkViewerData = it
            },
            onNumberReferenceRequest = { id, gradeText ->
                activeNumberReference = HadithReferenceRequest(
                    hadithId = id,
                    gradeInfo = gradeText,
                )
            },
            onQuickReferenceRequest = { id ->
                activeQuickReference = QuickReferenceData(hadithIds = listOf(id))
            },
            onQuranReferenceRequest = { reference ->
                try {
                    NavigationHelper.openQuranReference(
                        context, reference
                    )
                } catch (e: Exception) {
                    Logger.e(e)
                    showNoQuranAppBottomSheet = true
                }
            },
            showGradeInfo = {
                activeGradeInfo = it
            },
            showNarratorsChain = {
                activeNarratorsChainHadithId = it
            },
            showCommentary = {
                activeCommentary = it
            },
            showExplanations = {
                activeExplanationsHadithId = it.hadithId
                activeExplanationsRef = it.referenceLabel
            },
        )
    ) {
        content()

        HadithReferenceSheet(
            request = activeNumberReference,
        ) {
            activeNumberReference = null
        }

        HadithGradeInfoSheet(activeGradeInfo) {
            activeGradeInfo = null
        }

        NarratorsChainSheet(activeNarratorsChainHadithId) {
            activeNarratorsChainHadithId = null
        }

        HadithCommentarySheet(activeCommentary) {
            activeCommentary = null
        }

        HadithExplanationsSheet(
            request = activeExplanationsHadithId?.let { id ->
                HadithExplanationsRequest(
                    hadithId = id,
                    referenceLabel = activeExplanationsRef,
                )
            },
        ) {
            activeExplanationsHadithId = null
            activeExplanationsRef = null
        }

        HadithMenu(
            hadithId = activeHadithMenuId,
            onClose = {
                activeHadithMenuId = null
            },
        )

    }

    NoQuranAppAlert(showNoQuranAppBottomSheet) {
        showNoQuranAppBottomSheet = false
    }

    QuickReference(activeQuickReference) {
        activeQuickReference = null
    }

    BookmarkViewerSheet(bookmarkViewerData) {
        bookmarkViewerData = null
    }

    AddToCollectionSheet(addToCollectionRequest) {
        addToCollectionRequest = null
    }
}
