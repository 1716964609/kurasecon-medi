import {
  accidentAccountings,
  accidentData,
  accidentDiseases,
  accidentInvoices,
  accidentOrders,
  accidentPatients,
  accidentProfileEntries,
  accidentSessions,
} from "./accidents";
import { billingData } from "./billing";
import { chartData } from "./chart";
import { claimData } from "./claims";
import { costCalendarData } from "./cost-calendar";
import { dpcData } from "./dpc";
import { facilityData } from "./facility";
import { labData } from "./lab";
import { orderMasterData } from "./order-masters";
import { equipment, medicines, orders, orderSets, usages } from "./orders";
import { settingsData } from "./settings";
import { wardData } from "./ward";
import type {
  ClinicalDocument,
  Disease,
  DiseaseMaster,
  EditLock,
  Insurance,
  Patient,
  PregnancyAnswer,
  Qualification,
  QualificationCheck,
  Session,
  SessionStatus,
  StaffMember,
} from "./types";

// すべて架空の患者（C-004）。番号も実在しないように 0 を並べている。

const DAY = "2027-03-09";

const kokuho = (burdenRate = 3): Insurance => ({
  insuranceSystem: "国保",
  insurerNumber: "000000",
  number: "0000001",
  relationship: "本人",
  burdenRate,
});
const kyokai = (relationship: Insurance["relationship"] = "本人", burdenRate = 3): Insurance => ({
  insuranceSystem: "協会",
  insurerNumber: "00000000",
  number: "00001",
  relationship,
  burdenRate,
});
const kouki = (burdenRate = 1): Insurance => ({
  insuranceSystem: "後期高齢者",
  insurerNumber: "00000000",
  number: "00000001",
  relationship: "本人",
  burdenRate,
});

const patient = (
  id: string,
  patientNumber: string,
  name: string,
  kana: string,
  birthDate: string,
  sex: Patient["sex"],
  insurance: Insurance,
): Patient => ({ id, patientNumber, name, kana, birthDate, sex, insurance });

const patients: Patient[] = [
  patient("1", "00000031", "例題 健", "レイダイ ケン", "1968-06-02", "男", kyokai()),
  patient("2", "00000046", "試験 よし子", "シケン ヨシコ", "1945-11-20", "女", kouki()),
  patient("3", "00000052", "仮名 さくら", "カメイ サクラ", "1992-04-15", "女", kyokai()),
  patient("4", "00000087", "架空 一郎", "カクウ イチロウ", "1959-08-08", "男", kokuho()),
  patient("5", "00000123", "見本 花子", "ミホン ハナコ", "1950-05-01", "女", kouki()),
  patient("6", "00000130", "試験 太郎", "シケン タロウ", "1981-12-24", "男", kyokai()),
  patient("7", "00000144", "例示 みどり", "レイジ ミドリ", "1997-07-07", "女", kokuho()),
  patient("8", "00000151", "仮名 大輔", "カメイ ダイスケ", "2019-09-30", "男", kyokai("家族")),
  patient("9", "00000168", "例題 文子", "レイダイ フミコ", "1936-10-10", "女", kouki()),
  patient("10", "00000175", "架空 あおい", "カクウ アオイ", "2001-02-14", "女", kyokai()),
  patient("11", "00000182", "見本 三郎", "ミホン サブロウ", "1955-03-03", "男", kokuho(2)),
  patient("12", "00000199", "例示 幸子", "レイジ サチコ", "1948-02-11", "女", kouki()),
  patient("13", "00000203", "架空 茂", "カクウ シゲル", "1952-09-18", "男", kokuho(2)),
  patient("14", "00000211", "試験 和子", "シケン カズコ", "1961-01-07", "女", kyokai()),
  patient("15", "00000224", "仮名 清", "カメイ キヨシ", "1949-12-30", "男", kouki()),
  patient("16", "00000238", "例題 トメ", "レイダイ トメ", "1931-04-04", "女", kouki()),
  patient("17", "00000245", "見本 正", "ミホン タダシ", "1943-06-21", "男", kouki()),
  ...accidentPatients,
];

const matched = (time: string): Qualification => ({ state: "一致", checkedAt: `${DAY}T${time}` });

const session = (
  id: string,
  patientId: string,
  time: string,
  visitPurpose: string,
  doctor: string,
  status: SessionStatus,
  qualification: Qualification,
  patientMemo?: string,
): Session => ({
  id,
  patientId,
  scheduledAt: `${DAY}T${time}`,
  visitPurpose,
  doctor,
  status,
  qualification,
  patientMemo,
});

/** 以前の受診。どれも会計まで終わっている */
const past = (id: string, patientId: string, scheduledAt: string, visitPurpose: string, doctor: string): Session => ({
  id,
  patientId,
  scheduledAt,
  visitPurpose,
  doctor,
  status: "会計済",
  qualification: { state: "一致", checkedAt: scheduledAt },
});

const diseaseMasters: DiseaseMaster[] = [
  { name: "急性咽頭炎", icd10: "J02.9" },
  { name: "急性上気道炎", icd10: "J06.9" },
  { name: "気管支喘息", icd10: "J45.9" },
  { name: "高血圧症", icd10: "I10" },
  { name: "２型糖尿病", icd10: "E11.9" },
  { name: "脂質異常症", icd10: "E78.5" },
  { name: "変形性膝関節症", icd10: "M17.9" },
  { name: "腰痛症", icd10: "M54.5" },
  { name: "アトピー性皮膚炎", icd10: "L20.9" },
  { name: "湿疹", icd10: "L30.9" },
  { name: "頸椎捻挫", icd10: "S13.4" },
  { name: "腰椎捻挫", icd10: "S33.5" },
];

const disease = (
  id: string,
  patientId: string,
  displayName: string,
  icd10: string,
  dpcRole: Disease["dpcRole"],
  startDate: string,
): Disease => ({
  id,
  patientId,
  displayName,
  icd10,
  isMain: true,
  isSuspected: false,
  scope: "入院",
  startDate,
  dpcRole,
});

const outpatientDisease = (
  id: string,
  patientId: string,
  displayName: string,
  icd10: string,
  startDate: string,
): Disease => ({ ...disease(id, patientId, displayName, icd10, undefined, startDate), scope: "外来" });

const diseases: Disease[] = [
  {
    id: "1",
    patientId: "5",
    displayName: "高血圧症",
    icd10: "I10",
    isMain: true,
    isSuspected: false,
    scope: "外来",
    startDate: "2024-04-08",
  },
  {
    id: "2",
    patientId: "5",
    displayName: "右変形性膝関節症",
    icd10: "M17.9",
    isMain: false,
    isSuspected: false,
    scope: "外来",
    startDate: "2026-12-01",
  },
  outpatientDisease("11", "1", "高血圧症", "I10", "2025-06-10"),
  { ...outpatientDisease("12", "6", "腰痛症", "M54.5", "2027-02-03"), isSuspected: true },
  outpatientDisease("13", "3", "湿疹", "L30.9", "2027-03-09"),
  outpatientDisease("14", "2", "腰痛症", "M54.5", "2027-03-09"),
  { ...outpatientDisease("15", "10", "左手切創", "S61.9", "2027-02-04"), receipt: "労災 業務災害" },
  { ...outpatientDisease("18", "4", "右肩関節周囲炎", "M75.0", "2027-03-09"), proxyBy: "見本 あかね" },
  disease("16", "17", "脳梗塞", "I63.9", undefined, "2027-01-20"),
  outpatientDisease("17", "14", "２型糖尿病", "E11.9", "2024-10-02"),
  disease("3", "11", "慢性心不全", "I50.9", "医療資源を最も投入", "2027-02-22"),
  { ...disease("4", "12", "右大腿骨頸部骨折", "S72.00", "主傷病", "2027-03-07"), accidentId: "7" },
  disease("5", "13", "肺炎", "J18.9", "医療資源を最も投入", "2027-03-04"),
  disease("6", "14", "２型糖尿病", "E11.9", "医療資源を最も投入", "2027-03-01"),
  disease("7", "16", "脳梗塞後遺症", "I69.3", undefined, "2026-12-15"),
  ...accidentDiseases,
];

const documents: ClinicalDocument[] = [
  { sessionId: "51", content: "血圧は家庭で 140 台。塩分を控えるように話した。" },
  { sessionId: "52", content: "右ひざの痛みで受診。腫れはなし。湿布で様子を見る。" },
  { sessionId: "53", content: "血液検査の結果を説明。HbA1c 6.1%。食事の内容を聞き取った。" },
  { sessionId: "101", content: "定期の受診。変わりなし。" },
  { sessionId: "102", content: "腰の痛み。動かすと痛む。" },
  { sessionId: "103", content: "両手の乾燥とかゆみ。保湿を続ける。" },
  { sessionId: "104", content: "血圧は落ち着いている。肩の痛みに湿布を出す。血算を確認。" },
  { sessionId: "54", content: "血圧は家庭で 130 台。めまいなし。右ひざの痛みが続き、湿布を希望。" },
  {
    sessionId: "105",
    content:
      "昨日から咳と 37.8℃ の発熱。のどの痛みあり。\n咽頭に発赤。呼吸音は清。SpO2 97%。\n急性咽頭炎と考える。3 日で改善しなければ再診。",
  },
  {
    sessionId: "110",
    content: "左足のすねに赤い発疹。昨日から。かゆみあり。",
    proxyBy: "例示 ゆき",
    approved: { content: "" },
  },
];

const todaySessions: Session[] = [
  session("101", "1", "08:42", "内科", "見本 次郎", "会計済", matched("08:41")),
  session("102", "2", "08:55", "整形外科", "架空 あゆみ", "会計済", matched("08:53")),
  session("103", "3", "09:10", "皮膚科", "例示 誠", "会計待", matched("09:09")),
  session("104", "4", "09:24", "内科", "見本 次郎", "会計待", {
    state: "変更あり",
    checkedAt: `${DAY}T09:22`,
    checked: kyokai(),
  }),
  session("105", "5", "09:58", "内科", "見本 次郎", "診察中", matched("09:55"), "昨日から発熱。"),
  session("106", "6", "10:03", "整形外科", "架空 あゆみ", "診察中", matched("10:01")),
  session("107", "7", "10:12", "内科", "見本 次郎", "受付", matched("10:11")),
  session("108", "8", "10:15", "皮膚科", "例示 誠", "受付", { state: "応答なし" }, "母親が付き添い。"),
  session("109", "9", "10:21", "内科", "見本 次郎", "受付", { state: "未確認" }, "車いすを使用。"),
  // 入院中の患者が、ほかの診療科の外来を受けた（UC-034 の A7）
  session("110", "12", "10:26", "皮膚科", "例示 誠", "診察中", matched("10:24"), "入院中。左足の発疹。"),
];

/** 106 は、担当医が別の端末で開いている（UC-027 の A1） */
const editLocks: EditLock[] = [{ sessionId: "106", staff: "架空 あゆみ", at: `${DAY}T10:05` }];

const checks: Pick<QualificationCheck, "patientId" | "at" | "result">[] = [
  { patientId: "5", at: "2026-12-01T13:48", result: "変更あり" },
  { patientId: "5", at: "2027-01-12T09:02", result: "一致" },
  { patientId: "5", at: "2027-02-09T09:11", result: "一致" },
  ...todaySessions.flatMap(({ patientId, qualification: q }) =>
    q.state === "一致" || q.state === "変更あり" || q.state === "無効"
      ? [{ patientId, at: q.checkedAt, result: q.state }]
      : [],
  ),
];
const qualificationChecks = checks.map((check, index): QualificationCheck => ({
  ...check,
  id: String(index + 1),
  by: "見本 あかね",
  method: "マイナンバーカード",
}));

const staff = (
  id: string,
  name: string,
  kana: string,
  jobType: string,
  permissions: StaffMember["permissions"] = [],
): StaffMember => ({
  id,
  name,
  kana,
  role: jobType === "医師" ? "医師" : "職員",
  jobType,
  email: `staff${id}@example.jp`,
  permissions,
  joinedOn: "2024-04-01",
});

const staffMembers: StaffMember[] = [
  { ...staff("1", "見本 次郎", "ミホン ジロウ", "医師", ["マスター編集"]), narcoticLicense: "見本-00001" },
  staff("2", "架空 あゆみ", "カクウ アユミ", "医師"),
  staff("3", "例示 誠", "レイジ マコト", "医師"),
  staff("4", "見本 あかね", "ミホン アカネ", "医療事務", ["職員の招待", "定期処方締切の設定", "マスター編集"]),
  staff("5", "例示 ゆき", "レイジ ユキ", "看護師"),
  staff("6", "仮名 ひとみ", "カメイ ヒトミ", "薬剤師", ["定期処方締切の設定"]),
  staff("7", "試験 まこと", "シケン マコト", "理学療法士"),
  staff("8", "架空 けん", "カクウ ケン", "診療放射線技師"),
  staff("9", "例題 さとし", "レイダイ サトシ", "臨床検査技師"),
];

const pregnancyAnswers: PregnancyAnswer[] = [
  {
    id: "1",
    patientId: "3",
    answeredOn: DAY,
    pregnancy: "していない",
    isLactating: false,
    method: "問診票",
    by: "見本 あかね",
  },
  {
    id: "2",
    patientId: "7",
    answeredOn: "2026-10-19",
    pregnancy: "していない",
    isLactating: false,
    method: "問診票",
    by: "見本 あかね",
  },
];

const simulators: Record<string, "成功" | "失敗" | "無応答"> = {
  カードリーダー: "成功",
  資格確認: "成功",
  "HPKI 認証": "成功",
  電子処方箋: "成功",
  自動精算機: "成功",
  オンライン請求: "成功",
};

export { DAY };

/** 画面を開いたときの見本。変更はブラウザのメモリの中だけに残り、読み直すと元に戻る */
export const initialData = {
  /** 見本での「今」。API ができたら本当の時刻にする。 */
  now: `${DAY}T10:30`,
  /** ログインしている職員 */
  currentStaff: "見本 あかね",
  /** 所属している医療機関。見本では名前だけが違い、患者などのデータは分けていない */
  institutionNames: ["見本病院", "架空クリニック"],
  institution: {
    name: "見本病院",
    address: "東京都見本区見本町0-0-0",
    number: "0000000",
    phone: "00-0000-0000",
    laborNumber: "0000000",
    director: "見本 次郎",
    isTaxExempt: false,
    /** リフィル処方を使うか（BR-084） */
    usesRefill: true,
  },
  /** 相手側システムの応答（S38 で選ぶ） */
  simulators,
  patients,
  sessions: [
    past("51", "5", "2026-11-10T09:30", "内科", "見本 次郎"),
    past("52", "5", "2026-12-01T14:10", "整形外科", "架空 あゆみ"),
    past("53", "5", "2027-01-12T10:05", "内科", "見本 次郎"),
    past("54", "5", "2027-02-09T09:40", "内科", "見本 次郎"),
    ...todaySessions,
    ...accidentSessions,
  ],
  editLocks,
  qualificationChecks,
  diseases,
  documents,
  orders: [...orders, ...accidentOrders],
  orderSets,
  visitPurposes: ["内科", "整形外科", "皮膚科"],
  departments: ["内科", "整形外科", "皮膚科"],
  doctors: ["見本 次郎", "架空 あゆみ", "例示 誠"],
  medicines: Object.values(medicines),
  usages: Object.values(usages),
  diseaseMasters,
  /** 注射で選べる薬。見本の名前 */
  injectionMedicines: ["見本抗菌薬 1g", "見本輸液 500mL", "見本利尿薬 20mg", "生理食塩液 100mL", "見本鎮痛薬 50mg"],
  equipment,
  ...labData,
  ...orderMasterData,
  staffMembers,
  pregnancyAnswers,
  ...billingData,
  accountings: [...billingData.accountings, ...accidentAccountings],
  invoices: [...billingData.invoices, ...accidentInvoices],
  ...accidentData,
  ...wardData,
  ...dpcData,
  ...claimData,
  ...facilityData,
  ...settingsData,
  ...costCalendarData,
  ...chartData,
  profileEntries: [
    ...chartData.profileEntries,
    ...accidentProfileEntries,
    ...patients.map((p) => ({
      id: String(100 + Number(p.id)),
      patientId: p.id,
      kind: "医療保険",
      values: {
        ...p.insurance,
        burdenRate: String(p.insurance.burdenRate),
        symbol: "見本",
        startDate: "2025-04-01",
      } as Record<string, string>,
    })),
  ],
};

export type FakeData = typeof initialData;
