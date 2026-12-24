"""Genera assets/epg_iptvorg.json: tvg-id de la lista -> site_id de gatotv.com según el índice de iptv-org."""
import json, re, sys, collections

guides_path, m3u_path, out_path = sys.argv[1:4]
g = json.load(open(guides_path, encoding='utf-8'))
gato = collections.defaultdict(list)
for x in g:
    if x.get('channel') and x.get('site') == 'gatotv.com' and x.get('site_id'):
        gato[x['channel']].append(x)

# ids propios de la lista (.dr) -> id de iptv-org
ALIASES = {
    'Canal7.dr': 'Antena7.do',
    'Canal.37.de.República.Dominicana.(CDN).do': 'CDN.do',
    'cdn37.do': 'CDN.do',
    'CDN.dr': 'CDN.do',
}

def candidates(tvg):
    base = tvg.split('@')[0]
    yield base
    if base in ALIASES:
        yield ALIASES[base]
    if base.endswith('.dr'):
        yield base[:-3] + '.do'

m3u = open(m3u_path, encoding='utf-8').read()
result = {}
for tvg in re.findall(r'tvg-id="([^"]+)"', m3u):
    base = tvg.split('@')[0]
    if base in result:
        continue
    for c in candidates(tvg):
        entries = gato.get(c)
        if entries:
            # Preferir la entrada en español
            entries = sorted(entries, key=lambda e: e.get('lang') != 'es')
            result[base] = entries[0]['site_id']
            break

json.dump({'source': 'iptv-org/epg guides.json (gatotv.com)', 'gatotv': dict(sorted(result.items()))},
          open(out_path, 'w', encoding='utf-8'), ensure_ascii=False, indent=0)
print(len(result), 'canales')
for k in ['Telemicro.dr', 'Canal7.dr', 'ColorVision.do', 'Telesistema11.dr', 'CDNDeportes.dr', 'Telecentro.dr', 'TeleAntillas.dr']:
    print(k, result.get(k))
