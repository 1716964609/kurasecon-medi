"""同じ区分の中の項目を、オーダーに書いた値（面積、長径、時間、左右、部位、種類など）で選ぶための条件を、項目の名前から作る。
条件は「面積>=100; 面積<=499.99」のように書く。「|」はどれか。直接動かすと、区分ごとの結果と、見分けられない組を表示する"""
import collections, re, unicodedata

# 単位と、オーダーに書く値の名前。時間は分にそろえる
UNITS = (('平方センチメートル', '面積', 1), ('cm2', '面積', 1), ('センチメートル', '長さ', 1), ('mL', '量', 1), ('時間', '時間', 60), ('分', '時間', 1), ('箇所', '箇所の数', 1), ('本', '本数', 1), ('個', '個数', 1),
         ('吻合', '吻合の数', 1), ('誘導', '誘導の数', 1), ('項目', '項目の数', 1), ('検査', '検査の数', 1), ('回', '回数', 1), ('門', '照射の門数', 1), ('指', '指の数', 1), ('椎間', '椎間の数', 1), ('椎弓', '椎弓の数', 1), ('人', '人数', 1), ('枚', '枚数', 1), ('弁', '弁の数', 1))
NUMBER = r'(\d+(?:\.\d+)?)'
UNIT = '(' + '|'.join(u for u, _, _ in UNITS) + ')'
BOUND = r'(以上|以下|以内|未満|を超え(?:た|る)?)'
RANGE = re.compile(rf'(長径|概ね)?(?:{NUMBER}時間)?{NUMBER}{UNIT}{BOUND}')
# 体の部位だけを並べたもの
BODY = re.compile(r'^(?:[一-龥]{0,6}(?:骨|関節|椎|腕|腿|頭|頸|肩|肘|手|指|趾|足|膝|股|胸|腹|腰|背|顔|面|眼|瞼|耳|鼻|口|唇|舌|咽頭|喉頭|食道|胃|腸|肛門|肝|胆|膵|脾|腎|尿管|膀胱|尿道|精巣|卵巣|子宮|腟|乳房|皮膚|四肢|体幹|躯幹|鎖骨|骨盤|部)(?:部)?)$')


def plain(text):
    return unicodedata.normalize('NFKC', text).replace(' ', '')


def segments(name):
    """いちばん外のかっこの中の文。かっこの前の名前も、初めに入れる"""
    out, depth, start = [], 0, 0
    for i, c in enumerate(name):
        if c == '(':
            if depth == 0 and i > start: out.append(name[start:i])
            if depth == 0: start = i + 1
            depth += 1
        elif c == ')':
            depth -= 1
            if depth == 0: out.append(name[start:i]); start = i + 1
    if start < len(name): out.append(name[start:])
    return [x for x in out if x]


def numbers(text):
    """数の条件と、残りの文。「3,000」の「,」は「、」になっている"""
    text = re.sub(r'(?<=\d)、(?=\d{3})', '', text); terms = []
    units = {u: (n, f) for u, n, f in UNITS}
    is_diameter = '長径' in text
    def take(m):
        name, factor = units[m.group(4)]
        if is_diameter and m.group(4) == 'センチメートル': name = '長径'
        value = float(m.group(3)) * factor + (float(m.group(2)) * 60 if m.group(2) else 0)
        bound = m.group(5)
        if bound == '以上': terms.append((name, '>=', value))
        elif bound in ('以下', '以内'): terms.append((name, '<=', value))
        elif bound == '未満': terms.append((name, '<=', round(value - 0.01, 2)))
        else: terms.append((name, '>=', round(value + 0.01, 2)))
        return ''
    rest = RANGE.sub(take, text)
    # 単位を後ろで一度だけ書いたものは、読み違えるので使わない。年齢は、項目の年齢の列で選ぶ
    if terms: rest = re.sub(r'^の(?=照射)', '', rest); rest = re.sub(r'^(?:の|した|行った)?(?:もの|場合|患者)?(?:に(?:対して)?行った場合)?$', '', rest)
    return terms, rest


def show(value): return ('%.2f' % value).rstrip('0').rstrip('.')


AGE = re.compile(r'^(?:\d+歳(?:以上|未満))+(?:の患者)?(?:の場合)?$')


def conditions(names):
    """一つの区分の名前（読みやすい順）から、項目ごとの条件を作る"""
    split = [segments(plain(n)) for n in names]
    common = set(split[0]).intersection(*split[1:]) if len(split) > 1 else set()
    out = []
    for parts in split:
        terms, kinds = [], []
        for part in parts:
            if part in common: continue
            if AGE.match(part): continue
            if part in ('片側', '片側の場合'): terms.append('左右=片側'); continue
            if part in ('両側', '両側の場合'): terms.append('左右=両側'); continue
            found, rest = numbers(part)
            terms += [f'{n}{o}{show(v)}' for n, o, v in found]
            if rest: kinds.append(rest)
        out.append((terms, kinds))
    return out


def tails(kinds):
    """並んだ文の、後ろの同じ部分を除いた残りの多くが部位のとき、その部位を返す。残りは「その他」や、かっこ書きの付いた部位"""
    values = [k[0] for k in kinds if len(k) == 1]
    if len(values) < 2 or len(values) != len(kinds): return None
    suffix = 0
    while all(len(v) > suffix + 1 for v in values) and len({v[-suffix - 1] for v in values}) == 1: suffix += 1
    while suffix >= 0:
        heads = []
        for v in values:
            head = re.sub(r'の$', '', re.sub(r'\([^()]*\)', '', v[:len(v) - suffix]))
            heads.append([w for w in re.split('、|及び|又は|・', head) if w])
        known = [all(BODY.match(w) for w in h) for h in heads]
        # どの部位も、一つの項目にだけあること
        words = collections.Counter(w for h in heads for w in set(h))
        if all(heads) and max(words.values()) == 1 and sum(known) * 10 >= len(heads) * 6: return ['部位=' + '|'.join(h) for h in heads]
        suffix -= 1
    return None


def choices(rows):
    """key と name の組から、key ごとの条件"""
    names = [name for _, name in rows]; made = conditions(names); kinds = [k for _, k in made]
    parts = tails(kinds)
    out = {}
    for i, ((key, _), (terms, kind)) in enumerate(zip(rows, made)):
        if parts: terms = terms + [parts[i]]
        elif kind or not terms and not any(AGE.match(s) for s in segments(plain(rows[i][1]))): kind = kind or [segments(plain(rows[i][1]))[-1]]; terms = terms + ['種類=' + re.sub('[=|;<>]', '', '・'.join(kind))]
        out[key] = '; '.join(dict.fromkeys(terms))
    return out


def of(items):
    """基本の項目（区分番号、key、名前）を、区分ごとにまとめて条件を作る。検体検査は、検査の名前で選ぶので除く"""
    by = collections.defaultdict(list)
    for key, section, kind, name in items:
        if kind == '基本' and len(section) > 1 and section[0] in 'DEGHIJKLMN' and not ('D000' <= section[:4] < 'D026'): by[section].append((key, name))
    out = {}
    for section, rows in by.items():
        if len(rows) > 1: out.update(choices(rows))
    return out


if __name__ == '__main__':
    import csv, glob, os, sys
    rows = [r for f in sorted(glob.glob(os.path.join(sys.argv[1], '*.csv'))) for r in csv.DictReader(open(f, encoding='utf8'))]
    made = of([(r['key'], r['sectionCode'], r['itemKind'], r['name']) for r in rows])
    groups = collections.defaultdict(list)
    for r in rows:
        if r['key'] in made: groups[(r['sectionCode'], made[r['key']], r['ageFrom'], r['ageTo'], r['setting'], r['facility'])].append(r['key'])
    same = [v for v in groups.values() if len(v) > 1]
    print('条件のある項目', sum(1 for v in made.values() if v), '条件のない項目', [k for k, v in made.items() if not v][:60])
    print('値の名前', collections.Counter(re.split('[><=]', t)[0] for v in made.values() for t in v.split('; ') if t))
    print('見分けられない組', len(same)); [print(v, made[v[0]]) for v in same]
    for k in sys.argv[2:]: [print(x, made[x]) for x in made if x.startswith(k)]
