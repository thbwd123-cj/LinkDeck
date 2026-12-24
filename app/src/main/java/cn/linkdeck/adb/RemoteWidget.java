package cn.linkdeck.adb;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
import android.net.Uri;
import android.os.Bundle;

public class RemoteWidget extends AppWidgetProvider {
  public static final class Mini extends RemoteWidget{}
  public static final class Standard extends RemoteWidget{}
  public static final class Full extends RemoteWidget{}
  static final Class<?>[] TYPES={Mini.class,Standard.class,Full.class};
  static final String[] SIZES={"mini","standard","full"};
  static final int[][] KEYS={{0,1,2,3,13},{10,4,9,2,3,6,8,7,5,13},{12,13,0,4,1,6,8,7,10,5,9,2,11,3,14,15}};
  static SharedPreferences prefs(Context c,int id){return c.getSharedPreferences("widget_"+id,0);}
  static int res(Context c,String type,String name){return c.getResources().getIdentifier("wr_"+name,type,c.getPackageName());}
  static int type(Context c,int id){
    AppWidgetProviderInfo info=AppWidgetManager.getInstance(c).getAppWidgetInfo(id);
    if(info!=null)for(int t=0;t<3;t++)if(new ComponentName(c,TYPES[t]).equals(info.provider))return t;
    return -1;
  }
  static String endpoint(ConnectionService.Session s){return s==null?"":s.host+":"+s.port;}
  static boolean matches(SharedPreferences p,ConnectionService.Session s){
    if(s==null||!endpoint(s).equals(p.getString("tv","")))return false;
    String identity=p.getString("identity","");
    return !identity.isEmpty()&&identity.equals(WidgetPolicy.identity(s.properties));
  }
  static void refresh(Context c){
    try{
      AppWidgetManager m=AppWidgetManager.getInstance(c);
      for(int t=0;t<3;t++)for(int id:m.getAppWidgetIds(new ComponentName(c,TYPES[t])))draw(c,id,t);
    }catch(RuntimeException ignored){}
  }
  static void draw(Context c,int id,int t){
    if(t<0)return;
    SharedPreferences p=prefs(c,id);
    boolean light=p.getBoolean("light",false);
    RemoteViews v=new RemoteViews(c.getPackageName(),res(c,"layout",SIZES[t]));
    v.setImageViewResource(res(c,"id","bg"),res(c,"drawable",(light?"light":"dark")+p.getInt("alpha",1)));
    ConnectionService.Session s=ConnectionService.session;
    boolean online=s!=null&&s.client.isConnected()&&matches(p,s);
    for(int key:KEYS[t]){
      int view=res(c,"id","k"+key);
      if(key!=0&&key!=8){
        v.setTextColor(view,light?0xff122e40:0xfff3fbff);
        v.setInt(view,"setBackgroundResource",res(c,"drawable",light?"ink":"key"));
      }
      if(key==12){
        String title=p.getString("label","轻连");
        v.setTextViewText(view,title+(p.getInt("mode",0)==2?" · 红外":online?" · 已连接":" · 未连接"));
      }
      String app=p.getString("app"+key,"");
      if(key>=14){
        String label=p.getString("name"+key,"＋ 快捷应用");
        v.setTextViewText(view,label);v.setContentDescription(view,label);
      }
      boolean setup=key==13||!p.contains("mode")||(key>=14&&app.isEmpty());
      Intent i=new Intent(c,setup?WidgetSetup.class:key==12?MainActivity.class:WidgetAction.class);
      i.setData(Uri.parse("linkdeck://widget/"+id+"/"+key+"/"+p.getLong("revision",0)));
      i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id).putExtra("k",key).putExtra("revision",p.getLong("revision",0));
      int flags=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
      if(key==12&&!setup)i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
      v.setOnClickPendingIntent(view,setup||key==12?PendingIntent.getActivity(c,0,i,flags):PendingIntent.getBroadcast(c,0,i,flags));
    }
    AppWidgetManager.getInstance(c).updateAppWidget(id,v);
  }
  public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids)draw(c,id,type(c,id));}
  public void onDeleted(Context c,int[] ids){for(int id:ids)prefs(c,id).edit().clear().apply();}
  public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle b){draw(c,id,type(c,id));}
}
