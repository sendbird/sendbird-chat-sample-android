package com.sendbird.chat.sample.groupchannel.pushtranslations.ui.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.sendbird.chat.module.ui.base.BaseMainActivity
import com.sendbird.chat.module.utils.SharedPreferenceUtils
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.pushtranslations.R
import com.sendbird.chat.sample.groupchannel.pushtranslations.ui.PushTranslationsApplication
import com.sendbird.chat.sample.groupchannel.pushtranslations.ui.groupchannel.GroupChannelListFragment
import kotlinx.coroutines.launch

class MainActivity : BaseMainActivity() {
    private val viewModel: MainViewModel by viewModels()

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun getFragmentItems(): List<Fragment> = listOf(GroupChannelListFragment())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ((application as PushTranslationsApplication).isFirebaseReady) requestNotificationPermissionOnce()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.keepUpdated() }
        }
        collectWhileStarted(viewModel.state) { invalidateOptionsMenu() }
        collectWhileStarted(viewModel.toasts) { showToast(it) }
    }

    /**
     * From Android 13 the user grants the permission to show notifications. Asks only once, so that
     * a user who declined is not asked on every start.
     */
    private fun requestNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            SharedPreferenceUtils.notificationPermissionRequested ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        SharedPreferenceUtils.notificationPermissionRequested = true
        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        super.onCreateOptionsMenu(menu)
        menuInflater.inflate(R.menu.push_menu, menu)
        return true
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val state = viewModel.state.value
        menu.findItem(R.id.push_notifications)?.apply {
            isChecked = state.isPushOn == true
            isEnabled = state.isPushOn != null && !state.isSaving
        }
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.push_notifications -> {
                viewModel.setPushOn(!item.isChecked)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
