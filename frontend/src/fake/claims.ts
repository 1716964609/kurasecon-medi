import type { Claim, ClaimNote, ReturnFile, ReviewAdjustment, UkeFile } from "./types";

const claim = (
  id: string,
  patientId: string,
  scope: Claim["scope"],
  payer: Claim["payer"],
  insurance: string,
  actualDays: number,
  totalPoints: number,
  values: Partial<Claim> = {},
): Claim => ({
  id,
  patientId,
  scope,
  month: "2027-02",
  billingMonth: "2027-03",
  payer,
  insurance,
  status: "通常",
  actualDays,
  totalPoints,
  ...values,
});

// 点数はすべて見本
const claims: Claim[] = [
  claim("1", "1", "外来", "社会保険", "協会 3割", 1, 140),
  claim("2", "6", "外来", "社会保険", "協会 3割", 2, 310),
  claim("3", "14", "外来", "社会保険", "協会 3割", 1, 230),
  claim("4", "4", "外来", "国民健康保険", "国保 3割", 1, 140),
  claim("5", "5", "外来", "国民健康保険", "後期高齢者 1割", 1, 140),
  claim("6", "7", "外来", "国民健康保険", "国保 3割", 1, 180, { month: "2027-01", status: "請求保留" }),
  claim("7", "11", "入院", "国民健康保険", "国保 2割", 7, 20300),
  claim("8", "16", "入院", "国民健康保険", "後期高齢者 1割", 28, 33600),
  claim("9", "17", "入院", "国民健康保険", "後期高齢者 1割", 28, 33600),
  claim("10", "10", "外来", "労災", "労災 業務災害", 3, 460, { office: "見本労働基準監督署" }),
  claim("11", "9", "入院", "国民健康保険", "後期高齢者 1割", 27, 40500, { month: "2027-01", billingMonth: "2027-02" }),
  claim("12", "5", "外来", "国民健康保険", "後期高齢者 1割", 1, 160, { month: "2027-01", billingMonth: "2027-02" }),
];

const claimNotes: ClaimNote[] = [
  {
    id: "1",
    patientId: "16",
    kind: "摘要欄",
    scope: "入院",
    content: "入院が長くなっている理由：自宅の受け入れの準備中",
    startMonth: "2027-02",
  },
];

const ukeFiles: UkeFile[] = [
  {
    id: "1",
    billingMonth: "2027-02",
    payer: "国民健康保険",
    purpose: "請求用",
    range: "入外両方",
    fileName: "sample-2027-02-kokuho.UKE",
    createdAt: "2027-02-08T17:20",
    claimIds: ["11", "12"],
    result: "受理",
  },
];

const returnFiles: ReturnFile[] = [
  {
    id: "1",
    type: "原審査（HEN）",
    month: "2027-01",
    payer: "国民健康保険",
    fileName: "sample-2027-01.HEN",
    uploadedAt: "2027-03-05T14:10",
    reasons: [
      { id: "1", patientId: "5", scope: "外来", reason: "記号と番号が、資格の内容と一致しません。", isFixed: false },
      { id: "2", patientId: "9", scope: "入院", reason: "入院起算日の記載がありません。", isFixed: true },
    ],
  },
];

const reviewAdjustments: ReviewAdjustment[] = [
  {
    id: "1",
    noticeType: "増減点連絡書",
    month: "2027-01",
    payer: "国民健康保険",
    patientId: "5",
    item: "脂質",
    points: -20,
    reasonCode: "A",
    reason: "適応と認められないもの",
    doctor: "見本 次郎",
    response: "未処理",
  },
  {
    id: "2",
    noticeType: "増減点連絡書",
    month: "2027-01",
    payer: "国民健康保険",
    patientId: "9",
    item: "見本抗菌薬 1g",
    points: -160,
    reasonCode: "B",
    reason: "過剰と認められるもの",
    doctor: "見本 次郎",
    response: "再審査",
    application: {
      status: "申出中",
      argument: "培養の結果が出るまでの 2 日間は、広い範囲に効く薬が必要だった。",
      appliedOn: "2027-03-02",
    },
  },
  {
    id: "3",
    noticeType: "資格確認結果連絡書",
    month: "2027-01",
    payer: "社会保険",
    patientId: "6",
    item: "レセプト全体",
    points: 0,
    reasonCode: "資格",
    reason: "資格が新しい保険に変わっていたため、請求先を振り替えました。",
    doctor: "架空 あゆみ",
    newInsurer: "国保 3割",
    response: "未処理",
  },
  {
    id: "4",
    noticeType: "増減点連絡書",
    month: "2027-01",
    payer: "社会保険",
    item: "単純撮影",
    points: -150,
    reasonCode: "D",
    reason: "重複と認められるもの",
    doctor: "架空 あゆみ",
    response: "未処理",
  },
];

export const claimData = { claims, claimNotes, ukeFiles, returnFiles, reviewAdjustments };
