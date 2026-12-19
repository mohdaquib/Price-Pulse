package com.aquib.pricepulse.data.mapper

import com.aquib.pricepulse.core.network.dto.FinnhubQuoteResponseDto
import com.aquib.pricepulse.core.network.dto.TradeData
import com.google.gson.Gson
import com.google.gson.JsonSyntaxException
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PriceMapperTest {
    private val gson = Gson()

    @Test
    fun `quote preserves exact decimals, explicit null and omitted fields`() {
        val dto = gson.fromJson(
            """{"c":123.456789012345678901,"d":null,"h":124.000,"t":9007199254740993}""",
            FinnhubQuoteResponseDto::class.java,
        )

        val quote = dto.toDomain("AAPL")

        assertEquals(BigDecimal("123.456789012345678901"), quote.currentPrice)
        assertEquals(BigDecimal("124.000"), quote.highPrice)
        assertEquals(9007199254740993L, quote.timestampEpochSeconds)
        assertNull(quote.change)
        assertNull(quote.percentChange)
        assertEquals(0.0, quote.toStock().change, 0.0)
        assertEquals(0.0, quote.toStock().changePercentage, 0.0)
    }

    @Test
    fun `quote distinguishes missing price from zero and rejects malformed numbers`() {
        for (json in listOf("{}", """{"c":null}""")) {
            val dto = gson.fromJson(json, FinnhubQuoteResponseDto::class.java)
            assertThrows(IllegalArgumentException::class.java) { dto.toDomain("AAPL") }
        }

        val zero = gson.fromJson("""{"c":0}""", FinnhubQuoteResponseDto::class.java)
        assertEquals(BigDecimal.ZERO, zero.toDomain("AAPL").currentPrice)
        assertThrows(JsonSyntaxException::class.java) {
            gson.fromJson("""{"c":"NaN"}""", FinnhubQuoteResponseDto::class.java)
        }
    }

    @Test
    fun `trade preserves price and fractional volume without binary rounding`() {
        val dto = gson.fromJson(
            """{"s":"AAPL","p":0.01234567890123456789,"t":1730000000123,"v":0.123456789123456789}""",
            TradeData::class.java,
        )

        val trade = dto.toDomain()

        assertEquals(BigDecimal("0.01234567890123456789"), trade.price)
        assertEquals(BigDecimal("0.123456789123456789"), trade.volume)
        assertEquals(1730000000123L, trade.timestampEpochMillis)
    }

    @Test
    fun `trade retains optional nulls and rejects missing identity or fractional timestamp`() {
        val dto = TradeData(symbol = "AAPL", price = BigDecimal.ONE)
        val trade = dto.toDomain()

        assertNull(trade.volume)
        assertNull(trade.timestampEpochMillis)
        assertThrows(IllegalArgumentException::class.java) { dto.copy(symbol = " ").toDomain() }
        assertThrows(IllegalArgumentException::class.java) {
            dto.copy(timestamp = BigDecimal("9007199254740993.1")).toDomain()
        }
    }

    @Test
    fun `decimal outside Double range remains valid in domain and fails Stock projection`() {
        val price = BigDecimal("1E+400")
        val quote = FinnhubQuoteResponseDto(currentPrice = price).toDomain("AAPL")

        assertEquals(price, quote.currentPrice)
        assertThrows(IllegalArgumentException::class.java) { quote.toStock() }
    }
}
