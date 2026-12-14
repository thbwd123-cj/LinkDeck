package cn.linkdeck.adb;

import java.io.*;
import java.util.UUID;

/** Write beside the destination. Only a checked, complete file may replace it. */
final class SafeUpload {
  interface Remote {
    long send(String temporary) throws Exception;
    String shell(String command) throws Exception;
  }

  static void put(Remote device,String path,long expected) throws Exception {
    int slash=path.lastIndexOf('/');
    String name=path.substring(slash+1);
    if(!path.startsWith("/") || name.isEmpty() || name.equals(".") || name.equals("..")
        || path.indexOf(0)>=0) throw new IOException("无效文件名");
    String temp=path.substring(0,slash+1)+".linkdeck-"+UUID.randomUUID()+".part";
    String src=AdbClient.quote(temp), dst=AdbClient.quote(path);
    boolean committed=false;
    try {
      long count=device.send(temp);
      if(expected>=0 && expected!=count) throw new IOException("源文件长度变化，已取消替换");
      String actual=device.shell("stat -c %s "+src+" 2>/dev/null || wc -c < "+src);
      if(!Long.toString(count).equals(actual.trim())) throw new IOException("文件大小校验失败，已取消替换");
      try {
        device.shell("[ ! -d "+dst+" ] && mv -f "+src+" "+dst);
        committed=true;
      } catch(Exception e) {
        throw new IOException("未确认文件替换结果，请刷新目录核对",e);
      }
    } finally {
      if(!committed) try { device.shell("rm -f "+src); } catch(Exception ignored) {}
    }
  }
  static long parseSize(String text) {
    try { long n=Long.parseLong(text.trim()); return n<0?-1:n; }
    catch(NumberFormatException invalid) { return -1; }
  }
}
