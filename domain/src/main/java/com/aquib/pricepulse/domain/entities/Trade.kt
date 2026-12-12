package com.aquib.pricepulse.domain.entities

import java.math.BigDecimal

data class Trade(
    val symbol: String,
    val price: BigDecimal,
    val timestampEpochMillis: Long?,
    val volume: BigDecimal?,
)
