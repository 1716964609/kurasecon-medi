"""告示の第２章第 15 部「その他」（賃上げと物価の評価。Ｏ０００～Ｏ００３、Ｏ１００）のルールを作る。区分が多いので、番号と、名前に書いてある入院料から組み立てる。
python3 -I support.py <項目の CSV のフォルダ> <ルールの CSV>

条件は、告示の注と、通知（別添１の２ 第 15 部）の、一緒に算定する項目の範囲による。略称は、届出の通知の一覧による"""
import csv, os, re, sys, unicodedata

COLUMNS = ('items', 'type', 'requirement', 'related', 'unit', 'maxCount', 'countScope', 'ageFrom', 'ageTo', 'record', 'source', 'ratePercent')
FIRST = 'A000 B001-2/1イ B001-2/2イ B001-2-11/1イ（1） B001-2-11/1ロ（1） B001-2-11/2イ（1） B001-2-11/2ロ（1）'
AGAIN = ('A001 A002 A400/1イ（1） A400/1イ（2） A400/1ロ（1） A400/1ロ（2） B001-2/1ロ B001-2/2ロ B001-2-7/1 B001-2-7/2 B001-2-8 B001-2-9/1イ B001-2-9/1ロ B001-2-9/2イ B001-2-9/2ロ '
         'B001-2-11/1イ（2） B001-2-11/1ロ（2） B001-2-11/2イ（2） B001-2-11/2ロ（2） B001-2-12/1イ（1） B001-2-12/1イ（2） B001-2-12/1イ（3） B001-2-12/1イ（4） B001-2-12/1ロ '
         'B001-2-12/2イ（1） B001-2-12/2イ（2） B001-2-12/2イ（3） B001-2-12/2イ（4） B001-2-12/2ロ')
VISIT, VISIT_TOGETHER = 'C001/1イ C001/2イ', 'C001/1ロ C001/2ロ C001-2'
CANCER = '確認=訪問診療を行った日か'
# 令和９年６月から変わる点数（告示の注）
LATER, BEFORE = '診療年月>=202706', '診療年月<=202705'
WARD_FEES = '入外=入院; 実施区分=A100～A109|A300～A319|A400'
COWORK = '実施={A215/1}|{A215/2}'

def squeeze(text): return re.sub(r'\s+', '', unicodedata.normalize('NFKC', text)).replace('―', '-').replace('－', '-')
def tokens(text): return frozenset(t for t in (p.lstrip('の') for p in re.split(r'[()]|(?<=料)の|(?<=料[0-9])の', text)) if t)

def ward_pairs(wards, prices):
    """入院物価対応料の区分と、その入院料。名前の言葉がすべて入っている入院料を選ぶ"""
    names = {r['key']: tokens(squeeze(r['name']).replace('(1日につき)', '')) for r in wards if not re.search('加算|減算', r['name'])}
    keys = {r['key'] for r in wards}
    for price in prices:
        inner = re.search(r'\(1日につき\)\)\((.*)を算定する場合', squeeze(price['name'])).group(1)
        need = []
        if inner.endswith('及び看護・多職種協働加算'): inner = inner.removesuffix('及び看護・多職種協働加算'); need = [COWORK]
        elif '場合を除く' in price['name']: need = [COWORK.replace('=', '!=', 1)]
        found = []
        for name in [inner] if '短期滞在' in inner else inner.split('又は'):
            note = re.fullmatch(r'(障害者施設等入院基本料|特殊疾患入院医療管理料|特殊疾患病棟入院料)[12]?\(注(\d+)(.*)\)', name)
            special = re.fullmatch(r'(地域包括ケア.*?料)(\d)\((40日以内|41日以上)の期間\)\(特定地域\)', name)
            general = re.fullmatch(r'特定一般病棟入院料\(地域包括ケア入院医療管理料(\d)に該当\)\((40日以内|41日以上)(?:60日以内)?の期間\)', name)
            clinic = re.fullmatch(r'有床診療所療養病床入院基本料([A-E])', name)
            if name == '特定入院基本料(障害者施設等)': own = ['A106/注5', 'A106/注5/減算']
            elif name == 'ハイケアユニット入院医療管理料(注5)': own = ['A301-2/注5']
            elif note:
                section = {'障害者施設等入院基本料': 'A106', '特殊疾患入院医療管理料': 'A306', '特殊疾患病棟入院料': 'A309'}[note.group(1)]
                own = [section + '/注' + note.group(2) + re.sub(r'\((\d)\)', r'（\1）', note.group(3).replace('の', ''))]
            elif special:
                base = f'A308-3/注2/{special.group(1)}{special.group(2)}' + ('イ' if special.group(3) == '40日以内' else 'ロ')
                own = [base, base + '/生活療養']
            elif general: own = [f'A317/注7/{general.group(1)}/{general.group(2)}']
            elif clinic: n = str('ABCDE'.index(clinic.group(1)) + 1); own = ['A109/' + n, 'A109/' + n + '/生活療養を受ける場合']
            else: own = [k for k, have in names.items() if tokens(name) <= have]
            assert own and all(k in keys for k in own), (price['key'], name, own)
            found += own
        yield price['key'], need, found

def main(items, output):
    read = lambda part: list(csv.DictReader(open(os.path.join(items, part + '.csv'), encoding='utf8')))
    wards = [r for r in read('A') if re.match('A(10|3|400)', r['sectionCode'])]
    own = [r['key'] for r in read('O')]
    rows = []
    def add(key, kind, terms, basis, related='', rate=''): rows.append((key, kind, '; '.join(t for t in terms if t), related, '', '', '', '', '', '', basis, rate))
    for n in range(1, 166): add(f'O000/{n}', '加算', [f'施設基準=看処遇{n}', WARD_FEES, '実施!={A400/1イ（1）}|{A400/1イ（2）}|{A400/1ロ（1）}|{A400/1ロ（2）}'], '告示 Ｏ０００ 注')
    visits = (('1', FIRST, ''), ('2', AGAIN, ''), ('3イ', VISIT, ''), ('3イ', 'C003', CANCER), ('3ロ', VISIT_TOGETHER, ''))
    for n, related, check in visits:
        basis = '通知 Ｏ００１ (２)～(５)'
        add(f'O001/{n}', '加算', ['施設基準=外在ベⅠ', '施設基準!=外在ベⅠ注', check], '告示 Ｏ００１ 注１～注４、' + basis, related)
        add(f'O001/注5/{n}', '加算', ['施設基準=外在ベⅠ注', BEFORE, check], '告示 Ｏ００１ 注５、' + basis, related)
        add(f'O001/注7/{n}', '加算', ['施設基準=外在ベⅠ注', LATER, check], '告示 Ｏ００１ 注７、' + basis, related)
    add('O001/1 O001/2 O001/3イ O001/3ロ', '割合', [LATER], '告示 Ｏ００１ 注６', rate='200')
    first = ' '.join(f'O001/{a}{n}' for a in ('', '注5/', '注7/') for n in ('1', '3イ', '3ロ')); again = 'O001/2 O001/注5/2 O001/注7/2'
    for n in range(1, 25):
        for side, related in (('イ', first), ('ロ', again)):
            basis = '、通知 Ｏ００２ (２)(３)'
            add(f'O002/{n}{side}', '加算', [f'施設基準=外在ベⅡ{n}', f'施設基準!=外在ベⅡ{n}注', LATER if n > 12 else ''], '告示 Ｏ００２ 注１～注４' + basis, related)
            if n <= 12: add(f'O002/注5-{n}{side}', '加算', [f'施設基準=外在ベⅡ{n}注', BEFORE], '告示 Ｏ００２ 注５' + basis, related)
            add(f'O002/注6-{n}{side}', '加算', [f'施設基準=外在ベⅡ{n}注', LATER], '告示 Ｏ００２ 注６' + basis, related)
    for n in range(1, 501): add(f'O003/{n}', '加算', [f'施設基準=入ベ{n}', WARD_FEES, '実施!={A400/1イ（1）}|{A400/1イ（2）}|{A400/1ロ（1）}|{A400/1ロ（2）}', LATER if n > 250 else ''], '告示 Ｏ００３ 注１' + ('、注２' if n > 250 else ''))
    add('O100/1イ', '加算', [], '告示 Ｏ１００ 注１、通知 Ｏ１００ (２)', FIRST)
    add('O100/1ロ', '加算', [], '告示 Ｏ１００ 注２、通知 Ｏ１００ (３)', AGAIN)
    add('O100/1ハ', '加算', [], '告示 Ｏ１００ 注３、通知 Ｏ１００ (４)', VISIT + ' ' + VISIT_TOGETHER)
    add('O100/1ハ', '加算', [CANCER], '告示 Ｏ１００ 注３、通知 Ｏ１００ (４)', 'C003')
    for key, need, found in ward_pairs(wards, [{'key': r['key'], 'name': r['name']} for r in read('O') if r['key'].startswith('O100/2')]):
        add(key, '加算', need, '告示 Ｏ１００ ２、注４、通知 Ｏ１００ (５)', ' '.join(found))
    add('O100/1イ O100/1ロ O100/1ハ O100/2*', '割合', [LATER], '告示 Ｏ１００ 注５', rate='200')
    missing = {k for r in rows for k in r[0].split() if not k.endswith('*')} - set(own)
    assert not missing, sorted(missing)[:20]
    left = [k for k in own if not any(k == p or p.endswith('*') and k.startswith(p[:-1]) for r in rows if r[1] == '加算' for p in r[0].split())]
    with open(output, 'w', encoding='utf8', newline='') as f:
        w = csv.writer(f, lineterminator='\n'); w.writerow(COLUMNS); w.writerows(rows)
    print(len(rows), '件のルール。ルールのない項目', left)

if __name__ == '__main__': main(*sys.argv[1:])
