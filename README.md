# DLX Simulator

Simulator for the DLX RISC processor with Java 27 and JavaFX 27: an assembler for DLX source files
and a CPU with a classic 5-stage pipeline, shown in a desktop application with editor, registers,
memory and pipeline views.

![DLX Simulator: an example program in the editor after twelve cycles, with its outline, the five pipeline stages and the console output](docs/screenshot.png)

## What you'll find in this project

This project is also intended as a programming tutorial. Here is what it demonstrates from a
developer's perspective:

- **Modern Java**: sealed types, records, pattern matching and switch expressions
- **JavaFX and MVVM**: property binding, FXML with factory-based dependency injection, and syntax
  highlighting via the incubator rich text modules
- **Java Module System**: a single application module with selective package opening for JavaFX
  reflection
- **Theming**: light and dark theme with CSS stylesheet swapping; the automatic theme follows the
  system preference
- **Internationalization**: resource bundles for English and German, integrated with FXML property
  references
- **Testing**: JUnit with parameterized tests, pipeline tests over the example programs, and
  in-memory preference mocks
- **Compiler pipeline**: four-stage assembler (lexer, linker, parser, compiler) with algebraic data
  types for tokens, AST nodes and operands; the linker resolves cross-file `.include` directives
  and preserves per-file diagnostic attribution
- **CPU simulation**: 5-stage pipeline with hazard detection, data forwarding and a
  snapshot-then-commit execution model

## Requirements

- JDK 27, with `JAVA_HOME` pointing to it: Maven runs on it.
- An entry for this JDK in `~/.m2/toolchains.xml`: compiling, testing, running and packaging use it.

  ```xml
  <toolchains>
      <toolchain>
          <type>jdk</type>
          <provides>
              <version>27</version>
          </provides>
          <configuration>
              <jdkHome>/path/to/jdk-27</jdkHome>
          </configuration>
      </toolchain>
  </toolchains>
  ```

Maven itself is provided by the Maven Wrapper.

## Build and run

| Command | Result |
|---|---|
| `./mvnw verify` | Compiles (warnings are errors), checks the code style with Checkstyle, runs the tests, checks the Javadoc for completeness |
| `./mvnw compile exec:exec` | Starts the simulator |
| `./mvnw -Ppackage package` | Runtime image (`target/image`), application folder (`target/dist/DLX-Simulator`) and its ZIP |

On Windows use `mvnw.cmd` instead of `./mvnw`.

The picture at the top of this file is rendered without a window (it opens `assets/examples/uppercase.s`,
compiles and loads it and steps through twelve cycles):
`./mvnw test -Dtest=ReadmeScreenshotTest -Dscreenshot=docs/screenshot.png`.

## Using

1. Open a DLX source file from `assets/examples`. The packaged application contains this folder as `examples`
   on Windows and as `lib/examples` on Linux.
2. Choose *Compile and Load*. All registers are set to zero and the console is cleared.
3. Choose *Run*.
4. Watch the pipeline, registers and memory change. The console keeps the latest output, at most 100,000
   characters.

## Source file syntax

A DLX source file is a stream of lines containing labels, instructions, comments and assembler
directives:

- **Segments**: `.data` and `.text` switch between data and code sections.
- **Labels**: `name:` in front of an instruction or a data declaration, or on a line of its own above
  it. A label that names nothing, such as one at the end of a section, is reported as a warning.
  So is one with the name of a register or an instruction, as it cannot be used.
- **Data declarations**: `.word`, `.half`, `.byte`, `.ascii`, `.asciiz`, `.space`, `.align`.
- **Numbers**: decimal or hexadecimal (`0x…`), with an optional sign. A number that does not fit into
  its field is truncated and reported as a warning, one with more than 32 bits is an error.
  Most instructions read their 16-bit field as signed: a decimal number or the address of a label above
  32767 is reported there as well. Load such an address with `lhi` and `ori`.
- **Alignment**: the address of a word must be a multiple of 4, that of a half-word a multiple of 2;
  any other access aborts the program. Put `.align 2` in front of a `.word` that follows bytes or text.
- **Includes**: `.include "relative/path.s"` splices another source file in at this point. It
  stands on a line of its own, without a label.
  - The path is resolved relative to the directory of the **including** file (the master for
    top-level includes; the included file for nested ones).
  - Absolute paths are rejected. So is including from an unsaved master, since there is no
    directory to resolve against; save the master first.
  - Includes can be nested arbitrarily; cycles are detected and reported as a diagnostic. The same
    file may be included more than once; it is loaded just once but its contents are spliced in at
    every inclusion point.
  - If an included file is open in another editor tab, the linker uses the live buffer
    rather than the on-disk content, so errors update as you type.
  - Errors in an included file are attributed to that file in the Problems view; clicking one opens
    the file (loading it into a new tab if needed) and jumps to the line.

See [`assets/examples/include_main.s`](assets/examples/include_main.s) and
[`assets/examples/include_utils.s`](assets/examples/include_utils.s) for a minimal include pair.

## Assets

- `assets/examples`: example DLX programs (also used by the tests).
- `assets/design`: the original splash image. The application loads its splash screen from
  `src/main/resources/name/ulbricht/dlx/ui/image/splash.png`.

## Releases

A release is a commit whose POM carries the version without `-SNAPSHOT`, with a tag `vX.Y.Z` on it
(numbers only, as jpackage requires). The next commit moves on to the next `-SNAPSHOT` version. The
example releases `1.0.2` from an up-to-date `main` without local changes; the quotes are needed in
PowerShell.

1. Set the release version. The property `app.version` in `pom.xml` never has the suffix `-SNAPSHOT`
   and must already be the same version; if not, set it as in step 4.

   ```
   ./mvnw versions:set "-DnewVersion=1.0.2" "-DgenerateBackupPoms=false"
   ```

2. Check the build.

   ```
   ./mvnw verify
   ```

3. Commit and tag.

   ```
   git commit -am "Release 1.0.2"
   git tag v1.0.2
   ```

4. Set the next development version, check the build again and commit.

   ```
   ./mvnw versions:set "-DnewVersion=1.0.3-SNAPSHOT" "-DgenerateBackupPoms=false"
   ./mvnw versions:set-property "-Dproperty=app.version" "-DnewVersion=1.0.3" "-DgenerateBackupPoms=false"
   ./mvnw verify
   git commit -am "Start development of 1.0.3"
   ```

5. Push the branch and the tag.

   ```
   git push origin main v1.0.2
   ```

The tag starts the workflow `.github/workflows/release.yml`. It stops if the tag, the version of the
project and `app.version` differ. Otherwise it builds and tests the application with `-Ppackage` on
Windows (x64) and Linux (x64), and publishes a GitHub release with the two ZIPs `dlx-X.Y.Z-win.zip`
and `dlx-X.Y.Z-linux.zip`. The ZIPs contain the application folder with its own Java runtime; nothing
needs to be installed. They are not signed.

Afterwards, complete the release notes on GitHub: the generated ones list only pull requests. If the
workflow fails because of the code or the configuration, fix it and release the next version instead
of moving the tag.

## Icons

The application icon (a processor chip: a dark grey package with five pins on every side and an
orange die) is drawn by `tools/IconGenerator.java`. Regenerate it from the project root with
`java tools/IconGenerator.java` (JDK 27). It overwrites the window icons
`src/main/resources/name/ulbricht/dlx/icons/app-<size>.png` (16 to 256 pixels) and the jpackage icons
`src/packaging/windows/dlx.ico`, `src/packaging/linux/dlx.png` and `src/packaging/macos/dlx.icns`.

## License

[MIT License](LICENSE)
