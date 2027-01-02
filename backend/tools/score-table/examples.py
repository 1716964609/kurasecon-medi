"""加算のルールごとに、条件に合う例と、合わない例を 1 件ずつ作る。

使い方：python3 -I tools/score-table/examples.py <score フォルダ> <出力の TSV>

ルールの条件と、点数表の列（年齢、入外、届出）から、条件の境目の例を選ぶ。境目は、その年齢になる日と、その前の日。
答え（付く、確かめる、付かない）は、ここで別に計算する。計算のプログラムの答えと違えば、テストが落ちる。
"""
import csv, glob, re, sys, unicodedata
from datetime import date, timedelta

score, output = sys.argv[1:3]
items = [r for f in sorted(glob.glob(f'{score}/items/*.csv')) for r in csv.DictReader(open(f))]
by_key = {r['key']: r for r in items}
FILES = ('rules-support.csv', 'rules-additions.csv')


# 通則の割合を掛ける相手の区分。区分の中の番号まで決めているものは、例には使わない
rates = {r['key']: '|'.join(t for t in r['targets'].split() if '/' not in t and not t.startswith('-')) for r in csv.DictReader(open(f'{score}/rates.csv'))}
def targets_of(key): return next((t for k, t in rates.items() if key.startswith(k)), None)


# 入院料の加算は、それを算定できる入院料があるときだけ付く。{加算: 入院料の集まり}
wards = {}
for g in csv.DictReader(open(f'{score}/wards.csv')):
    fees = [k for k in g['fees'].split('、') if k]
    for a in filter(None, g['additions'].split('、')):
        for k in by_key:
            if k == a or k.startswith(a + '/'): wards.setdefault(k, []).extend(fees)
def refused(key, present): return key in wards and not set(wards[key]) & set(present)


def is_base(row): return '注' not in row['key'] and '通則' not in row['key']
def keys_of(text):
    out = []
    for k in text.split():
        if k.endswith('*'): out += [r['key'] for r in items if r['key'].startswith(k[:-1])]
        elif k in by_key: out.append(k)
        else: out += [r['key'] for r in items if r['sectionCode'] == k and is_base(r)]
    return out


# 一緒に行ったものから数える条件。例では、同じ項目を回数だけ並べる
HOME_VISITS = '今月の訪問診療の回数'
def home_visits(present): return [k for k in present if k.startswith(('C001/1', 'C001-2')) and is_base(by_key[k])]


def terms_of(text):
    return [re.match(r'(.+?)(>=|<=|!=|=)(.+)$', t).groups() for t in text.split('; ') if t]


def section(s):
    """区分番号と、その中の番号に分ける"""
    s, _, item = s.partition('/'); m = re.match(r'([A-Z])([\d-]*)$', s)
    return m[1], [int(x) for x in m[2].split('-') if x], unicodedata.normalize('NFKC', item.partition('/')[0])


def in_ranges(key, text):
    """key は区分番号か、項目の番号。「K594/4」は 4 と 4イ などを、「K524/2～K526/3」は番号から番号までを指す"""
    part, n, item = section(key); pad = lambda v: (v + [0, 0, 0])[:3]; number = lambda t: int((re.match(r'\d+', t) or ['-1'])[0])
    for r in text.split('|'):
        a, _, b = r.partition('～'); (p1, a, i1), (p2, b, i2) = section(a), section(b or a)
        if p1 != part: continue
        if '～' not in r:
            if not a or n == a and (not i1 or re.match(re.escape(i1) + r'(?!\d)', item)): return True
            continue
        low = number(item) >= number(i1) if i1 and n == a else pad(a) <= pad(n)
        high = 0 <= number(item) <= number(i2) if i2 and n == b else pad(n) <= pad(b) or not i2 and n[:len(b)] == b
        if low and high: return True
    return False


def years(d, n):
    try: return d.replace(year=d.year + n)
    except ValueError: return date(d.year + n, 3, 1)


def turning(birth, n): return years(birth, n) - timedelta(1)
def reached(birth, text):
    if m := re.match(r'生後(\d+)日$', text): return birth + timedelta(int(m[1]))
    if text == '就学':
        d = turning(birth, 6); a = date(d.year, 4, 1); return a if a > d else date(d.year + 1, 4, 1)
    n = int(re.match(r'(\d+)歳', text)[1]); d = turning(birth, n)
    return date(d.year + d.month // 12, d.month % 12 + 1, 1) if text.endswith('翌月') else d


def fits(birth, on, row, rule):
    if row['ageFrom'] and on < reached(birth, row['ageFrom']) or row['ageTo'] and on >= reached(birth, row['ageTo']): return False
    age = on.year - birth.year - ((on + timedelta(1)) < years(birth, on.year - birth.year))
    return (not rule['ageFrom'] or age >= int(rule['ageFrom'])) and (not rule['ageTo'] or age <= int(rule['ageTo']))


def met(rule, row, facts, present, birth, on):
    codes = set(present)
    for name, op, value in terms_of(rule['requirement']):
        values = [v.strip().strip('{}') for v in value.split('|')]
        actual = codes | facts.get('実施', set()) if name == '実施' else {f'{on:%Y%m}'} if name == '診療年月' else {str(len(home_visits(present)))} if name == HOME_VISITS else facts.get(name, set())
        if name == '確認': continue
        if name == '実施区分': ok = any(in_ranges(k, value) for k in present) == (op == '=')
        elif op == '=': ok = bool(actual & set(values))
        elif op == '!=': ok = not actual & set(values)
        else: ok = any(float(a) >= float(value) if op == '>=' else float(a) <= float(value) for a in actual)
        if not ok: return False
    if rule['related'] and not codes & set(keys_of(rule['related'])): return False
    if row['setting'] and facts.get('入外') and row['setting'] not in facts['入外']: return False
    if row['facility'] and facts.get('医療機関の種別') and row['facility'] not in facts['医療機関の種別']: return False
    if row['criterion'] and not facts.get('施設基準', set()) & set(row['criterion'].split('|')): return False
    return not refused(row['key'], present) and fits(birth, on, row, rule)


def births(on, row, rule):
    """条件の境目になる生年月日と、40 歳と 80 歳"""
    limits = [t for t in (row['ageFrom'], row['ageTo']) if t] + [f"{int(rule[c]) + (c == 'ageTo')}歳" for c in ('ageFrom', 'ageTo') if rule[c]]
    out = []
    for text in limits:
        n = int((re.search(r'\d+', text) or ['6'])[0])
        near = on - timedelta(n) if text.startswith('生後') else years(on, -n) + timedelta(1)
        out += [near + timedelta(d) for d in range(-400, 401)] if text == '就学' or text.endswith('翌月') else [near, near + timedelta(1)]
    return [b for b in out if b <= on] + [years(on, -40), years(on, -80)]


def example(rule, row):
    terms = terms_of(rule['requirement']); facts, present, visits = {}, [], 1
    months = [int(v) for n, op, v in terms if n == '診療年月' and op == '>=']
    on = date(2027, 6, 15) if months and max(months) >= 202706 else date(2026, 12, 15)
    for name, op, value in terms:
        if op == '!=' or name in ('確認', '診療年月'): continue
        first = value.split('|')[0].strip()
        if name == '実施' and first.startswith('{'): present.append(first.strip('{}'))
        elif name == HOME_VISITS: visits = int(value)
        elif name == '実施区分': present.append(next(r['key'] for r in items if is_base(r) and in_ranges(r['key'], value) and (not targets_of(row['key']) or in_ranges(r['sectionCode'], targets_of(row['key'])))))
        else: facts.setdefault(name, set()).add(first)
    if rule['related']: present.append(keys_of(rule['related'])[0])
    if refused(row['key'], present): present.append(wards[row['key']][0])
    if row['setting']: facts.setdefault('入外', set()).add(row['setting'])
    if row['facility']: facts.setdefault('医療機関の種別', set()).add(row['facility'])
    if row['criterion'] and not facts.get('施設基準', set()) & set(row['criterion'].split('|')): facts.setdefault('施設基準', set()).add(row['criterion'].split('|')[0])
    present = list(dict.fromkeys(present))
    return facts, present + home_visits(present)[:1] * (visits - 1), on


rules = [r for f in FILES for r in csv.DictReader(open(f'{score}/{f}')) if r['type'] == '加算']
own = {}
for r in rules:
    for k in keys_of(r['items']): own.setdefault(k, []).append(r)
out, seen, lacking = [], set(), []
for key, mine in own.items():
    row = by_key[key]
    def answer(facts, present, birth, on):
        hits = [r for r in mine if met(r, row, facts, present, birth, on)]
        return '付く' if any('確認=' not in r['requirement'] for r in hits) else '確かめる' if hits else '付かない'
    for rule in mine:
        facts, present, on = example(rule, row)
        good = next((b for b in births(on, row, rule) if met(rule, row, facts, present, b, on)), None)
        if good is None: lacking.append((key, rule['requirement'])); continue
        # 訪問診療が、1 回少ないときと、1 回多いとき
        again = home_visits(present)[:1] if HOME_VISITS in rule['requirement'] else []
        trials = [(facts, [p for p in present if p not in again] + again * n, good, on) for n in (present.count(again[0]) - 1, present.count(again[0]) + 1) if n > 0] if again else []
        trials += [(facts, present, b, on) for b in births(on, row, rule)]
        for name in facts:
            trials.append(({k: v for k, v in facts.items() if k != name}, present, good, on))
            if name == '入外': trials.append(({**facts, name: {'外来' if '入院' in facts[name] else '入院'}}, present, good, on))
        trials += [(facts, [p for p in present if p != gone], good, on) for gone in present]
        bad = next((t for t in trials if answer(*t) == '付かない'), None)
        if bad is None: lacking.append((key, '合わない例がない')) 
        for f, p, b, d in [(facts, present, good, on)] + ([bad] if bad else []):
            line = (key, answer(f, p, b, d), f'{b}', f'{d}', '; '.join(f"{n}={'|'.join(sorted(v))}" for n, v in f.items()), ' '.join(p))
            if line not in seen: seen.add(line); out.append(line)
with open(output, 'w') as f:
    f.write('# 加算のルールの例（tools/score-table/examples.py が作る）。項目\t答え\t生年月日\t診療日\t記録から分かること\t一緒に行ったもの\n')
    for line in out: f.write('\t'.join(line) + '\n')
print(len(out), '例', len(own), '項目。作れないもの', len(lacking), lacking[:10])
