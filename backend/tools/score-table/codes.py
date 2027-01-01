"""行に NDB のコードを割り当てる。区分番号ごとに、名前の近さで一対一に対応させる"""
import json, re, unicodedata, collections
from table import rows, clean, Row

def norm(s):
    s = re.sub('[Ⅰ-Ⅻ]', lambda m: str(ord(m.group()) - 0x215F), s or '')
    s = unicodedata.normalize('NFKC', s)
    s = s.replace('平方センチメートル', 'cm2').replace('センチメートル', 'cm').replace('ミリリットル', 'ml').replace('グラム', 'g').replace('又は', '').replace('及び', '').replace('併せて', '')
    s = re.sub(r'\((?:1日につき|1回につき|1単位|片側|一連につき|1月につき|1連につき)\)', '', s)
    return re.sub(r'[\s()（）、。・「」,\-－―‐:：]', '', s).lower()
def grams(s):
    s = '^' + norm(s) + '$'
    return collections.Counter(s[i:i+2] for i in range(len(s)-1)) + collections.Counter(re.findall(r'\d+', s))
def digits(s):
    return sorted(re.findall(r'\d+', norm(s)))
def dice(a, b):
    n = sum(a.values()) + sum(b.values())
    return 2 * sum((a & b).values()) / n if n else 0

CHAPTER = {'A':'A_','B':'B_','C':'C_','D':'D_','E':'E_','F':'F_','G':'G_','H':'H_','I':'I_','J':'J_','K':'K_','L':'L_','M':'M_','N':'N_','O':'O_'}
def ndb(path):
    """[(コード, 部, 区分番号か None, 名前, 点数)]"""
    out, last = [], {}
    for code, (a, b, name, points, file) in json.load(open(path)).items():
        chapter = file.split('/')[1][0]
        if 'K_手術' in file:
            if b: last[file] = b
            section = last.get(file)
        else: section = a
        section = unicodedata.normalize('NFKC', section or '')
        m = re.match(r'^[A-Z]\d{3}(?:-\d+)*$', section)
        try: p = float(points)
        except Exception: p = None
        if 'ＤＰＣ' in name: continue
        out.append((code, chapter, section if m else None, name, p))
    return out

WORDS = ('特別往診料', 'リフィル', '（入院）', '特別入院基本料', '食道ヨード', '減算')
REFUSED = {('B001-2-4/注2', '夜間・早朝等加算'), ('E002/注2/幼児加算', '単純間接'), ('K080-6', '形成術'), ('I016/注5', 'オンライン'), ('I002/注10', '家族在宅')}
def refused(row, name):
    """目で見て、別のものだと分かった対応。コードの名前だけにある言葉と、項目ごとの除外"""
    mine = row.name + row.key
    return any(w in name and w.strip('（）') not in mine for w in WORDS) or any(row.key.startswith(k) and w in name for k, w in REFUSED)
def assign(table, path, floor=0.45, taken=(), skip=()):
    """{行の番号: (コード, 近さ)}、残った NDB の行"""
    global ndb_rows
    codes = ndb_rows = ndb(path); by = collections.defaultdict(list); loose = collections.defaultdict(list)
    codes = [c for c in codes if c[0] not in taken]
    for c in codes: (by[c[2]] if c[2] else loose[c[1]]).append(c)
    g = {c[0]: grams(c[3]) for c in codes}
    pairs = []
    for i, r in enumerate(table):
        if r.key in skip: continue
        mine = grams(r.name); note = '注' in r.key or '通則' in r.key
        for c in by.get(r.section, []) + (loose[r.section[0]] if note else []):
            s = dice(mine, g[c[0]])
            if refused(r, c[3]): continue
            same = c[4] is not None and abs(c[4] - r.points) < 0.01
            s += 0.25 if same else 0
            if not same and (s < 0.7 or digits(r.name) != digits(c[3])): continue
            if s >= floor: pairs.append((s, i, c[0]))
    pairs.sort(key=lambda x: (-x[0], x[1], x[2])); done, used = {}, set()
    for s, i, c in pairs:
        if i in done or c in used: continue
        done[i] = (c, s); used.add(c)
    return done, [c for c in codes if c[0] not in used]

def pieces(text):
    """かっこの外の「、」と「又は」で、並んだ検査の名前を分ける。「及び」は一つの検査の名前にも使うので分けない"""
    out, depth, cur, i = [], 0, '', 0
    while i < len(text):
        ch = text[i]
        if ch in '（(「': depth += 1
        if ch in '）)」': depth -= 1
        if depth == 0 and ch == '、': out.append(cur); cur = ''
        elif depth == 0 and text.startswith('又は', i): out.append(cur); cur = ''; i += 1
        else: cur += ch
        i += 1
    out.append(cur)
    return [x.strip() for x in out if x.strip()]

NAMED = re.compile(r'^D0(?:01|04|06|07|08|09|11|12|13|14|15|16|23)/\d+$')
LISTED = re.compile(r'^D0(?:0[0-9]|1[0-9]|2[0-6])')
# 目で見て決めた行の名前。{行の番号: (番号, 名前)}。None は、fixed.csv の方法ごとの行があるので作らないもの
CULTURE = '細菌培養同定検査（%s）'
NAMES = {
    'D007/1/アルブミン（BCP改良法）': ('D007/1/アルブミン（ＢＣＰ改良法・ＢＣＧ法）', 'アルブミン（ＢＣＰ改良法）'),
    'D007/1/血中ケトン体・糖・クロール検査（試験紙法・アンプル法・固定化酵素電極によるもの）': None,
    'D007/13/有機モノカルボン酸': ('D007/13/有機モノカルボン酸（乳酸）', '有機モノカルボン酸（乳酸）'),
    'D017/1/蛍光顕微鏡': ('D017/1', '細菌顕微鏡検査（蛍光顕微鏡、位相差顕微鏡、暗視野装置等を使用するもの）'), 'D017/1/位相差顕微鏡': None, 'D017/1/暗視野装置等を使用するもの': None,
    'D018/1/口腔': ('D018/1/口腔', CULTURE % '口腔からの検体'), 'D018/1/気道': ('D018/1/気道', CULTURE % '気道からの検体'),
    'D018/1/呼吸器からの検体': ('D018/1/呼吸器', CULTURE % '呼吸器からの検体'), 'D018/3/血液': ('D018/3/血液', CULTURE % '血液'), 'D018/3/穿刺液': ('D018/3/穿刺液', CULTURE % '穿刺液'),
    'D018/4/泌尿器': ('D018/4/泌尿器', CULTURE % '泌尿器からの検体'), 'D018/4/生殖器からの検体': ('D018/4/生殖器', CULTURE % '生殖器からの検体'),
}
def named(table):
    out = []
    for r in table:
        if r.key in NAMES:
            if not NAMES[r.key]: continue
            r.key, r.name = NAMES[r.key]
        out.append(r)
    return out

def expand(table):
    """検体検査で、一つの番号に並んだ検査を、名前ごとの行にする"""
    out = []
    for r in table:
        names = pieces(clean(r.node.text)) if r.node is not None and LISTED.match(r.section) and '注' not in r.key and '/' in r.key else []
        if len(names) < 2 or any(len(n) < 2 for n in names):
            if names and NAMED.match(r.key) and not re.match(r'その他|\d|.{0,2}$', names[0]): r.name = clean(r.node.text)
            out.append(r); continue
        for n in names:
            x = Row(f'{r.key}/{n}', r.section, n, r.points, r.kind, r.node); out.append(x)
    return out

def borrowed(table, done, left, fixed=()):
    """告示の番号の点数を準用する検査。同じ区分の、同じ点数の番号が一つだけのとき、その番号の行として足す"""
    by = collections.defaultdict(set); points = {c: p for c, p in ((x[0], x[4]) for x in ndb_rows)}
    for i, (c, _) in done.items():
        r = table[i]
        if LISTED.match(r.section) and '注' not in r.key: by[r.section, points[c]].add(('/'.join(r.key.split('/')[:2]), r.points, r.node))
    for f in fixed:
        if LISTED.match(f['sectionCode']) and '注' not in f['key'] and '/' in f['key'] and f['code'] in points:
            by[f['sectionCode'], points[f['code']]].add(('/'.join(f['key'].split('/')[:2]), int(f['points']), None))
    out = []
    for c in left:
        if not c[2] or not LISTED.match(c[2]): continue
        homes = {(k, p) for k, p, _ in by.get((c[2], c[4]), ())}
        if len(homes) == 1:
            (k, p), = homes; out.append((Row(f'{k}/{c[3]}', c[2], c[3], p, '点数', None), c[0]))
    return out

def sites(table, done, left):
    """部位や方法を並べた項目。部位ごとのコードがあるときは、告示の 1 行を、部位ごとの行に分ける"""
    points = {x[0]: x[4] for x in ndb_rows}; names = {x[0]: x[3] for x in ndb_rows}; home = collections.defaultdict(list)
    for i, r in enumerate(table):
        if '注' in r.key or '通則' in r.key or r.section[0] not in 'DJK' or LISTED.match(r.section): continue
        home[r.section, r.points].append(i)
    out, replaced = [], set()
    groups = collections.defaultdict(list)
    for c in left:
        if c[2] and not re.search('加算|減算|同時|他の手術|併せて', c[3]): groups[c[2], c[4]].append(c[0])
    for where, codes in groups.items():
        rows_ = home.get(where, [])
        if len(rows_) != 1 or rows_[0] not in done: continue
        i = rows_[0]; r = table[i]; text = clean(r.node.text) if r.node else ''
        if '、' not in text and '又は' not in text: continue
        replaced.add(i)
        for c in [done[i][0]] + codes: out.append((Row(f'{r.key}{"" if "/" in r.key else "/"}｜{names[c]}'.replace('/｜', '/').replace('｜', '/'), r.section, names[c], r.points, r.kind, r.node), c))
    return out, replaced
