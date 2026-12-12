import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.regex.Pattern;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

final class LiveProblems {
    private final PascalStudio studio;
    private final Timer delay = new Timer(650, event -> check());
    private boolean checking;

    LiveProblems(PascalStudio studio) {
        this.studio = studio;
        delay.setRepeats(false);
    }

    void watch(SourceEditor editor) {
        editor.doc.addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent event) { changed(); }
            public void removeUpdate(DocumentEvent event) { changed(); }
            public void changedUpdate(DocumentEvent event) {}
            private void changed() {
                if (studio.editor() == editor) schedule();
            }
        });
    }

    void schedule() { delay.restart(); }

    private void check() {
        if (studio.session != null) return;
        if (checking) {
            schedule();
            return;
        }
        SourceEditor editor = studio.editor();
        if (editor == null || !PascalStudio.pascal(editor.path) ||
                editor.name().toLowerCase(java.util.Locale.ROOT).endsWith(".inc")) {
            studio.showProblems(List.of());
            return;
        }
        Path path = editor.path;
        String source = editor.source();
        var style=indentProblems(path,source,SourceEditor.indentWidth);
        checking = true;
        new SwingWorker<List<PascalStudio.Problem>, Void>() {
            protected List<PascalStudio.Problem> doInBackground() throws Exception {
                return compile(path, source);
            }

            protected void done() {
                checking = false;
                if (studio.session != null || studio.editor() != editor ||
                        !path.equals(editor.path) || !source.equals(editor.source())) return;
                try {
                    var combined=new ArrayList<>(get());
                    combined.addAll(style);
                    studio.showProblems(combined);
                } catch (java.util.concurrent.ExecutionException exception) {
                    studio.showProblems(style);
                    studio.tools.setTitleAt(1, "Problems · Check unavailable");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    static List<PascalStudio.Problem> indentProblems(Path path,String source,int width){
        var issues=new ArrayList<PascalStudio.Problem>();
        StringBuilder clean=new StringBuilder(source);
        var tokens=SourceEditor.TOKENS.matcher(source);
        while(tokens.find())if(tokens.group(1)!=null||tokens.group(2)!=null)
            for(int j=tokens.start();j<tokens.end();j++)if(clean.charAt(j)!='\n')clean.setCharAt(j,' ');
        String[] lines=clean.toString().split("\n",-1);
        String[] original=source.split("\n",-1);
        int expected=-1;
        for(int i=0;i<lines.length;i++){
            if(lines[i].isBlank())continue;
            String line=original[i];
            int indent=line.length()-line.stripLeading().length();
            String message=null;
            if(line.substring(0,indent).contains("\t"))message="Use spaces for indentation";
            else if(expected>=0&&indent!=expected&&!lines[i].stripLeading().matches("(?i)(end|until)\\b.*"))
                message="Expected "+expected+" spaces for the block body, found "+indent;
            if(message!=null)issues.add(new PascalStudio.Problem(path,i+1,1,"Note: Indentation — "+message));
            expected=lines[i].strip().matches("(?i)(begin|repeat|try|.*\\bcase\\b.*\\bof|.*=\\s*(packed\\s+)?record)")?indent+width:-1;
        }
        return issues;
    }

    private static final Pattern SYNTAX = Pattern.compile(
        "//[^\r\n]*|\\{[^}]*+}?|\\(\\*.*?(?:\\*\\)|\\z)|'(?:''|[^'\r\n])*+'?|\\(\\.|\\.\\)|[()\\[\\]]|[^\\x00-\\x7F\\s]+|[!?~`\\\\|}]",
        Pattern.DOTALL);

    static List<PascalStudio.Problem> syntaxProblems(Path path,String source) {
        record Opening(String closer,int offset) {}
        var openings=new ArrayDeque<Opening>();
        var diagnostics=new ArrayList<PascalStudio.Problem>();
        var tokens=SYNTAX.matcher(source);
        while(tokens.find()){
            String token=tokens.group();
            String closer=switch(token){case "("->")";case "["->"]";case "(."->".)";default->null;};
            if(closer!=null){openings.push(new Opening(closer,tokens.start()));continue;}
            if(token.startsWith("//"))continue;
            String message=null;
            if(token.equals(")")||token.equals("]")||token.equals(".)")){
                if(!openings.isEmpty()&&openings.peek().closer().equals(token))openings.pop();
                else message="Unexpected closing bracket "+token;
            }else if(token.startsWith("{")||token.startsWith("(*")){
                if(!token.endsWith(token.startsWith("{")?"}":"*)"))message="Unterminated comment";
            }else if(token.startsWith("'")){
                if(token.chars().filter(character -> character == 39).count()%2!=0)message="Unterminated string";
            }else message="Invalid character in Pascal code";
            if(message!=null)diagnostics.add(at(path,source,tokens.start(),message));
        }
        for(Opening opening:openings)
            diagnostics.add(at(path,source,opening.offset(),"Missing closing bracket "+opening.closer()));
        return diagnostics;
    }

    private static PascalStudio.Problem at(Path path,String source,int offset,String message){
        int line=1,column=1;
        for(int i=0;i<offset;i++){
            if(source.charAt(i)=='\n'){line++;column=1;}else column++;
        }
        return new PascalStudio.Problem(path,line,column,"Error: "+message);
    }

    static List<PascalStudio.Problem> compile(Path path, String source)
            throws IOException, InterruptedException {
        Path directory = Files.createTempDirectory("pascal-check-");
        try {
            Path snapshot = Files.writeString(directory.resolve(path.getFileName()), source);
            Path log = directory.resolve("compiler.log");
            Process compiler = new ProcessBuilder("fpc", "-Mobjfpc", "-Cn",
                    "-Fu" + path.getParent(), "-Fi" + path.getParent(), "-FU" + directory,
                    "-FE" + directory, snapshot.toString())
                .directory(path.getParent().toFile()).redirectErrorStream(true)
                .redirectOutput(log.toFile()).start();
            try {
                if (!compiler.waitFor(10, TimeUnit.SECONDS)) throw new IOException("Compiler check timed out");
            } finally {
                if (compiler.isAlive()) compiler.destroyForcibly().waitFor();
            }
            List<PascalStudio.Problem> problems = new ArrayList<>();
            for (String line : new String(Files.readAllBytes(log), StandardCharsets.UTF_8).split("\\R")) {
                var match = PascalStudio.DIAGNOSTIC.matcher(line);
                if (!match.find()) continue;
                Path reported = path.getParent().resolve(match.group(1)).normalize();
                if (reported.equals(snapshot) || match.group(1).equals(path.getFileName().toString()))
                    reported = path;
                problems.add(new PascalStudio.Problem(reported, Integer.parseInt(match.group(2)),
                    Integer.parseInt(match.group(3)), match.group(4) + ": " + match.group(5)));
            }
            if (compiler.exitValue() != 0) {
                for (var issue : syntaxProblems(path, source)) {
                    if (problems.stream().noneMatch(problem -> problem.file().equals(issue.file()) &&
                            problem.line() == issue.line() && problem.column() == issue.column()))
                        problems.add(issue);
                }
            }
            return problems;
        } finally {
            try (var files = Files.walk(directory)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
    }
}
