package com.aquib.pricepulse.data.repositories

import com.aquib.pricepulse.core.network.datasource.MarketStreamDataSource
import com.aquib.pricepulse.core.network.datasource.QuoteDataSource
import com.aquib.pricepulse.core.network.dto.FinnhubQuoteResponseDto
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

internal class FakeQuoteDataSource : QuoteDataSource {
    var result: Result<List<Pair<String, FinnhubQuoteResponseDto>>> = Result.success(emptyList())
    val requestedSymbols = mutableListOf<List<String>>()

    override suspend fun getQuotes(
        symbols: List<String>,
    ): Result<List<Pair<String, FinnhubQuoteResponseDto>>> {
        requestedSymbols += symbols
        return result
    }
}

internal class FakeMarketStreamDataSource : MarketStreamDataSource {
    override val connectionState = MutableStateFlow(false)
    override val receivedMessages = MutableSharedFlow<String>(extraBufferCapacity = 64)

    val subscribedSymbols = mutableListOf<List<String>>()
    val unsubscribedSymbols = mutableListOf<List<String>>()

    override fun connect() {
        connectionState.value = true
    }

    override fun disconnect() {
        connectionState.value = false
    }

    override fun subscribeMultiple(symbols: List<String>) {
        subscribedSymbols += symbols
    }

    override fun unsubscribeMultiple(symbols: List<String>) {
        unsubscribedSymbols += symbols
    }
}
