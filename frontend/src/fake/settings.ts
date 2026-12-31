import type { MasterRow, PrescriptionSchedule, ScoreTableRevision } from "./types";

const revisions: ScoreTableRevision[] = [
  {
    id: "2",
    name: "令和 9 年 6 月の改定（見本）",
    effectiveOn: "2027-06-01",
    status: "準備中",
    imports: [
      {
        id: "1",
        kind: "点数",
        fileName: "sample-procedures.csv",
        importedAt: "2027-03-08T15:20",
        added: 12,
        changed: 48,
        removed: 5,
        differences: [
          { name: "見本 再診料", before: "80点", after: "82点" },
          { name: "見本 単純撮影", before: "150点", after: "148点" },
          { name: "旧・動脈血の検査", before: "40点", after: "廃止" },
        ],
        issues: [],
      },
      {
        id: "2",
        kind: "医薬品",
        fileName: "sample-medicines.csv",
        importedAt: "2027-03-08T15:24",
        added: 30,
        changed: 120,
        removed: 18,
        differences: [{ name: "アムロジピン錠5mg", before: "10円", after: "9円" }],
        issues: [{ code: "見本-0001", reason: "同じコード、同じ変更日のものが 2 件あります。" }],
      },
    ],
    examples: [
      { id: "1", name: "例 1　内服薬 1 日 2 錠、30 日、3 割", expected: 430, actual: 430, rule: "BR-160" },
      { id: "2", name: "例 2　軟膏 25 g を 2 本、3 割", expected: 290, actual: 290, rule: "BR-160" },
      { id: "3", name: "例 3　長期収載品 1 日 2 錠、30 日、3 割", expected: 3000, actual: 2990, rule: "BR-163" },
    ],
    coefficients: {
      base: "1.0400",
      functionI: "0.2500",
      functionII: "0.0900",
      emergency: "0.0200",
      transitional: "0.0000",
    },
  },
  {
    id: "1",
    name: "令和 8 年 6 月の改定（見本）",
    effectiveOn: "2026-06-01",
    status: "確定",
    finalizedAt: "2026-05-25T18:10",
    imports: [
      {
        id: "1",
        kind: "点数",
        fileName: "sample-procedures-2026.csv",
        importedAt: "2026-05-20T10:00",
        added: 20,
        changed: 65,
        removed: 9,
        differences: [{ name: "見本 初診料", before: "290点", after: "300点" }],
        issues: [],
      },
    ],
    examples: [{ id: "1", name: "例 1　内服薬 1 日 2 錠、30 日、3 割", expected: 430, actual: 430, rule: "BR-160" }],
    coefficients: {
      base: "1.0350",
      functionI: "0.2400",
      functionII: "0.0850",
      emergency: "0.0180",
      transitional: "0.0000",
    },
  },
];

const prescriptionSchedules: PrescriptionSchedule[] = [
  {
    id: "1",
    name: "3階病棟の定期処方",
    wardIds: ["1"],
    cycle: 7,
    weekday: "木",
    deadlineDays: 2,
    deadlineTime: "15:00",
    startDate: "2026-06-01",
    dates: [
      { on: "2027-03-11", deadline: "2027-03-09T15:00", isManual: false },
      { on: "2027-03-18", deadline: "2027-03-16T15:00", isManual: false },
      { on: "2027-03-25", deadline: "2027-03-23T15:00", isManual: false },
      { on: "2027-04-01", deadline: "2027-03-30T15:00", isManual: false },
    ],
  },
];

const rows = (values: Record<string, string>[]): MasterRow[] =>
  values.map((value, index) => ({ id: String(index + 1), values: value }));

/** ほかの画面で使っていないマスターの、初めの内容。金額と条件は、書いてあるもののほかは見本 */
export const MASTER_SEEDS: Record<string, MasterRow[]> = {
  算定ルール: rows([
    {
      type: "算定回数",
      target: "特定疾患療養管理料",
      unit: "月",
      max: "2",
      range: "外来のみ",
      basisDate: "診療日",
      source: "BR-157",
      startDate: "2026-06-01",
    },
    {
      type: "加算",
      target: "早期リハビリテーション加算",
      counterpart: "疾患別リハビリテーション料",
      condition: "入院日から 14 日以内",
      basisDate: "入院日",
      source: "BR-104",
      startDate: "2026-06-01",
    },
    {
      type: "割合",
      target: "他医療機関を受診した日の入院料",
      rate: "90",
      condition: "出来高の病棟",
      basisDate: "診療日",
      source: "BR-055",
      startDate: "2026-06-01",
    },
    {
      type: "包括",
      target: "見本 検体検査",
      counterpart: "DPC の包括評価",
      basisDate: "入院日",
      source: "見本",
      startDate: "2026-06-01",
    },
  ]),
  // 照射と輸血の対応の一部。根拠は docs/score-references.md の第 4 節と第 5 節
  オーダーとの対応: rows(
    [
      [
        "照射",
        "写真診断（単純撮影）イ",
        "撮影の方法=単純撮影\n部位の区分=頭部・胸部・腹部・脊椎",
        "写真診断",
        "枚数",
        "E001 1 イ",
      ],
      ["照射", "写真診断（単純撮影）ロ", "撮影の方法=単純撮影\n部位の区分=その他", "写真診断", "枚数", "E001 1 ロ"],
      ["照射", "単純撮影（デジタル撮影）", "撮影の方法=単純撮影\nデジタル=はい", "撮影", "枚数", "E002 1 ロ"],
      [
        "照射",
        "電子画像管理加算（単純撮影）",
        "撮影の方法=単純撮影\nデジタル=はい",
        "電子画像管理加算",
        "1回",
        "通則 4 イ",
      ],
      [
        "照射",
        "CT撮影（16列以上64列未満）",
        "撮影の方法=CT\n装置の性能=16 列以上 64 列未満\n施設基準=Ｃ・Ｍ",
        "撮影",
        "1回",
        "E200 1 ハ",
      ],
      ["照射", "造影剤使用加算（CT）", "撮影の方法=CT\n造影=あり", "造影剤使用加算", "1回", "E200 注 3"],
      ["照射", "コンピューター断層診断", "撮影の方法=CT|MRI", "コンピューター断層診断", "1回", "E203"],
      ["輸血", "保存血液輸血（1回目）", "製剤の種類=赤血球・全血|血小板", "輸血料", "輸血量の最初の200mL", "K920 2 イ"],
      ["輸血", "保存血液輸血（2回目以降）", "製剤の種類=赤血球・全血|血小板", "輸血料", "輸血量の残り", "K920 2 ロ"],
    ].map(([kind, procedure, condition, role, basis, source]) => ({
      kind,
      procedure,
      condition,
      role,
      basis,
      source,
      startDate: "2026-06-01",
    })),
  ),
  限度額: rows([
    {
      age: "70歳未満",
      category: "区分ウ",
      fixed: "85800",
      threshold: "286000",
      frequent: "44400",
      startDate: "2026-08-01",
      endDate: "2027-07-31",
    },
  ]),
  食事: rows([
    { type: "食事（Ⅰ）", category: "すべて", amount: "730", startDate: "2026-06-01" },
    { type: "食事（Ⅱ）", category: "すべて", amount: "596", startDate: "2026-06-01" },
  ]),
  長期収載品: rows([
    { name: "見本先発薬 10mg", genericMax: "49.3", half: "25.35", price: "74.65", startDate: "2026-06-01" },
  ]),
  公費制度: rows([
    {
      number: "12",
      name: "生活保護",
      operator: "国",
      scope: "外来と入院",
      meal: "有",
      onClaim: "はい",
      startDate: "2026-06-01",
    },
    {
      number: "54",
      name: "指定難病",
      operator: "国",
      scope: "外来と入院",
      meal: "半額",
      onClaim: "はい",
      startDate: "2026-06-01",
    },
    {
      number: "80",
      name: "見本市の医療費助成",
      operator: "見本市",
      scope: "外来",
      meal: "無",
      onClaim: "はい",
      startDate: "2026-06-01",
    },
  ]),
  公費の負担ルール: rows([
    {
      program: "80 見本市の医療費助成",
      scope: "外来",
      method: "日上限",
      dayMax: "500",
      timeBand: "常に",
      rounding: "10円未満四捨五入",
      startDate: "2026-06-01",
    },
    {
      program: "54 指定難病",
      scope: "入外通算",
      method: "定率と上限",
      rate: "2",
      monthMax: "10000",
      timeBand: "常に",
      rounding: "10円未満四捨五入",
      startDate: "2026-06-01",
    },
  ]),
};

export const settingsData = {
  revisions,
  prescriptionSchedules,
  /** 設定で変えたマスター。変えていないものは入っていない */
  masters: {} as Record<string, MasterRow[] | undefined>,
};
