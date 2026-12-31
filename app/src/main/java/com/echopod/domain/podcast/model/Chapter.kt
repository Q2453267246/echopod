package com.echopod.domain.podcast.model


/**
 * 单集里的一章
 * @param startMs 从单机开头算，此章节的起始位置
 */
data class Chapter(
    val startMs: Long,
    val title: String
)

/**
 * [startPositionMs] 落在第几章
 */
fun List<Chapter>.indexAt(startPositionMs:Long):Int? = indexOfLast { it.startMs <= startPositionMs }.takeIf { it >= 0 }