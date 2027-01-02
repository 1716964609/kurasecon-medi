"""DPC 電子点数表から、分類と定義表の取り込み用のファイルを作る。使い方は README.md"""
import collections, csv, gzip, io, os, re, sys, unicodedata
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.environ.get('WORKBOOK', os.path.join(HERE, '..', 'price-lists')))
from workbook import book

CONDITIONS = {'1': ('年齢', '歳'), '2': ('JCS', ''), '3': ('出生時体重', 'g'), '4': ('Burn Index', ''), '5': ('GAF', ''), '7': ('妊娠週数', '週'), '8': ('分娩時出血量', 'ml')}
LIMIT = re.compile(r'\([^()]*(限る|除く)。\)')
RADIATION = ['PM000$', 'PM001$', 'PM002$', 'PM003$', 'PM004$']  # 第12部のうち、血液照射（M005）を除く


def nfkc(text): return unicodedata.normalize('NFKC', text).replace(',', '、')  # 出力の CSV に「,」を含めない
def name_of(text): return re.sub(r'[\s・]', '', nfkc(text))
def at(row, i): return row[i].strip() if i < len(row) else ''
def code_of(text): return nfkc(text).strip().upper()


class Medicines:
    """ダミーコードの名称を、薬価の一覧にある成分のコード（先頭の 7 桁）に結び付ける"""
    def __init__(self, path, atoms):
        self.found = collections.defaultdict(set)
        ingredients = collections.defaultdict(set)
        self.parts = collections.defaultdict(set)
        with gzip.open(path, 'rt', encoding='utf-8') as f:
            for row in csv.DictReader(f):
                if row['ingredient'] and row['listCode']:
                    ingredients[name_of(row['ingredient'])].add(row['listCode'][:7])
                    self.parts[frozenset(name_of(re.sub(r'（遺伝子組換え）|［.*?］', '', x)) for x in row['ingredient'].split('・'))].add(row['listCode'][:7])
        groups, fixed = {}, set()
        for line in open(os.path.join(HERE, 'groups.tsv'), encoding='utf-8'):
            if line[0] != '#' and line.strip():
                name, pattern, *code = line.rstrip('\n').split('\t')
                if pattern[0] == '=': self.found[name].add(pattern[1:]); fixed.add(name)
                else: groups[name] = (re.compile(pattern), re.compile(code[0]))
        plain = {a.replace('/', ''): a for a in atoms if a not in groups and a not in fixed}
        longest = sorted(plain, key=len, reverse=True)
        for ingredient, codes in ingredients.items():
            base = re.sub(r'\(遺伝子組換え\)|\[.*?\]', '', ingredient)
            for name, (pattern, code) in groups.items():
                if pattern.search(base): self.found[name] |= {c for c in codes if code.match(c)}
            match = next((a for a in longest if base.startswith(a)), None)
            # 名称にない成分が加わった配合剤は、別のものとして扱う
            if match and base[len(match):] in ('', *(s for s in [base[len(match):]] if re.fullmatch(r'(ヘミペンタ|[一二三])?(水和物)|(ヘミペンタ水和物)|リン酸エステルナトリウム|\(皮下注射\)|\(\d+\w+\)', s))): self.found[plain[match]] |= codes


def restricted(text, codes):
    """注記のうち、投与の方法の限定は、コードの 5～7 桁目（1～399 内用、400～699 注射、700～ 外用）で見分ける"""
    way = lambda c: int(c[4:7]) if c[4:7].isdigit() else 0
    if re.search('注射薬に限る|点滴静注用に限る|静注用に限る', text): return {c for c in codes if 400 <= way(c) < 700}, None
    if re.search('点眼薬を除く|外用薬を除く', text): return {c for c in codes if way(c) < 700}, None
    if '錠剤に限る' in text: return {c for c in codes if way(c) < 400}, None
    if '経腸用液に限る' in text: return {c for c in codes if way(c) >= 700 or c.startswith('1169')}, text
    return codes, text if LIMIT.search(text) else None


def ranges(row, first, condition, count):
    label, unit = CONDITIONS[condition]
    for i in range(first, first + 3 * count, 3):
        low, high, value = at(row, i), at(row, i + 1), at(row, i + 2)
        if not (low and high and value and low.isdigit()): break
        if int(high) - int(low) <= 1 and len(low) == 6: break  # 「不明」を表す行。いちばん下の区分と同じ値
        top = set(high) == {'9'}
        name = f'{int(high)}{unit}未満' if int(low) == 0 else f'{int(low)}{unit}以上' if top else f'{int(low)}{unit}以上{int(high)}{unit}未満'
        yield f'{condition}:{low}-{high}', f'{label} {name}', value


def main(workbook, medicines, out):
    sheets = {n.strip(): list(rows()) for n, rows in book(workbook)}
    def sheet(part): return sheets[next(n for n in sheets if part in nfkc(n))]
    def body(part): return [r for r in sheet(part)[2:] if re.fullmatch(r'\d\d', at(r, 0))]
    names = {at(r, 2): at(r, 3) for r in sheet('ダミーコード一覧')[5:] if at(r, 2)}
    limit_free = lambda c: re.sub('あり$', '', LIMIT.sub('', name_of(names[c])))
    treatments2, treatments1 = body('手術・処置等2'), body('手術・処置等1')
    used = {at(r, 5) for r in treatments2} | {at(r, i) for r in treatments1 for i in (6, 8)}
    dummies = [c for c in names if c in used and re.fullmatch(r'\d{4}', c)]
    hand = {}
    for line in open(os.path.join(HERE, 'treatments.tsv'), encoding='utf-8'):
        if line[0] != '#' and line.strip(): code, rule, _, *note = line.rstrip('\n').split('\t'); hand[code] = (rule, note[0] if note else None)
    split = lambda c: [x for x in re.split(r'\+|ありかつ', limit_free(c))]
    table = Medicines(medicines, {a for c in dummies if c not in hand for a in split(c)} | {'パリビズマブ', 'ニルセビマブ', 'メトトレキサート'})

    def rule_of(code):
        """決まりと注記。結び付ける薬がなければ、決まりは空"""
        if code in hand: return expand(hand[code][0]), hand[code][1]
        note, parts = None, []
        for atom in split(code):
            codes, note_ = restricted(nfkc(names[code]), table.found.get(atom, set())); note = note or note_
            if not codes: return '', None  # 薬価の一覧にない薬。処方できないので、当てはまることはない
            parts.append(['M' + c for c in sorted(codes)])
        return '|'.join('&'.join(x) for x in product(parts)), note

    def expand(rule):
        if '|' in rule: return '|'.join(expand(r) for r in rule.split('|'))
        terms = []
        for part in rule.split('&'):
            if part == 'RT': terms.append([[x] for x in RADIATION])
            elif part == '!RT': terms.append([['!' + x for x in RADIATION]])
            elif part.startswith('A:'): terms.append([['M' + c] for c in sorted(table.found[part[2:]])])
            else: terms.append([[part]])
        return '|'.join('&'.join(y for x in combo for y in x) for combo in product(terms))

    def product(lists):
        result = [[]]
        for xs in lists: result = [r + [x] for r in result for x in xs]
        return result

    rules = {c: rule_of(c) for c in dummies}
    unresolved = [c for c in dummies if not rules[c][0]]

    definitions, unknown = [], set()
    def add(major, kind, code, name, flag, priority=None, rule='', note=None): definitions.append([major, kind, code, nfkc(name)[:300], flag, priority or '', rule, note or ''])
    for r in body('ICD'): add(r[0] + r[1], 'ICD', code_of(r[3]), r[2], '0')
    for r in body('手術 ') if any('手術 ' in nfkc(n) for n in sheets) else body('6)手術'):
        codes = [code_of(at(r, i)) for i in range(7, 17, 2) if at(r, i)]
        unknown.update(c for c in codes if c.startswith('KK') and c not in ('KKK0', 'KKK1'))
        if codes[0] in ('KKK0', 'KKK1'): continue
        add(r[0] + r[1], '手術', '+'.join(codes), '＋'.join(at(r, i) for i in range(6, 16, 2) if at(r, i)), at(r, 5), at(r, 3))
    def treatment(r, kind, flag, priority, codes, label):
        codes = [code_of(c) for c in codes if c]
        rule, note = '', None
        if len(codes) == 1 and codes[0] in rules:
            rule, note = rules[codes[0]]
        elif any(c in PSEUDO for c in codes): rule = '|'.join('&'.join(x) for x in product([PSEUDO.get(c, ['P' + c]) for c in codes]))
        add(r[0] + r[1], kind, '+'.join(codes), label, flag, priority, rule, note)
    for r in treatments1: treatment(r, '手術・処置等１', at(r, 2), at(r, 3), [at(r, 4), at(r, 6), at(r, 8)], '＋'.join(x for x in (at(r, 5), at(r, 7)) if x))
    for r in treatments2: treatment(r, '手術・処置等２', at(r, 2), at(r, 3), [at(r, 5), at(r, 7)], at(r, 4) or at(r, 6))
    for r in body('定義副傷病名'): add(r[0] + r[1], '定義副傷病', code_of(r[5]), r[4], at(r, 3))
    for r in body('病態等分類'):
        add(r[0] + r[1], '病態等', f'1:{r[4]}-{r[5]}', at(r, 7) or CONDITIONS['1'][0] + f' {int(r[5])}歳未満', at(r, 2))
    for r in body('年齢、'if any('年齢、' in nfkc(n) for n in sheets) else '年齢'):
        for code, name, value in ranges(r, 4, at(r, 2), 5): add(r[0] + r[1], '年齢等', code, name, value)
    raw = [r for r in sheet('変換テーブル')[2:] if at(r, 1)]
    deciding = {(at(r, 3) + at(r, 4), i) for r in raw for i in range(18, 31) if at(r, i) not in ('', 'a')}
    def decides(r, i=2): return (r[0] + r[1], SEVERITIES[at(r, i)]) in deciding
    for r in body('10-1)'):
        if not decides(r): continue
        for code, name, value in ranges(r, 4, at(r, 2), 2): add(r[0] + r[1], '重症度等', code, name, value)
    for r in body('10-2)'):
        if not decides(r): continue
        for name, value in ((at(r, 4), at(r, 5)), (at(r, 6), at(r, 7))): add(r[0] + r[1], '重症度等', f'{at(r, 2)}:{value}', f'{nfkc(at(r, 3))}：{name}' if at(r, 2) == '8' else name, value)
    for major in {r[0] + r[1] for r in body('10-3)')}:
        for name, value in (('軽症', '0'), ('重症', '1')): add(major, '重症度等', f'9:{value}', name, value)
    for r in body('10-4)'):
        if decides(r, 4): add(r[0] + r[1], '重症度等', f'{at(r, 4)}:{at(r, 6)}', at(r, 7), at(r, 2))
    # 出来高算定手術等コード：K などの番号があれば手術と検査、番号がなければ告示別表一の薬剤（効能で決まる）。番号も薬もない行（短期滞在手術等基本料３）は除く
    unlisted = []
    for r in sheet('13)')[2:]:
        if not re.fullmatch(r'0[01]', at(r, 0)): continue
        if re.match(r'[A-Z]', at(r, 1)): definitions.append(['', '出来高', code_of(r[1]), nfkc(at(r, 2))[:300], at(r, 0), '', '', '']); continue
        label = re.split('（当該薬剤|（医薬品医療機器等法|（令和', at(r, 2))[0]
        parts = frozenset(name_of(re.sub(r'（(遺伝子組換え|[^（）]*限る。)）', '', x)) for x in label.split('／'))
        codes = restricted(nfkc(label), table.parts.get(parts, set()))[0]
        if codes: definitions.append(['', '出来高', '薬', nfkc(label)[:300], '08', '', '|'.join('M' + c for c in sorted(codes)), ''])
        elif '別表第十一の三' not in label: unlisted.append(nfkc(label)[:60])
    definitions = [list(x) for x in dict.fromkeys(map(tuple, definitions))]

    merged, bundled = collections.defaultdict(set), {}
    for r in raw:
        merged[at(r, 1)].add(at(r, 15)); bundled[at(r, 1)] = at(r, 2) == '1'
    classifications = []
    for r in sheet('診断群分類点数表'):
        code = at(r, 2)
        if len(code) != 14: continue
        branches = [f'{label}{at(r, i)}' for label, i in (('手術：', 4), ('手術・処置等１：', 5), ('手術・処置等２：', 6), ('定義副傷病：', 7), ('', 8)) if at(r, i)]
        name = nfkc(at(r, 3)) + (f'（{"、".join(nfkc(b) for b in branches)}）' if branches else '')
        values = merged[code] if code[10] != 'x' and merged[code] != {code[10]} else set()
        classifications.append([code, name[:300], *(at(r, i) if at(r, i).isdigit() else 0 for i in range(9, 15)), ''.join(sorted(values)), '' if bundled[code] else 1])
    check(raw, classifications)
    os.makedirs(out, exist_ok=True)
    write(os.path.join(out, 'classifications.csv.gz'), ['code', 'diseaseName', 'day1', 'day2', 'day3', 'points1', 'points2', 'points3', 'treatmentValues', 'isFeeForService'], classifications)
    write(os.path.join(out, 'definitions.csv.gz'), ['majorCode', 'kind', 'code', 'name', 'branchFlag', 'priority', 'rule', 'note'], definitions)
    print('分類', len(classifications), 'うち出来高', sum(1 for c in classifications if c[-1]))
    print('定義', dict(collections.Counter(d[1] for d in definitions)), '計', len(definitions))
    print('薬価の一覧にないので、当てはまらないダミーコード', len(unresolved), [f'{c} {nfkc(names[c])}' for c in unresolved])
    print('薬価の一覧にない、出来高の薬', unlisted)
    print('項目に結び付けない記号', sorted(unknown | {c for d in definitions for c in d[2].split('+') if c[:2] in ('KK', 'DD', 'EE') and not d[6]}))
    print('注記を医師が確かめるもの', [f'{c} {rules[c][1]}' for c in dummies if rules[c][0] and rules[c][1]])


def check(raw, classifications):
    """変換テーブルのどの組も、分類番号の桁の読み方で、ちょうど一つの同じ分類になることを確かめる"""
    by = collections.defaultdict(list)
    for c in classifications: by[c[0][:6]].append(c)
    for r in raw:
        first = lambda xs: next((x for x in xs if x), 'x')
        own = (first([at(r, 5)]), first(at(r, i) for i in range(6, 14)), at(r, 14), at(r, 15), at(r, 16), at(r, 17), first(at(r, i) for i in range(18, 31)))
        def fits(c):
            code = c[0]
            digits = (code[6], code[7], code[8:10], code[10], code[11], code[12], code[13])
            return all(set(d) == {'x'} or v in ('x', 'a') or (v in c[8] if i == 3 and c[8] else d == v) for i, (d, v) in enumerate(zip(digits, own)))
        found = [c[0] for c in by[at(r, 3) + at(r, 4)] if fits(c)]
        if found != [at(r, 1)]: raise SystemExit(f'変換テーブルと違います：{at(r, 1)} {own} {found}')


# 電子点数表が加算などに付けた記号と、点数表の項目（注の番号）。根拠は、それぞれの区分の注の名称
PSEUDO = {'DD01': ['PD206注3', 'PD206注4', 'PD206注5'], 'DD02': ['PD308注1'], 'EE01': ['PE002注3']}
# 重症度等の条件の区分と、変換テーブルの列
SEVERITIES = {'1': 18, '2': 19, '7': 20, '6': 21, '4': 22, '5': 23, '8': 24, '9': 25, '10': 25, '12': 27, '13': 28, '14': 29, '15': 30}


def write(path, rows_header, rows):
    text = io.StringIO(); w = csv.writer(text, lineterminator='\n', quoting=csv.QUOTE_NONE); w.writerow(rows_header); w.writerows(rows)
    with open(path, 'wb') as f:
        with gzip.GzipFile(fileobj=f, mode='wb', mtime=0, filename='') as z: z.write(text.getvalue().encode('utf-8'))


if __name__ == '__main__': main(*sys.argv[1:])
