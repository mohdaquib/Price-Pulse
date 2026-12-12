package com.aquib.pricepulse.data.repositories

import com.google.gson.Gson
import com.aquib.pricepulse.core.network.datasource.FinnhubRestDataSource
import com.aquib.pricepulse.core.network.datasource.WebSocketDataSource
import com.aquib.pricepulse.core.network.dto.FinnhubQuoteResponseDto
import com.aquib.pricepulse.core.network.error.HttpStatusException
import com.aquib.pricepulse.data.local.StockCacheDataSource
import com.aquib.pricepulse.domain.entities.Stock
import com.aquib.pricepulse.domain.failures.DataFailure
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PriceRepositoryImplTest {
    private lateinit var webSocketDataSource: WebSocketDataSource
    private lateinit var restDataSource: FinnhubRestDataSource
    private lateinit var stockCacheDataSource: StockCacheDataSource
    private lateinit var messagesFlow: MutableSharedFlow<String>
    private lateinit var repo: PriceRepositoryImpl
    private val gson = Gson()

    @Before
    fun setUp() {
        webSocketDataSource = mockk(relaxed = true)
        restDataSource = mockk(relaxed = true)
        stockCacheDataSource = mockk(relaxed = true)
        messagesFlow = MutableSharedFlow(extraBufferCapacity = 64)

        every { webSocketDataSource.receivedMessages } returns messagesFlow

        repo = PriceRepositoryImpl(webSocketDataSource, restDataSource, gson, stockCacheDataSource)
    }

    @Test
    fun `getStocks success maps DTOs to Stock list and saves to cache`() = runTest {
        val dto = gson.fromJson(
            """{"c":150.0,"d":5.0,"dp":3.4,"h":152.0,"l":148.0,"o":149.0,"pc":145.0,"t":0}""",
            FinnhubQuoteResponseDto::class.java,
        )
        coEvery { restDataSource.getQuotes(any()) } returns Result.success(listOf("AAPL" to dto))

        val result = repo.getStocks(listOf("AAPL"))

        assertTrue(result.isSuccess)
        val stocks = result.getOrThrow()
        assertEquals(1, stocks.size)
        assertEquals("AAPL", stocks[0].symbol)
        assertEquals(150.0, stocks[0].price, 0.001)
        assertEquals(5.0, stocks[0].change, 0.001)
        assertEquals(3.4, stocks[0].changePercentage, 0.001)
        coVerify { stockCacheDataSource.save(stocks) }
    }

    @Test
    fun `getStocks rejects a missing price without saving the batch`() = runTest {
        coEvery { restDataSource.getQuotes(any()) } returns Result.success(
            listOf(
                "AAPL" to FinnhubQuoteResponseDto(currentPrice = 150.toBigDecimal()),
                "GOOG" to FinnhubQuoteResponseDto(),
            )
        )

        val failure = repo.getStocks(listOf("AAPL", "GOOG")).exceptionOrNull()
        assertTrue(failure is DataFailure.Parse)
        coVerify(exactly = 0) { stockCacheDataSource.save(any()) }
    }

    @Test
    fun `getStocks maps IO failures to connectivity failures`() = runTest {
        coEvery { restDataSource.getQuotes(any()) } returns Result.failure(IOException("offline"))

        val failure = repo.getStocks(listOf("AAPL")).exceptionOrNull()

        assertTrue(failure is DataFailure.Connectivity)
    }

    @Test
    fun `getStocks maps HTTP 429 to rate limited failure with retry delay`() = runTest {
        coEvery { restDataSource.getQuotes(any()) } returns Result.failure(
            HttpStatusException(statusCode = 429, retryAfterSeconds = 30)
        )

        val failure = repo.getStocks(listOf("AAPL")).exceptionOrNull()

        assertTrue(failure is DataFailure.RateLimited)
        assertEquals(30L, (failure as DataFailure.RateLimited).retryAfterSeconds)
    }

    @Test
    fun `getStocks maps unexpected failures to unknown failures`() = runTest {
        coEvery { restDataSource.getQuotes(any()) } returns Result.failure(
            RuntimeException("unexpected")
        )

        val failure = repo.getStocks(listOf("AAPL")).exceptionOrNull()

        assertTrue(failure is DataFailure.Unknown)
    }

    @Test
    fun `getStocks rethrows cancellation`() = runTest {
        val cancellation = CancellationException("cancelled")
        coEvery { restDataSource.getQuotes(any()) } returns Result.failure(cancellation)

        try {
            repo.getStocks(listOf("AAPL"))
            fail("Expected cancellation")
        } catch (actual: CancellationException) {
            assertSame(cancellation, actual)
        }
    }

    @Test
    fun `subscribeToPriceUpdates emits correct Stock for valid trade message`() = runTest {
        val json = """{"type":"trade","data":[{"p":155.5,"s":"AAPL","t":1234567890,"v":100.0}]}"""
        val results = mutableListOf<Result<Stock>>()

        val job = launch { repo.subscribeToPriceUpdates().collect { results.add(it) } }
        runCurrent()
        messagesFlow.emit(json)
        runCurrent()

        assertTrue("Results should not be empty", results.isNotEmpty())
        val stock = results[0].getOrThrow()
        assertEquals("AAPL", stock.symbol)
        assertEquals(155.5, stock.price, 0.001)
        job.cancel()
    }

    @Test
    fun `subscribeToPriceUpdates calculates change relative to previous price from cache`() = runTest {
        val dto = FinnhubQuoteResponseDto(currentPrice = 150.toBigDecimal())
        coEvery { restDataSource.getQuotes(any()) } returns Result.success(listOf("AAPL" to dto))
        repo.getStocks(listOf("AAPL"))

        val json = """{"type":"trade","data":[{"p":155.0,"s":"AAPL","t":1234567890,"v":100.0}]}"""
        val results = mutableListOf<Result<Stock>>()
        val job = launch { repo.subscribeToPriceUpdates().collect { results.add(it) } }
        runCurrent()
        messagesFlow.emit(json)
        runCurrent()

        assertTrue("Results should not be empty", results.isNotEmpty())
        assertEquals(5.0, results[0].getOrThrow().change, 0.001)
        job.cancel()
    }

    @Test
    fun `subscribeToPriceUpdates filters out non-trade type messages`() = runTest {
        val results = mutableListOf<Result<Stock>>()
        val job = launch { repo.subscribeToPriceUpdates().collect { results.add(it) } }
        runCurrent()
        messagesFlow.emit("""{"type":"ping","data":[]}""")
        runCurrent()

        assertTrue(results.isEmpty())
        job.cancel()
    }

    @Test
    fun `subscribeToPriceUpdates emits failure for malformed JSON`() = runTest {
        val results = mutableListOf<Result<Stock>>()
        val job = launch { repo.subscribeToPriceUpdates().collect { results.add(it) } }
        runCurrent()
        messagesFlow.emit("not-valid-json")
        runCurrent()

        assertTrue(results.isNotEmpty())
        assertTrue(results[0].exceptionOrNull() is DataFailure.Parse)
        job.cancel()
    }

    @Test
    fun `missing trade price emits failure and preserves the previous price`() = runTest {
        val results = mutableListOf<Result<Stock>>()
        val job = launch { repo.subscribeToPriceUpdates().collect { results.add(it) } }
        runCurrent()

        messagesFlow.emit("""{"type":"trade","data":[{"s":"AAPL","p":150}]}""")
        messagesFlow.emit("""{"type":"trade","data":[{"s":"AAPL","p":null}]}""")
        messagesFlow.emit("""{"type":"trade","data":[{"s":"AAPL","p":155}]}""")
        runCurrent()

        assertEquals(3, results.size)
        assertTrue(results[1].isFailure)
        assertEquals(5.0, results[2].getOrThrow().change, 0.0)
        job.cancel()
    }

    @Test
    fun `getCachedStocks delegates to stockCacheDataSource`() = runTest {
        val cachedStocks = listOf(Stock("TSLA", 800.0, 10.0, 1.25))
        coEvery { stockCacheDataSource.load() } returns Pair(cachedStocks, 1_700_000_000L)

        val (stocks, timestamp) = repo.getCachedStocks()

        assertEquals(cachedStocks, stocks)
        assertEquals(1_700_000_000L, timestamp)
    }

    @Test
    fun `subscribeToSymbols calls subscribeMultiple on WebSocket`() = runTest {
        repo.subscribeToSymbols(listOf("AAPL", "GOOG"))
        verify { webSocketDataSource.subscribeMultiple(listOf("AAPL", "GOOG")) }
    }

    @Test
    fun `unsubscribeFromSymbols calls unsubscribeMultiple on WebSocket`() = runTest {
        repo.unsubscribeFromSymbols(listOf("AAPL"))
        verify { webSocketDataSource.unsubscribeMultiple(listOf("AAPL")) }
    }
}
