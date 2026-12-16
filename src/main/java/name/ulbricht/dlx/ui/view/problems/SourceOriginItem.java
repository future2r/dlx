package name.ulbricht.dlx.ui.view.problems;

import static java.util.Objects.requireNonNull;

/// Represents the group of all problems of one file in the problems tree view.
///
/// @param sourceOrigin    the source origin that gives the group its name
/// @param diagnosticCount the number of problems in the group
public record SourceOriginItem(SourceOrigin sourceOrigin, int diagnosticCount) implements ProblemItem {

    /// Creates a new source group item.
    public SourceOriginItem {
        requireNonNull(sourceOrigin);
    }
}
