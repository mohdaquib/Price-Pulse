package com.aquib.pricepulse.data.mapper

import com.aquib.pricepulse.core.network.error.HttpStatusException
import com.aquib.pricepulse.domain.failures.DataFailure
import com.google.gson.JsonParseException
import java.io.IOException
import kotlinx.coroutines.CancellationException

internal fun Throwable.toDataFailure(): DataFailure = when (this) {
    is CancellationException -> throw this
    is DataFailure -> this
    is IOException -> DataFailure.Connectivity(this)
    is HttpStatusException -> {
        if (statusCode == HTTP_TOO_MANY_REQUESTS) {
            DataFailure.RateLimited(retryAfterSeconds, this)
        } else {
            DataFailure.Unknown(this)
        }
    }
    is JsonParseException, is IllegalArgumentException -> DataFailure.Parse(this)
    else -> DataFailure.Unknown(this)
}

private const val HTTP_TOO_MANY_REQUESTS = 429
