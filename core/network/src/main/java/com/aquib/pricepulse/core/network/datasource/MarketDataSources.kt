package com.aquib.pricepulse.core.network.datasource

import com.aquib.pricepulse.core.network.dto.FinnhubQuoteResponseDto
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface QuoteDataSource {
    suspend fun getQuotes(
        symbols: List<String>,
    ): Result<List<Pair<String, FinnhubQuoteResponseDto>>>
}

interface MarketStreamDataSource {
    val connectionState: StateFlow<Boolean>
    val receivedMessages: SharedFlow<String>

    fun connect()
    fun disconnect()
    fun subscribeMultiple(symbols: List<String>)
    fun unsubscribeMultiple(symbols: List<String>)
}
