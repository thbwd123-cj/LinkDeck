package cn.linkdeck.adb;
import java.util.*;
public class KeyQueueChecks {
 static int n;static void ok(boolean b,String message){if(!b)throw new AssertionError(message);n++;System.out.println("PASS: "+message);}
 static KeyQueue.Job job(int code){return new KeyQueue.Job(code,0,null,null);}
 public static void main(String[] args){
  KeyQueue q=new KeyQueue();
  ok(q.offer(job(22)),"first offer starts the drainer");
  ok(!q.offer(job(22)),"second offer does not start another drainer");
  ok(q.busy()&&q.size()==2,"queue reports busy with two pending");
  ok(q.poll().code==22&&q.poll().code==22,"rapid presses execute in order, none dropped");
  ok(q.poll()==null&&!q.busy(),"empty poll stops the drainer");
  ok(q.offer(job(23)),"offer after drain restarts the drainer");
  q.poll();
  // Capacity: oldest dropped, its failure callback fires, newest kept.
  KeyQueue full=new KeyQueue();
  List<String> dropped=new ArrayList<>();
  for(int i=0;i<KeyQueue.CAPACITY;i++)full.offer(new KeyQueue.Job(100+i,0,null,null));
  ok(full.size()==KeyQueue.CAPACITY,"queue holds capacity");
  full.offer(new KeyQueue.Job(999,0,null,reason->dropped.add(reason)));
  ok(full.size()==KeyQueue.CAPACITY,"overflow keeps size at capacity");
  ok(full.poll().code==101,"oldest job was dropped on overflow");
  int last=-1;KeyQueue.Job j;while((j=full.poll())!=null)last=j.code;
  ok(last==999,"newest job survives overflow");
  KeyQueue voice=new KeyQueue();
  for(int i=0;i<KeyQueue.CAPACITY-1;i++)voice.offer(job(19));
  List<String> failed=new ArrayList<>();
  voice.offer(new KeyQueue.Job(224,224,null,reason->failed.add(reason)));
  for(int i=0;i<KeyQueue.CAPACITY;i++)voice.offer(job(20));
  ok(failed.isEmpty(),"voice job survives repeated direction overflow");
  voice.discardPending();ok(failed.size()==1,"device switch cancels pending voice job");
  System.out.println("KEY QUEUE PASSED: "+n+" checks.");
 }
}
