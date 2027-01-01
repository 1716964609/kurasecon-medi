"""告示の入院料の注から、入院料ごとに算定できる入院基本料等加算を読み取る。入院料と、届出だけで決まる加算のルールも作る。
python3 -I wards.py <告示のページのフォルダ> <項目の CSV のフォルダ> <加算の CSV> <ルールの CSV>"""
import collections, csv, os, re, sys, unicodedata
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import rules
from notice import read
from relations import items_of

BRACKET = re.compile(r'\((.*)\)$')
NUMBER = r'\d+(?:の[イロハニホヘトチリ])?'
NUMBERS = re.compile(r'^(?:' + NUMBER + r'(?:、|又は|及び)?)+$')
WARDS = ('一般病棟', '結核病棟', '精神病棟')
# 告示の中で、区分の見出しと違う名前で書いてあるもの
ALIASES = {'口腔連携管理加算': '口腔管理連携加算'}
SPLIT = re.compile(r'、|又は|若しくは|及び')

def squeeze(text): return re.sub(r'\s+', '', unicodedata.normalize('NFKC', text)).replace('―', '-')

def split_names(text):
    """かっこの外の「、」と「及び」で分ける。かっこの外の「・」では分けない"""
    out, depth, now = [], 0, ''
    i = 0
    while i < len(text):
        ch = text[i]
        if ch == '(': depth += 1
        if ch == ')': depth -= 1
        if not depth and ch == '、': out.append(now); now = ''
        elif not depth and text.startswith('及び', i): out.append(now); now = ''; i += 1
        elif not depth and text.startswith('並びに', i): out.append(now); now = ''; i += 2
        else: now += ch
        i += 1
    return [x for x in out + [now] if x]

def main(pages, folder, output, rule_output):
    items = items_of(folder); roots = read(pages)
    for i in items: i['flat'] = squeeze(i['name'])
    title = {}
    for r in roots:
        if re.match(r'^A2\d\d', r.label): title[re.split(r'\((?!者\)|児\))', squeeze(r.text))[0]] = r.label
    own = lambda section: [i for i in items if i['sectionCode'] == section]
    plain = lambda section: [i for i in own(section) if '/注' not in i['key']]
    # 「超重症児(者)…・準超重症児(者)…」など、名前の中に「・」やかっこのあるもの
    sections_named = sorted(title, key=len, reverse=True)
    unknown = set()

    def additions(name, fee):
        """「入退院支援加算(1のイ、2のイ又は3に限る。)」から、項目のキー。入院料の条件に合わなければ空"""
        name = ALIASES.get(name, name)
        head = next((t for t in sections_named if name.startswith(t)), None)
        rest = name[len(head):] if head else ''
        if head is None or rest and not re.match(r'^[\d(]', rest):
            # 区分の中の一つの加算の名前（ハイリスク分娩管理加算など）
            keys = [i['key'] for i in items if i['key'].startswith('A2') and name.split('(')[0] == re.split(r'[((]', i['flat'])[0]]
            if not keys: unknown.add(name)
            return keys
        section = title[head]
        m = re.match(r'^(\d)$', rest)
        if m: return numbered(section, [m.group(1)])
        m = BRACKET.search(rest)
        if not m: return ['*' + section]
        text = m.group(1).rstrip('。')
        negative = text.endswith('を除く'); body = re.sub(r'(?:に限る|に限り|を除く)$', '', text)
        if NUMBERS.match(body): return numbered(section, re.findall(NUMBER, body))
        inner = re.sub(r'\([^()]*\)', '', body)
        names, prefix = [], ''
        for n in filter(None, SPLIT.split(re.sub(r'を算定(?:するもの|する場合)$', '', inner))):
            # 「精神病棟入院料の10対1入院基本料、13対1入院基本料」は、後ろの名前にも「精神病棟入院料」が掛かる
            if 'の' in n: prefix = n[:n.index('の') + 1]
            names.append(n if 'の' in n else prefix + n)
        found = [i['key'] for i in plain(section) if any(n in i['flat'] for n in names if n not in WARDS)]
        if found and not negative: return found
        if '結核病棟は' in text:  # A104 の入退院支援加算
            kind = '結核病棟' if '結核' in fee['flat'] else '一般病棟' if '一般' in fee['flat'] else None
            part = next((p for p in re.split(r'に限り、', body) if kind and p.startswith(kind)), None)
            return numbered(section, re.findall(NUMBER, part)) if part else []
        m = re.match(r'^(.+?)は(.+)$', body)
        if m and m.group(1) in title_text(section): return ['*' + section] if any(n in fee['flat'] for n in SPLIT.split(m.group(2))) else []
        fits = any(fits_fee(n, fee) for n in names)
        return ['*' + section] if fits != negative else []

    def title_text(section): return ''.join(i['flat'] for i in plain(section))

    def fits_fee(name, fee): return all(part in fee['flat'] for part in name.split('の'))

    def numbered(section, names):
        keys = []
        for n in names:
            want = f"{section}/{n.replace('の', '')}"
            hit = [i['key'] for i in plain(section) if re.match(re.escape(want) + r'(?!\d)', i['key'])]
            if not hit: unknown.add(want)
            keys += hit
        return keys + [i['key'] for i in own(section) if '/注' in i['key']]

    found = collections.OrderedDict()
    def put(fee, names, basis):
        keys = sorted({k for n in names for k in additions(n, fee)})
        found.setdefault((tuple(keys), basis), []).append(fee['key'])

    for r in roots:
        if not re.match(r'^A[13]\d\d', r.label): continue
        fees = [i for i in own(r.label) if '/注' not in i['key']]
        for n in r.walk():
            text = squeeze(n.text); path = rules.label_path(n)
            if not path: continue
            children = [squeeze(c.text) for c in n.walk() if c is not n]
            names = None; mine = fees
            if '入院基本料等加算のうち、次に掲げる加算' in text: names = children
            elif re.match(r'^入院基本料等加算\(', text): names = split_names(re.sub(r'を除く。$', '', text[len('入院基本料等加算('):].rstrip(')')))
            elif '入院基本料等加算のうち、' in text: names = split_names(re.search(r'入院基本料等加算のうち、(.+?)について、同節に', text).group(1))
            elif '第2節に規定する' in text and '含まれるものとする' in text:
                names = [x for x in split_names(re.sub(r'を除く。?\)は、.*$', '', text[text.index('第2節に規定する') + len('第2節に規定する'):])) if re.match(r'^[^(第区除]+(?:\(者\)|\(児\))?[^(第区除]*加算', x)]
                target = re.search(r'を除く。?\)は、?(.+?)に含まれるものとする', text)
                if not target: print('読めない注:', path, text[-160:]); continue
                target = target.group(1)
                mine = [f for f in fees if any(squeeze(t) in f['flat'] for t in split_names(target))] or fees
                if path == 'A317/注8': continue
            if names is None: continue
            for fee in mine: put(fee, names, path)
    with open(output, 'w', encoding='utf8', newline='') as f:
        w = csv.writer(f, lineterminator='\n'); w.writerow(('group', 'fees', 'additions', 'basis'))
        for (keys, basis), fees in found.items():
            # 「*A219」は、その区分のすべての項目
            whole = {k[1:] for k in keys if k.startswith('*')}
            parts = [k for k in keys if not k.startswith('*') and k.split('/')[0] not in whole]
            w.writerow((basis + ('' if sum(1 for b in found if b[1] == basis) == 1 else '-' + str([b for b in found if b[1] == basis].index((keys, basis)) + 1)), '、'.join(fees), '、'.join(sorted(whole | set(parts))), basis))
    print(len(found), '組', sum(len(f) for f in found.values()), '件の入院料')
    if unknown: print('点数表にない加算:', '、'.join(sorted(unknown)))
    rows = ward_rules(items)
    with open(rule_output, 'w', encoding='utf8', newline='') as f:
        w = csv.writer(f, lineterminator='\n'); w.writerow(RULE_COLUMNS); w.writerows(rows)
    print(len(rows), '件のルール')

RULE_COLUMNS = ('items', 'type', 'requirement', 'related', 'unit', 'maxCount', 'countScope', 'ageFrom', 'ageTo', 'record', 'source', 'ratePercent')
# 告示の、疾患・状態の医療区分、処置等の医療区分、ADL 区分の順。入院料 1～27 がこの順に並ぶ
LEVELS = [(a, b, c) for a in (3, 2, 1) for b in (3, 2, 1) for c in (3, 2, 1)]
LONG_TERM = re.compile(r'\(療養病棟入院料(\d)\)\(入院料(\d+)\)')
LIVING = '/生活療養を受ける場合'

def last_name(item): return re.findall(r'\(((?:[^()]|\([^()]*\))*)\)', item['flat'])[-1]

def ward_rules(items):
    """入院料は、病棟の種別、届出の区分、患者の状態で決まる。届出の区分は、届出の名前で見分ける"""
    rows = []
    def add(item, terms, basis, related=''): rows.append((item['key'], '加算', '; '.join(terms), related, '', '', '', '', '', '', basis, ''))
    for i in items:
        key, basis = i['key'], i['basis']
        if '/注' in key: continue
        living = '生活療養=' + ('対象' if key.endswith(LIVING) else '対象外')
        if i['sectionCode'] == 'A100':
            add(i, ['入外=入院', '病棟の種別=一般', '届出の区分=' + last_name(i)], basis)
        elif i['sectionCode'] == 'A101':
            kind, number = LONG_TERM.search(i['flat']).groups(); n = int(number)
            terms = ['病棟の種別=療養', '届出の区分=療養病棟入院料' + kind, living]
            if n <= 27:
                disease, treatment, adl = LEVELS[n - 1]
                terms += ['病名!=スモン', f'医療区分（疾患・状態）={disease}', f'医療区分（処置等）={treatment}', f'ADL 区分={adl}']
            else: terms += ['病名=スモン', f'ADL 区分={31 - n}']
            add(i, terms, basis + '、基本診療料の施設基準等 第五の三')
        elif i['sectionCode'] == 'A308' and '医療管理料' not in i['flat']:
            add(i, ['病棟の種別=回復期リハ', '届出の区分=' + re.search(r'回復期リハビリテーション病棟入院料\d', i['flat']).group(0), living], basis)
        elif i['sectionCode'] == 'A308-3' and '医療管理料' not in i['flat']:
            name = re.search(r'地域包括ケア病棟入院料\d', i['flat']).group(0)
            days = ['病棟での日数<=40'] if '40日以内' in i['flat'] else ['病棟での日数>=41', '病棟での日数<=60']
            add(i, ['病棟の種別=地域包括ケア', '届出の区分=' + name, living] + days, basis + '、注１')
    return rows

if __name__ == '__main__': main(*sys.argv[1:])
