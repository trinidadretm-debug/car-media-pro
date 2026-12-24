"""Genera assets/epg_openepg.json: tvg-id de la lista -> (guía de open-epg, id del canal en esa guía).

Empareja por país (group-title de la lista vs. país de la guía) y por nombre normalizado del canal.
Solo acepta coincidencias claras: mismos números (ESPN 2 != ESPN) y como mucho una palabra de diferencia.
"""
import json, re, sys, os, unicodedata, urllib.request, collections, time

work, m3u_path, out_path = sys.argv[1:4]
lst = json.load(open(os.path.join(work, 'openepg_list.json'), encoding='utf-8'))
cache = os.path.join(work, 'openepg_txt'); os.makedirs(cache, exist_ok=True)

def fetch(url, path):
    if os.path.exists(path) and os.path.getsize(path) > 0:
        return open(path, encoding='utf-8', errors='replace').read()
    req = urllib.request.Request(url, headers={'User-Agent': 'Mozilla/5.0'})
    try:
        data = urllib.request.urlopen(req, timeout=30).read().decode('utf-8', 'replace')
    except Exception as e:
        print('ERR', url, e); return ''
    open(path, 'w', encoding='utf-8').write(data)
    time.sleep(0.3)
    return data

def deaccent(s):
    return ''.join(c for c in unicodedata.normalize('NFD', s) if unicodedata.category(c) != 'Mn')

# group-title de la lista -> nombre base del país en open-epg
COUNTRY = {
    'república dominicana': 'dominican', 'estados unidos': 'united states', 'españa': 'spain', 'brasil': 'brazil',
    'méxico': 'mexico', 'mexico': 'mexico', 'perú': 'peru', 'turkiye': 'turkey', 'reino unido': 'united kingdom',
    'alemania': 'germany', 'francia': 'france', 'italia': 'italy', 'canadá': 'canada', 'suecia': 'sweden',
    'rusia': 'russia', 'ucrania': 'ukraine', 'polonia': 'poland', 'rumania': 'romania', 'grecia': 'greece',
    'países bajos': 'netherlands', 'bélgica': 'belgium', 'suiza': 'switzerland', 'austria': 'austria',
    'colombia': 'colombia', 'chile': 'chile', 'argentina': 'argentina', 'venezuela': 'venezuela', 'ecuador': 'ecuador',
    'bolivia': 'bolivia', 'paraguay': 'paraguay', 'uruguay': 'uruguay', 'panamá': 'panama', 'costa rica': 'costa rica',
    'guatemala': 'guatemala', 'honduras': 'honduras', 'el salvador': 'el salvador', 'puerto rico': 'puerto rico',
    'portugal': 'portugal', 'japón': 'japan', 'corea del sur': 'korea', 'india': 'india', 'turquía': 'turkey',
    'hungría': 'hungary', 'república checa': 'czech', 'chequia': 'czech', 'eslovaquia': 'slovakia',
    'croacia': 'croatia', 'serbia': 'serbia', 'bulgaria': 'bulgaria', 'dinamarca': 'denmark', 'noruega': 'norway',
    'finlandia': 'finland', 'irlanda': 'ireland', 'israel': 'israel', 'egipto': 'egypt', 'sudáfrica': 'south africa',
    'australia': 'australia', 'nueva zelanda': 'new zealand', 'jamaica': 'jamaica', 'trinidad y tobago': 'trinidad',
    'catar': 'qatar', 'qatar': 'qatar', 'arabia saudita': 'saudi arabia', 'marruecos': 'morocco', 'indonesia': 'indonesia',
    'malasia': 'malaysia', 'singapur': 'singapore', 'tailandia': 'thailand', 'vietnam': 'vietnam', 'china': 'china',
    'hong kong': 'hong kong', 'taiwán': 'taiwan', 'pakistán': 'pakistan', 'nigeria': 'nigeria', 'kenia': 'kenya',
    'ghana': 'ghana', 'eslovenia': 'slovenia', 'lituania': 'lithuania', 'letonia': 'latvia', 'estonia': 'estonia',
    'islandia': 'iceland', 'luxemburgo': 'luxembourg', 'malta': 'malta', 'chipre': 'cyprus', 'albania': 'albania',
    'bosnia y herzegovina': 'bosnia', 'macedonia del norte': 'macedonia', 'montenegro': 'montenegro',
    'moldavia': 'moldova', 'georgia': 'georgia', 'mongolia': 'mongolia', 'uzbekistán': 'uzbekistan', 'barbados': 'barbados',
}

def country_key(name):
    n = name.strip().lower()
    if n in COUNTRY: return COUNTRY[n]
    return deaccent(n)

# open-epg: país base -> lista de (archivo, id)
by_country = collections.defaultdict(list)
files = {}
for item in lst:
    url = item['url']
    fname = url.rsplit('/', 1)[-1].replace('.xml', '')
    base = re.sub(r'\s*\d+$', '', item['cou']).strip().lower()
    txt_url = (url.replace('files', 'merged') if item.get('typ') == '2' else url) + '.txt'
    txt = fetch(txt_url, os.path.join(cache, fname + '.txt'))
    ids = [l.split(';')[0].strip() for l in txt.splitlines() if l.strip()]
    if not ids: continue
    files[fname] = url + '.gz'
    for cid in ids:
        by_country[base].append((fname, cid))

STOP = {'canal', 'channel', 'de', 'del', 'la', 'el', 'los', 'las', 'the', 'tv', 'television', 'televisión', 'hd', 'sd', 'fhd',
        'uhd', '4k', 'y', 'and', 'en', 'vivo', 'live', 'do', 'us', 'es', 'mx', 'latin', 'america', 'latinoamerica',
        'centroamerica', 'internacional'}
COUNTRY_WORDS = {'republica', 'dominicana', 'dominican', 'republic'}

def tokens(name, country_words):
    n = deaccent(name.lower()).replace('&amp;', '&')
    n = re.sub(r'\.[a-z]{2}$', '', n)  # sufijo de país del id (".do")
    toks = re.findall(r'[a-z]+|\d+', n)
    return {t for t in toks if t not in STOP and t not in country_words}

def nums(ts): return {t for t in ts if t.isdigit()}

def compact(ts): return ''.join(sorted(ts)) if len(''.join(ts)) >= 3 else None

def variants(cid, cw):
    """Formas del nombre de la guía: completo, sin "Canal N de", solo lo de fuera o de dentro del paréntesis."""
    n = deaccent(cid.lower()).replace('&amp;', '&')
    n = re.sub(r'\.[a-z]{2}$', '', n)
    forms = {n, re.sub(r'\bcanal \d+ de\b', ' ', n)}
    for f in list(forms):
        forms.add(re.sub(r'\(.*?\)', ' ', f))
        for inner in re.findall(r'\((.*?)\)', f):
            forms.add(inner)
    out = []
    for f in forms:
        t = tokens(f, cw)
        if t and t not in out: out.append(t)
    return out

m3u = open(m3u_path, encoding='utf-8').read()
result = {}
stats = collections.Counter()
for line in re.findall(r'#EXTINF[^\n]*', m3u):
    tvg = re.search(r'tvg-id="([^"]+)"', line)
    grp = re.search(r'group-title="([^"]+)"', line)
    name = line.rsplit(',', 1)[-1].strip()
    if not tvg or not grp: continue
    base = tvg.group(1).split('@')[0]
    if base in result: continue
    ck = country_key(grp.group(1))
    cands = by_country.get(ck)
    if not cands: stats['sin_pais'] += 1; continue
    cw = COUNTRY_WORDS | set(deaccent(ck).split())
    a = tokens(re.sub(r'\(.*?\)', ' ', name), cw) or tokens(name, cw)
    if not a: continue
    best, best_score, tie = None, 0, False
    for fname, cid in cands:
        score = 0
        for b in variants(cid, cw):
            # Solo nombres equivalentes: mismas palabras, o mismas letras sin espacios ("Number 1" = "NUMBER1")
            if a == b: score = 3
            elif compact(a) is not None and compact(a) == compact(b): score = max(score, 2)
        if not score: continue
        if score > best_score: best, best_score, tie = (fname, cid), score, False
        elif score == best_score and best and best[1] != cid: tie = True
    if best and not tie:
        result[base] = list(best); stats['ok'] += 1
    else:
        stats['no'] += 1

used = sorted({v[0] for v in result.values()})
json.dump({'source': 'open-epg.com', 'files': {f: files[f] for f in used}, 'channels': dict(sorted(result.items()))},
          open(out_path, 'w', encoding='utf-8'), ensure_ascii=False, indent=0)
print(stats, 'archivos usados', len(used))
for k in ['Telemicro.dr', 'Canal7.dr', 'TeleAntillas.dr', 'Telesistema11.dr', 'Telecentro.dr', 'ColorVision.do', 'Antena21.do', 'Digital15.dr']:
    print(k, result.get(k))
