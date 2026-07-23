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

        wordRepo.addSharedSeedWords(AcademicCoreWords.map { it.copy(deckId = starter) })
        wordRepo.addSharedSeedWords(ScienceTechWords.map { it.copy(deckId = animals) })
        wordRepo.addSharedSeedWords(DailyLifeWords.map { it.copy(deckId = nature) })
        wordRepo.addSharedSeedWords(EmotionsIdeasWords.map { it.copy(deckId = emotions) })
        wordRepo.addSharedSeedWords(ExamBoostWords.map { it.copy(deckId = exam) })
    }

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
    )
}
