package cn.linkdeck.adb;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class StabilityChecks {
  static int n;
  static void check(boolean ok){ if(!ok) throw new AssertionError(n); n++; }
  static class Disk implements SafeUpload.Remote {
    int fault;
    public long send(String path)throws Exception {
      Files.write(Paths.get(path),new byte[]{4,5,6});
      if(fault==1)throw new IOException("disconnect");
      return 3;
    }
    public String shell(String command)throws Exception {
      if(fault==2 && command.startsWith("stat")) return "1";
      Process proc=new ProcessBuilder("sh","-c",command).start();
      String line=new BufferedReader(new InputStreamReader(proc.getInputStream())).readLine();
      if(proc.waitFor()!=0)throw new IOException("failed");
      return line;
    }
  }
  public static void main(String[] args)throws Exception {
    Path dir=Files.createTempDirectory("linkdeck");
    Path file=dir.resolve("客厅 ' a.mp4");
    Files.write(file,new byte[]{1,2});
    Disk d=new Disk();
    for(int fault=1;fault<=3;fault++){
      d.fault=fault;
      try{SafeUpload.put(d,file.toString(),fault==3?4:3);throw new AssertionError();}
      catch(IOException expected){}
      check(Arrays.equals(Files.readAllBytes(file),new byte[]{1,2}));
      try(java.util.stream.Stream<Path> paths=Files.list(dir)){check(paths.count()==1);}
    }
    d.fault=0; SafeUpload.put(d,file.toString(),3);
    check(Arrays.equals(Files.readAllBytes(file),new byte[]{4,5,6}));
    Files.delete(file);Files.delete(dir);
    check(SafeUpload.parseSize("5368709120")==5368709120L);
    check(SafeUpload.parseSize("x")==-1);
    check(!DeviceScope.recoveryKey("ime","","TV1","same","x").equals(DeviceScope.recoveryKey("ime","","TV2","same","x")));
    try{DeviceScope.recoveryKey("ime","","unknown","same","x"); throw new AssertionError();}catch(IOException expected){n++;}
    try{TvKeyboard.restoreCommand("null");throw new AssertionError();}catch(IllegalArgumentException expected){n++;}
    KeyQueue q=new KeyQueue(); List<String> errors=new ArrayList<>();
    q.offer(new KeyQueue.Job(23,0,null,errors::add,new Object()));
    for(int i=0;i<20;i++)q.offer(new KeyQueue.Job(20,0,null,null));
    check(q.poll().code==23);
    q.offer(new KeyQueue.Job(4,0,null,errors::add,new Object()));q.discardPending();
    check(q.poll()==null && errors.size()==1);
    System.out.println("Stability passed: "+n);
  }
}
