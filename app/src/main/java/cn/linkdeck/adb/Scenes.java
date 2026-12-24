package cn.linkdeck.adb;
import android.app.*;
import android.content.*;
import android.widget.*;
import android.view.*;
import java.util.*;
import org.json.*;
import static cn.linkdeck.adb.ConnectionService.Session;
final class Scenes {
 final MainActivity a;final Session s;final SharedPreferences p;
 final ArrayList<String> apps=new ArrayList<>(),names=new ArrayList<>();
 Scenes(MainActivity a,Session s,String catalog){
  this.a=a;this.s=s;p=QuickControl.prefs(a);
  apps.add("");names.add("不启动应用");
  JSONObject labels=new AppCatalog(a).cachedLabels(catalog);
  for(String pkg:new TreeSet<>(p.getStringSet("favorites:"+AppCatalog.digest(catalog),Collections.emptySet()))){
   JSONObject item=labels==null?null:labels.optJSONObject(pkg);
   String name=item==null?pkg:item.optString("name",pkg);
   apps.add(pkg);names.add(name.isEmpty()?pkg:name);
  }
  if(!apps.contains("app.orchard.tv")){apps.add("app.orchard.tv");names.add("Aerial TV（需已安装）");}
 }
 boolean ready(){
  if(QuickControl.live(s)&&!QuickControl.scope(s).isEmpty())return true;
  QuickControl.say(a,"连接目标电视后再打开场景");return false;
 }
 static String prefix(Session s,int i){return "scene22:"+QuickControl.scope(s)+":"+i+":";}
 void favorites(){
  if(!ready())return;
  new DeckDialogBuilder(a).setTitle("添加应用到桌面 · "+s.name)
   .setItems(names.subList(1,names.size()).toArray(new String[0]),(d,k)->{
    if(ready())QuickControl.pin(a,s,names.get(k+1),"app:"+apps.get(k+1));
   }).setNegativeButton("取消",null).show();
 }
 void open(){
  if(!ready())return;
  ArrayList<String> rows=new ArrayList<>();
  for(int i=0;i<5;i++){
   String b=prefix(s,i);
   rows.add(p.getString(b+"name",ScenePolicy.TITLES[i])+(p.contains(b+"app")?"  ·  运行或编辑":"  ·  设置"));
  }
  if(QuickControl.due>0)rows.add("取消定时  ·  "+QuickControl.timer());
  new DeckDialogBuilder(a).setTitle("一键场景 · "+s.name).setItems(rows.toArray(new String[0]),(d,i)->{
   if(!ready())return;
   if(i==5){QuickControl.cancel();ConnectionService.repost(a);QuickControl.say(a,"已取消定时待机");return;}
   String b=prefix(s,i);
   if(!p.contains(b+"app")){edit(i);return;}
   new DeckDialogBuilder(a).setTitle(p.getString(b+"name","场景")).setMessage(summary(p,b))
    .setPositiveButton("运行",(q,w)->execute(a,s,i)).setNeutralButton("添加到桌面",(q,w)->QuickControl.pin(a,s,p.getString(b+"name","场景"),"scene:"+i))
    .setNegativeButton("编辑",(q,w)->edit(i)).show();
  }).setNegativeButton("关闭",null).show();
 }
 static String summary(SharedPreferences p,String b){
  int v=p.getInt(b+"vol",0),m=p.getInt(b+"min",0);
  return p.getString(b+"label","")+(p.getInt(b+"limit",0)>0?"\n限音目标 "+p.getInt(b+"limit",0)+"%":"")+"\n音量调低 "+v+" 格\n"+(m==0?"不更改定时":m+" 分钟后待机（替换已有定时）");
 }
 static void execute(MainActivity a,Session s,int i){
  SharedPreferences p=QuickControl.prefs(a);String b=prefix(s,i);
  if(!p.contains(b+"app")){QuickControl.say(a,"请先设置场景");return;}
  QuickControl.run(a,s,p.getString(b+"app",""),p.getInt(b+"vol",0),p.getInt(b+"min",0),0,p.getInt(b+"limit",0));
 }
 Spinner choose(LinearLayout l,String title,List<String> entries,int index){
  TextView t=new TextView(a);t.setText(title);t.setPadding(0,18,0,4);l.addView(t);
  Spinner v=new Spinner(a,Spinner.MODE_DIALOG);v.setPrompt(title);
  ArrayAdapter<String> ad=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,entries);
  ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);v.setAdapter(ad);v.setSelection(Math.max(0,index));l.addView(v,-1,(int)(48*a.getResources().getDisplayMetrics().density));return v;
 }
 void edit(int i){
  if(!ready())return;
  String b=prefix(s,i);
  ScrollView scroll=new ScrollView(a);LinearLayout l=new LinearLayout(a);l.setOrientation(1);int pad=(int)(22*a.getResources().getDisplayMetrics().density);l.setPadding(pad,8,pad,12);scroll.addView(l);
  EditText name=new EditText(a);name.setSingleLine();name.setText(p.getString(b+"name",ScenePolicy.TITLES[i]));name.setHint("场景名称");l.addView(name);
  String pkg=p.getString(b+"app",i==3?"app.orchard.tv":"");
  if(!apps.contains(pkg)){apps.add(pkg);names.add(p.getString(b+"label",pkg));}
  Spinner app=choose(l,"启动应用 · 可在应用页先收藏",names,apps.indexOf(pkg));
  List<String> vs=new ArrayList<>(),ms=new ArrayList<>();int sel=0;
  for(int n:ScenePolicy.VOLUMES)vs.add(n==0?"保持音量":"调低 "+n+" 格");
  for(int n:ScenePolicy.MINUTES){if(p.getInt(b+"min",i==1||i==2?30:0)==n)sel=ms.size();ms.add(n==0?"不更改定时":n+" 分钟后待机");}
  Spinner vol=choose(l,"音量 · 每次执行一次，不锁定音量",vs,p.getInt(b+"vol",i==1||i==2?3:0));
  Spinner min=choose(l,"定时 · 新定时替换旧定时",ms,sel);
  Spinner cap=i==1?choose(l,"儿童限音 · 定时期间约每 15 秒检查并逐步调低",Arrays.asList("不限制","约 10%","约 20%","约 30%","约 40%","约 50%"),p.getInt(b+"limit",0)/10):null;
  TextView note=new TextView(a);note.setText("限音仅适用于可读取媒体音量的电视，无法保证瞬时音量。定时需保持后台连接。切换电视、主动断开或进程退出会取消。手机休眠可能延迟，部分电视不支持待机键。");l.addView(note);
  AlertDialog dialog=new DeckDialogBuilder(a).setTitle("编辑场景").setView(scroll).setPositiveButton("保存",null).setNegativeButton("取消",null).create();
  dialog.show();dialog.getButton(-1).setOnClickListener(v->{
   if(!ready())return;
   String title=name.getText().toString().trim();int k=app.getSelectedItemPosition(),n=vol.getSelectedItemPosition(),m=ScenePolicy.MINUTES[min.getSelectedItemPosition()];
   if(title.isEmpty()||title.length()>20){name.setError("请输入 1 至 20 个字符");return;}
   int limit=cap==null?0:cap.getSelectedItemPosition()*10;
   if(limit>0&&m==0){QuickControl.say(a,"请设置定时，限音将持续至定时结束");return;}
   if(k==0&&m==0&&n==0){QuickControl.say(a,"请至少选一项操作");return;}
   p.edit().putInt(b+"limit",limit).putString(b+"name",title).putString(b+"app",apps.get(k)).putString(b+"label",names.get(k)).putInt(b+"vol",n).putInt(b+"min",m).apply();
   dialog.dismiss();open();
  });
 }
}
