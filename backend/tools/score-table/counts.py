"""NDB オープンデータの医科診療行為（zip）から、項目のコードと、1 年の算定回数（外来、入院、分けていないもの）だけを取り出す。
使い方：python3 -I counts.py <zip> <出力の csv.gz>"""
import gzip, io, re, sys, zipfile
import xml.etree.ElementTree as ET

N = '{http://schemas.openxmlformats.org/spreadsheetml/2006/main}'
R = '{http://schemas.openxmlformats.org/officeDocument/2006/relationships}id'


def sheets(data):
    """シートの名前と、行（列の番号から値へ）"""
    book = zipfile.ZipFile(io.BytesIO(data))
    texts = [''.join(t.text or '' for t in si.iter(N + 't')) for si in ET.fromstring(book.read('xl/sharedStrings.xml'))] if 'xl/sharedStrings.xml' in book.namelist() else []
    targets = {r.get('Id'): r.get('Target') for r in ET.fromstring(book.read('xl/_rels/workbook.xml.rels'))}
    for sheet in ET.fromstring(book.read('xl/workbook.xml')).iter(N + 'sheet'):
        rows = []
        for row in ET.fromstring(book.read('xl/' + targets[sheet.get(R)].split('xl/')[-1])).iter(N + 'row'):
            cells = {}
            for cell in row.iter(N + 'c'):
                value = cell.find(N + 'v')
                if value is None: continue
                column = 0
                for letter in re.match('[A-Z]+', cell.get('r'))[0]: column = column * 26 + ord(letter) - 64
                cells[column] = texts[int(value.text)] if cell.get('t') == 's' else value.text
            rows.append(cells)
        yield sheet.get('name'), rows


def main(path, out):
    counts = {}; archive = zipfile.ZipFile(path)
    for info in archive.infolist():
        name = info.filename if info.flag_bits & 0x800 else info.filename.encode('cp437').decode('cp932')
        if '診療月別' not in name or not name.endswith('.xlsx'): continue
        for sheet, rows in sheets(archive.read(info)):
            place = 0 if '外来' in sheet else 1 if '入院' in sheet else 2
            total = next((c for row in rows[:6] for c, v in row.items() if str(v).strip().startswith('総計')), None)
            if total is None: sys.exit(f'総計の列がありません：{name} {sheet}')
            for row in rows:
                code = next((v for c, v in row.items() if c < total and re.fullmatch(r'1\d{8}', v or '')), None)
                if code and re.fullmatch(r'[\d.E+]+', row.get(total, '')): counts.setdefault(code, [0, 0, 0])[place] += int(float(row[total]))
    with open(out, 'wb') as raw, gzip.GzipFile(filename='', fileobj=raw, mode='wb', mtime=0) as f:
        f.write(b'code,outpatient,inpatient,both\n')
        for code, v in sorted(counts.items()): f.write(f'{code},{v[0]},{v[1]},{v[2]}\n'.encode())
    print('コード', len(counts), '回数', [sum(v[i] for v in counts.values()) for i in range(3)])


if __name__ == '__main__': main(*sys.argv[1:])
