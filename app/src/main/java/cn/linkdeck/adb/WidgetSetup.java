package cn.linkdeck.adb;
import android.app.*;
import android.appwidget.*;
import android.os.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import org.json.*;
import java.util.*;

public final class WidgetSetup extends Activity {
  LinearLayout panel;
  int dp(int x){return Math.round(getResources().getDisplayMetrics().density*x);}
  TextView label(String s,int size,int color){
    TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
    v.setPadding(0,dp(12),0,dp(6));panel.addView(v);return v;
  }
  Spinner field(String title,String[] names,int selected){
    label(title,14,0xff345862);
    Spinner v=new Spinner(this,Spinner.MODE_DIALOG);v.setPrompt(title);
    ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,names);
    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
    v.setAdapter(adapter);v.setSelection(Math.max(0,Math.min(names.length-1,selected)));
    panel.addView(v,new LinearLayout.LayoutParams(-1,dp(46)));return v;
  }
  void hint(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
  public void onCreate(Bundle state){
    setTheme(android.R.style.Theme_Material_Light_NoActionBar);super.onCreate(state);
    setResult(RESULT_CANCELED);
    int id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);
    if(id<=0){finish();return;}
    int t=RemoteWidget.type(this,id);
    if(id<=0||t<0){finish();return;}
    ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xffedf5f5);
    panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
    panel.setPadding(dp(22),dp(32),dp(22),dp(48));scroll.addView(panel);setContentView(scroll);
    scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;});
    label("轻连   /   "+new String[]{"迷你","标准","完整"}[t]+"遥控",24,0xff123343).setTypeface(Typeface.DEFAULT_BOLD);
    SharedPreferences p=RemoteWidget.prefs(this,id),main=getSharedPreferences("linkdeck",0);
    ConnectionService.Session live=ConnectionService.session;
    final ConnectionService.Session s=live!=null&&live.client.isConnected()?live:null;
    String current=RemoteWidget.endpoint(s);
    String saved=p.getString("tv","");
    List<String> tvs=new ArrayList<>(),labels=new ArrayList<>();
    if(s!=null){tvs.add(current);labels.add(s.name+" · "+current);}
    if(!saved.isEmpty()&&!tvs.contains(saved)){tvs.add(saved);labels.add(p.getString("label",saved)+" · 已绑定");}
    String last=main.getString("host","")+":"+main.getString("port","5555");
    boolean known=main.getBoolean("resume_connection",false)&&!main.getString("resume_identity","").isEmpty()&&!last.startsWith(":");
    if(known&&!tvs.contains(last)){tvs.add(last);labels.add("上次连接 · "+last);}
    tvs.add("");labels.add("仅红外，无网络目标");
    Spinner tv=field("绑定电视",labels.toArray(new String[0]),p.contains("tv")?tvs.indexOf(saved):0);
    label("如需绑定另一台电视，请先在轻连连接它，再打开此设置。每个组件独立保存。",13,0xff506972);
    Spinner mode=field("遥控方式",new String[]{"智能 · 网络优先，离线用红外","仅网络","仅红外"},p.getInt("mode",s==null&&!known?2:0));
    String choice=main.getString("ir_profile","");
    List<String> irs=new ArrayList<>();irs.add("");
    if(!choice.isEmpty())irs.add(choice);
    String oldIr=p.getString("ir","");
    if(!irs.contains(oldIr))irs.add(oldIr);
    List<String> lines=new ArrayList<>();lines.add("不使用红外");
    for(int k=1;k<irs.size();k++){
      String value=irs.get(k),title="自定义码型";
      if(value.startsWith("catalog:"))try{IrCatalog.Entry e=new IrCatalog(getAssets()).find(value.substring(8));title=e.brand+" "+e.model;}catch(Exception ignored){}
      if("trial".equals(value))title="创维试用码";
      lines.add((value.equals(choice)?"当前 · ":"已绑定 · ")+title);
    }
    Spinner ir=field("红外码型",lines.toArray(new String[0]),irs.indexOf(p.getString("ir",choice)));
    label("红外需手机支持并对准电视，可能同时控制附近同码型设备。请先在轻连遥控页匹配码型。",13,0xff506972);
    Spinner palette=field("面板颜色",new String[]{"深海青","云白"},p.getBoolean("light",false)?1:0);
    Spinner alpha=field("背景不透明度",new String[]{"66%","85%","100%"},p.getInt("alpha",1));
    List<String> pkgs=new ArrayList<>(),names=new ArrayList<>();pkgs.add("");names.add("不设置");
    if(t==2&&s!=null){
      String catalog=current+":"+s.properties.get("ro.serialno")+":"+s.properties.get("ro.build.fingerprint");
      JSONObject cached=new AppCatalog(this).cachedLabels(catalog);
      for(String pkg:new TreeSet<>(main.getStringSet("favorites:"+AppCatalog.digest(catalog),Collections.emptySet()))){
        JSONObject item=cached==null?null:cached.optJSONObject(pkg);
        pkgs.add(pkg);names.add(item==null?pkg:item.optString("name",pkg));
      }
    }
    if(t==2)for(int k=14;k<=15;k++){
      String pkg=p.getString("app"+k,"");
      if(!pkgs.contains(pkg)&&(!saved.equals(current)||RemoteWidget.matches(p,s))){
        pkgs.add(pkg);names.add(p.getString("name"+k,pkg));
      }
    }
    Spinner[] shortcuts=new Spinner[2];
    if(t==2){
      label("在轻连应用页收藏电视应用，再选择快捷键。启动应用需要网络连接。",13,0xff506972);
      for(int k=0;k<2;k++)shortcuts[k]=field("快捷应用 "+(k+1),names.toArray(new String[0]),pkgs.indexOf(p.getString("app"+(14+k),"")));
    }
    Button save=new Button(this);save.setText("保存到桌面");save.setTextColor(Color.WHITE);save.setBackgroundColor(0xff11655f);
    panel.addView(save,new LinearLayout.LayoutParams(-1,dp(52)));
    save.setOnClickListener(v->{
      String host=tvs.get(tv.getSelectedItemPosition()),profile=irs.get(ir.getSelectedItemPosition());
      int route=mode.getSelectedItemPosition();
      if(route!=2&&host.isEmpty()){hint("请先在轻连连接目标电视，或改选仅红外");return;}
      if(route==2&&profile.isEmpty()){hint("请先在遥控页选择红外码型");return;}
      boolean useLive=s!=null&&host.equals(current);
      if(useLive&&(ConnectionService.session!=s||!s.client.isConnected())){hint("连接已变化，请重新打开组件设置");return;}
      String identity=useLive?WidgetPolicy.identity(s.properties):p.getString("identity","");
      if(!useLive&&known&&host.equals(last)&&!host.equals(saved))identity=main.getString("resume_identity","");
      if(route!=2&&identity.isEmpty()){hint("电视未提供可核对的身份信息");return;}
      SharedPreferences.Editor ed=p.edit().putInt("mode",route).putString("tv",host)
        .putString("identity",identity).putString("ir",profile)
        .putString("label",route==2?"轻连":useLive?s.name:host.equals(saved)?p.getString("label","轻连"):"上次连接")
        .putBoolean("light",palette.getSelectedItemPosition()==1).putInt("alpha",alpha.getSelectedItemPosition())
        .putLong("revision",System.nanoTime());
      if(t==2)for(int k=0;k<2;k++){
        int i=shortcuts[k].getSelectedItemPosition();
        if(i>0&&!useLive&&!pkgs.get(i).equals(p.getString("app"+(14+k),""))){hint("仅能为当前已连接电视添加快捷应用");return;}
        ed.putString("app"+(14+k),pkgs.get(i)).putString("name"+(14+k),i==0?"＋ 快捷应用":names.get(i));
      }
      ed.apply();RemoteWidget.draw(this,id,t);
      setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));finish();
    });
  }
}
