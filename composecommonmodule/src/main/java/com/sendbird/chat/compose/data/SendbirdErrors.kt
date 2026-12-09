package com.sendbird.chat.compose.data

import com.sendbird.android.exception.SendbirdError
import com.sendbird.android.exception.SendbirdException

/** The errors of the connection, the network or a busy server. Trying again later can help. */
private val TEMPORARY_ERRORS = setOf(
    SendbirdError.ERR_CONNECTION_REQUIRED,
    SendbirdError.ERR_NETWORK,
    SendbirdError.ERR_NETWORK_ROUTING_ERROR,
    SendbirdError.ERR_ACK_TIMEOUT,
    SendbirdError.ERR_WEBSOCKET_CONNECTION_CLOSED,
    SendbirdError.ERR_WEBSOCKET_CONNECTION_CLOSED_AFTER_DNS_FALLBACK,
    SendbirdError.ERR_WEBSOCKET_CONNECTION_FAILED,
    SendbirdError.ERR_CONNECTION_DELAYED,
    SendbirdError.ERR_INTERNAL_SERVER_ERROR,
    SendbirdError.ERR_RATE_LIMIT_EXCEEDED,
)

/** True when the same request can succeed later, such as once connected again. */
val Throwable.isTemporarySendbirdError: Boolean
    get() = this is SendbirdException && code in TEMPORARY_ERRORS
