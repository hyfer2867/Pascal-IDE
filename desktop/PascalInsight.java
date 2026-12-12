import java.util.*;
import java.util.regex.*;

final class PascalInsight {
    record Symbol(String name,String signature,String description,String type,int offset,String owner,String kind){}
    static final Map<String,Symbol> library=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    static void builtin(String name,String signature,String description){library.put(name,new Symbol(name,signature,description,"",-1,"","Free Pascal"));}
    static {
        builtin("WriteLn","WriteLn([File,] Values…)","Writes the values followed by a line break. Without a file argument, output goes to the console.");
        builtin("Write","Write([File,] Values…)","Writes values without appending a line break.");
        builtin("ReadLn","ReadLn([File,] Variables…)","Reads values and advances to the next line.");
        builtin("Read","Read([File,] Variables…)","Reads values from the input into variables.");
        builtin("Length","Length(Value): SizeInt","Returns the length of a string or the number of elements in an array.");
        builtin("SetLength","SetLength(var Value; NewLength)","Resizes a dynamic array or a string.");
        builtin("Inc","Inc(var Value [, Amount])","Increases an ordinal value by one or by the supplied amount.");
        builtin("Dec","Dec(var Value [, Amount])","Decreases an ordinal value by one or by the supplied amount.");
        builtin("High","High(Value)","Returns the upper bound of a type or array.");
        builtin("Low","Low(Value)","Returns the lower bound of a type or array.");
        builtin("Abs","Abs(Value)","Returns the absolute value.");
        builtin("Sqr","Sqr(Value)","Multiplies the value by itself.");
        builtin("ParamStr","ParamStr(Index: LongInt): String","Reads a command-line argument. Index zero identifies the executable.");
        builtin("Halt","Halt([ExitCode: LongInt])","Terminates the program with the given exit code (default 0). Pending finally blocks are skipped.");
        builtin("Exit","Exit[(Value)]","Leaves the current routine. In ObjFPC mode a function may supply its return value here.");
        for(String row : """
            absolute|Shares storage with the specified variable or address.
            and|Combines two conditions or performs bitwise AND.
            array|Declares an indexed collection of elements of one type.
            asm|Starts an inline assembly block.
            begin|Groups statements into a block closed by end.
            case|case selector of … end|Runs the branch whose label or range matches the selector.
            const|Declares constants or marks a parameter as read-only.
            constructor|Declares an object initialization routine.
            destructor|Declares an object cleanup routine.
            div|Computes the integer quotient.
            do|Introduces the statement controlled by a loop or with.
            downto|Counts down to an inclusive final bound.
            else|Introduces the alternative branch of if or the fallback branch of case.
            end|Closes a block or structured declaration.
            file|Declares a file type, optionally with a specified element type.
            for|for i := first to last do statement|Repeats a statement over a range. Use downto to count backwards or in to enumerate items.
            function|Declares a routine that returns a value.
            goto|Transfers control to a declared label.
            if|if condition then statement [else statement]|Executes the then branch when the Boolean condition is true.
            implementation|Starts the implementation section of a unit.
            in|Tests set membership or introduces the collection in a for loop.
            inherited|Accesses an implementation supplied by an ancestor.
            inline|Requests inline expansion of a routine where possible.
            interface|Introduces a unit’s public declarations or declares an interface type.
            label|Declares a target for goto.
            mod|Computes the remainder of integer division.
            nil|Represents an empty pointer or object reference.
            not|Negates a Boolean or complements the bits of an integer.
            object|Declares an object type with fields and methods.
            of|Introduces element types, case branches or other dependent parts of a declaration.
            operator|Declares an overloaded operator.
            or|Computes logical or bitwise inclusive OR.
            packed|Requests compact storage for a structured type.
            procedure|Declares a routine without a return value.
            program|Names the main program.
            record|Groups named fields into a value type.
            reintroduce|Marks intentional hiding of an inherited method.
            repeat|Starts a loop whose condition is checked after the body.
            self|Refers to the current instance or class in a method.
            set|Declares a collection of distinct ordinal values.
            shl|Shifts bits to the left.
            shr|Shifts bits to the right.
            string|Declares a string. Its default representation depends on compiler settings.
            then|Introduces the true branch of an if statement.
            to|Counts up to an inclusive final bound.
            type|Starts a type declaration section.
            unit|Defines a separately compilable module.
            until|Ends a repeat loop when its condition becomes true.
            uses|Lists units made available to this module.
            var|Declares variables or passes a parameter by reference.
            while|Tests a condition before each loop iteration.
            with|Makes members of the specified value accessible in the following statement.
            xor|Computes logical or bitwise exclusive OR.
            as|Performs a checked type cast.
            class|Declares a class or marks a member as belonging to the class.
            dispinterface|Declares a dispatch interface for automation.
            except|Starts the exception handlers in a try block.
            exports|Lists symbols exported by a library.
            finalization|Introduces unit cleanup code.
            finally|Introduces cleanup code executed when leaving a try block during normal flow or exception handling.
            initialization|Introduces unit startup code.
            is|Tests whether an object is compatible with a specified type.
            library|Starts a shared library module.
            on|Selects an exception handler by exception type.
            out|Marks a by-reference parameter intended to receive an output value.
            property|Declares a member accessed through a field or accessor routines.
            raise|Raises an exception or re-raises the current one inside a handler.
            resourcestring|Declares localizable string resources.
            threadvar|Declares variables with separate storage for each thread.
            try|Starts a protected block followed by except or finally.
            """.lines().toList()){
            String[] parts=row.split("\\|");
            String word=parts[0];
            library.put(word,new Symbol(word,parts.length==3?parts[1]:word,parts[parts.length-1],"",-1,"","Keyword"));
        }
    }
    static final Set<String> BUILTIN_TYPES=Set.of(("boolean bytebool wordbool longbool qwordbool char ansichar widechar unicodechar "+
        "shortint smallint integer longint int64 byte word cardinal longword dword qword nativeint nativeuint sizeint sizeuint ptrint ptruint "+
        "single double extended real comp currency string shortstring ansistring widestring unicodestring rawbytestring "+
        "pointer pchar pansichar pwidechar text textfile variant olevariant tguid tobject").split(" "));
    private static final Pattern SECTION=Pattern.compile("(?i)\\b(type|var|threadvar|const|resourcestring|begin|implementation|interface|procedure|function|constructor|destructor)\\b|([a-z_]\\w*)\\s*=(?!=)");
    static final Pattern ROUTINE=Pattern.compile("(?im)\\b(function|procedure|constructor|destructor)\\s+([\\w.]+)\\s*(?:\\(([^)]*)\\))?\\s*(?::\\s*([\\w.]+))?\\s*;");
    static final Pattern DECL=Pattern.compile("(?i)\\b(\\w+(?:\\h*,\\h*\\w+)*)\\h*:(?!=)\\h*([\\w.]+)");
    static final Pattern RECORD=Pattern.compile("(?is)\\b(\\w+)\\s*=\\s*(?:packed\\s+)?(record|class)\\b(.*?)\\bend\\b");
    static final Pattern FIELD=Pattern.compile("(?is)(?:^|;)\\s*([a-z_]\\w*(?:\\s*,\\s*[a-z_]\\w*)*)\\s*:\\s*([^;]+)");
    final Map<String,List<String>> recordFields=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    final Map<Integer,Symbol> recordKeywords=new HashMap<>();
    final List<Symbol> symbols=new ArrayList<>();
    void index(String clean,String source){
        symbols.clear();
        recordFields.clear();
        recordKeywords.clear();
        Map<Integer,String> comments=new HashMap<>();
        Matcher token=SourceEditor.TOKENS.matcher(source);
        while(token.find()){
            String comment=token.group(1);
            if(comment==null||comment.startsWith("{$")||comment.startsWith("(*$"))continue;
            int lineStart=source.lastIndexOf('\n',token.start()-1)+1;
            if(!source.substring(lineStart,token.start()).isBlank())continue;
            int next=token.end();
            while(next<source.length()&&Character.isWhitespace(source.charAt(next)))next++;
            String body=comment.replaceFirst("^(?:\\(\\*|//|\\{)","").replaceFirst("(?:\\*\\)|\\})$","").strip();
            String previous=comments.remove(token.start());
            comments.put(next,previous==null?body:previous+" "+body);
        }
        NavigableMap<Integer,Integer> headers=new TreeMap<>();
        Matcher routines=ROUTINE.matcher(clean);
        while(routines.find()){
            headers.put(routines.start(2),routines.end());
            symbols.add(new Symbol(routines.group(2),routines.group().strip().replaceAll("\\s+"," "),
                comments.getOrDefault(routines.start(),""),routines.group(4),routines.start(),"",routines.group(1)));
        }
        Matcher decl=DECL.matcher(clean);
        while(decl.find()){
            var header=headers.floorEntry(decl.start());
            if(header!=null&&header.getKey()==decl.start())continue;
            String kind=header!=null&&decl.start()<header.getValue()?"Parameter":"Variable";
            for(String name:decl.group(1).split("\\s*,\\s*")){
                symbols.add(new Symbol(name,name+": "+decl.group(2),comments.getOrDefault(decl.start(),""),
                    decl.group(2),decl.start(),"",kind));
            }
        }
        boolean typeSection=false;
        Matcher sections=SECTION.matcher(clean);
        while(sections.find()){
            if(sections.group(1)!=null){
                typeSection=sections.group(1).equalsIgnoreCase("type");
            }else if(typeSection){
                String name=sections.group(2);
                symbols.add(new Symbol(name,"type "+name,comments.getOrDefault(sections.start(),""),
                    name,sections.start(),"","Type"));
            }
        }
        Matcher records=RECORD.matcher(clean);while(records.find()){
            String type=records.group(1);
            Symbol definition=new Symbol(type,type+" = "+records.group(2),comments.getOrDefault(records.start(),""),type,records.start(),"","Type");
            symbols.add(definition);
            if(records.group(2).equalsIgnoreCase("record")){
                recordKeywords.put(records.start(2),definition);
                List<String> fields=new ArrayList<>();
                Matcher field=FIELD.matcher(records.group(3));
                while(field.find()){
                    String fieldType=field.group(2).strip().replaceAll("\\s+"," ");
                    for(String n:field.group(1).split("\\s*,\\s*")){
                        fields.add(n+": "+fieldType);
                        symbols.add(new Symbol(n,n+": "+fieldType,"Field of "+type,fieldType,records.start(3)+field.start(1),type,"Field"));
                    }
                }
                recordFields.put(type,fields);
            }else{
                Matcher field=DECL.matcher(records.group(3));while(field.find())for(String n:field.group(1).split("\\s*,\\s*"))
                    symbols.add(new Symbol(n,n+": "+field.group(2),"Field of "+type,field.group(2),records.start(3)+field.start(),type,"Field"));
            }
        }
    }
    Symbol lookup(String name,int at,String owner){
        Symbol best=null;for(Symbol s:symbols)if(s.name.equalsIgnoreCase(name)&&s.owner.equalsIgnoreCase(owner)&&s.offset<=at&&(best==null||s.offset>=best.offset))best=s;
        return best!=null?best:owner.isEmpty()?library.get(name):null;
    }
    static String escape(String text){return text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
}
