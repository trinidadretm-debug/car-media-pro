"""Coloca los canales dominicanos principales en la posición que coincide con su número.

Uso (desde la raíz del proyecto): python -I scripts_tv/ordenar_rd.py
Escribe las dos listas. Si un canal no está en la lista, su hueco lo ocupa otro canal dominicano,
así los demás conservan su número.
"""
import re

LISTAS = ("iptv_Global.m3u", "app/src/main/assets/iptv_Global.m3u")
NUMEROS = {
    1: "A7 TV HD", 2: "Mega Cine TV HD", 3: "Ahora TV HD", 4: "Canal 17 RTVD", 5: "Telemicro HD", 6: "Nitida TV HD",
    7: "Antena Latina", 8: "Telemax HD", 9: "Color Visi", 10: "Teleantillas", 11: "Telesistema", 12: "JARABACOA TV HD",
    13: "Telecentro HD", 14: "Canal Catorce", 15: "Digital 15", 16: "Vegavision Canal 18", 17: "Vallevision Canal 10",
    18: "Microvision 10", 19: "Cinevision Canal 19", 20: "Tiguerito TV HD", 21: "Antena 21", 33: "Super Canal HD",
    37: "CDN 37", 39: "Coral 39", 47: "Ame 47", 65: "Canal del Sol", 70: "Carivision",
}

texto = open(LISTAS[0], encoding="utf-8", newline="").read()
partes = re.split(r"(?m)^(?=#EXTINF)", texto)
cabecera, canales = partes[0], [p if p.endswith("\n") else p + "\n" for p in partes[1:]]
nombre = lambda c: c.split("\n", 1)[0].rsplit(",", 1)[-1].strip()
rd = [c for c in canales if 'group-title="República Dominicana"' in c]
otros = [c for c in canales if 'group-title="República Dominicana"' not in c]

fijos = {}
for num, inicio in NUMEROS.items():
    c = next((c for c in rd if nombre(c).startswith(inicio)), None)
    if c:
        fijos[num] = c
usados = {id(c) for c in fijos.values()}
libres = iter([c for c in rd if id(c) not in usados])
orden = [fijos[n] if n in fijos else next(libres, None) for n in range(1, len(rd) + 1)]
orden = [c for c in orden if c] + list(libres)
assert sorted(orden) == sorted(rd), "se perdería algún canal"
for ruta in LISTAS:
    open(ruta, "w", encoding="utf-8", newline="").write(cabecera + "".join(orden + otros))
for n in NUMEROS:
    print(n, nombre(orden[n - 1]), "" if n in fijos else f"(falta {NUMEROS[n]})")
