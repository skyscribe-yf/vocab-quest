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
            id = "happy_holiday",
            title = "Happy Holiday",
            body = "Last summer our family took a short vacation by the sea. " +
                "The scenery near the camp was fantastic. " +
                "Nothing could take our breath away like the rainbow after the rain.",
            targetWords = listOf("vacation", "camp", "rainbow"),
        ),
        Passage(
            id = "home_chores",
            title = "Home Sweet Home",
            body = "Before guests arrive, we pack up the living room. " +
                "Mom asks us to be careful with things in the bathroom. " +
                "A clean home makes everyone feel comfortable.",
            targetWords = listOf("pack up", "bathroom", "comfortable"),
        ),
        Passage(
            id = "same_or_different",
            title = "Same or Different?",
            body = "Friends do not need to be the same. " +
                "We can compare our hobbies and still enjoy each other. " +
                "Besides sports, we also like music and a good joke.",
            targetWords = listOf("compare", "besides", "joke"),
        ),
        Passage(
            id = "amazing_nature",
            title = "Amazing Nature",
            body = "Bees help plants through pollination in every ecosystem. " +
                "Without them, the climate for food would become worse. " +
                "Scientists feel disappointed when forests disappear.",
            targetWords = listOf("ecosystem", "climate", "disappointed"),
        ),
        Passage(
            id = "delicious_meal",
            title = "A Delicious Meal",
            body = "First, cut up the pepper and mix it with oil in a bowl. " +
                "Then heat the pan and follow the simple recipe. " +
                "A simple meal can still taste fantastic.",
            targetWords = listOf("pepper", "recipe", "simple"),
        ),
        Passage(
            id = "plan_for_yourself",
            title = "Plan for Yourself",
            body = "Yuan wants to become an engineer when she grows up. " +
                "She writes a mini-goal each week and keeps on practicing. " +
                "A clear plan helps her feel more confident.",
            targetWords = listOf("engineer", "plan", "confident"),
        ),
        Passage(
            id = "when_tomorrow_comes",
            title = "When Tomorrow Comes",
            body = "Some students make a prediction about robots in outer space. " +
                "New technology may replace hard jobs and free our creativity. " +
                "Research can mention both hope and risk.",
            targetWords = listOf("prediction", "creativity", "research"),
        ),
        Passage(
            id = "lets_communicate",
            title = "Let's Communicate",
            body = "Good communication means we stay calm and listen. " +
                "If you feel nervous, take a breath before you speak. " +
                "A sincere reply can stop a misunderstanding.",
            targetWords = listOf("communication", "calm", "nervous"),
        ),
        Passage(
            id = "library_borrow",
            title = "At the Library",
            body = "You may borrow two English storybooks today. " +
                "Please do not forget the return date on your card. " +
                "The quiet community room is a good place to read.",
            targetWords = listOf("borrow", "forget", "community"),
        ),
        Passage(
            id = "weekend_budget",
            title = "Weekend Budget",
            body = "Lin made a small budget for the school trip. " +
                "She did not want to feel bored on the bus, so she packed a book. " +
                "Dad will remind her to keep the ticket safe.",
            targetWords = listOf("budget", "bored", "remind"),
        ),
        Passage(
            id = "school_morning",
            title = "At School",
            body = "I meet my classmate at school every day. " +
                "Our teacher writes new words on the whiteboard. " +
                "When the bell rings, we all sit down.",
            targetWords = listOf("classmate", "whiteboard", "bell"),
        ),
        Passage(
            id = "family_dinner",
            title = "Family Fun",
            body = "My grandparent tells a funny story after dinner. " +
                "We laugh a lot and have fun together. " +
                "Different members of the family take turns talking.",
            targetWords = listOf("grandparent", "funny", "have fun"),
        ),
        Passage(
            id = "friend_opinion",
            title = "A Friend's Opinion",
            body = "Please describe your weekend in three sentences. " +
                "Then share your opinion about the movie you watched. " +
                "It is easy to make friends when you listen carefully.",
            targetWords = listOf("describe", "opinion", "make friends"),
        ),
        Passage(
            id = "future_bridge",
            title = "Building a Bridge",
            body = "The class will design a paper bridge for the science fair. " +
                "We must replace weak parts before the final test. " +
                "Working together builds confidence for tomorrow.",
            targetWords = listOf("bridge", "replace", "confidence"),
        ),
    )

    fun byId(id: String): Passage? = all.firstOrNull { it.id == id }
}
