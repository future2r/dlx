# DLX Simulator

Simulator for the DLX RISC processor with Java 27 and JavaFX 27: an assembler for DLX source files
and a CPU with a classic 5-stage pipeline, shown in a desktop application with editor, registers,
memory and pipeline views.

![DLX Simulator: an example program in the editor after twelve cycles, with its outline, the five pipeline stages and the console output](docs/screenshot.png)

The project is also intended as a programming tutorial.

## Architecture

- **Assembler**: four stages (lexer, linker, parser, compiler) with algebraic data types for tokens, AST nodes and
  operands. The linker resolves `.include` directives across files and keeps the file of every diagnostic.
- **CPU**: 5-stage pipeline with hazard detection, data forwarding and a snapshot-then-commit execution model.

## Requirements

JDK 27 as `JAVA_HOME` (Maven runs on it) and as a toolchain in `~/.m2/toolchains.xml` (compiling, tests, running and
packaging use it).

## Build and run

| Command | Result |
|---|---|
| `./mvnw verify` | Compiles (warnings are errors), checks the code style with Checkstyle, runs the tests, checks the Javadoc for completeness |
| `./mvnw compile exec:exec` | Starts the simulator |
| `./mvnw -Ppackage package` | Runtime image (`target/image`), application folder (`target/dist/DLX-Simulator`) and its ZIP |

## Assembler dialect

- Segments `.data` and `.text`; data declarations `.word`, `.half`, `.byte`, `.ascii`, `.asciiz`, `.space`, `.align`.
- A label that names nothing, or has the name of a register or an instruction, is reported as a warning.
- A number that does not fit into its field is truncated and reported as a warning; one with more than 32 bits is an
  error. Most instructions read their 16-bit field as signed, so an address above 32767 is loaded with `lhi` and `ori`.
- The editor underlines problems while typing. After a short pause it also reports what only the compiler finds, such as
  a missing label, unless there are other errors. A file that another open program includes is checked as a part of it.
- Format in the Edit menu arranges labels, instructions, operands and comments in columns. A preference does this
  whenever a file is saved.
- Compile and Load translates the program of the selected tab, or the one chosen with "Use as Main Program" in the Build
  menu. Its tab has a bold title, and it stays chosen until its tab is closed.
- Unaligned access to words and half-words aborts the program.
- `.include "relative/path.s"` splices in another source file. The path is relative to the including file, or to the
  open folder if that file has never been saved; absolute paths are rejected, cycles are reported. A file may be
  included more than once. If it is open in the editor, the linker uses the live buffer. Otherwise a change by
  another program is noticed when the window gets the focus. A missing file can be created from the context menu of its
  entry in the Problems view.

## Releases

A release is a commit whose POM carries the version without `-SNAPSHOT`, with a tag `vX.Y.Z` on it (numbers only, as
jpackage requires). The property `app.version` never has the suffix and must already be the release version. To release
`1.0.2` from an up-to-date `main` without local changes (the quotes are for PowerShell):

```
./mvnw versions:set "-DnewVersion=1.0.2" "-DgenerateBackupPoms=false"
./mvnw verify
git commit -am "Release 1.0.2"
git tag v1.0.2
./mvnw versions:set "-DnewVersion=1.0.3-SNAPSHOT" "-DgenerateBackupPoms=false"
./mvnw versions:set-property "-Dproperty=app.version" "-DnewVersion=1.0.3" "-DgenerateBackupPoms=false"
./mvnw verify
git commit -am "Start development of 1.0.3"
git push origin main v1.0.2
```

The tag starts `release.yml`, which stops if the tag, the project version and `app.version` differ. It builds, tests
and publishes a GitHub release with unsigned ZIPs for Windows and Linux (x64). Afterwards, complete the release notes on
GitHub: the generated ones list only pull requests. If the workflow fails because of the code, fix it and release the
next version instead of moving the tag.

## License

[MIT License](LICENSE)
