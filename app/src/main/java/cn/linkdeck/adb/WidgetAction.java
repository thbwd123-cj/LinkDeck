package cn.linkdeck.adb;
import android.content.*;
import android.hardware.ConsumerIrManager;
import android.os.*;
import android.widget.Toast;
import java.io.*;
import java.util.concurrent.*;

public final class WidgetAction extends BroadcastReceiver {
  private static final ThreadPoolExecutor queue=new ThreadPoolExecutor(1,1,15,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8));
  static {queue.allowCoreThreadTimeOut(true);}
  private static long lastPower;
  static void hint(Context c,String message){new Handler(Looper.getMainLooper()).post(()->Toast.makeText(c,message,Toast.LENGTH_SHORT).show());}
  public void onReceive(Context context,Intent intent){
    Context c=context.getApplicationContext();
    int id=intent.getIntExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,-1),k=intent.getIntExtra("k",-1);
    long revision=intent.getLongExtra("revision",0),now=SystemClock.elapsedRealtime();
    if(id<=0||revision==0||!(k>=0&&k<12||k==14||k==15))return;
    ConnectionService.Session target=ConnectionService.session;
    boolean online=target!=null&&target.client.isConnected();
    PendingResult result=goAsync();
    try{queue.execute(()->{
      try{
        SharedPreferences p=RemoteWidget.prefs(c,id);
        if(!WidgetPolicy.fresh(SystemClock.elapsedRealtime()-now)||p.getLong("revision",0)!=revision)return;
        if(ConnectionService.session!=target||(target!=null&&target.client.isConnected()!=online)){hint(c,"电视连接已变化，请重按");return;}
        String ir=p.getString("ir","");
        int mode=p.getInt("mode",0);
        int route=WidgetPolicy.route(mode,online,RemoteWidget.matches(p,target),!ir.isEmpty(),k>=14);
        if(route==0){if(!online&&mode!=2&&RemoteWidget.matches(p,target)&&ConnectionService.retry()){hint(c,"正在重连，请在连接恢复后重新按键");return;}hint(c,online?"请先切换到绑定的电视":"请先连接电视或配置红外");return;}
        if(k==0){if(!WidgetPolicy.powerAllowed(lastPower,now))return;lastPower=now;}
        if(route==WidgetPolicy.NETWORK){
          String cmd=k>=14?ApplicationLauncher.command(p.getString("app"+k,"")):"input keyevent "+WidgetPolicy.CODES[k];
          target.client.shell(cmd,k>=14?4500:2500).require();
        }else{
          ConsumerIrManager emitter=c.getSystemService(ConsumerIrManager.class);
          if(emitter==null||!emitter.hasIrEmitter()){hint(c,"手机未提供红外发射功能");return;}
          String key=WidgetPolicy.NAMES[k];
          if(IrVerification.parse(c.getSharedPreferences("linkdeck",0).getString("ir_failed_choice_"+ir,"")).contains(key)){
            hint(c,"该按键已标记无效，请重新匹配");return;
          }
          IrCodes.Signal sig=load(c,ir).key(key);
          if(sig==null){hint(c,"当前红外码型缺少这个按键");return;}
          emitter.transmit(sig.frequency,sig.pattern);
        }
      }catch(Exception e){hint(c,"操作未确认，请检查电视连接或红外设置");}
      finally{result.finish();}
    });}catch(RejectedExecutionException e){result.finish();}
  }
  static IrCodes load(Context c,String ir)throws Exception{
    if(ir.equals("trial"))return IrCodes.skyworthQPlus();
    if(ir.startsWith("catalog:")){IrCatalog db=new IrCatalog(c.getAssets());return db.load(db.find(ir.substring(8)));}
    if(!ir.equals("file")&&!ir.matches("custom:[a-f0-9]{64}"))throw new IOException();
    File f=new File(c.getFilesDir(),ir.equals("file")?"remote-profile.ir":"ir-profiles/"+ir.substring(7)+".ir");
    if(f.length()<=0||f.length()>1048576)throw new IOException();
    try(DataInputStream in=new DataInputStream(new FileInputStream(f))){
      byte[] b=new byte[(int)f.length()];in.readFully(b);return IrCodes.fromFlipper(new String(b,"UTF-8"));
    }
  }
}
