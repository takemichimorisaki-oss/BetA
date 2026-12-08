package com.example.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.backup.BackupExportSummary
import com.example.data.local.ErrorHistoryEntity
import com.example.data.local.PdfChunkEntity
import com.example.data.local.PdfDocumentEntity
import com.example.data.local.PdfWithTopics
import com.example.data.local.StudyQuestionEntity
import com.example.data.local.StudySessionEntity
import com.example.data.local.TopicEntity
import com.example.data.local.UserStudyPreferences
import com.example.data.util.AppDiagnosticLogger
import com.example.data.util.DiagnosticLogEntry
import com.example.model.AiPersonality
import com.example.model.EvaluationFeedback
import com.example.model.InteractiveVisualGuide
import com.example.model.PdfBatchProgress
import com.example.model.StorageStats
import com.example.model.StudyMode
import com.example.model.TtsVoiceProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import kotlin.math.roundToInt

data class StudySessionUiState(
    val isActive: Boolean = false,
    val mode: StudyMode = StudyMode.ACTIVE_STUDY,
    val selectedTopicIds: Set<Long> = emptySet(),
    val questions: List<StudyQuestionEntity> = emptyList(),
    val currentIndex: Int = 0,
    val userAnswer: String = "",
    val selectedOptionIndex: Int? = null,
    val isEvaluating: Boolean = false,
    val feedback: EvaluationFeedback? = null,
    val followUpAnswer: String = "",
    val followUpCheckedMessage: String? = null,
    val flashcardFlipped: Boolean = false,
    val examAnswersCorrect: Map<Long, Boolean> = emptyMap(),
    val completedSessionSummary: StudySessionEntity? = null,
    val failedTopicIdsInSession: Set<Long> = emptySet(),
    // Embedded multimedia studio
    val multimediaOpen: Boolean = false,
    val visualGuideLoading: Boolean = false,
    val visualGuide: InteractiveVisualGuide? = null,
    val generatedDiagramBitmap: Bitmap? = null,
    val imageGenLoading: Boolean = false,
    val imageGenError: String? = null,
    val currentVideoStepIdx: Int = 0,
    val isVideoPlaying: Boolean = false,
    val checkpointSelectedOption: Int? = null,
    val checkpointBranchFeedback: String? = null
)

data class PdfViewerState(
    val pdf: PdfDocumentEntity? = null,
    val currentPage: Int = 0,
    val bitmap: Bitmap? = null,
    val isLoading: Boolean = false,
    val extractedChunks: List<PdfChunkEntity> = emptyList()
)

class SenseiViewModel(private val container: AppContainer) : ViewModel() {

    private val dao = container.dao
    private val prefs = container.preferences
    private val ai = container.aiService
    private val vault = container.pdfVault
    private val tts = container.ttsManager
    private val backup = container.backupManager
    private val network = container.networkMonitor

    val topics: StateFlow<List<TopicEntity>> = dao.observeTopics()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pdfsWithTopics: StateFlow<List<PdfWithTopics>> = dao.observePdfsWithTopics()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val errorHistory: StateFlow<List<ErrorHistoryEntity>> = dao.observeErrorHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSessions: StateFlow<List<StudySessionEntity>> = dao.observeRecentSessions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val preferences: StateFlow<UserStudyPreferences> = prefs.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserStudyPreferences())

    val activeBatchProgress: StateFlow<Map<Long, PdfBatchProgress>> = vault.activeProgress
    val isOnline: StateFlow<Boolean> = network.isOnline
    val ttsActiveMessageId: StateFlow<String?> = tts.activeMessageId
    val ttsReady: StateFlow<Boolean> = tts.isReady
    val ttsError: StateFlow<String?> = tts.ttsError
    val ttsActiveVoiceLabel: StateFlow<String> = tts.activeVoiceLabel
    val diagnosticLogs: StateFlow<List<DiagnosticLogEntry>> = AppDiagnosticLogger.logs

    fun clearDiagnosticLogs() = AppDiagnosticLogger.clear()

    private val _storageStats = MutableStateFlow(StorageStats(0, 50, 0L, 1_000_000_000L, false))
    val storageStats: StateFlow<StorageStats> = _storageStats.asStateFlow()

    private val _selectedTopicIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedTopicIds: StateFlow<Set<Long>> = _selectedTopicIds.asStateFlow()

    private val _studyState = MutableStateFlow(StudySessionUiState())
    val studyState: StateFlow<StudySessionUiState> = _studyState.asStateFlow()

    private val _pdfViewerState = MutableStateFlow(PdfViewerState())
    val pdfViewerState: StateFlow<PdfViewerState> = _pdfViewerState.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _backupBusy = MutableStateFlow(false)
    val backupBusy: StateFlow<Boolean> = _backupBusy.asStateFlow()

    private val _exportPreview = MutableStateFlow<BackupExportSummary?>(null)
    val exportPreview: StateFlow<BackupExportSummary?> = _exportPreview.asStateFlow()

    private val processingJobs = mutableMapOf<Long, Job>()

    init {
        refreshStorageStats()
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            _storageStats.value = vault.getStorageStats()
        }
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun showBanner(message: String) {
        _bannerMessage.value = message
    }

    // --- Topics & Manual Notes ---
    fun toggleTopicSelection(topicId: Long) {
        _selectedTopicIds.update { current ->
            if (topicId in current) current - topicId else current + topicId
        }
    }

    fun selectAllTopics() {
        _selectedTopicIds.value = topics.value.map { it.id }.toSet()
    }

    fun clearTopicSelection() {
        _selectedTopicIds.value = emptySet()
    }

    fun createTopic(name: String, description: String = "", notesContent: String = "") {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            showBanner("Escribe un nombre para el tema.")
            return
        }
        viewModelScope.launch {
            val existing = dao.getTopicByName(cleanName)
            val topicId = existing?.id ?: dao.insertTopic(
                TopicEntity(
                    name = cleanName,
                    description = description.trim(),
                    colorHex = listOf(0xFF38BDF8L, 0xFFF59E0BL, 0xFFF43F5EL, 0xFF10B981L, 0xFFA855F7L)
                        .random()
                )
            )
            _selectedTopicIds.update { it + topicId }

            if (notesContent.trim().length >= 25) {
                val localQs = ai.buildLocalQuestionsFromChunk(
                    topicId = topicId,
                    pdfId = 0L,
                    chunkId = 0L,
                    pdfTitle = "Apuntes: $cleanName",
                    startPage = 1,
                    endPage = 1,
                    rawText = notesContent.trim()
                ).map { it.copy(pdfId = null, chunkId = null) }
                dao.insertQuestions(localQs)
                showBanner("Tema \"$cleanName\" guardado con ${localQs.size} preguntas base de tus apuntes.")
            } else {
                showBanner("Tema \"$cleanName\" agregado.")
            }
        }
    }

    fun deleteTopic(topic: TopicEntity) {
        viewModelScope.launch {
            dao.deleteTopic(topic.id)
            _selectedTopicIds.update { it - topic.id }
            showBanner("Tema \"${topic.name}\" eliminado.")
        }
    }

    // --- 50-PDF Vault & Batch Processing ---
    fun importPdfs(
        uris: List<Uri>,
        topicIds: List<Long>,
        startPage: Int? = null,
        endPage: Int? = null,
        useAiIndexing: Boolean = true,
        replacePdfId: Long? = null
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var targetTopics = topicIds.distinct()
            if (targetTopics.isEmpty()) {
                val general = dao.getTopicByName("General") ?: run {
                    val id = dao.insertTopic(TopicEntity(name = "General", description = "Temario general de estudio"))
                    dao.getAllTopicsOnce().first { it.id == id }
                }
                targetTopics = listOf(general.id)
                _selectedTopicIds.update { it + general.id }
            }

            var importedCount = 0
            for (uri in uris) {
                val res = vault.importPdfFromUri(
                    uri = uri,
                    topicIds = targetTopics,
                    customStartPage = startPage,
                    customEndPage = endPage,
                    replacePdfId = if (importedCount == 0) replacePdfId else null
                )
                if (res.isSuccess) {
                    val pdf = res.getOrThrow()
                    importedCount++
                    refreshStorageStats()
                    startBatchJob(pdf.id, startFromBatch = 0, useAiIndexing = useAiIndexing)
                } else {
                    showBanner(res.exceptionOrNull()?.message ?: "No se pudo importar el PDF.")
                    break
                }
            }
            if (importedCount > 0) {
                showBanner(
                    if (importedCount == 1) "PDF copiado en almacenamiento interno. Procesando por lotes..."
                    else "$importedCount PDFs guardados en el dispositivo. Procesando por lotes..."
                )
            }
            refreshStorageStats()
        }
    }

    fun retryPausedBatch(pdf: PdfDocumentEntity, useAiIndexing: Boolean = true) {
        val resumeBatch = pdf.failedBatchIndex ?: pdf.completedBatches
        startBatchJob(pdf.id, startFromBatch = resumeBatch, useAiIndexing = useAiIndexing)
    }

    fun updatePdfTopics(pdfId: Long, topicIds: List<Long>) {
        viewModelScope.launch {
            vault.updatePdfTopics(pdfId, topicIds)
            showBanner("Temas del PDF actualizados.")
        }
    }

    fun deletePdf(pdf: PdfDocumentEntity) {
        viewModelScope.launch {
            processingJobs[pdf.id]?.cancel()
            vault.deletePdf(pdf)
            refreshStorageStats()
            showBanner("PDF \"${pdf.title}\" eliminado y espacio liberado.")
        }
    }

    private fun startBatchJob(pdfId: Long, startFromBatch: Int, useAiIndexing: Boolean) {
        processingJobs[pdfId]?.cancel()
        processingJobs[pdfId] = viewModelScope.launch {
            vault.processPdfBatches(
                pdfId = pdfId,
                startFromBatch = startFromBatch,
                useAiIndexing = useAiIndexing,
                isOnline = isOnline.value
            )
            refreshStorageStats()
        }
    }

    // --- Offline PDF Viewer ---
    fun openPdfViewer(pdf: PdfDocumentEntity) {
        viewModelScope.launch {
            val chunks = dao.getChunksForPdfOnce(pdf.id)
            _pdfViewerState.value = PdfViewerState(
                pdf = pdf,
                currentPage = (pdf.rangeStartPage - 1).coerceAtLeast(0),
                isLoading = true,
                extractedChunks = chunks
            )
            loadPdfViewerPage((pdf.rangeStartPage - 1).coerceAtLeast(0))
        }
    }

    fun loadPdfViewerPage(pageIndex: Int) {
        val pdf = _pdfViewerState.value.pdf ?: return
        val clamped = pageIndex.coerceIn(0, (pdf.pageCount - 1).coerceAtLeast(0))
        viewModelScope.launch {
            _pdfViewerState.update { it.copy(currentPage = clamped, isLoading = true) }
            val bmp = vault.renderPdfPage(pdf.localFilePath, clamped)
            _pdfViewerState.update { it.copy(bitmap = bmp, isLoading = false) }
        }
    }

    fun closePdfViewer() {
        _pdfViewerState.value = PdfViewerState()
    }

    // --- Active Study, Flashcards & Exam Simulation ---
    fun startStudySession(mode: StudyMode, overrideTopicIds: Set<Long>? = null) {
        viewModelScope.launch {
            val chosenIds = (overrideTopicIds ?: _selectedTopicIds.value).ifEmpty {
                topics.value.map { it.id }.toSet()
            }
            if (chosenIds.isEmpty()) {
                showBanner("Primero crea al menos un tema o importa un PDF para estudiar.")
                return@launch
            }
            val prioritized = dao.getPrioritizedQuestionsForTopics(chosenIds.toList())
            if (prioritized.isEmpty()) {
                showBanner("Aún no hay preguntas generadas en los temas seleccionados. Espera a que termine un lote o agrega apuntes.")
                return@launch
            }
            val sessionQuestions = when (mode) {
                StudyMode.EXAM_SIMULATION -> prioritized.take(12)
                else -> prioritized.take(15)
            }
            _studyState.value = StudySessionUiState(
                isActive = true,
                mode = mode,
                selectedTopicIds = chosenIds,
                questions = sessionQuestions,
                currentIndex = 0
            )
            val firstQ = sessionQuestions.first()
            val p = preferences.value
            if (p.ttsEnabled && p.autoReadFeedback && mode == StudyMode.ACTIVE_STUDY) {
                tts.speak("question_${firstQ.id}", firstQ.questionText, p.voiceProfile, p.ttsSpeechRate)
            }
        }
    }

    fun updateUserAnswer(text: String) {
        _studyState.update { it.copy(userAnswer = text) }
    }

    fun selectMultipleChoiceOption(index: Int, optionText: String) {
        _studyState.update { it.copy(selectedOptionIndex = index, userAnswer = optionText) }
    }

    fun evaluateCurrentAnswer() {
        val st = _studyState.value
        val question = st.questions.getOrNull(st.currentIndex) ?: return
        val answer = st.userAnswer.trim()
        if (answer.isBlank()) {
            showBanner("Intenta responder primero antes de evaluar. El recuerdo activo requiere esfuerzo previo.")
            return
        }

        viewModelScope.launch {
            _studyState.update { it.copy(isEvaluating = true) }
            try {
                val chunkContext = question.chunkId?.let { cid ->
                    question.pdfId?.let { pid ->
                        dao.getChunksForPdfOnce(pid).firstOrNull { it.id == cid }?.contentText
                    }
                }.orEmpty()

                val p = preferences.value
                val feedback = if (question.questionType == "MULTIPLE_CHOICE" && !isOnline.value) {
                    val exact = answer.equals(question.correctAnswer.trim(), ignoreCase = true)
                    EvaluationFeedback(
                        isCorrect = exact,
                        isPartial = false,
                        scorePercent = if (exact) 100 else 0,
                        whatIsWrong = if (exact) "Selección correcta." else "Elegiste '$answer' en lugar de la formulación correcta.",
                        whyIsWrong = if (exact) "Coincide con el concepto ${question.keyConcept}." else "Esa alternativa no cumple las condiciones de ${question.keyConcept}.",
                        howToFix = "Respuesta correcta: ${question.correctAnswer}",
                        followUpQuestion = "Explica brevemente por qué esta opción es la correcta.",
                        senseiComment = if (exact) "Bien hecho." else "Error detectado. Repasa el concepto.",
                        usedOfflineFallback = true
                    )
                } else {
                    ai.evaluateAnswer(
                        question = question,
                        userAnswer = answer,
                        chunkContext = chunkContext,
                        personality = p.personality,
                        profanityIntensity = p.profanityIntensity,
                        isOnline = isOnline.value
                    )
                }

                // Update spaced repetition priority
                val now = System.currentTimeMillis()
                val newEase = when {
                    feedback.isCorrect -> (question.easeFactor + 0.15f).coerceAtMost(3.2f)
                    feedback.isPartial -> question.easeFactor
                    else -> (question.easeFactor - 0.30f).coerceAtLeast(1.3f)
                }
                val newInterval = when {
                    !feedback.isCorrect -> 1
                    question.intervalHours == 0 -> 12
                    else -> (question.intervalHours * newEase).roundToInt()
                }
                val updatedQuestion = question.copy(
                    attemptCount = question.attemptCount + 1,
                    errorCount = question.errorCount + if (feedback.isCorrect) 0 else 1,
                    easeFactor = newEase,
                    intervalHours = newInterval,
                    nextReviewAt = now + newInterval * 3600_000L,
                    lastResult = when {
                        feedback.isCorrect -> "CORRECT"
                        feedback.isPartial -> "PARTIAL"
                        else -> "WRONG"
                    }
                )
                dao.updateQuestion(updatedQuestion)
                dao.recordTopicAttempt(question.topicId, if (feedback.isCorrect) 0 else 1)

                if (!feedback.isCorrect) {
                    val topicName = topics.value.firstOrNull { it.id == question.topicId }?.name ?: "Tema"
                    dao.insertErrorHistory(
                        ErrorHistoryEntity(
                            topicId = question.topicId,
                            topicName = topicName,
                            pdfId = question.pdfId,
                            questionId = question.id,
                            questionText = question.questionText,
                            userAnswer = answer,
                            whatIsWrong = feedback.whatIsWrong,
                            whyIsWrong = feedback.whyIsWrong,
                            howToFix = feedback.howToFix,
                            followUpQuestion = feedback.followUpQuestion,
                            personalityUsed = p.personality.id
                        )
                    )
                }

                val updatedQuestions = st.questions.toMutableList().also { it[st.currentIndex] = updatedQuestion }
                val updatedExamMap = st.examAnswersCorrect + (question.id to feedback.isCorrect)
                val updatedFailedTopics = if (feedback.isCorrect) st.failedTopicIdsInSession else st.failedTopicIdsInSession + question.topicId

                _studyState.update {
                    it.copy(
                        questions = updatedQuestions,
                        isEvaluating = false,
                        feedback = feedback,
                        examAnswersCorrect = updatedExamMap,
                        failedTopicIdsInSession = updatedFailedTopics
                    )
                }

                if (p.ttsEnabled && p.autoReadFeedback) {
                    val spokenText = buildString {
                        append(feedback.senseiComment).append(". ")
                        if (!feedback.isCorrect) {
                            append("Qué está mal: ").append(feedback.whatIsWrong).append(". ")
                            append("Por qué: ").append(feedback.whyIsWrong).append(". ")
                            append("Corrección: ").append(feedback.howToFix).append(". ")
                        }
                        append("Seguimiento: ").append(feedback.followUpQuestion)
                    }
                    tts.speak("feedback_${question.id}", spokenText, p.voiceProfile, p.ttsSpeechRate)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _studyState.update { it.copy(isEvaluating = false) }
                showBanner(ai.toFriendlySpanishError(e))
            }
        }
    }

    fun updateFollowUpAnswer(text: String) {
        _studyState.update { it.copy(followUpAnswer = text) }
    }

    fun submitFollowUpChallenge() {
        val st = _studyState.value
        val ans = st.followUpAnswer.trim()
        if (ans.length < 4) {
            showBanner("Escribe tu verificación del mini-reto para confirmar que el error quedó corregido.")
            return
        }
        val q = st.questions.getOrNull(st.currentIndex)
        val ok = ans.length >= 10
        _studyState.update {
            it.copy(
                followUpCheckedMessage = if (ok) {
                    "Verificación registrada para \"${q?.keyConcept ?: "el concepto"}\". Sigue manteniendo ese nivel de precisión."
                } else {
                    "Respuesta demasiado corta: asegúrate de explicar la causa y no solo una palabra."
                }
            )
        }
    }

    fun flipFlashcard() {
        _studyState.update { it.copy(flashcardFlipped = !it.flashcardFlipped) }
    }

    fun recordFlashcardResult(remembered: Boolean) {
        val st = _studyState.value
        val question = st.questions.getOrNull(st.currentIndex) ?: return
        viewModelScope.launch {
            val updated = question.copy(
                attemptCount = question.attemptCount + 1,
                errorCount = question.errorCount + if (remembered) 0 else 1,
                lastResult = if (remembered) "CORRECT" else "WRONG",
                nextReviewAt = System.currentTimeMillis() + (if (remembered) 24 else 1) * 3600_000L
            )
            dao.updateQuestion(updated)
            dao.recordTopicAttempt(question.topicId, if (remembered) 0 else 1)
            val nextFailed = if (remembered) st.failedTopicIdsInSession else st.failedTopicIdsInSession + question.topicId
            val nextExamMap = st.examAnswersCorrect + (question.id to remembered)
            _studyState.update {
                it.copy(
                    examAnswersCorrect = nextExamMap,
                    failedTopicIdsInSession = nextFailed
                )
            }
            nextQuestion()
        }
    }

    fun nextQuestion() {
        tts.stop()
        val st = _studyState.value
        val nextIdx = st.currentIndex + 1
        if (nextIdx >= st.questions.size) {
            finishSession()
        } else {
            _studyState.update {
                it.copy(
                    currentIndex = nextIdx,
                    userAnswer = "",
                    selectedOptionIndex = null,
                    feedback = null,
                    followUpAnswer = "",
                    followUpCheckedMessage = null,
                    flashcardFlipped = false,
                    multimediaOpen = false,
                    visualGuide = null,
                    generatedDiagramBitmap = null,
                    imageGenError = null,
                    currentVideoStepIdx = 0,
                    isVideoPlaying = false,
                    checkpointSelectedOption = null,
                    checkpointBranchFeedback = null
                )
            }
        }
    }

    private fun finishSession() {
        val st = _studyState.value
        val total = st.questions.size.coerceAtLeast(1)
        val correct = st.examAnswersCorrect.values.count { it }
        val score = ((correct.toFloat() / total.toFloat()) * 100f).roundToInt()
        val topicMap = topics.value.associateBy { it.id }
        val topicSummary = st.selectedTopicIds.mapNotNull { topicMap[it]?.name }.joinToString(", ")
        val failedSummary = st.failedTopicIdsInSession.mapNotNull { topicMap[it]?.name }.distinct().joinToString(", ")

        val sessionEntity = StudySessionEntity(
            mode = st.mode.id,
            topicNamesSummary = topicSummary.ifBlank { "Temario" },
            totalQuestions = total,
            correctCount = correct,
            scorePercent = score,
            failedTopicsSummary = failedSummary
        )
        viewModelScope.launch {
            dao.insertSession(sessionEntity)
            _studyState.update { it.copy(completedSessionSummary = sessionEntity) }
        }
    }

    fun exitStudySession() {
        tts.stop()
        _studyState.value = StudySessionUiState()
    }

    // --- Embedded Multimedia Studio (Diagrams + Interactive Video) ---
    fun toggleMultimediaPanel() {
        val currentlyOpen = _studyState.value.multimediaOpen
        if (currentlyOpen) {
            _studyState.update { it.copy(multimediaOpen = false, isVideoPlaying = false) }
            return
        }
        _studyState.update { it.copy(multimediaOpen = true) }
        if (_studyState.value.visualGuide == null) {
            loadInteractiveVisualGuide()
        }
    }

    fun loadInteractiveVisualGuide() {
        val st = _studyState.value
        val question = st.questions.getOrNull(st.currentIndex) ?: return
        viewModelScope.launch {
            _studyState.update { it.copy(visualGuideLoading = true) }
            val chunkText = question.chunkId?.let { cid ->
                question.pdfId?.let { pid ->
                    dao.getChunksForPdfOnce(pid).firstOrNull { it.id == cid }?.contentText
                }
            }.orEmpty()
            val guide = ai.generateInteractiveVisualGuide(
                question = question,
                chunkContext = chunkText,
                isOnline = isOnline.value
            )
            _studyState.update {
                it.copy(
                    visualGuideLoading = false,
                    visualGuide = guide,
                    currentVideoStepIdx = 0,
                    checkpointSelectedOption = null,
                    checkpointBranchFeedback = null
                )
            }
        }
    }

    fun requestAiDiagramImage() {
        val st = _studyState.value
        val question = st.questions.getOrNull(st.currentIndex) ?: return
        if (!isOnline.value) {
            _studyState.update {
                it.copy(imageGenError = "Sin conexión: mostrando el esquema interactivo local equivalente.")
            }
            return
        }
        viewModelScope.launch {
            _studyState.update { it.copy(imageGenLoading = true, imageGenError = null) }
            val res = ai.generateDiagramImage(question.keyConcept, question.correctAnswer)
            if (res.isSuccess) {
                _studyState.update {
                    it.copy(imageGenLoading = false, generatedDiagramBitmap = res.getOrNull(), imageGenError = null)
                }
            } else {
                _studyState.update {
                    it.copy(
                        imageGenLoading = false,
                        imageGenError = res.exceptionOrNull()?.message
                            ?: "No se pudo generar la ilustración IA ahora; usa el esquema interactivo de abajo."
                    )
                }
            }
        }
    }

    fun toggleInteractiveVideoPlay() {
        val st = _studyState.value
        val guide = st.visualGuide ?: return
        val step = guide.videoSteps.getOrNull(st.currentVideoStepIdx) ?: return
        val nextPlaying = !st.isVideoPlaying
        _studyState.update { it.copy(isVideoPlaying = nextPlaying) }
        val p = preferences.value
        if (nextPlaying && p.ttsEnabled) {
            tts.speak("video_step_${step.stepNumber}", "${step.title}. ${step.narration}", p.voiceProfile, p.ttsSpeechRate)
        } else {
            tts.stop()
        }
    }

    fun answerVideoCheckpoint(optionIdx: Int) {
        val st = _studyState.value
        val step = st.visualGuide?.videoSteps?.getOrNull(st.currentVideoStepIdx) ?: return
        val isCorrect = optionIdx == step.correctOptionIndex
        val branchMsg = if (isCorrect) {
            "Rama de avance: ${step.masteryBranchTip}"
        } else {
            "Bifurcación correctiva: ${step.remedialBranchExplanation}"
        }
        _studyState.update {
            it.copy(
                isVideoPlaying = false,
                checkpointSelectedOption = optionIdx,
                checkpointBranchFeedback = branchMsg
            )
        }
    }

    fun selectVideoStep(index: Int) {
        val steps = _studyState.value.visualGuide?.videoSteps ?: return
        if (index !in steps.indices) return
        tts.stop()
        _studyState.update {
            it.copy(
                currentVideoStepIdx = index,
                isVideoPlaying = false,
                checkpointSelectedOption = null,
                checkpointBranchFeedback = null
            )
        }
    }

    // --- Personalities & TTS Controls ---
    fun setPersonality(personality: AiPersonality) {
        if (preferences.value.syncVoiceWithPersonality) {
            val mappedVoice = when (personality) {
                AiPersonality.STRICT_DRILL -> TtsVoiceProfile.STRICT_TUTOR
                AiPersonality.CALM_MENTOR -> TtsVoiceProfile.ANALYTIC_REVIEWER
                AiPersonality.OPTIMISTIC_COACH -> TtsVoiceProfile.RAPID_COACH
            }
            tts.updateActiveVoiceLabelForProfile(mappedVoice)
        }
        viewModelScope.launch { prefs.setPersonality(personality) }
    }

    fun setProfanityIntensity(level: Int) {
        viewModelScope.launch { prefs.setProfanityIntensity(level) }
    }

    fun setVoiceProfile(profile: TtsVoiceProfile) {
        tts.updateActiveVoiceLabelForProfile(profile)
        viewModelScope.launch { prefs.setVoiceProfile(profile) }
    }

    fun setTtsEnabled(enabled: Boolean) {
        if (!enabled) tts.stop()
        viewModelScope.launch { prefs.setTtsEnabled(enabled) }
    }

    fun setTtsSpeechRate(rate: Float) {
        viewModelScope.launch { prefs.setTtsSpeechRate(rate) }
    }

    fun setAutoReadFeedback(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoReadFeedback(enabled) }
    }

    fun setSyncVoiceWithPersonality(sync: Boolean) {
        viewModelScope.launch { prefs.setSyncVoiceWithPersonality(sync) }
    }

    fun toggleSpeakMessage(messageId: String, text: String) {
        val p = preferences.value
        if (!p.ttsEnabled) {
            showBanner("Activa el audio TTS en el panel de voces para escuchar en voz alta.")
            return
        }
        tts.speak(messageId, text, p.voiceProfile, p.ttsSpeechRate)
    }

    fun markErrorResolved(errorId: Long) {
        viewModelScope.launch { dao.markErrorResolved(errorId) }
    }

    // --- Manual Export / Import Backup ---
    fun prepareExportPreview(includePdfFiles: Boolean) {
        viewModelScope.launch {
            _exportPreview.value = backup.getExportPreview(includePdfFiles)
        }
    }

    fun exportBackup(uri: Uri, includePdfFiles: Boolean) {
        viewModelScope.launch {
            _backupBusy.value = true
            val res = backup.exportBackupToUri(uri, includePdfFiles)
            _backupBusy.value = false
            if (res.isSuccess) {
                val summary = res.getOrThrow()
                val modeTxt = if (summary.includedPdfBinaries) "con PDFs incluidos" else "ligero (sin binarios PDF)"
                showBanner("Respaldo $modeTxt guardado: ${summary.topicCount} temas, ${summary.pdfCount} PDFs y ${summary.errorCount} errores.")
            } else {
                showBanner(res.exceptionOrNull()?.message ?: "Error al exportar respaldo.")
            }
        }
    }

    fun restoreBackup(uri: Uri) {
        viewModelScope.launch {
            _backupBusy.value = true
            val res = backup.restoreBackupFromUri(uri)
            _backupBusy.value = false
            refreshStorageStats()
            if (res.isSuccess) {
                val s = res.getOrThrow()
                val limitNote = if (s.skippedDueToLimit > 0) " (${s.skippedDueToLimit} omitidos por límite de 50 PDFs)." else "."
                showBanner(
                    "Respaldo restaurado: ${s.topicsRestored} temas nuevos, ${s.pdfRecordsRestored} registros PDF (${s.pdfFilesRestored} archivos), ${s.questionsRestored} preguntas y ${s.errorsRestored} errores$limitNote"
                )
            } else {
                showBanner(res.exceptionOrNull()?.message ?: "No se pudo restaurar el respaldo.")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        tts.release()
    }

    companion object {
        fun provideFactory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SenseiViewModel(container) as T
                }
            }
    }
}

fun parseOptionsJson(optionsJson: String): List<String> {
    return runCatching {
        val arr = JSONArray(optionsJson)
        (0 until arr.length()).map { arr.getString(it) }
    }.getOrDefault(emptyList())
}
