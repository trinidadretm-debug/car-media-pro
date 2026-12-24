import re, sys, collections
from urllib.parse import urlparse
sys.stdout.reconfigure(encoding='utf-8')
def parse(p):
    L=open(p,encoding='utf-8',errors='replace').read().splitlines()
    out=[];cur=None;issues=collections.Counter();orph=[]
    for i,l in enumerate(L,1):
        s=l.strip()
        if not s: continue
        if s.startswith('#EXTINF'):
            if cur and not cur.get('url'): issues['extinf_sin_url']+=1; orph.append((cur['line'],cur['name']))
            cur={'line':i,'raw':s}
            m=re.search(r',([^,]*)$',s); cur['name']=(m.group(1).strip() if m else '')
            for k in ('tvg-id','tvg-logo','group-title','tvg-name'):
                mm=re.search(k+r'="([^"]*)"',s); cur[k]=mm.group(1) if mm else None
        elif s.startswith('#'):
            if s.startswith('#EXTM3U') and i>1: issues['extm3u_repetido']+=1
            elif cur: cur.setdefault('opts',[]).append(s)
        else:
            if cur is None or cur.get('url'): issues['url_sin_extinf']+=1; continue
            cur['url']=s; out.append(cur)
    if cur and not cur.get('url'): issues['extinf_sin_url']+=1
    return L,out,issues,orph
p=sys.argv[1]
L,E,iss,orph=parse(p)
print('Archivo',p,'| lineas',len(L),'| entradas',len(E)); print('Header:',L[0][:60])
print('Problemas estructurales',dict(iss)); print('  huerfanos',orph[:10])
g=collections.Counter(e['group-title'] for e in E)
print('\nGrupos (%d):'%len(g))
for k,v in g.most_common(): print(f'  {v:5} {k}')
print('\nSin nombre:',sum(1 for e in E if not e['name']))
print('Sin logo:',sum(1 for e in E if not e['tvg-logo']))
print('Sin group-title:',sum(1 for e in E if e['group-title'] is None))
print('Sin tvg-id:',sum(1 for e in E if not e['tvg-id']))
sch=collections.Counter(urlparse(e['url']).scheme or 'NONE' for e in E); print('Esquemas URL:',dict(sch))
ext=collections.Counter()
for e in E:
    path=urlparse(e['url']).path.lower()
    ext['m3u8' if '.m3u8' in path else 'mpd' if '.mpd' in path else 'ts' if path.endswith('.ts') else 'php/otro' if '.php' in path else 'youtube' if 'youtu' in e['url'] else 'otro']+=1
print('Tipos stream:',dict(ext))
bad=[e for e in E if ' ' in e['url'] or not re.match(r'^(https?|rtmp|rtsp|udp|mms)://',e['url'])]
print('URLs mal formadas:',len(bad)); [print('   L%d %s -> %s'%(e['line'],e['name'],e['url'][:90])) for e in bad[:10]]
du=collections.defaultdict(list)
for e in E: du[e['url']].append(e)
d=[v for v in du.values() if len(v)>1]
print('URLs duplicadas:',len(d),'(entradas extra:',sum(len(v)-1 for v in d),')')
for v in d[:12]: print('   ',[ (x['name'],x['group-title']) for x in v][:3], v[0]['url'][:70])
dn=collections.defaultdict(list)
for e in E: dn[(e['name'].lower(),e['group-title'])].append(e)
dd=[v for v in dn.values() if len(v)>1]
print('Nombres duplicados en mismo grupo:',len(dd))
for v in dd[:15]: print('   %s [%s] x%d'%(v[0]['name'],v[0]['group-title'],len(v)))
opts=collections.Counter(o.split(':')[0] for e in E for o in e.get('opts',[]))
print('Directivas extra:',dict(opts))
nsfw=[e for e in E if re.search(r'xxx|adult|porn|\+18|erotic',(e['name']+' '+str(e['group-title'])).lower())]
print('Posible contenido adulto:',len(nsfw),[e['name'] for e in nsfw[:8]])
hosts=collections.Counter(urlparse(e['url']).hostname for e in E)
print('Top hosts:',hosts.most_common(10))
geo=[e for e in E if re.search(r'geo-?block|\[geo|not 24/7|\[not',e['raw'].lower())]
print('Marcados Geo-blocked / Not 24/7:',len(geo))
