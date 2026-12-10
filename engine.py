"""Build commands and a cancellable, interactive local terminal session."""
import codecs
import errno
import os
from pathlib import Path
import pty
import signal
import subprocess
import tempfile
import threading


def build_command(source, directory):
    executable = directory / "program"
    return ["fpc", "-Mobjfpc", "-B", "-gw", "-gl", "-O-", f"-FU{directory}",
            f"-o{executable}", str(source)], executable


def debug_command(source, executable, lines):
    def quote(path):
        return '"' + str(path).replace('\\', '\\\\').replace('"', '\\"') + '"'

    args = ["lldb", "--no-lldbinit", "--no-use-colors"]
    for line in lines:
        args.extend(["-o", f"breakpoint set --file {quote(source.name)} --line {line}"])
    if not lines:
        args.extend(["-o", "breakpoint set --name PASCALMAIN"])
    args.extend(["-o", "run", "--", str(executable)])
    return args


class Session:
    def __init__(self, source, debug, lines, events):
        self.source, self.debug, self.lines = source, debug, lines
        self.events = events
        self.lock = threading.Lock()
        self.process = self.fd = None
        self.stopped = False

    def send(self, value):
        with self.lock:
            if self.fd is not None:
                os.write(self.fd, (value + "\n").encode())

    def stop(self):
        with self.lock:
            self.stopped = True
            if self.process and self.process.poll() is None:
                try:
                    os.killpg(self.process.pid, signal.SIGKILL)
                except ProcessLookupError:
                    pass

    def command(self, args, cwd=None):
        master, slave = pty.openpty()
        try:
            with self.lock:
                if self.stopped:
                    return -1
                proc = subprocess.Popen(args, cwd=cwd or self.source.parent, stdin=slave, stdout=slave,
                                        stderr=slave, start_new_session=True,
                                        env={**os.environ, "TERM": "dumb"})
                self.fd, self.process = master, proc
            os.close(slave)
            slave = None
            decoder = codecs.getincrementaldecoder("utf-8")("replace")
            while True:
                try:
                    data = os.read(master, 8192)
                except OSError as error:
                    if error.errno == errno.EIO:
                        break
                    raise
                if not data:
                    break
                self.events.put(("output", decoder.decode(data).replace("\r", "")))
            return proc.wait()
        finally:
            with self.lock:
                self.fd = self.process = None
            if slave is not None:
                os.close(slave)
            os.close(master)

    def run(self):
        try:
            with tempfile.TemporaryDirectory(prefix="pascal-ide-") as directory:
                args, exe = build_command(self.source, Path(directory))
                code = self.command(args)
                if code == 0:
                    self.events.put(("state", "Отладка" if self.debug else "Выполнение"))
                    code = self.command(debug_command(self.source, exe, self.lines)
                                        if self.debug else [str(exe), *getattr(self, "args", [])], getattr(self, "cwd", None))
                self.events.put(("output", f"\nКод завершения: {code}\n"))
        except OSError as error:
            self.events.put(("output", f"\nОшибка: {error}\n"))
        finally:
            self.events.put(("done", None))
