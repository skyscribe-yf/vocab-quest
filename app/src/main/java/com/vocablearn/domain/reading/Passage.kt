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
    val unitId: String = "",
)

object PassageCatalog {
    val all: List<Passage> = listOf(
        p(
            "g7s1_starter1",
            "Hello!",
            "We start the first unit in this section. " +
                "Students greet each other when the bell rings.",
            listOf("unit", "section", "greet"),
        ),
        p(
            "g7s1_starter2",
            "Keep Tidy!",
            "I put a bottle and an eraser next to my key. " +
                "A tidy desk helps everyone find things.",
            listOf("bottle", "eraser", "key"),
        ),
        p(
            "g7s1_starter3",
            "Welcome!",
            "It is fun to play in the yard. " +
                "A rabbit eats a carrot near the fence.",
            listOf("fun", "yard", "carrot"),
        ),
        p(
            "g7s1_u1",
            "You and Me",
            "My classmate is in the same grade. " +
                "Our classroom is full after the bell.",
            listOf("full", "grade", "classmate"),
        ),
        p(
            "g7s1_u2",
            "We're Family!",
            "What does family mean to you? " +
                "My husband hangs his bat by the door.",
            listOf("mean", "husband", "bat"),
        ),
        p(
            "g7s1_u3",
            "My School",
            "The hall in our building is long. " +
                "We walk across the playground after class.",
            listOf("hall", "building", "across"),
        ),
        p(
            "g7s1_u4",
            "My Favourite Subject",
            "I like biology, geography, and history. " +
                "Each subject tells a different story.",
            listOf("biology", "geography", "history"),
        ),
        p(
            "g7s1_u5",
            "Fun Clubs",
            "I want to join a club this term. " +
                "We choose the music club together.",
            listOf("club", "join", "choose"),
        ),
        p(
            "g7s1_u6",
            "A Day in the Life",
            "I take a shower at a quarter to seven. " +
                "Then I brush my teeth and go to school.",
            listOf("quarter", "shower", "brush"),
        ),
        p(
            "g7s1_u7",
            "Happy Birthday!",
            "We celebrate with a surprise cake. " +
                "She wants something special from her friends.",
            listOf("celebrate", "surprise", "something"),
        ),
        p(
            "g7s2_u1",
            "Animal Friends",
            "A fox, a giraffe, and an eagle live in the park story. " +
                "We draw each animal in our notebooks.",
            listOf("fox", "giraffe", "eagle"),
        ),
        p(
            "g7s2_u2",
            "No Rules, No Order",
            "Every class needs a clear rule. " +
                "We follow the order so the room stays calm.",
            listOf("rule", "order", "follow"),
        ),
        p(
            "g7s2_u3",
            "Keep Fit",
            "We stay fit with baseball after school. " +
                "I keep my glove in my bag.",
            listOf("fit", "baseball", "glove"),
        ),
        p(
            "g7s2_u4",
            "Eat Well",
            "Mum cuts watermelon and cabbage for lunch. " +
                "Dad cooks mutton on Sunday.",
            listOf("watermelon", "cabbage", "mutton"),
        ),
        p(
            "g7s2_u5",
            "Here and Now",
            "We ride bikes for a quiet moment. " +
                "A paper dragon flies above the square.",
            listOf("ride", "moment", "dragon"),
        ),
        p(
            "g7s2_u6",
            "Rain or Shine",
            "Dry weather can affect the plants. " +
                "Last night lightning lit the sky.",
            listOf("affect", "dry", "lightning"),
        ),
        p(
            "g7s2_u7",
            "A Day to Remember",
            "Our class visited a museum exhibition. " +
                "A guide showed us the right direction.",
            listOf("museum", "exhibition", "direction"),
        ),
        p(
            "g7s2_u8",
            "Once upon a Time",
            "Once upon a time, a fish took a bite of the net. " +
                "The story still makes us laugh.",
            listOf("upon", "bite", "net"),
        ),
        p(
            "g8s1_u1",
            "Happy Holiday",
            "We stayed at an ancient camp by the river. " +
                "The landscape was quiet after rain.",
            listOf("ancient", "camp", "landscape"),
        ),
        p(
            "g8s1_u2",
            "Home Sweet Home",
            "Please pack your bag in the bathroom. " +
                "Then sort the towels on the shelf.",
            listOf("pack", "bathroom", "sort"),
        ),
        p(
            "g8s1_u3",
            "Same or Different?",
            "Do not compare a shy friend with a lazy one. " +
                "Everyone works in a different way.",
            listOf("compare", "shy", "lazy"),
        ),
        p(
            "g8s1_u4",
            "Amazing Plants and Animals",
            "Moss grows under the redwood trees. " +
                "A cheetah runs across the dry grass.",
            listOf("moss", "redwood", "cheetah"),
        ),
        p(
            "g8s1_u5",
            "What a Delicious Meal!",
            "Mix the pepper in a bowl. " +
                "Then bake the bread until it is gold.",
            listOf("pepper", "mix", "bake"),
        ),
        p(
            "g8s1_u6",
            "Plan for Yourself",
            "Plan for yourself if you want to be an engineer. " +
                "She also likes fashion design.",
            listOf("yourself", "engineer", "fashion"),
        ),
        p(
            "g8s1_u7",
            "When Tomorrow Comes",
            "My prediction is that outer space will look worse without care. " +
                "We should act today.",
            listOf("prediction", "outer", "worse"),
        ),
        p(
            "g8s1_u8",
            "Let's Communicate!",
            "Good communication needs a clear sign. " +
                "The speaker waited for the class to listen.",
            listOf("communication", "sign", "speaker"),
        ),
    )

    fun byId(id: String): Passage? = all.firstOrNull { it.id == id }

    private fun p(unitId: String, title: String, body: String, targets: List<String>) = Passage(
        id = "read_$unitId",
        title = title,
        body = body,
        targetWords = targets,
        unitId = unitId,
    )
}
