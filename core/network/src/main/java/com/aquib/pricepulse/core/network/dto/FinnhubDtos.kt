package com.aquib.pricepulse.core.network.dto

import com.google.gson.annotations.SerializedName
import java.math.BigDecimal

data class FinnhubTradeDto(
    @SerializedName("data") val data: List<TradeData?>? = null,
    @SerializedName("type") val type: String? = null,
)

data class TradeData(
    @SerializedName("p") val price: BigDecimal? = null,
    @SerializedName("s") val symbol: String? = null,
    @SerializedName("t") val timestamp: BigDecimal? = null,
    @SerializedName("v") val volume: BigDecimal? = null,
)

data class FinnhubQuoteResponseDto(
    @SerializedName("c") val currentPrice: BigDecimal? = null,
    @SerializedName("d") val change: BigDecimal? = null,
    @SerializedName("dp") val percentChange: BigDecimal? = null,
    @SerializedName("h") val highPrice: BigDecimal? = null,
    @SerializedName("l") val lowPrice: BigDecimal? = null,
    @SerializedName("o") val openPrice: BigDecimal? = null,
    @SerializedName("pc") val previousClose: BigDecimal? = null,
    @SerializedName("t") val timestamp: BigDecimal? = null,
)
