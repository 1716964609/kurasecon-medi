"""NDB オープンデータの医科診療行為（zip）から、コード、区分番号、名前、点数を取り出す。使い方：python3 -I ndb.py <zip> <出力の json>"""
import zipfile,io,re,sys,json
import xml.etree.ElementTree as ET
N='{http://schemas.openxmlformats.org/spreadsheetml/2006/main}'
def sheets(data):
    z=zipfile.ZipFile(io.BytesIO(data))
    ss=[]
    if 'xl/sharedStrings.xml' in z.namelist():
        for si in ET.fromstring(z.read('xl/sharedStrings.xml')).findall(N+'si'):
            ss.append(''.join(t.text or '' for t in si.iter(N+'t') if True))
    for n in sorted(x for x in z.namelist() if x.startswith('xl/worksheets/sheet')):
        rows=[]
        for r in ET.fromstring(z.read(n)).iter(N+'row'):
            d={}
            for c in r.findall(N+'c'):
                col=re.match('[A-Z]+',c.get('r'))[0]; v=c.find(N+'v')
                if c.get('t')=='inlineStr': val=''.join(t.text or '' for t in c.iter(N+'t'))
                elif v is None: continue
                else: val=ss[int(v.text)] if c.get('t')=='s' else v.text
                d[col]=val
            rows.append(d)
        yield n,rows
if __name__=='__main__':
    z=zipfile.ZipFile(sys.argv[1]); out={}
    for x in z.infolist():
        f=x.filename
        try: f=f.encode('cp437').decode('cp932')
        except Exception: pass
        if '診療月別' not in f or not f.endswith('xlsx'): continue
        for n,rows in sheets(z.read(x)):
            cls=None
            for d in rows:
                for col,v in d.items():
                    if re.fullmatch(r'\d{9}',v or ''):
                        i=ord(col)-65; L=lambda k:d.get(chr(65+k))
                        prev={k:v for k,v in d.items() if len(k)==1 and k<chr(ord('A')+i+3)}
                        if prev.get('A'): cls=prev.get('A')
                        out[v]=(cls,prev.get('B'),L(i+1),L(i+2),f); break
    json.dump(out,open(sys.argv[2],'w'),ensure_ascii=False)
    print(len(out)); print(list(out.items())[:5])
