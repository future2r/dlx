package name.ulbricht.dlx.ui.view.search;

import static java.util.Objects.requireNonNull;

/// An item in the tree of the search view.
///
/// @param result the file or editor with matches
/// @param match  the match, or `null` if the item stands for the whole file
record SearchItem(SearchResult result, SearchResult.Match match) {

    /// Validates the record components.
    SearchItem {
        requireNonNull(result);
    }
}
