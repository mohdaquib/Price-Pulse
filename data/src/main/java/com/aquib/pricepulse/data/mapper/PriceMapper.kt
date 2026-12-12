package com.aquib.pricepulse.data.mapper

import com.aquib.pricepulse.core.network.dto.FinnhubQuoteResponseDto
import com.aquib.pricepulse.core.network.dto.TradeData
import com.aquib.pricepulse.domain.entities.Quote
import com.aquib.pricepulse.domain.entities.Stock
import com.aquib.pricepulse.domain.entities.Trade
import java.math.BigDecimal

internal fun FinnhubQuoteResponseDto.toDomain(symbol: String): Quote = Quote(
    symbol = requireSymbol(symbol),
    currentPrice = requireNotNull(currentPrice) { "Missing quote current price" },
    change = change,
    percentChange = percentChange,
    highPrice = highPrice,
    lowPrice = lowPrice,
    openPrice = openPrice,
    previousClose = previousClose,
    timestampEpochSeconds = timestamp?.toEpochTimestamp("quote timestamp"),
)

internal fun TradeData.toDomain(): Trade = Trade(
    symbol = requireSymbol(symbol),
    price = requireNotNull(price) { "Missing trade price" },
    timestampEpochMillis = timestamp?.toEpochTimestamp("trade timestamp"),
    volume = volume,
)

internal fun Quote.toStock(): Stock = Stock(
    symbol = symbol,
    price = currentPrice.toStockDouble("quote current price"),
    // Stock's existing display and cache contract uses zero for unavailable changes.
    change = change?.toStockDouble("quote change") ?: 0.0,
    changePercentage = percentChange?.toStockDouble("quote percent change") ?: 0.0,
)

internal fun Trade.toStock(previousPrice: Double?): Stock {
    val currentPrice = price.toStockDouble("trade price")
    val baseline = previousPrice ?: currentPrice
    val change = currentPrice - baseline
    return Stock(
        symbol = symbol,
        price = currentPrice,
        change = change,
        changePercentage = if (baseline != 0.0) (change / baseline) * 100 else 0.0,
    )
}

private fun requireSymbol(symbol: String?): String {
    require(!symbol.isNullOrBlank()) { "Missing or blank market symbol" }
    return symbol
}

private fun BigDecimal.toEpochTimestamp(field: String): Long =
    try {
        longValueExact()
    } catch (_: ArithmeticException) {
        throw IllegalArgumentException("Invalid $field")
    }

private fun BigDecimal.toStockDouble(field: String): Double {
    val value = toDouble()
    require(value.isFinite() && ((value != 0.0) || (signum() == 0))) {
        "$field is outside the supported Stock range"
    }
    return value
}
