package com.sendbird.chat.compose

import android.app.Application
import android.content.Context
import android.util.Log
import com.sendbird.chat.compose.data.AppPreferences
import com.sendbird.chat.compose.data.ChatSession
import com.sendbird.chat.compose.push.NoPushSupport
import com.sendbird.chat.compose.push.PushSupport
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.plus

/**
 * The application class of every Compose sample. A sample extends it to add its feature through
 * [createCustomization].
 */
open class SampleApplication : Application() {

    lateinit var container: AppContainer
        private set

    /** What the sample adds to the shared screens. Called once, when the process starts. */
    protected open fun createCustomization(): SampleCustomization = SampleCustomization()

    /** Only the push notification samples receive pushes. Called once, when the process starts. */
    protected open fun createPushSupport(): PushSupport = NoPushSupport

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this, createCustomization(), createPushSupport())
        container.session.initialize()
        container.push.onAppCreated(this)
    }
}

/** The container of the sample's application. */
val Context.sampleContainer: AppContainer
    get() = checkNotNull(applicationContext as? SampleApplication) {
        "Set an application class that extends SampleApplication in the sample's manifest"
    }.container

/** Manual dependency container. */
class AppContainer(
    application: Application,
    val customization: SampleCustomization,
    val push: PushSupport,
) {
    /** Outlives every screen. Used for work that must finish after a screen closes. */
    val appScope: CoroutineScope = MainScope() + CoroutineExceptionHandler { _, e ->
        // For example a failed write of the saved settings. Losing it is better than closing the app.
        Log.e("SampleApplication", "Background work failed", e)
    }
    val preferences = AppPreferences(application)
    val session = ChatSession(application, preferences, push, appScope, onSignedOut = customization::onSignedOut)
}
