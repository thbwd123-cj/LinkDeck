package cn.linkdeck.adb;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.net.DhcpInfo;
import java.net.Inet4Address;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** User-initiated traditional ADB scan on the phone's current Wi-Fi IPv4 segment. */
public final class LegacySubnetScanner {
  public interface Found {void onFound(String host);}
  public interface Scope {void onScope(String scope);default void progress(int n,int total){}}
  public static final class Result {
    public final List<String> hosts;
    public final int checked,total;
    public final String scope;
    Result(List<String> hosts,int checked,int total,String scope){this.hosts=hosts;this.checked=checked;this.total=total;this.scope=scope;}
  }
  private LegacySubnetScanner() {}
  /**
   * Per-host connect budget. 350ms missed slow TVs (Wi-Fi power-save wake,
   * standby resume); 800ms with a wider pool keeps a full /24 near 5s.
   */
  static final int CONNECT_TIMEOUT_MS=1250;
  private static boolean adb(String host,Network wifi){
    return reachable(host,5555,CONNECT_TIMEOUT_MS,wifi);
  }
  private static boolean reachable(String host,int port,int timeoutMs,Network wifi){
    try(Socket socket=wifi.getSocketFactory().createSocket()){
      // Route through physical Wi-Fi, never through the phone's VPN default.
      socket.connect(new InetSocketAddress(host,port),timeoutMs);
      return true;
    }
    // Never retry through the default route: a VPN can synthesize successful
    // TCP connects for unrelated LAN addresses and flood the candidate list.
    catch(Exception ignored){return false;}
  }
  private static final class Route {
    final Network network;final byte[] ip;final int prefix;
    Route(Network network,byte[] ip,int prefix){this.network=network;this.ip=ip;this.prefix=prefix;}
  }
  /** Physical Wi-Fi route matching the DHCP address, or null when unknown. */
  private static Route wifiRoute(Context context){
    ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
    if(cm==null)return null;
    WifiManager wm=(WifiManager)context.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    byte[] actualIp=null;int actualPrefix=-1;
    if(wm!=null){
      try{
        DhcpInfo info=wm.getDhcpInfo();
        if(info!=null){byte[] ip=WifiIpv4.address(info.ipAddress);
          if(WifiIpv4.usable(ip)){actualIp=ip;actualPrefix=WifiIpv4.prefix(info.netmask);}
        }
        if(actualIp==null&&wm.getConnectionInfo()!=null){
          byte[] ip=WifiIpv4.address(wm.getConnectionInfo().getIpAddress());
          if(WifiIpv4.usable(ip))actualIp=ip;
        }
      }catch(SecurityException ignored){}
    }
    byte[] fallbackIp=null;int fallbackPrefix=-1;Network fallbackNetwork=null;
    for(Network network:cm.getAllNetworks()){
      NetworkCapabilities capability=cm.getNetworkCapabilities(network);
      if(capability==null||!capability.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
          ||capability.hasTransport(NetworkCapabilities.TRANSPORT_VPN))continue;
      LinkProperties properties=cm.getLinkProperties(network);if(properties==null)continue;
      for(LinkAddress address:properties.getLinkAddresses()){
        if(!(address.getAddress() instanceof Inet4Address))continue;
        byte[] ip=address.getAddress().getAddress();
        if(!WifiIpv4.usable(ip))continue;
        if(actualIp!=null&&!Arrays.equals(ip,actualIp))continue;
        if(address.getPrefixLength()<16||address.getPrefixLength()>30)continue;
        fallbackIp=ip;fallbackPrefix=address.getPrefixLength();fallbackNetwork=network;break;
      }
      if(fallbackIp!=null)break;
    }
    byte[] ip=actualIp!=null?actualIp:fallbackIp;
    int prefix=fallbackIp!=null?fallbackPrefix:actualPrefix;
    if(ip==null||prefix<16||prefix>30||fallbackNetwork==null)return null;
    return new Route(fallbackNetwork,ip,prefix);
  }
  /**
   * TCP reachability of one known endpoint over physical Wi-Fi.
   * TRUE online, FALSE offline, null when no Wi-Fi route is known.
   */
  public static Boolean probe(Context context,String host,int port,int timeoutMs){
    Route route=wifiRoute(context);
    if(route==null)return null;
    return reachable(host,port,timeoutMs,route.network);
  }
  public static Result scan(Context context,AtomicBoolean cancelled,String preferredHost,Found listener)throws Exception{
    return scan(context,cancelled,preferredHost,listener,scope->{});
  }
  public static Result scan(Context context,AtomicBoolean cancelled,String preferredHost,Found listener,Scope onScope)throws Exception{
    Route route0=wifiRoute(context);
    if(route0==null)
      throw new IllegalStateException("无法确定实体 Wi-Fi 的 IPv4 路由，请检查 Wi-Fi 网络或手动连接。");
    List<String> hosts=SubnetAddresses.around(route0.ip,route0.prefix);
    Network wifi=route0.network;
    String scope=WifiIpv4.display(route0.ip)+"/"+SubnetAddresses.effectivePrefix(route0.ip,route0.prefix);
    onScope.onScope(scope);
    String preferred=preferredHost==null?"":preferredHost.trim();
    if(hosts.remove(preferred))hosts.add(0,preferred);
    final Network route=wifi;
    ExecutorService pool=Executors.newFixedThreadPool(48);
    ExecutorCompletionService<String> completions=new ExecutorCompletionService<>(pool);
    List<Future<String>> tasks=new ArrayList<>();
    List<String> found=new ArrayList<>();int checked=0;
    try{
      for(String host:hosts){
        if(cancelled.get())break;
        tasks.add(completions.submit((Callable<String>)()->cancelled.get()?null:adb(host,route)?host:null));
      }
      long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(21);
      for(int i=0;i<tasks.size()&&!cancelled.get();i++){
        long remain=deadline-System.nanoTime();if(remain<=0)break;
        Future<String> completed=completions.poll(Math.min(remain,TimeUnit.MILLISECONDS.toNanos(150)),TimeUnit.NANOSECONDS);
        if(completed==null){i--;continue;}
        if(cancelled.get())break;
        checked++;if(checked%12==0)onScope.progress(checked,tasks.size());
        String candidate=completed.get();if(candidate!=null){found.add(candidate);listener.onFound(candidate);}
      }
      return new Result(found,checked,tasks.size(),scope);
    }finally{
      cancelled.set(true);
      for(Future<String> task:tasks)task.cancel(true);
      pool.shutdownNow();
    }
  }
}
