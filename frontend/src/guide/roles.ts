import type { RoleGuide } from "./types";

export const ROLE_GUIDES: RoleGuide[] = [
  {
    role: "医師",
    lead: "診療録を書き、オーダーを出し、ほかの職種が代わりに入れたものを承認します。医師の入力が、ほかの職種の仕事の始まりになります。",
    flow: [
      {
        when: "診療の前",
        article: "proxy",
        tip: "「オーダー」の「承認待ち」を空にします。残っていると、実施する人が動けません。",
      },
      {
        when: "外来",
        article: "consultation-write",
        tip: "「外来」で患者を選び、書いて、オーダーを出し、「終えて送信」まで行います。",
      },
      { when: "処方するとき", article: "order-prescription", tip: "院外なら、続けて処方箋を発行します。" },
      { when: "診断したとき", article: "disease-register", tip: "その場で入れておくと、月末に聞かれません。" },
      {
        when: "診察を終える前",
        article: "calculation-hint",
        tip: "「算定の確認」に出たものを、覚えているうちに直します。",
      },
      {
        when: "回診のあと",
        article: "inpatient-record",
        tip: "入院中の患者の記録とオーダーを、その日のうちに入れます。",
      },
      { when: "退院のとき", article: "summary", tip: "これまでの記録から、サマリーの下書きを作れます。" },
    ],
    ask: [
      { trouble: "薬が見つからない、量に迷う", to: "薬剤師" },
      { trouble: "保険、費用、書類のこと", to: "医療事務" },
      { trouble: "病床や転室のこと", to: "病棟の看護師" },
      { trouble: "ログインできない、権限がない", to: "システム管理者" },
    ],
    first: [
      { article: "screen", reason: "画面の並びを知る" },
      { article: "consultation-write", reason: "診察を始めてから終えるまで" },
      { article: "order-set-use", reason: "よく使う組をまとめて入れる" },
      { article: "order-change", reason: "変更、中止、取消の違い" },
      { article: "handover", reason: "自分のあとに、だれが動くか" },
    ],
  },
  {
    role: "看護師",
    lead: "患者の状態を記録し、注射を実施し、入退院を登録します。患者のそばで起きたことを、全員に見える形にします。",
    flow: [
      { when: "勤務の初め", article: "calendar", tip: "受け持ちの患者の「データ」を開き、昨日からの変化を見ます。" },
      { when: "検温のあと", article: "vitals", tip: "病棟の一括入力なら、一人ずつ開かずに入れられます。" },
      {
        when: "注射の時間",
        article: "injection-administer",
        tip: "リストバンドと注射ラベルを読み取ってから投与します。",
      },
      {
        when: "処置のあと",
        article: "order-accounting-request",
        tip: "行った処置と使った器材を、会計依頼で伝えます。",
      },
      { when: "日中", article: "nursing-need", tip: "今日評価する患者だけが一覧に出ます。" },
      { when: "入院、退院があるとき", article: "admission", tip: "患者が着いたら「入院を完了」まで押します。" },
      { when: "勤務の終わり", article: "inpatient-record", tip: "看護の記録を書きます。次の勤務の人が読みます。" },
    ],
    ask: [
      { trouble: "指示の内容が分からない、おかしい", to: "オーダーを出した医師" },
      { trouble: "注射ラベルが使えない", to: "薬剤師" },
      { trouble: "差額や同意書のこと", to: "医療事務" },
      { trouble: "一緒に確かめてほしい", to: "その日のリーダー" },
    ],
    first: [
      { article: "screen", reason: "画面の並びを知る" },
      { article: "ward-view", reason: "受け持つ患者を見つける" },
      { article: "vitals", reason: "最初に行う入力" },
      { article: "injection-administer", reason: "三つの確認のしかた" },
      { article: "caution-register", reason: "アレルギーと感染症の印の意味" },
    ],
  },
  {
    role: "薬剤師",
    lead: "処方と注射の内容を確かめて受諾し、ラベルを作ります。採用薬の一覧も守ります。",
    flow: [
      {
        when: "朝",
        article: "request-accept",
        tip: "「オーダー」を開くと、処方と注射の「受諾待ち」が出ます。上から見ます。",
      },
      { when: "調剤の前", article: "calendar", tip: "患者の「データ」で、検査の値やアレルギーを確かめます。" },
      { when: "注射を準備するとき", article: "injection-label", tip: "受諾したあとで、ラベルを印刷します。" },
      {
        when: "オーダーが変わったとき",
        article: "order-change",
        tip: "変わったところが並んで出ます。前のラベルは使えなくなります。",
      },
      {
        when: "薬の採用が変わったとき",
        article: "setting-hospital-master",
        tip: "使い始める日を入れておくと、その日から選べます。",
      },
    ],
    ask: [
      { trouble: "処方の意図が分からない", to: "オーダーを出した医師" },
      { trouble: "投与の時刻や状況", to: "病棟の看護師" },
      { trouble: "薬の費用、特別の料金", to: "医療事務" },
      { trouble: "一覧の設定が変えられない", to: "システム管理者" },
    ],
    first: [
      { article: "screen", reason: "画面の並びを知る" },
      { article: "request-accept", reason: "一日の仕事の中心" },
      { article: "injection-label", reason: "ラベルが無効になる条件" },
      { article: "otc-judgement", reason: "特別の料金がある薬" },
    ],
  },
  {
    role: "臨床検査技師",
    lead: "検査のオーダーを受け、結果を入れます。結果は、入れた瞬間に医師から見えるようになります。",
    flow: [
      {
        when: "朝",
        article: "request-accept",
        tip: "「オーダー」を開くと、今日の検査が出ます。「至急」は一番上にあります。",
      },
      { when: "患者が来たとき", article: "department-reception", tip: "本人を確かめてから「受け付ける」を押します。" },
      { when: "結果が出たとき", article: "lab-result", tip: "一部だけでも保存できます。" },
      { when: "項目が変わったとき", article: "setting-lab-tests", tip: "基準値も一緒に直します。" },
    ],
    ask: [
      { trouble: "依頼の内容がおかしい", to: "オーダーを出した医師" },
      { trouble: "検体が届かない", to: "病棟か外来の看護師" },
      { trouble: "すぐに知らせるべき値が出た", to: "医師に直接。院内の決まりに従う" },
    ],
    first: [
      { article: "screen", reason: "画面の並びを知る" },
      { article: "request-accept", reason: "依頼の受け取り方" },
      { article: "lab-result", reason: "結果の入れ方と直し方" },
    ],
  },
  {
    role: "診療放射線技師",
    lead: "撮影のオーダーを受け、患者を受け付け、実施を記録します。実施の記録が、会計の元になります。",
    flow: [
      {
        when: "朝",
        article: "request-accept",
        tip: "「オーダー」を開くと、今日の撮影が出ます。まだのものは受諾します。",
      },
      {
        when: "患者が来たとき",
        article: "department-reception",
        tip: "本人、部位、左右を確かめてから「受け付ける」を押します。",
      },
      {
        when: "撮影のあと",
        article: "department-reception",
        tip: "すぐに「実施を記録」を押します。忘れると、費用が入りません。",
      },
    ],
    ask: [
      { trouble: "部位や左右が合わない", to: "オーダーを出した医師。撮る前に確かめる" },
      { trouble: "造影剤のアレルギー", to: "医師" },
      { trouble: "患者を呼びたい", to: "病棟か外来の看護師" },
    ],
    first: [
      { article: "screen", reason: "画面の並びを知る" },
      { article: "request-accept", reason: "依頼の受け取り方" },
      { article: "department-reception", reason: "受付から実施まで" },
    ],
  },
  {
    role: "療法士",
    lead: "リハビリのオーダーを受け、行った時間と内容を記録します。単位数は、そのまま会計に使われます。",
    flow: [
      {
        when: "朝",
        article: "request-accept",
        tip: "「オーダー」を開くと、リハビリの「受諾待ち」が出ます。新しい指示を受諾します。",
      },
      { when: "始める前", article: "calendar", tip: "患者の「データ」で、今日の体温や血圧を見ます。" },
      { when: "終わったら", article: "rehabilitation-record", tip: "開始と終了の時刻を、その場で入れます。" },
      { when: "退院の前", article: "summary", tip: "リハビリのサマリーの下書きを作れます。" },
    ],
    ask: [
      { trouble: "指示の期間が終わった、区分に迷う", to: "オーダーを出した医師" },
      { trouble: "今日の体調", to: "病棟の看護師" },
      { trouble: "単位数の上限", to: "医療事務" },
    ],
    first: [
      { article: "screen", reason: "画面の並びを知る" },
      { article: "request-accept", reason: "指示の受け取り方" },
      { article: "rehabilitation-record", reason: "時間と単位の入れ方" },
    ],
  },
  {
    role: "管理栄養士",
    lead: "食事のオーダーを受け、アレルギーと治療食を確かめて、厨房につなぎます。",
    flow: [
      {
        when: "食事の締切の前",
        article: "request-accept",
        tip: "「オーダー」を開くと、食事の「受諾待ち」が出ます。入院、変更、中止が出ます。",
      },
      { when: "内容を見るとき", article: "order-meal", tip: "どの食事から始まるか、特別食かどうかを確かめます。" },
      {
        when: "アレルギーがあるとき",
        article: "caution-register",
        tip: "患者の「個人」で、食品のアレルギーを確かめます。",
      },
      { when: "転棟、退院のとき", article: "ward-view", tip: "「病棟」で、今日動く患者を見ます。" },
    ],
    ask: [
      { trouble: "治療食の指示に迷う", to: "オーダーを出した医師" },
      { trouble: "食べられない、残している", to: "病棟の看護師" },
      { trouble: "特別食加算のこと", to: "医療事務" },
    ],
    first: [
      { article: "screen", reason: "画面の並びを知る" },
      { article: "request-accept", reason: "食事の指示の受け取り方" },
      { article: "caution-register", reason: "食品のアレルギーの見つけ方" },
    ],
  },
  {
    role: "医療事務",
    lead: "患者を受け付け、会計をして、レセプトを請求します。仕事の入口と出口の両方を受け持ちます。",
    flow: [
      { when: "窓口", article: "reception-add", tip: "受け付けたら、その日の保険も確かめます。" },
      { when: "初めての患者", article: "patient-register", tip: "先に探してから登録します。" },
      { when: "診察のあと", article: "outpatient-billing", tip: "「会計待」になった順に開きます。" },
      { when: "足りないものがあるとき", article: "claim-inquiry", tip: "会計の画面から、医師に聞けます。" },
      { when: "お金を受け取るとき", article: "payment", tip: "領収書と明細書を渡して終わりです。" },
      { when: "毎朝", article: "inpatient-calendar", tip: "3 時に取り込まれた、昨日の費用を見ます。" },
      { when: "月末", article: "inpatient-invoice", tip: "入院の請求書をまとめて作ります。" },
      { when: "月の初めから 10 日まで", article: "claim-check", tip: "点検し、請求ファイルを作って提出します。" },
      { when: "返戻が届いたとき", article: "claim-return", tip: "理由を見て直し、もう一度請求します。" },
    ],
    ask: [
      { trouble: "病名や診療の内容", to: "診療した医師" },
      { trouble: "処置や器材の抜け", to: "病棟か外来の看護師" },
      { trouble: "撮影や検査の費用が入らない", to: "技師。実施の記録を頼む" },
      { trouble: "制度やルールの登録", to: "マスターの担当者" },
    ],
    first: [
      { article: "screen", reason: "画面の並びを知る" },
      { article: "reception-add", reason: "受付のしかた" },
      { article: "insurance-check", reason: "保険の確かめ方" },
      { article: "outpatient-billing", reason: "会計のしかた" },
      { article: "handover", reason: "ほかの職種とのつながり" },
    ],
  },
  {
    role: "システム管理者",
    lead: "職員、病棟、マスターを整えて、ほかの職種が迷わず使える状態を保ちます。",
    flow: [
      { when: "職員が入ったとき", article: "setting-users", tip: "入職の日までに招待しておきます。" },
      { when: "病棟や病室が変わるとき", article: "setting-facility", tip: "使い始める日を決めて登録します。" },
      { when: "国の改定のとき", article: "setting-national-masters", tip: "計算例と一致してから、版を確定します。" },
      { when: "制度の額が変わるとき", article: "setting-copayment", tip: "新しい期間として足します。" },
      { when: "使い方を試すとき", article: "setting-simulator", tip: "外のシステムの失敗も再現できます。" },
    ],
    ask: [
      { trouble: "点数やルールの解釈", to: "医療事務" },
      { trouble: "採用薬、用法", to: "薬剤師" },
      { trouble: "検査の基準値", to: "臨床検査技師" },
    ],
    first: [
      { article: "screen", reason: "画面の並びを知る" },
      { article: "setting-users", reason: "最初によく頼まれる仕事" },
      { article: "setting-facility", reason: "病棟と病室の決め方" },
      { article: "login", reason: "ログインの困りごとに答えるため" },
    ],
  },
];
