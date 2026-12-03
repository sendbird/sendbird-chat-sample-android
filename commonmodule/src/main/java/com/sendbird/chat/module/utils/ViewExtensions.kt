package com.sendbird.chat.module.utils

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Collects [flow] while this owner is started. Use the view lifecycle owner in a fragment. */
fun <T> LifecycleOwner.collectWhileStarted(flow: Flow<T>, action: suspend (T) -> Unit) {
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            flow.collect { action(it) }
        }
    }
}

/**
 * While the list shows its start, keeps it there when items are inserted or moved to position 0.
 * RecyclerView otherwise keeps its previous first item in place, and the new one stays out of
 * sight, below the bottom of a reversed chat or above the top of a channel list. The layout has not
 * run yet when the observer is called, so the check sees what the user saw.
 *
 * Call it after the layout manager and the adapter are set.
 */
fun RecyclerView.stayAtStartOnInsert() {
    val layoutManager = layoutManager as LinearLayoutManager
    val startDirection = if (layoutManager.reverseLayout) 1 else -1
    checkNotNull(adapter).registerAdapterDataObserver(object : RecyclerView.AdapterDataObserver() {
        override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = stayAtStart(positionStart)

        override fun onItemRangeMoved(fromPosition: Int, toPosition: Int, itemCount: Int) = stayAtStart(toPosition)

        private fun stayAtStart(changedPosition: Int) {
            if (changedPosition == 0 && !canScrollVertically(startDirection)) layoutManager.scrollToPosition(0)
        }
    })
}

/**
 * Calls [onVisible] whenever the last item is visible after a scroll or a layout, so that the next
 * page is also loaded when the loaded items do not fill the screen.
 */
fun RecyclerView.doOnLastItemVisible(onVisible: () -> Unit) {
    addOnScrollListener(object : RecyclerView.OnScrollListener() {
        override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
            val layoutManager = recyclerView.layoutManager as? LinearLayoutManager ?: return
            val itemCount = recyclerView.adapter?.itemCount ?: return
            if (itemCount > 0 && layoutManager.findLastVisibleItemPosition() >= itemCount - 1) onVisible()
        }
    })
}
