package dev.purpose.serenade.engine

/**
 * Pull-to-refresh target and scroll preservation helper modeled on
 * `.ref/ClintBrowser/.../refreshlink/RefreshLinkTarget.kt`.
 */
data class RefreshLinkTarget(
    val url: String,
    val scrollX: Int,
    val scrollY: Int,
) {
    companion object {
        fun capture(url: String, scrollX: Int, scrollY: Int): RefreshLinkTarget =
            RefreshLinkTarget(
                url = url,
                scrollX = scrollX.coerceAtLeast(0),
                scrollY = scrollY.coerceAtLeast(0),
            )

        fun shouldAllowPullToRefresh(
            pageAllowsPull: Boolean,
            scrollY: Int,
            isDraggingInnerScroller: Boolean,
            isFullscreen: Boolean,
        ): Boolean = pageAllowsPull && scrollY <= 0 && !isDraggingInnerScroller && !isFullscreen
    }
}
