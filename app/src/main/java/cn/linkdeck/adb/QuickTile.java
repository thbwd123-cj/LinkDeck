package cn.linkdeck.adb;
import android.app.*;
import android.content.*;
import android.service.quicksettings.*;
import android.os.Build;
public class QuickTile extends TileService {
 public static final class Remote extends QuickTile{}
 public static final class Connect extends QuickTile{}
 public static final class Mute extends QuickTile{}
 public static final class Power extends QuickTile{}
 public void onStartListening(){
  super.onStartListening();Tile t=getQsTile();if(t==null)return;
  t.setState(QuickControl.live(ConnectionService.session)?Tile.STATE_ACTIVE:Tile.STATE_INACTIVE);t.updateTile();
 }
 public void onClick(){
  super.onClick();
  ConnectionService.Session s=ConnectionService.session;
  Runnable action=()->{
   if(this instanceof Remote||this instanceof Connect||!QuickControl.live(s)){
    String command=this instanceof Remote?"remote":this instanceof Connect?"connect":"home";
    Intent i=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP).setAction("cn.linkdeck.adb."+command);
    if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(PendingIntent.getActivity(this,55,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
    else startActivityAndCollapse(i);
   }else if(this instanceof Mute)QuickControl.run(this,s,"",0,0,164);
   else if(this instanceof Power)showDialog(new AlertDialog.Builder(this,android.R.style.Theme_Material_Light_Dialog_Alert).setTitle("电视电源").setMessage("向 "+s.name+" 发送电源切换指令？").setPositiveButton("发送",(d,w)->QuickControl.run(this,s,"",0,0,26)).setNegativeButton("取消",null).create());
  };
  if(isLocked())unlockAndRun(action);else action.run();
 }
}
