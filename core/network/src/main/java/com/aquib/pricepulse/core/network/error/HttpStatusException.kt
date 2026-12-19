package com.aquib.pricepulse.core.network.error

class HttpStatusException(
    val statusCode: Int,
    val retryAfterSeconds: Long? = null,
) : Exception("HTTP $statusCode")
