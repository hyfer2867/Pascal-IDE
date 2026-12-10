# Pascal Studio

A local Free Pascal IDE for macOS, built with Swing. Open **Pascal IDE.command** to start. On first launch the script compiles the Java frontend. To open another source file, pass its path as the first argument.

Requires a JDK (17+ with javac), Python 3.9+, Free Pascal, and LLDB's debug adapter (`lldb-dap` on PATH or available through `xcrun`). The launcher uses JAVA_HOME, the runtime bundled with PyCharm, or a system JDK. The earlier Tk interface remains available via `python3 ide.py`.

## Run and debug

The toolbar selector defaults to **Current File**. Use **Run → Edit Run Configurations…** to save a named main program, arguments and working directory. Paths are relative to the project folder. Arguments accept shell-style quotes. Choose **Current File** before creating another profile. Profiles are stored in the project's `.pascal-studio/run.properties`. Modified open files are saved before building.

Click the gutter to set a breakpoint. Start debugging to see the call stack, variables and watches. Select a frame to inspect its variables and source location. Expand a structured value to inspect the children supplied by LLDB. Enter a watch under **Watches**, then press Return. Backspace removes the selected watch. Hover over a variable in the selected source frame for its paused value. **Pause** suspends a running debug session. The **Console** tab holds program output and input, including during debugging.

Variable and expression support depends on the DWARF information emitted by FPC and the Pascal types understood by the installed LLDB. Watches refresh when execution stops or the selected frame changes. Breakpoints apply when starting a session.

## Editing

The editor suggests completions as you type. Use the arrow keys to select a suggestion and Return to insert it. Hover over a supported built-in, statement, or local declaration for quick documentation. The offline catalog includes routines such as WriteLn, ReadLn, Length and SetLength. The declaration index covers the active file and simple record fields.

| Action | macOS shortcut |
| --- | --- |
| Run / Debug | ⌃R / ⌃D |
| Toggle breakpoint | ⌘F8 |
| Resume / Stop | F9 / ⌘F2 |
| Step over / into / out | F8 / F7 / ⇧F8 |
| Evaluate expression | ⌥F8 |
| Complete code | ⌃Space |
| Quick documentation | F1 or ⌃J |
| Go to file / line | ⇧⌘O / ⌘L |
| Find / Save / Close tab | ⌘F / ⌘S / ⌘W |
| Toggle project tree | ⌘1 |

Double-click a compiler diagnostic in **Problems** to jump to the reported file, line and column.
