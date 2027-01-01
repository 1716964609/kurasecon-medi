import zipfile,re,sys
import xml.etree.ElementTree as T
N='{http://schemas.openxmlformats.org/spreadsheetml/2006/main}'
R='{http://schemas.openxmlformats.org/officeDocument/2006/relationships}id'
def col(r):
    n=0
    for c in re.match('[A-Z]+',r)[0]: n=n*26+ord(c)-64
    return n-1
def book(path):
    z=zipfile.ZipFile(path); ss=[]
    if 'xl/sharedStrings.xml' in z.namelist():
        for si in T.fromstring(z.read('xl/sharedStrings.xml')): ss.append(''.join(t.text or '' for e in si if e.tag!=N+'rPh' for t in e.iter(N+'t')))
    rel={r.get('Id'):r.get('Target') for r in T.fromstring(z.read('xl/_rels/workbook.xml.rels'))}
    for s in T.fromstring(z.read('xl/workbook.xml')).iter(N+'sheet'):
        p=rel[s.get(R)].lstrip('/'); p=p if p.startswith('xl/') else 'xl/'+p
        def rows(p=p):
            for row in T.fromstring(z.read(p)).iter(N+'row'):
                out=[]
                for c in row.iter(N+'c'):
                    i=col(c.get('r')); v=c.find(N+'v'); t=c.get('t')
                    x='' if v is None else v.text or ''
                    if t=='s' and x: x=ss[int(x)]
                    if t=='inlineStr': x=''.join(q.text or '' for q in c.iter(N+'t'))
                    out+=['']*(i-len(out)+1); out[i]=x
                yield out
        yield s.get('name'),rows
if __name__=='__main__':
    for f in sys.argv[1:]:
        print('#####',f)
        for name,rows in book(f):
            r=list(rows()); print('==',name,len(r))
            for x in r[:int(4)]: print([str(c)[:40] for c in x][:24])
