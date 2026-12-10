"""Line-framed transport between the Swing window and the PTY worker."""
import base64
from pathlib import Path
import queue
import re
import os
import shlex
import sys
import threading

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from engine import Session

events = queue.Queue()
source = Path(sys.argv[1])
argument_text = os.environ.get("PASCAL_ARGS", "")
defaults = source.with_name(source.name + ".args")
if not argument_text.strip() and defaults.is_file():
    argument_text = defaults.read_text(encoding="utf-8-sig")
if not argument_text.strip():
    with source.open(encoding="utf-8-sig") as file:
        header = file.read(4096)
    directive = re.search(r"(?m)^[ \t]*//[ \t]*pascal-studio: args[ \t]+([^\r\n]+)", header)
    if directive:
        argument_text = directive.group(1)
args = shlex.split(argument_text)
cwd = Path(os.environ.get("PASCAL_WORKDIR", source.parent))
points = {}
for item in sys.argv[3:]:
    path, line = item.rsplit(":", 1)
    points.setdefault(path, []).append(int(line))
if sys.argv[2] == "debug":
    from debug_adapter import DebugAdapter
    session = DebugAdapter(source, args, cwd, points, events)
else:
    session = Session(source, False, [], events)
    session.args, session.cwd = args, cwd


def read_input():
    for line in sys.stdin:
        if line.strip() == "stop":
            session.stop()
        elif line.startswith("debug "):
            cmd, _, arg = line[6:].strip().partition(" ")
            session.action(cmd, base64.b64decode(arg).decode())
        elif line.startswith("input "):
            session.send(base64.b64decode(line[6:]).decode())
    session.stop()


threading.Thread(target=read_input, daemon=True).start()
threading.Thread(target=session.run).start()
while True:
    kind, value = events.get()
    if kind == "state" and value == "Выполнение":
        value = "Running"
    elif kind == "output" and value.startswith("\nКод завершения: "):
        value = value.replace("Код завершения:", "Process exited with code", 1)
    elif kind == "output" and value.startswith("\nОшибка: "):
        value = value.replace("Ошибка:", "Error:", 1)
    print(kind, base64.b64encode((value or "").encode()).decode(), flush=True)
    if kind == "done":
        break
