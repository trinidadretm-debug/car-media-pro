# Extrae {archivo: [(id, [display-names], n_programas_futuros)]} de cada guía XMLTV
import gzip,json,sys,os,re,glob,datetime
import xml.etree.ElementTree as ET
d=sys.argv[1]; out={}
now=datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%d%H%M%S')
for f in sorted(glob.glob(d+'/*.xml.gz')):
    ch={};cnt={}
    try:
        for ev,el in ET.iterparse(gzip.open(f),events=('end',)):
            if el.tag=='channel':
                ch[el.get('id')]=[x.text for x in el.findall('display-name') if x.text]; el.clear()
            elif el.tag=='programme':
                if el.get('stop','')[:14]>now: cnt[el.get('channel')]=cnt.get(el.get('channel'),0)+1
                el.clear()
    except Exception as e: print('ERR',f,e,file=sys.stderr)
    out[os.path.basename(f)]=[(k,v,cnt.get(k,0)) for k,v in ch.items()]
    print(os.path.basename(f),len(ch),sum(1 for k in ch if cnt.get(k)),file=sys.stderr)
json.dump(out,open(sys.argv[2],'w',encoding='utf-8'),ensure_ascii=False)
