package com.aquib.pricepulse.feature.price.viewmodel

import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aquib.pricepulse.core.common.config.AppConstants
import com.aquib.pricepulse.core.common.ui.ContentState
import com.aquib.pricepulse.core.common.util.DispatcherProvider
import com.aquib.pricepulse.domain.repositories.Notifier
import com.aquib.pricepulse.domain.entities.AlertCondition
import com.aquib.pricepulse.domain.entities.PriceAlert
import com.aquib.pricepulse.domain.entities.Stock
import com.aquib.pricepulse.domain.failures.DataFailure
import com.aquib.pricepulse.domain.usecases.AddAlertUseCase
import com.aquib.pricepulse.domain.usecases.AddToWatchlistUseCase
import com.aquib.pricepulse.domain.usecases.CheckAlertsUseCase
import com.aquib.pricepulse.domain.usecases.GetCachedStocksUseCase
import com.aquib.pricepulse.domain.usecases.GetInitialStocksUseCase
import com.aquib.pricepulse.domain.usecases.ManageConnectionUseCase
import com.aquib.pricepulse.domain.usecases.ObserveAlertsUseCase
import com.aquib.pricepulse.domain.usecases.ObserveOrderBookUseCase
import com.aquib.pricepulse.domain.usecases.ObserveWatchlistUseCase
import com.aquib.pricepulse.domain.usecases.RemoveAlertUseCase
import com.aquib.pricepulse.domain.usecases.RemoveFromWatchlistUseCase
import com.aquib.pricepulse.domain.usecases.SubscribeToPriceUpdatesUseCase
import com.aquib.pricepulse.domain.usecases.WatchSymbolsUseCase
import com.aquib.pricepulse.feature.price.state.AppTab
import com.aquib.pricepulse.feature.price.state.PriceTrackerUiState
import com.aquib.pricepulse.feature.price.state.StockUiModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class PriceTrackerViewModel @Inject constructor(
    private val getInitialStocksUseCase: GetInitialStocksUseCase,
    private val getCachedStocksUseCase: GetCachedStocksUseCase,
    private val subscribeToPriceUpdatesUseCase: SubscribeToPriceUpdatesUseCase,
    private val watchSymbolsUseCase: WatchSymbolsUseCase,
    private val manageConnectionUseCase: ManageConnectionUseCase,
    private val observeWatchlistUseCase: ObserveWatchlistUseCase,
    private val addToWatchlistUseCase: AddToWatchlistUseCase,
    private val removeFromWatchlistUseCase: RemoveFromWatchlistUseCase,
    private val observeAlertsUseCase: ObserveAlertsUseCase,
    private val addAlertUseCase: AddAlertUseCase,
    private val removeAlertUseCase: RemoveAlertUseCase,
    private val checkAlertsUseCase: CheckAlertsUseCase,
    private val notifier: Notifier,
    private val observeOrderBookUseCase: ObserveOrderBookUseCase,
    private val dispatchers: DispatcherProvider,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PriceTrackerUiState())
    val uiState: StateFlow<PriceTrackerUiState> = _uiState.asStateFlow()

    private val priceHistories = mutableMapOf<String, ArrayDeque<Float>>()
    private var orderBookJob: Job? = null

    companion object {
        private const val MAX_HISTORY_SIZE = 50
    }

    init {
        loadInitialStocks()

        subscribeToPriceUpdatesUseCase()
            .onEach { result ->
                result.onSuccess { stock -> updateStockData(stock) }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(contentState = error.toContentError("Update error: "))
                        }
                    }
            }
            .launchIn(viewModelScope)

        manageConnectionUseCase.connectionState
            .onEach { connected ->
                _uiState.update { it.copy(isConnected = connected) }
                if (connected && _uiState.value.isRunning) {
                    watchSymbolsUseCase.subscribe(AppConstants.STOCK_SYMBOLS)
                }
            }
            .launchIn(viewModelScope)

        observeWatchlistUseCase()
            .onEach { watchlist -> _uiState.update { it.copy(watchlist = watchlist) } }
            .launchIn(viewModelScope)

        observeAlertsUseCase()
            .onEach { alerts -> _uiState.update { it.copy(alerts = alerts) } }
            .launchIn(viewModelScope)
    }

    private fun loadInitialStocks() {
        viewModelScope.launch(dispatchers.main) {
            // Phase 1: show cache immediately so the screen is never blank while offline
            val (cached, timestamp) = getCachedStocksUseCase()
            if (cached.isNotEmpty()) {
                cached.forEach { stock ->
                    priceHistories.getOrPut(stock.symbol) { ArrayDeque() }.addLast(stock.price.toFloat())
                }
                _uiState.update { state ->
                    state.copy(
                        stocks = cached.map { it.toUiModel() }.sortedByDescending { it.price },
                        isOffline = true,
                        cacheTimestamp = timestamp,
                        contentState = ContentState.Content,
                    )
                }
            } else {
                _uiState.update { it.copy(contentState = ContentState.Loading) }
            }

            // Phase 2: fetch fresh data from REST — replaces cache on success
            val result = getInitialStocksUseCase(AppConstants.STOCK_SYMBOLS)
            result.onSuccess { stocks ->
                if (stocks.isNotEmpty()) {
                    stocks.forEach { stock ->
                        priceHistories.getOrPut(stock.symbol) { ArrayDeque() }.addLast(stock.price.toFloat())
                    }
                    _uiState.update { state ->
                        state.copy(
                            stocks = stocks.map { it.toUiModel() }.sortedByDescending { it.price },
                            isOffline = false,
                            cacheTimestamp = null,
                            contentState = ContentState.Content,
                        )
                    }
                } else {
                    _uiState.update { state ->
                        if (state.stocks.isEmpty()) {
                            val failure = DataFailure.Unknown(IllegalStateException("No data available"))
                            state.copy(
                                contentState = ContentState.Error(
                                    failure = failure,
                                    message = failure.message.orEmpty(),
                                )
                            )
                        } else {
                            state.copy(contentState = ContentState.Content)
                        }
                    }
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    if (state.stocks.isEmpty()) {
                        state.copy(contentState = error.toContentError("Failed to load stocks: "))
                    } else {
                        state.copy(contentState = ContentState.Content)
                    }
                }
            }
        }
    }

    fun toggleFeed() {
        if (_uiState.value.isRunning) stopFeed() else startFeed()
    }

    private fun startFeed() {
        _uiState.update { it.copy(isRunning = true, contentState = ContentState.Content) }
        viewModelScope.launch(dispatchers.main) {
            manageConnectionUseCase.connect()
            watchSymbolsUseCase.subscribe(AppConstants.STOCK_SYMBOLS)
        }
    }

    private fun stopFeed() {
        _uiState.update { it.copy(isRunning = false) }
        viewModelScope.launch(dispatchers.main) {
            watchSymbolsUseCase.unsubscribe(AppConstants.STOCK_SYMBOLS)
            manageConnectionUseCase.disconnect()
        }
    }

    private fun updateStockData(stock: Stock) {
        val history = priceHistories.getOrPut(stock.symbol) { ArrayDeque() }
        history.addLast(stock.price.toFloat())
        if (history.size > MAX_HISTORY_SIZE) history.removeFirst()
        val snapshot = history.toList()

        _uiState.update { state ->
            val updatedStocks = state.stocks
                .map {
                    if (it.symbol == stock.symbol) it.copy(
                        price = stock.price,
                        change = stock.change,
                        changePercentage = stock.changePercentage,
                        flashColor = if (stock.change >= 0) Color.Green else Color.Red,
                        priceHistory = snapshot
                    ) else it
                }
                .sortedByDescending { it.price }
            state.copy(stocks = updatedStocks)
        }

        // Check alerts against current in-memory list — no DataStore I/O on every tick
        val triggered = checkAlertsUseCase(_uiState.value.alerts, stock.symbol, stock.price)
        if (triggered.isNotEmpty()) {
            viewModelScope.launch(dispatchers.main) {
                triggered.forEach { alert ->
                    notifier.notify(alert, stock.price)
                    removeAlertUseCase(alert.id)
                }
            }
        }

        viewModelScope.launch(dispatchers.main) {
            delay(500)
            _uiState.update { state ->
                state.copy(stocks = state.stocks.map {
                    if (it.symbol == stock.symbol) it.copy(flashColor = null) else it
                })
            }
        }
    }

    fun selectStock(symbol: String?) {
        orderBookJob?.cancel()
        orderBookJob = null
        _uiState.update { it.copy(selectedSymbol = symbol, orderBook = null) }
        if (symbol != null) {
            val price = _uiState.value.stocks.find { it.symbol == symbol }?.price ?: 0.0
            orderBookJob = viewModelScope.launch(dispatchers.main) {
                observeOrderBookUseCase(symbol, price).collect { book ->
                    _uiState.update { it.copy(orderBook = book) }
                }
            }
        }
    }

    fun toggleWatchlist(symbol: String) {
        viewModelScope.launch(dispatchers.main) {
            if (_uiState.value.watchlist.contains(symbol)) {
                removeFromWatchlistUseCase(symbol)
            } else {
                addToWatchlistUseCase(symbol)
            }
        }
    }

    fun setActiveTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab, selectedSymbol = null) }
    }

    fun showAlertDialog(symbol: String) {
        _uiState.update { it.copy(showAlertDialogForSymbol = symbol) }
    }

    fun dismissAlertDialog() {
        _uiState.update { it.copy(showAlertDialogForSymbol = null) }
    }

    fun addAlert(symbol: String, targetPrice: Double, condition: AlertCondition) {
        viewModelScope.launch(dispatchers.main) {
            addAlertUseCase(
                PriceAlert(
                    id = UUID.randomUUID().toString(),
                    symbol = symbol,
                    targetPrice = targetPrice,
                    condition = condition
                )
            )
            dismissAlertDialog()
        }
    }

    fun removeAlert(id: String) {
        viewModelScope.launch(dispatchers.main) { removeAlertUseCase(id) }
    }

    fun toggleDarkMode() {
        _uiState.update { it.copy(isDarkMode = !it.isDarkMode) }
    }

    fun clearError() {
        _uiState.update { it.copy(contentState = ContentState.Content) }
    }

    fun refresh() {
        loadInitialStocks()
    }

    override fun onCleared() {
        stopFeed()
        super.onCleared()
    }

    private fun Throwable.toContentError(prefix: String): ContentState.Error<DataFailure> {
        if (this is CancellationException) throw this
        val failure = this as? DataFailure ?: DataFailure.Unknown(this)
        return ContentState.Error(
            failure = failure,
            message = "$prefix${failure.message}",
        )
    }

    private fun Stock.toUiModel(): StockUiModel = StockUiModel(
        symbol = symbol,
        price = price,
        change = change,
        changePercentage = changePercentage,
        priceHistory = priceHistories[symbol]?.toList() ?: emptyList()
    )
}
