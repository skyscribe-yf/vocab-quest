package com.vocablearn.domain.reading

/**
 * Short reading passage built around known vocabulary.
 * // ponytail: seed/template passages only — no LLM generation.
 */
data class Passage(
    val id: String,
    val title: String,
    val body: String,
    val targetWords: List<String>,
)

object PassageCatalog {
    val all: List<Passage> = listOf(
        Passage(
            id = "science_lab",
            title = "The Science Lab",
            body = "Scientists analyze the evidence carefully. " +
                "They look for a pattern that can explain the result. " +
                "A clear hypothesis helps the team plan the next test.",
            targetWords = listOf("analyze", "evidence", "hypothesis"),
        ),
        Passage(
            id = "reef_visit",
            title = "Reef Visit",
            body = "The coral reef is a rich ecosystem full of life. " +
                "Divers must identify each fish before they leave. " +
                "They record every factor that changes the water.",
            targetWords = listOf("ecosystem", "identify", "factor"),
        ),
        Passage(
            id = "class_report",
            title = "Class Report",
            body = "Please summarize the main points of the article. " +
                "Then evaluate which idea is most significant. " +
                "Your teacher will assess your progress at the end.",
            targetWords = listOf("summarize", "evaluate", "assess"),
        ),
    )

    fun byId(id: String): Passage? = all.firstOrNull { it.id == id }
}
