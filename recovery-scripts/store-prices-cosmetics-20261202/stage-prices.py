from pathlib import Path
import yaml,re,json,copy,collections,html
W=Path(__file__).parent;B=W/'live-before';S=W/'staging';S.mkdir(exist_ok=True)
doc=Path('G:/BMS-Claude/handoff/CODEX-ALL-PRICES-AND-COSMETICS.md').read_text(encoding='utf-8-sig')
catalog=[];section='';kind='cosmetic'
for line in doc.splitlines():
 if line.startswith('## 1.2'):kind='pet'
 if line.startswith('## 1.3'):kind='name'
 if line.startswith('### '):section=line[4:].split('(')[0].split(',')[0].strip()
 if not line.startswith('| `'):continue
 cells=[x.strip() for x in line.strip('|').split('|')]
 if kind in ('cosmetic','pet') and len(cells)==6 and re.fullmatch(r'\d+',cells[2]) and re.fullmatch(r'\*\*\d+\*\*',cells[3]):
  cid=cells[0].strip('`');taka=int(cells[2]);price=int(cells[3].strip('*'));assert price==2*taka
  catalog.append(dict(kind=kind,section=section,id=cid,name=cells[1],taka=taka,shards=price))
 elif kind=='name' and len(cells)==5 and cells[0] in ('`tags:`','`name-colors:`'):
  taka=int(cells[3]);price=int(cells[4].strip('*'));assert price==2*taka
  catalog.append(dict(kind='tag' if cells[0]=='`tags:`' else 'color',section='Name Tags' if cells[0]=='`tags:`' else 'Name Colors',id=cells[1].strip('`'),name=cells[2],taka=taka,shards=price))
assert collections.Counter(x['kind'] for x in catalog)=={'cosmetic':145,'pet':115,'tag':18,'color':24},collections.Counter(x['kind'] for x in catalog)
lookup={x['id']:x for x in catalog if x['kind'] in ('cosmetic','pet')};found=collections.defaultdict(list);changes=[];all_before={};all_expected={}
combat=set('pet_end_scuttler_pet pet_end_seeker_pet pet_ender_hammerhead_pet pet_ender_ripper_pet pet_ender_slime_pet pet_ender_witch_pet pet_void_beholder_pet'.split())
ability=set('pet_lizard_aqua pet_basilisk_wild pet_basilisk_snowstorm pet_horse_glacial pet_horse_magma pet_lizard_lava pet_basilisk_obsidian pet_horncrier_crimsonwood pet_ogres_prisoner_fiery pet_frog_green pet_frog_permafrost pet_frog_royal pet_terravore_drake_mount pet_celestial_thunderlord_mount pet_flarewing_dragon_mount pet_skywhisper_wyvern_mount'.split())
def change_price_text(s,price):
 s=re.sub(r'\d[\d,]*(?=\s+Shards\b)',str(price),s)
 return re.sub(r'(\bpicurrency take %player_name% shard )\d+',lambda m:m[1]+str(price),s)
def recurse(x,price):
 if isinstance(x,str):return change_price_text(x,price)
 if isinstance(x,list):return [recurse(v,price) for v in x]
 if isinstance(x,dict):return {k:recurse(v,price) for k,v in x.items()}
 return x
def child(node,key):return next(v for k,v in node.value if k.value==key)
def scalar_edits(oldnode,expected,edits):
 if isinstance(oldnode,yaml.ScalarNode):
  val=yaml.safe_load(oldnode.value) if oldnode.tag.endswith((':int',':bool')) else oldnode.value
  if val!=expected:
   edits.append((oldnode.start_mark.index,oldnode.end_mark.index,json.dumps(expected,ensure_ascii=False)))
 elif isinstance(oldnode,yaml.MappingNode):
  for k,v in oldnode.value:scalar_edits(v,expected[k.value],edits)
 else:
  if len(oldnode.value)==len(expected):
   for n,x in zip(oldnode.value,expected):scalar_edits(n,x,edits)
  else:
   indent=oldnode.start_mark.column
   # The sequence begins at the first dash; keep the existing indentation before it.
   text=('\n'+' '*indent).join('- '+json.dumps(v,ensure_ascii=False) for v in expected)+'\n'
   # End mark points to the next mapping key, whose indentation is already in the source.
   tail=' '*oldnode.end_mark.column
   edits.append((oldnode.start_mark.index,oldnode.end_mark.index,text+tail))
def save(f,raw,expected):
 actual=yaml.safe_load(raw);assert actual==expected,('YAML unexpected structural change',str(f))
 dest=S/f.relative_to(B);dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(raw.encode('utf-8'))
 changes.append(str(f.relative_to(B)).replace('\\','/'))
def write_changed(f,raw,expected):
 original=yaml.safe_load(raw)
 if original==expected:return
 edits=[];scalar_edits(yaml.compose(raw),expected,edits)
 for a,b,s in sorted(edits,reverse=True):raw=raw[:a]+s+raw[b:]
 save(f,raw,expected)
for f in (B/'plugins/PixelProfiler/shops').rglob('*.yml'):
 raw=f.read_bytes().decode('utf-8-sig');data=yaml.safe_load(raw)
 if not isinstance(data,dict) or not isinstance(data.get('items'),dict):continue
 expected=copy.deepcopy(data)
 for cid,item in data['items'].items():
  if cid not in lookup:continue
  row=lookup[cid];price=row['shards'];new=recurse(item,price)
  req=new['left_click_requirement']['requirements']['has_shards'];oldprice=item['left_click_requirement']['requirements']['has_shards']['output']
  req['output']=str(price) if isinstance(req['output'],str) else price
  mark='&c&lCOMBAT PET' if cid in combat else '&d&lSPECIAL ABILITY' if cid in ability else None
  if mark:new['lore']=[mark]+[x for x in new.get('lore',[]) if x!=mark]
  expected['items'][cid]=new
  assert sum('picurrency take %player_name% shard '+str(price) in s for s in new['left_click_commands'])==1,(cid,f)
  found[cid].append({'file':str(f.relative_to(B)).replace('\\','/'),'old_shards':int(oldprice),'new_shards':price,'status':'already right' if item==new else 'changed','price_status':'already right' if int(oldprice)==price else 'changed'})
 all_before[str(f.relative_to(B))]=data;all_expected[str(f.relative_to(B))]=expected
 write_changed(f,raw,expected)
for cid in lookup:assert cid in found,('Missing product',cid)
# Name cosmetics: edit only the price scalar, leaving formats, ids and permissions intact.
f=B/'plugins/BMSNameTags/config.yml';raw=f.read_bytes().decode('utf-8-sig');data=yaml.safe_load(raw);expected=copy.deepcopy(data)
for row in catalog:
 if row['kind'] not in ('tag','color'):continue
 sec='tags' if row['kind']=='tag' else 'name-colors';assert row['id'] in data[sec],('Missing name cosmetic',sec,row['id'])
 old=data[sec][row['id']]['price'];expected[sec][row['id']]['price']=row['shards'];found[row['kind']+':'+row['id']]=[dict(file='plugins/BMSNameTags/config.yml',old_shards=old,new_shards=row['shards'],status='already right' if old==row['shards'] else 'changed',price_status='already right' if old==row['shards'] else 'changed')]
write_changed(f,raw,expected)
# Hub price descriptions only. Preserve all other controls and labels.
hubs={
 'market/premiums/cosmetics.yml':{'hats':'200 to 400','backpacks':'200 to 500','wings':'400 to 600','offhand':'200 to 500','balloons':'300 to 600'},
 'market/premiums/pet.yml':{'companions':'300 to 1,500','ground':'500 to 1,500','water':'800','flying':'900 to 2,000'},
 'market/premiums.yml':{'pets_category':'300 to 2,000','cosmetics_category':'200 to 600'}}
for rel,items in hubs.items():
 f=B/'plugins/PixelProfiler/shops'/rel;raw=f.read_bytes().decode('utf-8-sig');data=yaml.safe_load(raw);expected=copy.deepcopy(data)
 for cid,price in items.items():
  for i,s in enumerate(expected['items'][cid]['lore']):
   if ('price per' in s.lower() or 'cosmetics:' in s.lower()) and 'Shards' in s:
    expected['items'][cid]['lore'][i]=re.sub(r'\d[\d,]*(?:\s*[-–]\s*\d[\d,]*)?(?=\s+Shards)',price,s)
   elif cid=='pets_category' and 'Shards (' in s:expected['items'][cid]['lore'][i]=re.sub(r'Shards \([^)]*\)','Shards ('+price+')',s)
 write_changed(f,raw,expected)
f=B/'plugins/PixelProfiler/shops/market/premiums/tag_hub.yml';raw=f.read_bytes().decode('utf-8-sig');data=yaml.safe_load(raw);expected=copy.deepcopy(data)
expected['items']['name_tags']['lore']=[('&718 tags &8— &b200 Shards each' if 'Shards' in s else s) for s in expected['items']['name_tags']['lore']]
expected['items']['name_colors']['lore']=[(re.sub('50 Shards','100 Shards',s) if 'solid colors' in s else s) for s in expected['items']['name_colors']['lore']]
write_changed(f,raw,expected)
report={'conversion':'1 taka = 2 Shards; input Shards column is already doubled','catalog':catalog,'occurrences':dict(found),'changed_files':changes,'unique_products':len(catalog),'shop_occurrences':sum(len(v) for k,v in found.items() if not k.startswith(('tag:','color:'))),'price_changed_unique':sum(any(x['price_status']=='changed' for x in found[(r['kind']+':' if r['kind'] in ('tag','color') else '')+r['id']]) for r in catalog)}
(W/'price-audit.json').write_text(json.dumps(report,ensure_ascii=False,indent=2))
print('Staged',len(changes),'files;',len(catalog),'unique products;',report['shop_occurrences'],'shop entries;',report['price_changed_unique'],'unique prices changed',flush=True)
