package com.example.model

enum class TtsGender(val label: String) {
    MALE("Masculina"),
    FEMALE("Femenina")
}

enum class AiPersonality(
    val id: String,
    val characterName: String,
    val title: String,
    val subtitle: String,
    val badgeText: String,
    val voiceGenderLabel: String
) {
    STRICT_DRILL(
        id = "STRICT_DRILL",
        characterName = "Toshi",
        title = "Toshi • Evaluador exigente",
        subtitle = "Crítico, directo y sin rodeos; exige recuerdo activo y usa lenguaje fuerte ocasional medido.",
        badgeText = "Toshi",
        voiceGenderLabel = "Voz Masculina 1"
    ),
    CALM_MENTOR(
        id = "CALM_MENTOR",
        characterName = "Sofi",
        title = "Sofi • Tutora paciente",
        subtitle = "Metódica y pedagógica: explica paso a paso y refuerza los conceptos base sin presionar.",
        badgeText = "Sofi",
        voiceGenderLabel = "Voz Femenina"
    ),
    OPTIMISTIC_COACH(
        id = "OPTIMISTIC_COACH",
        characterName = "Marco",
        title = "Marco • Compañero optimista",
        subtitle = "Motivador y ágil: valida aciertos reales sin exagerar y empuja a resolver lo pendiente.",
        badgeText = "Marco",
        voiceGenderLabel = "Voz Masculina 2"
    );

    companion object {
        fun fromId(id: String): AiPersonality = entries.firstOrNull { it.id == id } ?: STRICT_DRILL
    }
}

enum class TtsVoiceProfile(
    val id: String,
    val characterName: String,
    val gender: TtsGender,
    val title: String,
    val subtitle: String,
    val pitch: Float,
    val rateMultiplier: Float
) {
    STRICT_TUTOR(
        id = "STRICT_TUTOR",
        characterName = "Toshi",
        gender = TtsGender.MALE,
        title = "Toshi • Voz Masculina 1 (Firme)",
        subtitle = "Timbre masculino grave y marcado, ritmo directo",
        pitch = 0.87f,
        rateMultiplier = 0.99f
    ),
    ANALYTIC_REVIEWER(
        id = "ANALYTIC_REVIEWER",
        characterName = "Sofi",
        gender = TtsGender.FEMALE,
        title = "Sofi • Voz Femenina (Clara)",
        subtitle = "Timbre femenino calmado, pausado y didáctico",
        pitch = 1.07f,
        rateMultiplier = 0.93f
    ),
    RAPID_COACH(
        id = "RAPID_COACH",
        characterName = "Marco",
        gender = TtsGender.MALE,
        title = "Marco • Voz Masculina 2 (Ágil)",
        subtitle = "Segundo timbre masculino, tono medio y cadencia más ágil",
        pitch = 0.98f,
        rateMultiplier = 1.09f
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
