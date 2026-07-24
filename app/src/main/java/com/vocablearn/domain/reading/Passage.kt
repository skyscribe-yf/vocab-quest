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
        Passage(
            id = "volcano_watch",
            title = "Volcano Watch",
            body = "The volcano on the island has been quiet for years. " +
                "Scientists observe it every day for small changes. " +
                "If gas builds up underground, it could erupt without much warning.",
            targetWords = listOf("volcano", "observe", "erupt"),
        ),
        Passage(
            id = "space_journey",
            title = "A Journey Into Space",
            body = "The new satellite left Earth on a bright morning. " +
                "It will orbit our planet for many years. " +
                "Far above the clouds, gravity is much weaker.",
            targetWords = listOf("satellite", "orbit", "gravity"),
        ),
        Passage(
            id = "new_app",
            title = "The New App",
            body = "Mia built a small app on her computer this weekend. " +
                "The software uses a simple algorithm to sort her photos. " +
                "Now every device in her house can show the same album.",
            targetWords = listOf("software", "algorithm", "device"),
        ),
        Passage(
            id = "tiny_living_things",
            title = "Tiny Living Things",
            body = "Under the microscope, a drop of pond water looks alive. " +
                "Each tiny cell moves and changes shape. " +
                "Some of the shapes are actually bacteria swimming around.",
            targetWords = listOf("microscope", "cell", "bacteria"),
        ),
        Passage(
            id = "weather_diary",
            title = "Weather Diary",
            body = "Our class keeps a weather diary to study the local climate. " +
                "Every morning we write down the temperature outside. " +
                "On hot days, puddles from the rain quickly evaporate.",
            targetWords = listOf("climate", "temperature", "evaporate"),
        ),
        Passage(
            id = "busy_weekend",
            title = "A Busy Weekend",
            body = "Dad made a schedule for our busy weekend. " +
                "My only chore is feeding the fish before breakfast. " +
                "After that, we follow our normal Saturday routine.",
            targetWords = listOf("schedule", "chore", "routine"),
        ),
        Passage(
            id = "library_visit",
            title = "The Library Visit",
            body = "At the library, you can borrow up to five books at a time. " +
                "Please return them before the date on your card. " +
                "The librarian is always reliable if you forget the rules.",
            targetWords = listOf("borrow", "return", "reliable"),
        ),
        Passage(
            id = "saving_up",
            title = "Saving Up",
            body = "Leo made a budget so he could save for a new bike. " +
                "The shop had a nice discount this week. " +
                "He waited a little longer before he made the purchase.",
            targetWords = listOf("budget", "discount", "purchase"),
        ),
        Passage(
            id = "first_day_nerves",
            title = "First Day Nerves",
            body = "On her first day at the new school, Mia felt anxious. " +
                "She was nervous about meeting new classmates. " +
                "By lunchtime, she already felt more confident.",
            targetWords = listOf("anxious", "nervous", "confident"),
        ),
        Passage(
            id = "a_kind_friend",
            title = "A Kind Friend",
            body = "Anna forgot her homework and felt very sad. " +
                "Her friend showed compassion and offered to help. " +
                "Using empathy, he understood her feelings, and Anna decided to forgive herself for the mistake.",
            targetWords = listOf("compassion", "empathy", "forgive"),
        ),
        Passage(
            id = "essay_practice",
            title = "Essay Practice",
            body = "Mona did not want to start her essay homework. " +
                "However, she knew waiting would only make it harder. " +
                "Although the topic seemed tricky, she therefore built a simple outline first.",
            targetWords = listOf("however", "although", "therefore"),
        ),
    )

    fun byId(id: String): Passage? = all.firstOrNull { it.id == id }
}
