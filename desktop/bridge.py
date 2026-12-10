"""Line-framed transport between the Swing window and the PTY worker."""
import base64
from pathlib import Path
import queue
import sys
import threading

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from engine import Session

events = queue.Queue()
session = Session(Path(sys.argv[1]), sys.argv[2] == "debug",
                  [int(n) for n in sys.argv[3:]], events)


def read_input():
    for line in sys.stdin:
        if line.strip() == "stop":
            session.stop()
        elif line.startswith("input "):
            session.send(base64.b64decode(line[6:]).decode())
    session.stop()


threading.Thread(target=read_input, daemon=True).start()
threading.Thread(target=session.run).start()
while True:
    kind, value = events.get()
    print(kind, base64.b64encode((value or "").encode()).decode(), flush=True)
    if kind == "done":
        break
