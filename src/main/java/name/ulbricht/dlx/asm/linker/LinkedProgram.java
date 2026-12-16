package name.ulbricht.dlx.asm.linker;

import static java.util.Objects.requireNonNull;

import java.util.List;
import java.util.UUID;

import name.ulbricht.dlx.asm.Diagnostic;
import name.ulbricht.dlx.asm.lexer.Token;

/// The result of the linker stage: a flat, line-grouped token stream that
/// represents the fully-expanded program with all `.include` directives
/// resolved.
///
/// The parser consumes a [LinkedProgram] instead of the
/// tokens of a single file, allowing every diagnostic it produces to be attributed
/// to the originating source file via the parallel [#lineSourceIds] list.
///
/// Single-file programs go through the linker too — they end up with a
/// one-element [#units] list, [#lineSourceIds] containing only the master's id,
/// and no linker diagnostics.
///
/// @param masterId       id of the master source unit (always the first entry
///                       in [#units])
/// @param units          every distinct source file referenced by the program,
///                       master first, followed by includes in resolution order
/// @param linesByUnit    the program's logical lines in linked order; each
///                       inner list comes entirely from a single source unit
/// @param lineSourceIds  parallel to [#linesByUnit]; identifies which
///                       [SourceUnit] each line originates from
/// @param diagnostics    aggregated diagnostics from per-file lexing plus any
///                       errors raised during include resolution
public record LinkedProgram(
        UUID masterId,
        List<SourceUnit> units,
        List<List<Token>> linesByUnit,
        List<UUID> lineSourceIds,
        List<Diagnostic> diagnostics) {

    /// Validates and defensively copies all lists. The two line-parallel lists
    /// must have the same size.
    public LinkedProgram {
        requireNonNull(masterId, "masterId must not be null");
        requireNonNull(units, "units must not be null");
        requireNonNull(linesByUnit, "linesByUnit must not be null");
        requireNonNull(lineSourceIds, "lineSourceIds must not be null");
        requireNonNull(diagnostics, "diagnostics must not be null");

        if (linesByUnit.size() != lineSourceIds.size()) {
            throw new IllegalArgumentException(
                    "linesByUnit and lineSourceIds must have the same size: "
                            + linesByUnit.size() + " vs " + lineSourceIds.size());
        }

        units = List.copyOf(units);
        linesByUnit = linesByUnit.stream().map(List::copyOf).toList();
        lineSourceIds = List.copyOf(lineSourceIds);
        diagnostics = List.copyOf(diagnostics);
    }
}
