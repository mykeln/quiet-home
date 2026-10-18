#!/usr/bin/env python3
"""Build a local public-domain catalog from museum metadata, not bulk image scraping."""
import csv,json,re,subprocess,time,urllib.parse
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];CACHE=ROOT/'.tools/catalog';CACHE.mkdir(parents=True,exist_ok=True)
def fetch(url,path):
 if not path.exists():
  subprocess.run(['curl','-fsSL','--retry','2','--max-time','60',url,'-o',str(path)],check=True);time.sleep(.25)
 return json.loads(path.read_text())
scene=re.compile(r'landscape|seascape|vista|view of|california|yosemite|sierra|coast|mountain|valley|harbo[u]?r|river|lake|ocean|sea\b|sunset|sunrise|forest|woodland|countryside|meadow|hills|venice|canal|garden|snow|winter|autumn|summer|spring|cloud|storm|waterfall|water lilies|bridge|architecture|cityscape|townscape|urban',re.I)
abstract=re.compile(r'abstract|geometric|composition|cubis|suprematis|constructivis|de stijl|mondrian|kandinsky|malevich|delaunay|van doesburg|klee|rothko',re.I)
exclude=re.compile(r'washington|valley forge|adoration|magi|nativity|annunciation|holy family|baptism|resurrection|crucifixion|\\bgod\\b|goddess|apollo|diana|jupiter|cupid|venus|allegory|military|soldier|army|portrait|madonna|crucifix|virgin|saint\b|\bst\.|christ\b|martyr|nude|\bvenus\b|\bbattle\b|\bwar\b|\bhunt\b|\bhunting\b',re.I)
entries=[]
def add(id,title,artist,date,url,page,text,w,h,license,source):
 if not url or not w or not h or w<1920 or h<1080:return
 # Avoid extreme portrait crops and very long scroll paintings.
 if not .9<=w/h<=2.6:return
 category='abstract' if abstract.search(text) else 'landscape' if scene.search(text) else None
 if not category or (exclude.search(title) and category!='abstract'):return
 entries.append(dict(id=id,caption=f'{title} · {artist} · {date}',title=title,artist=artist,url=url,source=source,sourcePage=page,license=license,width=w,height=h,category=category))
fields=['id','title','artist_display','date_display','image_id','thumbnail','style_titles','subject_titles','is_public_domain']
for page in range(1,11):
 params={'query':{'bool':{'filter':[{'term':{'is_public_domain':True}},{'term':{'artwork_type_title.keyword':'Painting'}}]}},'limit':100,'page':page,'fields':fields}
 try: data=fetch('https://api.artic.edu/api/v1/artworks/search?'+urllib.parse.urlencode({'params':json.dumps(params)}),CACHE/f'aic-{page}.json')
 except subprocess.CalledProcessError:
  print('AIC page unavailable',page,flush=True);continue
 for a in data['data']:
  thumb=a.get('thumbnail') or {};w=thumb.get('width',0);h=thumb.get('height',0)
  if not a.get('is_public_domain') or not a.get('image_id'):continue
  add('aic-'+str(a['id']),a['title'],a['artist_display'],a['date_display'],data['config']['iiif_url']+'/'+a['image_id']+'/full/!3840,3840/0/default.jpg','https://www.artic.edu/artworks/'+str(a['id']),' '.join([a['title'],a['artist_display']]+a.get('style_titles',[])+a.get('subject_titles',[])),w,h,'public domain','Art Institute of Chicago')
 print('AIC page',page,'selected',len(entries),flush=True)
 if page>=data['pagination']['total_pages']:break
for skip in range(0,4000,100):
 data=fetch('https://openaccess-api.clevelandart.org/api/artworks/?'+urllib.parse.urlencode(dict(type='Painting',cc0=1,has_image=1,limit=100,skip=skip)),CACHE/f'cma-{skip}.json')
 for a in data['data']:
  if a.get('share_license_status')!='CC0':continue
  im=(a.get('images') or {}).get('print') or {};artist='; '.join(x['description'] for x in a.get('creators',[]))
  text=' '.join([a['title'],artist,a.get('technique','')])
  add('cma-'+str(a['id']),a['title'],artist,a.get('creation_date',''),im.get('url'),a.get('url',''),text,int(im.get('width',0) or 0),int(im.get('height',0) or 0),'CC0','Cleveland Museum of Art')
 print('CMA',skip,'selected',len(entries),flush=True)
 if skip+100>=data['info']['total']:break
# NGA images are explicitly filtered by their image-level open-access flag.
for name,remote in [('nga-objects.csv','objects.csv'),('nga-images.csv','published_images.csv')]:
 if not (CACHE/name).exists():
  subprocess.run(['curl','-fsSL','--retry','2','--max-time','120','https://raw.githubusercontent.com/NationalGalleryOfArt/opendata/main/data/'+remote,'-o',str(CACHE/name)],check=True)
objects={r['objectid']:r for r in csv.DictReader((CACHE/'nga-objects.csv').open())}
for im in csv.DictReader((CACHE/'nga-images.csv').open()):
 if im.get('openaccess')!='1' or im.get('viewtype')!='primary':continue
 a=objects.get(im.get('depictstmsobjectid',''),{})
 if a.get('classification','').lower()!='painting':continue
 title=a.get('title','');artist=a.get('attribution','');base=im.get('iiifurl','')
 add('nga-'+a['objectid'],title,artist,a.get('displaydate',''),base+'/full/!3840,3840/0/default.jpg' if base else '', 'https://www.nga.gov/artworks/'+a['objectid'],title+' '+artist,int(im.get('width',0) or 0),int(im.get('height',0) or 0),'open access','National Gallery of Art')
# One primary image per object; stable catalog ordering for saved history.
entries=list({e['id']:e for e in entries}.values());entries.sort(key=lambda e:e['id'])
out=ROOT/'art-curation/master-public-domain-catalog.json';out.write_text(json.dumps(entries,ensure_ascii=False,indent=2)+'\n')
print('TOTAL',len(entries),'ABSTRACT',sum(e['category']=='abstract' for e in entries),flush=True)
