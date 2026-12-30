package com.mcqbooks.study.ui.facts

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mcqbooks.study.McqApp
import com.mcqbooks.study.data.db.FactHardEntity
import com.mcqbooks.study.data.db.FactStudiedEntity
import com.mcqbooks.study.data.db.FactsChapterStateEntity
import kotlinx.coroutines.launch

/** Study marks and the round of the Facts reader. */
class FactsReaderViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as McqApp).facts
    var round by mutableIntStateOf(2)
    var hardMarks by mutableStateOf(emptyList<FactHardEntity>())
    var chapterDone by mutableStateOf(emptyList<FactsChapterStateEntity>())
    var studiedMarks by mutableStateOf(emptyList<FactStudiedEntity>())

    fun refreshMarks() {
        viewModelScope.launch {
            hardMarks = repo.allHardMarks()
            chapterDone = repo.allChapterStates()
            studiedMarks = repo.allStudied()
        }
    }
}
