"""全項目を「あ（行えば算定）・い（条件がそろうと付く）・う（人が決める）」に分け、状態と、全国の算定回数のうち自動で算定できる割合を数える。

使い方：python3 -I coverage.py <点数表のフォルダ（items、rules*.csv）> <counts.csv.gz> <書き出す CSV> <書き出す表（md）> [手元の診療行為マスター]

分け方は、告示の部と節、注と通則で決める。手元のマスターは、告示等識別区分の数を突き合わせるだけに使い、値は書き出さない"""
import collections, csv, fnmatch, glob, gzip, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ACT, CONDITION, HUMAN = 'あ', 'い', 'う'
AUTO, NOTICE, MANUAL, TODO = '自動で付ける', '知らせるだけ', '人が決める', '未着手'
WHEN_ADDED = '行ったことが記録に残らないので、職員が足したときに、確かめることを示す'
STATES = {'自動': AUTO, '知らせる': NOTICE, '人': MANUAL, '未着手': TODO}
# 告示の区分の名前が、行った行為ではなく、管理や判断を評価するもの
MANAGED = re.compile(r'(?:管理料|判断料|評価料|診断料|診療料|調製料|技術基本料|加算|計画料)(?:１|２)?$')
GUIDED = re.compile(r'(?:指導料|共同指導料|指導管理料|カンファレンス料|指示料|提供料|連携料|交付料|補助料)(?:１|２)?$')


def kind_of(row):
    """種類。注と通則の項目は「い」。基本の項目は、部と、告示の区分の名前で決める"""
    section, key = row['sectionCode'], row['key']
    if row['itemKind'] in ('加算', '通則加算') or key != section and '注' in key: return CONDITION
    part, name = section[0], re.split('（', row['name'])[0]
    if part in 'AFO': return CONDITION
    if part in 'BC':
        if GUIDED.search(name): return HUMAN
        if section in ('C000', 'C001', 'C001-2', 'C005', 'C005-1-2', 'C012'): return ACT
        return CONDITION
    if MANAGED.search(name) or GUIDED.search(name): return CONDITION
    return ACT


def patterns(text, keys):
    """ルールの items の書き方（空白で区切り、末尾の * は前が同じもの）"""
    for one in text.split():
        if one.endswith('*'): yield from (k for k in keys if k.startswith(one[:-1]))
        else: yield one


def ruled(folder, keys):
    """自動で付けるルールのある項目、確かめることを知らせるだけの項目、職員が足したときに確かめることを示す項目"""
    auto, notice, added = set(), set(), set()
    for file in ('rules.csv', 'rules-wards.csv', 'rules-support.csv', 'rules-additions.csv'):
        for rule in csv.DictReader(open(os.path.join(folder, file), encoding='utf8')):
            if rule['type'] == '条件' and '確認=' in rule['requirement']: added.update(patterns(rule['items'], keys))
            if rule['type'] not in ('加算', '時間の加算'): continue
            (notice if '確認=' in rule['requirement'] else auto).update(patterns(rule['items'], keys))
    return auto, notice - auto, added - notice - auto


def hand(keys):
    out = {}
    for line in open(os.path.join(HERE, 'coverage.tsv'), encoding='utf8'):
        if line.startswith('#') or not line.strip(): continue
        pattern, kind, state, reason = line.rstrip('\n').split('\t')
        found = list(patterns(pattern, keys)); assert found and all(k in keys for k in found), pattern
        for key in found: out[key] = (kind, STATES.get(state, ''), reason)
    return out


def main(folder, counts_path, out, summary, master=None):
    rows = [r for f in sorted(glob.glob(os.path.join(folder, 'items', '*.csv'))) for r in csv.DictReader(open(f, encoding='utf8'))]
    counts = {r['code']: (int(r['outpatient'] or 0), int(r['inpatient'] or 0), int(r['both'] or 0)) for r in csv.DictReader(gzip.open(counts_path, 'rt', encoding='utf8'))}
    keys = dict.fromkeys(r['key'] for r in rows); auto, notice, added = ruled(folder, keys); by_hand = hand(keys)
    lines = []
    for r in rows:
        key, kind = r['key'], kind_of(r); reason = ''
        if kind == ACT: state, reason = AUTO, 'オーダーか会計依頼に書いた項目を算定する'
        elif key in auto: state = AUTO
        elif key in notice: state, reason = NOTICE, '記録から判断できない条件がある'
        elif key in added and kind != HUMAN: state, reason = NOTICE, WHEN_ADDED
        elif kind == HUMAN: state, reason = MANUAL, '説明や指導の内容で決まる'
        else: state = TODO
        if key in by_hand:
            k, s, why = by_hand[key]; kind, state, reason = k or kind, s or state, why or reason
        lines.append([key, r['code'], r['name'], kind, state, reason, counts.get(r['code'], (0, 0, 0))])
    lines.sort(key=lambda x: (-sum(x[6]), x[0]))
    with open(out, 'w', encoding='utf8') as f:
        f.write('rank,key,name,kind,state,reason\n')
        for i, x in enumerate(lines, 1): f.write(','.join([str(i) if sum(x[6]) else '', x[0], x[2], x[3], x[4], x[5].replace(',', '、')]) + '\n')
    total = [sum(v[i] for v in counts.values()) for i in range(3)]
    def share(test, i): return 100 * sum(x[6][i] for x in lines if test(x)) / total[i]
    table = ['| 種類 | 全体 | ' + ' | '.join((AUTO, NOTICE, MANUAL, TODO)) + ' |', '|---|---|---|---|---|---|']
    names = {ACT: 'あ：行えば算定する', CONDITION: 'い：条件がそろうと付く', HUMAN: 'う：人が決める'}
    for kind in (ACT, CONDITION, HUMAN):
        own = [x for x in lines if x[3] == kind]; c = collections.Counter(x[4] for x in own)
        table.append(f'| {names[kind]} | {len(own):,} | ' + ' | '.join(f'{c[s]:,}' for s in (AUTO, NOTICE, MANUAL, TODO)) + ' |')
    table += ['', '| 全国の算定回数のうち | 外来 | 入院 |', '|---|---|---|']
    for s in (AUTO, NOTICE, MANUAL, TODO): table.append(f'| {s} | {share(lambda x: x[4] == s, 0):.1f} % | {share(lambda x: x[4] == s, 1):.1f} % |')
    old = [100 - sum(share(lambda x: x[4] == s, i) for s in (AUTO, NOTICE, MANUAL, TODO)) for i in (0, 1)]
    table.append(f'| 令和 8 年度の表にないコード | {old[0]:.1f} % | {old[1]:.1f} % |')
    table += ['', f'知らせるだけの項目のうち {sum(x[5] == WHEN_ADDED for x in lines):,} 件は、行ったことが記録に残らないので、職員が足したときに、確かめることを示す。']
    todo = [(i, x) for i, x in enumerate(lines, 1) if x[4] == TODO]
    table += ['', f'次に作る項目の順位：{todo[0][0]} 位（{todo[0][1][0]}）' if todo else '未着手の項目はない']
    text = open(summary, encoding='utf8').read(); start, end = '<!-- 集計：始め -->', '<!-- 集計：終わり -->'
    head, rest = text.split(start); tail = rest.split(end)[1]
    open(summary, 'w', encoding='utf8').write(head + start + '\n' + '\n'.join(table) + '\n' + end + tail)
    print('\n'.join(table))
    if master:
        # 告示等識別区分（2）（項番 68）：1 は基本、3 は合成、7 と 9 は加算
        official = {r[2]: r[67] for r in csv.reader(open(master, encoding='cp932'))}
        print('手元のマスターの告示等識別区分と、注かどうか（件数だけ）', dict(collections.Counter((official[r['code']], 'い：注と通則' if r['itemKind'] in ('加算', '通則加算') else '基本') for r in rows if r['code'] in official)))
    return lines


if __name__ == '__main__': main(*sys.argv[1:])
