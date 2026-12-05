from pathlib import Path
import os,sys,re,json,concurrent.futures
W=Path(__file__).parent;sys.path.insert(0,r'C:/Users/Kaiser-Fahim/Documents/Codex/2026-11-06/can-you-access-this-api-key-4/work')
source=Path('G:/CodexWork/encounter-resource-packs-20261201/read-all-configs.py').read_text()
os.environ['BMS_RPG_PANEL_TOKEN']=re.search(r"BMS_RPG_PANEL_TOKEN'\]='([^']+)'",source)[1]
import rpg_panel as p
out=W/'live-before';out.mkdir(parents=True,exist_ok=True)
roots=['/plugins/PixelProfiler/shops','/plugins/HMCCosmetics','/plugins/BMSNameTags','/plugins/GriefPreventionData','/plugins/Essentials','/plugins/BetterRTP','/plugins/PlayerVaults','/plugins/Jobs']
files=[];dirs=roots;errors=[]
def safe_listing(d):
 try:return d,p.listing(d)
 except Exception as e:errors.append((d,str(e)));return d,{}
with concurrent.futures.ThreadPoolExecutor(max_workers=10) as pool:
 while dirs:
  follow=[]
  for d,res in zip(dirs,pool.map(safe_listing,dirs)):
   _,listing=res
   for n,a in listing.items():
    if n.startswith('.') or n.lower() in ['backups','backup','userdata','playerdata','data','users','jobs','economy']:continue
    if a['is_file']:
     if n.endswith(('.yml','.yaml','.json')) and a['size']<2000000:files.append(d+'/'+n)
    else:follow.append(d+'/'+n)
  dirs=follow
 print('Found',len(files),'live configs',flush=True)
 def fetch(n):
  f=out/n.lstrip('/');f.parent.mkdir(parents=True,exist_ok=True);b=p.read(n);f.write_bytes(b);return {'path':n,'bytes':len(b)}
 results=list(pool.map(fetch,files))
(W/'live-manifest.json').write_text(json.dumps(results,indent=2))
print('Backed up',len(results),'files locally; missing directories:',errors,flush=True)
print('Root plugin directories:',list(p.listing('/plugins')),flush=True)
