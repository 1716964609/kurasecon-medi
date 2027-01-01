"""notice.py の木から、1 項目 1 行の表を作る。注と通則の加算も行にする。読み取れなかった注は skipped に残す"""
import os, re
from notice import read

CIRCLED = str.maketrans('', '', '')
WIDE = str.maketrans('0123456789', '０１２３４５６７８９')
def brackets(s): return s.replace('(', '（').replace(')', '）')

def clean(text):
    return brackets(re.sub(r'\s+', ' ', text).strip())

def label_path(node):
    """区分番号からの道筋。例：E200/1イ（2）、A001/注10イ、D007/1"""
    parts, n = [], node
    while n is not None: parts.append(n); n = n.parent
    parts.reverse()
    head, rest = parts[0].label, parts[1:]
    out, note = '', False
    for p in rest:
        if p.label == '注':
            out += ('/' if out else '') + '注'; note = True
        elif p.label == '': return None
        else: out += ('-' if out[-1:].isdigit() and p.label[0].isdigit() else '') + brackets(p.label)
    return head + ('/' + out if out else '')

NUM = r'(?:[\d,]+)'
NAMES = r'((?:[^、。（）()]|\([^()]*\))*?加算(?:\d|\([^()]*\))?(?:(?:、|又は|若しくは|及び|並びに)(?:[^、。]*?)加算(?:\d|\([^()]*\))?)*)として、'
SPLIT = re.compile(r'、|又は|若しくは|及び|並びに')

def split_names(text):
    return [x for x in SPLIT.split(text) if x]

def additions(text):
    """注の文にある加算。[(名前, 点数, 種類)]。種類は 点数 か 割合加算。読み取れなければ None"""
    found = []
    for m in re.finditer(NAMES + r'([^。]*?)(?:を(?:更に|さらに)?(?:所定点数|それぞれ所定点数|当該[^。、]*?点数|[^。、]*?)に(?:それぞれ)?加算|を加算)', text):
        names, body = split_names(m.group(1)), m.group(2)
        points = [int(x.replace(',', '')) for x in re.findall(r'(\d[\d,]*)点', body)]
        rates = [int(x) for x in re.findall(r'100分の(\d+)', body)]
        if points and not rates and len(points) == len(names): found += [(n, p, '点数') for n, p in zip(names, points)]
        elif rates and not points and len(rates) == len(names): found += [(n, p, '割合加算') for n, p in zip(names, rates)]
        elif points and not rates and len(points) == 1: found += [(n, points[0], '点数') for n in names]
        elif len(points) > 1 or rates: return None
    return found

def single_name(text):
    m = re.search(NAMES, text)
    return m.group(1) if m else None

class Row:
    def __init__(self, key, section, name, points, kind, node): self.key, self.section, self.name, self.points, self.kind, self.node = key, section, name, points, kind, node

def base_name(node):
    """注の外の項目の名前。上の項目の名前を、かっこで続ける"""
    chain, n = [], node
    while n is not None: chain.append(clean(n.text)); n = n.parent
    chain.reverse()
    return chain[0] + ''.join(f'（{x}）' for x in chain[1:] if x)

def note_of(node):
    n = node
    while n is not None:
        if n.label == '注': return n
        n = n.parent
    return None

ALTERNATIVE = re.compile(r'^(.*?)　?([\d,]+)点\((.*?場合|.*?)(?:にあっては|については)、([\d,]+)点\)$', re.S)

def split_points(node):
    """「…点(生活療養を受ける場合にあっては、…点)」は、二つの行にする"""
    m = ALTERNATIVE.match(node.text)
    if node.points is None and m:
        node.text, node.points = m.group(1), int(m.group(2).replace(',', ''))
        when = re.sub(r'^.*\(以下この表において「(生活療養)」という。\)', r'\1', m.group(3))
        node.alternative = (clean(when), int(m.group(4).replace(',', '')))
    else: node.alternative = None

def hand(folder, roots):
    """手で書いた行。{o} は区分の名前、{2イ} はその項目の名前に置き換える"""
    names = {label_path(n): base_name(n) for r in roots for n in r.walk() if label_path(n)}
    for r in roots:
        if r.label == '通則' and r.children and any(n.label == '11' for n in r.children): names.update({'A/第2部' + label_path(n).replace('通則/', '通則'): clean(n.text) for n in r.walk()})
    for line in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'hand.tsv'), encoding='utf8'):
        if line.startswith('#') or not line.strip(): continue
        key, name, points, kind = line.rstrip('\n').split('\t')
        section = key.split('/')[0]
        name = re.sub(r'\{(.+?)\}', lambda m: names[section if m.group(1) == 'o' else f'{section}/{m.group(1)}'], name)
        yield Row(key, section, name, int(points), kind, None)

def rows(folder):
    """(行, 読み取れなかった注)"""
    roots = read(folder)
    for r in roots:
        for n in r.walk(): split_points(n)
    out, skipped = every(roots)
    added = list(hand(folder, roots))
    covered = {r.key for r in added} | {'/'.join(r.key.split('/')[:i]) for r in added for i in (2, 3)}
    out = [r for r in out if r.key not in {a.key for a in added}] + added
    return out, [s for s in skipped if s[0] not in covered and not any(a.startswith(s[0]) for a in covered)]

def every(roots):
    out, skipped, chapter, block = [], [], None, None
    for root in roots:
        if re.match(r'^第\d+部　', root.text): chapter, block = root.text, ''
        elif re.match(r'^第\d+[節款]　', root.text): block = root.text
        if root.label == '通則' or (root.label == '' and not re.match(r'^第\d+', root.text)):
            general(root, chapter, block, out, skipped); continue
        if not re.match(r'^[A-Z]\d{3}', root.label): continue
        title = clean(root.text)
        for node in root.walk():
            note = note_of(node)
            if note is None:
                if node.points is not None:
                    out.append(Row(label_path(node), root.label, base_name(node), node.points, '点数', node))
                    if node.alternative: out.append(Row(label_path(node) + '/' + node.alternative[0], root.label, f'{base_name(node)}（{node.alternative[0]}）', node.alternative[1], '点数', node))
                continue
            if note.parent is not root: owner = base_name(note.parent)
            else: owner = title
            emit(node, root.label, owner, out, skipped)
    return out, skipped

CONDITION = re.compile(r'([^、。]{2,90}?場合)(?:\([^()]*\))?(?:について|に限り|に)?(?:は|には|において)?、')

def condition_of(text, end):
    """点数の前にある「…場合」。なければ空"""
    found = [m.group(1) for m in CONDITION.finditer(text[:end])]
    return clean(found[-1]) if found else ''

def plain(text):
    """名前のない加算、置き換わる点数、割合での算定。[(名前, 点数, 種類)]。一つに決まらなければ空"""
    text = re.split(r'ただし、|この場合において、', text)[0]
    points = list(re.finditer(r'(\d[\d,]*)点', text)); rates = list(re.finditer(r'100分の(\d+)', text))
    if len(points) == 1 and not rates:
        p, after = points[0], text[points[0].end():]
        value, when = int(p.group(1).replace(',', '')), condition_of(text, p.start())
        if not when: return []
        if re.match(r'を[^。]{0,40}?(?:加算する|加えて)', after): return [(f'{when}の加算', value, '点数')]
        if re.match(r'(?:を算定する|により算定する|とする)', after): return [(when, value, '点数')]
    if len(rates) == 1 and not points:
        r, after = rates[0], text[rates[0].end():]
        value, when = int(r.group(1)), condition_of(text, r.start())
        if not when: return []
        if re.match(r'に相当する点数を(?:所定点数に)?加算', after): return [(f'{when}の加算', value, '割合加算')]
        if re.match(r'に相当する点数(?:により|を)算定', after) and value < 100: return [(when, 100 - value, '割合減算')]
    return []

def emit(node, section, owner, out, skipped):
    key = label_path(node)
    if key is None: return
    if node.points is not None:
        p, name, above = node.parent, None, []
        while p is not None and p.label != '注' and name is None:
            name = single_name(p.text)
            if name is None and len(p.text) < 60: above.append(clean(p.text))
            p = p.parent
        if p is not None and name is None: name = single_name(p.text)
        label = clean(node.text)
        inner = ''.join(f'（{x}）' for x in above[::-1] if x)
        if re.search(r'加算(?:[\dⅠ-Ⅹ]|（[^（）]*）)?$', label): full = f'{label}（{owner}）'
        elif name: full = f'{clean(name)}（{owner}）{inner}（{label}）'
        else: full = f'{owner}{inner}（{label}）'
        out.append(Row(key, section, full, node.points, '点数', node))
        if node.alternative: out.append(Row(key + '/' + node.alternative[0], section, f'{full}（{node.alternative[0]}）', node.alternative[1], '点数', node))
        return
    if not re.search(r'\d点|100分の', node.text): return
    found = additions(node.text)
    if not found: found = plain(node.text)
    if not found: skipped.append((key, node.text, '読み取れない')); return
    for name, points, kind in found:
        k = key if len(found) == 1 else f'{key}/{clean(name)}'
        out.append(Row(k, section, f'{clean(name)}（{owner}）', points, kind, node))

def chain_of(node):
    c = []
    while node is not None: c.append(node); node = node.parent
    return c[::-1]

def general(root, chapter, block, out, skipped):
    pass
