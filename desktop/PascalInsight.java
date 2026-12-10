import java.util.*;
import java.util.regex.*;

final class PascalInsight {
    record Symbol(String name,String signature,String description,String type,int offset,String owner){}
    static final Map<String,Symbol> library=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    static void builtin(String name,String signature,String description){library.put(name,new Symbol(name,signature,description,"",-1,""));}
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
        builtin("raise","raise [ExceptionObject]","Raises an exception. Inside an exception handler, raise alone re-raises the current exception.");
    }
    static final Pattern ROUTINE=Pattern.compile("(?im)\\b(function|procedure|constructor|destructor)\\s+([\\w.]+)\\s*(?:\\(([^)]*)\\))?\\s*(?::\\s*([\\w.]+))?\\s*;");
    static final Pattern DECL=Pattern.compile("(?i)\\b(\\w+(?:\\h*,\\h*\\w+)*)\\h*:(?!=)\\h*([\\w.]+)");
    static final Pattern RECORD=Pattern.compile("(?is)\\b(\\w+)\\s*=\\s*(record|class)\\b(.*?)\\bend\\b");
    final List<Symbol> symbols=new ArrayList<>();
    void index(String clean){
        symbols.clear();Matcher routines=ROUTINE.matcher(clean);
        while(routines.find())symbols.add(new Symbol(routines.group(2),routines.group().strip().replaceAll("\\s+"," "),"Declared in this file",routines.group(4),routines.start(),""));
        Matcher decl=DECL.matcher(clean);
        while(decl.find())for(String name:decl.group(1).split("\\s*,\\s*"))
            symbols.add(new Symbol(name,name+": "+decl.group(2),"Declared in this file",decl.group(2),decl.start(),""));
        Matcher records=RECORD.matcher(clean);while(records.find()){
            String type=records.group(1);symbols.add(new Symbol(type,type+" = "+records.group(2),"Type declaration",type,records.start(),""));
            Matcher field=DECL.matcher(records.group(3));while(field.find())for(String n:field.group(1).split("\\s*,\\s*"))
                symbols.add(new Symbol(n,n+": "+field.group(2),"Field of "+type,field.group(2),records.start(3)+field.start(),type));}
    }
    Symbol lookup(String name,int at,String owner){
        Symbol best=null;for(Symbol s:symbols)if(s.name.equalsIgnoreCase(name)&&s.owner.equalsIgnoreCase(owner)&&s.offset<=at&&(best==null||s.offset>=best.offset))best=s;
        return best!=null?best:owner.isEmpty()?library.get(name):null;
    }
    static String escape(String text){return text.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
}
