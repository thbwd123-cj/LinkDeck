package cn.linkdeck.adb;
final class WidgetPolicy {
  static final int OFF=0, NETWORK=1, IR=2;
  static final int[] CODES={26,164,25,24,19,20,21,22,23,3,4,82};
  static final String[] NAMES={"POWER","MUTE","VOL_DOWN","VOL_UP","UP","DOWN","LEFT","RIGHT","OK","HOME","BACK","MENU"};
  static final String[] LABELS={"电源","静音","音量减","音量加","向上","向下","向左","向右","确定","主页","返回","菜单"};
  static int route(int mode,boolean connected,boolean same,boolean profile,boolean launch){
    if(connected&&!same&&mode!=IR)return OFF;
    if(connected&&same&&mode!=IR)return NETWORK;
    return mode!=NETWORK&&profile&&!launch?IR:OFF;
  }
  static boolean fresh(long elapsed){return elapsed>=0&&elapsed<=1800;}
  static boolean powerAllowed(long previous,long now){return previous==0||now-previous>=1800;}
  static String identity(java.util.Map<String,String> p){
    String serial=p.get("ro.serialno");
    if(serial!=null&&!serial.trim().isEmpty()&&!serial.matches("0+")&&!serial.equalsIgnoreCase("unknown")&&!serial.equalsIgnoreCase("null"))
      return KeepalivePlan.digest("serial:"+serial);
    StringBuilder b=new StringBuilder();
    for(String k:new String[]{"ro.product.model","ro.product.manufacturer","ro.product.device"}){
      String v=p.get(k);
      if(v!=null&&!v.trim().isEmpty())b.append(k).append('=').append(v).append('\n');
    }
    return b.length()==0?"":KeepalivePlan.digest(b.toString());
  }
}
