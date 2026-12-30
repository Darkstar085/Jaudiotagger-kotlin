package org.jaudiotagger.kt.tag.asf

import org.jaudiotagger.kt.audio.asf.AsfContainerType

/**
 * Highest ASF container per descriptor name. Ported from
 * [org.jaudiotagger.tag.asf.AsfFieldKey].
 */
internal object AsfFieldContainers {

    private val contentDescription = setOf("TITLE", "AUTHOR", "COPYRIGHT", "DESCRIPTION", "RATING")

    fun highestContainer(name: String): AsfContainerType {
        val upper = name.uppercase()
        if (upper in contentDescription) return AsfContainerType.CONTENT_DESCRIPTION
        return AsfContainerType.METADATA_LIBRARY
    }
}
