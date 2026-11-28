package com.vocablearn.domain.spellcheck

import com.vocablearn.domain.practice.WordCard

/**
 * The 100 %-correct loop for the spelling check mode.
 *
 * Each call to [answer] resolves the current head of the queue. A wrong answer re-queues the
 * word at the tail and is recorded in [wrongOnceIds]; a correct answer removes it. The session
 * ends only when the queue is empty — i.e. the learner spelled every word correctly in the
 * final pass. A pass is one lap over the currently queued words; [round] increments whenever
 * a lap completes with words still remaining.
 */
class SpellCheckSession(cards: List<WordCard>) {
    val total: Int = cards.size
    val round: Int get() = _round
    val answered: Int get() = _answered
    val remaining: Int get() = queue.size
    val isDone: Boolean get() = queue.isEmpty()
    val current: WordCard? get() = queue.firstOrNull()
    val wrongOnceIds: Set<Long> get() = everWrong.toSet()
    val correctOnFirstTry: Int get() = _correctOnFirstTry

    private val queue: ArrayDeque<WordCard> = ArrayDeque(cards)
    private val everWrong = mutableSetOf<Long>()
    private var _round = 1
    private var _answered = 0
    private var _correctOnFirstTry = 0
    private var pendingInPass = cards.size

    /** Applies the learner's answer for [current]; [hit] = the answer counted as correct. */
    fun answer(hit: Boolean) {
        val card = current ?: return
        queue.removeFirst()
        _answered++
        pendingInPass--
        if (hit) {
            if (card.id !in everWrong) _correctOnFirstTry++
        } else {
            everWrong += card.id
            queue.addLast(card)
        }
        if (pendingInPass <= 0 && queue.isNotEmpty()) {
            _round++
            pendingInPass = queue.size
        }
    }
}
