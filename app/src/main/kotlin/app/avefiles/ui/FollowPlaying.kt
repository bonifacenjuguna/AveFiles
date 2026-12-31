package app.avefiles.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/*
 * While the full player covers a list, the list keeps the playing song in view, so it is
 * there on return. It moves only then: a list being read is never pulled away.
 * [index] is the song's place among the list's items, or -1 when it is not in the list.
 */

@Composable
fun FollowPlaying(state: LazyGridState, covered: Boolean, index: Int) {
    LaunchedEffect(state, covered, index) {
        if (!covered || index < 0) return@LaunchedEffect
        val info = state.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.index == index }
        // The lower part is left out, as the music card will lie over it.
        val seen = row != null && row.offset.y >= 0 && row.offset.y + row.size.height <= info.viewportSize.height * 2 / 3
        if (!seen) state.scrollToItem(index, -info.viewportSize.height / 3)
    }
}

@Composable
fun FollowPlaying(state: LazyListState, covered: Boolean, index: Int) {
    LaunchedEffect(state, covered, index) {
        if (!covered || index < 0) return@LaunchedEffect
        val info = state.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { it.index == index }
        val seen = row != null && row.offset >= 0 && row.offset + row.size <= info.viewportSize.height * 2 / 3
        if (!seen) state.scrollToItem(index, -info.viewportSize.height / 3)
    }
}
