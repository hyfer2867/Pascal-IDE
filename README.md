# Pascal Studio

A local Free Pascal IDE for macOS, built with Swing. Open **Pascal IDE.command** to start. On first launch the script compiles the Java frontend. To open another source file, pass its path as the first argument.

Requires a JDK (17+ with javac), Python 3.9+, Free Pascal, and LLDB's debug adapter (`lldb-dap` on PATH or available through `xcrun`). The launcher uses JAVA_HOME, the runtime bundled with PyCharm, or a system JDK. The earlier Tk interface remains available via `python3 ide.py`.

## Run and debug

The toolbar selector defaults to **Current File**. Use **Edit Configurations…** in the toolbar selector to save a named main program, arguments and working directory. Paths are relative to the project folder. Arguments accept shell-style quotes. Choose **Current File** before creating another profile. Profiles are stored in the project's `.pascal-studio/run.properties`. Modified open files are saved before building.

To supply default arguments from a source file, add a comment near the top such as `// pascal-studio: args board.dat white`. An explicit argument list in the run configuration takes precedence.

For arguments that should survive replacing the source, put them in a neighboring file named after the source with an added `.args` suffix, for example `main.pas.args`. Run and Debug read it automatically when the launch configuration leaves arguments blank.

Click the gutter to set a breakpoint. Start debugging to see the call stack, variables and watches. Select a frame to inspect its variables and source location. Expand a structured value to inspect the children supplied by LLDB. Enter a watch under **Watches**, then press Return. Backspace removes the selected watch. Hover over a variable in the selected source frame for its paused value. **Pause** suspends a running debug session. During debugging the console appears beside the inspector. Type directly after the output and press Return to send a line. Select text and use ⌘C to copy it.

Variable and expression support depends on the DWARF information emitted by FPC and the Pascal types understood by the installed LLDB. Watches refresh when execution stops or the selected frame changes. Breakpoints apply when starting a session.

## Files and editing

Use **+** to create a named Pascal program, unit, include, text file, directory or file with a custom extension. New items are created immediately in the selected directory. Existing names are protected. Modified files are saved before a run and when closing the window. The compiler defaults to ObjFPC mode. The **?** button lists the available shortcuts.

The editor suggests completions as you type. Use the arrow keys to select a suggestion and Return to insert it. Hover over a supported built-in, statement, or local declaration for quick documentation. The offline catalog includes routines such as WriteLn, ReadLn, Length and SetLength. The declaration index covers the active file and simple record fields.

| Action | macOS shortcut |
| --- | --- |
| Run / Debug | ⌃R / ⌃D |
| Toggle breakpoint | ⌘B |
| Resume / Stop | ⌃⇧R / ⌃⇧X |
| Step over / into / out | ⌃⇧O / ⌃⇧I / ⌃⇧U |
| Evaluate expression | ⌃E |
| Complete code | ⌘. |
| Quick documentation | ⌃J |
| Go to file / line | ⇧⌘O / ⌘L |
| Find / Save / Close tab | ⌘F / ⌘S / ⌘W |
| Undo / Redo | ⌘Y or ⌘Z / ⇧⌘Z |
| Toggle project tree | ⌘1 |

Double-click a compiler diagnostic in **Problems** to jump to the reported file, line and column.
