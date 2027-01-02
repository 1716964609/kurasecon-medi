"""薬価基準収載品目リスト（厚生労働省）から、見本の薬のマスターを作る。

使い方：python3 -I medicines.py <薬価の一覧の Excel のフォルダ> <NDB の処方薬の Excel のフォルダ> <選定療養の対象の一覧の Excel> <出力先>

薬価、品名、規格は薬価の一覧のもの。9 桁のコードと単位は、NDB オープンデータにある。どの行とつなぐかは、薬価基準収載医薬品コードで決める。
NDB にない薬には、見本のコード（96 で始まる）を付け、単位は規格の文字から決める。
"""
import csv, glob, gzip, io, os, re, sys, unicodedata
from decimal import Decimal, ROUND_HALF_UP

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from workbook import book

# 薬効分類の 81 と 82 は麻薬。ケタミンは、分類は全身麻酔剤だが、麻薬を指定する政令で麻薬とされている
FORMS = {'内用薬': '内用', '外用薬': '外用', '注射薬': '注射', '歯科用薬剤': '歯科'}


def normal(text):
    return re.sub(r'\s+', '', unicodedata.normalize('NFKC', text))


def price(amount):
    """Excel の中では 79.599999999999994 のように入っているので、銭の位で四捨五入する"""
    return str(Decimal(amount).quantize(Decimal('0.01'), ROUND_HALF_UP))


def unit_of(standard):
    """規格の最後にある単位。「５ｍｇ１錠」は錠、「１０ｍＬ１管」は管、「１％１ｇ」は ｇ"""
    text = re.sub(r'（.*?）|\(.*?\)', '', standard).strip().replace('㎡', 'ｍ２')
    found = re.search(r'[０-９0-9．.，,]+(?:万|億)?([^０-９0-9．.，,％%（(]+|ｃｍ２?)$', text)
    unit = unicodedata.normalize('NFKC', found[1]) if found else None
    # 「７．５ｃｍ×１０ｃｍ」のような大きさだけのものは、貼り薬の 1 枚
    return '枚' if unit in ('cm', 'cm2') else unit


def amount_of(standard):
    """薬価が決まっている量。「１０ｇ」なら 10。「５ｍｇ１錠」や「１０ｍＬ１管」は、最後の数の 1"""
    # 「１４ｃ㎡１枚」の面積の 2 が、次の数とつながらないようにする
    text = unicodedata.normalize('NFKC', re.sub(r'（.*?）|\(.*?\)', '', standard).replace('㎡', 'm ')).replace(',', '').strip()
    found = re.search(r'(\d+(?:\.\d+)?)(g|mL|枚|錠|カプセル|個|包|組|回分|管|瓶|袋|筒|キット|MBq|丸|mLバイアル)$', text)
    return Decimal(found[1]) if found else Decimal(1)


def usage(folder):
    """NDB の表から、薬価基準収載医薬品コードごとの（9 桁のコード、品名、単位、数量）"""
    found = {}
    for path in sorted(glob.glob(os.path.join(folder, '*.xlsx'))):
        if re.search(r'科(用薬剤.*)?\.xlsx$', path) and '】外来' in path and ('_医科' in path or '_歯科' in path):
            continue
        for sheet, rows in book(path):
            for row in rows():
                if len(row) > 8 and re.fullmatch(r'\d{9}', row[2].strip()):
                    count = Decimal(row[8]) if re.fullmatch(r'[\d.E+]+', row[8]) else Decimal(0)
                    key = found.setdefault(row[5].strip(), {}).setdefault(row[2].strip(), [row[3].strip(), row[4].strip(), {}])
                    # 入院、外来、院外は別の表なので、足し合わせる
                    place = '入院' if '入院' in path or '入院' in sheet else '外来'
                    key[2][place] = key[2].get(place, Decimal(0)) + count
    return found


# 手元の国のマスターと突き合わせて、いまは別の行の薬のコードだと分かったもの。見本のコードにする
REFUSED = {'621151108'}


def move(items, used):
    """令和 6 年度の後で、銘柄ごとの行に分かれた薬。コードの品名が、同じ成分と規格の別の行の品名に長く合うときは、そちらの行のコードにする"""
    groups = {}
    for item in items:
        groups.setdefault(item['薬価基準収載医薬品コード'].strip()[:9], {})[item['薬価基準収載医薬品コード'].strip()] = item
    for key, codes in list(used.items()):
        group = groups.get(key[:9], {})
        if key not in group:
            continue
        same = {other: normal(item['品名']) for other, item in group.items() if item['規格'] == group[key]['規格']}
        for code, value in list(codes.items()):
            length = {other: len(name) if normal(value[0]).startswith(name) else 0 for other, name in same.items()}
            nearest = max(length, key=length.get)
            if length[nearest] > length[key]:
                used.setdefault(nearest, {})[code] = codes.pop(code)


def main(lists, ndb, long_listed, out):
    used = usage(ndb)
    items, generic = [], {}
    for path in sorted(glob.glob(os.path.join(lists, '*.xlsx'))):
        for _, rows in book(path):
            rows = iter(rows())
            head = [c.replace('\n', '') for c in next(rows)]
            if head[0] == '区分':
                items += [dict(zip(head, row + [''] * (len(head) - len(row)))) for row in rows if row and row[0] in FORMS]
            elif head[0] == '薬価基準収載医薬品コード':
                generic.update({row[0]: row[3] for row in rows if len(row) > 3})
    move(items, used)
    result, taken, serial = [], set(), 0
    amounts = {item['薬価基準収載医薬品コード'].strip(): quantity_of(used.get(item['薬価基準収載医薬品コード'].strip(), {})) for item in items}
    for item in items:
        key = item['薬価基準収載医薬品コード'].strip()
        codes = used.get(key, {})
        free = {code: value for code, value in codes.items() if code not in taken}
        # 「（選）」は、選定療養のときに使う別のコードで、薬価も違う
        free = {code: value for code, value in free.items() if '（選）' not in value[0] and code not in REFUSED}
        if free:
            name = normal(item['品名'])
            code = max(free, key=lambda c: (normal(free[c][0])[:20] == name[:20], sum(free[c][2].values()), c))
            unit, origin, counts = unicodedata.normalize('NFKC', free[code][1]), 'NDB', free[code][2]
            # 「１シート」ごとの薬価は、1 シートの錠数が一覧にないので、1 錠の価格に直せない
            unit = 'シート' if item['規格'].strip().endswith('１シート') else unit
        else:
            serial += 1
            code, unit, origin, counts = f'96{serial:07d}', unit_of(item['規格']), '見本', {}
        taken.add(code)
        # NDB で単位が空なのは、「２０，０００単位」ごとに薬価が決まっている薬
        unit = unit or unit_of(item['規格']) or (re.search(r'[\d,]+単位$', unicodedata.normalize('NFKC', item['規格'])) or [None])[0]
        if not unit:
            sys.exit(f"単位が分かりません：{item['品名']} {item['規格']}")
        flag = generic.get(key, '')
        result.append({
            'code': code, 'listCode': key, 'name': item['品名'].strip(), 'ingredient': item['成分名'].strip().replace(',', '，'), 'unit': unit, 'price': price(Decimal(item['薬価']) / amount_of(item['規格'])), 'dosageForm': FORMS[item['区分']],
            'isNarcotic': '1' if key[:2] in ('81', '82') or item['成分名'].startswith('ケタミン') else '', 'hasGeneric': '1' if flag.startswith('2') else '', 'isGeneric': '1' if flag.startswith('3') else '',
            'inpatient': str(int(counts.get('入院', 0)) or ''), 'outpatient': str(int(counts.get('外来', 0)) or ''), 'codeOrigin': origin,
        })
    write(os.path.join(out, 'medicines.csv.gz'), result)
    by_key = {}
    for row in result:
        by_key.setdefault(row['listCode'], row)
    write_plain(os.path.join(out, 'formulary.csv'), formulary(result, {key for key, flag in generic.items() if flag.startswith(('3', '★'))}, amounts, used))
    special, missing = [], []
    for _, rows in book(long_listed):
        for row in rows():
            if len(row) > 8 and re.fullmatch(r'\d{7}\w\d{4}', row[0]):
                if row[0] in by_key:
                    # 「１０ｍＬ」ごとの価格は、薬価と同じく 1 mL に直す
                    amount = amount_of(row[3])
                    generic_price, half, insured = (price(Decimal(row[i]) / amount) for i in (6, 7, 8))
                    special.append({'code': by_key[row[0]]['code'], 'name': row[1].strip(), 'maxGenericPrice': generic_price, 'halfDifference': half, 'insuredPrice': insured})
                else:
                    missing.append(row[1])
    write(os.path.join(out, 'long-listed.csv.gz'), special)
    print('薬', len(result), '本物のコード', sum(r['codeOrigin'] == 'NDB' for r in result), '麻薬', sum(r['isNarcotic'] == '1' for r in result), '選定療養の対象', len(special), '薬価の一覧にない対象', len(missing))


# 採用薬の見本に入れる数。数量は単位の違う薬の間では比べられないので、単位ごとに枠を分ける
FORMULARY = {
    '内用': {('錠', 'カプセル'): 140, ('g',): 30, ('mL',): 20, ('包',): 10},
    '外用': {('g',): 16, ('mL',): 12, ('枚',): 10, ('瓶',): 5, ('個',): 5, ('キット',): 2},
    '注射': {('瓶',): 18, ('管',): 14, ('袋',): 8, ('筒',): 6, ('キット',): 4},
}


def quantity_of(codes):
    """薬価の一覧の 1 行の数量。会社の違う品目が 1 行にまとまっている薬では、すべてのコードの数量を足す"""
    return sum((sum(places.values()) for _, _, places in codes.values()), Decimal(0))


def formulary(rows, generics, amounts, used):
    """
    全国でよく使われる薬。順位は、成分と剤形ごとに、すべての品目の数量を足して決める。入れるのは、その中で数量のいちばん多い後発品（なければ先発品）の 1 品目。
    後発品には、先発品と薬価が同じか高いもの（一覧の「★」）も入れる。数量のない品目は選ばない
    """
    # 薬価の一覧から消えた品目の数量も足せるように、コードの初めの 7 桁（薬効と成分）ごとに数える
    totals = {}
    for key, codes in used.items():
        for _, unit, places in codes.values():
            group = key[:7], unicodedata.normalize('NFKC', unit)
            totals[group] = totals.get(group, Decimal(0)) + sum(places.values())
    chosen = []
    for form, sizes in FORMULARY.items():
        for units, size in sizes.items():
            groups = {}
            for row in rows:
                if row['dosageForm'] == form and row['unit'] in units and not row['isNarcotic'] and amounts[row['listCode']]:
                    groups.setdefault(row['ingredient'].replace('水和物', ''), []).append(row)

            def total(group):
                return sum(totals.get((key, unit), 0) for key in {row['listCode'][:7] for row in group} for unit in units)

            # 「水和物」の有無だけが違う名前は、同じ成分とみなす
            for group in sorted(groups.values(), key=lambda group: (-total(group), group[0]['listCode']))[:size]:
                best = max(group, key=lambda row: (row['listCode'] in generics, amounts[row['listCode']], row['code']))
                chosen.append(best)
    # 瓶、管、袋で同じ品名の輸液がある。採用薬の名前は重ねられないので、単位を添える
    names = [row['name'] for row in chosen]
    return [{'code': row['code'], 'name': f"{row['name']}（{row['unit']}）" if names.count(row['name']) > 1 else row['name']} for row in chosen]


def write_plain(path, rows):
    with open(path, 'w', encoding='utf-8', newline='') as file:
        writer = csv.DictWriter(file, rows[0].keys(), lineterminator='\n')
        writer.writeheader()
        writer.writerows(rows)


def write(path, rows):
    text = io.StringIO()
    writer = csv.DictWriter(text, rows[0].keys(), lineterminator='\n')
    writer.writeheader()
    writer.writerows(rows)
    # 作り直しても同じ中身になるように、時刻を入れない
    with open(path, 'wb') as file, gzip.GzipFile('', 'wb', 9, file, 0) as packed:
        packed.write(text.getvalue().encode())


if __name__ == '__main__':
    main(*sys.argv[1:])
