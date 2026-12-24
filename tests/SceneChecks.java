package cn.linkdeck.adb;
import java.util.*;
public class SceneChecks {
 static int n;
 static void ok(boolean b){if(!b)throw new AssertionError("check "+n);n++;}
 public static void main(String[] argv){
  Map<String,String> m=new HashMap<>();
  ok(ScenePolicy.scope(m,"a").isEmpty());
  ok(!ScenePolicy.permitted("",""));
  m.put("ro.product.model","Skyworth");
  for(String serial:new String[]{"unknown","000000","1234567890","ABCDEF","0123456789",""}){
   m.put("ro.serialno",serial);
   ok(!ScenePolicy.scope(m,"a").equals(ScenePolicy.scope(m,"b")));
  }
  m.put("ro.serialno","TV203022A");
  String id=ScenePolicy.scope(m,"a");ok(ScenePolicy.permitted(id,ScenePolicy.scope(m,"b")));
  m.put("ro.serialno","TV203022B");ok(!ScenePolicy.permitted(id,ScenePolicy.scope(m,"a")));
  for(int x:ScenePolicy.MINUTES)for(int v:ScenePolicy.VOLUMES)ok(ScenePolicy.valid(v,x));
  ok(!ScenePolicy.valid(-1,0));ok(!ScenePolicy.valid(11,0));ok(!ScenePolicy.valid(0,121));ok(!ScenePolicy.valid(0,-1));
  ok(ScenePolicy.excess("[v] volume is 12 in range [0..15]",20)==9);
  ok(ScenePolicy.excess("volume is 2 in range [0..15]",20)==0);
  ok(ScenePolicy.excess("volume is 99 in range [0..15]",20)<0);
  ok(ScenePolicy.excess("volume is 24 in range [0 .. 100]",20)==4);
  ok(ScenePolicy.excess("media: not found",20)<0);
  ok(ScenePolicy.excess("volume is 99999999999999 in range [0..100]",20)<0);
  ok(ScenePolicy.hint("Connection refused").contains("调试"));
  ok(ScenePolicy.hint("TLS").contains("配对"));ok(ScenePolicy.hint("授权").contains("弹窗"));
  ok(ScenePolicy.hint("Timeout").contains("地址"));
  System.out.println("Scenes and device identity passed: "+n);
 }
}
