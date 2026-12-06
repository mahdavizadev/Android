package com.studytracker.residency.ui.imports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studytracker.residency.data.AppContainer
import com.studytracker.residency.data.LogMode
import com.studytracker.residency.plantext.ParseOutcome
import com.studytracker.residency.plantext.PlanText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ImportPreview(val text: String, val outcome: ParseOutcome, val hasLog: Boolean)

data class ImportUi(
    val text: String = "",
    val preview: ImportPreview? = null,
    val mode: LogMode = LogMode.KEEP,
    val busy: Boolean = false,
    val exported: String? = null
) {
    val previewCurrent: Boolean get() = preview != null && preview.text == text
    val canApply: Boolean
        get() = !busy && preview != null && preview.text == text &&
            preview.outcome.errors.isEmpty() && preview.outcome.config != null
}

@OptIn(ExperimentalCoroutinesApi::class)
class ImportViewModel(container: AppContainer) : ViewModel() {
    private val repo = container.repo

    private val _text = MutableStateFlow("")
    private val _userMode = MutableStateFlow<LogMode?>(null)
    private val _busy = MutableStateFlow(false)
    private val _exported = MutableStateFlow<String?>(null)
    private val _message = MutableStateFlow<String?>(null)
    private val _replaceConfirmationDays = MutableStateFlow<Int?>(null)

    val message: StateFlow<String?> = _message
    val replaceConfirmationDays: StateFlow<Int?> = _replaceConfirmationDays

    private val logSection = Regex("""^\s*\[\s*LOG\s*]""", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))

    private val previewFlow: Flow<ImportPreview?> =
        combine(_text, repo.config) { t, cfg -> t to cfg }
            .mapLatest { (t, cfg) ->
                if (t.isBlank()) {
                    null
                } else {
                    withContext(Dispatchers.Default) {
                        ImportPreview(t, PlanText.parse(t, cfg), logSection.containsMatchIn(t))
                    }
                }
            }
            .onStart { emit(null) }

    val ui: StateFlow<ImportUi> = combine(_text, previewFlow, _userMode, _busy, _exported) { t, p, m, b, e ->
        val effective = m ?: if (p != null && p.text == t && p.hasLog) LogMode.MERGE_BY_DAY else LogMode.KEEP
        ImportUi(t, p, effective, b, e)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ImportUi())

    fun setText(value: String) {
        _text.value = value
        _userMode.value = null
    }

    fun clear() {
        _text.value = ""
        _userMode.value = null
    }

    fun setMode(mode: LogMode) {
        _userMode.value = mode
    }

    fun postMessage(text: String) {
        _message.value = text
    }

    fun consumeMessage() {
        _message.value = null
    }

    fun apply() {
        val st = ui.value
        if (!st.canApply) return
        viewModelScope.launch {
            if (st.mode == LogMode.REPLACE_ALL) {
                try {
                    val savedDays = repo.log.first().size
                    if (savedDays > 0) {
                        _replaceConfirmationDays.value = savedDays
                        return@launch
                    }
                } catch (e: Exception) {
                    _message.value = "Could not verify the saved log; nothing was replaced: ${e.message ?: "read error"}"
                    return@launch
                }
            }
            performApply()
        }
    }

    fun cancelReplaceAll() { _replaceConfirmationDays.value = null }

    fun confirmReplaceAll() {
        _replaceConfirmationDays.value = null
        performApply()
    }

    private fun performApply() {
        val st = ui.value
        if (!st.canApply) return
        val out = st.preview?.outcome ?: return
        val cfg = out.config ?: return
        viewModelScope.launch {
            _busy.value = true
            try {
                repo.applyPlan(cfg, st.mode, out.log)
                _message.value = "Plan applied"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Could not apply the plan: ${e.message ?: "unknown error"}"
            } finally {
                _busy.value = false
            }
        }
    }

    fun export() {
        viewModelScope.launch {
            _busy.value = true
            try {
                _exported.value = repo.exportPlanText()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Could not export: ${e.message ?: "unknown error"}"
            } finally {
                _busy.value = false
            }
        }
    }
}
