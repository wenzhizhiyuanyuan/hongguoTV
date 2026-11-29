// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import com.hongguotv.core.ContentRepository
import com.hongguotv.core.RelatedWork
import com.hongguotv.core.RelatedWorks
import com.hongguotv.core.Series
import com.hongguotv.core.SeasonProducerMatch
import com.hongguotv.core.seasonProducerMatch
import java.io.IOException

/** Reuses existing metadata requests/caches; never changes API signing or retries. */
internal fun verifiedSeasons(repository: ContentRepository, current: Series): List<RelatedWork> {
    val candidates = RelatedWorks.seasons(current, repository.related(current.id))
    if (candidates.none { it.series.id != current.id }) return candidates
    val owner = repository.producer(current.id)
    if (owner == null || owner.id.isBlank()) throw IOException("当前季制作方信息不足，暂时无法确认其他季")
    val verified = candidates.filter { it.series.id == current.id }.toMutableList()
    var uncertain = false
    for (candidate in candidates.filter { it.series.id != current.id }) {
        if (Thread.currentThread().isInterrupted) throw java.io.InterruptedIOException()
        val producer = try { repository.producer(candidate.series.id) }
        catch (error: IOException) {
            if (Thread.currentThread().isInterrupted || error is java.io.InterruptedIOException) throw error
            uncertain = true
            continue
        }
        when (seasonProducerMatch(owner, producer)) {
            SeasonProducerMatch.CONFIRMED -> verified += candidate
            SeasonProducerMatch.DIFFERENT -> Unit
            SeasonProducerMatch.UNKNOWN -> uncertain = true
        }
    }
    if (uncertain && verified.none { it.series.id != current.id })
        throw IOException("制作方信息不足，暂时无法确认其他季")
    return RelatedWorks.ordered(current, verified)
}
