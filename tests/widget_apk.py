"""Check shipped layouts, classes and provider declarations in the signed APK."""
import subprocess,sys,zipfile,re
from pathlib import Path
tool,apk=sys.argv[1:]
def dump(kind,*args):
 return subprocess.check_output([tool,'dump',kind,apk,*args],text=True)
assert Path(apk).stat().st_size < 5000000
assert zipfile.ZipFile(apk).testzip() is None
badging=dump('badging').splitlines()[0]
print(badging)
for expected in ["name='cn.linkdeck.adb'","versionName='0.22.0'","versionCode='81'"]:assert expected in badging
manifest=dump('xmltree','AndroidManifest.xml')
res=dump('resources')
for size,h,keys in [('mini',1,[0,1,2,3,13]),('standard',2,[10,4,9,2,3,6,8,7,5,13]),('full',4,[12,13,0,4,1,6,8,7,10,5,9,2,11,3,14,15])]:
 assert 'RemoteWidget$'+size.title() in manifest
 info=dump('xmltree','res/xml/wr_'+size+'.xml')
 assert 'cn.linkdeck.adb.WidgetSetup' in info
 for key,num in [('targetCellWidth',4),('targetCellHeight',h)]:
  assert any(key in line and line.endswith(hex(num)) for line in info.splitlines()),info
 layout=dump('xmltree','res/layout/wr_'+size+'.xml')
 ids={int(k):v for v,k in re.findall(r'resource (0x[0-9a-f]+) [^ ]*id/wr_k(\d+)\b',res)}
 assert ids,res[:240]
 assert {k for k,v in ids.items() if '@'+v in layout}==set(keys)
 print(size,len(keys),'controls passed')
for tile in ['Remote','Connect','Power','Mute']:
 assert 'QuickTile$'+tile in manifest
assert manifest.count('android.permission.BIND_QUICK_SETTINGS_TILE')>=4
print("4 quick settings tiles registered")
