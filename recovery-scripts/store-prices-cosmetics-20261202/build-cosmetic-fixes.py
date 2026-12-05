from pathlib import Path
import json,copy,zipfile,hashlib,subprocess,yaml
W=Path(__file__).parent;B=W/'cosmetic-before';O=W/'cosmetic-staging';O.mkdir(exist_ok=True)
plan=json.loads((W/'cosmetic-model-plan.json').read_text());report={};assets={}
for cid,row in plan.items():
 src=B/row['source'].lstrip('/');data=json.loads(src.read_bytes());old=copy.deepcopy(data)
 if cid=='spike_lord_wings_fp':row['translation']=list(data['display']['head']['translation']);row['translation'][1]-=9.6
 data['display']['head']['translation']=row['translation']
 if row['scale'] is not None:data['display']['head']['scale']=row['scale']
 a=copy.deepcopy(old);b=copy.deepcopy(data);del a['display']['head'];del b['display']['head'];assert a==b
 assert old['display']['head'].get('rotation')==data['display']['head'].get('rotation')
 dest=O/row['source'].lstrip('/');dest.parent.mkdir(parents=True,exist_ok=True);dest.write_text(json.dumps(data,separators=(',',':'),ensure_ascii=False))
 assets[row['asset']]=data['display']['head'];report[cid]={'source':row['source'],'old_head':old['display']['head'],'new_head':data['display']['head']}
# Keep both full packs intact. Change only display.head in the targeted model entries.
for profile in ('backend','proxy'):
 src=B/(profile+'-full.zip');dest=O/(profile+'-full.zip');changed=[]
 with zipfile.ZipFile(src) as a,zipfile.ZipFile(dest,'w') as b:
  for info in a.infolist():
   blob=a.read(info);asset=next((s for s in assets if info.filename==s or info.filename.endswith('/'+s)),None)
   if asset:
    obj=json.loads(blob);original=copy.deepcopy(obj);obj['display']['head']=assets[asset]
    aa=copy.deepcopy(obj);bb=copy.deepcopy(original);del aa['display']['head'];del bb['display']['head'];assert aa==bb
    blob=json.dumps(obj,separators=(',',':'),ensure_ascii=False).encode();changed.append(info.filename)
   b.writestr(info,blob)
 with zipfile.ZipFile(src) as a,zipfile.ZipFile(dest) as b:
  assert b.testzip() is None and a.namelist()==b.namelist()
  for n in a.namelist():
   if n not in changed:assert a.read(n)==b.read(n),n
 assert len(changed)>=len(assets),(profile,changed)
 report[profile]={'file':str(dest),'bytes':dest.stat().st_size,'sha1':hashlib.sha1(dest.read_bytes()).hexdigest(),'changed_entries':changed,'all_other_entry_bytes_identical':True,'entry_names_and_order_unchanged':True}
# Native HMC balloon location; all other cosmetics and permission/slot fields stay intact.
n='plugins/HMCCosmetics/cosmetics/bms_yungwilder_halloween.yml';source=(W/'live-before'/n).read_bytes().decode('utf-8-sig');before=yaml.safe_load(source);after=copy.deepcopy(before);after['yw_summoning_circle']['balloon-offset']={'x':0,'y':2.8,'z':0};assert after['yw_summoning_circle']['show-lead'] is False
node=yaml.compose(source);item=next(v for k,v in node.value if k.value=='yw_summoning_circle');off=next(v for k,v in item.value if k.value=='balloon-offset')
replacement='x: 0\n    y: 2.8\n    z: 0\n'+' '*off.end_mark.column
raw=source[:off.start_mark.index]+replacement+source[off.end_mark.index:];assert yaml.safe_load(raw)==after
dest=O/n;dest.parent.mkdir(parents=True,exist_ok=True);dest.write_text(raw,encoding='utf-8')
report['summoning_circle']={'offset_before':before['yw_summoning_circle']['balloon-offset'],'offset_after':after['yw_summoning_circle']['balloon-offset'],'scale':'1.6 via native ActiveModel.setScale; blueprint, UVs, bones, hitbox and animation unchanged','pitch':'locked to 0 for circle only'}
# Rebuild only the renderer classes and preserve every other class/resource in the live jar.
old=Path('G:/BMS_Dungeon_Install_26_2_2026_10_30/premium_all_22_20261202');r=W/'wing-plugin';r.mkdir(exist_ok=True);src=r/'AnimatedWings.java';text=(old/'AnimatedWings.java').read_text()
text=text.replace('import dev.lone.itemsadder.api.CustomEntity;','import dev.lone.itemsadder.api.CustomEntity;\nimport com.ticxo.modelengine.api.ModelEngineAPI;')
needle='            var c=user.getCosmetics().stream()';assert needle in text;text=text.replace(needle,'            updateCircle(p,user);\n'+needle)
needle='Location at=p.getLocation().clone();at.setPitch(0);';assert needle in text
text=text.replace(needle,'Location at=p.getLocation().clone();at.setYaw(p.getBodyYaw());at.setPitch(0);\n            at.add(0,p.isSneaking()?0.85:1.1,0);at.subtract(at.getDirection().multiply(0.12));')
helper='''    void updateCircle(Player p,com.hibiscusmc.hmccosmetics.user.CosmeticUser user){
        var circle=user.getCosmetics().stream().filter(c->c.getId().equals("yw_summoning_circle")).findFirst().orElse(null);
        if(circle==null||!p.hasPermission(circle.getPermission())||user.getBalloonManager()==null)return;
        Entity base=user.getBalloonManager().getModelEntity();if(base==null||!base.isValid())return;
        var modeled=ModelEngineAPI.getModeledEntity(base.getUniqueId());if(modeled==null)return;
        modeled.getModel("bms_yw_summon_circle_red").ifPresent(model->{
            if(Math.abs(model.getScale().x()-1.6)>0.001)model.setScale(1.6);
            model.setLockPitch(true);model.setLockedXHeadRot(0);
        });
    }
'''
text=text.replace('    void audit(CommandSender sender){',helper+'    void audit(CommandSender sender){');src.write_text(text,encoding='utf-8')
args=[json.loads(s) for s in (old/'compile.args').read_text().splitlines()];cp=args[args.index('-cp')+1]
subprocess.run(['C:/Program Files/Java/jdk-25.0.2/bin/javac.exe','-encoding','UTF-8','-cp',cp,'-d',str(r/'classes'),str(src)],check=True)
jar=O/'plugins/BMSRankUtilities.jar';jar.parent.mkdir(exist_ok=True)
patched={f.relative_to(r/'classes').as_posix():f.read_bytes() for f in (r/'classes').rglob('*.class')}
with zipfile.ZipFile(W/'live-before/plugins/BMSRankUtilities.jar') as a,zipfile.ZipFile(jar,'w',zipfile.ZIP_DEFLATED) as b:
 for info in a.infolist():
  data=patched.get(info.filename,a.read(info))
  if info.filename=='plugin.yml':cfg=yaml.safe_load(data);cfg['version']='1.7.6-cosmetic-placement';data=yaml.safe_dump(cfg,sort_keys=False).encode()
  b.writestr(info,data)
with zipfile.ZipFile(W/'live-before/plugins/BMSRankUtilities.jar') as a,zipfile.ZipFile(jar) as b:
 assert a.namelist()==b.namelist()
 for n in a.namelist():
  if n not in patched and n!='plugin.yml':assert a.read(n)==b.read(n)
report['wing_renderer']={'height_offset':1.1,'sneaking_height_offset':0.85,'back_offset':0.12,'yaw':'player body yaw','patched_classes':list(patched),'all_other_classes_identical':True}
(W/'cosmetic-build-validation.json').write_text(json.dumps(report,indent=2));print('Built 9 source models, both complete ZIPs, HMC circle config and isolated renderer update.',flush=True)
