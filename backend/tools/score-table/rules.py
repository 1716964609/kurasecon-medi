"""告示の注から、「一緒に取れない」「含まれる」「回数」を読み取る。
項目は、キー（B001/5、A000/注16 など）か、区分番号（D007）か、部の文字（D）で指す"""
import csv, glob, os, re, sys, unicodedata
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from notice import read
from table import label_path, clean, note_of, SPLIT

REF = re.compile(r'(?:区分番号|(?<![A-Za-z0-9―「]))([A-Z]\d{3}(?:―\d+)*)((?:の(?:\d+|注\d+(?:の[イロハニホヘト])?|[イロハニホヘト]))*)(?:に掲げる[^、。に区]*?((?:の注?\d+)+)(?:に規定する|に掲げる|(?=、|。|又は|若しくは|及び|は|を|の)))?')
SPAN = re.compile(r'区分番号([A-Z]\d{3}(?:―\d+)*)(?:に掲げる[^、。区]{0,40}?)?から(?:区分番号)?([A-Z]\d{3}(?:―\d+)*)(?:に掲げる[^、。]{0,40}?)?まで')
PARTS = {'医学管理等': 'B', '在宅医療': 'C', '検査': 'D', '画像診断': 'E', '投薬': 'F', '注射': 'G', 'リハビリテーション': 'H', '精神科専門療法': 'I', '処置': 'J', '手術': 'K', '麻酔': 'L', '放射線治療': 'M', '病理診断': 'N'}
PART = re.compile(r'第\d+部(?:に掲げる|に規定する)?(' + '|'.join(PARTS) + r')(?!の(?:通則|区分|第))')

def key_of(section, rest):
    section = section.replace('―', '-'); key = section
    for x in re.findall(r'の(注?)(\d+|[イロハニホヘト])', rest):
        key += ('' if '/' in key else '/') + x[0] + x[1]
    return key

def without_brackets(text):
    """いちばん外のかっこの中を除く。中に「除く」があれば、例外があることを返す"""
    out, depth, inside, excluded = '', 0, '', False
    for ch in text:
        if ch in '(（':
            depth += 1
            if depth == 1: inside = ''; continue
        if ch in ')）':
            depth -= 1
            if depth == 0: excluded = excluded or '除く' in inside or '限る' in inside; continue
        if depth: inside += ch
        else: out += ch
    return out, excluded

def refs(text, sections):
    """文にある項目。範囲は、その間の区分すべて"""
    found = []
    def inside(m):
        a, b = m.group(1).replace('―', '-'), m.group(2).replace('―', '-')
        if a in sections and b in sections: found.extend(sections[sections.index(a):sections.index(b) + 1])
        return ''
    text = SPAN.sub(inside, text)
    found += [key_of(m.group(1), m.group(2) + (m.group(3) or '')) for m in REF.finditer(text)]
    found += [PARTS[m.group(1)] for m in PART.finditer(text)]
    return list(dict.fromkeys(found))

VISITS = ('A000', 'A001', 'A002', 'C000', 'C001', 'C001-2')
def monthly(a, b):
    """月ごとに算定する管理料どうし、または管理料と処置などの組。基本診療料と訪問診療は、その日だけを見る"""
    heads = {a.split('/')[0], b.split('/')[0]}
    return not heads & set(VISITS) and any(h[0] in 'BC' or h in ('D026', 'D027', 'N006', 'N007', 'I016') for h in heads)

def scope_of(text, chapter):
    if re.search(r'属する月|一連の期間内', text): return '月'
    if re.search(r'同一日|同日|1日につき|行った日|算定する日|算定した日|当該日', text): return '日'
    if re.search(r'同一月|同月|同じ月|属する月|月に', text): return '月'
    if re.search(r'同一週|週に', text): return '週'
    if re.search(r'と同時に|に伴[いっ]|際して|に当たって|併せて行', text): return '同時'
    return ''

class Rule:
    def __init__(self, kind, items, others, scope, keeps='', count='', exception=False, basis=''):
        self.kind, self.items, self.others, self.scope, self.keeps, self.count, self.exception, self.basis = kind, items, others, scope, keeps, count, exception, basis

COUNT = re.compile(r'(?:(?:患者|患児|妊婦|妊産婦|1患者)?1?人?につき、?)?(?:(月|週|日|1日|1月|1週|入院中|退院時|(?:\d+)(?:月|年|週間|週|日)間?)(?:に|につき)?、?(\d+)回)(?:に限り|を限度|まで|を上限|に限る)')
ONCE = re.compile(r'(?:患者1人|患児1人|患者1人|1人の患者)につき、?(\d+)回(?:に限り|を限度)')

def sentences_of(text):
    """「。」で文に分ける。かっこの中の「。」では分けない"""
    out, depth, start = [], 0, 0
    for i, ch in enumerate(text):
        if ch in '(（': depth += 1
        elif ch in ')）': depth = max(0, depth - 1)
        elif ch == '。' and not depth: out.append(text[start:i + 1]); start = i + 1
    return out + [text[start:]]

def unit_of(text):
    """「1年」は 12月、「1日」は 日。退院の日の1回は、入院中に1回とする"""
    unit = re.sub(r'^1(?=日|月|週)', '', text).replace('週間', '週').rstrip('間')
    year = re.match(r'^(\d+)年$', unit)
    return f'{int(year.group(1)) * 12}月' if year else '入院中' if unit == '退院時' else unit

def subject(text, node, section):
    """「1については」「1のロについて」で始まれば、その項目。そうでなければ区分の全体か、注の上の項目"""
    m = re.match(r'^(\d+)(?:の([イロハニホヘト]))?(?:及び(\d+))?(?:については|について|は)、', text)
    base = note_of(node).parent
    if m:
        keys = [f'{section}/{m.group(1)}{m.group(2) or ""}'] + ([f'{section}/{m.group(3)}'] if m.group(3) else [])
        return keys
    return [label_path(base)]

def extract(roots):
    sections = [r.label for r in roots if re.match(r'^[A-Z]\d{3}', r.label)]
    title = {r.label: clean(r.text) for r in roots if r.label}
    out = []
    for root in roots:
        if not re.match(r'^[A-Z]\d{3}', root.label): continue
        section, chapter, own = root.label, root.label[0], re.sub(r'（.*?）', '', clean(root.text))
        for node in root.walk():
            note = note_of(node)
            if note is None:
                for m in re.finditer(r'\((1日|月|週|退院時|入院中)(?:につき)?(\d*)回?\)|\((入院初日)\)', node.text):
                    unit = {'1日': '日', '月': '月', '週': '週', '退院時': '入院中', '入院中': '入院中', None: '入院中'}[m.group(1)]
                    key = label_path(node)
                    if key and (unit != '月' or m.group(2)): out.append(Rule('回数', [key], [], unit, count=m.group(2) or '1', basis=key))
                continue
            key = label_path(node)
            if key is None: continue
            # 下の項目に分かれた注（イ、ロ …）は、文の続きとして読む
            sentences = sentences_of(re.sub(r'\s+', '', node.text))
            children = ''.join(re.sub(r'\s+', '', c.text) + '、' for c in node.walk() if c is not node)
            mine = subject(sentences[0], node, section)
            if re.search(r'加算として|所定点数に加算する', node.text + children): mine = [key]
            for i, raw in enumerate(sentences):
                if not raw: continue
                text, limited = without_brackets(raw)
                # 後ろの「ただし …」は例外になる
                later = ''.join(sentences[i + 1:i + 2])
                exception = limited and False or later.startswith('ただし') or 'この限りでない' in raw
                target = mine
                if re.search(r'区分番号[A-Z]\d{3}(?:―\d+)*に掲げる[^、。]*の注\d+に規定する[^。]*基準', text) and '算定しない' not in text: continue
                if text.startswith('ただし') and not re.search(r'算定しない|算定できない|含まれる', text): continue
                found = [x for x in refs(text, sections)]
                if '次に掲げる' in text and children and mine != [key]: found += [x for x in refs(children, sections) if x not in found]
                others = [x for x in found if x != section and not (x.startswith(section + '/') and x in mine)]
                if re.search(r'に含まれる', text) and others:
                    head = text[:text.index('に含まれる')]
                    last = re.split(r'[、。]|費用は|ものは', head)[-1]
                    if '所定点数' in last or own and own[:6] in last or not last:
                        out.append(Rule('包括', target, others, scope_of(text, chapter), exception=exception, basis=key))
                    else:
                        parents = [x for x in others if title.get(x.split('/')[0]) and re.sub(r'（.*?）', '', title[x.split('/')[0]])[:4] in last]
                        if parents: out.append(Rule('包括', parents, mine, scope_of(text, chapter), exception=exception, basis=key))
                elif re.search(r'算定しない|算定できない|算定することはできない|算定は行わない', text) and others:
                    m = re.search(r'を(?:算定|受けて|行)', text)
                    before = refs(text[:m.start()], sections) if m else []
                    tail = [x for x in others if x not in before]
                    if before and not tail: out.append(Rule('背反', target, [x for x in before if x in others], scope_of(text, chapter), keeps='相手', exception=exception, basis=key))
                    elif tail: out.append(Rule('背反', target, tail, scope_of(text, chapter), keeps='この項目', exception=exception, basis=key))
                elif '主たるもの' in text and others:
                    out.append(Rule('背反', target, others, scope_of(text, chapter), keeps='どちらか', exception=exception, basis=key))
                for m in COUNT.finditer(text):
                    unit = unit_of(m.group(1))
                    out.append(Rule('回数', target, [], unit, count=m.group(2), exception=exception, basis=key))
                for m in ONCE.finditer(text): out.append(Rule('回数', target, [], '患者', count=m.group(1), exception=exception, basis=key))
    return out


# ---- 留意事項の通知 ----
CREF = re.compile(r'「([A-Z]\d{3}(?:[-―－]\d+)*)」([^「」、。]{0,40}?)((?:の?「\d+(?:-\d+)?」)*)(?=[^「」]|$)|(?<![」A-Z])「(\d+)」')
CSPAN = re.compile(r'「([A-Z]\d{3}(?:[-―－]\d+)*)」[^「」。]{0,40}から「([A-Z]\d{3}(?:[-―－]\d+)*)」[^「」。]{0,40}?まで')
def plain_name(s):
    return re.sub(r'[\s()（）、。・「」,\-－―‐:：]', '', unicodedata.normalize('NFKC', s)).lower()

NAMES = {}
def load_names(folder):
    """部ごとの CSV の項目の名前。番号の中に検査がいくつも並ぶときに、名前で一つに決める"""
    for path in glob.glob(os.path.join(folder, '*.csv')):
        for row in csv.DictReader(open(path, encoding='utf8')): NAMES[row['key']] = plain_name(row['name'])

def named(key, after):
    """「1」アミラーゼ のように、番号の後ろに検査の名前が続けば、その検査だけを指す"""
    near = plain_name(re.split(r'[。]|「', after)[0].lstrip('の')[:60])
    hits = [k for k, n in NAMES.items() if k.startswith(key + '/') and len(n) > 1 and near.startswith(n)]
    return max(hits, key=lambda k: len(NAMES[k])) if hits else key

def circular_refs(text, section, sections, default=None):
    """通知の文にある項目。「31」だけなら、その区分の 31。「D018」…の「2」なら D018 の 2。続く「35」は、直前の区分のものとする"""
    found, current = [], section
    def inside(m):
        a, b = (re.sub('[―－]', '-', x) for x in m.groups())
        if a in sections and b in sections: found.extend(sections[sections.index(a):sections.index(b) + 1])
        return ''
    text = CSPAN.sub(inside, text)
    for m in re.finditer(r'「([A-Z]\d{3}(?:[-―－]\d+)*)」|「(\d+)」|「?注(\d+)」?(?!か)|本区分|本検査', text):
        if m.group(1):
            current = re.sub('[―－]', '-', m.group(1)); found.append(current)
        elif m.group(2) or m.group(3):
            key = named(f'{current}/{int(m.group(2))}', text[m.end():]) if m.group(2) else f'{current}/注{int(m.group(3))}'
            if found and found[-1] == current: found.pop()
            found.append(key)
        elif m.group() == '本検査':
            current = section; found.append(default or section)
        else: current = section
    return list(dict.fromkeys(x for x in found if x.split('/')[0] in sections))

def extract_circular(paragraphs, roots):
    sections = [r.label for r in roots if re.match(r'^[A-Z]\d{3}', r.label)]
    title = {r.label: re.sub(r'（.*?）', '', clean(r.text)) for r in roots if r.label}
    out = []
    for section, paragraph in paragraphs:
        if section not in sections: continue
        chapter = section[0]
        number = re.match(r'^\((\d+)\)', paragraph)
        basis = f'通知 {section}' + (f' ({number.group(1)})' if number else '')
        sentences = sentences_of(paragraph)
        first = re.search(r'「(\d+)」', sentences[0]); here = named(f'{section}/{int(first.group(1))}', sentences[0][first.end():]) if first and not re.search(r'「[A-Z]', sentences[0][:first.start()]) else section
        for i, raw in enumerate(sentences):
            text = without_brackets(raw)[0]
            exception = (sentences[i + 1:i + 2] or [''])[0].startswith('ただし') or bool(re.search(r'この限りでない|同一部位|同一の検体|同一検体|患者に対し|場合を除き|目的|困難|疑っ|疑い|疾患の|を除く', text))
            if re.search(r'訪問看護ステーション|他の保険医療機関|特別の関係|場合においても|併せて算定できるが', text): continue
            found = circular_refs(text, section, sections, here)
            if '主たるもの' in text:
                if re.search(r'\d+項目以上|[23]つ|2項目', text) or '算定' not in text: continue
                if section not in [f.split('/')[0] for f in found]: found.append(here)
                for a in range(len(found)):
                    if found[a + 1:]: out.append(Rule('背反', [found[a]], found[a + 1:], scope_of(text, chapter) or '同時', keeps='どちらか', exception=exception, basis=basis))
            elif re.search(r'含まれ', text) and found:
                if not re.search(r'所定点数に含まれ|' + re.escape(title[section][:5]) + r'[^、]*に含まれ', text): continue
                others = [x for x in found if x.split('/')[0] != section]
                mine = [x for x in found if x.split('/')[0] == section] or [here]
                if others: out.append(Rule('包括', mine, others, scope_of(text, chapter) or '同時', exception=exception, basis=basis))
            elif re.search(r'算定できない|算定しない|算定することはできない', text) and found:
                m = re.search(r'を(?:算定|受けて|行|実施)', text)
                before = circular_refs(text[:m.start()], section, sections, here) if m else []
                own = [x for x in found if x.split('/')[0] == section] or [here]
                if re.search(r'加算は[^。]*算定(?:できない|しない)', text) and '/注' not in own[0]: continue
                others = [x for x in found if x.split('/')[0] != section]
                if not others: continue
                tail = [x for x in others if x not in before]
                if before and not tail: out.append(Rule('背反', own, others, scope_of(text, chapter), keeps='相手', exception=exception, basis=basis))
                elif tail: out.append(Rule('背反', own, tail, scope_of(text, chapter), keeps='この項目', exception=exception, basis=basis))
            if not re.search(r'加算', text):
                for m in COUNT.finditer(text):
                    unit = unit_of(m.group(1))
                    own = [x for x in found if x.split('/')[0] == section]
                    if own == [section] and sum(k.startswith(section + '/') and '/注' not in k for k in NAMES) > 8: continue
                    if not own and sum(k.startswith(section + '/') and '/注' not in k for k in NAMES) > 8: continue
                    # 「A、B 及び C は、3 月に 1 回に限り」は、並んだ項目のそれぞれの回数になる
                    head = text[:text.index('は、')] if 'は、' in text else ''
                    if len(own) > 1 and not re.search(r'併せて|合わせて|いずれか|同時|若しくは|又は', re.sub(r'（[^）]*）', '', head)) and not re.search(r'併せて|合わせて|いずれか', text) and circular_refs(head, section, sections, here) == own and all('/' in x for x in own):
                        for x in own: out.append(Rule('回数', [x], [], unit, count=m.group(2), exception=exception, basis=basis))
                    if len(own) == 1 or '/' not in section and not found: out.append(Rule('回数', own or [section], [], unit, count=m.group(2), exception=exception, basis=basis))
    return out


# ---- 注に並んだ名前（「次に掲げるもの」） ----
def name_parts(text):
    """「A、B及びC」を分ける。かっこの中と、「ナトリウム及びクロール」のような一つの名前は分けない"""
    out, depth, word = [], 0, ''
    for ch in re.sub(r'ナトリウム及びクロール', 'ナトリウム＆クロール', re.sub(r'無機リン及びリン酸', '無機リン＆リン酸', re.sub(r'構造蛋白及び非構造', '構造蛋白＆非構造', text))):
        if ch in '(（': depth += 1
        if ch in ')）': depth -= 1
        if ch == '、' and not depth: out.append(word); word = ''
        else: word += ch
    out.append(word)
    parts = [p for w in out for p in re.split(r'(?:及び|又は|並びに|若しくは)(?![^(（]*[)）])', w)]
    return [p.replace('＆', '及び') for p in parts if p]

def listed(node, roots):
    """「次に掲げるもの」に並んだ項目のキーと、見つからなかった名前。区分の名前の下に検査の名前が並ぶときは、その区分の中で探す"""
    titles = {plain_name(re.sub(r'（.*?）|\(.*?\)', '', clean(r.text))): r.label for r in roots if re.match(r'^[A-Z]\d{3}', r.label)}
    keys, missing, labels = [], [], [r.label for r in roots]
    texts = [re.sub(r'\s+', '', n.text) for child in node.children for n in child.walk()]
    def title(text):
        name = re.sub(r'\(.*\)', '', text)
        return titles.get(plain_name(name)) or titles.get(plain_name(name) + '検査')
    section = None
    for i, text in enumerate(texts):
        following = texts[i + 1] if i + 1 < len(texts) else ''
        if title(text):
            section = title(text)
            # 後ろに検査の名前が並ぶときは、区分の全体ではなく、その名前のものだけ
            if not following or title(following): keys.append(section)
            continue
        if '区分番号' in text:
            keys.extend(refs(without_brackets(text)[0], labels)); continue
        for part in name_parts(text):
            name, short = plain_name(part), plain_name(re.sub(r'\(.*?\)', '', part))
            mine = [(k, v) for k, v in NAMES.items() if section and re.match(re.escape(section) + r'(/|$)', k) and '/注' not in k]
            hits = [k for k, v in mine if v == name or plain_name(k.split('/')[-1]) == name] or [k for k, v in mine if v.startswith(name)] or [k for k, v in mine if len(short) > 2 and v.startswith(short)]
            if hits: keys.extend(hits)
            else: missing.append(f'{section or ""}:{part}')
    return list(dict.fromkeys(keys)), missing
