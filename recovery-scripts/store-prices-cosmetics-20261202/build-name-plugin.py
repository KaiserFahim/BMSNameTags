from pathlib import Path
import shutil,subprocess,zipfile,yaml
W=Path(__file__).parent;old=Path('G:/BMS_Dungeon_Install_26_2_2026_10_30/name_colors_light_20261201');r=W/'name-plugin';r.mkdir(exist_ok=True)
shutil.copytree(old/'src',r/'src',dirs_exist_ok=True)
p=r/'src/bms/nametags/BMSNameTags.java';s=p.read_text(encoding='utf-8')
for a,b in [('aura.price()!=500','aura.price()!=200'),('t.price()==50','t.price()==100'),('auraPrice=500','auraPrice=200'),('solidColors8x50','solidColors8x100')]:
 assert a in s,a;s=s.replace(a,b)
p.write_text(s,encoding='utf-8')
p=r/'src/bms/nametags/CheckoutTests.java';s=p.read_text(encoding='utf-8')
for a,b in [('price=500','price=200'),('a.balance==500','a.balance==800'),('poor.balance=499','poor.balance=199'),('new int[]{50,150}','new int[]{100,150}')]:
 assert a in s,a;s=s.replace(a,b)
p.write_text(s,encoding='utf-8')
args=(old/'compile.args').read_text().replace(str(old).replace('\\','/'),str(r).replace('\\','/'))
(r/'compile.args').write_text(args)
subprocess.run(['C:/Program Files/Java/jdk-25.0.2/bin/javac.exe','@'+str(r/'compile.args')],check=True)
subprocess.run(['C:/Program Files/Java/jdk-25.0.2/bin/java.exe','-cp',str(r/'classes'),'bms.nametags.CheckoutTests'],check=True)
target=W/'staging/plugins/BMSNameTags.jar'
with zipfile.ZipFile(W/'live-before/plugins/BMSNameTags.jar') as a,zipfile.ZipFile(target,'w',zipfile.ZIP_DEFLATED) as z:
 for info in a.infolist():
  if info.is_dir() or info.filename.endswith('.class'):continue
  b=a.read(info)
  if info.filename=='config.yml':b=(W/'staging/plugins/BMSNameTags/config.yml').read_bytes()
  if info.filename=='plugin.yml':
   obj=yaml.safe_load(b);obj['version']='1.2.3-price-sync';b=yaml.safe_dump(obj,sort_keys=False,allow_unicode=True).encode()
  z.writestr(info.filename,b)
 for p in (r/'classes').rglob('*.class'):z.write(p,p.relative_to(r/'classes').as_posix())
print('Built price-audit-only plugin update:',target,flush=True)
