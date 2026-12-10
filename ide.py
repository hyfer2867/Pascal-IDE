"""Pascal IDE for macOS. Run with python3 ide.py."""
from pathlib import Path
import queue
import re
import sys
import threading
import tkinter as tk
from tkinter import filedialog, messagebox, simpledialog, ttk

from engine import Session

BASE = Path(__file__).resolve().parent
BG, PANEL, INK, MUTED, ACCENT = "#111923", "#192530", "#e7edf1", "#98abb7", "#68e1b5"
MONO = ("Menlo", 13)
TOKENS = re.compile(r"(?P<comment>//[^\n]*|\{.*?\}|\(\*.*?\*\))|(?P<string>'(?:''|[^'\n])*')|"
                    r"(?P<keyword>\b(?:program|unit|interface|implementation|uses|const|type|var|"
                    r"function|procedure|begin|end|if|then|else|for|to|downto|do|while|repeat|until|"
                    r"case|of|record|array|class|result|and|or|not|div|mod|exit|try|finally)\b)|"
                    r"(?P<number>\b\d+\b)", re.I | re.S)
DECL = re.compile(r"^\s*(?:function|procedure|program|unit|constructor|destructor)\s+([\w.]+)", re.I | re.M)


class IDE:
    def __init__(self, root, source):
        self.root, self.path, self.folder = root, None, source.parent
        self.events, self.session, self.pending = queue.Queue(), None, None
        self.breakpoints = {}
        root.title("Pascal IDE")
        root.geometry("1110x740")
        root.minsize(800, 520)
        root.configure(bg=BG)
        style = ttk.Style(root)
        style.theme_use("clam")
        style.configure("Treeview", background=PANEL, fieldbackground=PANEL, foreground=INK,
                        rowheight=27, borderwidth=0)
        style.map("Treeview", background=[("selected", "#335448")])
        bar = tk.Frame(root, bg=PANEL, padx=14, pady=10)
        bar.pack(fill="x")
        self.label(bar, "PASCAL  /  IDE", ACCENT).pack(side="left", padx=(0, 24))
        for title, action in [("Проект…", self.project), ("Новый", self.new),
                              ("Сохранить", self.save), ("Найти", self.find)]:
            self.button(bar, title, action).pack(side="left", padx=2)
        for title, action, color in [("■", self.stop, MUTED), ("Отладка  F6", lambda: self.run(True), INK),
                                     ("▶  Пуск  F5", lambda: self.run(False), ACCENT)]:
            self.button(bar, title, action, color).pack(side="right", padx=2)

        horizontal = tk.PanedWindow(root, orient="horizontal", bg=BG, sashwidth=5, bd=0)
        horizontal.pack(fill="both", expand=True)
        side = tk.Frame(horizontal, bg=PANEL)
        horizontal.add(side, minsize=160, width=220)
        self.label(side, "ФАЙЛЫ ПРОЕКТА", MUTED).pack(anchor="w", padx=12, pady=10)
        self.tree = ttk.Treeview(side, show="tree", selectmode="browse", height=10)
        self.tree.pack(fill="both", expand=True)
        self.tree.bind("<<TreeviewOpen>>", self.expand)
        self.tree.bind("<Double-1>", self.open_selected)
        self.tree.bind("<Return>", self.open_selected)
        self.label(side, "СТРУКТУРА ФАЙЛА", MUTED).pack(anchor="w", padx=12, pady=10)
        self.symbols = tk.Listbox(side, bg=PANEL, fg=INK, selectbackground="#335448",
                                  highlightthickness=0, bd=0, exportselection=False)
        self.symbols.pack(fill="both", expand=True, padx=8)
        self.symbols.bind("<<ListboxSelect>>", self.symbol_jump)
        vertical = tk.PanedWindow(horizontal, orient="vertical", bg=BG, sashwidth=5, bd=0)
        horizontal.add(vertical, stretch="always")
        editor = tk.Frame(vertical, bg=BG)
        vertical.add(editor, stretch="always", minsize=190)
        self.filename = self.label(editor, "", INK)
        self.filename.pack(fill="x")
        self.gutter = tk.Canvas(editor, width=55, bg=BG, bd=0, highlightthickness=0)
        self.gutter.pack(side="left", fill="y")
        self.gutter.bind("<Button-1>", self.toggle)
        scroll = ttk.Scrollbar(editor)
        scroll.pack(side="right", fill="y")
        self.code = tk.Text(editor, bg=BG, fg=INK, insertbackground=ACCENT, font=MONO, undo=True,
                            wrap="none", bd=0, highlightthickness=0, tabs=("4c",), padx=6,
                            selectbackground="#34546a")
        self.code.pack(fill="both", expand=True)
        scroll.configure(command=self.code.yview)
        def scrolled(first, last):
            scroll.set(first, last)
            root.after_idle(self.draw)
        self.code.configure(yscrollcommand=scrolled)
        for tag, color in dict(comment="#889aab", string="#9cdeb5", keyword="#c9a9fc", number="#ffbd80").items():
            self.code.tag_configure(tag, foreground=color)
        self.code.bind("<<Modified>>", self.changed)
        self.code.tag_configure("execution", background="#254637")
        self.code.bind("<KeyRelease>", lambda event: self.schedule())
        self.code.bind("<Control-space>", self.complete)
        self.code.bind("<Return>", self.indent)
        self.code.bind("<Tab>", lambda e: self.insert("  "))
        self.code.bind("<Configure>", lambda e: self.draw())
        console = tk.Frame(vertical, bg=PANEL, padx=8, pady=5)
        vertical.add(console, height=225, minsize=125)
        row = tk.Frame(console, bg=PANEL)
        row.pack(fill="x")
        self.state = self.label(row, "Консоль", ACCENT)
        self.state.pack(side="left")
        for title, command in [("Далее", "continue"), ("Шаг", "next"), ("Войти", "step"),
                               ("Переменные", "frame variable"), ("Стек", "bt")]:
            self.button(row, title, lambda c=command: self.send(c)).pack(side="left", padx=2)
        self.input = tk.Entry(console, bg=BG, fg=INK, insertbackground=INK, font=MONO)
        self.input.pack(side="bottom", fill="x", pady=3)
        self.input.bind("<Return>", self.enter)
        self.output = tk.Text(console, bg=PANEL, fg=INK, font=("Menlo", 11), height=5,
                              bd=0, highlightthickness=0, state="disabled", wrap="word")
        self.output.pack(fill="both", expand=True)
        for key, action in [("<Command-s>", self.save), ("<Command-f>", self.find),
                            ("<Command-l>", self.goto), ("<F5>", lambda: self.run(False)),
                            ("<F6>", lambda: self.run(True))]:
            root.bind(key, lambda e, fn=action: fn())
        self.populate("", self.folder)
        self.load(source)
        root.protocol("WM_DELETE_WINDOW", self.close)
        root.after(40, self.poll)

    def label(self, parent, title, color):
        return tk.Label(parent, text=title, bg=PANEL, fg=color, anchor="w", padx=6, pady=4)

    def button(self, parent, title, action, color=INK):
        item = tk.Label(parent, text=title, bg="#293944", fg=color, padx=8, pady=5,
                        cursor="hand2", takefocus=True)
        for event in ("<Button-1>", "<Return>", "<space>"):
            item.bind(event, lambda e: action())
        return item

    def populate(self, node, folder):
        try:
            files = sorted(folder.iterdir(), key=lambda p: (not p.is_dir(), p.name.lower()))
        except OSError:
            return
        for p in files:
            if p.name.startswith(".") or p.is_symlink():
                continue
            if p.is_dir() or p.suffix.lower() in (".pas", ".pp", ".lpr", ".inc"):
                self.tree.insert(node, "end", iid=str(p), text=p.name)
                if p.is_dir():
                    self.tree.insert(str(p), "end", text="…")

    def expand(self, event):
        node = self.tree.focus()
        items = self.tree.get_children(node)
        if items and self.tree.item(items[0], "text") == "…":
            self.tree.delete(items[0])
            self.populate(node, Path(node))

    def open_selected(self, event):
        node = self.tree.focus()
        if node and Path(node).is_file() and self.permit_switch():
            self.load(Path(node))

    def permit_switch(self):
        if not self.code.edit_modified():
            return True
        choice = messagebox.askyesnocancel("Редактор", "Сохранить изменения?")
        return choice is False or (choice is True and self.save())

    def project(self):
        folder = filedialog.askdirectory(initialdir=self.folder)
        if folder and self.permit_switch():
            self.folder = Path(folder)
            self.tree.delete(*self.tree.get_children())
            self.populate("", self.folder)
            self.load(None)

    def new(self):
        if self.permit_switch():
            self.load(None)

    def load(self, path):
        try:
            content = path.read_text(encoding="utf-8-sig") if path else "program Main;\nbegin\n  WriteLn('Hello!');\nend.\n"
        except (OSError, UnicodeError) as error:
            messagebox.showerror("Открытие файла", str(error))
            return
        self.path = path
        self.code.delete("1.0", "end")
        self.code.insert("1.0", content)
        self.code.edit_reset()
        self.code.edit_modified(False)
        self.code.mark_set("insert", "1.0")
        self.code.focus_set()
        self.refresh()

    def save(self):
        target = self.path or filedialog.asksaveasfilename(initialdir=self.folder,
                                                           defaultextension=".pas", initialfile="main.pas")
        if not target:
            return False
        try:
            Path(target).write_text(self.code.get("1.0", "end-1c"), encoding="utf-8")
        except OSError as error:
            messagebox.showerror("Сохранение", str(error))
            return False
        self.path = Path(target)
        if self.path.parent == self.folder and not self.tree.exists(str(self.path)):
            self.tree.insert("", "end", iid=str(self.path), text=self.path.name)
        self.code.edit_modified(False)
        self.refresh()
        return True

    def changed(self, event=None):
        self.schedule()

    def schedule(self):
        if self.pending:
            self.root.after_cancel(self.pending)
        self.pending = self.root.after(90, self.refresh)

    def refresh(self):
        self.pending = None
        self.filename.configure(text="  " + (self.path.name if self.path else "Новый файл") +
                                ("  ●" if self.code.edit_modified() else ""))
        source = self.code.get("1.0", "end-1c")
        for tag in TOKENS.groupindex:
            self.code.tag_remove(tag, "1.0", "end")
        clean = list(source)
        for token in TOKENS.finditer(source):
            self.code.tag_add(token.lastgroup, f"1.0+{token.start()}c", f"1.0+{token.end()}c")
            if token.lastgroup in ("string", "comment"):
                for i in range(token.start(), token.end()):
                    if clean[i] != "\n":
                        clean[i] = " "
        self.symbols.delete(0, "end")
        self.lines = []
        for match in DECL.finditer("".join(clean)):
            self.symbols.insert("end", match[1])
            self.lines.append(source.count("\n", 0, match.start(1)) + 1)
        self.draw()

    def draw(self):
        self.gutter.delete("all")
        line = int(self.code.index("@0,0").split(".")[0])
        while info := self.code.dlineinfo(f"{line}.0"):
            y = info[1] + info[3] / 2
            self.gutter.create_text(48, y, text=str(line), fill=MUTED, anchor="e", font=("Menlo", 11))
            if line in self.breakpoints.get(self.path, set()):
                self.gutter.create_oval(5, y-5, 15, y+5, fill="#fa857b", outline="")
            if self.code.compare(f"{line}.end", ">=", "end-1c"):
                break
            line += 1

    def toggle(self, event):
        if not self.path and not self.save():
            return
        line = int(self.code.index(f"@0,{event.y}").split(".")[0])
        self.breakpoints.setdefault(self.path, set()).symmetric_difference_update({line})
        self.draw()

    def jump(self, line):
        self.code.mark_set("insert", f"{line}.0")
        self.code.see("insert")
        self.code.focus_set()

    def symbol_jump(self, event):
        selection = self.symbols.curselection()
        if selection:
            self.jump(self.lines[selection[0]])

    def goto(self):
        line = simpledialog.askinteger("Навигация", "Номер строки", minvalue=1)
        if line:
            self.jump(line)

    def find(self):
        term = simpledialog.askstring("Поиск по файлу", "Текст")
        if term:
            pos = self.code.search(term, "insert+1c", nocase=True)
            if pos:
                self.code.tag_remove("sel", "1.0", "end")
                self.code.tag_add("sel", pos, f"{pos}+{len(term)}c")
                self.code.mark_set("insert", pos)
                self.code.see(pos)
            else:
                messagebox.showinfo("Поиск", "Совпадений нет")

    def insert(self, text):
        if self.code.tag_ranges("sel"):
            self.code.delete("sel.first", "sel.last")
        self.code.insert("insert", text)
        self.schedule()
        return "break"

    def complete(self, event):
        prefix = re.search(r"\w+$", self.code.get("insert linestart", "insert"))
        if not prefix:
            return "break"
        word = prefix[0]
        words = re.findall(r"\b[A-Za-z_]\w*", self.code.get("1.0", "end"))
        words += "begin end WriteLn ReadLn function procedure program Integer String Boolean".split()
        options = sorted({w for w in words if w.lower().startswith(word.lower()) and w != word})
        if options:
            menu = tk.Menu(self.code, tearoff=False)
            start = self.code.index(f"insert-{len(word)}c")
            def choose(value):
                self.code.delete(start, "insert")
                self.insert(value)
            for option in options[:20]:
                menu.add_command(label=option, command=lambda v=option: choose(v))
            x, y, _, height = self.code.bbox("insert")
            menu.tk_popup(self.code.winfo_rootx() + x, self.code.winfo_rooty() + y + height)
        return "break"

    def indent(self, event):
        before = self.code.get("insert linestart", "insert")
        indent = re.match(r"[ \t]*", before)[0]
        if re.search(r"\b(begin|then|do|repeat|of)\s*$", before, re.I):
            indent += "  "
        return self.insert("\n" + indent)

    def run(self, debug):
        if self.session or not self.save():
            return
        self.output.configure(state="normal")
        self.output.delete("1.0", "end")
        self.output.configure(state="disabled")
        self.debug_tail = ""
        self.state.configure(text="Сборка…")
        self.session = Session(self.path, debug, sorted(self.breakpoints.get(self.path, [])), self.events)
        threading.Thread(target=self.session.run, daemon=True).start()

    def stop(self):
        if self.session:
            self.session.stop()

    def send(self, command):
        if self.session and self.session.debug:
            self.session.send(command)

    def enter(self, event):
        if self.session:
            self.session.send(self.input.get())
            self.input.delete(0, "end")

    def poll(self):
        for _ in range(120):
            try:
                kind, value = self.events.get_nowait()
            except queue.Empty:
                break
            if kind == "output":
                if self.session and self.session.debug:
                    chunk = self.debug_tail + value
                    rows = chunk.split("\n")
                    self.debug_tail = rows.pop()[-2048:]
                    for row in rows:
                        if self.path == self.session.source:
                            frame = re.search(r"frame #0:.* at " + re.escape(self.path.name) + r":(\d+)", row)
                            if frame:
                                line = int(frame[1])
                                self.jump(line)
                                self.code.tag_remove("execution", "1.0", "end")
                                self.code.tag_add("execution", f"{line}.0", f"{line}.end")
                        if re.fullmatch(r"(?:\(lldb\) )?Process \d+ exited with status = .*", row):
                            self.session.send("quit")
                self.output.configure(state="normal")
                self.output.insert("end", value)
                self.output.see("end")
                self.output.configure(state="disabled")
            elif kind == "state":
                self.state.configure(text=value)
            else:
                self.code.tag_remove("execution", "1.0", "end")
                self.session = None
                self.state.configure(text="Завершено")
        self.root.after(40, self.poll)

    def close(self):
        if self.permit_switch():
            self.stop()
            self.root.destroy()


if __name__ == "__main__":
    root = tk.Tk()
    app = IDE(root, Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else BASE / "examples/hello.pas")
    root.mainloop()
