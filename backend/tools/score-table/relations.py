"""告示と通知から読み取った規則を、部ごとの CSV に書き出す。
python3 -I relations.py <告示のページのフォルダ> <通知の文字> <項目の CSV のフォルダ> <出力のフォルダ>"""
import collections, csv, glob, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import circular, rules
from notice import read

HERE = os.path.dirname(os.path.abspath(__file__))
COLUMNS = ('kind', 'item', 'other', 'period', 'keeps', 'count', 'exception', 'basis')

def tsv(name):
    return [line.rstrip('\n').split('\t') for line in open(os.path.join(HERE, name), encoding='utf8') if line.strip() and not line.startswith('#')]

def items_of(folder):
    return [row for path in sorted(glob.glob(os.path.join(folder, '*.csv'))) for row in csv.DictReader(open(path, encoding='utf8'))]

def expander(sections, roots):
    notes = {rules.label_path(n): n for r in roots for n in r.walk() if rules.label_path(n)}
    def expand(text):
        out = []
        for name in filter(None, text.split('、')):
            m = re.match(r'^(-?)([A-Z]\d{3}(?:-\d+)*)~([A-Z]\d{3}(?:-\d+)*)$', name)
            if m: out += [m.group(1) + s for s in sections[sections.index(m.group(2)):sections.index(m.group(3)) + 1]]
            elif name.startswith('@'): out += rules.listed(notes[name[1:]], roots)[0]
            else: out.append(name)
        return out
    return expand

def matches(key, items):
    """規則のキーが指す項目。区分や部を指したときは、注と通則の加算を入れない"""
    if key.endswith('/注*'): return [i for i in items if i['key'].startswith(key[:-1])]
    exact = key.startswith('='); key = key.lstrip('=')
    if exact: return [i for i in items if i['key'] == key]
    if '/注' in key or '通則' in key: return [i for i in items if re.match(re.escape(key) + r'(?!\d)', i['key'])]
    plain = [i for i in items if '/注' not in i['key'] and '通則' not in i['key']]
    if len(key) == 1: return [i for i in plain if i['sectionCode'][0] == key]
    if '/' not in key: return [i for i in plain if i['sectionCode'] == key]
    return [i for i in plain if re.match(re.escape(key) + r'(?!\d)', i['key'])]

def main(pages, circular_text, folder, output):
    items = items_of(folder); rules.load_names(folder)
    roots = read(pages); sections = [r.label for r in roots if re.match(r'^[A-Z]\d{3}', r.label)]
    expand = expander(sections, roots)
    dropped = {(c[0], c[1]) for c in tsv('rules-drop.tsv')}
    found = []
    def add(kind, item, other, period, keeps, count, exception, basis):
        if item != other: found.append([kind, item, other, period, keeps, count, '例外' if exception else '', basis])
    for c in tsv('rules-hand.tsv'):
        kind, a, b, period, keeps, count, exception, basis = (c + [''] * 8)[:8]
        mine, others = expand(a), expand(b)
        if kind == 'どれか一つ':
            for i, x in enumerate(mine):
                for y in mine[i + 1:]: add('背反', x, y, period, keeps, '', exception, basis)
        elif kind == '回数':
            for x in mine: add(kind, x, '', period, '', count, exception, basis)
        else:
            for x in mine:
                if kind == '包括': add(kind, x, '、'.join(others), period, '', '', exception, basis); continue
                for y in others: add(kind, x, y, period, keeps, '', exception, basis)
    for r in rules.extract(roots) + rules.extract_circular(circular.read(circular_text), roots):
        if (r.kind, r.basis) in dropped: continue
        for x in r.items:
            # 注そのものが項目でないとき（含まれるものの注など）は、その注の付いた項目の話とする
            if '/注' in x and not matches(x, items) and matches(x[:x.index('/注')], items): x = x[:x.index('/注')]
            if r.kind == '回数': add(r.kind, x, '', r.scope, '', r.count, r.exception, r.basis); continue
            if r.kind == '包括': add(r.kind, x, '、'.join(y for y in r.others if matches(y, items)), r.scope or '日', '', '', r.exception, r.basis); continue
            for y in r.others:
                period = r.scope or ('月' if r.kind == '背反' and rules.monthly(x, y) else '日')
                add(r.kind, x, y, period, r.keeps, '', r.exception, r.basis)
    # 同じ組は 1 行だけ。手で書いたものを先にする。回数が違うときは多いほうを取り、例外ありとする
    rows, seen = [], {}
    unknown = {}
    for row in found:
        names = row[2].split('、') if row[0] == '包括' else row[2:3]
        for key in row[1:2] + names:
            if key and key not in unknown and not matches(key.lstrip('-'), items): unknown.update({key: row[7]})
        if row[0] == '包括': row[2] = '、'.join(k for k in names if k not in unknown)
        if row[1] in unknown or row[2] in unknown or row[0] != '回数' and not row[2]: continue
        pair = tuple(sorted(row[1:3])) if row[0] == '背反' else tuple(row[1:3])
        mark = (row[0], pair, row[3])
        if mark in seen:
            old = seen[mark]
            if row[0] == '回数' and old[5] != row[5]: old[5] = str(max(int(old[5]), int(row[5]))); old[6] = '例外'
            continue
        seen[mark] = row; rows.append(row)
    os.makedirs(output, exist_ok=True)
    chapters = collections.defaultdict(list)
    for row in rows: chapters[row[1].lstrip('=')[0]].append(row)
    for chapter, part in sorted(chapters.items()):
        with open(os.path.join(output, chapter + '.csv'), 'w', encoding='utf8', newline='') as f:
            w = csv.writer(f, lineterminator='\n'); w.writerow(COLUMNS); w.writerows(part)
    print({c: len(p) for c, p in sorted(chapters.items())}, collections.Counter(r[0] for r in rows))
    if unknown: print('点数表にない項目:', '、'.join(f'{k}（{n}）' for k, n in sorted(unknown.items())))

if __name__ == '__main__': main(*sys.argv[1:])
