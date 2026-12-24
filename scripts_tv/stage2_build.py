# Etapa 2: arma la lista final de TV a partir de la lista activa, los caídos, iptv-org y las pruebas de la etapa 1.
# Uso: python -I stage2_build.py <scratchpad> <proyecto>
import json, re, sys, os, glob, html, unicodedata, collections

S, P = sys.argv[1], sys.argv[2]
D = S + '/iptvorg'
sys.stdout.reconfigure(encoding='utf-8')
probe = json.load(open(D + '/probe.json', encoding='utf-8'))
# Segunda prueba con User-Agent de VLC para las que fallaron con el de navegador
probe_vlc = json.load(open(D + '/probe_vlc.json', encoding='utf-8')) if os.path.exists(D + '/probe_vlc.json') else {}
needs_vlc = {u for u, v in probe_vlc.items() if v[0] == 'ok' and probe.get(u, ['?'])[0] != 'ok'}
for u in needs_vlc:
    probe[u] = probe_vlc[u]
VLC_UA = 'VLC/3.0.20 LibVLC/3.0.20'
ok = lambda u: probe.get(u, ['?'])[0] == 'ok'
lat = lambda u: probe.get(u, ['?', 99999])[1] or 99999


def parse_m3u(path):
    out, cur = [], None
    for line in open(path, encoding='utf-8', errors='replace').read().splitlines():
        s = line.strip()
        if s.startswith('#EXTINF'):
            cur = {'extinf': s, 'opts': []}
        elif s.startswith('#EXTVLCOPT') and cur:
            cur['opts'].append(s)
        elif s and not s.startswith('#') and cur:
            cur['url'] = s
            out.append(cur)
            cur = None
    return out


def attr(e, k):
    m = re.search(k + r'="([^"]*)"', e['extinf'])
    return m.group(1) if m else None


def set_attr(e, k, v):
    if attr(e, k) is not None:
        e['extinf'] = re.sub(k + r'="[^"]*"', '%s="%s"' % (k, v.replace('"', "'")), e['extinf'], count=1)
    else:
        e['extinf'] = e['extinf'].replace('#EXTINF:-1 ', '#EXTINF:-1 %s="%s" ' % (k, v.replace('"', "'")), 1)


def name_of(e):
    return e['extinf'].rsplit(',', 1)[-1].strip()


def strip_acc(s):
    return ''.join(c for c in unicodedata.normalize('NFKD', s) if not unicodedata.combining(c))


NOISE = r'\b(hd|sd|fhd|uhd|4k|hevc|h265|tv|television|televisión|channel|canal|en vivo|east|feed|the)\b'


def norm(s):
    s = strip_acc(html.unescape(s or '')).lower()
    s = re.sub(r'\[[^\]]*\]|\(\d{3,4}[pi]\)', ' ', s)
    s = s.replace('&', ' and ').replace('+', ' plus ')
    s = re.sub(NOISE, ' ', s)
    return re.sub(r'[^a-z0-9]', '', s)


def code_of(tvgid):
    if not tvgid or '.' not in tvgid:
        return None
    c = tvgid.split('@')[0].rsplit('.', 1)[-1].lower()
    return {'dr': 'do', 'uk': 'gb'}.get(c, c)


def base_id(tvgid):
    if not tvgid:
        return None
    b = tvgid.split('@')[0]
    if '.' not in b:
        return b.lower()
    n, c = b.rsplit('.', 1)
    return (n + '.' + {'dr': 'do'}.get(c.lower(), c.lower())).lower()


QRANK = {'720p': 0, None: 1, '576p': 2, '576i': 2, '540p': 2, '504p': 2, '480p': 2, '1080p': 3, '1080i': 3, '360p': 4}
qrank = lambda q: QRANK.get(q, 5)

# ── Datos iptv-org ──
channels = {c['id']: c for c in json.load(open(D + '/channels.json', encoding='utf-8'))}
block = {b['channel'] for b in json.load(open(D + '/blocklist.json', encoding='utf-8'))}
countries = {c['code'].lower(): c['name'] for c in json.load(open(D + '/countries.json', encoding='utf-8'))}
logos = collections.defaultdict(list)
for l in json.load(open(D + '/logos.json', encoding='utf-8')):
    logos[l['channel'].lower()].append(l)
streams_by_ch = collections.defaultdict(list)
stream_quality = {}
for s in json.load(open(D + '/streams.json', encoding='utf-8')):
    stream_quality[s['url']] = s.get('quality')
    if not s.get('channel') or s['channel'] in block or 'Geo-blocked' in (s.get('labels') or []):
        continue
    c = channels.get(s['channel'])
    if not c or c.get('is_nsfw') or c.get('closed'):
        continue
    if ok(s['url']):
        streams_by_ch[s['channel'].lower()].append(s)
ch_by_name = collections.defaultdict(list)  # (pais, nombre normalizado) -> ids
for c in channels.values():
    for n in [c['name']] + (c.get('alt_names') or []):
        ch_by_name[(c['country'].lower(), norm(n))].append(c['id'].lower())


def best_stream(chid, feed=None):
    cands = streams_by_ch.get(chid, [])
    if not cands:
        return None
    return sorted(cands, key=lambda s: (0 if feed and (s.get('feed') or '').lower() == feed.lower() else 1,
                                        qrank(s.get('quality')), lat(s['url'])))[0]


def best_logo(chid):
    ls = logos.get(chid)
    if not ls:
        return None
    ls = sorted(ls, key=lambda l: (l.get('feed') is not None, not l.get('in_use'), l.get('format') not in ('PNG', 'JPEG'), -(l.get('width') or 0)))
    return ls[0]['url']


def stream_opts(s):
    o = []
    if s.get('referrer'): o.append('#EXTVLCOPT:http-referrer=' + s['referrer'])
    if s.get('user_agent'): o.append('#EXTVLCOPT:http-user-agent=' + s['user_agent'])
    return o


def iptvorg_id_for(e):
    b = base_id(attr(e, 'tvg-id'))
    if b and b in streams_by_ch or b in {k.lower() for k in ()}:
        return b
    if b and b.lower() in {x.lower() for x in [b]} and b in {cid.lower() for cid in channels}:
        return b
    cc = code_of(attr(e, 'tvg-id'))
    ids = ch_by_name.get((cc, norm(name_of(e))), []) if cc else []
    return ids[0] if len(set(ids)) == 1 else None


channel_ids_lower = {cid.lower() for cid in channels}
chid_orig = {cid.lower(): cid for cid in channels}

active = parse_m3u(P + '/app/src/main/assets/iptv_Global.m3u')
dead = parse_m3u(P + '/listas_apartadas/tv_caidos.m3u')
header = open(P + '/app/src/main/assets/iptv_Global.m3u', encoding='utf-8').readline().strip()

# Nombre de grupo por código de país, según cómo ya se usa en la lista
grp_votes = collections.defaultdict(collections.Counter)
for e in active + dead:
    grp_votes[code_of(attr(e, 'tvg-id'))][attr(e, 'group-title')] += 1
group_for = {c: v.most_common(1)[0][0] for c, v in grp_votes.items() if c}
group_code = {g: c for c, g in group_for.items()}
SPANISH = {'sv': 'El Salvador', 'uy': 'Uruguay', 'cu': 'Cuba', 'us': 'Estados Unidos', 'br': 'Brasil', 'es': 'España', 'mx': 'México', 'pe': 'Perú', 'pa': 'Panamá'}


def group_name(cc):
    return group_for.get(cc) or SPANISH.get(cc) or countries.get(cc, cc.upper())


stats = collections.Counter()
removed = []
final = []


def try_replace(e):
    tid = attr(e, 'tvg-id')
    b = base_id(tid)
    chid = b if b in channel_ids_lower else None
    if not chid:
        cc = code_of(tid) or group_code.get(attr(e, 'group-title'))
        ids = ch_by_name.get((cc, norm(name_of(e))), []) if cc else []
        chid = ids[0] if len(set(ids)) == 1 else None
    if not chid:
        return None
    # Nunca reemplazar con un canal de otro país (p. ej. Telemax de RD con tvg-id de Argentina)
    gcc = group_code.get(attr(e, 'group-title'))
    if gcc and channels.get(chid_orig.get(chid, ''), {}).get('country', '').lower() not in (gcc, ''):
        return None
    feed = tid.split('@')[1] if tid and '@' in tid else None
    return best_stream(chid, feed)


# Canales que el usuario reportó con bloqueo geográfico y sin fuente alternativa pública
GEO_BLOCKED = set()

# Deshacer reemplazos de una corrida anterior que cambiaron el canal por uno de otro país
orig = {}
if os.path.exists(P + '/listas_originales/iptv_Global.m3u'):
    for e in parse_m3u(P + '/listas_originales/iptv_Global.m3u'):
        orig.setdefault((attr(e, 'group-title'), name_of(e)), e)
url_country = {}
for s in json.load(open(D + '/streams.json', encoding='utf-8')):
    if s.get('channel') and s['channel'] in channels:
        url_country[s['url']] = channels[s['channel']]['country'].lower()
restored = []
for e in active:
    o = orig.get((attr(e, 'group-title'), name_of(e)))
    gcc = group_code.get(attr(e, 'group-title'))
    uc = url_country.get(e['url'])
    if o and o['url'] != e['url'] and gcc and uc and uc != gcc and ok(o['url']):
        restored.append((name_of(e), e['url'], o['url'], ok(o['url'])))
        e['url'], e['opts'] = o['url'], o['opts']
        e['extinf'] = re.sub(r' http-(referrer|user-agent)="[^"]*"', '', e['extinf'])
        for a in ('http-referrer', 'http-user-agent'):
            v = attr(o, a)
            if v: set_attr(e, a, v)
print('reemplazos de otro país deshechos:', len(restored))
for r in restored: print('  ', r)

for e in active:
    u = e['url']
    if ok(u) and u not in GEO_BLOCKED:
        # Si iptv-org confirma que esta URL es 1080p y hay una variante 720p del mismo canal que funciona, se cambia
        if stream_quality.get(u) in ('1080p', '1080i'):
            s = try_replace(e)
            if s and s['url'] != u and qrank(s.get('quality')) < qrank('1080p'):
                e = dict(e, url=s['url'], opts=stream_opts(s) or e['opts'])
                stats['bajado_a_720p'] += 1
        final.append(e)
        continue
    s = try_replace(e)
    if s and s['url'] not in GEO_BLOCKED:
        final.append(dict(e, url=s['url'], opts=stream_opts(s)))
        stats['activo_reemplazado'] += 1
    else:
        removed.append(e)
        stats['activo_quitado'] += 1

for e in dead:
    if ok(e['url']):
        final.append(e)
        stats['caido_revivio'] += 1
        continue
    s = try_replace(e)
    if s:
        final.append(dict(e, url=s['url'], opts=stream_opts(s)))
        stats['caido_reemplazado'] += 1
    else:
        removed.append(e)

# ── Duplicados: misma URL, o mismo nombre normalizado dentro del mismo grupo ──
seen_u, seen_n, dedup = set(), set(), []
for e in final:
    k = (attr(e, 'group-title'), norm(name_of(e)) or name_of(e).lower())
    if e['url'] in seen_u or k in seen_n:
        stats['duplicado_quitado'] += 1
        continue
    seen_u.add(e['url']); seen_n.add(k); dedup.append(e)
final = dedup

# ── Canales nuevos de iptv-org ──
present_ids = {base_id(attr(e, 'tvg-id')) for e in final}
new = []
for chid, ss in streams_by_ch.items():
    c = channels.get(next((s['channel'] for s in ss), None))
    if not c or chid in present_ids:
        continue
    cc = c['country'].lower()
    g = group_name(cc)
    k = (g, norm(c['name']))
    if k in seen_n:
        continue
    s = best_stream(chid)
    if s['url'] in seen_u:
        continue
    feed = s.get('feed')
    tvgid = c['id'] + ('@' + feed if feed else '')
    logo = best_logo(chid) or 'https://ui-avatars.com/api/?name=%s&background=random&size=256' % re.sub(r'\W+', '+', c['name'])
    e = {'extinf': '#EXTINF:-1 tvg-id="%s" tvg-logo="%s" group-title="%s",%s' % (tvgid, logo, g, c['name']),
         'opts': stream_opts(s), 'url': s['url']}
    new.append(e); seen_u.add(s['url']); seen_n.add(k)
stats['nuevos'] = len(new)

# Insertar los nuevos al final de su grupo, manteniendo el orden actual de grupos
groups = collections.OrderedDict()
for e in final:
    groups.setdefault(attr(e, 'group-title'), []).append(e)
for e in sorted(new, key=lambda e: name_of(e).lower()):
    groups.setdefault(attr(e, 'group-title'), []).append(e)
final = [e for lst in groups.values() for e in lst]

# ── User-Agent de reproductor donde hace falta ──
for e in final:
    m = re.match(r'https://cdn4\.wind\.do/streams/(\w+)/\w+\.m3u8$', e['url'])
    if m:
        # wind.do sirve una placa de "Región no compatible" a navegadores; la maestra permite bajar a 720p
        e['url'] = 'https://cdn4.wind.do/streams/%s/%s_master.m3u8' % (m.group(1), m.group(1))
    if (e['url'] in needs_vlc or m) and attr(e, 'http-user-agent') is None and not any('http-user-agent' in o for o in e['opts']):
        set_attr(e, 'http-user-agent', VLC_UA)
        e['opts'] = e['opts'] + ['#EXTVLCOPT:http-user-agent=' + VLC_UA]
        stats['ua_vlc'] += 1

# ── Logos reales para los que usan avatar genérico ──
for e in final:
    lg = attr(e, 'tvg-logo') or ''
    if not lg or 'ui-avatars.com' in lg:
        b = base_id(attr(e, 'tvg-id'))
        real = best_logo(b) if b else None
        if not real:
            cc = code_of(attr(e, 'tvg-id'))
            ids = ch_by_name.get((cc, norm(name_of(e))), [])
            real = best_logo(ids[0]) if len(set(ids)) == 1 else None
        if real:
            set_attr(e, 'tvg-logo', real); stats['logo_real'] += 1
        else:
            stats['logo_sigue_generico'] += 1

json.dump({'final': final, 'removed': removed, 'header': header}, open(D + '/stage2.json', 'w', encoding='utf-8'), ensure_ascii=False)
print(dict(stats))
print('final', len(final), 'quitados', len(removed))
print('grupos nuevos:', [g for g in groups if g not in group_code])
