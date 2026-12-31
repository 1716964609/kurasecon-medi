// 名前と値は docs/entity-model.md に合わせる。
// GraphQL の型ができたら、このファイルは生成したものに置きかえる。

import type { StatementColumn } from "@/features/accidents/types";

export const SESSION_STATUSES = ["受付", "診察中", "会計待", "会計済"] as const;
export type SessionStatus = (typeof SESSION_STATUSES)[number];

export type Patient = {
  id: string;
  patientNumber: string;
  name: string;
  kana: string;
  birthDate: string;
  sex: "男" | "女" | "不明";
  insurance: Insurance;
  phone?: string;
  address?: string;
  note?: string;
  /** 請求から除く練習用の患者（UC-014 の A2） */
  isTest?: boolean;
  /** 血液型が確定しているか（UC-044） */
  isBloodTypeConfirmed?: boolean;
};

export type Insurance = {
  insuranceSystem: string;
  insurerNumber: string;
  number: string;
  relationship: "本人" | "家族";
  burdenRate: number;
};

/** 資格確認の状況。「未確認」と「応答なし」は結果が保存されていないことを表す。 */
export type Qualification =
  | { state: "未確認" }
  | { state: "応答なし" }
  /** 被保険者資格申立書で受け付けた。復旧したら、もう一度照会する（UC-018） */
  | { state: "資格未確認"; declaredAt: string; declaration: Declaration }
  | { state: "一致"; checkedAt: string }
  | { state: "変更あり"; checkedAt: string; checked: Insurance }
  | { state: "無効"; checkedAt: string };

/** QUALIFICATION_DECLARATION。分かっている資格の順で、請求の書き方が決まる（BR-255） */
export const KNOWN_QUALIFICATIONS = ["現在の資格", "過去の資格", "分からない"] as const;
export type Declaration = {
  known: (typeof KNOWN_QUALIFICATIONS)[number];
  /** 保険の種類 */
  kind?: string;
  insurer?: string;
  employer?: string;
  address?: string;
  phone?: string;
  /** 患者に連絡した日 */
  contactedOn?: string;
};

export type Session = {
  id: string;
  patientId: string;
  /** 診療日時。例：2027-03-09T09:24 */
  scheduledAt: string;
  visitPurpose: string;
  doctor: string;
  status: SessionStatus;
  patientMemo?: string;
  qualification: Qualification;
};

/** PATIENT_DISEASE */
export type Disease = {
  id: string;
  patientId: string;
  /** 修飾語を付けた後の名称 */
  displayName: string;
  icd10: string;
  isMain: boolean;
  isSuspected: boolean;
  scope: "外来" | "入院" | "入院・外来";
  startDate: string;
  endDate?: string;
  outcome?: (typeof OUTCOMES)[number];
  /** DPC での役割。入院患者だけが持つ */
  dpcRole?: (typeof DPC_ROLES)[number];
  /** 載せるレセプト。省くと、すべての医療保険のレセプト。ほかは「載せない」か保険の組合せの名前（BR-064） */
  receipt?: string;
  /** 入力した職員。医師が承認すると消える（UC-029 の A3） */
  proxyBy?: string;
  /** 原因となった事故（BR-367） */
  accidentId?: string;
};

export const OUTCOMES = ["治癒", "軽快", "中止", "死亡", "転医"] as const;
export const DPC_ROLES = [
  "主傷病",
  "入院の契機",
  "医療資源を最も投入",
  "医療資源を２番目に投入",
  "入院時併存症",
  "入院後発症疾患",
] as const;

export type DiseaseMaster = { name: string; icd10: string };

export type Medicine = {
  id: string;
  name: string;
  dosageForm: "内用" | "外用";
  unit: string;
  defaultDose: number;
  /** 薬価（円）。見本 */
  price: number;
  /** 一部保険外療養（OTC 類似薬）の対象かどうか */
  isOtcSimilar: boolean;
  /** 麻薬。免許番号を持つ医師だけが処方できる（BR-080） */
  isNarcotic?: boolean;
  /** 妊婦、授乳婦には使えない OTC 薬と同じ成分か（BR-256） */
  excludesPregnant?: boolean;
  excludesNursing?: boolean;
};

/** PATIENT_PREGNANCY_ANSWER。確かめるたびに 1 件ずつ足す（BR-256） */
export const PREGNANCIES = ["していない", "妊娠中", "可能性がある"] as const;
export const PREGNANCY_METHODS = ["問診票", "口頭", "母子健康手帳", "診療録"] as const;
export type PregnancyAnswer = {
  id: string;
  patientId: string;
  answeredOn: string;
  pregnancy: (typeof PREGNANCIES)[number];
  isLactating: boolean;
  method: (typeof PREGNANCY_METHODS)[number];
  by: string;
};

/** IMAGING_DEVICE。性能によって点数が変わる（BR-253） */
export const IMAGING_METHODS = ["単純撮影", "特殊撮影", "造影剤使用撮影", "乳房撮影", "透視", "CT", "MRI"] as const;
export type ImagingMethod = (typeof IMAGING_METHODS)[number];
export type ImagingDevice = {
  id: string;
  name: string;
  method: ImagingMethod;
  /** CT と MRI だけ */
  performance?: string;
  isDigital: boolean;
  /** 必要な届出の略称 */
  facilityNotation?: string;
};

/** IMAGING_OPTION。照射で選ぶ部位、方向、条件 */
export const DIAGNOSIS_CLASSES = ["頭部・胸部・腹部・脊椎", "その他"] as const;
export type ImagingOption = {
  id: string;
  kind: "部位" | "方向" | "条件";
  /** 空なら、どの撮影の方法でも使う */
  method?: ImagingMethod;
  name: string;
  /** 写真診断の区分。部位だけ */
  diagnosisClass?: (typeof DIAGNOSIS_CLASSES)[number];
  /** 同一の部位とみなすまとまり */
  partGroup?: string;
  hasLaterality?: boolean;
};

/** MEAL_ITEM */
export const MEAL_CATEGORIES = ["治療食", "主食", "副食", "経管食", "飲料"] as const;
export type MealItem = {
  id: string;
  category: (typeof MEAL_CATEGORIES)[number];
  name: string;
  /** 特別食加算の対象になる治療食か（BR-263） */
  isSpecialDiet?: boolean;
};

/** FACILITY_MEDICINE のうち血液製剤（BR-254） */
export const BLOOD_KINDS = ["赤血球・全血", "血小板", "血漿"] as const;
export type BloodProduct = {
  id: string;
  name: string;
  kind: (typeof BLOOD_KINDS)[number];
  unitsPerBag: number;
  /** 1 袋の容量と、原材料になった血液の量（mL） */
  volume: number;
  sourceVolume: number;
  /** 1 袋の薬価（円）。見本 */
  price: number;
};

/** DOSAGE_USAGE */
export type DosageUsage = { name: string; dosageForm: Medicine["dosageForm"]; isAsNeeded: boolean };

/** OTC_SIMILAR_JUDGEMENT。「―」には理由が必要（BR-087） */
export const OTC_EXEMPT_REASONS = [
  "18歳年度末まで",
  "がん",
  "指定難病・小児慢性",
  "国の公費",
  "入院時",
  "検査・処置・手術",
  "長期使用",
  "OTCにない効能",
  "妊婦・授乳婦",
] as const;
export type OtcExemptReason = (typeof OTC_EXEMPT_REASONS)[number];
export type OtcJudgement = { result: "○" } | { result: "―"; exemptReason?: OtcExemptReason };

export type RpItem = {
  medicine: Medicine;
  dose: number;
  genericSubstitution?: "変更不可" | "患者希望";
  /** 「変更不可」の理由。レセプトの摘要欄に送る（UC-034 の A4） */
  substitutionReason?: string;
  /** 院内の在庫でないとき（UC-034 の A3） */
  source?: "持参薬" | "病棟配置薬";
  comment?: string;
  /** コメントを処方箋の備考欄に印字する（BR-085） */
  printsComment?: boolean;
  otcJudgement?: OtcJudgement;
};

/** ORDER_RP。剤形、用法、日数が同じ薬の組（BR-077） */
export type Rp = {
  items: RpItem[];
  usage?: DosageUsage;
  usageNote?: string;
  /** 頓用でない内用薬の日数 */
  days?: number;
  /** 頓用の内用薬の回数 */
  repeatCount?: number;
  /** この Rp だけを、この日から中止した（UC-047 の A3） */
  stoppedFrom?: string;
};

export const PRESCRIPTION_CATEGORIES = ["定期", "臨時", "退院時"] as const;

export type Prescription = {
  kind: "処方";
  dispensing: "院内" | "院外";
  /** 入院のときだけ持つ */
  category?: (typeof PRESCRIPTION_CATEGORIES)[number];
  /** リフィルで使う回数。2 か 3（BR-084） */
  refillCount?: number;
  rps: Rp[];
};
export type LabTestOrder = {
  kind: "検体検査";
  tests: string[];
  isUrgent?: boolean;
};

/** LAB_TEST_MASTER。結果を入れるのは、子項目があれば子項目だけ（BR-241） */
export type LabTestItem = {
  name: string;
  /** オーダーの画面での分け方。LAB_TEST_GROUP */
  group: string;
  parent?: string;
  /** 結果の分類。ないものは「未分類」にまとめる（BR-242） */
  resultCategory?: string;
  unit?: string;
  /** 基準値。見本 */
  range?: Record<"男" | "女", LabTestRange>;
};
export type LabTestRange = { low?: number; high?: number };

/** LAB_TEST_RESULT。直すと前の値を revisions に残す（BR-245） */
export type LabTestResult = {
  id: string;
  orderId: string;
  patientId: string;
  /** LAB_TEST_MASTER の名称 */
  item: string;
  value: string;
  flag?: "H" | "L";
  comment?: string;
  source: "入力" | "取り込み";
  by: string;
  at: string;
  revisions: { value: string; by: string; at: string }[];
};

/** 入力の項目が表で決まるオーダー。項目は features/orders/order-forms.ts で決める */
export const DETAIL_ORDER_KINDS = ["注射", "生体検査", "照射", "リハビリ", "食事", "会計依頼", "輸血"] as const;
export type DetailOrderKind = (typeof DETAIL_ORDER_KINDS)[number];
export type DetailOrder = { kind: DetailOrderKind; values: Record<string, string> };

export const ORDER_KINDS = [
  "処方",
  "注射",
  "検体検査",
  "生体検査",
  "照射",
  "リハビリ",
  "食事",
  "会計依頼",
  "輸血",
] as const;
export type OrderKind = (typeof ORDER_KINDS)[number];

export type OrderStatus = "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済";

/** ORDER_STATUS_HISTORY */
export type OrderHistory = { status: OrderStatus; by: string; at: string; reason?: string };

export type OrderContent = Prescription | LabTestOrder | DetailOrder;
export type Order = {
  id: string;
  patientId: string;
  sessionId?: string;
  hospitalizationId?: string;
  status: OrderStatus;
  /** 日付未定のときは空 */
  startDate?: string;
  endDate?: string;
  enteredBy: string;
  /** 実施の記録があるかどうか。あれば直せない（BR-118） */
  isPerformed?: boolean;
  /** この日から中止 */
  stoppedFrom?: string;
  history: OrderHistory[];
  /** 承認か受諾を待っている変更の、変更前の内容 */
  previousContent?: OrderContent;
} & OrderContent;

/** ORDER_SET と ORDER_SET_ITEM */
export type OrderSet = {
  id: string;
  folder: string;
  name: string;
  use: "外来診療録" | "入院オーダー" | "会計" | "会計依頼";
  startDate: string;
  endDate?: string;
  record?: string;
  /** DISEASE_MASTER の名称 */
  diseases: string[];
  orders: OrderContent[];
  /** 会計のセットに入れる診療行為 */
  procedures?: { name: string; count: number }[];
  /** 改定で廃止されたコードを含む項目の名前（UC-045 の A2） */
  retiredItems: string[];
};

/** ELECTRONIC_PRESCRIPTION */
export type ElectronicPrescription = {
  id: string;
  orderId: string;
  form: "電子" | "紙（引換番号あり）" | "紙（引換番号なし）";
  exchangeNumber?: string;
  registeredAt: string;
  status: "登録済" | "失敗" | "取消済" | "再登録により無効";
};

/** 外来診療録（CLINICAL_DOCUMENT） */
export type ClinicalDocument = {
  sessionId: string;
  content: string;
  /** 貼った写真と、描いた図（FR-041） */
  images?: ChartImage[];
  /** 代行入力した職員。医師が承認するか破棄すると消える（BR-059） */
  proxyBy?: string;
  /** 代行入力の前の内容。破棄したときに戻す */
  approved?: { content: string; images?: ChartImage[] };
};
export type ChartImage = { id: string; title: string; url: string };

/** EDIT_LOCK。外来診療録を同時に直せるのは一人だけ（BR-057） */
export type EditLock = { sessionId: string; staff: string; at: string };

/** QUALIFICATION_CHECK */
export type QualificationCheck = {
  id: string;
  patientId: string;
  at: string;
  by: string;
  method: "マイナンバーカード" | "保険証番号";
  result: "一致" | "変更あり" | "無効";
};

/** CALCULATION_UNIT。点数はすべて見本 */
export type CalculationUnit = {
  id: string;
  /** 診療識別 */
  code: string;
  name: string;
  note?: string;
  points: number;
  count: number;
  /** 自動で算定したかどうか */
  isAuto: boolean;
  /** INSURANCE_COMBINATION の名前。省くと、ふだん使う保険 */
  insurance?: string;
  /** 自賠責の明細書の欄。職員が選び直したときだけ持つ */
  column?: StatementColumn;
  /** 自賠責と労災の倍率を掛ける部位（BR-214） */
  site?: "四肢" | "手";
};

/** ACCOUNTING_PROBLEM_REPORT。赤は確定できない、黄は請求に影響するおそれ、青は確認（BR-151） */
export type AccountingProblem = {
  id: string;
  severity: "赤" | "黄" | "青";
  message: string;
  isResolved: boolean;
};

/** COST_SYNC_CONFLICT。取り込みを決めていないオーダーの変更 */
export type SyncConflict = {
  id: string;
  reason: "入院の重複" | "手動入力との重複" | "取り込み後のオーダー変更";
  content: string;
  /** 取り込むと足される項目 */
  unit?: Omit<CalculationUnit, "id">;
  resolution?: "会計に取り込む" | "初期化して取り込み直す" | "取り込まない" | "変更を確認済み";
};

/** ACCOUNTING_REVISION */
export type AccountingRevision = { at: string; by: string; trigger: string; difference: number };

/** SESSION_ACCOUNTING */
export type SessionAccounting = {
  id: string;
  sessionId: string;
  status: "未確定" | "確定" | "要再確定";
  units: CalculationUnit[];
  problems: AccountingProblem[];
  conflicts: SyncConflict[];
  revisions: AccountingRevision[];
  /** 手動で書き換えた負担額（UC-059 の A1） */
  overriddenBurden?: number;
};

/** UNINSURED_CONSENT */
export type UninsuredConsent = {
  id: string;
  patientId: string;
  /** NON_INSURED_SERVICE の名称 */
  serviceName: string;
  amount: number;
  explainedAt: string;
  explainedBy: string;
  agreedOn: string;
  /** 同意書の PATIENT_FILE */
  fileId?: string;
  /** 金額か内容が変わって無効になった日 */
  revokedOn?: string;
};

/** NON_INSURED_SERVICE */
export type NonInsuredService = {
  id: string;
  name: string;
  category: string;
  /** 税込 */
  amount: number;
  taxRate: 0 | 8 | 10;
  needsConsent: boolean;
};

/** BATCH_SETTLEMENT */
export type Settlement = {
  id: string;
  patientId: string;
  startDate: string;
  endDate: string;
  total: number;
  settledAt: string;
};

export const BUNDLINGS = ["自動", "常に出来高", "入院料に包括", "算定しない"] as const;
export type Bundling = (typeof BUNDLINGS)[number];

/** コストカレンダーの 1 行。CALCULATION_UNIT と CALCULATION_DAILY_COUNT */
export type CostRow = {
  id: string;
  /** 診療識別 */
  code: string;
  name: string;
  note?: string;
  /** 1 回の点数。保険外と食事は円 */
  unitPrice: number;
  unit: "点" | "円";
  /** 日ごとの回数 */
  counts: Record<number, number>;
  bundling: Bundling;
  /** 自動で判定したときの、包括している項目 */
  bundledInto?: "入院料" | "DPC";
  isAuto: boolean;
  /** INSURANCE_COMBINATION の名前。省くと、ふだん使う保険 */
  insurance?: string;
  /** 診療科。省くと、その日の担当の診療科 */
  department?: string;
  column?: StatementColumn;
  site?: CalculationUnit["site"];
};

/** COST_CALENDAR */
export type CostCalendar = {
  id: string;
  hospitalizationId: string;
  /** 例：2027-03 */
  month: string;
  isLocked: boolean;
  /** 取り込みが済んだ日 */
  syncedUntil: string;
  rows: CostRow[];
  problems: (AccountingProblem & { day?: number })[];
  conflicts: (SyncConflict & { row?: Omit<CostRow, "id"> })[];
  revisions: AccountingRevision[];
};

/** PARTIAL_UNINSURED_CHARGE */
export type SpecialCharge = { kind: "一部保険外療養" | "長期収載品"; amount: number; tax: number };

/** PAYMENT。取り消しはマイナスの領収として足す */
export type Payment = {
  id: string;
  method: string;
  amount: number;
  paidAt: string;
  /** マイナスの領収で打ち消した */
  isCancelled?: boolean;
};

/** INVOICE */
export type Invoice = {
  id: string;
  patientId: string;
  scope: "外来" | "入院";
  /** 何の請求か。例：27/03/09 内科 */
  label: string;
  sessionId?: string;
  costCalendarId?: string;
  /** 自賠責の差額を患者に請求したとき、元の明細書（BR-341） */
  statementId?: string;
  billedOn: string;
  totalPoints: number;
  insuredAmount: number;
  mealAmount: number;
  uninsuredAmount: number;
  specialCharges: SpecialCharge[];
  discount: number;
  status: "確定済" | "請求後変更" | "取消済";
  /** 以後の回収・返金をしない */
  isClosed: boolean;
  payments: Payment[];
  /** 一括精算の番号。入っている間は変えられない（BR-172） */
  settlementId?: string;
};

/** WARD */
export type Ward = { id: string; name: string; type: string; isDpc: boolean };
/** ROOM */
export type Room = {
  id: string;
  wardId: string;
  name: string;
  beds: number;
  extraCharge: number;
  /** 病室の備考（UC-077 の A3） */
  memo?: string;
};

/** HOSPITALIZATION_LOCATION と HOSPITALIZATION_DEPARTMENT の予定と実績 */
export type Move = {
  id: string;
  kind: "転棟・転室" | "転科";
  on: string;
  roomId?: string;
  bed?: number;
  department?: string;
  doctor?: string;
  isCompleted: boolean;
  /** 完了する前にいた所。過去の日の状況を出すのに使う */
  from?: { roomId?: string; bed?: number; department: string };
};

/** OUTSIDE_VISIT */
export type OutsideVisit = {
  id: string;
  visitedOn: string;
  institution: string;
  institutionCode: string;
  department: string;
  reason: string;
  /** 入院料の減算の割合（%） */
  reductionRate: number;
  billing: "他院が請求" | "当院が請求し合議";
};

/** HOSPITALIZATION */
export type Hospitalization = {
  id: string;
  patientId: string;
  status: "入院予定" | "入院中" | "退院予定" | "退院済";
  admittedOn?: string;
  dischargedOn?: string;
  /** 入院起算日 */
  countedFrom?: string;
  roomId?: string;
  bed?: number;
  department: string;
  doctor: string;
  admittedFrom?: string;
  isEmergency?: boolean;
  dischargedTo?: string;
  moves: Move[];
  outsideVisits: OutsideVisit[];
};

/** PATIENT_ALLERGY */
export const ALLERGY_KINDS = ["薬剤", "食品", "その他"] as const;
export type AllergyKind = (typeof ALLERGY_KINDS)[number];
export type Allergy = {
  id: string;
  patientId: string;
  kind: AllergyKind;
  substance: string;
  startDate: string;
  endDate?: string;
};
/** PATIENT_ALLERGY_CONFIRMATION */
export type AllergyConfirmation = {
  id: string;
  patientId: string;
  kind: AllergyKind;
  type: "確認" | "変更";
  by: string;
  at: string;
  cancelledAt?: string;
};
/** PATIENT_INFECTION */
export type Infection = {
  id: string;
  patientId: string;
  name: string;
  isSuspected: boolean;
  isDisclosed: boolean;
  startDate: string;
  endDate?: string;
};

/** CLINICAL_DOCUMENT のうち、外来診療録でないもの */
export type InpatientRecord = {
  id: string;
  patientId: string;
  /** CLINICAL_DOCUMENT_TYPE の名称 */
  type: string;
  author: string;
  at: string;
  content: string;
  status: "未承認" | "承認済" | "削除済";
  /** CLINICAL_DOCUMENT_REVISION */
  revisions: { by: string; at: string; content: string }[];
};

/** NURSING_PLAN */
export type NursingPlan = {
  id: string;
  patientId: string;
  problem: string;
  content: string;
  startedAt: string;
  endedAt?: string;
  endReason?: string;
};

/** REHABILITATION_RECORD */
export type RehabilitationRecord = {
  id: string;
  orderId: string;
  patientId: string;
  therapist: string;
  startedAt: string;
  endedAt: string;
  units: number;
  content: string;
  isDeleted: boolean;
};

/** MEASUREMENT_ITEM */
export type MeasurementItem = {
  id: string;
  /** MEASUREMENT_CATEGORY の名称 */
  category: string;
  name: string;
  inputType: "文字" | "数字" | "単一選択" | "合計";
  unit?: string;
  digits?: number;
  /** 成人の正常範囲。見本 */
  normalRange?: [low: number, high: number];
  options?: { label: string; score: number }[];
  /** 測定器が数字を出さないときの「Hi」「Lo」も入れられる（BR-251） */
  allowsHiLo?: boolean;
  isRetired?: boolean;
};
/** MEASUREMENT_RECORD と MEASUREMENT_VALUE */
export type MeasurementRecord = {
  id: string;
  patientId: string;
  category: string;
  at: string;
  by: string;
  /** 項目の id ごとの値 */
  values: Record<string, string>;
  /** 項目の id ごとの一言 */
  memos?: Record<string, string>;
  note?: string;
  isDeleted?: boolean;
  /** MEASUREMENT_RECORD_REVISION。直す前の内容と、直した人（BR-235） */
  revisions?: { at: string; values: Record<string, string>; note?: string; editedBy: string; editedAt: string }[];
};

/** TASK と ADMINISTRATION_RECORD */
export type AdministrationTask = {
  id: string;
  orderId: string;
  patientId: string;
  scheduledAt: string;
  status: "未投与" | "予定日超過" | "実施済" | "スキップ";
  by?: string;
  performedAt?: string;
  /** 三点認証を経たか */
  isVerified?: boolean;
  note?: string;
};

/** ADMINISTRATION_RECORD。取り消した記録も残す（BR-238） */
export type AdministrationEvent = {
  id: string;
  orderId: string;
  /** 予定の日時 */
  scheduledAt: string;
  action: "実施" | "スキップ" | "取消";
  by: string;
  /** 実施した日時。スキップと取消は、記録した日時 */
  at: string;
  note?: string;
};

/** NURSING_NEED_ASSESSMENT */
export type NursingNeedAssessment = {
  id: string;
  hospitalizationId: string;
  date: string;
  /** B の項目ごとの点 */
  bScores: Record<string, number>;
  aScore: number;
  cScore: number;
  exemptReason?: "15歳未満" | "産科" | "短期滞在手術" | "その他";
  by?: string;
};

/** PATIENT_FILE */
export type PatientFile = {
  id: string;
  patientId: string;
  folder: string;
  title: string;
  note?: string;
  fileName: string;
  mimeType: string;
  uploadedAt: string;
  /** 画面の中だけで使う場所。閉じると消える */
  url?: string;
};

/** 「個人」タブの、保険から過去の入院までの登録。項目は features/patient/profile-forms.ts で決める */
export type ProfileEntry = { id: string; patientId: string; kind: string; values: Record<string, string> };

/** STAFF.occupation の 29 種類（BR-005） */
export const OCCUPATIONS = [
  "医師",
  "歯科医師",
  "看護師",
  "准看護師",
  "助産師",
  "保健師",
  "看護助手",
  "薬剤師",
  "理学療法士",
  "作業療法士",
  "言語聴覚士",
  "視能訓練士",
  "診療放射線技師",
  "臨床検査技師",
  "臨床工学技士",
  "救急救命士",
  "管理栄養士",
  "栄養士",
  "公認心理師・臨床心理士",
  "精神保健福祉士",
  "社会福祉士",
  "介護福祉士",
  "歯科衛生士",
  "医療事務",
  "医師事務作業補助者",
  "診療情報管理士",
  "一般事務",
  "システム管理者",
  "その他",
] as const;

/** STAFF と STAFF_PERMISSION */
export const PERMISSIONS = ["職員の招待", "定期処方締切の設定", "マスター編集"] as const;
export type StaffMember = {
  id: string;
  name: string;
  kana: string;
  role: "医師" | "職員";
  jobType: string;
  /** 麻薬施用者免許番号。医師だけが持つ */
  narcoticLicense?: string;
  email: string;
  permissions: (typeof PERMISSIONS)[number][];
  joinedOn: string;
  leftOn?: string;
};

/** DPC_CLASSIFICATION。点数は見本 */
export type DpcClassification = {
  code: string;
  name: string;
  /** 対応する ICD-10 の先頭 */
  icd10: string;
  /** 入院日Ⅰ、Ⅱ、Ⅲ */
  days: [number, number, number];
  /** 期間ごとの 1 日あたりの点数 */
  points: [number, number, number];
};

/** DPC_CODING */
export type DpcCoding = {
  id: string;
  hospitalizationId: string;
  code: string;
  status: "暫定" | "確定";
  /** 出来高に切り替える理由 */
  feeForServiceReason?: string;
  by: string;
  at: string;
};

export const PAYERS = ["社会保険", "国民健康保険", "労災"] as const;
export type Payer = (typeof PAYERS)[number];

/** ACCIDENT_INSURANCE_MONTH */
export type AccidentMonth = {
  outcome: string;
  startDate: string;
  endDate: string;
  actualDays: number;
  type: string;
  billingCount: number;
};

/** RECEIPT */
export type Claim = {
  id: string;
  patientId: string;
  scope: "外来" | "入院";
  /** 診療月 */
  month: string;
  /** 実際に請求する月 */
  billingMonth: string;
  payer: Payer;
  insurance: string;
  status: "通常" | "請求保留" | "システム保留" | "保留解除";
  actualDays: number;
  totalPoints: number;
  accident?: AccidentMonth;
  /** 労働基準監督署。労災だけが持つ */
  office?: string;
};

/** RECEIPT_REMARKS_COLUMN、SYMPTOM_DESCRIPTION、RECEIPT_SPECIAL_NOTE */
export type ClaimNote = {
  id: string;
  patientId: string;
  kind: "摘要欄" | "症状詳記" | "特記事項";
  scope: "外来" | "入院";
  category?: string;
  content: string;
  /** 載せるレセプト。省くと、すべて（BR-201） */
  receipt?: string;
  startMonth: string;
  endMonth?: string;
};

/** UKE_FILE */
export type UkeFile = {
  id: string;
  billingMonth: string;
  payer: Payer;
  purpose: "請求用" | "点検用";
  range: "入外両方" | "入院のみ" | "外来のみ";
  office?: string;
  fileName: string;
  createdAt: string;
  claimIds: string[];
  result?: "受理" | "受付でエラー";
};

/** RETURN_FILE と RETURN_REASON */
export type ReturnFile = {
  id: string;
  type: "原審査（HEN）" | "再審査（SAH）";
  month: string;
  payer: Payer;
  fileName: string;
  uploadedAt: string;
  exportedAt?: string;
  resubmittedAt?: string;
  reasons: {
    id: string;
    patientId: string;
    scope: "外来" | "入院";
    reason: string;
    isFixed: boolean;
    /** 再請求せず、月遅れで新しく請求する */
    isDropped?: boolean;
  }[];
};

/** REVIEW_ADJUSTMENT と REASSESSMENT_REQUEST */
export type ReviewAdjustment = {
  id: string;
  /** REVIEW_NOTICE の種類 */
  noticeType: "増減点連絡書" | "資格確認結果連絡書";
  month: string;
  payer: Payer;
  /** 対応するレセプトが見つからないときは空 */
  patientId?: string;
  item: string;
  points: number;
  reasonCode: string;
  reason: string;
  doctor: string;
  newInsurer?: string;
  response: "未処理" | "受け入れ" | "再審査" | "修正して再請求";
  application?: {
    status: "作成中" | "申出中" | "結果済";
    argument: string;
    appliedOn?: string;
    result?: "復活" | "原審どおり" | "取下げ済";
  };
};

/** DEPARTMENT_RECEPTION */
export type DepartmentReception = {
  id: string;
  orderId: string;
  status: "受付済" | "実施済" | "取消";
  receivedAt: string;
  receivedBy: string;
  performedAt?: string;
  performedBy?: string;
};

/** FACILITY_STANDARD、FACILITY_CRITERION_RESULT、FACILITY_TASK */
export type FacilityStandard = {
  id: string;
  name: string;
  shortName: string;
  form: string;
  status: "準備中" | "審査中" | "受理" | "停止中" | "辞退";
  submittedOn?: string;
  receptionNumber?: string;
  receivedOn?: string;
  startDate?: string;
  /** 満たすべき実績 */
  criterion?: {
    name: string;
    unit: string;
    threshold: number;
    comparison: "以上" | "以下";
    value: number;
    period: string;
    /** 一時的な変動が認められる条件かどうか（BR-140） */
    allowsVariation: boolean;
    /** 基準を外れてから何か月目か */
    monthsOutside: number;
  };
  response?: "経過観察" | "改善" | "変更届";
  tasks: { id: string; name: string; dueOn: string; graceUntil?: string; isDone: boolean }[];
  /** 補正か不受理の理由 */
  returnedReason?: string;
};

/** NURSING_SHIFT_RECORD を、1 人 1 か月にまとめたもの */
export type ShiftSummary = {
  id: string;
  name: string;
  jobType: "看護師" | "准看護師" | "看護補助者";
  dayHours: number;
  nightHours: number;
  /** 算入できない時間（BR-135） */
  excludedHours: number;
  excludedReason?: string;
  isNightOnly: boolean;
};

/** WARD_STAFFING_REPORT */
export type StaffingReport = {
  id: string;
  wardId: string;
  month: string;
  /** 直近 1 年間の 1 日平均の入院患者数 */
  averagePatients: number;
  /** 届け出ている配置。10 なら 10 対 1 */
  ratio: number;
  shifts: ShiftSummary[];
  status: "未確定" | "確定";
};

/** 設定で登録するマスターの 1 行。項目は features/settings で決める */
export type MasterRow = { id: string; values: Record<string, string> };

/** SCORE_TABLE_REVISION と、そこに取り込んだファイル */
export type ScoreTableRevision = {
  id: string;
  name: string;
  effectiveOn: string;
  status: "準備中" | "確定";
  finalizedAt?: string;
  imports: {
    id: string;
    kind: string;
    fileName: string;
    importedAt: string;
    added: number;
    changed: number;
    removed: number;
    /** 前の版との差分の見本 */
    differences: { name: string; before: string; after: string }[];
    issues: { code: string; reason: string }[];
  }[];
  /** 公式の計算例との照合 */
  examples: { id: string; name: string; expected: number; actual: number; rule: string }[];
  coefficients?: Record<string, string>;
};

/** REGULAR_PRESCRIPTION_SCHEDULE と、展開した処方日 */
export type PrescriptionSchedule = {
  id: string;
  name: string;
  wardIds: string[];
  cycle: 7 | 14;
  weekday: string;
  deadlineDays: number;
  deadlineTime: string;
  startDate: string;
  /** 祝日などに合わせて、手で変えた日 */
  dates: { on: string; deadline: string; isManual: boolean }[];
};
