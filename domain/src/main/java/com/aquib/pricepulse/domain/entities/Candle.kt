package com.aquib.pricepulse.domain.entities

import java.math.BigDecimal

data class Candle(
    val symbol: String,
    val startTimestampEpochMillis: Long,
    val intervalMillis: Long,
    val open: BigDecimal,
    val high: BigDecimal,
    val low: BigDecimal,
    val close: BigDecimal,
    val volume: BigDecimal,
)
