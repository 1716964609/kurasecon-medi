"""「診療報酬の算定方法」（厚生労働省法令等データベース）のページから、医科点数表の区分、項目、注を読み取る。
ふりがなは <rt> なので除き、字下げの深さで親子を決める。標準のライブラリだけを使う"""
import glob, html, os, re

class Node:
    """label は「1」「イ」「(1)」「注」など。points は末尾の点数で、なければ None"""
    def __init__(self, label, text, points, level, line):
        self.label, self.text, self.points, self.level, self.line, self.children = label, text, points, level, line, []
        self.parent = None
    def walk(self):
        yield self
        for c in self.children: yield from c.walk()

SECTION = re.compile(r'^([A-Z]\d{3}(?:―\d+)*)　(.*)$', re.S)
LABEL = re.compile(r'^(通則|注|[イロハニホヘ][イロハニホヘトチリヌルヲワカヨタレソツネナラムウヰノオクヤマケフコエテアサキユメミシヱヒモセスン]|\d+|[イロハニホヘトチリヌルヲワカヨタレソツネナラムウヰノオクヤマケフコエテアサキユメミシヱヒモセスン]|\(\d+\)|[ⅰⅱⅲⅳⅴⅵⅶⅷⅸⅹ]+|[①-⑳]|\([ⅰ-ⅹ]+\))(?:　(.*))?$', re.S)
POINTS = re.compile(r'^(.*?)　?([\d,]+)点$', re.S)

def lines(folder):
    for path in sorted(glob.glob(os.path.join(folder, 'p*.html')), key=lambda p: int(re.findall(r'\d+', os.path.basename(p))[0])):
        page = re.sub(r'<rt>.*?</rt>|<rp>.*?</rp>', '', open(path, encoding='utf8').read(), flags=re.S)
        for m in re.finditer(r'<div id="(l\d+)" class="eline">(.*?)</div>', page, flags=re.S):
            level = re.search(r'margin-left:(-?[\d.]+)em', m.group(2))
            yield m.group(1), float(level.group(1)) if level else None, html.unescape(re.sub(r'<[^>]+>', '', m.group(2))).strip()

def medical(folder):
    """別表第一の本文だけ。目次の後の「第1章」から、別表第二の前まで"""
    inside, seen = False, 0
    for line, level, text in lines(folder):
        if text == '別表第一': inside = True
        elif text.startswith('別表第二') and level is None: return
        if inside: yield line, level, text

def read(folder):
    """根の一覧。区分番号のない見出し（章、部、節、款）も、順に入れる"""
    roots, stack = [], []
    for line, level, text in medical(folder):
        if not text: continue
        level = level or 0.0
        s, l = SECTION.match(text), LABEL.match(text)
        label, body = (s.group(1).replace('―', '-'), s.group(2)) if s else (l.group(1), l.group(2) or '') if l else ('', text)
        p = POINTS.match(body)
        node = Node(label, p.group(1) if p else body, int(p.group(2).replace(',', '')) if p else None, level, line)
        if s or re.match(r'^第\d+[章部節款]　', text) or label == '通則': stack = []
        while stack and stack[-1].level >= level: stack.pop()
        if stack: node.parent = stack[-1]; stack[-1].children.append(node)
        else: roots.append(node)
        stack.append(node)
    return roots
