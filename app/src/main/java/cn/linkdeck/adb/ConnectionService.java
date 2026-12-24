package cn.linkdeck.adb;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.*;

/** Owns the live transport independently of Activity recreation. No boot auto-start.
 * 0.19.21: the service survives the app being swiped away, sends a heartbeat every
 * 60 s, reconnects by itself when the socket dies, and restarts (START_STICKY) after
 * the system kills the process. An explicit disconnect is the only way to stop it. */
public final class ConnectionService extends Service {
  private static final String STOP = "cn.linkdeck.adb.DISCONNECT";
  private static final String REFRESH = "cn.linkdeck.adb.REFRESH_NOTIFICATION";
  private static final int ID = 41;
  static volatile Session session;
  static volatile boolean backgroundAvailable;
  static volatile String lastStartError;
  private volatile Session owned;
  private static volatile ConnectionService running;
  private volatile boolean destroyed;
  private volatile AdbClient connecting;
  private ScheduledFuture<?> pending;
  private long generation;
  private int failures;
  private android.net.ConnectivityManager cm;
  private android.net.ConnectivityManager.NetworkCallback wifi;
  static boolean retry(){
    ConnectionService owner=running;
    if(owner==null||!owner.resumeWanted())return false;
    owner.schedule(0);return true;
  }
  static boolean managing(){return running!=null&&backgroundAvailable;}
  private synchronized void schedule(long delay){
    if(destroyed||keepalive==null||keepalive.isShutdown())return;
    if(pending!=null)pending.cancel(false);
    long token=++generation;
    pending=keepalive.schedule(()->{
      synchronized(this){if(destroyed||token!=generation)return;pending=null;}
      boolean ok=false;
      try{ok=heartbeat();}catch(RuntimeException ignored){}
      synchronized(this){
        if(destroyed||generation!=token||!resumeWanted())return;
        failures=ok?0:Math.min(failures+1,6);
        schedule(new long[]{60000,5000,15000,30000,60000,120000,300000}[failures]);
      }
    },delay,TimeUnit.MILLISECONDS);
  }
  private void watch(Session item){
    item.client.onLoss=()->{
      if(session==item&&resumeWanted()){
        schedule(1500);
        new Handler(Looper.getMainLooper()).post(()->{
          if(session==item&&resumeWanted()){RemoteWidget.refresh(this);postNotification(item);}
        });
      }
    };
    if(!item.client.isConnected())schedule(1500);
    RemoteWidget.refresh(this);
  }
  private ScheduledExecutorService keepalive;

  static final class Session {
    volatile DeviceCapabilities.Snapshot capabilities;
    final AdbClient client;
    final String host, port, name;
    final Map<String, String> properties;

    Session(
        AdbClient client, String host, String port, String name, Map<String, String> properties) {
      this.client = client;
      this.host = host;
      this.port = port;
      this.name = name;
      this.properties = Collections.unmodifiableMap(new HashMap<>(properties));
    }
  }

  static synchronized boolean attach(
      Context context,
      AdbClient client,
      String host,
      String port,
      String name,
      Map<String, String> properties) {
    Session old = session;
    if (old != null && old.client != client) old.client.close();
    session = new Session(client, host, port, name, properties);
    context
        .getSharedPreferences("linkdeck", 0)
        .edit()
        .putString("resume_identity",WidgetPolicy.identity(properties))
        .putBoolean("resume_connection", true)
        .apply();
    try {
      context.startForegroundService(new Intent(context, ConnectionService.class));
      backgroundAvailable=true;lastStartError=null;return true;
    } catch (SecurityException e) {
      backgroundAvailable=false;lastStartError="缺少前台服务权限或类型不符，系统拒绝启动后台服务。";
      context.getSharedPreferences("linkdeck", 0).edit().putBoolean("resume_connection", false).apply();
      return false; // Keep the live session usable while the activity remains open.
    } catch (IllegalStateException e) {
      backgroundAvailable=false;lastStartError="应用在后台时，系统不允许启动前台服务。";
      context.getSharedPreferences("linkdeck", 0).edit().putBoolean("resume_connection", false).apply();
      return false; // Keep the live session usable while the activity remains open.
    } catch (RuntimeException e) {
      backgroundAvailable=false;lastStartError="后台服务启动失败："+e.getMessage();
      context.getSharedPreferences("linkdeck", 0).edit().putBoolean("resume_connection", false).apply();
      return false; // Keep the live session usable while the activity remains open.
    }
  }

  /** Re-post the foreground notification, e.g. after the user grants the
   * notification permission late. No-op when there is no live session. */
  static void repost(Context context) {
    if (session == null) return;
    try {
      context.startForegroundService(
          new Intent(context, ConnectionService.class).setAction(REFRESH));
    } catch (RuntimeException ignored) {
    }
  }

  static synchronized void disconnect(Context context) {
    QuickControl.cancel();
    context
        .getSharedPreferences("linkdeck", 0)
        .edit()
        .putBoolean("resume_connection", false)
        .apply();
    Session old = session;
    backgroundAvailable=false;session = null;
    if (old != null) old.client.close();
    ConnectionService service=running;
    AdbClient pending=service==null?null:service.connecting;
    if(pending!=null)pending.close();
    RemoteWidget.refresh(context);
    context.stopService(new Intent(context, ConnectionService.class));
  }

  @Override
  public void onCreate() {
    super.onCreate();
    NotificationManager nm = getSystemService(NotificationManager.class);
    NotificationChannel channel =
        new NotificationChannel("connection", "电视连接", NotificationManager.IMPORTANCE_LOW);
    channel.setDescription("保持你主动建立的电视连接，可在通知中断开");
    nm.createNotificationChannel(channel);
  }

  private boolean resumeWanted() {
    return !destroyed&&getSharedPreferences("linkdeck", 0).getBoolean("resume_connection", false);
  }

  private void ensureKeepalive() {
    if (keepalive != null && !keepalive.isShutdown()) return;
    keepalive =
        Executors.newSingleThreadScheduledExecutor(
            r -> {
              Thread t = new Thread(r, "linkdeck-keepalive");
              t.setDaemon(true);
              return t;
            });
    running=this;
    cm=getSystemService(android.net.ConnectivityManager.class);
    wifi=new android.net.ConnectivityManager.NetworkCallback(){
      public void onAvailable(android.net.Network network){if(resumeWanted())schedule(1500);}
    };
    try{cm.registerNetworkCallback(new android.net.NetworkRequest.Builder().addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI).build(),wifi);}
    catch(RuntimeException ignored){wifi=null;}
  }

  private boolean heartbeat(){
    Session s=session;
    if(!resumeWanted())return true;
    if(s!=null&&(s.client.healthyIfIdle(45000)||(s.client.isConnected()&&s.client.hasActiveChannels())))return true;
    if(session!=s||!resumeWanted())return true;
    reconnect(s);
    Session current=session;
    return current!=s&&current!=null&&current.client.isConnected();
  }

  /** Rebuild the connection from the stored prefs and identity, exactly like
   * MainActivity.connect() does. On failure the dead session is kept, so the
   * Activity can still retry; the next heartbeat tick tries again. */
  private void reconnect(Session dead) {
    if (!resumeWanted()) return;
    AdbClient next = null;
    try {
      SharedPreferences prefs = getSharedPreferences("linkdeck", 0);
      String h = prefs.getString("host", "");
      int port;
      try {
        port = Integer.parseInt(prefs.getString("port", "5555"));
      } catch (NumberFormatException e) {
        return;
      }
      if (h.isEmpty() || !resumeWanted()) return;
      String mode = prefs.getString("connect_mode", "legacy");
      boolean secure = KeepalivePlan.needsTls(mode);
      if(dead!=null&&(!dead.host.equals(h)||!dead.port.equals(String.valueOf(port))||dead.client.isSecure()!=secure))return;
      if (secure && prefs.getString(KeepalivePlan.pairedHostKey(h), "").isEmpty()) return;
      next =
          secure
              ? new AdbClient(
                  WirelessAdb.transport(
                      new File(getFilesDir(), "identity"),
                      prefs.getString(KeepalivePlan.tlsPinKey(h), "")))
              : new AdbClient();
      connecting=next;
      AdbIdentity identity = new AdbIdentity(new File(getFilesDir(), "identity"));
      if (!resumeWanted()||session!=dead) {
        next.close();
        return;
      }
      next.connect(h, port, identity, stage -> {});
      if (!resumeWanted()||session!=dead) {
        next.close();
        return;
      }
      String raw = next.shell("getprop").require();
      Map<String, String> props = new HashMap<>();
      for (String l : raw.split("\n")) {
        if (l.startsWith("[") && l.contains("]: [")) {
          int at = l.indexOf("]: [");
          props.put(l.substring(1, at), l.substring(at + 4, l.length() - 1));
        }
      }
      String identityKey=WidgetPolicy.identity(props);
      if(identityKey.isEmpty()||!identityKey.equals(prefs.getString("resume_identity",""))){next.close();return;}
      String name = props.containsKey("ro.product.model") ? props.get("ro.product.model") : h;
      Session fresh = new Session(next, h, String.valueOf(port), name, props);
      synchronized (ConnectionService.class) {
        if (session != dead || !resumeWanted()
            || !h.equals(prefs.getString("host",""))
            || !String.valueOf(port).equals(prefs.getString("port","5555"))
            || !mode.equals(prefs.getString("connect_mode","legacy"))
            || (dead!=null && dead.client.isConnected() && dead.client.hasActiveChannels())) {
          next.close();
          return;
        }
        connecting=null;
        session = fresh;
        owned = fresh;
      }
      if (dead != null) dead.client.close();
      next=null;
      if(!destroyed&&session==fresh)watch(fresh);
      new Handler(Looper.getMainLooper()).post(()->{if(session==fresh&&resumeWanted())postNotification(fresh);});
    } catch (Exception e) {
      if (next != null) next.close();
    }finally{connecting=null;}
  }

  private Notification buildNotification(Session current) {
    Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
    PendingIntent content =
        PendingIntent.getActivity(
            this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    PendingIntent stop =
        PendingIntent.getService(
            this,
            1,
            new Intent(this, ConnectionService.class).setAction(STOP),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    int icon = getResources().getIdentifier("ic_connection", "drawable", getPackageName());
    return new Notification.Builder(this, "connection")
        .setSmallIcon(icon)
        .setContentTitle("轻连 · " + current.name)
        .setContentText((QuickControl.due==0?"":"已设置定时待机 · ")+(current.client.isConnected()?"正在保持电视连接 · ":"正在尝试重连 · ") + current.host + ":" + current.port)
        .setContentIntent(content)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .addAction(new Notification.Action.Builder(icon,"遥控",PendingIntent.getActivity(this,61,new Intent(this,MainActivity.class).setAction("cn.linkdeck.adb.remote").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT)).build())
        .addAction(new Notification.Action.Builder(icon, "断开连接", stop).build())
        .build();
  }

  private void postNotification(Session current) {
    try{if(current==null)postConnectingNotification();else notifyLive(current);}
    catch(RuntimeException e){backgroundAvailable=false;owned=null;lastStartError="系统限制后台连接";stopSelf();}
  }
  private void notifyLive(Session current) {
    Notification notification = buildNotification(current);
    if (Build.VERSION.SDK_INT >= 29)
      startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
    else startForeground(ID, notification);
  }

  private void postConnectingNotification() {
    int icon = getResources().getIdentifier("ic_connection", "drawable", getPackageName());
    Notification notification =
        new Notification.Builder(this, "connection")
            .setSmallIcon(icon)
            .setContentTitle("轻连 · 正在重新连接")
            .setContentText("正在恢复电视连接…")
            .addAction(new Notification.Action.Builder(icon,"断开连接",
                PendingIntent.getService(this,1,new Intent(this,ConnectionService.class).setAction(STOP),
                    PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE)).build())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build();
    if (Build.VERSION.SDK_INT >= 29)
      startForeground(ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
    else startForeground(ID, notification);
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    if (intent != null && STOP.equals(intent.getAction())) {
      disconnect(this);
      stopSelf();
      return START_NOT_STICKY;
    }
    ensureKeepalive();
    Session current = session;
    if (current == null) {
      // The process was killed and the system restarted the service: re-establish
      // from the stored connection, if the user still wants it.
      if (!resumeWanted()) {
        stopSelf();
        return START_NOT_STICKY;
      }
      postNotification(null);schedule(0);return START_STICKY;
    }
    if(owned!=current){
      owned=current;
      failures=0;
      schedule(current.client.isConnected()?60000:0);
      watch(current);
    }
    postNotification(current);
    return START_STICKY;
  }

  @Override
  public void onDestroy() {
    synchronized(this){destroyed=true;if(keepalive!=null)keepalive.shutdownNow();}
    if(running==this)running=null;
    if(wifi!=null)try{cm.unregisterNetworkCallback(wifi);}catch(Exception ignored){}
    AdbClient inFlight=connecting;if(inFlight!=null)inFlight.close();
    synchronized (ConnectionService.class) {
      Session old = owned;
      if (session == old) { backgroundAvailable=false;session = null; if (old != null) old.client.close(); }
    }
    RemoteWidget.refresh(this);
    super.onDestroy();
  }

  @Override
  public IBinder onBind(Intent intent) {
    return null;
  }
}
