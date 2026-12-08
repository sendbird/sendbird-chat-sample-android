package com.sendbird.chat.compose.ui.media

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import coil3.compose.AsyncImage
import com.sendbird.android.SendbirdChat
import com.sendbird.chat.compose.R
import com.sendbird.chat.compose.data.connections
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.rememberImageModel

/**
 * @param url The URL when the photo was opened. With file encryption on, its auth token may be of an
 *            earlier connection, for example when the system restored this screen after process
 *            death, and it is empty while a login with the cached user has not connected yet. So the
 *            URL is built again with the current token, as FileMessage.url does, now and after each
 *            reconnection.
 * @param plainUrl [url] without the auth token, which keys the photo in the image caches.
 */
@Composable
fun PhotoViewerScreen(url: String, plainUrl: String, title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val currentUrl by produceState(withCurrentAuthToken(url, plainUrl), url, plainUrl) {
        connections().collect { value = withCurrentAuthToken(url, plainUrl) }
    }
    // Saved, so that the zoom survives a rotation.
    var scale by rememberSaveable { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { _, zoomChange, panChange, _ ->
        scale = (scale * zoomChange).coerceIn(1f, 5f)
        offset = if (scale > 1f) offset + panChange else Offset.Zero
    }

    Scaffold(modifier = modifier, topBar = { BackTopAppBar(title, onBack) }) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black)
                .transformable(transformState),
        ) {
            AsyncImage(
                model = rememberImageModel(currentUrl, plainUrl),
                contentDescription = stringResource(R.string.photo),
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
        }
    }
}

/** A URL without an auth token, such as of a local file or with file encryption off, stays as it is. */
private fun withCurrentAuthToken(url: String, plainUrl: String): String =
    if (plainUrl.isNotEmpty() && url != plainUrl) "$plainUrl?auth=${SendbirdChat.eKey}" else url
