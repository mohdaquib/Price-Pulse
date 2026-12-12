package com.aquib.pricepulse.data.repositories

import com.aquib.pricepulse.core.network.datasource.FinnhubRestDataSource
import com.aquib.pricepulse.core.network.datasource.WebSocketDataSource
import com.aquib.pricepulse.core.network.dto.FinnhubTradeDto
import com.aquib.pricepulse.data.local.StockCacheDataSource
import com.aquib.pricepulse.data.mapper.toDataFailure
import com.aquib.pricepulse.data.mapper.toDomain
import com.aquib.pricepulse.data.mapper.toStock
import com.aquib.pricepulse.domain.entities.Stock
import com.aquib.pricepulse.domain.repositories.PriceRepository
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PriceRepositoryImpl @Inject constructor(
    private val webSocketDataSource: WebSocketDataSource,
    private val restDataSource: FinnhubRestDataSource,
    private val gson: Gson,
    private val stockCacheDataSource: StockCacheDataSource,
) : PriceRepository {

    private val priceCache = mutableMapOf<String, Double>()

    override suspend fun getStocks(symbols: List<String>): Result<List<Stock>> {
        return try {
            restDataSource.getQuotes(symbols).fold(
                onSuccess = { quotes ->
                    val stocks = quotes.map { (symbol, quoteDto) ->
                        quoteDto.toDomain(symbol).toStock()
                    }

                    stocks.forEach { stock -> priceCache[stock.symbol] = stock.price }
                    val sortedStocks = stocks.sortedByDescending { it.price }
                    if (sortedStocks.isNotEmpty()) stockCacheDataSource.save(sortedStocks)
                    Result.success(sortedStocks)
                },
                onFailure = { Result.failure(it.toDataFailure()) }
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Result.failure(error.toDataFailure())
        }
    }

    override fun subscribeToPriceUpdates(): Flow<Result<Stock>> =
        webSocketDataSource.receivedMessages.map { message ->
            try {
                val tradeDto = requireNotNull(gson.fromJson(message, FinnhubTradeDto::class.java)) {
                    "Missing WebSocket message"
                }
                val type = requireNotNull(tradeDto.type) { "Missing WebSocket message type" }
                if (type != "trade") return@map null

                val trades = requireNotNull(tradeDto.data) { "Missing trade data" }
                if (trades.isEmpty()) return@map null

                val trade = requireNotNull(trades.first()) { "Missing first trade" }.toDomain()
                val stock = trade.toStock(priceCache[trade.symbol])
                priceCache[stock.symbol] = stock.price
                Result.success(stock)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Result.failure<Stock>(error.toDataFailure())
            }
        }.filterNotNull()

    override suspend fun subscribeToSymbols(symbols: List<String>): Result<Unit> = try {
        webSocketDataSource.subscribeMultiple(symbols)
        Result.success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error.toDataFailure())
    }

    override suspend fun unsubscribeFromSymbols(symbols: List<String>): Result<Unit> = try {
        webSocketDataSource.unsubscribeMultiple(symbols)
        Result.success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error.toDataFailure())
    }

    override suspend fun getCachedStocks(): Pair<List<Stock>, Long?> = stockCacheDataSource.load()
}
