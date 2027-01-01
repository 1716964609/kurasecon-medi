"""告示の注の文から、項目ごとの列（入外、病院と診療所、年齢、外来管理加算、判断料、まとめて数える検査、届出）を決める。
機械で読み切れないものは、columns-hand.tsv に目で読んで書く。"""
import os, re
import rules
from notice import read

HERE = os.path.dirname(os.path.abspath(__file__))
NAMES = ('kind', 'setting', 'facility', 'ageFrom', 'ageTo', 'blocksOutpatientManagement', 'judgmentGroup', 'testGroup', 'notification')
DIGITS = str.maketrans('０１２３４５６７８９', '0123456789')

def chapter(section): return section[0], int(section[1:4] or 999) if len(section) > 1 else 999

class Notice:
    def __init__(self, pages):
        self.nodes = {}; self.sections = {}; self.general = []; self._listed = None
        for root in read(pages):
            self.general += [n.text for n in root.walk() if root.label == '通則' or not re.match(r'^[A-Z]\d{3}', root.label)]
            if re.match(r'^[A-Z]\d{3}', root.label): self.sections[root.label] = root
            for n in root.walk():
                path = rules.label_path(n)
                if path and re.match(r'^[A-Z]\d{3}', path): self.nodes.setdefault(path, n)

    def text_of(self, node):
        return node.text + ''.join(self.text_of(c) for c in node.children)

    def listed(self):
        """手術の通則 4 のように、区分を並べて、届け出た医療機関に限り算定すると書いた項目。かっこの中の「注」は、その加算だけ"""
        if self._listed is None:
            order = list(self.sections); self._listed = set()
            for text in self.general:
                if not re.match(r'^区分番号', text) or not re.search(r'届け出た保険医療機関において行われる場合に限り', text): continue
                body = re.split(r'に掲げる', text)[0]
                for m in re.finditer(r'([A-Z]\d{3}(?:―\d+)*)((?:の\d+(?:の[イロハニ])?)?(?:(?:及び|から)[\dイロハ]+(?:まで)?)*)(?:から([A-Z]\d{3}(?:―\d+)*)まで)?(?:\((注\d*(?:又は注\d+)?)に規定する加算を算定する場合に限る。\))?(\([^()]*に限る。\))?', body):
                    if m.group(5): continue
                    first, sub, last, notes = m.group(1).replace('―', '-'), m.group(2), (m.group(3) or '').replace('―', '-'), m.group(4)
                    if notes: self._listed |= {k for k in self.nodes if k.startswith(first + '/注') and any(k.startswith(f'{first}/{x}') for x in notes.split('又は'))}
                    elif last: self._listed |= set(order[order.index(first):order.index(last) + 1])
                    elif sub:
                        for x in re.findall(r'\d+(?:の[イロハニ])?', sub): self._listed.add(first + '/' + x.replace('の', ''))
                    else: self._listed.add(first)
        return self._listed

    def note(self, key):
        """加算の項目の、注の文。内訳があれば、上の文も続ける"""
        m = re.match(r'^(.*?/)?(注\d*)', key)
        while key and key not in self.nodes: key = key.rpartition('/')[0]
        n = self.nodes.get(key)
        out = []
        while n is not None:
            out.append(n.text)
            if n.label == '注': break
            n = n.parent
        return '。'.join(reversed(out)) if out else ''

    def basics(self, section):
        """区分の注のうち、算定できる患者を決めている文"""
        root = self.sections.get(section)
        if root is None: return []
        return [c.text + ''.join(x.text for x in c.children) for n in root.children if n.label == '注' for c in ([n] + n.children)]

def kind(key):
    return '通則加算' if '通則' in key else '加算' if '/注' in key else '基本'

OUT = '入院中の患者以外の患者'
CLAIM = re.compile(r'算定する|算定でき|に限り算定|のみ算定|所定点数を算定|加算する')
def patients(sentences):
    """文の対象の患者。決められなければ空"""
    found = set()
    for t in sentences:
        rest = t.replace(OUT, '').replace('入院中の患者以外', '').replace('入院中以外', '')
        if re.search(r'入院中の患者[^。]*(?:入院基本料|入院料)[^。]*含まれる', rest): found.add('外来'); continue
        if not CLAIM.search(t): continue
        if OUT in t: found.add('外来')
        if re.search(r'入院中の(?:患者|[^。、]{0,30}患者)|入院している患者|当該患者の?入院中', rest): found.add('入院')
        # どちらの患者にも算定できると書いてある
        if not OUT in t and not '入院' in t and re.search(r'^[^。]*を行った場合に(?:、)?[^。]*算定する', t): pass
    return found.pop() if len(found) == 1 else ''

def sentences(text):
    """かっこの中の「。」では切らない"""
    out, depth, start = [], 0, 0
    for i, c in enumerate(text):
        depth += (c == '(') - (c == ')')
        if c == '。' and depth <= 0: out.append(text[start:i + 1]); start = i + 1
    return [x for x in out + [text[start:]] if x]

def setting(key, section, notice):
    part, number = chapter(section)
    if part == 'A' and 100 <= number < 400: return '入院'
    if '/注' in key:
        found = patients(sentences(notice.note(key)))
        if found: return found
    texts = [x for t in notice.basics(section) if '加算' not in t for x in sentences(t)]
    return patients(texts)

def facility(key, name, section, notice):
    """「診療所に限る」「病院の場合」など、医療機関の種別だけで決まるもの"""
    part, number = chapter(section)
    inner = re.findall(r'（(診療所|病院)(?:の場合|（|である)', name)
    if inner: return inner[0]
    text = notice.note(key) if '/注' in key else ''
    if re.search(r'保険医療機関\(診療所に限る。\)', text): return '診療所'
    if re.search(r'病院である保険医療機関|保険医療機関\(病院に限る。\)', text): return '病院'
    if part == 'A' and number in range(100, 200) and number != 108 and number != 109: return '病院'
    return ''

AGE = r'(?:(\d+)歳|生後(\d+)(日|月))(未満|以上)'
def ages(name, text):
    """名前か注の文にある年齢。(から, まで)"""
    source = name.translate(DIGITS)
    found = re.findall(AGE, source)
    if not found:
        source = re.split(r'ただし|この場合', text)[0]; found = re.findall(AGE, source)
    low = high = ''
    young = [(k, v) for k, v in (('新生児加算', ('', '生後28日')), ('乳幼児加算', ('生後28日', '')), ('幼児加算', ('3歳', '6歳'))) if name.startswith(k)]
    if young and '新生児' in source:
        # 「新生児、3歳未満の乳幼児(新生児を除く。)又は3歳以上6歳未満の幼児」。新生児は、生後28日未満
        (low, high), limit = young[0][1], re.search(r'(\d+)歳未満の乳幼児', source)
        return low, high or (limit.group(1) + '歳' if limit else '')
    for years, days, unit, side in found:
        value = f'{years}歳' if years else f'生後{days}{unit}'
        if side == '以上' and not low: low = value
        if side == '未満' and not high: high = value
    return low, high

def load_hand(sections):
    found = []
    for line in open(os.path.join(HERE, 'columns-hand.tsv'), encoding='utf8'):
        if line.startswith('#') or not line.strip(): continue
        column, names, value, _ = line.rstrip('\n').split('\t')
        for name in names.split('、'):
            m = re.match(r'^(\S+)~(\S+)$', name)
            many = sections[sections.index(m.group(1)):sections.index(m.group(2)) + 1] if m else [name]
            found += [(column, x, '' if value == 'なし' else value) for x in many]
    return sorted(found, key=lambda x: -len(x[1]))

def by_hand(hand, column, key):
    """長い名前から順に見て、項目か、その上の項目に書いてある値。なければ None"""
    for c, name, value in hand:
        if c == column and key.startswith(name) and not (key[len(name):len(name) + 1].isdigit() and name[-1:].isdigit()) and key[len(name):len(name) + 1] != '-': return value
    return None

def order(section): return tuple([section[0]] + [int(x) for x in re.findall(r'\d+', section)])
def inside(section, ranges):
    """「D215～D217、D244～D282-3」のような範囲に入るか。枝番のない終わりは、枝番も含む"""
    v = order(section)
    for r in ranges.split('、'):
        a, _, b = r.partition('～'); b = b or a
        if order(a) <= v and (v <= order(b) or v[:len(order(b))] == order(b)): return True
    return False

def blocks_outpatient_management(key, section):
    """告示 A001 注8：処置、リハビリ、精神科専門療法、手術、麻酔、放射線治療と、厚生労働大臣が定める検査を行うと、外来管理加算は取れない"""
    if kind(key) != '基本' or len(section) < 4: return False
    if section[0] in 'HIJKLM': return not inside(section, 'K930～K939-9')  # 手術医療機器等加算は、手術に付く加算
    return section[0] == 'D' and inside(section, 'D215～D217、D235～D242、D244～D282-3、D286～D325')

# 告示の款の見出しと、D026 注3（遺伝子関連・染色体検査判断料で算定する検査）
GENETIC = 'D006-2～D006-9、D006-11～D006-20、D006-22～D006-31'
JUDGMENTS = [('遺伝子関連・染色体検査', GENETIC), ('尿・糞便等検査', 'D001～D004-2'), ('血液学的検査', 'D005～D006-31'), ('生化学的検査（Ⅰ）', 'D007'), ('生化学的検査（Ⅱ）', 'D008～D010'), ('免疫学的検査', 'D011～D016'), ('微生物学的検査', 'D017～D023-2')]
def judgment_group(key, section):
    if kind(key) != '基本' or section[0] != 'D': return ''
    if key.startswith('D004-2/1'): return '遺伝子関連・染色体検査'
    for name, ranges in JUDGMENTS:
        if inside(section, ranges): return name
    return ''

# 一度に採った血液などで行った項目の数で、まとめて算定する検査。区分、告示の注が挙げる項目の番号
TEST_GROUPS = {'D006': range(14, 35), 'D007': range(1, 9), 'D008': range(12, 52), 'D009': range(2, 37), 'D013': range(3, 15), 'D014': [*range(10, 17), 18, 19, 23, 35, 36]}
WHOLE = {'D006': '注', 'D007': '注', 'D008': '注', 'D009': '注2', 'D013': '注', 'D014': '注1'}
def test_group(key, section):
    """(グループ, まとめたほうか)"""
    if section in TEST_GROUPS:
        # まとめた点数に足す加算は、まとめた項目ではない
        if key.endswith('/注'): return '', False
        if re.match(re.escape(f'{section}/{WHOLE[section]}') + r'[/イロハ]', key): return section, True
        m = re.match(rf'{section}/(\d+)', key)
        if m and '/注' not in key and int(m.group(1)) in TEST_GROUPS[section]: return section, False
    if section == 'D006-27':
        m = re.match(r'D006-27/注([12])/', key)
        if m: return f'D006-27の{m.group(1)}', True
        m = re.match(r'D006-27/(\d+)', key)
        if m and '/注' not in key: return ('D006-27の1' if int(m.group(1)) in (1, 2, 5, 6, 7, 9, 10, 11) else 'D006-27の2' if int(m.group(1)) in (3, 4, 8) else ''), False
    if section == 'D006-12' and kind(key) == '基本': return 'D006-27の1', False
    return '', False

NOTIFIED = re.compile(r'地方厚生局長等に届け出(?:た|て)')
# 項目の全体ではなく、加算や置き換わる点数だけの決まり
PARTIAL = re.compile(r'情報通信機器|に代えて|加算として[、、]|所定点数の100分の')
def limited_to(text, key):
    """「1及び2については」「イ、ロ及びハについては」のように、対象の項目が書いてあれば、それに入るか"""
    m = re.match(r'^(?:本区分の|注1に規定する)?([0-9イロハニホヘト、及び又はからまで並びに()のⅠⅡ]{1,40}?)(?:に掲げる[^、。]{0,12})?については、', text)
    if not m: return True
    rest = key.partition('/')[2]
    for a, b in re.findall(r'(\d+)から(\d+)まで', m.group(1)):
        n = re.match(r'\d+', rest)
        if n and int(a) <= int(n.group(0)) <= int(b): return True
    names = [x for x in re.split(r'、|及び|又は|並びに|から|まで', m.group(1)) if x]
    head = re.match(r'(\d*)([イロハニホヘト]?)', rest)
    return any(x in (head.group(1), head.group(2), head.group(1) + 'の' + head.group(2)) for x in names if x)

def notified(key, section, notice):
    """施設基準の届出が要るか"""
    if '/注' in key:
        text = notice.note(key)
        return bool(NOTIFIED.search(re.split(r'。(?!\))', text)[0] if text.count('加算として') > 1 else text)) or key in notice.listed()
    if section in notice.listed(): return True
    if any(key == x or key.startswith(x) and not key[len(x):][:1].isdigit() for x in notice.listed() if '/' in x and '/注' not in x): return True
    root = notice.sections.get(section)
    if root is None: return False
    for node in [n for c in root.children if c.label == '注' for n in ([c] + c.children)]:
        for text in sentences(node.text):
            if NOTIFIED.search(text) and not PARTIAL.search(text) and re.search(r'算定する|算定でき|所定点数に加算|それぞれ所定点数|加算する', text) and limited_to(text, key): return True
    return False

class Columns:
    """項目ごとの列を、まとめて求める"""
    def __init__(self, pages):
        self.notice = Notice(pages); self.hand = load_hand(list(self.notice.sections))

    def of(self, key, name, section):
        def hand(column, otherwise):
            value = by_hand(self.hand, column, key)
            return otherwise() if value is None else value
        note = self.notice.note(key) if kind(key) == '加算' else ''
        group, whole = test_group(key, section)
        low, high = (hand('age', lambda: '～'.join(ages(name, note))) or '～').split('～')
        return {
            'itemKind': 'まとめ' if whole else kind(key), 'setting': hand('setting', lambda: setting(key, section, self.notice)), 'facility': hand('facility', lambda: facility(key, name, section, self.notice)),
            'ageFrom': low, 'ageTo': high, 'blocksOutpatientManagement': '1' if blocks_outpatient_management(key, section) else '', 'judgmentGroup': judgment_group(key, section), 'testGroup': group,
            'needsNotification': '1' if (notified(key, section, self.notice) if '/注' in key else hand('notification', lambda: notified(key, section, self.notice))) else '', 'criterion': hand('criterion', lambda: ''),
        }

def readings(names):
    """名前の読み。macOS の分かち書き（kana.swift）で作る"""
    import subprocess
    fixes = sorted((l.rstrip('\n').split('\t') for l in open(os.path.join(HERE, 'kana-fix.tsv'), encoding='utf8') if l.strip() and not l.startswith('#')), key=lambda x: -len(x[0]))
    def fixed(name):
        for word, reading in fixes: name = name.replace(word, reading)
        return name
    out = subprocess.run(['swift', os.path.join(HERE, 'kana.swift')], input='\n'.join(map(fixed, names)) + '\n', capture_output=True, text=True, check=True).stdout.split('\n')
    assert len(out) - 1 == len(names)
    return [x.replace(',', '、') for x in out[:-1]]
