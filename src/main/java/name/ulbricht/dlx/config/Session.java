package name.ulbricht.dlx.config;

import java.nio.file.Path;
import java.util.List;

/// The files that were open when the application was closed.
///
/// @param files      the files in the order of their tabs
/// @param activeFile the file of the selected tab, or `null` if that had no file
/// @param mainFile   the file of the main program, or `null` if there was none or it had no file
public record Session(List<Path> files, Path activeFile, Path mainFile) {

    /// A session without any files.
    public static final Session EMPTY = new Session(List.of(), null, null);

    /// Creates the record with a copy of the list.
    public Session {
        files = List.copyOf(files);
    }
}
