package cn.linkdeck.adb;
import java.util.*;
final class ScenePolicy {
 static final int[] MINUTES={0,5,10,15,30,45,60,90,120};
 static final int[] VOLUMES={0,1,2,3,4,5,6,7,8,9,10};
 static final String[] TITLES={"观影","儿童","睡眠","壁纸","自定义"};
 static String serial(Map<String,String> m){
  String v=m.get("ro.serialno");
  if(v==null||!v.matches("[A-Za-z0-9_.-]{6,80}")||v.matches("(?i)unknown|null|0+|1+|1234567890.*|0123456789.*|abcdef.*|android|default|none|f+"))return "";
  return v;
 }
 static String scope(Map<String,String> m,String endpoint){
  String id=WidgetPolicy.identity(m);
  if(id.isEmpty())return "";
  return serial(m).isEmpty()?id+"@"+endpoint:id;
 }
 static boolean permitted(String saved,String active){return !saved.isEmpty()&&saved.equals(active);}
 static boolean valid(int volume,int minutes){
  for(int i:MINUTES)if(i==minutes)return volume>=0&&volume<=10;
  return false;
 }
 static int excess(String output,int percent){
  if(percent<10||percent>80)return -1;
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)volume is (\\d+) in range \\[(\\d+)\\s*\\.\\.\\s*(\\d+)\\]").matcher(output);
  if(!m.find())return -1;
  try{
   int n=Integer.parseInt(m.group(1)),min=Integer.parseInt(m.group(2)),max=Integer.parseInt(m.group(3));
   if(max<=min||n<min||n>max||max>1000)return -1;
   return Math.max(0,n-(min+(max-min)*percent/100));
  }catch(NumberFormatException e){return -1;}
 }
 static String hint(String raw){
  String s=raw.toLowerCase(Locale.ROOT);
  if(s.contains("手动连接")||s.contains("指纹"))return "身份信息已变化，请核对电视及地址，确认后再手动连接。";
  if(s.contains("配对")||s.contains("tls"))return "核对无线调试连接端口。配对端口仅用于输入配对码。";
  if(s.contains("授权")&&!s.contains("网络连接"))return "请在电视上允许本机调试，确认授权弹窗后重试。";
  if(s.contains("refused")||s.contains("拒绝"))return "电视拒绝连接，请确认网络调试已打开，并核对电视显示的端口。";
  if(s.contains("超时")||s.contains("timeout")||s.contains("unreachable"))return "唤醒电视，检查是否同一局域网、访客隔离或地址变化，再重新查找。";
  return "确认电视已开机并与手机同网。创维或酷开可在电视网络设置查看 IP，手动填写地址和实际调试端口。";
 }
}
