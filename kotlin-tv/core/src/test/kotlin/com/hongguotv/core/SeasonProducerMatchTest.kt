package com.hongguotv.core

import org.junit.Assert.*
import org.junit.Test

class SeasonProducerMatchTest {
    @Test fun identityRequiresMatchingIdsNotNames() {
        assertEquals(SeasonProducerMatch.CONFIRMED, seasonProducerMatch(Producer("1", "旧名"), Producer("1", "新名")))
        assertEquals(SeasonProducerMatch.DIFFERENT, seasonProducerMatch(Producer("1", "同名"), Producer("2", "同名")))
        assertEquals(SeasonProducerMatch.UNKNOWN, seasonProducerMatch(Producer("", "同名"), Producer("2", "同名")))
        assertEquals(SeasonProducerMatch.UNKNOWN, seasonProducerMatch(Producer("1", "甲"), null))
    }
    @Test fun conflictingTitleOrTagCannotBeASeasonOrAutomaticNext() {
        val current = Series("1", "示例第一季")
        val wrongTitle = RelatedWork(Series("2", "示例第三季"), "第二季", false, 2)
        val wrongTag = RelatedWork(Series("3", "示例第二季"), "第三季", false, 2)
        assertEquals(listOf("1"), RelatedWorks.seasons(current, listOf(wrongTitle, wrongTag)).map { it.series.id })
        assertNull(RelatedWorks.nextSeason(current, listOf(wrongTitle, wrongTag)))
    }
}
