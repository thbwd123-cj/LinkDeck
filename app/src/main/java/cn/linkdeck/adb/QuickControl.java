package cn.linkdeck.adb;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.widget.*;
import android.graphics.drawable.Icon;
import java.util.*;
import java.util.concurrent.*;
import static cn.linkdeck.adb.ConnectionService.Session;
final class QuickControl {
 static final ExecutorService worker=Executors.newSingleThreadExecutor();
 static final Handler ui=new Handler(Looper.getMainLooper());
 static final java.util.concurrent.atomic.AtomicBoolean busy=new java.util.concurrent.atomic.AtomicBoolean();
 static volatile long due;
 static volatile String timerScope="";
 static volatile Runnable tick;
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("linkdeck",0);}
 static String scope(Session s){return s==null?"":ScenePolicy.scope(s.properties,RemoteWidget.endpoint(s));}
 static boolean live(Session s){return s!=null&&s==ConnectionService.session&&s.client.isConnected();}
 static void say(Context c,String text){ui.post(()->Toast.makeText(c.getApplicationContext(),text,Toast.LENGTH_LONG).show());}
 static void bind(Context c,Session s,String catalog){
  SharedPreferences p=prefs(c);
  String id=scope(s),to=RemoteWidget.endpoint(s);
  p.edit().putString("last22",to).putString("mode22",p.getString("connect_mode","legacy")).apply();
  if(id.isEmpty())return;
  SharedPreferences.Editor e=p.edit();
  String old=p.getString("endpoint:"+id,""),from=p.getString("catalog:"+id,"");
  if(!ScenePolicy.serial(s.properties).isEmpty()&&!old.isEmpty()&&!old.equals(to)){
   AppWidgetManager m=AppWidgetManager.getInstance(c);
   for(Class<?> type:RemoteWidget.TYPES)for(int n:m.getAppWidgetIds(new ComponentName(c,type))){
    SharedPreferences w=RemoteWidget.prefs(c,n);
    if(old.equals(w.getString("tv",""))&&id.equals(w.getString("identity","")))
      w.edit().putString("tv",to).putLong("revision",System.nanoTime()).apply();
   }
   if(!from.isEmpty()&&!p.contains("favorites:"+AppCatalog.digest(catalog)))
    e.putStringSet("favorites:"+AppCatalog.digest(catalog),new HashSet<>(p.getStringSet("favorites:"+AppCatalog.digest(from),Collections.emptySet())));
   say(c,"已核对电视序列号，更新地址和桌面绑定");
  }
  String ir=p.getString("verifiedIr:"+id,"");
  if(!ir.isEmpty()&&!p.getString("ir_verified_choice_"+ir,"").isEmpty()){
   try{WidgetAction.load(c,ir);e.putString("ir_profile",ir);}catch(Exception ignored){}
  }
  e.putString("catalog:"+id,catalog).putString("endpoint:"+id,to).apply();
  RemoteWidget.refresh(c);
 }
 static void cancel(){
  if(tick!=null)ui.removeCallbacks(tick);
  tick=null;due=0;timerScope="";
 }
 static void schedule(Context c,String key,int minutes,int limit){
  cancel();
  timerScope=key;due=SystemClock.elapsedRealtime()+minutes*60000L;
  tick=new Runnable(){
   volatile boolean limiting=limit>0,polling;
   public void run(){
   if(tick!=this)return;
   long left=due-SystemClock.elapsedRealtime();
   if(left>0){
    Session tv=ConnectionService.session;
    if(limiting&&!polling&&live(tv)&&ScenePolicy.permitted(key,scope(tv))){
     polling=true;
     worker.execute(()->{
      try{
       if(tick!=this||!live(tv))return;
       String result=tv.client.shell("media volume --stream 3 --get",3500).require();
       int amount=ScenePolicy.excess(result,limit);
       if(amount<0)throw new Exception();
       // Only lower volume. Never set an absolute level after a stale read.
       for(int i=0;i<Math.min(4,amount)&&tick==this&&live(tv);i++)
        tv.client.shell("input keyevent 25",2200).require();
      }catch(Exception e){
       if(tick==this&&live(tv)){limiting=false;say(c,"音量读取或调节失败，已停用限音，定时仍有效");}
      }finally{polling=false;}
     });
    }
    ui.postDelayed(this,Math.min(15000,left));return;
   }
   Session s=ConnectionService.session;
   cancel();ConnectionService.repost(c);
   if(left< -120000||!live(s)||!ScenePolicy.permitted(key,scope(s))){say(c,"定时已结束，未向离线或其他电视发送待机指令");return;}
   QuickControl.run(c,s,"",0,0,223);
  }};
  ui.post(tick);
 }
 static String timer(){return due==0?"":"待机剩余 "+Math.max(0,(due-SystemClock.elapsedRealtime()+59999)/60000)+" 分钟";}
 static void check(Session s)throws Exception{if(!live(s))throw new Exception("连接已变化，已停止执行");}
 static void run(Context source,Session s,String pkg,int volume,int minutes,int key){
  run(source,s,pkg,volume,minutes,key,0);
 }
 static void run(Context source,Session s,String pkg,int volume,int minutes,int key,int limit){
  Context c=source.getApplicationContext();
  if(!live(s)||scope(s).isEmpty()){say(c,"请先连接并确认电视");return;}
  if(!ScenePolicy.valid(volume,minutes))return;
  if(minutes>0&&!ConnectionService.backgroundAvailable){say(c,"定时待机需要先启用后台连接");return;}
  if(!busy.compareAndSet(false,true)){say(c,"有操作正在执行，请稍后重试");return;}
  worker.execute(()->{
   String stage="按键";
   try{
    check(s);
    if(key>0)s.client.shell("input keyevent "+key,3500).require();
    if(!pkg.isEmpty()){
     stage="启动应用";String result=s.client.shell(ApplicationLauncher.command(pkg),8500).require();
     if(!result.contains("已确认目标应用处于前台"))say(c,"请查看电视确认应用是否已启动");
    }
    stage="调低音量";
    for(int i=0;i<volume;i++){check(s);s.client.shell("input keyevent 25",2500).require();}
    ui.post(()->{
     if(minutes>0){
      if(!live(s)||!ConnectionService.backgroundAvailable){say(c,"连接已变化，定时未设置");return;}
      schedule(c,scope(s),minutes,limit);ConnectionService.repost(c);say(c,"已设定 "+minutes+" 分钟后待机");
     }else if(key==0)say(c,"场景指令已发送");
    });
   }catch(Exception ex){say(c,stage+"未确认，请检查电视。后续操作已停止");}
   finally{busy.set(false);}
  });
 }
 static void pin(Activity a,Session s,String title,String token){
  if(!live(s)||scope(s).isEmpty()){say(a,"请先连接电视");return;}
  ShortcutManager m=a.getSystemService(ShortcutManager.class);
  if(m==null||!m.isRequestPinShortcutSupported()){say(a,"此桌面不支持固定快捷方式");return;}
  String id=AppCatalog.digest(scope(s)+":"+token),k="pin:"+id;
  SharedPreferences p=prefs(a);
  String uuid=p.getString(k,UUID.randomUUID().toString());
  p.edit().putString(k,uuid).putString("action:"+uuid,token).putString("target:"+uuid,scope(s)).apply();
  Intent i=new Intent(a,MainActivity.class).setAction("cn.linkdeck.adb.PIN").putExtra("shortcut",uuid).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  try{
   ShortcutInfo info=new ShortcutInfo.Builder(a,id).setShortLabel(title).setIcon(Icon.createWithResource(a,a.getApplicationInfo().icon)).setIntent(i).build();
   if(!m.requestPinShortcut(info,null))say(a,"桌面未接受请求");
  }catch(RuntimeException ex){say(a,"未能添加快捷方式，请检查桌面权限");}
 }
 static void shortcut(MainActivity a,String uuid){
  SharedPreferences p=prefs(a);Session s=ConnectionService.session;
  String target=p.getString("target:"+uuid,""),token=p.getString("action:"+uuid,"");
  if(!live(s)||!ScenePolicy.permitted(target,scope(s))){say(a,"请连接绑定的电视后再点快捷方式");return;}
  if(token.startsWith("app:"))run(a,s,token.substring(4),0,0,0);
  else if(token.matches("scene:[0-4]"))Scenes.execute(a,s,token.charAt(6)-48);
 }
}
