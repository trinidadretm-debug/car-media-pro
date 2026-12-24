# Etapa 1: reúne URLs (lista activa, caídos, iptv-org) y prueba cada una en paralelo.
# Uso: python -I stage1_test.py <dir_iptvorg> <proyecto> <salida.json>
import json, re, sys, ssl, concurrent.futures as cf, urllib.request, time

D, P, OUT = sys.argv[1], sys.argv[2], sys.argv[3]
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
# --vlc <probe.json>: reprueba solo las URLs que fallaron en ese archivo, con User-Agent de reproductor
VLC_RETRY = sys.argv[sys.argv.index('--vlc') + 1] if '--vlc' in sys.argv else None
if VLC_RETRY:
    UA = "VLC/3.0.20 LibVLC/3.0.20"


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


def headers_of(e):
    h = {}
    for o in e.get('opts', []):
        if o.startswith('#EXTVLCOPT:http-referrer='): h['Referer'] = o.split('=', 1)[1]
        if o.startswith('#EXTVLCOPT:http-user-agent='): h['User-Agent'] = o.split('=', 1)[1]
    return h


jobs = {}  # url -> headers
for f in ('app/src/main/assets/iptv_Global.m3u', 'listas_apartadas/tv_caidos.m3u'):
    for e in parse_m3u(P + '/' + f):
        jobs.setdefault(e['url'], headers_of(e))

block = {b['channel'] for b in json.load(open(D + '/blocklist.json', encoding='utf-8'))}
nsfw = {c['id'] for c in json.load(open(D + '/channels.json', encoding='utf-8')) if c.get('is_nsfw') or c.get('closed')}
for s in json.load(open(D + '/streams.json', encoding='utf-8')):
    if s.get('channel') in block or s.get('channel') in nsfw:
        continue
    if 'Geo-blocked' in (s.get('labels') or []):
        continue
    h = {}
    if s.get('referrer'): h['Referer'] = s['referrer']
    if s.get('user_agent'): h['User-Agent'] = s['user_agent']
    jobs.setdefault(s['url'], h)

if VLC_RETRY:
    prev = json.load(open(VLC_RETRY, encoding='utf-8'))
    # Las cabeceras de la lista mandan, salvo el User-Agent, que se fuerza al de VLC
    jobs = {u: {k: v for k, v in h.items() if k != 'User-Agent'} for u, h in jobs.items() if prev.get(u, ['?'])[0] != 'ok'}

ctx = ssl.create_default_context()
ctx.check_hostname = False
ctx.verify_mode = ssl.CERT_NONE


def probe(url, hdr):
    if not url.startswith('http'):
        return url, 'skip', 0
    h = dict(hdr)
    h['User-Agent'] = hdr.get('User-Agent', UA)
    t = time.time()
    try:
        req = urllib.request.Request(url, headers=h)
        with urllib.request.urlopen(req, timeout=10, context=ctx) as r:
            body = r.read(65536)
            ms = int((time.time() - t) * 1000)
            txt = body[:4096].decode('utf-8', 'ignore')
            if '#EXTM3U' in txt:
                # Una playlist maestra o de medios vacía no sirve
                if '#EXT-X-STREAM-INF' in txt or '#EXTINF' in txt or '#EXT-X-MEDIA' in txt:
                    return url, 'ok', ms
                return url, 'empty', ms
            if '<MPD' in txt:
                return url, 'ok', ms
            if body[:1] == b'G' or r.headers.get('Content-Type', '').startswith(('video', 'audio', 'application/octet')):
                return url, 'ok', ms
            return url, 'badbody', ms
    except urllib.error.HTTPError as e:
        return url, 'http%d' % e.code, 0
    except Exception as e:
        return url, 'err:' + type(e).__name__, 0


res = {}
print('URLs a probar:', len(jobs), flush=True)
with cf.ThreadPoolExecutor(128) as ex:
    futs = [ex.submit(probe, u, h) for u, h in jobs.items()]
    for i, f in enumerate(cf.as_completed(futs), 1):
        u, st, ms = f.result()
        res[u] = [st, ms]
        if i % 1000 == 0:
            print(i, sum(1 for v in res.values() if v[0] == 'ok'), flush=True)
json.dump(res, open(OUT, 'w', encoding='utf-8'))
print('ok', sum(1 for v in res.values() if v[0] == 'ok'), 'de', len(res))
