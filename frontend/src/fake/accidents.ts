import type {
  Accident,
  AccidentCertificate,
  AccidentFeeItem,
  AccidentInsurer,
  AutoInsurer,
  ColumnException,
  DisabilityCertificate,
  DisclosureConsent,
  InsurerContact,
  InsurerPayment,
  LiabilityStandard,
  PaymentRoute,
  Statement,
  StatementLine,
} from "@/features/accidents/types";
import { statementTotals } from "./accident-costs";
import { medicines, usages } from "./orders";
import type {
  CalculationUnit,
  Disease,
  Invoice,
  Order,
  Patient,
  ProfileEntry,
  Session,
  SessionAccounting,
} from "./types";

// 交通事故の見本。患者、事故、保険会社はすべて架空である（C-004）。

/* ---------- 計算の基準 ---------- */

const MANUAL = "労災診療費算定マニュアル（令和 8 年 10 月版）";
const GUIDE = "自賠責保険診療費算定の手引き（2022 年）";
const feeItem = (
  id: string,
  name: string,
  value: number,
  code: string,
  column: AccidentFeeItem["column"],
  values: Partial<AccidentFeeItem> = {},
): AccidentFeeItem => ({
  id,
  name,
  appliesTo: "両方",
  valueType: "金額",
  value,
  column,
  usesRate: true,
  code,
  basis: MANUAL,
  startDate: "2026-06-01",
  ...values,
});

/** 金額は手引きの値（BR-304） */
const accidentFeeItems: AccidentFeeItem[] = [
  feeItem("1", "初診料", 3850, "11", "診察", { replaces: "A000" }),
  feeItem("2", "再診料", 1430, "12", "診察", { replaces: "A001" }),
  feeItem("3", "再診時療養指導管理料", 920, "13", "診察"),
  feeItem("4", "救急医療管理加算（入院外）", 1250, "11", "診察"),
  feeItem("5", "救急医療管理加算（入院）", 6900, "90", "診察", { maxDays: 7 }),
  feeItem("6", "入院室料加算（個室、甲地）", 11000, "90", "その他", { isUpperLimit: true }),
  feeItem("7", "入院室料加算（2 人部屋、3 人部屋、甲地）", 5500, "90", "その他", { isUpperLimit: true }),
  feeItem("8", "入院室料加算（4 人部屋、甲地）", 4400, "90", "その他", { isUpperLimit: true }),
  feeItem("9", "食事（Ⅰ）", 880, "97", "食事", { replaces: "食事" }),
  feeItem("10", "食事（Ⅰ）流動食のみ", 800, "97", "食事"),
  feeItem("11", "特別食加算", 90, "97", "食事"),
  feeItem("12", "食堂加算", 60, "97", "食事"),
  feeItem("13", "外来管理加算の特例", 52, "12", "技術", { valueType: "点数" }),
  feeItem("14", "療養の給付請求書取扱料", 2200, "80", undefined, { appliesTo: "労災", usesRate: false }),
  feeItem("15", "初回入院時諸費用", 2000, "90", "その他", {
    appliesTo: "自賠責",
    usesRate: false,
    isUpperLimit: true,
    basis: GUIDE,
  }),
];

const liabilityStandards: LiabilityStandard[] = [
  {
    id: "1",
    method: "自賠責の基準",
    technicalPrice: 12,
    medicinePrice: 12,
    ratePercent: 20,
    certificateFee: "自賠責の診断書",
    statementFee: "自賠責の診療報酬明細書",
    disabilityFee: "後遺障害診断書",
    startDate: "2026-06-01",
  },
];

const columnExceptions: ColumnException[] = [];

/* ---------- 患者と受診 ---------- */

const kyokai = (number: string): Patient["insurance"] => ({
  insuranceSystem: "協会",
  insurerNumber: "00000000",
  number,
  relationship: "本人",
  burdenRate: 3,
});
const patient = (
  id: string,
  patientNumber: string,
  name: string,
  kana: string,
  birthDate: string,
  sex: Patient["sex"],
): Patient => ({ id, patientNumber, name, kana, birthDate, sex, insurance: kyokai(`000${id}`) });

/** 事故の患者。ほかの見本の患者とは分けている */
export const accidentPatients: Patient[] = [
  patient("18", "00000252", "見本 翔太", "ミホン ショウタ", "1990-07-15", "男"),
  patient("19", "00000266", "仮名 美咲", "カメイ ミサキ", "1978-03-22", "女"),
  patient("20", "00000279", "架空 剛", "カクウ ツヨシ", "1966-11-05", "男"),
  patient("21", "00000283", "試験 直美", "シケン ナオミ", "1985-01-30", "女"),
  patient("22", "00000297", "例示 光", "レイジ ヒカル", "2004-06-18", "男"),
  patient("23", "00000301", "見本 恵", "ミホン メグミ", "1972-09-09", "女"),
  patient("24", "00000314", "例題 進", "レイダイ ススム", "1959-12-01", "男"),
];

const visit = (
  id: string,
  patientId: string,
  scheduledAt: string,
  status: Session["status"],
  patientMemo?: string,
): Session => ({
  id,
  patientId,
  scheduledAt,
  visitPurpose: "整形外科",
  doctor: "架空 あゆみ",
  status,
  qualification: { state: "一致", checkedAt: scheduledAt },
  patientMemo,
});

export const accidentSessions: Session[] = [
  visit("201", "18", "2027-02-03T09:20", "会計済"),
  visit("202", "18", "2027-02-17T09:35", "会計済"),
  visit("203", "20", "2027-02-10T10:10", "会計済"),
  visit("204", "20", "2027-02-24T10:05", "会計済"),
  visit("205", "23", "2027-02-26T14:00", "会計済"),
  visit("206", "21", "2027-01-14T11:20", "会計済"),
  visit("111", "18", "2027-03-09T09:15", "会計待", "交通事故。"),
  visit("112", "19", "2027-03-09T09:32", "会計待", "交通事故。保険会社の連絡待ち。"),
];

const unit = (
  id: string,
  code: string,
  name: string,
  points: number,
  insurance: string | undefined,
  values: Partial<CalculationUnit> = {},
): CalculationUnit => ({ id, code, name, points, count: 1, isAuto: true, insurance, ...values });

const revisit = (insurance?: string) => unit("1", "12", "再診料", 80, insurance);
const medicine = (insurance?: string) => unit("2", "23", "ロキソプロフェンNaテープ100mg", 25, insurance);
const rehabilitation = (count: number, insurance?: string) =>
  unit("3", "80", "運動器リハ（Ⅰ）", 185, insurance, { count, isAuto: false });

const accounting = (
  sessionId: string,
  status: SessionAccounting["status"],
  units: CalculationUnit[],
): SessionAccounting => ({
  id: `a${sessionId}`,
  sessionId,
  status,
  units,
  problems: [],
  conflicts: [],
  revisions: [],
});

const LIABILITY = (date: string) => `自賠責 ${date}`;
const THIRD_PARTY = "協会 3割（第三者行為 26/11/20）";
export const accidentAccountings: SessionAccounting[] = [
  accounting("201", "確定", [
    revisit(LIABILITY("27/01/18")),
    medicine(LIABILITY("27/01/18")),
    rehabilitation(2, LIABILITY("27/01/18")),
  ]),
  accounting("202", "確定", [revisit(LIABILITY("27/01/18")), rehabilitation(2, LIABILITY("27/01/18"))]),
  accounting("203", "確定", [revisit(LIABILITY("26/11/20")), rehabilitation(3, LIABILITY("26/11/20"))]),
  accounting("204", "確定", [revisit(THIRD_PARTY), rehabilitation(3, THIRD_PARTY)]),
  accounting("205", "確定", [revisit(LIABILITY("26/08/03")), medicine(LIABILITY("26/08/03"))]),
  accounting("206", "確定", [revisit(LIABILITY("26/12/10")), medicine(LIABILITY("26/12/10"))]),
  // 今日の分は、まだ事故の分かどうかを選んでいない項目がある（UC-082 の手順 2）
  accounting("111", "未確定", [
    revisit(LIABILITY("27/01/18")),
    unit("2", "40", "創傷処置", 50, LIABILITY("27/01/18"), { site: "四肢", isAuto: false }),
    unit("6", "80", "処方箋料", 60, LIABILITY("27/01/18")),
    unit("4", "60", "末梢血液一般検査", 20, undefined),
    unit("5", "60", "静脈採血料", 40, undefined),
  ]),
  accounting("112", "未確定", [
    unit("1", "11", "初診料", 300, LIABILITY("27/03/05")),
    unit("2", "40", "創傷処置", 50, LIABILITY("27/03/05"), { site: "手", isAuto: false }),
    medicine(LIABILITY("27/03/05")),
  ]),
];

/** 院外処方箋に「自賠責」と書くのを確かめるための処方（BR-364） */
export const accidentOrders: Order[] = [
  {
    id: "90",
    patientId: "18",
    sessionId: "111",
    startDate: "2027-03-09",
    status: "有効",
    enteredBy: "架空 あゆみ",
    history: [{ status: "有効", by: "架空 あゆみ", at: "2027-03-09T09:28" }],
    kind: "処方",
    dispensing: "院外",
    rps: [{ items: [{ medicine: medicines.loxoprofenTape, dose: 14 }], usage: usages.patch }],
  },
];

const invoice = (values: Pick<Invoice, "id" | "patientId" | "label" | "billedOn"> & Partial<Invoice>): Invoice => ({
  scope: "外来",
  totalPoints: 0,
  insuredAmount: 0,
  mealAmount: 0,
  uninsuredAmount: 0,
  specialCharges: [],
  discount: 0,
  status: "確定済",
  isClosed: false,
  payments: [],
  ...values,
});
export const accidentInvoices: Invoice[] = [
  invoice({
    id: "21",
    patientId: "18",
    sessionId: "201",
    label: "27/02/03 整形外科",
    billedOn: "2027-02-03",
    totalPoints: 395,
  }),
  invoice({
    id: "22",
    patientId: "18",
    sessionId: "202",
    label: "27/02/17 整形外科",
    billedOn: "2027-02-17",
    totalPoints: 370,
  }),
  invoice({
    id: "23",
    patientId: "20",
    sessionId: "203",
    label: "27/02/10 整形外科",
    billedOn: "2027-02-10",
    totalPoints: 555,
  }),
  invoice({
    id: "24",
    patientId: "20",
    sessionId: "204",
    label: "27/02/24 整形外科",
    billedOn: "2027-02-24",
    totalPoints: 635,
    insuredAmount: 1910,
    payments: [{ id: "1", method: "現金", amount: 1910, paidAt: "2027-02-24T10:50" }],
  }),
  invoice({
    id: "25",
    patientId: "23",
    sessionId: "205",
    label: "27/02/26 整形外科",
    billedOn: "2027-02-26",
    totalPoints: 25,
  }),
  invoice({
    id: "26",
    patientId: "21",
    sessionId: "206",
    label: "27/01/14 整形外科",
    billedOn: "2027-01-14",
    totalPoints: 25,
    insuredAmount: 2016,
    payments: [{ id: "1", method: "現金", amount: 2016, paidAt: "2027-01-14T11:52" }],
  }),
];

const disease = (
  id: string,
  patientId: string,
  displayName: string,
  icd10: string,
  startDate: string,
  accidentId: string,
  values: Partial<Disease> = {},
): Disease => ({
  id,
  patientId,
  displayName,
  icd10,
  isMain: true,
  isSuspected: false,
  scope: "外来",
  startDate,
  accidentId,
  ...values,
});
export const accidentDiseases: Disease[] = [
  disease("31", "18", "頸椎捻挫", "S13.4", "2027-01-18", "1"),
  disease("32", "18", "左膝挫創", "S81.0", "2027-01-18", "1", { isMain: false }),
  disease("33", "19", "右手挫創", "S61.9", "2027-03-05", "2"),
  disease("34", "20", "右鎖骨骨折", "S42.0", "2026-11-20", "3", { scope: "入院・外来" }),
  disease("35", "21", "腰椎捻挫", "S33.5", "2026-12-10", "4"),
  disease("36", "22", "左足関節捻挫", "S93.4", "2027-02-15", "5", { receipt: "労災 通勤災害" }),
  disease("37", "23", "右肩腱板損傷", "S46.0", "2026-08-03", "6"),
  disease("38", "24", "頸椎捻挫", "S13.4", "2024-03-25", "8", { endDate: "2024-06-28", outcome: "治癒" }),
];

export const accidentProfileEntries: ProfileEntry[] = [
  {
    id: "61",
    patientId: "22",
    kind: "労災",
    values: { type: "短期給付", category: "通勤災害", injuredOn: "2027-02-15", startDate: "2027-02-15" },
  },
];

/* ---------- 事故 ---------- */

const accident = (
  values: Pick<Accident, "id" | "patientId" | "accidentDate" | "firstVisitOn"> & Partial<Accident>,
): Accident => ({
  counterpart: "保険あり",
  workRelation: "どちらでもない",
  policeReport: "人身事故",
  status: "治療中",
  ...values,
});

const accidents: Accident[] = [
  accident({
    id: "1",
    patientId: "18",
    accidentDate: "2027-01-18",
    accidentTime: "08:10",
    place: "見本区の交差点",
    situation: "自転車",
    injuredSite: "首、左ひざ",
    firstVisitOn: "2027-01-18",
  }),
  accident({
    id: "2",
    patientId: "19",
    accidentDate: "2027-03-05",
    accidentTime: "18:40",
    situation: "歩行中",
    injuredSite: "右手",
    firstVisitOn: "2027-03-09",
  }),
  accident({
    id: "3",
    patientId: "20",
    accidentDate: "2026-11-20",
    situation: "運転中",
    injuredSite: "右の鎖骨",
    firstVisitOn: "2026-11-20",
  }),
  accident({
    id: "4",
    patientId: "21",
    accidentDate: "2026-12-10",
    situation: "同乗中",
    counterpart: "保険なし",
    policeReport: "人身事故",
    injuredSite: "腰",
    firstVisitOn: "2026-12-11",
  }),
  accident({
    id: "5",
    patientId: "22",
    accidentDate: "2027-02-15",
    situation: "歩行中",
    workRelation: "通勤中",
    injuredSite: "左足首",
    firstVisitOn: "2027-02-15",
  }),
  accident({
    id: "6",
    patientId: "23",
    accidentDate: "2026-08-03",
    situation: "同乗中",
    injuredSite: "右肩",
    firstVisitOn: "2026-08-03",
    status: "症状固定",
    endedOn: "2027-02-26",
    endedBy: "架空 あゆみ",
  }),
  accident({
    id: "7",
    patientId: "12",
    accidentDate: "2027-03-07",
    accidentTime: "13:20",
    situation: "歩行中",
    injuredSite: "右の股関節",
    firstVisitOn: "2027-03-07",
  }),
  accident({
    id: "8",
    patientId: "24",
    accidentDate: "2024-03-25",
    situation: "運転中",
    counterpart: "保険なし",
    injuredSite: "首",
    firstVisitOn: "2024-03-25",
    status: "治癒",
    endedOn: "2024-06-28",
    endedBy: "架空 あゆみ",
  }),
];

const autoInsurers: AutoInsurer[] = [
  {
    id: "1",
    name: "見本損害保険",
    department: "自動車損害サービス課",
    address: "東京都見本区見本町1-1-1",
    phone: "00-0000-1111",
  },
  {
    id: "2",
    name: "架空火災海上保険",
    department: "事故受付センター",
    address: "東京都架空区架空町2-2-2",
    phone: "00-0000-2222",
  },
  { id: "3", name: "例示共済", department: "自動車共済課", address: "東京都例示市例示町3-3-3", phone: "00-0000-3333" },
];

const insurer = (
  id: string,
  accidentId: string,
  insurerId: string,
  role: AccidentInsurer["role"],
  values: Partial<AccidentInsurer> = {},
): AccidentInsurer => ({ id, accidentId, insurerId, role, ...values });
const accidentInsurers: AccidentInsurer[] = [
  insurer("1", "1", "1", "相手の任意保険", {
    claimNumber: "見本-27-0118",
    contactPerson: "例示 担当",
    contactPhone: "00-0000-1111",
  }),
  insurer("2", "1", "1", "相手の自賠責", { policyNumber: "見本-A-000001" }),
  insurer("3", "2", "2", "相手の任意保険"),
  insurer("4", "3", "2", "相手の任意保険", { claimNumber: "架空-26-1120", contactPerson: "試験 担当" }),
  insurer("5", "4", "1", "相手の自賠責", { policyNumber: "見本-A-000004" }),
  insurer("6", "6", "3", "相手の任意保険", { claimNumber: "例示-26-0803", contactPerson: "仮名 担当" }),
  insurer("7", "7", "1", "相手の任意保険", { claimNumber: "見本-27-0307", contactPerson: "例示 担当" }),
];

const route = (
  id: string,
  accidentId: string,
  method: PaymentRoute["method"],
  startDate: string,
  values: Partial<PaymentRoute> = {},
): PaymentRoute => ({ id, accidentId, method, startDate, ...values });
const explained = (on: string) => ({ explainedOn: on, explainedBy: "見本 あかね" });
const paymentRoutes: PaymentRoute[] = [
  route("1", "1", "確認中", "2027-01-18", { endDate: "2027-01-19", endReason: "決定" }),
  route("2", "1", "一括対応", "2027-01-20", {
    accidentInsurerId: "1",
    coveredRange: "頸椎捻挫、左膝挫創",
    ...explained("2027-01-20"),
  }),
  route("3", "2", "確認中", "2027-03-09"),
  route("4", "3", "一括対応", "2026-11-20", {
    accidentInsurerId: "4",
    coveredRange: "右鎖骨骨折",
    ...explained("2026-11-21"),
    endDate: "2027-02-14",
    endReason: "保険会社がやめた",
    endNote: "2 月 14 日で治療費の支払いを終えると連絡があった",
  }),
  route("5", "3", "健康保険", "2027-02-15", { copaymentPayer: "患者", illnessReport: "未提出" }),
  route("6", "4", "窓口で全額", "2026-12-11"),
  route("7", "5", "労災", "2027-02-15"),
  route("8", "6", "一括対応", "2026-08-03", {
    accidentInsurerId: "6",
    coveredRange: "右肩腱板損傷",
    ...explained("2026-08-04"),
    endDate: "2027-02-26",
    endReason: "治療が終わった",
  }),
  route("9", "7", "一括対応", "2027-03-07", {
    accidentInsurerId: "7",
    coveredRange: "右大腿骨頸部骨折",
    ...explained("2027-03-08"),
  }),
  route("10", "8", "窓口で全額", "2024-03-25", { endDate: "2024-06-28", endReason: "治療が終わった" }),
];

const consent = (
  id: string,
  accidentId: string,
  accidentInsurerId: string,
  consentedOn: string,
  items: DisclosureConsent["items"] = ["診断書", "診療報酬明細書", "照会への回答"],
): DisclosureConsent => ({
  id,
  accidentId,
  accidentInsurerId,
  items,
  consentedOn,
  signer: "本人",
  explainedBy: "見本 あかね",
});
const disclosureConsents: DisclosureConsent[] = [
  consent("1", "1", "1", "2027-01-20"),
  consent("2", "3", "4", "2026-11-21"),
  consent("3", "6", "6", "2026-08-04"),
  consent("4", "7", "7", "2027-03-08"),
];

const contact = (
  id: string,
  accidentId: string,
  accidentInsurerId: string,
  contactedAt: string,
  kind: InsurerContact["kind"],
  content: string,
  direction: InsurerContact["direction"] = "受けた",
): InsurerContact => ({
  id,
  accidentId,
  accidentInsurerId,
  direction,
  kind,
  content,
  contactedAt,
  by: "見本 あかね",
});
const insurerContacts: InsurerContact[] = [
  contact("1", "1", "1", "2027-01-20T10:15", "一括対応の開始", "1 月 20 日から治療費を直接払う。首と左ひざが対象。"),
  contact(
    "2",
    "2",
    "3",
    "2027-03-09T09:50",
    "その他",
    "事故の受付はあるが、支払いの方法はまだ決まっていないとのこと。",
    "かけた",
  ),
  contact("3", "3", "4", "2026-11-21T14:00", "一括対応の開始", "11 月 20 日の入院から治療費を直接払う。"),
  contact(
    "4",
    "3",
    "4",
    "2027-02-05T11:30",
    "減額の申し入れ",
    "1 月分のリハビリの単位数が多いとして、減額を求められた。",
  ),
  contact("5", "3", "4", "2027-02-12T16:20", "一括対応の終了", "2 月 14 日で治療費の支払いを終える。"),
];

/* ---------- 文書 ---------- */

const certificate = (
  values: Pick<
    AccidentCertificate,
    "id" | "accidentId" | "periodStart" | "periodEnd" | "treatmentStartedOn" | "diseases" | "course"
  > &
    Partial<AccidentCertificate>,
): AccidentCertificate => ({
  version: 1,
  initialConsciousness: "なし",
  preExisting: "なし",
  residualDisability: "未定",
  inpatientDays: 0,
  outpatientDays: 0,
  outcome: "継続",
  doctor: "架空 あゆみ",
  status: "確定",
  ...values,
});
const neck = [
  { name: "頸椎捻挫", startedOn: "2027-01-18" },
  { name: "左膝挫創", startedOn: "2027-01-18" },
];
const collarbone = [{ name: "右鎖骨骨折", startedOn: "2026-11-20" }];
const accidentCertificates: AccidentCertificate[] = [
  certificate({
    id: "1",
    accidentId: "1",
    periodStart: "2027-01-18",
    periodEnd: "2027-01-31",
    treatmentStartedOn: "2027-01-18",
    diseases: neck,
    course: "首の痛みと左ひざの傷で受診。傷は洗浄し、首は湿布とカラーで安静にした。リハビリを始める予定。",
    findings: "頸椎の単純撮影で骨折なし。",
    outpatientDays: 3,
    fixation: "頸椎カラー　1 月 18 日～1 月 31 日",
    confirmedAt: "2027-02-04T17:20",
  }),
  certificate({
    id: "2",
    accidentId: "1",
    periodStart: "2027-02-01",
    periodEnd: "2027-02-28",
    treatmentStartedOn: "2027-01-18",
    diseases: neck,
    course: "左ひざの傷はふさがった。首の痛みは続いており、運動器リハビリを週 1 回行った。",
    outpatientDays: 2,
    confirmedAt: "2027-03-04T17:05",
  }),
  certificate({
    id: "3",
    accidentId: "3",
    periodStart: "2026-11-20",
    periodEnd: "2026-11-30",
    treatmentStartedOn: "2026-11-20",
    diseases: collarbone,
    course: "右の鎖骨の骨折で入院し、固定した。痛みが落ち着いたので 11 月 30 日に退院した。",
    findings: "単純撮影で右鎖骨の骨折を認める。",
    inpatientDays: 11,
    fixation: "クラビクルバンド　11 月 20 日～",
    confirmedAt: "2026-12-04T18:00",
  }),
  certificate({
    id: "4",
    accidentId: "3",
    periodStart: "2026-12-01",
    periodEnd: "2026-12-31",
    treatmentStartedOn: "2026-11-20",
    diseases: collarbone,
    course: "固定を続けた。骨のつき方は順調である。",
    outpatientDays: 3,
    confirmedAt: "2027-01-06T17:30",
  }),
  certificate({
    id: "5",
    accidentId: "3",
    periodStart: "2027-01-01",
    periodEnd: "2027-01-31",
    treatmentStartedOn: "2026-11-20",
    diseases: collarbone,
    course: "固定を外し、肩を動かすリハビリを始めた。",
    outpatientDays: 6,
    confirmedAt: "2027-02-03T17:40",
  }),
  certificate({
    id: "6",
    accidentId: "4",
    periodStart: "2026-12-11",
    periodEnd: "2026-12-31",
    treatmentStartedOn: "2026-12-11",
    diseases: [{ name: "腰椎捻挫", startedOn: "2026-12-11" }],
    course: "腰の痛みで受診。湿布で様子を見た。",
    outpatientDays: 2,
    confirmedAt: "2027-01-07T12:10",
  }),
  certificate({
    id: "7",
    accidentId: "6",
    periodStart: "2027-01-01",
    periodEnd: "2027-01-31",
    treatmentStartedOn: "2026-08-03",
    diseases: [{ name: "右肩腱板損傷", startedOn: "2026-08-03" }],
    course: "右肩を上げる動きの制限と痛みが続いている。リハビリを週 1 回行った。",
    outpatientDays: 4,
    confirmedAt: "2027-02-04T17:15",
  }),
];

const disabilityCertificates: DisabilityCertificate[] = [
  {
    id: "1",
    accidentId: "6",
    version: 1,
    symptomFixedOn: "2027-02-26",
    occupation: "事務職",
    diseaseNames: "右肩腱板損傷",
    inpatientDays: 0,
    outpatientDays: 31,
    preExisting: "なし",
    subjectiveSymptoms: "右肩を上げると痛い。",
    objectiveFindings: "",
    prospect: "",
    findings: [
      { kind: "関節の可動域", site: "肩関節", movement: "屈曲", passiveRight: "120", passiveLeft: "180" },
      { kind: "関節の可動域", site: "肩関節", movement: "外転", passiveRight: "110", passiveLeft: "" },
    ],
    doctor: "架空 あゆみ",
    status: "下書き",
  },
];

const RATES = { technicalPrice: 12, medicinePrice: 12, ratePercent: 20 };
const examination = (name: string, amount: number, count = 1): StatementLine => ({
  code: name === "初診料" ? "11" : "12",
  column: "診察",
  name,
  amount,
  count,
});
const points = (
  code: string,
  column: "技術" | "薬剤等",
  name: string,
  value: number,
  count = 1,
  remark?: string,
): StatementLine => ({ code, column, name, points: value, count, remark });
/** 文書料は見本の金額 */
const DOCUMENTS: StatementLine[] = [
  { code: "", column: "文書料", name: "自賠責の診断書", amount: 5000, count: 1 },
  { code: "", column: "文書料", name: "自賠責の診療報酬明細書", amount: 3000, count: 1 },
];
const statement = (
  values: Pick<
    Statement,
    "id" | "accidentId" | "routeId" | "periodStart" | "periodEnd" | "actualDays" | "lines" | "status"
  > &
    Partial<Statement>,
): Statement => {
  const totals = statementTotals(values.lines, RATES);
  return {
    purpose: "一括対応の請求",
    version: 1,
    scope: "外来",
    rates: RATES,
    totals,
    billedAmount: totals.total,
    ...values,
  };
};

const statements: Statement[] = [
  statement({
    id: "1",
    accidentId: "1",
    routeId: "2",
    accidentInsurerId: "1",
    periodStart: "2027-01-20",
    periodEnd: "2027-01-31",
    actualDays: 2,
    certificateId: "1",
    lines: [
      examination("再診料", 1430, 2),
      points("23", "薬剤等", "ロキソプロフェンNaテープ100mg", 25, 2),
      points("40", "技術", "創傷処置", 75, 2, "四肢　50点 × 1.5"),
      ...DOCUMENTS,
    ],
    status: "送付済",
    sentOn: "2027-02-08",
    dueOn: "2027-03-31",
  }),
  statement({
    id: "2",
    accidentId: "3",
    routeId: "4",
    accidentInsurerId: "4",
    scope: "入院",
    periodStart: "2026-11-20",
    periodEnd: "2026-11-30",
    actualDays: 11,
    certificateId: "3",
    lines: [
      examination("初診料", 3850),
      points("40", "技術", "鎖骨の固定", 750, 1, "四肢　500点 × 1.5"),
      points("33", "薬剤等", "見本鎮痛薬 50mg", 48, 6),
      points("90", "技術", "一般病棟入院料", 1950, 11, "1500点 × 1.3（入院から 2 週間以内）"),
      { code: "97", column: "食事", name: "食事（Ⅰ）", amount: 1056, count: 31, remark: "880円 × 1.2" },
      { code: "90", column: "その他", name: "初回入院時諸費用", amount: 2000, count: 1 },
      ...DOCUMENTS,
    ],
    status: "入金済",
    sentOn: "2026-12-08",
    dueOn: "2027-01-31",
  }),
  statement({
    id: "3",
    accidentId: "3",
    routeId: "4",
    accidentInsurerId: "4",
    periodStart: "2026-12-01",
    periodEnd: "2026-12-31",
    actualDays: 3,
    certificateId: "4",
    lines: [examination("再診料", 1430, 3), points("70", "技術", "単純撮影", 210, 1), ...DOCUMENTS],
    status: "送付済",
    sentOn: "2027-01-12",
    dueOn: "2027-02-28",
  }),
  statement({
    id: "4",
    accidentId: "3",
    routeId: "4",
    accidentInsurerId: "4",
    periodStart: "2027-01-01",
    periodEnd: "2027-01-31",
    actualDays: 6,
    certificateId: "5",
    lines: [examination("再診料", 1430, 6), points("80", "技術", "運動器リハ（Ⅰ）", 185, 18), ...DOCUMENTS],
    status: "一部入金",
    sentOn: "2027-02-04",
    dueOn: "2027-03-31",
  }),
  statement({
    id: "5",
    accidentId: "4",
    routeId: "6",
    purpose: "患者に交付",
    periodStart: "2026-12-11",
    periodEnd: "2026-12-31",
    actualDays: 2,
    certificateId: "6",
    lines: [
      examination("初診料", 3850),
      examination("再診料", 1430),
      points("23", "薬剤等", "ロキソプロフェンNaテープ100mg", 25, 2),
      ...DOCUMENTS,
    ],
    status: "交付済",
    sentOn: "2027-01-08",
  }),
  statement({
    id: "6",
    accidentId: "6",
    certificateId: "7",
    routeId: "8",
    accidentInsurerId: "6",
    periodStart: "2027-01-01",
    periodEnd: "2027-01-31",
    actualDays: 4,
    lines: [examination("再診料", 1430, 4), points("80", "技術", "運動器リハ（Ⅰ）", 185, 8), ...DOCUMENTS],
    status: "入金済",
    sentOn: "2027-02-05",
    dueOn: "2027-03-31",
  }),
];

const totalOf = (id: string) => statements.find((s) => s.id === id)!.billedAmount;
const insurerPayments: InsurerPayment[] = [
  {
    id: "1",
    insurerId: "2",
    paidOn: "2027-01-29",
    amount: totalOf("2"),
    transferName: "カクウカサイカイジヨウ",
    allocations: [{ statementId: "2", amount: totalOf("2") }],
    by: "見本 あかね",
  },
  {
    id: "2",
    insurerId: "2",
    paidOn: "2027-03-03",
    amount: totalOf("4") - 15984,
    transferName: "カクウカサイカイジヨウ",
    allocations: [{ statementId: "4", amount: totalOf("4") - 15984 }],
    by: "見本 あかね",
  },
  {
    id: "3",
    insurerId: "3",
    paidOn: "2027-03-02",
    amount: totalOf("6"),
    transferName: "レイジキヨウサイ",
    allocations: [{ statementId: "6", amount: totalOf("6") }],
    by: "見本 あかね",
  },
];

export const accidentData = {
  accidentFeeItems,
  liabilityStandards,
  columnExceptions,
  accidents,
  autoInsurers,
  accidentInsurers,
  paymentRoutes,
  disclosureConsents,
  insurerContacts,
  accidentCertificates,
  disabilityCertificates,
  statements,
  insurerPayments,
};
