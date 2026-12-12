package com.aquib.pricepulse.core.common.ui

sealed interface ContentState<out Failure> {
    data object Loading : ContentState<Nothing>
    data object Content : ContentState<Nothing>

    data class Error<out Failure>(
        val failure: Failure,
        val message: String,
    ) : ContentState<Failure>
}

interface BaseUiState<out Failure> {
    val contentState: ContentState<Failure>
}
