package com.monjur.cafepos.data.api

import kotlin.random.Random

enum class PostOutcome { SUCCESS, IO_FAILURE, HTTP_500_AFTER_SAVE }

data class PostBehavior(val latencyMillis: Long, val outcome: PostOutcome) {
    init {
        require(latencyMillis >= 0)
    }

    companion object {
        fun simulated(random: Random = Random.Default): PostBehavior {
            val latency = random.nextLong(300, 2_001)
            val outcome = when (random.nextInt(100)) {
                in 0..19 -> PostOutcome.IO_FAILURE
                in 20..29 -> PostOutcome.HTTP_500_AFTER_SAVE
                else -> PostOutcome.SUCCESS
            }
            return PostBehavior(latency, outcome)
        }
    }
}
