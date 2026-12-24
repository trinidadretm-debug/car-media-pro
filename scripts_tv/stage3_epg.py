# Etapa 3: asigna epg-id / epg-url a cada canal y escribe las listas finales.
# Uso: python -I stage3_epg.py <scratchpad> <proyecto> [--write]
import json, re, sys, os, html, collections, gzip, glob
import xml.etree.ElementTree as ET

S, P = sys.argv[1], sys.argv[2]
WRITE = '--write' in sys.argv
D = S + '/iptvorg'
sys.stdout.reconfigure(encoding='utf-8')
ns = {}
exec(open(S + '/stage2_build.py', encoding='utf-8').read().split('# ── Datos iptv-org')[0].replace("sys.stdout.reconfigure(encoding='utf-8')", ''), ns)
attr, set_attr, name_of, norm, code_of = ns['attr'], ns['set_attr'], ns['name_of'], ns['norm'], ns['code_of']

st = json.load(open(D + '/stage2.json', encoding='utf-8'))
final, removed, header = st['final'], st['removed'], st['header']

# ── Índice de guías: archivo -> (url, tamaño, país, {id: n_prog}, {clave_nombre: {ids}}) ──
guides = {}


def add_guide(key, url, size, cc, chans):
    ids, names, disp = {}, collections.defaultdict(set), {}
    for cid, dnames, cnt in chans:
        ids[cid] = cnt
        if dnames and not key.startswith('xm_'):
            disp[cid] = re.sub(r'^[A-Z]{2,3} ?[-|:] ', '', dnames[0]).strip()
        for n in [cid] + list(dnames):
            n = re.sub(r'^[A-Z]{2,3} ?[-|:] ', '', n or '')
            k = norm(n)
            if k: names[k].add(cid)
    guides[key] = dict(url=url, size=size, cc=cc, ids=ids, names=names, disp=disp)


E = json.load(open(D + '/epgchans.json', encoding='utf-8'))
for f, chans in E.items():
    size = os.path.getsize(D + '/epg/' + f)
    if f.startswith('mjh_'):
        prov = f[4:].split('_')[0]
        add_guide(f, 'https://i.mjh.nz/%s/all.xml.gz' % prov, size, None, chans)
    else:
        cc = f.split('.')[0]
        add_guide(f, 'https://iptv-epg.org/files/epg-%s.xml.gz' % cc, size, cc, chans)

# xtream-masters: los .txt traen los ids; el tamaño sale del listado de la página
sizes = {}
txt = re.sub(r'<[^>]*>', ' ', open(D + '/xm.html', encoding='utf-8').read())
for name, num, unit in re.findall(r'([A-Z0-9_]+)\.xml\.gz\s+([\d.]+)\s+([KMG]?B)', txt):
    sizes[name] = float(num) * {'B': 1, 'KB': 1e3, 'MB': 1e6, 'GB': 1e9}[unit]
XM_CC = {'UK': 'gb'}
for f in glob.glob(D + '/xm/*.txt'):
    name = os.path.basename(f)[:-4]
    if name in ('ALL_SOURCES1', 'DUMMY_CHANNELS', 'US_LOCALS1') or name not in sizes:
        continue
    m = re.match(r'^([A-Z]{2})\d$', name)
    cc = (XM_CC.get(m.group(1)) or m.group(1).lower()) if m else None
    chans = []
    for line in open(f, encoding='utf-8', errors='replace').read().splitlines()[1:]:
        line = line.strip()
        if not line or line.startswith('--'):
            continue
        cid = html.unescape(line)
        label = cid.rsplit('.', 1)[0].replace('.', ' ')
        variants = [label]
        parens = re.findall(r'\(([^)]*)\)', label)
        main = re.sub(r'\([^)]*\)', ' ', label)
        main = re.sub(r'\bde (la )?Rep[uú]blica Dominicana\b', ' ', main, flags=re.I)
        variants.append(main)
        variants.append(re.sub(r'^\s*Canal \d+ de ', '', main, flags=re.I))
        num = re.findall(r'\b\d+\b', main)
        for p in parens:
            if 'dominicana' in p.lower() or len(p) < 2:
                continue
            variants.append(p)
            if num: variants.append(p + ' ' + num[0])
        chans.append((cid, variants, 1))
    add_guide('xm_' + name, 'https://xtream-masters.com/epg/%s.xml.gz' % name, sizes[name], cc, chans)

# Guías xtream ya descargadas: conteo real de programas vigentes por canal
if os.path.exists(D + '/xm_chans.json'):
    for f, chans in json.load(open(D + '/xm_chans.json', encoding='utf-8')).items():
        g = guides.get('xm_' + f[:-len('.xml.gz')])
        if g:
            real = {cid: cnt for cid, _, cnt in chans}
            for cid in g['ids']:
                g['ids'][cid] = real.get(cid, 0)

JMP = {'plu': 'mjh_PlutoTV_all.xml.gz', 'sam': 'mjh_SamsungTVPlus_all.xml.gz', 'plex': 'mjh_Plex_all.xml.gz', 'rok': 'mjh_Roku_all.xml.gz'}
by_cc = collections.defaultdict(list)
for k, g in guides.items():
    by_cc[g['cc']].append(k)

REGION = r'(latin ?america|latinoamerica|latam|panregional|central america|norte|sur|caribe|dominicana|rd)'


def loose(n):
    return norm(re.sub(r"(?<![a-z0-9])" + REGION + r"(?![a-z0-9])", " ", strip_acc(n).lower()))


strip_acc = ns['strip_acc']
votes = collections.defaultdict(collections.Counter)
for e in final:
    c = code_of(attr(e, 'tvg-id'))
    if c: votes[attr(e, 'group-title')][c] += 1
GROUP_CC = {g: v.most_common(1)[0][0] for g, v in votes.items()}

stats = collections.Counter()
used = collections.Counter()
renamed = []
for e in final:
    for a in ('epg-id', 'epg-url'):
        e['extinf'] = re.sub(r' %s="[^"]*"' % a, '', e['extinf'])
    m = re.match(r'https?://jmp2\.uk/(\w+)-([\w-]+)', e['url'])
    match = None
    if m and m.group(1) in JMP:
        g = guides.get(JMP[m.group(1)])
        if g and g['ids'].get(m.group(2)):
            match = (JMP[m.group(1)], m.group(2))
    if not match:
        tid = attr(e, 'tvg-id') or ''
        # El país lo decide la categoría; el sufijo del tvg-id a veces es de otro país
        cc = GROUP_CC.get(attr(e, 'group-title')) or code_of(tid)
        cands = by_cc.get(cc, []) + by_cc.get(None, []) if cc else by_cc.get(None, [])
        base = tid.split('@')[0].lower()
        k = norm(name_of(e))
        found = []
        for gk in cands:
            g = guides[gk]
            exact = [i for i in g['ids'] if i.lower() == base]
            if exact and g['ids'][exact[0]]:
                found.append((0, g['size'], gk, exact[0]))
                continue
            # Proveedores sin país (mjh, guías temáticas) solo por coincidencia exacta de id, para evitar falsos positivos
            if g['cc'] is None or not k:
                continue
            ids = g['names'].get(k, set())
            if len(ids) == 1:
                i = next(iter(ids))
                if g['ids'][i]:
                    found.append((1, g['size'], gk, i))
        if not found and k:
            lk = loose(name_of(e))
            for gk in by_cc.get(cc, []) if cc else []:
                ids = guides[gk]['names'].get(lk, set()) if lk and lk != k else set()
                if len(ids) == 1:
                    i = next(iter(ids))
                    if guides[gk]['ids'][i]:
                        found.append((2, guides[gk]['size'], gk, i))
        if found:
            found.sort()
            match = (found[0][2], found[0][3])
            # Coincidencia solo flexible: se quita del nombre el sufijo regional para que coincida con la guía
            if found[0][0] == 2:
                old = name_of(e)
                new = re.sub(r'(?i)\s*\b(latin ?america|latinoamerica|latam|panregional|central america)\b', '', old)
                new = re.sub(r'\s{2,}', ' ', new).strip()
                if new and new != old:
                    e['extinf'] = e['extinf'][:e['extinf'].rfind(',') + 1] + new
                    stats['renombrado'] += 1
                    renamed.append((old, new))
    if match:
        g = guides[match[0]]
        e['extinf'] = e['extinf'].replace('#EXTINF:-1 ', '#EXTINF:-1 epg-id="%s" epg-url="%s" ' % (match[1].replace('"', '&quot;'), g['url']), 1)
        used[g['url']] += 1
        stats['con_epg'] += 1
    else:
        stats['sin_epg'] += 1

print(dict(stats), 'guías usadas:', len(used))
print('renombrados (muestra):', renamed[:40])
for u, n in used.most_common(): print('  %5d %s' % (n, u))
grp = collections.Counter(attr(e, 'group-title') for e in final if 'epg-url=' not in e['extinf'])
print('sin EPG por grupo:', grp.most_common(12))
json.dump(sorted(used), open(D + '/epg_used.json', 'w'), indent=0)

json.dump(final, open(D + "/stage3_final.json", "w", encoding="utf-8"), ensure_ascii=False)

if WRITE:
    epg_urls = ','.join(sorted(used, key=lambda u: -used[u]))
    head = '#EXTM3U url-tvg="%s"' % epg_urls

    def dump(entries, path, h):
        with open(path, 'w', encoding='utf-8', newline='\n') as f:
            f.write(h + '\n')
            for e in entries:
                f.write(e['extinf'] + '\n')
                for o in e['opts']:
                    f.write(o + '\n')
                f.write(e['url'] + '\n')

    dump(final, P + '/app/src/main/assets/iptv_Global.m3u', head)
    dump(final, P + '/iptv_Global.m3u', head)
    dump(removed, P + '/listas_apartadas/tv_caidos.m3u', '#EXTM3U')
    print('escrito', len(final), 'canales;', len(removed), 'en tv_caidos')
