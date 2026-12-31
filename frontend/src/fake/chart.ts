import type {
  Allergy,
  AllergyConfirmation,
  ElectronicPrescription,
  Infection,
  InpatientRecord,
  MeasurementItem,
  MeasurementRecord,
  NursingPlan,
  PatientFile,
  ProfileEntry,
  RehabilitationRecord,
} from "./types";

const record = (
  id: string,
  patientId: string,
  type: string,
  author: string,
  at: string,
  content: string,
): InpatientRecord => ({ id, patientId, type, author, at, content, status: "承認済", revisions: [] });

const records: InpatientRecord[] = [
  record(
    "1",
    "13",
    "入院",
    "見本 次郎",
    "2027-03-04T15:20",
    "S：息苦しさと 38.6℃ の発熱。\nO：右下肺野に浸潤影。SpO2 91%。\nA：市中肺炎。\nP：抗菌薬の点滴を始める。",
  ),
  record("2", "13", "看護", "例示 ゆき", "2027-03-08T20:10", "解熱。食事は 8 割。夜間の呼吸苦の訴えなし。"),
  record(
    "3",
    "13",
    "入院",
    "見本 次郎",
    "2027-03-08T09:15",
    "S：楽になった。\nO：体温 36.9℃、SpO2 96%。\nA：改善している。\nP：点滴は 10 日まで続ける。",
  ),
  record("4", "12", "手術", "架空 あゆみ", "2027-03-08T13:00", "右大腿骨頸部骨折に対して手術を行った。出血は少量。"),
  record(
    "5",
    "12",
    "リハビリ",
    "試験 まこと",
    "2027-03-09T09:40",
    "ベッドの端に座る練習を始めた。痛みは強いが意欲がある。",
  ),
  record(
    "6",
    "11",
    "入院",
    "見本 次郎",
    "2027-03-08T10:00",
    "S：足のむくみが減った。\nO：体重 58.2kg。\nA：心不全は落ち着いている。\nP：利尿薬を続ける。",
  ),
];

const nursingProblems = [
  {
    name: "呼吸／ガス交換／ガス交換の障害",
    template: "呼吸回数と SpO2 を各勤務帯で観察する。楽な姿勢を取れるように支える。",
  },
  { name: "活動／移動／転倒のおそれ", template: "ベッドの高さを低くし、移動のときは必ず付き添う。" },
  { name: "皮膚／清潔／褥瘡のおそれ", template: "2 時間ごとに体の向きを変え、皮膚の状態を観察する。" },
  { name: "栄養／摂取／食事量の不足", template: "食事量を毎食記録し、3 日続けて半分以下のときは栄養科に相談する。" },
];

const nursingPlans: NursingPlan[] = [
  {
    id: "1",
    patientId: "13",
    problem: nursingProblems[0].name,
    content: nursingProblems[0].template,
    startedAt: "2027-03-04T17:00",
  },
];

const rehabilitationRecords: RehabilitationRecord[] = [
  {
    id: "1",
    orderId: "24",
    patientId: "12",
    therapist: "試験 まこと",
    startedAt: "2027-03-09T09:00",
    endedAt: "2027-03-09T09:40",
    units: 2,
    content: "座位の練習、関節を動かす運動",
    isDeleted: false,
  },
];

// 正常範囲は BR-066 の成人の初期値
const vital = (
  id: string,
  name: string,
  unit: string,
  digits: number,
  normalRange?: [number, number],
): MeasurementItem => ({
  id,
  category: "バイタルサイン",
  name,
  inputType: "数字",
  unit,
  digits,
  normalRange,
});

const choice = (id: string, category: string, name: string, options: [string, number][]): MeasurementItem => ({
  id,
  category,
  name,
  inputType: "単一選択",
  options: options.map(([label, score]) => ({ label, score })),
});

const measurementItems: MeasurementItem[] = [
  vital("temperature", "体温", "℃", 1, [35.8, 37.2]),
  vital("pulse", "脈拍", "回/分", 0, [50, 100]),
  vital("systolic", "血圧（上）", "mmHg", 0, [80, 140]),
  vital("diastolic", "血圧（下）", "mmHg", 0, [0, 100]),
  vital("spo2", "SpO2", "%", 0, [92, 100]),
  vital("respiration", "呼吸数", "回/分", 0, [12, 20]),
  { ...vital("glucose", "血糖", "mg/dL", 0), allowsHiLo: true },
  choice("fall-history", "転倒のおそれ", "転んだことがある", [
    ["ない", 0],
    ["ある", 2],
  ]),
  choice("fall-walk", "転倒のおそれ", "歩くときの支え", [
    ["いらない", 0],
    ["見守り", 1],
    ["手助け", 2],
  ]),
  choice("fall-drug", "転倒のおそれ", "眠くなる薬", [
    ["ない", 0],
    ["ある", 1],
  ]),
  { id: "fall-total", category: "転倒のおそれ", name: "合計", inputType: "合計" },
];

const vitals = (
  id: string,
  patientId: string,
  at: string,
  [temperature, pulse, systolic, diastolic, spo2, respiration, glucose = ""]: string[],
): MeasurementRecord => ({
  id,
  patientId,
  category: "バイタルサイン",
  at,
  by: "例示 ゆき",
  values: { temperature, pulse, systolic, diastolic, spo2, respiration, glucose },
});

const measurements: MeasurementRecord[] = [
  vitals("1", "13", "2027-03-04T16:00", ["38.6", "104", "128", "76", "91", "24"]),
  vitals("2", "13", "2027-03-05T09:00", ["38.1", "98", "126", "74", "93", "22"]),
  vitals("3", "13", "2027-03-06T09:00", ["37.6", "90", "122", "72", "94", "20"]),
  vitals("4", "13", "2027-03-07T09:00", ["37.2", "84", "124", "70", "95", "18"]),
  vitals("5", "13", "2027-03-08T09:00", ["36.9", "78", "120", "72", "96", "16"]),
  vitals("6", "11", "2027-03-07T09:00", ["36.4", "72", "146", "84", "96", "16"]),
  vitals("7", "11", "2027-03-08T09:00", ["36.5", "70", "142", "82", "97", "16"]),
  vitals("8", "12", "2027-03-08T18:00", ["37.8", "92", "132", "80", "96", "18"]),
  // 糖尿病の入院。血糖を 1 日に 2 回測る
  vitals("9", "14", "2027-03-01T16:00", ["36.8", "88", "138", "82", "97", "18", "Hi"]),
  vitals("10", "14", "2027-03-06T07:00", ["36.5", "76", "130", "78", "98", "16", "168"]),
  vitals("11", "14", "2027-03-06T17:00", ["36.7", "80", "134", "80", "98", "16", "212"]),
  vitals("12", "14", "2027-03-07T07:00", ["36.4", "74", "128", "76", "98", "16", "149"]),
  vitals("13", "14", "2027-03-07T17:00", ["36.6", "78", "132", "78", "97", "16", "187"]),
  vitals("14", "14", "2027-03-08T07:00", ["36.5", "72", "126", "74", "98", "14", "132"]),
];

const allergies: Allergy[] = [
  { id: "1", patientId: "5", kind: "薬剤", substance: "ペニシリン系", startDate: "2024-04-08" },
  { id: "2", patientId: "12", kind: "食品", substance: "えび", startDate: "2027-03-07" },
];
const allergyConfirmations: AllergyConfirmation[] = [
  { id: "1", patientId: "5", kind: "薬剤", type: "変更", by: "見本 あかね", at: "2024-04-08T10:00" },
  { id: "2", patientId: "5", kind: "食品", type: "確認", by: "見本 あかね", at: "2027-02-09T09:35" },
  { id: "3", patientId: "12", kind: "食品", type: "変更", by: "例示 ゆき", at: "2027-03-07T16:00" },
  { id: "4", patientId: "13", kind: "薬剤", type: "確認", by: "例示 ゆき", at: "2027-03-04T15:00" },
];
const infections: Infection[] = [
  {
    id: "1",
    patientId: "13",
    name: "見本感染症",
    isSuspected: true,
    isDisclosed: false,
    startDate: "2027-03-04",
  },
];

const profileEntries: ProfileEntry[] = [
  {
    id: "4",
    patientId: "10",
    kind: "労災",
    values: {
      type: "短期給付",
      category: "業務災害",
      injuredOn: "2027-02-04",
      office: "見本労働基準監督署",
      startDate: "2027-02-04",
    },
  },
  {
    id: "5",
    patientId: "4",
    kind: "公費",
    values: {
      subsidy: "54 指定難病",
      payerNumber: "54000001",
      recipientNumber: "0000001",
      limit: "5000",
      startDate: "2026-10-01",
    },
  },
  {
    id: "1",
    patientId: "11",
    kind: "限度額",
    values: { category: "区分ウ", startDate: "2027-02-01", endDate: "2027-07-31" },
  },
  {
    id: "2",
    patientId: "16",
    kind: "介護保険",
    values: { careLevel: "要介護3", isCertified: "有", startDate: "2026-10-01" },
  },
  {
    id: "3",
    patientId: "17",
    kind: "過去の入院",
    values: {
      institution: "架空病院",
      startDate: "2026-12-20",
      endDate: "2027-01-20",
      disease: "脳梗塞",
      basis: "退院証明書",
      decision: "続けて数える",
    },
  },
];

const patientFiles: PatientFile[] = [
  {
    id: "1",
    patientId: "5",
    folder: "紹介状",
    title: "診療情報提供書",
    note: "架空病院 整形外科から",
    fileName: "referral.pdf",
    mimeType: "application/pdf",
    uploadedAt: "2026-12-01T14:05",
  },
  {
    id: "2",
    patientId: "11",
    folder: "同意書",
    title: "差額ベッドの同意書",
    fileName: "room-consent.pdf",
    mimeType: "application/pdf",
    uploadedAt: "2027-02-22T14:20",
  },
];

const electronicPrescriptions: ElectronicPrescription[] = [];

export const chartData = {
  records,
  recordTypes: ["入院", "看護", "リハビリ", "手術", "病状説明", "サマリー"],
  recordTemplates: [
    { id: "1", type: "入院", name: "SOAP", content: "S：\nO：\nA：\nP：" },
    { id: "2", type: "看護", name: "フォーカス", content: "F：\nD：\nA：\nR：" },
  ],
  nursingProblems,
  nursingPlans,
  rehabilitationRecords,
  measurementItems,
  measurements,
  /** 患者ごとに、出さないと決めた項目の id（UC-030 の A2） */
  hiddenItems: {} as Record<string, string[]>,
  allergies,
  allergyConfirmations,
  infections,
  profileEntries,
  patientFiles,
  fileFolders: ["紹介状", "同意書", "保険証", "検査の結果", "写真"],
  electronicPrescriptions,
  /** 医師が HPKI 認証をした日。1 日有効（BR-093） */
  hpkiAuthenticatedOn: null as string | null,
};
