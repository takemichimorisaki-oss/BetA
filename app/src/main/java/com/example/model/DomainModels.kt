package com.example.model

enum class AiPersonality(
    val id: String,
    val title: String,
    val subtitle: String,
    val badgeText: String
) {
    STRICT_DRILL(
        id = "STRICT_DRILL",
        title = "Exigente y sin filtros",
        subtitle = "Duro, directo, cero rodeos ante descuidos obvios.",
        badgeText = "Regañón"
    ),
    CALM_MENTOR(
        id = "CALM_MENTOR",
        title = "Tranquilo y paciente",
        subtitle = "Pausado, paso a paso, con ejemplos claros y sin presión.",
        badgeText = "Sereno"
    ),
    OPTIMISTIC_COACH(
        id = "OPTIMISTIC_COACH",
        title = "Optimista y motivador",
        subtitle = "Energético y cercano; celebra aciertos reales sin ocultar fallos.",
        badgeText = "Motivador"
    );

    companion object {
        fun fromId(id: String): AiPersonality = entries.firstOrNull { it.id == id } ?: STRICT_DRILL
    }
}

enum class TtsVoiceProfile(
    val id: String,
    val title: String,
    val subtitle: String,
    val pitch: Float,
    val rateMultiplier: Float
) {
    STRICT_TUTOR(
        id = "STRICT_TUTOR",
        title = "Tutor Exigente y Directo",
        subtitle = "Tono grave, firme y cortante",
        pitch = 0.88f,
        rateMultiplier = 1.05f
    ),
    ANALYTIC_REVIEWER(
        id = "ANALYTIC_REVIEWER",
        title = "Revisora Analítica y Pausada",
        subtitle = "Dicción clara, pausada y didáctica",
        pitch = 1.12f,
        rateMultiplier = 0.92f
    ),
    RAPID_COACH(
        id = "RAPID_COACH",
        title = "Coach de Repaso Rápido",
        subtitle = "Ágil, rítmica y enfocada en agilidad",
        pitch = 1.02f,
        rateMultiplier = 1.18f
    );

    companion object {
        fun fromId(id: String): TtsVoiceProfile = entries.firstOrNull { it.id == id } ?: STRICT_TUTOR
    }
}

enum class StudyMode(val id: String, val title: String, val description: String) {
    ACTIVE_STUDY("ACTIVE_STUDY", "Recuerdo Activo", "Una pregunta a la vez con corrección estricta (a/b/c) y seguimiento."),
    FLASHCARDS("FLASHCARDS", "Tarjetas de Repaso", "Repaso rápido 100% sin conexión priorizando conceptos fallados."),
    EXAM_SIMULATION("EXAM_SIMULATION", "Simulacro de Examen", "Evaluación sin pistas con nota final y lista de temas fallados.");

    companion object {
        fun fromId(id: String): StudyMode = entries.firstOrNull { it.id == id } ?: ACTIVE_STUDY
    }
}

enum class PdfStatus(val id: String, val label: String) {
    INDEXED("INDEXED", "Indexado completo"),
    PARTIAL("PARTIAL", "Progreso parcial"),
    PAUSED_RETRY("PAUSED_RETRY", "Lote pausado"),
    LOCAL_TEXT_ONLY("LOCAL_TEXT_ONLY", "Texto local sin conexión"),
    PROCESSING("PROCESSING", "Procesando lotes"),
    ERROR("ERROR", "Requiere atención");

    companion object {
        fun fromId(id: String): PdfStatus = entries.firstOrNull { it.id == id } ?: LOCAL_TEXT_ONLY
    }
}

data class EvaluationFeedback(
    val isCorrect: Boolean,
    val isPartial: Boolean,
    val scorePercent: Int,
    val whatIsWrong: String,
    val whyIsWrong: String,
    val howToFix: String,
    val followUpQuestion: String,
    val senseiComment: String,
    val missingMaterialInfo: Boolean = false,
    val usedOfflineFallback: Boolean = false
)

data class DiagramNode(
    val id: String,
    val title: String,
    val detail: String,
    val role: String
)

data class ComparisonItem(
    val aspect: String,
    val wrongOrCommonMistake: String,
    val correctConcept: String
)

data class InteractiveVideoStep(
    val stepNumber: Int,
    val title: String,
    val narration: String,
    val visualHighlight: String,
    val checkpointQuestion: String,
    val checkpointOptions: List<String>,
    val correctOptionIndex: Int,
    val remedialBranchExplanation: String,
    val masteryBranchTip: String
)

data class InteractiveVisualGuide(
    val title: String,
    val conceptSummary: String,
    val diagramNodes: List<DiagramNode>,
    val comparisonRows: List<ComparisonItem>,
    val videoSteps: List<InteractiveVideoStep>,
    val usedOfflineFallback: Boolean = false
)

data class PdfBatchProgress(
    val pdfId: Long,
    val currentBatch: Int,
    val totalBatches: Int,
    val message: String,
    val isRetrying: Boolean = false,
    val retryAttempt: Int = 0
)

data class StorageStats(
    val pdfCount: Int,
    val maxPdfLimit: Int = 50,
    val totalBytesUsed: Long,
    val availableDeviceBytes: Long,
    val isLowSpaceWarning: Boolean
)
