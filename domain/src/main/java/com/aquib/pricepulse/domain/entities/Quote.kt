package com.aquib.pricepulse.domain.entities

import java.math.BigDecimal

data class Quote(
    val symbol: String,
    val currentPrice: BigDecimal,
    val change: BigDecimal?,
    val percentChange: BigDecimal?,
    val highPrice: BigDecimal?,
    val lowPrice: BigDecimal?,
    val openPrice: BigDecimal?,
    val previousClose: BigDecimal?,
    val timestampEpochSeconds: Long?,
)
