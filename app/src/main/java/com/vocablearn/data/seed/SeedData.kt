package com.vocablearn.data.seed

import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.repository.WordRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Seeds a starter library the first time the app runs (or whenever it's empty). Curated to be
 * child-friendly: short definitions, vivid example sentences, and a few themed decks.
 */
@Singleton
class SeedData @Inject constructor(private val wordRepo: WordRepository) {

    suspend fun seedIfEmpty() {
        if (wordRepo.totalWords() > 0) return

        val starter = wordRepo.createDeck("Starter 100", "Everyday words to begin your quest.", builtIn = true)
        val animals = wordRepo.createDeck("Amazing Animals", "Creatures big and small.", builtIn = true)
        val nature = wordRepo.createDeck("Nature & Weather", "The world outside your window.", builtIn = true)

        wordRepo.addWords(StarterWords.map { it.copy(deckId = starter) })
        wordRepo.addWords(AnimalWords.map { it.copy(deckId = animals) })
        wordRepo.addWords(NatureWords.map { it.copy(deckId = nature) })
    }

    private val w: (String, String, String, String, String, String, Int, String) -> WordEntity = { text, phon, pos, def, ex, exTr, diff, tags ->
        WordEntity(text = text, phonetic = phon, partOfSpeech = pos, definition = def, example = ex, exampleTranslation = exTr, difficulty = diff, tags = tags, source = "seed")
    }

    private val StarterWords = listOf(
        w("brave", "/breɪv/", "adj", "ready to face danger without fear.", "The brave knight rescued the cat from the tree.", "勇敢的骑士把猫从树上救了下来。", 2, "feeling"),
        w("curious", "/ˈkjʊəriəs/", "adj", "eager to learn or know something.", "She is curious about how stars are made.", "她对星星是怎么形成的很好奇。", 2, "feeling"),
        w("giggle", "/ˈɡɪɡl/", "v", "to laugh quietly in a silly way.", "The children giggle at the funny clown.", "孩子们看着滑稽的小丑咯咯笑。", 1, "action"),
        w("enormous", "/ɪˈnɔːrməs/", "adj", "very, very big.", "An enormous elephant walked past our car.", "一头巨大的大象从我们的车旁走过。", 2, "size"),
        w("tiny", "/ˈtaɪni/", "adj", "very small.", "A tiny ant carried a crumb home.", "一只小蚂蚁把面包屑搬回了家。", 1, "size"),
        w("whisper", "/ˈwɪspər/", "v", "to speak very quietly.", "Please whisper so the baby can sleep.", "请小声说话，好让宝宝睡觉。", 1, "action"),
        w("shine", "/ʃaɪn/", "v", "to give out bright light.", "The stars shine in the night sky.", "星星在夜空中闪闪发光。", 1, "action"),
        w("festival", "/ˈfestɪvl/", "n", "a special day of celebration.", "We fly kites at the spring festival.", "我们在春节放风筝。", 2, "event"),
        w("delicious", "/dɪˈlɪʃəs/", "adj", "tasting very good.", "This mango is delicious!", "这个芒果真好吃！", 1, "food"),
        w("journey", "/ˈdʒɜːrni/", "n", "a trip from one place to another.", "Our journey to the beach took two hours.", "我们去海边的旅程花了两个小时。", 3, "travel"),
        w("invent", "/ɪnˈvent/", "v", "to make something new for the first time.", "People invent toys to play with.", "人们发明玩具来玩。", 3, "action"),
        w("ancient", "/ˈeɪnʃənt/", "adj", "very old; from long ago.", "We visited an ancient temple on the mountain.", "我们参观了山上的古寺。", 4, "time"),
        w("collect", "/kəˈlekt/", "v", "to bring things together.", "He likes to collect shiny stones.", "他喜欢收集闪亮的石头。", 1, "action"),
        w("rapid", "/ˈræpɪd/", "adj", "very fast.", "The rapid river rushed over the rocks.", "湍急的河流冲过岩石。", 3, "speed"),
        w("celebrate", "/ˈselɪbreɪt/", "v", "to do something special for a happy event.", "We celebrate birthdays with cake.", "我们用蛋糕庆祝生日。", 2, "action"),
        w("mystery", "/ˈmɪstəri/", "n", "something that is hard to explain.", "The missing cookie is a mystery.", "消失的饼干是个谜。", 4, "idea"),
        w("generous", "/ˈdʒenərəs/", "adj", "happy to share with others.", "My generous friend gave me her snack.", "我慷慨的朋友把她的零食给了我。", 3, "feeling"),
        w("explore", "/ɪkˈsplɔːr/", "v", "to travel to learn about a place.", "Let's explore the garden together.", "我们一起去花园探险吧。", 2, "action"),
        w("courage", "/ˈkɜːrɪdʒ/", "n", "being brave when you are scared.", "It takes courage to ride a bike.", "骑自行车需要勇气。", 3, "idea"),
        w("imagine", "/ɪˈmædʒɪn/", "v", "to make a picture in your mind.", "I imagine flying to the moon.", "我想象飞到月亮上。", 2, "action"),
    )

    private val AnimalWords = listOf(
        w("penguin", "/ˈpeŋɡwɪn/", "n", "a black-and-white bird that swims but cannot fly.", "A penguin slides on the ice belly-first.", "企鹅肚子贴着冰面滑行。", 2, "bird"),
        w("octopus", "/ˈɒktəpəs/", "n", "a sea animal with eight long arms.", "An octopus can change its color to hide.", "章鱼能变色来隐藏自己。", 3, "sea"),
        w("leopard", "/ˈlepərd/", "n", "a big cat with spotted fur.", "The leopard climbs the tree to rest.", "豹子爬到树上休息。", 3, "cat"),
        w("butterfly", "/ˈbʌtərflaɪ/", "n", "a flying insect with large colorful wings.", "A butterfly lands softly on the flower.", "一只蝴蝶轻轻落在花上。", 1, "insect"),
        w("dolphin", "/ˈdɒlfɪn/", "n", "a smart sea animal that loves to play.", "The dolphin jumps high out of the water.", "海豚高高地跃出水面。", 2, "sea"),
        w("hedgehog", "/ˈhedʒhɒɡ/", "n", "a small spiky animal that rolls into a ball.", "The hedgehog curls up to stay safe.", "刺猬蜷成一团来保护自己。", 4, "animal"),
        w("flamingo", "/fləˈmɪŋɡoʊ/", "n", "a tall pink bird that stands on one leg.", "A flamingo turns the water pink as it dances.", "火烈鸟跳舞时把水染成了粉色。", 4, "bird"),
        w("chameleon", "/kəˈmiːliən/", "n", "a lizard that changes color.", "The chameleon turns green on the leaf.", "变色龙在树叶上变成绿色。", 5, "reptile"),
    )

    private val NatureWords = listOf(
        w("rainbow", "/ˈreɪnboʊ/", "n", "colors that arch across the sky after rain.", "A rainbow appears after the storm.", "暴风雨后出现了一道彩虹。", 1, "sky"),
        w("thunder", "/ˈθʌndər/", "n", "the loud sound after lightning.", "The thunder rumbles across the hills.", "雷声在山间轰隆作响。", 2, "weather"),
        w("meadow", "/ˈmedoʊ/", "n", "a field of grass and wild flowers.", "Sheep graze in the green meadow.", "羊群在绿色的草地上吃草。", 3, "land"),
        w("glacier", "/ˈɡleɪʃər/", "n", "a huge, slow-moving river of ice.", "The glacier creeps down the mountain.", "冰川缓缓地从山上滑下。", 5, "ice"),
        w("breeze", "/briːz/", "n", "a soft, gentle wind.", "A cool breeze stirs the leaves.", "一阵凉风吹动了树叶。", 2, "weather"),
        w("volcano", "/vɒlˈkeɪnoʊ/", "n", "a mountain that can send out hot lava.", "The volcano smokes before it wakes up.", "火山醒来前会冒烟。", 3, "land"),
        w("twinkle", "/ˈtwɪŋkl/", "v", "to shine with small flashes of light.", "The lights twinkle on the Christmas tree.", "圣诞树上的灯一闪一闪。", 1, "light"),
        w("avalanche", "/ˈævəlɑːntʃ/", "n", "a mass of snow racing down a mountain.", "An avalanche rumbles down the steep slope.", "雪崩从陡坡上轰隆隆地滑下。", 5, "snow"),
    )
}