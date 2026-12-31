// 自賠責（交通事故）の画面で使う形。名前と値は、自賠責の補足文書のエンティティモデルに合わせる。
// バックエンドの操作ができたら、GraphQL の型から作る。

export const COUNTERPARTS = ["保険あり", "保険なし", "逃げた", "相手がいない", "不明"] as const;
export const WORK_RELATIONS = ["どちらでもない", "仕事中", "通勤中", "不明"] as const;
export const SITUATIONS = ["歩行中", "自転車", "運転中", "同乗中", "その他"] as const;
export const POLICE_REPORTS = ["人身事故", "物損事故", "届出なし", "不明"] as const;
/** 治療の終わり方。「治療中」に戻ることはない */
export const ENDINGS = ["治癒", "症状固定", "転医", "中止", "死亡"] as const;

/** PATIENT_TRAFFIC_ACCIDENT。加害者の氏名と住所は持たない（BR-314） */
export type Accident = {
  id: string;
  patientId: string;
  accidentDate: string;
  accidentTime?: string;
  place?: string;
  situation?: (typeof SITUATIONS)[number];
  counterpart: (typeof COUNTERPARTS)[number];
  workRelation: (typeof WORK_RELATIONS)[number];
  policeReport: (typeof POLICE_REPORTS)[number];
  injuredSite?: string;
  firstVisitOn: string;
  previousInstitution?: string;
  previousFirstVisitOn?: string;
  status: "治療中" | (typeof ENDINGS)[number];
  endedOn?: string;
  endedBy?: string;
  /** 終わりの日を直した理由（BR-360） */
  endChangedReason?: string;
  memo?: string;
};

/** AUTO_INSURER */
export type AutoInsurer = { id: string; name: string; department?: string; address?: string; phone?: string };

export const INSURER_ROLES = ["相手の任意保険", "相手の自賠責", "患者の人身傷害保険"] as const;
/** TRAFFIC_ACCIDENT_INSURER */
export type AccidentInsurer = {
  id: string;
  accidentId: string;
  insurerId: string;
  role: (typeof INSURER_ROLES)[number];
  policyNumber?: string;
  claimNumber?: string;
  contactPerson?: string;
  contactPhone?: string;
};

export const PAYMENT_METHODS = ["確認中", "一括対応", "窓口で全額", "健康保険", "労災"] as const;
export type PaymentMethod = (typeof PAYMENT_METHODS)[number];
export const END_REASONS = ["保険会社がやめた", "患者が希望した", "登録を間違えた", "その他"] as const;
/** ACCIDENT_PAYMENT_ROUTE。支払方法は、事故の中の期間ごとに持つ（BR-316） */
export type PaymentRoute = {
  id: string;
  accidentId: string;
  method: PaymentMethod;
  /** 支払う保険会社（TRAFFIC_ACCIDENT_INSURER） */
  accidentInsurerId?: string;
  startDate: string;
  endDate?: string;
  /** 保険会社が認めた傷病と部位 */
  coveredRange?: string;
  /** 健康保険の一部負担金を払う人 */
  copaymentPayer?: "患者" | "保険会社";
  /** 第三者行為による傷病届 */
  illnessReport?: "未提出" | "提出済";
  illnessReportOn?: string;
  /** 途中で止まることがあると説明した日（BR-318） */
  explainedOn?: string;
  explainedBy?: string;
  endReason?: "決定" | "治療が終わった" | (typeof END_REASONS)[number];
  endNote?: string;
};

export const CONSENT_ITEMS = ["診断書", "診療報酬明細書", "後遺障害診断書", "画像", "照会への回答"] as const;
export type ConsentItem = (typeof CONSENT_ITEMS)[number];
export const SIGNERS = ["本人", "家族", "法定代理人"] as const;
/** ACCIDENT_DISCLOSURE_CONSENT。渡す相手と内容ごとに持つ（BR-319） */
export type DisclosureConsent = {
  id: string;
  accidentId: string;
  accidentInsurerId: string;
  items: ConsentItem[];
  consentedOn: string;
  signer: (typeof SIGNERS)[number];
  explainedBy: string;
  revokedOn?: string;
};

export const CONTACT_KINDS = [
  "一括対応の開始",
  "一括対応の終了",
  "治療の照会",
  "減額の申し入れ",
  "入金の問い合わせ",
  "その他",
] as const;
/** INSURER_CONTACT */
export type InsurerContact = {
  id: string;
  accidentId: string;
  accidentInsurerId?: string;
  direction: "受けた" | "かけた";
  kind: (typeof CONTACT_KINDS)[number];
  content: string;
  contactedAt: string;
  by: string;
};

export const CERTIFICATE_OUTCOMES = ["継続", "治癒", "転医", "中止", "死亡"] as const;
/** ACCIDENT_CERTIFICATE と ACCIDENT_CERTIFICATE_DISEASE。確定したときの内容をそのまま残す（BR-333） */
export type AccidentCertificate = {
  id: string;
  accidentId: string;
  version: number;
  periodStart: string;
  periodEnd: string;
  treatmentStartedOn: string;
  diseases: { name: string; startedOn: string }[];
  course: string;
  findings?: string;
  initialConsciousness: string;
  preExisting: string;
  residualDisability: "なし" | "あり" | "未定";
  inpatientDays: number;
  outpatientDays: number;
  fixation?: string;
  attendantReason?: string;
  outcome: (typeof CERTIFICATE_OUTCOMES)[number];
  healedOn?: string;
  doctor: string;
  status: "下書き" | "確定" | "差し替え済";
  confirmedAt?: string;
};

export const FINDING_KINDS = [
  "関節の可動域",
  "短縮",
  "変形",
  "欠損",
  "傷あと",
  "神経と精神",
  "視力",
  "聴力",
  "その他",
] as const;
/** RESIDUAL_DISABILITY_FINDING */
export type DisabilityFinding = {
  kind: (typeof FINDING_KINDS)[number];
  site: string;
  movement?: string;
  passiveRight?: string;
  passiveLeft?: string;
  activeRight?: string;
  activeLeft?: string;
  description?: string;
};
/** RESIDUAL_DISABILITY_CERTIFICATE */
export type DisabilityCertificate = {
  id: string;
  accidentId: string;
  version: number;
  symptomFixedOn: string;
  occupation?: string;
  diseaseNames: string;
  inpatientDays: number;
  outpatientDays: number;
  preExisting: string;
  subjectiveSymptoms: string;
  objectiveFindings: string;
  prospect: string;
  findings: DisabilityFinding[];
  doctor: string;
  status: AccidentCertificate["status"];
  confirmedAt?: string;
  handedOn?: string;
  handedTo?: "患者" | "保険会社";
};

export const STATEMENT_COLUMNS = ["技術", "薬剤等", "診察", "その他", "食事"] as const;
export type StatementColumn = (typeof STATEMENT_COLUMNS)[number];
/** ACCIDENT_STATEMENT_LINE。点数と金額のどちらか一方だけを持つ */
export type StatementLine = {
  /** 診療識別。文書料は空 */
  code: string;
  column: StatementColumn | "文書料";
  name: string;
  points?: number;
  /** 食事と室料は加算率を掛けた後の額、診察は掛ける前の額 */
  amount?: number;
  count: number;
  remark?: string;
};

/** 明細書の計算欄。A～D は端数を処理する前の額（1/1000 円の整数） */
export type StatementTotals = {
  technicalPoints: number;
  medicinePoints: number;
  /** 診察の金額の合計。加算率を掛ける前 */
  examinationAmount: number;
  technical: number;
  medicine: number;
  examination: number;
  other: number;
  /** 1 円未満を、合計で 1 回だけ四捨五入した額（BR-323） */
  total: number;
};

/** 計算に使った単価と加算率 */
export type StatementRates = { technicalPrice: number; medicinePrice: number; ratePercent: number };

/** 足りないときの扱い（BR-341）と、多く入ったときの扱い（BR-345） */
export const SHORTFALL_HANDLINGS = ["再請求する", "応じる", "患者に請求する"] as const;
export const OVERPAID_HANDLINGS = ["次の請求に回す", "保険会社に返す"] as const;
export type ShortfallHandling = (typeof SHORTFALL_HANDLINGS)[number] | (typeof OVERPAID_HANDLINGS)[number];
/** ACCIDENT_STATEMENT */
export type Statement = {
  id: string;
  accidentId: string;
  routeId: string;
  purpose: "一括対応の請求" | "患者に交付" | "委任による請求" | "一部負担金の請求" | "第三者行為の写し";
  /** 送り先（TRAFFIC_ACCIDENT_INSURER）。患者に交付するときは空 */
  accidentInsurerId?: string;
  version: number;
  scope: "外来" | "入院";
  periodStart: string;
  periodEnd: string;
  actualDays: number;
  certificateId?: string;
  rates: StatementRates;
  lines: StatementLine[];
  totals: StatementTotals;
  /** 相手に請求する額 */
  billedAmount: number;
  status: "確定" | "送付済" | "交付済" | "一部入金" | "入金済" | "取消済";
  /** 確定した後に会計が変わった（請求後変更） */
  needsRevision?: boolean;
  sentOn?: string;
  dueOn?: string;
  shortfallHandling?: ShortfallHandling;
  shortfallReason?: string;
};

/** INSURER_PAYMENT と INSURER_PAYMENT_ALLOCATION */
export type InsurerPayment = {
  id: string;
  insurerId: string;
  paidOn: string;
  amount: number;
  transferName?: string;
  allocations: { statementId: string; amount: number }[];
  isCanceled?: boolean;
  by: string;
};

/** ACCIDENT_FEE_ITEM。健康保険の点数表にない金額と点数 */
export type AccidentFeeItem = {
  id: string;
  name: string;
  appliesTo: "労災" | "自賠責" | "両方";
  /** 金額には 1 点の単価を掛けない（BR-301） */
  valueType: "金額" | "点数";
  value: number;
  isUpperLimit?: boolean;
  column?: StatementColumn;
  usesRate: boolean;
  code: string;
  /** 代わりに算定する、健康保険の区分番号（BR-302） */
  replaces?: string;
  maxDays?: number;
  basis: string;
  startDate: string;
  endDate?: string;
};

export const STANDARD_METHODS = ["自賠責の基準", "自院の単価"] as const;
/** AUTO_LIABILITY_STANDARD。同じ日に使う基準は一つだけ（BR-305） */
export type LiabilityStandard = StatementRates & {
  id: string;
  method: (typeof STANDARD_METHODS)[number];
  /** 文書料。NON_INSURED_SERVICE の名称 */
  certificateFee: string;
  statementFee: string;
  disabilityFee: string;
  startDate: string;
  endDate?: string;
};

/** AUTO_LIABILITY_ITEM_CLASS。初期値（BR-308）と違う項目だけを持つ */
export type ColumnException = { id: string; name: string; column: StatementColumn; note?: string };
