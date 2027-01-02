"""DPC の点数に含まれる項目か（保医発0318第4号 第3の1(3)）を、区分番号と注の番号から決める"""
import re

# 含まれる部（①）。A は入院基本料、入院基本料等加算、短期滞在手術等基本料。N は第 1 節（病理標本作製料）だけ
BUNDLED = set('ABDEFGJ')
# ①から除かれるもの（②）。「~」は、初めの番号から終わりの番号まで。「/」の後は、その項目だけ
SEPARATE = """
A100/注4 A100/注5 A104/注5 A104/注10 A105/注3 A105/注4
A200 A204-2 A204-4~A206 A207-3/注4 A208~A213 A214/注4 A219~A233-3 A234-3~A242-2 A243-2 A244/3 A246~A251 A253 A255 A400/1
B000~B001-3-3 B001-6~B015
D206 D295~D325 D401~D419-2
E/通則4/ E/通則5/ E/通則6 E/通則7 E/通則8 E003/3イ E003/注1 E003/注2
G020
J001/5 J003 J003-3 J003-4 J007-2 J010-2 J017 J017-2 J027 J034 J034-3 J038~J042 J043-6 J043-7 J045/3イ J045-2 J045-3 J047 J047-2 J049 J052-2 J054-2
J062 J062-2 J116-5 J118-4 J122/4 J122/5 J122/6 J123~J128 J129/2 J129-2/2
N003
""".split()


def order(section):
    letter, numbers = section[0], [int(x) for x in re.findall(r'\d+', section)]
    return (letter, *numbers, *([0] * (4 - len(numbers))))


def bundled(key, section):
    """含まれれば True、出来高なら False、DPC の病棟で算定しない初診料などと、診療の部でないものは None"""
    letter = key[0]
    if letter == 'A':
        if not re.match(r'A\d', section) or order(section) < order('A100'): return None
        if 'A300' <= section[:4] < 'A400': return None  # 特定入院料は、別表の点数を加える
    if letter == 'O' or not re.match(r'[A-Z]', section): return None
    if letter == 'N': inside = re.match(r'N00[0-5]', section) is not None
    else: inside = letter in BUNDLED
    if not inside: return False
    for rule in SEPARATE:
        target, _, item = rule.partition('/')
        if '~' in target:
            first, last = target.split('~')
            if order(first) <= order(section) <= order(last): return False
        elif target == section and (not item or re.match(re.escape(item) + r'(?![0-9])', key.split('/', 1)[1] if '/' in key else '')): return False
    return True


if __name__ == '__main__':
    import collections, csv, glob, sys
    local = {}
    for line in open(sys.argv[2], encoding='cp932', newline=''):
        r = next(csv.reader([line])); local[r[2]] = r[17]
    table = collections.Counter(); wrong = collections.defaultdict(list)
    for f in glob.glob(sys.argv[1] + '/*.csv'):
        for r in csv.DictReader(open(f, encoding='utf-8')):
            if r['code'] not in local or r['codeOrigin'] == '見本': continue
            mine = {True: '0', False: '1', None: '-'}[bundled(r['key'], r['sectionCode'])]
            table[r['key'][0], mine, local[r['code']]] += 1
            if mine in '01' and local[r['code']] in '01' and mine != local[r['code']]: wrong[r['key'][0]].append(r['key'])
    for k in sorted(table): print(k, table[k])
    for k in wrong: print(k, len(wrong[k]), wrong[k][:60])
