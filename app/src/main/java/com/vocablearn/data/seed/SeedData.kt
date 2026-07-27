package com.vocablearn.data.seed

import com.vocablearn.data.local.DeckEntity
import com.vocablearn.data.local.WordEntity
import com.vocablearn.data.p2p.SyncIds
import com.vocablearn.data.repository.WordRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Seeds a starter library the first time the app runs, and tops it up on every later launch.
 * Curated to be child-friendly: short definitions, vivid example sentences, and a few themed
 * decks.
 */
@Singleton
class SeedData @Inject constructor(private val wordRepo: WordRepository) {

    /**
     * Ensures the shared starter library exists and is complete. Safe to call on every app
     * start: a first launch creates the decks/words; a later launch whose corpus grew since
     * the install's last run tops up only the shared words/decks still missing (matched by
     * stable syncId), without touching existing rows or resetting any learner's progress.
     */
    suspend fun ensureSeedLibrary() {
        val starter = wordRepo.ensureSharedSeedDeck("Academic Core", "Words from textbooks and academic writing.")
        val animals = wordRepo.ensureSharedSeedDeck("Science & Tech", "Science, nature, and technology terms.")
        val nature = wordRepo.ensureSharedSeedDeck("Daily Life", "Everyday English for conversation and writing.")
        val emotions = wordRepo.ensureSharedSeedDeck("Emotions & Ideas", "Words for feelings, opinions, and abstract ideas.")
        val exam = wordRepo.ensureSharedSeedDeck("Exam Boost", "Connectors and transitions for essays and tests.")
        val grade7 = wordRepo.ensureSharedSeedDeck(
            "Grade 7 · Zhejiang (Sem 1)",
            "First-semester Grade 7 words (PEP).",
        )
        val grade8 = wordRepo.ensureSharedSeedDeck(
            "Grade 8 · Zhejiang (Sem 1)",
            "First-semester Grade 8 words (PEP).",
        )

        wordRepo.addSharedSeedWords(AcademicCoreWords.map { it.copy(deckId = starter) })
        wordRepo.addSharedSeedWords(ScienceTechWords.map { it.copy(deckId = animals) })
        wordRepo.addSharedSeedWords(DailyLifeWords.map { it.copy(deckId = nature) })
        wordRepo.addSharedSeedWords(EmotionsIdeasWords.map { it.copy(deckId = emotions) })
        wordRepo.addSharedSeedWords(ExamBoostWords.map { it.copy(deckId = exam) })
        wordRepo.addSharedSeedWords(ZhejiangGradeSeedWords.grade7Sem1.map { it.copy(deckId = grade7) })
        wordRepo.addSharedSeedWords(ZhejiangGradeSeedWords.grade8Sem1.map { it.copy(deckId = grade8) })
    }

    companion object {
        /**
         * Total built-in seed words across the five curated launch-pack decks.
         * Grade decks are a separate content category and are intentionally excluded so
         * [com.vocablearn.data.seed.SeedDataCorpusSizeTest] can keep locking the P1 target
         * (~250-300) without ballooning when regional packs grow.
         */
        fun totalSeedWordCount(): Int =
            AcademicCoreWords.size +
                ScienceTechWords.size +
                DailyLifeWords.size +
                EmotionsIdeasWords.size +
                ExamBoostWords.size

        /**
         * Every word text across all built-in decks (launch pack + regional grade packs).
         * Used to validate that content built on top of the seed corpus
         * (e.g. [com.vocablearn.domain.reading.PassageCatalog]) only references words that
         * actually exist in the shared library.
         */
        fun allWordTexts(): Set<String> =
            (
                AcademicCoreWords + ScienceTechWords + DailyLifeWords + EmotionsIdeasWords +
                    ExamBoostWords + ZhejiangGradeSeedWords.grade7Sem1 +
                    ZhejiangGradeSeedWords.grade8Sem1
                )
                .map { it.text }
                .toSet()

        private val w: (String, String, String, String, String, String, Int, String) -> WordEntity = { text, phon, pos, def, ex, exTr, diff, tags ->
            WordEntity(
                text = text,
                phonetic = phon,
                partOfSpeech = pos,
                definition = def,
                example = ex,
                exampleTranslation = exTr,
                difficulty = diff,
                tags = tags,
                source = "seed",
                syncId = SyncIds.builtinWord(text),
            )
        }

        private val AcademicCoreWords = listOf(
        w("analyze", "/ˈænəlaɪz/", "v", "to study something closely and carefully.", "We need to analyze the data before we can draw conclusions.", "我们需要先分析数据才能得出结论。", 3, "academic"),
        w("evidence", "/ˈevɪdəns/", "n", "facts or signs that show something is true.", "The scientist found evidence of water on the planet.", "科学家发现了这个星球上有水的证据。", 3, "academic"),
        w("contrast", "/ˈkɒntrɑːst/", "v", "to compare two things to show how they are different.", "The essay contrasts life in the city with life in the countryside.", "这篇文章对比了城市和乡村的生活。", 3, "academic"),
        w("summarize", "/ˈsʌməraɪz/", "v", "to give a short version of something that has been said or written.", "Please summarize the main points of the article.", "请总结这篇文章的主要观点。", 2, "academic"),
        w("hypothesis", "/haɪˈpɒθəsɪs/", "n", "an idea that is suggested as a possible explanation, but has not yet been proved.", "We tested the hypothesis that plants grow faster with music.", "我们测试了植物听音乐会长得更快的假设。", 4, "academic"),
        w("factor", "/ˈfæktər/", "n", "one of the things that influences a result.", "Hard work is a key factor in success.", "努力是成功的关键因素。", 2, "academic"),
        w("significant", "/sɪɡˈnɪfɪkənt/", "adj", "large or important enough to have an effect.", "There was a significant improvement in his test scores.", "他的考试成绩有了显著的提高。", 3, "academic"),
        w("contribute", "/kənˈtrɪbjuːt/", "v", "to give something, especially money or help, together with other people.", "Everyone contributed ideas to the group project.", "每个人都为小组项目贡献了想法。", 3, "academic"),
        w("approach", "/əˈprəʊtʃ/", "n", "a way of dealing with something.", "We need a new approach to solve this math problem.", "我们需要一种新方法来解这道数学题。", 3, "academic"),
        w("determine", "/dɪˈtɜːrmɪn/", "v", "to find out the facts about something.", "Scientists are trying to determine the cause of the disease.", "科学家正在设法确定这种疾病的起因。", 3, "academic"),
        w("interpret", "/ɪnˈtɜːrprɪt/", "v", "to explain the meaning of something.", "How should we interpret these results?", "我们应该如何理解这些结果？", 4, "academic"),
        w("relevant", "/ˈreləvənt/", "adj", "connected with what is happening or being discussed.", "Only include relevant information in your report.", "报告中只包含相关信息。", 3, "academic"),
        w("consequence", "/ˈkɒnsɪkwəns/", "n", "a result of a particular action or situation.", "Pollution has serious consequences for the environment.", "污染对环境有严重的后果。", 3, "academic"),
        w("sufficient", "/səˈfɪʃənt/", "adj", "enough for a particular purpose.", "We have sufficient evidence to support our claim.", "我们有足够的证据支持我们的主张。", 3, "academic"),
        w("establish", "/ɪˈstæblɪʃ/", "v", "to set up or create something that will last.", "The school was established over 100 years ago.", "这所学校建立于100多年前。", 3, "academic"),
        w("demonstrate", "/ˈdemənstreɪt/", "v", "to show clearly that something is true.", "The experiment demonstrates how heat affects metals.", "这个实验展示了热量如何影响金属。", 3, "academic"),
        w("assume", "/əˈsjuːm/", "v", "to think that something is true without proof.", "We cannot assume that everyone agrees with the plan.", "我们不能假设每个人都同意这个计划。", 3, "academic"),
        w("imply", "/ɪmˈplaɪ/", "v", "to suggest something without saying it directly.", "Her silence seemed to imply that she was unhappy.", "她的沉默似乎意味着她不高兴。", 3, "academic"),
        w("justify", "/ˈdʒʌstɪfaɪ/", "v", "to give a good reason for something.", "Can you justify your decision to the committee?", "你能向委员会证明你的决定是合理的吗？", 4, "academic"),
        w("distinguish", "/dɪˈstɪŋɡwɪʃ/", "v", "to notice the difference between two things.", "Can you distinguish between these two species of birds?", "你能区分这两种鸟吗？", 3, "academic"),
        w("assess", "/əˈses/", "v", "to judge the quality, importance, or value of something.", "The teacher will assess your progress at the end of term.", "老师会在学期末评估你的进步。", 3, "academic"),
        w("evaluate", "/ɪˈvæljueɪt/", "v", "to form an opinion about something after careful thought.", "We need to evaluate the pros and cons of each option.", "我们需要评估每个选项的利弊。", 3, "academic"),
        w("confirm", "/kənˈfɜːrm/", "v", "to say that something is definitely true.", "Can you confirm that the meeting is at 2 PM?", "你能确认会议是在下午两点吗？", 2, "academic"),
        w("modify", "/ˈmɒdɪfaɪ/", "v", "to change something slightly.", "We need to modify the design to make it safer.", "我们需要修改设计使其更安全。", 3, "academic"),
        w("emphasize", "/ˈemfəsaɪz/", "v", "to give special importance to something.", "The teacher emphasized the importance of regular practice.", "老师强调了定期练习的重要性。", 3, "academic"),
        w("illustrate", "/ˈɪləstreɪt/", "v", "to make something clear by giving examples or pictures.", "The diagram illustrates how the machine works.", "这张图说明了机器是如何工作的。", 3, "academic"),
        w("identify", "/aɪˈdentɪfaɪ/", "v", "to recognize and name someone or something.", "Can you identify the main character in the story?", "你能识别出故事的主要角色吗？", 2, "academic"),
        w("recognize", "/ˈrekəɡnaɪz/", "v", "to know someone or something because you have seen them before.", "I didn't recognize her with her new haircut.", "她换了新发型我没认出来。", 2, "academic"),
        w("compare", "/kəmˈpeər/", "v", "to look at two or more things to see how they are similar or different.", "Let's compare the two poems to see their differences.", "让我们比较这两首诗，看看它们的不同之处。", 2, "academic"),
        w("describe", "/dɪˈskraɪb/", "v", "to say what something is like.", "Can you describe the picture in detail?", "你能详细描述这幅画吗？", 1, "academic"),
        w("explain", "/ɪkˈspleɪn/", "v", "to make something clear by giving details.", "The teacher explained the rule again.", "老师又解释了一遍这个规则。", 1, "academic"),
        w("define", "/dɪˈfaɪn/", "v", "to say exactly what a word or idea means.", "The dictionary defines the word clearly.", "字典清楚地定义了这个词。", 2, "academic"),
        w("classify", "/ˈklæsɪfaɪ/", "v", "to arrange things into groups based on shared features.", "Scientists classify animals into different groups.", "科学家把动物分成不同的类别。", 3, "academic"),
        w("categorize", "/ˈkætəɡəraɪz/", "v", "to put things into groups according to type.", "We categorize animals by their species.", "我们按物种给动物分类。", 3, "academic"),
        w("predict", "/prɪˈdɪkt/", "v", "to say what will happen in the future.", "It's hard to predict the weather next week.", "很难预测下周的天气。", 2, "academic"),
        w("conclude", "/kənˈkluːd/", "v", "to decide something after considering the facts.", "We can conclude that exercise improves memory.", "我们可以得出结论，运动能提高记忆力。", 3, "academic"),
        w("observe", "/əbˈzɜːrv/", "v", "to watch someone or something carefully.", "We observe the ants building their nest.", "我们观察蚂蚁筑巢。", 2, "academic"),
        w("investigate", "/ɪnˈvestɪɡeɪt/", "v", "to study something carefully to find out the truth.", "The team will investigate the cause of the fire.", "团队将调查火灾的原因。", 3, "academic"),
        w("research", "/rɪˈsɜːrtʃ/", "n", "careful study to find out new information.", "Her research focuses on ocean pollution.", "她的研究专注于海洋污染。", 3, "academic"),
        w("survey", "/ˈsɜːrveɪ/", "n", "a set of questions to collect information from people.", "The survey asked students about their study habits.", "这项调查询问学生的学习习惯。", 3, "academic"),
        w("statistic", "/stəˈtɪstɪk/", "n", "a fact based on numbers, often about a group of people.", "The statistic shows that reading scores are rising.", "这个统计数据显示阅读成绩正在提高。", 4, "academic"),
        w("principle", "/ˈprɪnsəpl/", "n", "a basic rule or truth that explains how something works.", "The principle of gravity explains why things fall.", "重力原理解释了为什么东西会下落。", 4, "academic"),
        w("theory", "/ˈθɪəri/", "n", "an idea that explains something, based on general principles.", "Darwin's theory changed how we understand life.", "达尔文的理论改变了我们对生命的理解。", 3, "academic"),
        w("concept", "/ˈkɒnsept/", "n", "an idea or a basic principle.", "Zero is a difficult concept for young children.", "零对幼儿来说是一个难懂的概念。", 3, "academic"),
        w("context", "/ˈkɒntekst/", "n", "the situation or background that helps explain something.", "You need more context to understand the joke.", "你需要更多背景信息才能理解这个笑话。", 3, "academic"),
        w("clarify", "/ˈklærɪfaɪ/", "v", "to make something easier to understand.", "Could you clarify what you mean by that?", "你能澄清一下你的意思吗？", 3, "academic"),
        w("outline", "/ˈaʊtlaɪn/", "n", "a short plan showing the main points of something.", "Write an outline before you start the essay.", "开始写文章前先列一个提纲。", 2, "academic"),
        w("reference", "/ˈrefrəns/", "n", "a source of information that supports a statement.", "Always include a reference for your quotes.", "引用时一定要注明出处。", 3, "academic"),
        w("cite", "/saɪt/", "v", "to mention a source as evidence for what you say.", "You should cite the website where you found this fact.", "你应该注明你找到这个事实的网站。", 3, "academic"),
        w("paraphrase", "/ˈpærəfreɪz/", "v", "to express something using different words.", "Paraphrase the paragraph in your own words.", "用你自己的话来复述这段话。", 3, "academic"),
        w("compose", "/kəmˈpəʊz/", "v", "to create or write something, like music or an essay.", "She will compose a short story for the contest.", "她将为比赛写一篇短篇小说。", 3, "academic"),
        w("structure", "/ˈstrʌktʃər/", "n", "the way parts of something are arranged.", "The structure of the essay has three parts.", "这篇文章的结构分三部分。", 3, "academic"),
        w("summary", "/ˈsʌməri/", "n", "a short statement giving the main points.", "Write a one-paragraph summary of the chapter.", "写一段这一章的摘要。", 2, "academic"),
        w("abstract", "/ˈæbstrækt/", "adj", "existing as an idea, not a physical thing.", "Justice is an abstract idea, not something you can touch.", "正义是一个抽象的概念，不是能摸到的东西。", 4, "academic"),
        w("logical", "/ˈlɒdʒɪkəl/", "adj", "based on clear reasoning.", "Her argument was logical and easy to follow.", "她的论点合乎逻辑，很容易理解。", 3, "academic"),
        w("accurate", "/ˈækjərət/", "adj", "correct and exact.", "Make sure your measurements are accurate.", "确保你的测量是准确的。", 2, "academic"),
        w("valid", "/ˈvælɪd/", "adj", "based on truth or sound reasoning.", "Is his excuse for being late valid?", "他迟到的理由站得住脚吗？", 3, "academic"),
        w("objective", "/əbˈdʒektɪv/", "adj", "based on facts, not feelings or opinions.", "A good report should stay objective.", "好的报告应该保持客观。", 4, "academic"),
        w("subjective", "/səbˈdʒektɪv/", "adj", "based on personal feelings or opinions.", "Choosing a favorite color is subjective.", "选择最喜欢的颜色是主观的。", 4, "academic"),
        w("quote", "/kwəʊt/", "v", "to repeat exactly what someone said or wrote.", "She will quote a famous scientist in her essay.", "她将在文章中引用一位著名科学家的话。", 2, "academic"),
    )

    private val ScienceTechWords = listOf(
        w("molecule", "/ˈmɒlɪkjuːl/", "n", "the smallest unit of a chemical substance.", "A water molecule has two hydrogen atoms and one oxygen atom.", "水分子有两个氢原子和一个氧原子。", 4, "science"),
        w("orbit", "/ˈɔːrbɪt/", "v", "to move around a planet, star, or moon in a curved path.", "The Earth orbits the Sun once every 365 days.", "地球每365天绕太阳一周。", 3, "science"),
        w("gravity", "/ˈɡrævəti/", "n", "the force that pulls objects toward each other.", "Gravity keeps us on the ground.", "重力让我们留在地面上。", 2, "science"),
        w("circuit", "/ˈsɜːrkɪt/", "n", "a complete path through which electricity flows.", "The light won't work because the circuit is broken.", "灯不亮是因为电路断了。", 3, "tech"),
        w("algorithm", "/ˈælɡərɪðm/", "n", "a set of steps for solving a problem.", "Social media uses algorithms to suggest content.", "社交媒体使用算法推荐内容。", 4, "tech"),
        w("renewable", "/rɪˈnjuːəbl/", "adj", "describes energy that can be replaced naturally.", "Solar power is a renewable source of energy.", "太阳能是一种可再生能源。", 3, "science"),
        w("extinct", "/ɪkˈstɪŋkt/", "adj", "no longer existing; a species that has died out.", "Dinosaurs became extinct millions of years ago.", "恐龙在几百万年前灭绝了。", 3, "science"),
        w("atom", "/ˈætəm/", "n", "the smallest part of an element that can exist.", "Everything is made up of tiny particles called atoms.", "一切都是由叫做原子的微小粒子组成的。", 4, "science"),
        w("velocity", "/vəˈlɒsəti/", "n", "the speed of something in a particular direction.", "The rocket reached a velocity of 28,000 km per hour.", "火箭达到了每小时28000公里的速度。", 4, "science"),
        w("friction", "/ˈfrɪkʃən/", "n", "the resistance when two surfaces rub together.", "Friction between the tires and the road helps cars stop.", "轮胎和路面之间的摩擦力帮助汽车停下来。", 3, "science"),
        w("particle", "/ˈpɑːrtɪkl/", "n", "a very small piece of something.", "Dust particles floated in the beam of sunlight.", "尘埃颗粒在阳光光束中漂浮。", 3, "science"),
        w("organism", "/ˈɔːrɡənɪzm/", "n", "a living thing such as a plant, animal, or bacteria.", "A butterfly is a living organism with a complex life cycle.", "蝴蝶是一种有着复杂生命周期的生物。", 3, "science"),
        w("cell", "/sel/", "n", "the smallest living unit of an organism.", "Under the microscope, we can see the plant cells clearly.", "在显微镜下，我们可以清晰地看到植物细胞。", 3, "science"),
        w("ecosystem", "/ˈiːkəʊsɪstəm/", "n", "all the living things in an area and how they affect each other.", "Coral reefs are one of the most diverse ecosystems on Earth.", "珊瑚礁是地球上最多样化的生态系统之一。", 4, "science"),
        w("fossil", "/ˈfɒsəl/", "n", "remains of a plant or animal from millions of years ago.", "We found a fossil of a fish in the rock.", "我们在岩石中发现了一条鱼的化石。", 2, "science"),
        w("climate", "/ˈklaɪmət/", "n", "the general weather conditions in a place.", "Climate change is affecting weather patterns worldwide.", "气候变化正在影响全球的天气模式。", 3, "science"),
        w("satellite", "/ˈsætəlaɪt/", "n", "a machine sent into space that moves around Earth.", "Weather satellites help us predict storms.", "气象卫星帮助我们预测暴风雨。", 3, "tech"),
        w("software", "/ˈsɒftweər/", "n", "programs that a computer uses to do tasks.", "We need to update the software on our computers.", "我们需要更新电脑上的软件。", 2, "tech"),
        w("hardware", "/ˈhɑːrdweər/", "n", "the physical parts of a computer.", "The hardware includes the keyboard, screen, and processor.", "硬件包括键盘、屏幕和处理器。", 2, "tech"),
        w("data", "/ˈdeɪtə/", "n", "facts or information used for making decisions.", "Scientists collected data on ocean temperatures.", "科学家收集了海洋温度的数据。", 3, "tech"),
        w("network", "/ˈnetwɜːrk/", "n", "a group of connected computers or people.", "The school has a wireless network for students.", "学校为学生提供无线网络。", 2, "tech"),
        w("device", "/dɪˈvaɪs/", "n", "a piece of equipment made for a specific purpose.", "This device can measure your heart rate.", "这个设备可以测量你的心率。", 2, "tech"),
        w("photosynthesis", "/ˌfəʊtəʊˈsɪnθəsɪs/", "n", "the process by which plants make food using sunlight.", "Photosynthesis allows plants to turn sunlight into energy.", "光合作用让植物把阳光转化为能量。", 4, "science"),
        w("habitat", "/ˈhæbɪtæt/", "n", "the natural home of an animal or plant.", "The rainforest is the habitat of many rare species.", "热带雨林是许多稀有物种的栖息地。", 3, "science"),
        w("species", "/ˈspiːʃiːz/", "n", "a group of living things that can breed together.", "There are thousands of species of beetles.", "有成千上万种甲虫。", 3, "science"),
        w("evolve", "/ɪˈvɒlv/", "v", "to change gradually over a long time.", "Many animals evolve to survive in their environment.", "许多动物为了在环境中生存而进化。", 4, "science"),
        w("mineral", "/ˈmɪnərəl/", "n", "a natural solid substance found in rocks or soil.", "Iron is a mineral used to make steel.", "铁是一种用来制造钢的矿物。", 3, "science"),
        w("volcano", "/vɒlˈkeɪnəʊ/", "n", "a mountain that can erupt with lava and ash.", "The volcano erupted and covered the town in ash.", "火山爆发，将小镇覆盖在灰烬中。", 2, "science"),
        w("erupt", "/ɪˈrʌpt/", "v", "to burst out suddenly, like a volcano.", "Scientists warned the volcano might erupt soon.", "科学家警告说火山可能很快就会爆发。", 3, "science"),
        w("current", "/ˈkʌrənt/", "n", "a steady flow of water, air, or electricity.", "A strong current pulled the boat off course.", "强劲的水流把船冲离了航线。", 3, "science"),
        w("magnetic", "/mæɡˈnetɪk/", "adj", "having the power to attract iron or steel.", "A magnetic compass always points north.", "磁性指南针总是指向北方。", 3, "science"),
        w("energy", "/ˈenərdʒi/", "n", "the power to do work or make things happen.", "Wind energy is clean and renewable.", "风能是清洁的可再生能源。", 2, "science"),
        w("temperature", "/ˈtemprətʃər/", "n", "how hot or cold something is.", "The temperature dropped below zero last night.", "昨晚气温降到了零度以下。", 2, "science"),
        w("evaporate", "/ɪˈvæpəreɪt/", "v", "to change from liquid into vapor.", "The puddle will evaporate in the hot sun.", "水坑会在炎热的阳光下蒸发。", 3, "science"),
        w("condense", "/kənˈdens/", "v", "to change from a gas into a liquid.", "Water vapor can condense into clouds high in the sky.", "水蒸气会在高空凝结成云。", 4, "science"),
        w("solid", "/ˈsɒlɪd/", "n", "a substance that keeps its shape, unlike liquid or gas.", "Ice is water in its solid form.", "冰是水的固态形式。", 2, "science"),
        w("liquid", "/ˈlɪkwɪd/", "n", "a substance that flows freely, like water.", "Milk is a liquid you can pour.", "牛奶是一种可以倒出来的液体。", 2, "science"),
        w("vapor", "/ˈveɪpər/", "n", "a gas made from a liquid or solid, like steam.", "Steam is water vapor rising from boiling water.", "蒸汽是从沸水中升起的水蒸气。", 3, "science"),
        w("nutrient", "/ˈnjuːtriənt/", "n", "a substance that helps living things grow.", "Vegetables are full of nutrients your body needs.", "蔬菜富含身体所需的营养素。", 3, "science"),
        w("digest", "/daɪˈdʒest/", "v", "to break down food in the body.", "It takes a few hours to digest a big meal.", "消化一顿大餐需要几个小时。", 3, "science"),
        w("skeleton", "/ˈskelɪtən/", "n", "the frame of bones that supports a body.", "The human skeleton has 206 bones.", "人体骨骼有206块骨头。", 2, "science"),
        w("bacteria", "/bækˈtɪəriə/", "n", "tiny living things too small to see without a microscope.", "Some bacteria can make you sick.", "有些细菌会让人生病。", 3, "science"),
        w("virus", "/ˈvaɪərəs/", "n", "a tiny germ that can cause disease.", "The virus spread quickly through the school.", "病毒在学校里迅速传播。", 3, "science"),
        w("vaccine", "/ˈvæksiːn/", "n", "medicine that helps protect the body from a disease.", "The vaccine protects children from measles.", "疫苗能保护儿童免受麻疹侵害。", 3, "science"),
        w("gene", "/dʒiːn/", "n", "a part of a cell that decides traits like eye color.", "A gene determines whether your eyes are brown or blue.", "基因决定你的眼睛是棕色还是蓝色。", 4, "science"),
        w("telescope", "/ˈtelɪskəʊp/", "n", "a tool used to see faraway objects, like stars.", "We used a telescope to look at the moon.", "我们用望远镜观察月亮。", 2, "tech"),
        w("microscope", "/ˈmaɪkrəskəʊp/", "n", "a tool used to see very small things.", "The microscope let us see tiny cells.", "显微镜让我们看到微小的细胞。", 2, "tech"),
        w("robot", "/ˈrəʊbɒt/", "n", "a machine that can be programmed to do tasks.", "The robot can vacuum the whole house by itself.", "这个机器人可以自己打扫整个房子。", 2, "tech"),
        w("sensor", "/ˈsensər/", "n", "a device that detects light, heat, or motion.", "A sensor turns on the light when someone walks by.", "传感器在有人经过时会打开灯。", 3, "tech"),
        w("battery", "/ˈbætəri/", "n", "a device that stores electricity to power things.", "My phone's battery is almost dead.", "我手机的电池快没电了。", 2, "tech"),
        w("wireless", "/ˈwaɪərləs/", "adj", "working without wires or cables.", "We connected to a wireless network at the cafe.", "我们连接到了咖啡馆的无线网络。", 2, "tech"),
        w("upload", "/ʌpˈləʊd/", "v", "to send data from a device to the internet.", "Please upload your photos to the shared folder.", "请把你的照片上传到共享文件夹。", 2, "tech"),
        w("download", "/ˌdaʊnˈləʊd/", "v", "to copy data from the internet onto a device.", "You can download the app for free.", "你可以免费下载这个应用。", 1, "tech"),
        w("server", "/ˈsɜːrvər/", "n", "a computer that stores data for other computers to use.", "The website went down because the server crashed.", "服务器崩溃导致网站宕机。", 3, "tech"),
        w("code", "/kəʊd/", "n", "instructions written for a computer to follow.", "She wrote code to make the game work.", "她编写了代码让游戏运行起来。", 2, "tech"),
        w("digital", "/ˈdɪdʒɪtəl/", "adj", "using computer technology, not physical or analog.", "We keep digital copies of all our photos.", "我们保存所有照片的数字副本。", 2, "tech"),
        w("innovation", "/ˌɪnəˈveɪʃən/", "n", "a new idea, method, or invention.", "The smartphone was a huge innovation.", "智能手机是一项巨大的创新。", 4, "tech"),
        w("invent", "/ɪnˈvent/", "v", "to design or create something new.", "Thomas Edison invented the light bulb.", "托马斯·爱迪生发明了灯泡。", 2, "tech"),
        w("mechanism", "/ˈmekənɪzəm/", "n", "a set of moving parts that work together.", "The clock's mechanism has many small gears.", "这个时钟的机械装置有许多小齿轮。", 4, "tech"),
        w("laboratory", "/ˈlæbərətɔːri/", "n", "a room with equipment for scientific experiments.", "We tested the water sample in the laboratory.", "我们在实验室测试了水样。", 3, "science"),
    )

    private val DailyLifeWords = listOf(
        w("schedule", "/ˈʃedjuːl/", "n", "a plan of things that will happen and when.", "My class schedule is very busy this semester.", "我这学期的课表很满。", 2, "daily"),
        w("afford", "/əˈfɔːrd/", "v", "to have enough money to buy something.", "We can't afford to go on vacation this year.", "我们今年负担不起去度假的费用。", 3, "daily"),
        w("convince", "/kənˈvɪns/", "v", "to make someone believe something is true.", "She convinced her parents to let her study abroad.", "她说服了父母让她出国留学。", 3, "daily"),
        w("appreciate", "/əˈpriːʃieɪt/", "v", "to be grateful for something.", "I really appreciate your help with my homework.", "我非常感谢你帮我做作业。", 2, "daily"),
        w("hesitate", "/ˈhezɪteɪt/", "v", "to pause before doing something because you are unsure.", "Don't hesitate to ask if you need any help.", "需要帮忙的话尽管问，别犹豫。", 3, "daily"),
        w("recommend", "/ˌrekəˈmend/", "v", "to suggest that something is good or useful.", "I recommend trying the chocolate cake — it's delicious!", "我推荐试试巧克力蛋糕——它很好吃！", 2, "daily"),
        w("arrange", "/əˈreɪndʒ/", "v", "to organize or make plans for something.", "We need to arrange a meeting for next week.", "我们需要安排下周的一次会议。", 3, "daily"),
        w("guarantee", "/ˌɡærənˈtiː/", "v", "to promise that something will happen or be true.", "The company guarantees that the product will last five years.", "公司保证产品能用五年。", 3, "daily"),
        w("replace", "/rɪˈpleɪs/", "v", "to put something new in the place of something old.", "We need to replace the broken light bulb.", "我们需要更换坏了的灯泡。", 2, "daily"),
        w("purchase", "/ˈpɜːrtʃəs/", "v", "to buy something.", "You can purchase tickets online or at the door.", "你可以在网上或门口购票。", 2, "daily"),
        w("complain", "/kəmˈpleɪn/", "v", "to say that you are not satisfied with something.", "The customers complained about the slow service.", "顾客抱怨服务太慢了。", 2, "daily"),
        w("regret", "/rɪˈɡret/", "v", "to feel sorry about something you did or didn't do.", "I regret not studying harder for the exam.", "我后悔没有更努力地为考试学习。", 3, "feeling"),
        w("manage", "/ˈmænɪdʒ/", "v", "to succeed in doing something difficult.", "She managed to finish the report before the deadline.", "她设法在截止日期前完成了报告。", 2, "daily"),
        w("refuse", "/rɪˈfjuːz/", "v", "to say that you will not do or accept something.", "He refused to admit that he was wrong.", "他拒绝承认自己错了。", 2, "daily"),
        w("suggest", "/səˈdʒest/", "v", "to offer an idea or plan for someone to consider.", "What do you suggest we do this weekend?", "你建议我们这个周末做什么？", 1, "daily"),
        w("persuade", "/pərˈsweɪd/", "v", "to make someone decide to do something.", "I persuaded my sister to join the school club with me.", "我说服了妹妹和我一起参加学校社团。", 3, "daily"),
        w("insist", "/ɪnˈsɪst/", "v", "to say firmly that something must be done.", "My mother insists that I finish my homework before playing.", "我妈妈坚持让我先完成作业再玩。", 3, "daily"),
        w("announce", "/əˈnaʊns/", "v", "to tell people something officially.", "The principal announced the winners of the competition.", "校长宣布了比赛的获胜者。", 2, "daily"),
        w("interrupt", "/ˌɪntəˈrʌpt/", "v", "to stop someone from speaking by saying or doing something.", "Please don't interrupt while others are talking.", "别人说话时请不要打断。", 2, "daily"),
        w("negotiate", "/nɪˈɡəʊʃieɪt/", "v", "to discuss something formally to reach an agreement.", "The two countries are negotiating a trade agreement.", "两国正在谈判一项贸易协议。", 4, "daily"),
        w("estimate", "/ˈestɪmeɪt/", "v", "to guess a number or amount based on available information.", "We estimate that the project will take three months.", "我们估计这个项目需要三个月。", 3, "daily"),
        w("obtain", "/əbˈteɪn/", "v", "to get something, especially after effort.", "You need permission to obtain a copy of your medical records.", "你需要许可才能获取你的医疗记录副本。", 3, "daily"),
        w("borrow", "/ˈbɒrəʊ/", "v", "to take something to use for a while, planning to give it back.", "Can I borrow your pencil for a minute?", "我能借用一下你的铅笔吗？", 1, "daily"),
        w("lend", "/lend/", "v", "to give something to someone for a while.", "Could you lend me some money for lunch?", "你能借我一些钱吃午饭吗？", 2, "daily"),
        w("return", "/rɪˈtɜːrn/", "v", "to give something back.", "Please return the library book by Friday.", "请在周五前归还图书馆的书。", 1, "daily"),
        w("deliver", "/dɪˈlɪvər/", "v", "to bring something to a place or person.", "The mail carrier delivers letters every morning.", "邮递员每天早上送信。", 2, "daily"),
        w("package", "/ˈpækɪdʒ/", "n", "a box or wrapped item sent by mail.", "A package arrived for you this morning.", "今天早上有一个包裹给你送到了。", 1, "daily"),
        w("reserve", "/rɪˈzɜːrv/", "v", "to arrange to have something kept for you.", "We should reserve a table at the restaurant.", "我们应该在餐厅预订一张桌子。", 2, "daily"),
        w("cancel", "/ˈkænsəl/", "v", "to say that something planned will not happen.", "We had to cancel the trip because of the storm.", "因为暴风雨我们不得不取消了旅行。", 1, "daily"),
        w("postpone", "/pəʊstˈpəʊn/", "v", "to change something to a later time.", "We may postpone the game because of rain.", "我们可能会因为下雨而推迟比赛。", 3, "daily"),
        w("remind", "/rɪˈmaɪnd/", "v", "to help someone remember something.", "Please remind me to buy milk.", "请提醒我买牛奶。", 1, "daily"),
        w("forget", "/fərˈɡet/", "v", "to fail to remember something.", "Don't forget your umbrella — it might rain.", "别忘了带伞——可能会下雨。", 1, "daily"),
        w("mention", "/ˈmenʃən/", "v", "to talk about something briefly.", "Please mention any allergies before the trip.", "出发前请提及任何过敏情况。", 2, "daily"),
        w("compliment", "/ˈkɒmplɪmənt/", "n", "a nice thing you say about someone.", "He gave her a compliment on her new haircut.", "他称赞了她的新发型。", 2, "daily"),
        w("apologize", "/əˈpɒlədʒaɪz/", "v", "to say sorry for something you did.", "He should apologize for being late to the meeting.", "他应该为开会迟到而道歉。", 2, "daily"),
        w("forgive", "/fərˈɡɪv/", "v", "to stop being angry with someone for something they did.", "It's important to forgive your friends when they make mistakes.", "朋友犯错时原谅他们很重要。", 2, "daily"),
        w("celebrate", "/ˈselɪbreɪt/", "v", "to do something special to show that a day or event is important.", "We will celebrate her birthday with a big cake.", "我们将用一个大蛋糕庆祝她的生日。", 1, "daily"),
        w("volunteer", "/ˌvɒlənˈtɪər/", "v", "to offer to do something without being paid.", "She likes to volunteer at the animal shelter every weekend.", "她喜欢每个周末在动物收容所做志愿者。", 3, "daily"),
        w("donate", "/dəʊˈneɪt/", "v", "to give something to help others.", "We can donate old clothes to charity.", "我们可以把旧衣服捐给慈善机构。", 2, "daily"),
        w("neighbor", "/ˈneɪbər/", "n", "a person who lives near you.", "Our neighbor waters our plants when we travel.", "我们旅行时邻居会帮我们浇花。", 1, "daily"),
        w("community", "/kəˈmjuːnəti/", "n", "a group of people living in the same area.", "The whole community helped clean up the park.", "整个社区都来帮忙清理公园。", 3, "daily"),
        w("tradition", "/trəˈdɪʃən/", "n", "a custom passed down through generations.", "It's a family tradition to bake cookies together.", "一起烤饼干是我们家的传统。", 3, "daily"),
        w("habit", "/ˈhæbɪt/", "n", "something you do regularly, often without thinking.", "Brushing your teeth twice a day is a good habit.", "每天刷两次牙是个好习惯。", 1, "daily"),
        w("routine", "/ruːˈtiːn/", "n", "a regular set of things you do in order.", "Her morning routine includes exercise and breakfast.", "她的晨间惯例包括锻炼和吃早餐。", 2, "daily"),
        w("errand", "/ˈerənd/", "n", "a short trip to do a small task.", "I need to run an errand after school.", "放学后我需要去办一件事情。", 3, "daily"),
        w("chore", "/tʃɔːr/", "n", "a small job done regularly at home.", "Washing the dishes is my least favorite chore.", "洗碗是我最不喜欢的家务活。", 2, "daily"),
        w("budget", "/ˈbʌdʒɪt/", "n", "a plan for how to spend money.", "We made a budget for the school trip.", "我们为学校旅行制定了预算。", 3, "daily"),
        w("discount", "/ˈdɪskaʊnt/", "n", "a reduction in the usual price.", "We got a discount because we bought two tickets.", "因为买了两张票我们享受了折扣。", 2, "daily"),
        w("receipt", "/rɪˈsiːt/", "n", "a paper that shows you paid for something.", "Keep your receipt in case you need to return the item.", "留好你的收据以防你需要退货。", 2, "daily"),
        w("deadline", "/ˈdedlaɪn/", "n", "the latest time by which something must be finished.", "The deadline for the essay is next Monday.", "这篇文章的截止日期是下周一。", 2, "daily"),
        w("punctual", "/ˈpʌŋktʃuəl/", "adj", "arriving or doing something at the expected time.", "Being punctual shows respect for other people's time.", "守时体现了对他人时间的尊重。", 3, "daily"),
        w("reliable", "/rɪˈlaɪəbl/", "adj", "able to be trusted to do what is expected.", "My older sister is very reliable — she always keeps her promises.", "我姐姐非常可靠——她总是信守承诺。", 3, "daily"),
        w("considerate", "/kənˈsɪdərət/", "adj", "thinking about the feelings of other people.", "It was considerate of him to hold the door open.", "他为别人扶着门，真是体贴。", 3, "daily"),
        w("polite", "/pəˈlaɪt/", "adj", "having good manners; respectful to others.", "It's polite to say thank you.", "说谢谢是有礼貌的表现。", 1, "daily"),
        w("rude", "/ruːd/", "adj", "not polite; not showing respect for others.", "It's rude to interrupt when someone is talking.", "打断别人说话是不礼貌的。", 1, "daily"),
        w("patient", "/ˈpeɪʃənt/", "adj", "able to wait calmly without getting annoyed.", "You need to be patient while the bread bakes.", "面包烤的时候你需要耐心等待。", 2, "daily"),
        w("flexible", "/ˈfleksəbl/", "adj", "able to change or adapt easily.", "Our schedule is flexible, so we can meet anytime this week.", "我们的日程很灵活，这周随时都可以见面。", 3, "daily"),
        w("independent", "/ˌɪndɪˈpendənt/", "adj", "able to do things without help from others.", "She became more independent after learning to cook.", "她学会做饭后变得更独立了。", 3, "daily"),
        w("cooperate", "/kəʊˈɒpəreɪt/", "v", "to work together with others toward a shared goal.", "The two teams need to cooperate to finish the project on time.", "两个团队需要合作才能按时完成项目。", 3, "daily"),
        w("share", "/ʃeər/", "v", "to use or have something together with others.", "We always share our lunch with new students.", "我们总是和新同学分享午餐。", 1, "daily"),
    )

    private val EmotionsIdeasWords = listOf(
        w("anxious", "/ˈæŋkʃəs/", "adj", "feeling worried or nervous.", "She felt anxious before her first day at the new school.", "在新学校的第一天前她感到很焦虑。", 3, "feeling"),
        w("confident", "/ˈkɒnfɪdənt/", "adj", "feeling sure about your own abilities.", "After lots of practice, he felt confident on stage.", "经过大量练习，他在舞台上很自信。", 2, "feeling"),
        w("inspire", "/ɪnˈspaɪər/", "v", "to make someone want to do something.", "Her teacher inspired her to become a scientist.", "她的老师激励她成为了科学家。", 3, "feeling"),
        w("prejudice", "/ˈpredʒudɪs/", "n", "an unfair opinion about someone based on their group.", "We must fight against prejudice in all its forms.", "我们必须反对一切形式的偏见。", 4, "idea"),
        w("perspective", "/pərˈspektɪv/", "n", "a way of thinking about something.", "Travel gives you a new perspective on life.", "旅行给你带来新的人生视角。", 3, "idea"),
        w("frustrate", "/frʌsˈtreɪt/", "v", "to make someone feel annoyed because they cannot do something.", "Technical problems can frustrate even experienced users.", "技术问题会让经验丰富的用户感到沮丧。", 3, "feeling"),
        w("embarrassed", "/ɪmˈbærəst/", "adj", "feeling ashamed or shy.", "He felt embarrassed when he tripped in front of everyone.", "他在大家面前绊倒时感到很尴尬。", 2, "feeling"),
        w("curious", "/ˈkjʊəriəs/", "adj", "eager to know or learn something.", "Children are naturally curious about the world.", "孩子们天生对世界充满好奇。", 2, "feeling"),
        w("determined", "/dɪˈtɜːrmɪnd/", "adj", "wanting to do something very much and not letting anything stop you.", "She was determined to win the race.", "她决心赢得这场比赛。", 2, "feeling"),
        w("grateful", "/ˈɡreɪtfʊl/", "adj", "feeling or showing thanks.", "I'm so grateful for all your support this year.", "我非常感谢你这一年的所有支持。", 2, "feeling"),
        w("jealous", "/ˈdʒeləs/", "adj", "wanting something that someone else has.", "She felt jealous when her friend got better grades.", "朋友考得更好时她感到嫉妒。", 2, "feeling"),
        w("satisfied", "/ˈsætɪsfaɪd/", "adj", "pleased because you got what you wanted.", "Are you satisfied with your performance on the test?", "你对考试表现满意吗？", 2, "feeling"),
        w("suspicious", "/səˈspɪʃəs/", "adj", "not trusting someone or something.", "The police became suspicious of his story.", "警方对他的说法起了疑心。", 3, "feeling"),
        w("optimistic", "/ˌɒptɪˈmɪstɪk/", "adj", "hoping or believing that good things will happen.", "Despite the challenges, she remains optimistic about the future.", "尽管面临挑战，她对未来仍然保持乐观。", 3, "feeling"),
        w("pessimistic", "/ˌpesɪˈmɪstɪk/", "adj", "expecting the worst to happen.", "Don't be so pessimistic — things might improve.", "别这么悲观——情况可能会好转。", 3, "feeling"),
        w("indifferent", "/ɪnˈdɪfrənt/", "adj", "not caring about something.", "He seemed indifferent to the good news.", "他对这个好消息似乎漠不关心。", 4, "feeling"),
        w("enthusiastic", "/ɪnˌθjuːziˈæstɪk/", "adj", "very excited and interested in something.", "The students were enthusiastic about the field trip.", "学生们对实地考察非常热情。", 2, "feeling"),
        w("overwhelmed", "/ˌəʊvərˈwelmd/", "adj", "feeling as if you have too much to deal with.", "She felt overwhelmed by all the homework.", "她被所有的作业压得喘不过气来。", 3, "feeling"),
        w("delighted", "/dɪˈlaɪtɪd/", "adj", "very pleased and happy.", "She was delighted to see her old friend again.", "她很高兴又见到了老朋友。", 2, "feeling"),
        w("disappointed", "/ˌdɪsəˈpɔɪntɪd/", "adj", "sad because something did not happen as hoped.", "He was disappointed when the trip was cancelled.", "旅行取消时他很失望。", 2, "feeling"),
        w("nervous", "/ˈnɜːrvəs/", "adj", "worried or afraid about something that might happen.", "She felt nervous before her piano recital.", "钢琴演奏会前她感到很紧张。", 1, "feeling"),
        w("calm", "/kɑːm/", "adj", "not worried, upset, or excited.", "Take a deep breath and stay calm.", "深呼吸，保持冷静。", 1, "feeling"),
        w("relieved", "/rɪˈliːvd/", "adj", "no longer worried because a problem has gone away.", "I was relieved when I found my lost phone.", "找到丢失的手机后我松了一口气。", 2, "feeling"),
        w("content", "/kənˈtent/", "adj", "happy and satisfied with what you have.", "He felt content just sitting by the lake.", "他只是坐在湖边就感到很满足。", 3, "feeling"),
        w("proud", "/praʊd/", "adj", "feeling pleased about something you or others have done.", "Her parents were proud of her science project.", "她的父母为她的科学项目感到骄傲。", 1, "feeling"),
        w("ashamed", "/əˈʃeɪmd/", "adj", "feeling guilty or embarrassed about something.", "He felt ashamed after telling a lie.", "撒谎之后他感到很羞愧。", 3, "feeling"),
        w("lonely", "/ˈləʊnli/", "adj", "unhappy because you are alone.", "She felt lonely on her first day at the new school.", "在新学校的第一天她感到很孤独。", 2, "feeling"),
        w("cheerful", "/ˈtʃɪərfʊl/", "adj", "happy and full of positive energy.", "He greeted everyone with a cheerful smile.", "他用愉快的笑容迎接每个人。", 2, "feeling"),
        w("furious", "/ˈfjʊəriəs/", "adj", "extremely angry.", "She was furious when someone broke her phone.", "有人弄坏了她的手机，她非常生气。", 3, "feeling"),
        w("terrified", "/ˈterɪfaɪd/", "adj", "extremely frightened.", "The kitten was terrified of the loud thunder.", "小猫被雷声吓坏了。", 3, "feeling"),
        w("bored", "/bɔːrd/", "adj", "not interested; feeling like there is nothing fun to do.", "The kids got bored during the long car ride.", "长途开车让孩子们感到无聊。", 1, "feeling"),
        w("amazed", "/əˈmeɪzd/", "adj", "very surprised, usually in a good way.", "We were amazed by the magic show.", "我们对这场魔术表演感到惊叹。", 2, "feeling"),
        w("sympathetic", "/ˌsɪmpəˈθetɪk/", "adj", "showing understanding and care for someone's problems.", "The nurse was sympathetic to the scared child.", "护士对害怕的孩子很有同情心。", 4, "feeling"),
        w("empathy", "/ˈempəθi/", "n", "the ability to understand and share another person's feelings.", "Reading stories can build empathy for others.", "读故事能培养对他人的同理心。", 4, "feeling"),
        w("compassion", "/kəmˈpæʃən/", "n", "a strong feeling of caring about someone who is suffering.", "She showed compassion by helping the injured bird.", "她救助受伤的小鸟，展现了同情心。", 4, "feeling"),
        w("attitude", "/ˈætɪtjuːd/", "n", "the way you think or feel about something.", "A positive attitude can make hard work easier.", "积极的态度能让辛苦的工作变得容易一些。", 3, "idea"),
        w("belief", "/bɪˈliːf/", "n", "something you accept as true.", "It is her belief that everyone deserves a second chance.", "她相信每个人都应该有第二次机会。", 3, "idea"),
        w("opinion", "/əˈpɪnjən/", "n", "what someone thinks or believes about something.", "In my opinion, the book is better than the movie.", "在我看来，书比电影更好。", 2, "idea"),
        w("argument", "/ˈɑːrɡjumənt/", "n", "a set of reasons given to support an idea.", "His argument convinced the whole class.", "他的论点说服了全班同学。", 3, "idea"),
        w("viewpoint", "/ˈvjuːpɔɪnt/", "n", "a way of thinking about a situation.", "Try to see the story from the villain's viewpoint.", "试着从反派的角度看这个故事。", 3, "idea"),
        w("imagination", "/ɪˌmædʒɪˈneɪʃən/", "n", "the ability to form new ideas or pictures in your mind.", "Children use their imagination when they play pretend.", "孩子们玩假装游戏时会运用想象力。", 3, "idea"),
        w("creativity", "/ˌkriːeɪˈtɪvəti/", "n", "the use of imagination to make new things.", "The art contest rewards creativity, not just skill.", "这个美术比赛奖励的是创造力，而不仅仅是技巧。", 3, "idea"),
        w("tolerance", "/ˈtɒlərəns/", "n", "willingness to accept beliefs or behavior different from your own.", "The school teaches tolerance for different cultures.", "学校教导对不同文化的包容。", 4, "idea"),
        w("identity", "/aɪˈdentəti/", "n", "who a person is; their character and beliefs.", "Learning a new language can shape your identity.", "学习一门新语言能塑造你的身份认同。", 4, "idea"),
        w("value", "/ˈvæljuː/", "n", "a belief about what is important in life.", "Honesty is one of our family's core values.", "诚实是我们家的核心价值观之一。", 3, "idea"),
        w("motivate", "/ˈməʊtɪveɪt/", "v", "to give someone a reason to do something.", "Her coach will motivate her to keep training.", "她的教练会激励她继续训练。", 3, "feeling"),
        w("discourage", "/dɪsˈkʌrɪdʒ/", "v", "to make someone less confident or willing to do something.", "Don't let one bad grade discourage you.", "不要让一次不好的成绩打击你。", 3, "feeling"),
        w("comfort", "/ˈkʌmfərt/", "v", "to make someone feel less worried or sad.", "She wants to comfort her little brother after he fell.", "弟弟摔倒后她想安慰他。", 2, "feeling"),
        w("reassure", "/ˌriːəˈʃʊər/", "v", "to say things to make someone feel less worried.", "The doctor will reassure us that the cut is minor.", "医生会向我们保证这个伤口不严重。", 3, "feeling"),
        w("mood", "/muːd/", "n", "the way someone feels at a particular time.", "Music can change your mood quickly.", "音乐能很快改变你的情绪。", 2, "feeling"),
    )

    private val ExamBoostWords = listOf(
        w("nevertheless", "/ˌnevərðəˈles/", "adv", "despite what was just said; however.", "It was cold; nevertheless, we went for a walk.", "天很冷；尽管如此，我们还是去散步了。", 4, "connector"),
        w("furthermore", "/ˌfɜːrðərˈmɔːr/", "adv", "in addition to what has been said.", "The plan is risky. Furthermore, it would cost too much.", "这个计划有风险。而且，它花费太高了。", 3, "connector"),
        w("consequently", "/ˈkɒnsɪkwəntli/", "adv", "as a result; therefore.", "She didn't study; consequently, she failed the test.", "她没有学习；因此考试不及格。", 3, "connector"),
        w("whereas", "/weərˈæz/", "conj", "used to contrast two facts.", "He likes coffee whereas she prefers tea.", "他喜欢咖啡而她更喜欢茶。", 3, "connector"),
        w("despite", "/dɪˈspaɪt/", "prep", "without being affected by something; in spite of.", "Despite the rain, we enjoyed the picnic.", "尽管下雨了，我们还是很享受野餐。", 3, "connector"),
        w("moreover", "/mɔːrˈəʊvər/", "adv", "used to add information; also and more importantly.", "The book is interesting. Moreover, it teaches useful skills.", "这本书很有趣。而且，它教了有用的技能。", 3, "connector"),
        w("therefore", "/ˈðɛːfɔːr/", "adv", "for that reason; as a result.", "I think, therefore I am.", "我思故我在。", 2, "connector"),
        w("however", "/haʊˈevər/", "adv", "used to introduce a contrasting point.", "The project is difficult. However, I believe we can finish it.", "这个项目很难。然而，我相信我们能完成。", 2, "connector"),
        w("although", "/ɔːlˈðəʊ/", "conj", "even though; despite the fact that.", "Although it was late, she kept working.", "虽然很晚了，她还在继续工作。", 2, "connector"),
        w("meanwhile", "/ˈmiːnwaɪl/", "adv", "during the time between two events.", "I'll cook dinner. Meanwhile, you can set the table.", "我来做饭。在此期间，你可以摆桌子。", 2, "connector"),
        w("thus", "/ðʌs/", "adv", "as a result; in this way.", "The bridge was closed; thus, traffic was heavy.", "桥被封了，因此交通很拥堵。", 3, "connector"),
        w("hence", "/hens/", "adv", "for this reason; therefore.", "He trained every day; hence, he won the race.", "他每天训练；因此他赢得了比赛。", 4, "connector"),
        w("accordingly", "/əˈkɔːrdɪŋli/", "adv", "in a way that fits the situation described.", "The rules changed, so we adjusted our plan accordingly.", "规则变了，所以我们相应地调整了计划。", 4, "connector"),
        w("similarly", "/ˈsɪmɪləli/", "adv", "in a way that is like something already mentioned.", "Dogs need exercise; similarly, cats benefit from playtime.", "狗需要运动；同样，猫也需要玩耍。", 3, "connector"),
        w("likewise", "/ˈlaɪkwaɪz/", "adv", "in the same way; similarly.", "She studied hard for the test; her brother did likewise.", "她努力为考试学习；她哥哥也是如此。", 3, "connector"),
        w("otherwise", "/ˈʌðərwaɪz/", "adv", "if not; under different circumstances.", "Finish your homework, otherwise you can't watch TV.", "做完作业，不然你不能看电视。", 2, "connector"),
        w("besides", "/bɪˈsaɪdz/", "adv", "in addition to; also.", "I don't want to go; besides, it's raining.", "我不想去；再说，天在下雨。", 3, "connector"),
        w("additionally", "/əˈdɪʃənəli/", "adv", "as an extra point; also.", "The hotel has a pool. Additionally, it offers free breakfast.", "这家酒店有泳池。此外，还提供免费早餐。", 3, "connector"),
        w("specifically", "/spəˈsɪfɪkli/", "adv", "in a way that is exact and particular.", "She specifically asked for the blue folder.", "她特意要了蓝色的文件夹。", 3, "connector"),
        w("ultimately", "/ˈʌltɪmətli/", "adv", "in the end; finally.", "The team worked hard and ultimately won the championship.", "团队努力奋斗，最终赢得了冠军。", 3, "connector"),
        w("initially", "/ɪˈnɪʃəli/", "adv", "at the beginning.", "Initially, the plan seemed impossible, but we found a way.", "起初，这个计划看起来不可能，但我们找到了办法。", 3, "connector"),
        w("subsequently", "/ˈsʌbsɪkwəntli/", "adv", "after something else has happened; afterward.", "He failed the first test but subsequently passed it.", "他第一次考试没通过，但后来通过了。", 4, "connector"),
        w("previously", "/ˈpriːviəsli/", "adv", "at an earlier time; before.", "She previously worked as a teacher.", "她之前是一名教师。", 3, "connector"),
        w("eventually", "/ɪˈventʃuəli/", "adv", "after some time; in the end.", "It rained for days, but eventually the sun came out.", "下了好几天雨，但最终太阳出来了。", 2, "connector"),
        w("undoubtedly", "/ʌnˈdaʊtɪdli/", "adv", "certainly; without any doubt.", "This is undoubtedly the best cake I've ever had.", "这无疑是我吃过最好吃的蛋糕。", 4, "connector"),
        w("presumably", "/prɪˈzjuːməbli/", "adv", "probably; as one supposes.", "She's not answering her phone, so presumably she's busy.", "她没接电话，大概是在忙。", 4, "connector"),
        w("regardless", "/rɪˈɡɑːrdləs/", "adv", "without being affected by something; anyway.", "We'll go to the park regardless of the weather.", "不管天气如何，我们都会去公园。", 4, "connector"),
        w("unless", "/ənˈles/", "conj", "except if; only if not.", "You can't enter unless you have a ticket.", "除非你有票，否则不能进入。", 2, "connector"),
        w("provided", "/prəˈvaɪdɪd/", "conj", "on the condition that; if.", "You can stay up late, provided you finish your homework.", "只要你做完作业，就可以晚点睡。", 3, "connector"),
        w("assuming", "/əˈsjuːmɪŋ/", "conj", "if we suppose that something is true.", "Assuming the bus is on time, we'll arrive by noon.", "假设公交车准时，我们中午就能到。", 4, "connector"),
        w("albeit", "/ɔːlˈbiːɪt/", "conj", "although; even though.", "The trip was fun, albeit a little tiring.", "这次旅行很有趣，尽管有点累。", 5, "connector"),
        w("thereby", "/ðeərˈbaɪ/", "adv", "by that means; as a result of that.", "She practiced daily, thereby improving her skills quickly.", "她每天练习，从而迅速提高了技能。", 5, "connector"),
        w("altogether", "/ˌɔːltəˈɡeðər/", "adv", "completely; in total.", "The trip cost $500 altogether.", "这次旅行总共花费500美元。", 3, "connector"),
        w("namely", "/ˈneɪmli/", "adv", "that is to say; specifically.", "Two students were late, namely Sam and Mia.", "有两个学生迟到了，也就是萨姆和米娅。", 4, "connector"),
        w("notably", "/ˈnəʊtəbli/", "adv", "especially; particularly worth noting.", "Several students did well, notably the youngest one.", "几名学生表现出色，尤其是最年轻的那个。", 4, "connector"),
        w("overall", "/ˌəʊvərˈɔːl/", "adv", "considering everything; in general.", "Overall, the trip was a great success.", "总的来说，这次旅行非常成功。", 3, "connector"),
        w("essentially", "/ɪˈsenʃəli/", "adv", "in the most important ways; basically.", "The two plans are essentially the same.", "这两个计划本质上是一样的。", 4, "connector"),
        w("arguably", "/ˈɑːrɡjuəbli/", "adv", "it can be argued that; possibly.", "She is arguably the best player on the team.", "可以说她是队里最好的球员。", 4, "connector"),
        w("conversely", "/ˈkɒnvɜːrsli/", "adv", "in a way that is opposite to what was just said.", "Some plants need lots of water; conversely, cacti need very little.", "有些植物需要大量的水；相反，仙人掌需要的水很少。", 5, "connector"),
        w("correspondingly", "/ˌkɒrɪˈspɒndɪŋli/", "adv", "in a similar or connected way.", "Prices rose, and correspondingly, sales dropped.", "价格上涨了，销量也相应下降了。", 5, "connector"),
    )
    }
}
