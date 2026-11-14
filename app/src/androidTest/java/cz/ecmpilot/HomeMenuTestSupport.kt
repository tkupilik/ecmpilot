package cz.ecmpilot

import androidx.compose.ui.test.*

/** A LazyColumn item may not have a semantics node until it is scrolled into view. */
internal fun SemanticsNodeInteractionsProvider.homeMenu(tag: String): SemanticsNodeInteraction {
    onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tag))
    return onNodeWithTag(tag)
}
