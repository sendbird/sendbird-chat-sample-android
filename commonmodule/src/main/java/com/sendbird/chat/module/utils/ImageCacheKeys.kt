package com.sendbird.chat.module.utils

import coil.request.ImageRequest

/**
 * Keys the image in the memory and disk caches on [plainUrl]: the plainUrl of a FileMessage or a
 * Thumbnail, or the plainProfileImageUrl of a User. With file encryption on, their url and profileUrl
 * carry the auth token (SendbirdChat.eKey) of the current connection, which changes at every
 * connection, so caches keyed on them would load the image again. Without a plain URL, Coil keys the
 * image on the URL it loads.
 */
fun ImageRequest.Builder.plainUrlCacheKeys(plainUrl: String?): ImageRequest.Builder {
    if (plainUrl.isNullOrEmpty()) return this
    return memoryCacheKey(plainUrl).diskCacheKey(plainUrl)
}
