package com.aquib.pricepulse.domain.failures

sealed class DataFailure(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {

    class Connectivity(cause: Throwable? = null) : DataFailure(
        message = cause?.message ?: "No network connection",
        cause = cause,
    )

    class RateLimited(
        val retryAfterSeconds: Long? = null,
        cause: Throwable? = null,
    ) : DataFailure(
        message = retryAfterSeconds?.let { "Rate limit exceeded. Try again in $it seconds" }
            ?: "Rate limit exceeded",
        cause = cause,
    )

    class Parse(cause: Throwable? = null) : DataFailure(
        message = cause?.message ?: "Unable to parse market data",
        cause = cause,
    )

    class Unknown(cause: Throwable? = null) : DataFailure(
        message = cause?.message ?: "Unknown data error",
        cause = cause,
    )
}
