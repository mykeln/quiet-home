#!/usr/bin/env python3
"""Promote only downloaded, visually reviewed candidates to the TV selection."""
import json,re,unicodedata,collections
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1];D=ROOT/'.tools/expanded-art'
candidates=json.loads((D/'candidates.json').read_text());review=json.loads((D/'review.json').read_text());rejected=set(review['rejectedIndexes']);missing=set(review.get('reviewMissingIndexes',[]));reviewed=set(review.get('reviewedIndexes',range(review['reviewedThroughIndex']+1)))-missing
items=[];excluded=[]
for i,e in enumerate(candidates):
 p=D/'validated'/(e['id']+'.json')
 if not p.exists() or i not in reviewed or i in rejected:continue
 e=json.loads(p.read_text());e['reviewIndex']=i;e['visualReview']='16:9 contact sheet inspected'
 if e['id'] in review['cropOverrides']:e['crop']=review['cropOverrides'][e['id']]
 l,t,r,b=e.get('crop',[0,0,1,1]);e['usable16x9Width']=int(min(e['width']*(r-l),e['height']*(b-t)*16/9))
 if e['usable16x9Width']<1920:excluded.append({'id':e['id'],'reason':'Crop below resolution floor'});continue
 items.append(e)
# Prefer named artists, then paintings, then related works on paper and photographs.
items.sort(key=lambda e:(not e.get('requestedArtist'),e.get('category') in ['print','drawing','photograph'],-e.get('score',0),e['id']))
def normalize(s):return re.sub(r'[^a-z0-9]','',unicodedata.normalize('NFKD',s).encode('ascii','ignore').decode().lower())
hashes=set();keys=set();selected=[];media=collections.Counter()
for e in items:
 artist=re.split(r'[;(]|\bBorn\b',e['artist'])[0];title=e['title'];key=normalize(artist)+'|'+normalize(title)
 generic=bool(re.fullmatch(r'(untitled.*|uden titel.*|landscape\s*\d*|landskab.*|composition\s*\d*|komposition.*|landscape \(paysage\))',title,re.I))
 if e['sha256'] in hashes or (not generic and key in keys):excluded.append({'id':e['id'],'reason':'Duplicate image or same artist/work title'});continue
 kind=e.get('category','painting');limit={'print':120,'drawing':150,'photograph':50}.get(kind,2000)
 if not e.get('requestedArtist') and media[kind]>=limit:continue
 selected.append(e);hashes.add(e['sha256']);keys.add(key);media[kind]+=1
 if len(selected)==1000:break
print('Eligible selected',len(selected),'media',dict(media),'requested',sum(bool(e.get('requestedArtist')) for e in selected))
if len(selected)<800:raise SystemExit('Need more reviewed images before promotion (nothing changed)')
selected.sort(key=lambda e:e['id']);(ROOT/'art-curation/selection.json').write_text(json.dumps(selected,ensure_ascii=False,indent=2)+'\n')
report=dict(selectionCount=len(selected),requestedArtistWorks=sum(bool(e.get('requestedArtist')) for e in selected),publicDomainFallbacks=sum(not e.get('requestedArtist') for e in selected),artistCounts=dict(collections.Counter(e['artist'] for e in selected)),sourceCounts=dict(collections.Counter(e['source'] for e in selected)),mediaCategories=dict(media),minimumUsable16x9Width=min(e['usable16x9Width'] for e in selected),native4kCrops=sum(e['usable16x9Width']>=3840 for e in selected),rotationMinutes=10,fullCycleHours=len(selected)/6,bundled=sum(bool(e.get('bundled')) for e in selected),downloadedAndDecoded=len(selected),visuallyReviewed=len(selected),notRepresentedByExactArtist=['Jay DeFeo'],sourcePolicy='Actual named artists prioritized; copyright labels retained. Public-domain/open-access abstraction, elemental landscapes, horizons, architecture and topographical studies supplement the selection.',duplicateAndResolutionExclusions=excluded)
(ROOT/'art-curation/report.json').write_text(json.dumps(report,ensure_ascii=False,indent=2)+'\n')
print('PROMOTED',len(selected))
