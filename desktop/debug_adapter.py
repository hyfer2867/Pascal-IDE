"""Small LLDB DAP client. Publish only structured debugger data to the window."""
import base64
import json
import os
from pathlib import Path
import pty
import shutil
import subprocess
import threading

from engine import build_command
from tempfile import TemporaryDirectory


class DebugAdapter:
    def __init__(self, source, args, cwd, points, events):
        self.source, self.args, self.cwd = source, args, cwd
        self.points, self.events = points, events
        self.lock = threading.RLock()
        self.pending = {}
        self.sequence = self.generation = 0
        self.thread = self.frame = 0
        self.process = self.terminal = None
        self.stopped = False
        self.exit_code = 1

    def emit(self, kind, *fields):
        payload = ' '.join(base64.b64encode(str(i).encode()).decode() for i in fields)
        self.events.put((kind, payload))

    def request(self, command, args=None, callback=None):
        with self.lock:
            if not self.process or self.process.poll() is not None:
                return
            self.sequence += 1
            if callback:
                self.pending[self.sequence] = callback
            body = json.dumps(dict(seq=self.sequence, type='request', command=command,
                                   arguments=args or {})).encode()
            self.process.stdin.write(f'Content-Length: {len(body)}\r\n\r\n'.encode() + body)
            self.process.stdin.flush()

    def stop(self):
        with self.lock:
            self.stopped = True
            if self.process:
                self.request('disconnect', {'terminateDebuggee': True})

    def send(self, value):
        with self.lock:
            if self.terminal is not None:
                os.write(self.terminal, (value + '\n').encode())

    def action(self, cmd, arg=''):
        if cmd == 'pause':
            def interrupt(response):
                threads = response.get('body', {}).get('threads', [])
                if threads:
                    self.request('pause', {'threadId': threads[0]['id']})
            self.request('threads', callback=interrupt)
        elif cmd in ('continue', 'next', 'stepIn', 'stepOut'):
            self.request(cmd, {'threadId': self.thread or 1})
        elif cmd == 'frame':
            self.inspect(int(arg))
        elif cmd == 'watch' and self.frame:
            gen, frame = self.generation, self.frame
            def result(msg):
                if gen == self.generation and frame == self.frame:
                    self.emit('watch', arg, msg.get('body', {}).get('result', msg.get('message', 'Unavailable')))
            self.request('evaluate', {'frameId': frame, 'context': 'watch', 'expression': arg}, result)
        elif cmd == 'children' and self.frame:
            self.variables(int(arg), self.generation, self.frame, str(arg))

    def variables(self, ref, generation, frame, parent):
        def receive(msg):
            if generation == self.generation and frame == self.frame:
                for v in msg.get('body', {}).get('variables', []):
                    self.emit('variable', parent, v['name'], v.get('type', ''), v.get('value', ''),
                              v.get('variablesReference', 0))
        self.request('variables', {'variablesReference': ref, 'count': 150}, receive)

    def inspect(self, frame):
        self.frame = frame
        self.generation += 1
        gen = self.generation
        self.emit('scope', frame)
        def scopes(msg):
            if self.generation != gen:
                return
            for scope in msg.get('body', {}).get('scopes', []):
                if scope.get('presentationHint') != 'registers' and scope['name'].lower() != 'registers':
                    self.variables(scope['variablesReference'], gen, frame, 'root')
        self.request('scopes', {'frameId': frame}, scopes)

    def message(self, msg):
        body = msg.get('body') or {}
        if msg['type'] == 'response':
            cb = self.pending.pop(msg['request_seq'], None)
            if cb:
                cb(msg)
            if not msg.get('success') and msg.get('command') in ('launch', 'initialize', 'configurationDone'):
                raise RuntimeError(msg.get('message', 'Debugger launch failed'))
            return
        event = msg.get('event')
        if event == 'initialized':
            for file, lines in self.points.items():
                self.request('setBreakpoints', {'source': {'path': file}, 'breakpoints': [{'line': n} for n in lines]})
            if not any(self.points.values()):
                self.request('setFunctionBreakpoints', {'breakpoints': [{'name': 'PASCALMAIN'}]})
            self.request('configurationDone')
        elif event == 'stopped':
            self.thread = body.get('threadId', 1)
            def stack(response):
                frames = response.get('body', {}).get('stackFrames', [])
                self.emit('paused', body.get('reason', 'Stopped'))
                for f in frames:
                    self.emit('frame', f['id'], f['name'], (f.get('source') or {}).get('path', ''), f.get('line', 0))
                if frames:
                    self.inspect(frames[0]['id'])
            self.request('stackTrace', {'threadId': self.thread,'levels': 80}, stack)
        elif event == 'continued':
            self.frame = 0
            self.generation += 1
            self.emit('running')
        elif event == 'output':
            output = body.get('output', '')
            if output.startswith('warning:') and output and not output.endswith('\n'):
                output += '\n'
            self.events.put(('output', output))
        elif event == 'exited':
            self.exit_code = body.get('exitCode', 0)
        elif event == 'terminated':
            self.request('disconnect')

    def run(self):
        try:
            with TemporaryDirectory(prefix='pascal-debug-') as tmp:
                args, exe = build_command(self.source, Path(tmp))
                build = subprocess.run(args, cwd=self.source.parent, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
                self.events.put(('output', build.stdout.decode(errors='replace')))
                self.exit_code = build.returncode
                if build.returncode or self.stopped:
                    return
                adapter = shutil.which('lldb-dap') or subprocess.check_output(['xcrun','-f','lldb-dap'],text=True).strip()
                master, slave = pty.openpty()
                try:
                    self.terminal = master
                    with self.lock:
                        if self.stopped:
                            return
                        self.process = subprocess.Popen([adapter], stdin=subprocess.PIPE, stdout=subprocess.PIPE)
                    def output():
                        try:
                            while chunk := os.read(master, 8192):
                                self.events.put(('output',chunk.decode(errors='replace').replace('\r','')))
                        except OSError:
                            pass
                    threading.Thread(target=output,daemon=True).start()
                    self.request('initialize', {'adapterID':'lldb','linesStartAt1':True,'columnsStartAt1':True,
                                               'pathFormat':'path','supportsVariableType':True})
                    tty = os.ttyname(slave)
                    self.request('launch', {'program':str(exe),'cwd':str(self.cwd),'args':self.args,
                                             'launchCommands': [
                                                f'process launch --stop-at-entry --stdin "{tty}" '
                                                f'--stdout "{tty}" --stderr "{tty}"'
                                            ]})
                    self.events.put(('state','Debugging'))
                    stream = self.process.stdout
                    while line := stream.readline():
                        if line.lower().startswith(b'content-length:'):
                            size = int(line.split(b':')[1])
                            while stream.readline() not in (b'\r\n', b'\n', b''):
                                pass
                            self.message(json.loads(stream.read(size)))
                finally:
                    self.terminal = None
                    os.close(slave)
                    os.close(master)
                    if self.process:
                        self.process.stdin.close()
                        try:
                            self.process.wait(timeout=2)
                        except subprocess.TimeoutExpired:
                            self.process.kill()
                            self.process.wait()
        except (OSError,ValueError,RuntimeError,subprocess.SubprocessError) as error:
            self.exit_code = 1
            self.events.put(('output',f'Debugger error: {error}\n'))
        finally:
            self.events.put(('output',f'\nProcess exited with code {self.exit_code}\n'))
            self.events.put(('done',None))
