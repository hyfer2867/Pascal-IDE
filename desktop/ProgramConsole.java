import javax.swing.*;
import javax.swing.text.*;
import java.util.function.Consumer;

/** Immutable transcript followed by the current, editable input line. */
final class ProgramConsole extends JTextArea {
    int boundary;
    boolean internal;
    ProgramConsole(Consumer<String> send){
        ((AbstractDocument)getDocument()).setDocumentFilter(new DocumentFilter(){
            public void insertString(FilterBypass b,int at,String s,AttributeSet a)throws BadLocationException{
                replace(b,at,0,s,a);
            }
            public void replace(FilterBypass b,int at,int len,String s,AttributeSet a)throws BadLocationException{
                if(internal){b.replace(at,len,s,a);return;}
                if(!isEditable())return;
                if(at<boundary){if(len>0)return;at=getDocument().getLength();}
                b.replace(at,len,s,a);
            }
            public void remove(FilterBypass b,int at,int len)throws BadLocationException{
                if(internal||isEditable()&&at>=boundary)b.remove(at,len);
            }
        });
        PascalStudio.bind(this,"ENTER",()->{if(!isEditable())return;
            try{String draft=getText(boundary,getDocument().getLength()-boundary);
                internal=true;replaceRange("",boundary,getDocument().getLength());
                for(String line:draft.split("\\R",-1))send.accept(line);
            }catch(BadLocationException e){throw new AssertionError(e);}finally{internal=false;}
        });
        PascalStudio.bind(this,"meta C",this::copy);PascalStudio.bind(this,"meta A",this::selectAll);
        PascalStudio.bind(this,"meta V",this::paste);
    }
    void reset(String text){internal=true;try{setText(text);boundary=getDocument().getLength();}finally{internal=false;}}
    void output(String s){
        boolean follow=getCaretPosition()==getDocument().getLength()&&getSelectionStart()==getSelectionEnd();
        internal=true;try{insert(s,boundary);boundary+=s.length();if(follow)setCaretPosition(getDocument().getLength());}
        finally{internal=false;}
    }
}
