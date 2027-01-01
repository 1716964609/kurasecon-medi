"""材料価格基準（告示）から、見本の特定器材のマスターを作る。医科で使う別表Ⅰ～Ⅲだけを読む。

使い方：python3 -I equipment.py <告示の HTML のフォルダ> <NDB の特定保険医療材料の Excel> <出力先>

名称と価格は告示のもの。9 桁のコードは、NDB オープンデータの同じ区分で、名前が近いもの。名前だけでは決まらないものは equipment-codes.tsv に書く。
NDB にないものには、見本のコード（97 で始まる）を付ける。
"""
import csv, glob, os, re, sys, unicodedata
from html.parser import HTMLParser

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from medicines import write
from workbook import book

# 細目の番号の書き方。上の段から順に
LEVELS = [r'\(\d+\)', r'[①-⑳㉑-㉟]', r'[ア-ン]', r'[ⅰ-ⅻ]|[ivx]+', r'[A-Za-z]']


class Notice(HTMLParser):
    """表の行と、表の外の段落（別表の見出し）を、順に集める"""
    def __init__(self):
        super().__init__()
        self.rows, self.cell, self.line, self.is_ruby = [], None, None, False

    def handle_starttag(self, tag, _):
        if tag in ('rt', 'rp'):
            self.is_ruby = True
        elif tag == 'tr':
            self.rows.append([])
        elif tag == 'td':
            self.cell = []
        elif tag == 'p' and self.cell is None:
            self.line = []

    def handle_endtag(self, tag):
        if tag in ('rt', 'rp'):
            self.is_ruby = False
        elif tag == 'td' and self.cell is not None:
            self.rows[-1].append(''.join(self.cell).strip())
            self.cell = None
        elif tag == 'p' and self.line is not None:
            self.rows.append(['見出し', ''.join(self.line).strip()])
            self.line = None

    def handle_data(self, data):
        if self.is_ruby:
            return
        if self.cell is not None:
            self.cell.append(data)
        elif self.line is not None:
            self.line.append(data)


def read(folder):
    """（別表、区分番号、区分名、細目の道、単位、価格）"""
    items, special, table, number, title, path = [], {}, None, None, None, {}
    for file in sorted(glob.glob(os.path.join(folder, 'm*.html'))):
        notice = Notice()
        notice.feed(open(file, encoding='utf-8').read())
        for row in notice.rows:
            if row and row[0] == '見出し':
                if row[1][:1] in 'ⅠⅡⅢⅣⅤⅥⅦⅧⅨ' and row[1]:
                    table = 'ⅠⅡⅢⅣⅤⅥⅦⅧⅨ'.index(row[1][0]) + 1
                continue
            # 経過措置(2)：期間だけ価格が違うもの。行の初めにある期間（令和 8 年 6 月 1 日から）のものだけを使う
            if table == 9 and len(row) == 3 and '承認番号' not in row[0] and row[1].startswith('令和8年6月1日から'):
                special[plain(re.sub(r'\(\d+\)|[①-⑳]', '', row[0]))] = row[2].rstrip('円').replace(',', '')
            if table not in (1, 2, 3) or len(row) < 3 or not any(row):
                continue
            name, text = row[1].strip(), row[-1].strip()
            if re.fullmatch(r'\d{3}', row[0]):
                number, title, path = row[0], name, {}
            else:
                level = next((i for i, mark in enumerate(LEVELS) if re.match(f'({mark})[\\s　]', name)), None)
                if level is not None:
                    path = {k: v for k, v in path.items() if k < level}
                    path[level] = re.sub(r'^\S+[\s　]+', '', name)
                elif name and not name.startswith('注'):
                    path = {9: name}
            found = re.fullmatch(r'(?:(.*?)[\s　]+)?([\d,]+(?:\.\d+)?)円', text)
            if found and number:
                unit = re.sub(r'^1|当たり$', '', found[1] or '') or ('枚' if table == 3 else '')
                items.append((table, number, title, [path[k] for k in sorted(path)], unit, found[2].replace(',', '')))
    names = [plain(f"{number}{title}{''.join(path)}") if table == 2 else '' for table, number, title, path, _, _ in items]
    missing = set(special) - set(names)
    if missing:
        sys.exit(f'経過措置の器材が見つかりません：{missing}')
    return [item[:5] + (special.get(name, item[5]),) for item, name in zip(items, names)]


def plain(text):
    return re.sub(r'\s', '', unicodedata.normalize('NFKC', text))


def coded(path):
    """NDB の表から、コードごとの（別表、区分番号、名称、数量）"""
    found = {}
    for _, rows in book(path):
        table = number = ''
        for row in rows():
            if len(row) < 7:
                continue
            table, number = (row[0] or table), (row[2] or number)
            if re.fullmatch(r'\d{9}', row[4]) and table.isdigit():
                count = float(row[6]) if re.fullmatch(r'[\d.E+]+', row[6]) else 0
                old = found.get(row[4])
                found[row[4]] = (int(table), number.zfill(3), row[5], count + (old[3] if old else 0))
    return found


def parts(text):
    # NDB では「（Ⅱ）」を「（２）」と書く
    text = re.sub('[ⅠⅡⅢⅣⅤⅥⅦⅧⅨⅩ]', lambda m: str('ⅠⅡⅢⅣⅤⅥⅦⅧⅨⅩ'.index(m[0]) + 1), text)
    text = re.sub(r'[\W_]', '', unicodedata.normalize('NFKC', text).replace('マルチルーメン', '多').replace('ブレードなし', 'ブレード無').replace('ブレードあり', 'ブレード有'))
    return {text[i:i + 2] for i in range(len(text) - 1)} | set(text)


def near(one, other):
    a, b = parts(one), parts(other)
    return 2 * len(a & b) / (len(a) + len(b)) if a and b else 0


def main(folder, ndb, out):
    items, codes = read(folder), coded(ndb)
    hand = {tuple(line.rstrip('\n').split('\t')[:2]): line.rstrip('\n').split('\t')[2] for line in open(os.path.join(HERE, 'equipment-codes.tsv'), encoding='utf-8') if line.strip() and not line.startswith('#')}
    names = [title + (f"（{'・'.join(path)}）" if path else '') for _, _, title, path, _, _ in items]
    found = {}
    for i, item in enumerate(items):
        code = hand.get((f'{item[0]}-{item[1]}', '・'.join(item[3])))
        if code:
            found[i] = None if code == '-' else code
    fixed = {c for c in hand.values()}
    pairs = []
    for i, item in enumerate(items):
        same = [c for c, v in codes.items() if v[:2] == item[:2] and c not in fixed]
        for code in same:
            # 区分に一つしかなければ、名前を比べるまでもない
            alone = len(same) == 1 and sum(x[:2] == item[:2] for x in items) == 1
            pairs.append((2 if alone else near(names[i], codes[code][2]), i, code))
    used = set()
    for score, i, code in sorted(pairs, key=lambda p: (-p[0], p[1], p[2])):
        if i not in found and code not in used and score >= 0.6:
            found[i] = code
            used.add(code)
    result, serial = [], 0
    for i, item in enumerate(items):
        code = found.get(i)
        if not code:
            serial += 1
        result.append({'code': code or f'97{serial:07d}', 'name': names[i], 'unit': item[4], 'price': item[5], 'table': item[0], 'section': item[1], 'quantity': int(codes[code][3]) if code in codes else '', 'codeOrigin': 'NDB' if code else '見本'})
    write(os.path.join(out, 'equipment.csv.gz'), result)
    print('器材', len(result), '本物のコード', sum(r['codeOrigin'] == 'NDB' for r in result))


if __name__ == '__main__':
    main(*sys.argv[1:])
