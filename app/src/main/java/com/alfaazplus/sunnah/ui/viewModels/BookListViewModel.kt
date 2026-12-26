package com.alfaazplus.sunnah.ui.viewModels

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alfaazplus.sunnah.db.relations.BookWithTranslation
import com.alfaazplus.sunnah.db.relations.CollectionWithTranslation
import com.alfaazplus.sunnah.repository.hadith.HadithRepository
import com.alfaazplus.sunnah.ui.utils.preferences.ReaderPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BookListViewModel @Inject constructor(
    private val repo: HadithRepository,
) : ViewModel() {
    var cwt by mutableStateOf<CollectionWithTranslation?>(null)
    var books by mutableStateOf<List<BookWithTranslation>>(emptyList())

    private var currentCollectionId: Int? = null
    private var loadJob: Job? = null

    fun setCollectionId(collectionId: Int) {
        if (currentCollectionId == collectionId && loadJob != null) return

        currentCollectionId = collectionId
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            ReaderPreferences
                .hadithTranslationFlow()
                .distinctUntilChanged()
                .collect { langCode ->
                    cwt = repo.getCollectionById(collectionId, langCode)
                    books = repo.loadBooks(collectionId, langCode)
                }
        }
    }
}
