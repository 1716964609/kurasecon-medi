"""章ごとの CSV を書き出す。使い方：python3 -I build.py <告示のページ> <ndb.json> <出力先> [手元のマスター]"""
import collections, csv, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from codes import *
import choices, columns, scope

HERE = os.path.dirname(os.path.abspath(__file__))
# 枚数で点数が変わる撮影と写真診断（告示 第４部 第１節 通則 ３）。２～５枚目は半分
IMAGES = {'E001/3': '36', 'E002/1イ': '30', 'E002/3イ': '72', 'E002/3ロ': '77'}
COLUMNS = ['key', 'code', 'codeOrigin', 'name', 'points', 'pointType', 'categoryCode', 'sectionCode', 'basis', 'stepFrom', 'stepTo', 'stepSize', 'stepPoints']
MORE = ['kana', 'itemKind', 'setting', 'facility', 'ageFrom', 'ageTo', 'blocksOutpatientManagement', 'judgmentGroup', 'testGroup', 'needsNotification', 'criterion', 'dpcBundled', 'choice']
ORDER = 'ABCDEFGHIJKLMNO'
def category(section):
    """診療識別。記載要領の区分に合わせる"""
    c, n = section[0], int(section[1:4] or 0) if len(section) > 1 else 999
    if c == 'A': return '110' if n == 0 else '120' if n < 100 else '920' if 300 <= n < 400 else '900'
    if c == 'F': return {0: '210', 100: '250', 200: '210', 400: '800', 500: '270'}.get(n, '250')
    if c == 'G': return {0: '310', 1: '320'}.get(n, '330')
    return {'B': '130', 'C': '140', 'D': '600', 'E': '700', 'H': '800', 'I': '800', 'J': '400', 'K': '500', 'L': '540', 'M': '800', 'N': '600', 'O': '800'}[c]

def wide(s):
    """名前は全角にそろえる。「,」は使わない"""
    s = s.replace(',', '、')
    return ''.join(chr(ord(c) + 0xFEE0) if '!' <= c <= '~' else c for c in s).replace('　', ' ').replace(' ', '　').strip('　')

def basis(key):
    head, _, rest = key.partition('/')
    return '告示 ' + wide(head) + (' ' + wide(rest).replace('／', ' ') if rest else '')

def part(key):
    """区分番号と番号まで"""
    return '/'.join(key.split('/')[:2])

def verified(path):
    """手元のマスターの点数と項番。なければ空"""
    if not path: return {}
    return {r[2]: (float(r[11]), r[84] + r[91], int(r[93] or 0)) for r in csv.reader(open(path, encoding='cp932'))}

def main(pages, ndb_path, out, master=None):
    table, skipped = rows(pages)
    fixed = {r['key']: r for r in csv.DictReader(open(os.path.join(HERE, 'fixed.csv'), encoding='utf8'))}
    table = named(expand([r for r in table if r.key]))
    # 告示の字（「―」や半角）と fixed.csv の字（「－」や全角）の違いで、同じ項目が二重にならないようにする
    written = {(part(k), norm(f['name'])): k for k, f in fixed.items() if '注' not in k}
    for r in table:
        if '注' not in r.key: r.key = written.get((part(r.key), norm(r.name)), r.key)
    taken = {r['code'] for r in fixed.values()}
    done, left = assign(table, ndb_path, taken=taken, skip=set(fixed))
    borrowed_rows = borrowed(table, done, left, fixed.values()); used = {c for _, c in borrowed_rows}
    site_rows, replaced = sites(table, done, [c for c in left if c[0] not in used])
    names = {x[0]: x[3] for x in ndb(ndb_path)}
    memo_path = os.path.join(HERE, 'codes.tsv')
    memo = dict(l.rstrip('\n').split('\t') for l in open(memo_path, encoding='utf8')) if os.path.exists(memo_path) else {}
    official = verified(master); dropped = []
    result = []
    def add(r, code):
        if r.key in fixed: return
        if r.key in memo: code = memo[r.key] if memo[r.key][0] != '9' else None
        if code and official and code not in official: dropped.append((r.key, code)); code = None
        if code and code in official:
            points, section, item = official[code]
            number = re.match(r'^[^/]+/(\d+)', r.key)
            same = r.key[0] in 'AB' and r.key.startswith(('B001-3/', 'B001/')) or not number or item == int(number.group(1)) or r.key.startswith(('N002/', 'D006-4/'))
            home = '通則' in r.key or section == r.section[:4] or r.section in ('A001', 'A002') and section == 'A000'
            if points != r.points or not same or not home: dropped.append((r.key, code)); code = None
        name = r.name
        if code and ('注' in r.key and (len(name) > 70 or re.search(r'場合(?:の加算)?(?:（|$)', name))): name = names[code]
        result.append([r.key, code, 'NDB' if code else '見本', wide(name), r.points, r.kind, category(r.section), r.section, basis(r.key)] + [''] * 4)
    for i, r in enumerate(table):
        if i not in replaced: add(r, done.get(i, (None,))[0])
    for r, c in borrowed_rows + site_rows: add(r, c)
    for f in fixed.values(): result.append([f.get(c, '') or '' for c in COLUMNS])
    for row in result:
        if row[0] in IMAGES: row[COLUMNS.index('stepFrom'):COLUMNS.index('stepPoints') + 1] = ['1', '5', '1', IMAGES[row[0]]]
    # 一度決めたコードは codes.tsv に残し、次も同じものを使う。見本のコードは、本物と重ならない 9 で始める
    memo_path = os.path.join(HERE, 'codes.tsv')
    count = collections.Counter(c[:6] for c in memo.values() if c[0] == '9')
    for row in result:
        if row[1] or row[0] in fixed: memo[row[0]] = row[1]
        if row[1]: continue
        if row[0] not in memo:
            section = row[7]; stem = '9%02d%s' % (ORDER.index(section[0]) + 1, (section[1:4] or '999'))
            count[stem] += 1; assert count[stem] < 1000, stem
            memo[row[0]] = stem + '%03d' % count[stem]
        row[1] = memo[row[0]]
    open(memo_path, 'w', encoding='utf8').writelines(f'{k}\t{v}\n' for k, v in sorted(memo.items()))
    def order(row):
        return [int(x) if x.isdigit() else x for x in re.findall(r'\d+|\D', row[7])] and (row[7][:4], [int(x) for x in re.findall(r'\d+', row[7])])
    place = {r.key: i for i, r in enumerate(table)}
    def near(key):
        while key and key not in place: key = key.rpartition('/')[0]
        return place.get(key, 10 ** 9)
    result.sort(key=lambda r: (r[7][0], len(r[7]) > 1, order(r), near(r[0]), r[0]))
    more = columns.Columns(pages)
    for row, kana in zip(result, columns.readings([r[3] for r in result])):
        found = more.of(row[0], row[3], row[7]); row += [kana] + [found[c] for c in MORE[1:-2]] + [{True: '1', False: '0', None: ''}[scope.bundled(row[0], row[7])]]
    chosen = choices.of([(r[0], r[7], r[COLUMNS.index('stepPoints') + 2], r[3]) for r in result])
    for row in result: row.append(chosen.get(row[0], ''))
    os.makedirs(out, exist_ok=True)
    for chapter in ORDER:
        with open(os.path.join(out, chapter + '.csv'), 'w', encoding='utf8') as f:
            f.write(','.join(COLUMNS + MORE) + '\n')
            for r in result:
                if r[7][0] == chapter:
                    assert not any(',' in str(x) for x in r), r
                    f.write(','.join(str(x) for x in r) + '\n')
    return result, skipped, dropped

if __name__ == '__main__':
    result, skipped, dropped = main(*sys.argv[1:])
    for name, i in (('key', 0), ('code', 1)):
        twice = [k for k, n in collections.Counter(r[i] for r in result).items() if n > 1]
        if twice: print('重複', name, len(twice), twice[:10])
    print('行', len(result), '種類', dict(collections.Counter(r[5] or '点数' for r in result)), 'コード', dict(collections.Counter(r[2] for r in result)))
    print('部ごと', dict(collections.Counter(r[7][0] for r in result))); print('最長の名前', max(len(r[3]) for r in result))
    print('読み取れなかった注', len(skipped), [s[0] for s in skipped]); print('コードを外した行', len(dropped))
