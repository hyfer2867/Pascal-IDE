import java.nio.file.*;
import java.util.*;
import java.io.*;
import java.awt.*;
import javax.swing.*;

// Project-local launch targets. The current-file choice works without creating a settings file.
final class RunProfiles {
    record Profile(String name, String file, String arguments, String directory) {}
    final JComboBox<String> picker=new JComboBox<>();
    final Map<String,Profile> profiles=new LinkedHashMap<>();
    static final String MANAGE="Edit Configurations…";
    static final String CURRENT="Current File";
    Path folder;
    void load(Path path) throws IOException {
        folder=path;profiles.clear();picker.removeAllItems();picker.addItem(CURRENT);
        Properties p=new Properties();Path file=folder.resolve(".pascal-studio/run.properties");
        if(Files.isRegularFile(file))try(InputStream in=Files.newInputStream(file)){p.load(in);}
        for(String k:p.stringPropertyNames())if(k.startsWith("file.")){
            String n=k.substring(5);profiles.put(n,new Profile(n,p.getProperty(k),p.getProperty("args."+n,""),p.getProperty("cwd."+n,".")));picker.addItem(n);}
        picker.addItem(MANAGE);picker.setSelectedItem(p.getProperty("selected",CURRENT));
    }
    Profile selected(){return profiles.get(picker.getSelectedItem());}
    void edit(Component owner,Path file) throws IOException{
        Profile old=selected();
        JTextField name=new JTextField(old==null?"Main":old.name()),entry=new JTextField(old==null?(file==null?"main.pas":folder.relativize(file).toString()):old.file()),
            args=new JTextField(old==null?"":old.arguments()),cwd=new JTextField(old==null?".":old.directory());
        JPanel fields=new JPanel(new GridLayout(0,1,0,4));
        for(Object[] pair:new Object[][]{{"Name",name},{"Main Pascal file",entry},{"Program arguments",args},{"Working directory",cwd}}){
            fields.add(new JLabel((String)pair[0]));fields.add((Component)pair[1]);}
        if(JOptionPane.showConfirmDialog(owner,fields,"Run Configuration",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        String n=name.getText().trim();if(n.isEmpty()||n.equals(CURRENT)||n.equals(MANAGE)||!Files.isRegularFile(folder.resolve(entry.getText()))||
            !Files.isDirectory(folder.resolve(cwd.getText())))throw new IOException("Enter a name, an existing program file and a working directory.");
        if((old==null||!n.equals(old.name()))&&profiles.containsKey(n))throw new IOException("A configuration already has that name.");
        Profile fresh=new Profile(n,entry.getText(),args.getText(),cwd.getText());
        Map<String,Profile> next=new LinkedHashMap<>(profiles);if(old!=null)next.remove(old.name());next.put(n,fresh);
        Properties p=new Properties();p.setProperty("selected",n);for(Profile v:next.values()){
            p.setProperty("file."+v.name(),v.file());p.setProperty("args."+v.name(),v.arguments());p.setProperty("cwd."+v.name(),v.directory());}
        Path dir=Files.createDirectories(folder.resolve(".pascal-studio")),tmp=Files.createTempFile(dir,"run-",".tmp");
        try{try(OutputStream out=Files.newOutputStream(tmp)){p.store(out,"Pascal Studio");}
            Files.move(tmp,dir.resolve("run.properties"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
        finally{Files.deleteIfExists(tmp);}load(folder);
    }
}
