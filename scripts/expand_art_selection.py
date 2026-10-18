#!/usr/bin/env python3
"""Reproducible motif shortlist from cached public museum metadata.
Run the validation/review step before promoting candidates to selection.json.
"""
import json,re,csv,glob,collections,unicodedata
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];D=ROOT/'.tools/expanded-art'
scene=re.compile(r'landscape|sea\b|seascape|mountain|coast|forest|horizon|rocks|cliff|dunes|valley|lake|river|trees|sunset|snow|wood|field|view|sky|cloud|garden|harbour|houses|landskab|skov|bjerg|strand|\bhav\b|udsigt|\bmark\b|træ|klippe|\bsø\b|kyst|solnedgang|vinter|sommer|aften|morgen',re.I)
abstract=re.compile(r'abstract|composition|geometric|cubis|supremat|constructiv|mondrian|kandinsky|malevich|delaunay|doesburg|klee|feininger|lissitzky|kupka|marc\b|macke|hartley|dove\b|münter|munter|vanessa bell|liubov|popova|exter|moholy',re.I)
exclude=re.compile(r'portrait|portræt|familien|battle|biblical|christ\b|saint|madonna|virgin|crucifi|hunt|cattle|cow|sheep|horse|peasant|soldier|allegory|venus|hercules|apollo|nude|nøgen|child|børn|girl|woman|women|man\b|men\b|boy|figures|fisherm|washer|tomb|funeral|cemetery|ruins of|costume|design for|illustration|frontispiece|title page|map of|hunting|dog|bird|blomster|flowers|still life|opstilling|natura morta',re.I)
entries={}
def add(e,requested=False):
 t=e['title'];a=e['artist'];w=e.get('width',0);h=e.get('height',0)
 if not w or not h or min(w,h*16/9)<1920 or not .7<w/h<2.8:return
 if not requested and (exclude.search(t) or not (scene.search(t) or abstract.search(t+' '+a))):return
 e['requestedArtist']=requested;e['bundled']=False
 e['motif']='geometric abstraction / color fields' if abstract.search(t+' '+a) or requested else 'elemental landscape / horizon / architecture'
 e['score']=(1000 if requested else 0)+(80 if abstract.search(t+' '+a) else 0)+(20 if re.search(r'coast|sea\b|mountain|horizon|rocks|cliff|dunes|snow|california|landscape',t,re.I) else 0)+(10 if min(w,h*16/9)>=3840 else 0)
 entries[e['id']]=e
# Preserve all previously reviewed named-artist works and five fallback seeds.
for e in json.loads((ROOT/'backups/expanded-collection-before/selection.json').read_text()):
 e['bundled']=True;e['requestedArtist']=not e['id'].startswith('nga-');e['score']=2000;entries[e['id']]=e
for e in json.loads((ROOT/'backups/artist-curation-before/catalog.json').read_text()):
 if e['id'] not in entries:add(e)
xs=[]
for p in D.glob('smk-paintings-en-*.json'):xs.extend(json.loads(p.read_text())['items'])
for a in ['Kirkeby','Soulages','Bergman']:xs.extend(json.loads((D/f'artist-{a}.json').read_text())['items'])
for a in xs:
 ar='; '.join(a.get('artist',[]));requested=bool(re.search(r'Per Kirkeby|Pierre Soulages|Anna.Eva',ar,re.I))
 if not requested and not a.get('public_domain'):continue
 types=' '.join(x.get('name','') for x in a.get('object_names',[])).lower()
 if requested and not re.search('painting|gouache|watercolour|lithograph|woodcut|etching|print',types):continue
 titles=[t.get('title','') for t in a.get('titles',[]) if t.get('title')]
 if not titles or not a.get('image_iiif_id'):continue
 title=titles[0];date='; '.join(x.get('period','') for x in a.get('production_date',[]))
 ident='smk-'+re.sub('[^a-zA-Z0-9_-]','_',a['object_number'])
 base=a['image_iiif_id'];w=a.get('image_width',0);h=a.get('image_height',0)
 if not w or not h:continue
 # Request just the display area at native resolution, avoiding a huge portrait download.
 cw=min(w,int(h*16/9));ch=min(h,int(w*9/16));l=(w-cw)//2;t=(h-ch)//2
 region=f'{l},{t},{cw},{ch}';dw=min(cw,3840);dh=round(dw*9/16)
 add(dict(id=ident,title=title,artist=ar,caption=f'{title} · {ar} · {date}',source='SMK — National Gallery of Denmark',sourcePage=a.get('frontend_url'),license=a.get('rights','')+'; '+'; '.join(a.get('credit_line',[])),url=f'{base}/{region}/{dw},{dh}/0/default.jpg',thumbnailUrl=f'{base}/{region}/480,270/0/default.jpg',infoUrl=base+'/info.json',width=dw,height=dh,originalWidth=w,originalHeight=h,category='abstract' if requested else 'landscape'),requested)
# Open-access works on paper and photographs add abstraction and quiet topography.
objects={r['objectid']:r for r in csv.DictReader((ROOT/'.tools/catalog/nga-objects.csv').open())}
for im in csv.DictReader((ROOT/'.tools/catalog/nga-images.csv').open()):
 if im.get('openaccess')!='1' or im.get('viewtype')!='primary':continue
 a=objects.get(im.get('depictstmsobjectid',''),{});ident='nga-'+a.get('objectid','')
 if ident in entries or a.get('classification') not in ['Drawing','Print','Photograph','Painting']:continue
 try:year=int(a.get('beginyear') or 0)
 except ValueError:continue
 if year<1800:continue
 base=im.get('iiifurl','');w=int(im.get('width') or 0);h=int(im.get('height') or 0)
 if not base:continue
 add(dict(id=ident,title=a.get('title',''),artist=a.get('attribution',''),caption=f"{a.get('title','')} · {a.get('attribution','')} · {a.get('displaydate','')}",url=base+'/full/!3840,3840/0/default.jpg',source='National Gallery of Art',sourcePage='https://www.nga.gov/artworks/'+a['objectid'],license='open access',width=w,height=h,category=a['classification'].lower()))
result=sorted(entries.values(),key=lambda e:(-e['score'],e['id']))
(D/'candidates.json').write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n')
print('Candidates',len(result));print(collections.Counter(e['source'] for e in result));print('Requested',sum(e.get('requestedArtist',False) for e in result))
