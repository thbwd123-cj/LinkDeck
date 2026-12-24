package cn.linkdeck.adb;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class PhoneUpdates {
  static final String REPO="thbwd123-cj/LinkDeck",CERT="52f31e55275e827d3a3f61a3370860f136968e3c2a330edeff77e15856a2f013";
  final Activity a;
  final SharedPreferences p;
  final File dir;
  final ExecutorService worker=Executors.newSingleThreadExecutor();
  volatile boolean front,closed;
  boolean checking,manual;
  AlertDialog downloading;
  PhoneUpdates(Activity activity){
    a=activity;p=a.getSharedPreferences("linkdeck",0);dir=new File(a.getCacheDir(),"phone-updates");
  }
  void close(){closed=true;worker.shutdownNow();if(downloading!=null)downloading.dismiss();}
  static boolean valid(String name){return name!=null&&name.matches("[a-f0-9-]{36}[.]apk");}
  static boolean newer(String tag,String local){
    if(!tag.matches("v?[0-9]{1,6}([.][0-9]{1,6}){2}"))return false;
    String[] x=tag.replaceFirst("^v","").split("[.]"),y=local.split("[.]");
    for(int i=0;i<3;i++){int c=Integer.compare(Integer.parseInt(x[i]),Integer.parseInt(y[i]));if(c!=0)return c>0;}
    return false;
  }
  static GitHubAppRelease.Asset select(GitHubAppRelease.Release release)throws IOException{
    String name="LinkDeck-"+release.tag.replaceFirst("^v","")+".apk";
    for(GitHubAppRelease.Asset item:release.apks)if(REPO.equals(release.repo)&&name.equals(item.name)&&
      item.digest.matches("[a-f0-9]{64}")&&item.url.equals("https://github.com/"+REPO+"/releases/download/"+release.tag+"/"+name))return item;
    throw new IOException("未找到带校验值的正式包");
  }
  boolean due(String key){long age=System.currentTimeMillis()-p.getLong(key,0);return age<0||age>=86400000;}
  File cached(){
    String n=p.getString("cached_apk","");
    if(!valid(n)||due("cached_at")||!newer(p.getString("cached_tag",""),AppVersion.NAME))return null;
    File file=new File(dir,n);return file.isFile()?file:null;
  }
  void notifyUser(String text){Toast.makeText(a,text,Toast.LENGTH_LONG).show();}
  void auto(){if(front&&!closed&&p.getBoolean("self_auto",true)&&due("self_last"))check(false);}
  void options(){
    boolean auto=p.getBoolean("self_auto",true);
    File f=cached();
    if(f!=null){
      new DeckDialogBuilder(a).setTitle("已下载 "+p.getString("cached_tag","")).setMessage("保留 24 小时。继续前会重新校验签名和文件，安装将重启轻连。")
        .setNegativeButton("稍后",null).setNeutralButton("删除安装包",(d,w)->{f.delete();options();})
        .setPositiveButton("继续安装",(d,w)->install()).show();return;
    }
    new DeckDialogBuilder(a).setTitle("轻连更新 · "+AppVersion.NAME)
      .setMessage("从 GitHub 检查正式版，每 24 小时最多自动检查一次。下载和安装均需确认。")
      .setNegativeButton("关闭",null).setNeutralButton(auto?"关闭自动检查":"开启自动检查",(d,w)->{p.edit().putBoolean("self_auto",!auto).apply();options();})
      .setPositiveButton("检查更新",(d,w)->check(true)).show();
  }
  void error(Exception e){if(front&&!closed)new DeckDialogBuilder(a).setTitle("更新未完成").setMessage(String.valueOf(e.getMessage()))
    .setPositiveButton("重试",(d,w)->check(true)).setNegativeButton("关闭",null).show();}
  void check(boolean show){
    if(show){manual=true;notifyUser("正在检查轻连更新");}
    if(checking||closed)return;
    checking=true;p.edit().putLong("self_last",System.currentTimeMillis()).apply();
    worker.execute(()->{
      try{
        File[] files=dir.listFiles();if(files!=null)for(File f:files)if(System.currentTimeMillis()-f.lastModified()>86400000L)f.delete();
        GitHubAppRelease.Release r=GitHubAppRelease.latest(REPO);
        GitHubAppRelease.Asset asset=newer(r.tag,AppVersion.NAME)?select(r):null;
        a.runOnUiThread(()->{
          boolean user=manual;checking=manual=false;if(!front||closed)return;
          if(asset==null){if(user)notifyUser("暂无更高正式版");return;}
          if(!user){notifyUser("发现轻连 "+r.tag+"，请在设置中查看更新");return;}
          new DeckDialogBuilder(a).setTitle("轻连 "+r.tag).setMessage(String.format(Locale.ROOT,"%.2f MiB",asset.size/1048576.0)+"\n"+r.notes)
            .setNegativeButton("稍后",null).setPositiveButton("下载正式版",(d,w)->download(r,asset)).show();
        });
      }catch(Exception e){a.runOnUiThread(()->{checking=false;if(manual)error(e);manual=false;});}
    });
  }
  void verify(File f,String tag,String hash)throws Exception{
    if(!newer(tag,AppVersion.NAME)||!hash.equals(AerialDownload.sha256(f)))throw new IOException("版本或文件校验失败");
    PackageManager pm=a.getPackageManager();
    int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
    PackageInfo apk=pm.getPackageArchiveInfo(f.getAbsolutePath(),flags),local=pm.getPackageInfo(a.getPackageName(),flags);
    if(apk==null||!local.packageName.equals(apk.packageName)||!tag.replaceFirst("^v","").equals(apk.versionName)
        ||MainActivity.packageVersion(apk)<=MainActivity.packageVersion(local)||apk.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT
        ||!CERT.equals(MainActivity.signerSet(apk))||!CERT.equals(MainActivity.signerSet(local)))throw new IOException("正式包校验未通过");
  }
  void download(GitHubAppRelease.Release r,GitHubAppRelease.Asset asset){
    if(downloading!=null||closed)return;
    File f=new File(dir,UUID.randomUUID()+".apk");
    java.util.concurrent.atomic.AtomicBoolean cancelled=new java.util.concurrent.atomic.AtomicBoolean();
    AlertDialog dialog=new DeckDialogBuilder(a).setTitle("下载轻连").setMessage("正在连接…").setNegativeButton("取消",(d,w)->{
      cancelled.set(true);downloading=null;f.delete();
    }).create();dialog.setCancelable(false);downloading=dialog;dialog.show();
    worker.execute(()->{
      try{
        dir.mkdirs();int[] last={-1};
        GitHubAppRelease.download(asset,f,n->{
          if(cancelled.get()||closed)throw new InterruptedIOException();
          int percent=(int)(100*n/asset.size);
          if(percent!=last[0]){last[0]=percent;a.runOnUiThread(()->{if(dialog.isShowing())dialog.setMessage(percent+"%");});}
        });
        verify(f,r.tag,asset.digest);
        a.runOnUiThread(()->{
          if(cancelled.get()||closed){f.delete();return;}
          p.edit().putString("cached_tag",r.tag).putString("cached_apk",f.getName()).putString("cached_digest",asset.digest)
            .putLong("cached_at",System.currentTimeMillis()).apply();
          dialog.dismiss();downloading=null;if(front)options();
        });
      }catch(Exception e){f.delete();a.runOnUiThread(()->{if(!closed&&!cancelled.get()){dialog.dismiss();downloading=null;error(e);}});}
    });
  }
  void install(){
    File f=cached();if(f==null||closed)return;
    if(((MainActivity)a).updateBusy()){notifyUser("请等待电视任务完成");return;}
    if(!a.getPackageManager().canRequestPackageInstalls()){
      try{a.startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())),3201);}
      catch(RuntimeException e){error(e);}return;
    }
    worker.execute(()->{
      try{
        verify(f,p.getString("cached_tag",""),p.getString("cached_digest",""));
        a.runOnUiThread(()->{
          if(closed||!front||!f.equals(cached())||((MainActivity)a).updateBusy())return;
          try{a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://"+UpdateProvider.AUTH+"/"+f.getName()),UpdateProvider.MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){error(e);}
        });
      }catch(Exception e){f.delete();a.runOnUiThread(()->error(e));}
    });
  }
}
