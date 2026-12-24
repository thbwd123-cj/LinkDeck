package cn.linkdeck.adb;
import java.util.*;
public final class Widget21Checks {
  static int n;
  static void check(boolean yes){if(!yes)throw new AssertionError(n);n++;}
  public static void main(String[] a)throws Exception{
    check(WidgetPolicy.route(0,true,true,true,false)==1);
    check(WidgetPolicy.route(0,true,false,true,false)==0);
    check(WidgetPolicy.route(0,false,false,true,false)==2);
    check(WidgetPolicy.route(0,false,false,true,true)==0);
    check(WidgetPolicy.route(2,true,true,true,true)==0);
    check(WidgetPolicy.route(2,true,false,true,false)==2);
    check(WidgetPolicy.route(1,false,true,true,false)==0);
    check(WidgetPolicy.route(0,false,false,false,false)==0);
    check(!WidgetPolicy.fresh(1801)&&WidgetPolicy.fresh(1799));
    check(!WidgetPolicy.powerAllowed(100,1899)&&WidgetPolicy.powerAllowed(100,1900));
    HashMap<String,String> p=new HashMap<>();
    check(WidgetPolicy.identity(p).isEmpty());
    p.put("ro.serialno","a");String k=WidgetPolicy.identity(p);
    p.put("ro.serialno","b");check(!k.equals(WidgetPolicy.identity(p)));
    p.put("ro.serialno","unknown");p.put("ro.product.model","Skyworth");check(!WidgetPolicy.identity(p).isEmpty());
    for(String name:WidgetPolicy.NAMES)check(Arrays.asList(IrVerification.REQUIRED).contains(name));
    check(PhoneUpdates.newer("v0.21.0","0.20.0"));
    check(!PhoneUpdates.newer("0.9.0","0.21.0"));
    check(!PhoneUpdates.newer("0.22.0-beta","0.21.0"));
    check(!PhoneUpdates.valid("../unsafe.apk"));
    check(PhoneUpdates.valid(UUID.randomUUID()+".apk"));
    check(SubnetAddresses.around(new byte[]{-64,-88,0,42},23).contains("192.168.1.88"));
    System.out.println("Widget, update and discovery policy passed: "+n);
  }
}
