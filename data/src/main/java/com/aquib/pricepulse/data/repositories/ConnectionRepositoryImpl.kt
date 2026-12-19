package com.aquib.pricepulse.data.repositories

import com.aquib.pricepulse.core.network.datasource.MarketStreamDataSource
import com.aquib.pricepulse.data.mapper.toDataFailure
import com.aquib.pricepulse.domain.repositories.ConnectionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionRepositoryImpl @Inject constructor(
    private val webSocketDataSource: MarketStreamDataSource,
) : ConnectionRepository {
    override val connectionState: StateFlow<Boolean> = webSocketDataSource.connectionState

    override suspend fun connect(): Result<Unit> = try {
        webSocketDataSource.connect()
        Result.success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error.toDataFailure())
    }

    override suspend fun disconnect(): Result<Unit> = try {
        webSocketDataSource.disconnect()
        Result.success(Unit)
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error.toDataFailure())
    }
}
