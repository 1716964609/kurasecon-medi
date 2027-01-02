/* eslint-disable */
import type { DocumentTypeDecoration } from '@graphql-typed-document-node/core';
/** Internal type. DO NOT USE DIRECTLY. */
type Exact<T extends { [key: string]: unknown }> = { [K in keyof T]: T[K] };
/** Internal type. DO NOT USE DIRECTLY. */
export type Incremental<T> = T | { [P in keyof T]?: P extends ' $fragmentName' | '__typename' ? T[P] : never };
/** すでに受理されている届出 */
export type AcceptedStandardInput = {
  acceptanceNumber: string;
  acceptedOn: string;
  /** BR-143：この届出で算定できる、同じグループのほかの区分の略称 */
  coveredNotations?: Array<string> | null | undefined;
  name: string;
  notation?: string | null | undefined;
  /** 看護必要度の評価票の種類 */
  nursingNeedType?: "Ⅰ" | "Ⅱ" | null | undefined;
  /** 看護配置の区分。7 対 1 なら 7 */
  nursingRatio?: number | null | undefined;
  transitionalUntil?: string | null | undefined;
  validFrom: string;
  validTo?: string | null | undefined;
  wardId?: number | null | undefined;
};

/** 自賠責の診断書の内容。下書きでは、書きかけでもよい */
export type AccidentCertificateInput = {
  attendantFrom?: string | null | undefined;
  attendantReason?: string | null | undefined;
  attendantTo?: string | null | undefined;
  /** 症状の経過、治療の内容、今後の見通し */
  course?: string | null | undefined;
  /** 確定する医師。医師が自分で書くときは省く（BR-332） */
  doctorId?: number | null | undefined;
  findings?: string | null | undefined;
  fixationFrom?: string | null | undefined;
  fixationKind?: string | null | undefined;
  fixationTo?: string | null | undefined;
  /** 治癒した日、または治癒の見込みの日 */
  healedOn?: string | null | undefined;
  initialConsciousness?: string | null | undefined;
  inpatientDays: number;
  inpatientFrom?: string | null | undefined;
  inpatientTo?: string | null | undefined;
  outcome: "治癒" | "継続" | "転医" | "中止" | "死亡";
  outpatientActualDays: number;
  outpatientFrom?: string | null | undefined;
  outpatientTo?: string | null | undefined;
  /** 載せる傷病名。事故にひも付いたものを、載せる順に並べる（BR-367） */
  patientDiseaseIds: Array<number>;
  periodEnd: string;
  /** 診療月の中の期間。治癒が近いときだけ、続いた 2 か月（BR-330） */
  periodStart: string;
  preExisting?: string | null | undefined;
  residualDisability?: "なし" | "あり" | "未定" | null | undefined;
  treatmentStartedOn: string;
};

export type AccidentFeeItemInput = {
  appliesTo: "労災" | "自賠責" | "両方";
  basis: string;
  /** 診療識別（2 桁） */
  categoryCode: string;
  code: string;
  isUpperLimit?: boolean | null | undefined;
  maxDays?: number | null | undefined;
  maxTimes?: number | null | undefined;
  name: string;
  /** 代わりに算定する、健康保険の区分番号。食事では「食事（Ⅰ）」「特別食」などの種類（BR-302） */
  replacesSectionCode?: string | null | undefined;
  /** 労災だけの項目では省ける */
  statementColumn?: "技術" | "薬剤等" | "診察" | "その他" | "食事" | null | undefined;
  usesTechnicalRate?: boolean | null | undefined;
  /** 登録するときの適用開始日。変えるときは effectiveFrom を使う */
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
  /** 金額（円）または点数。上限のある項目では上限 */
  value: string;
  valueType: "金額" | "点数";
};

export type AccidentInsuranceInput = {
  accidentType?: "業務災害" | "通勤災害" | null | undefined;
  businessAddress?: string | null | undefined;
  businessName?: string | null | undefined;
  injuredOn?: string | null | undefined;
  kind: "短期給付" | "その他（UKE を出力しない）";
  /** まだ届いていなければ空のままでよい（A1） */
  laborInsuranceNumber?: string | null | undefined;
  laborOffice?: string | null | undefined;
  memo?: string | null | undefined;
};

export type AccidentInsurerInput = {
  autoInsurerId: number;
  /** 事故の受付番号 */
  claimNumber?: string | null | undefined;
  contactPerson?: string | null | undefined;
  contactPhone?: string | null | undefined;
  /** 証券番号または証明書番号 */
  policyNumber?: string | null | undefined;
  role: "相手の任意保険" | "相手の自賠責" | "患者の人身傷害保険";
};

export type AccidentMonthInput = {
  /** 省けば、会計の内容から数える */
  actualDays?: number | null | undefined;
  claimCount: number;
  newOrContinued: "初診" | "転医始診" | "継続" | "再発";
  outcome: "治ゆ" | "継続" | "転医" | "中止" | "死亡";
  periodEnd: string;
  periodStart: string;
  /** 外来と入院で内容が違うときは、分けて登録する */
  scope?: "入外共通" | "外来" | "入院" | null | undefined;
  yearMonth: string;
};

/** 作る明細書。期間は、accidentMonths か insurerClaims が返したものを、そのまま渡す */
export type AccidentStatementInput = {
  /** 患者の委任状。患者ファイルに保存したもの。mandatedInsurerId と一緒に渡す。作り直すときに省けば、前の版と同じもの */
  mandateFileId?: number | null | undefined;
  /** 患者が受け取りを病院に任せたとき、請求する相手の自賠責の会社（UC-086 A3）。支払方法が「窓口で全額」のときだけ */
  mandatedInsurerId?: number | null | undefined;
  /** 支払方法の期間 */
  paymentRouteId: number;
  periodEnd: string;
  /** 対象の期間。続いた 2 か月をまとめるのは、診断書も 2 か月分のときだけ（BR-335） */
  periodStart: string;
  /** 健康保険で診療した事故の分の明細書を求めた保険会社（UC-087 手順 7）。保険会社が一部負担金を払うときは要らない */
  recipientInsurerId?: number | null | undefined;
  /** 作り直すとき、置き換える版。確定すると、その版は「取消済」になる（BR-339） */
  replacesId?: number | null | undefined;
  scope: "外来" | "入院";
};

/** 実施した処置、指導、器材など。開始日が実施日になる */
export type AccountingRequestInput = {
  items: Array<AccountingRequestItemInput>;
};

/** 実施した項目。診療行為、医薬品、器材、保険外診療のうち、一つだけを入れる */
export type AccountingRequestItemInput = {
  equipmentCode?: string | null | undefined;
  facilityMedicineId?: number | null | undefined;
  /** 国のマスターのコード。セットで使う */
  medicineCode?: string | null | undefined;
  /** 実施した時間（分）。麻酔などの、時間で増える加算を計算する。麻酔の区分を途中で変えたら、区分ごとに 1 項目ずつ入れる（BR-528） */
  minutes?: number | null | undefined;
  nonInsuredServiceId?: number | null | undefined;
  /** 補足 */
  note?: string | null | undefined;
  procedureCode?: string | null | undefined;
  quantity?: string | null | undefined;
  /** 区分番号（例：J000）。診療行為のコードの代わりに入れると、values で項目を選ぶ。決まらなければ、会計の画面で選ぶように知らせる（BR-527） */
  sectionCode?: string | null | undefined;
  /** 項目を選ぶための値。名前と選べる値は procedureChoices で分かる */
  values?: Array<ChoiceValueInput> | null | undefined;
};

export type AllergyInput = {
  category: "薬剤" | "食品" | "その他";
  endedOn?: string | null | undefined;
  /** 施設薬剤から選んだときの医薬品コード。種類が「薬剤」のときだけ入れる */
  medicineCode?: string | null | undefined;
  /** 原因の物質。候補から選ぶか、自由に書く */
  name: string;
  startedOn: string;
};

export type AutoInsurerInput = {
  address?: string | null | undefined;
  /** 送付先の部署 */
  department?: string | null | undefined;
  name: string;
  phoneNumber?: string | null | undefined;
  postalCode?: string | null | undefined;
  /** 使わなくなった日。この日までは選べる */
  validTo?: string | null | undefined;
};

export type AutoLiabilityStandardInput = {
  /** 診断書料。保険外診療マスターの番号 */
  certificateServiceId: number;
  /** 薬剤等の 1 点の単価。「自院の単価」だけで入れる */
  medicineUnitPrice?: string | null | undefined;
  method: "自賠責の基準" | "自院の単価";
  /** 後遺障害診断書料 */
  residualCertificateServiceId?: number | null | undefined;
  /** 明細書料 */
  statementServiceId?: number | null | undefined;
  /** 技術と診察の加算率（%）。「自賠責の基準」だけで入れる（BR-306） */
  technicalRatePercent?: number | null | undefined;
  /** 技術の 1 点の単価。「自院の単価」だけで入れる */
  technicalUnitPrice?: string | null | undefined;
};

export type BurdenExemptionInput = {
  kind: "減額" | "免除" | "支払猶予";
  validFrom: string;
  validTo?: string | null | undefined;
};

export type BurdenRuleInput = {
  benefitLimit?: string | null | undefined;
  burdenDenominator?: number | null | undefined;
  burdenNumerator?: number | null | undefined;
  burdenRate?: number | null | undefined;
  calculationType: "負担なし" | "月上限" | "日上限" | "初診時のみ" | "月初回のみ" | "定率と上限" | "医療費の分数";
  claimRounding: "10円未満四捨五入" | "1円未満四捨五入" | "なし";
  counterRounding: "10円未満四捨五入" | "1円未満四捨五入" | "なし";
  dailyLimit?: string | null | undefined;
  incomeCategory?: string | null | undefined;
  monthlyDaysLimit?: number | null | undefined;
  monthlyLimit?: string | null | undefined;
  scope: "外来" | "入院" | "入外通算";
  timeCondition?: "常に" | "時間内のみ" | "時間外のみ" | null | undefined;
};

export type CalculationInquiryInput = {
  doctorId: number;
  dueOn: string;
  /** もう一度聞くときの、前の依頼。返事待ちなら取消、返事ありなら完了にする */
  previousInquiryId?: number | null | undefined;
  /** 問題の報告。もう一度聞くときは空 */
  problemReportId?: number | null | undefined;
  /** 質問の文。「その他」では必須 */
  question?: string | null | undefined;
  questionType: "行ったかどうか" | "診断したものがあるか" | "記録のどこにあるか" | "その他";
};

/** 会計に足す項目。診療行為、医薬品、器材、コメント、保険外診療、労災と自賠責だけの項目のうち、一つだけを入れる */
export type CalculationItemInput = {
  /** 労災と自賠責だけの項目の番号（UC-078） */
  accidentFeeCode?: string | null | undefined;
  commentCode?: string | null | undefined;
  /** コメントに記入する値 */
  commentValue?: string | null | undefined;
  equipmentCode?: string | null | undefined;
  medicineCode?: string | null | undefined;
  nonInsuredServiceId?: number | null | undefined;
  procedureCode?: string | null | undefined;
  quantity?: string | null | undefined;
  /** 労災と自賠責だけの項目のうち、上限のあるものの、実際の 1 回の額 */
  unitPrice?: string | null | undefined;
};

export type CalculationRuleInput = {
  ageFrom?: number | null | undefined;
  ageTo?: number | null | undefined;
  countScope?: "外来のみ" | "入院のみ" | "入外通算" | "診療科ごと" | "紹介先ごと" | null | undefined;
  maxCount?: number | null | undefined;
  maxDays?: number | null | undefined;
  needsDocument?: boolean | null | undefined;
  needsRecord?: boolean | null | undefined;
  note?: string | null | undefined;
  /** 対象の行為のコード */
  procedureCode: string;
  ratePercent?: number | null | undefined;
  /** BR-010：明記がなければ診療日とする */
  referenceDate?: "診療日" | "入院日" | "開始日" | "手術日" | null | undefined;
  /** 前提となる行為、または相手側の行為のコード */
  relatedProcedureCode?: string | null | undefined;
  /** 条件。「名前=値」を改行で並べると、すべてを満たすときという意味になる（例：「診察=初診」「内服薬の種類数>=7」） */
  requirement?: string | null | undefined;
  ruleType: "加算" | "包括" | "背反" | "算定回数" | "施設基準" | "病名" | "年齢" | "読み替え" | "準用" | "割合" | "時間帯" | "主たるもの" | "建物の人数" | "範囲の包括" | "条件" | "時間の加算";
  scoreTableRevisionId: number;
  /** 根拠（区分番号、通知の項目、疑義解釈の問番号） */
  source?: string | null | undefined;
  startPoint?: "入院日" | "転棟日" | "初回算定日" | "発症日" | "手術日" | "計画作成日" | "診療開始日" | null | undefined;
  timeCondition?: "時間外" | "休日" | "深夜" | "夜間・早朝" | null | undefined;
  unit?: "日" | "週" | "月" | "入院中" | "一連" | null | undefined;
};

export type CalculationUnitChangeInput = {
  /** UC-072 BR-214：労災の倍率を掛ける部位。処置、手術、リハビリだけ（「手」はリハビリを除く） */
  accidentSite?: "四肢" | "手" | null | undefined;
  categoryCode?: string | null | undefined;
  claimType?: "自動" | "常に出来高" | "入院料に包括" | "算定しない" | null | undefined;
  /** 労災の倍率を掛けないようにする */
  clearsAccidentSite?: boolean | null | undefined;
  insuranceCombinationId?: number | null | undefined;
  times?: number | null | undefined;
};

export type CalculationUnitInput = {
  /** 診療識別（2 桁）。省けば、最初の項目から決める */
  categoryCode?: string | null | undefined;
  claimType?: "自動" | "常に出来高" | "入院料に包括" | "算定しない" | null | undefined;
  /** 省けば、医療保険だけの組合せ */
  insuranceCombinationId?: number | null | undefined;
  items: Array<CalculationItemInput>;
  /** コードのないオーダー（照射など）の算定単位にするとき */
  orderId?: number | null | undefined;
  /** 回数。内服薬では日数 */
  times?: number | null | undefined;
};

export type CalendarItemChangeInput = {
  calculationItemId: number;
  /** コメントに記入した値 */
  commentValue?: string | null | undefined;
  isRemoved?: boolean | null | undefined;
  quantity?: string | null | undefined;
  /** 点数に掛ける割合を外すか（BR-266、BR-267） */
  removesRate?: boolean | null | undefined;
};

/** 算定単位の変更。省いたものは変えない */
export type CalendarUnitChangeInput = {
  /** UC-072 BR-214：労災の倍率を掛ける部位。処置、手術、リハビリだけ（「手」はリハビリを除く） */
  accidentSite?: "四肢" | "手" | null | undefined;
  addedItems?: Array<CalculationItemInput> | null | undefined;
  calculationUnitId: number;
  /** 診療識別（2 桁） */
  categoryCode?: string | null | undefined;
  /** 包括の有無（BR-184） */
  claimType?: "自動" | "常に出来高" | "入院料に包括" | "算定しない" | null | undefined;
  /** 労災の倍率を掛けないようにする */
  clearsAccidentSite?: boolean | null | undefined;
  /** 1 日の回数。0 にすると、その日の分が消える */
  count?: number | null | undefined;
  departmentId?: number | null | undefined;
  insuranceCombinationId?: number | null | undefined;
  items?: Array<CalendarItemChangeInput> | null | undefined;
};

export type CareInsuranceInput = {
  careLevel: string;
  certificationStatus: "有" | "無" | "不明";
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

export type CeilingAmountInput = {
  /** 直近 12 か月に上限に達した回数。保険者が変わったら最初から数える */
  highCostCount?: number | null | undefined;
  incomeCategory: "区分ア" | "区分イ" | "区分ウ" | "区分エ" | "区分オ" | "区分オ（境）" | "現役並みⅠ" | "現役並みⅡ" | "現役並みⅢ" | "一般Ⅰ" | "一般Ⅱ" | "住民税非課税Ⅰ" | "住民税非課税Ⅰ（境）" | "住民税非課税Ⅰ（老福）" | "住民税非課税Ⅱ";
  /** 長期入院該当 */
  isLongTerm?: boolean | null | undefined;
  /** 多数回該当。該当した月から別の 1 件として登録する（BR-045） */
  isMultipleApplicable?: boolean | null | undefined;
  validFrom: string;
  validTo?: string | null | undefined;
};

/** 項目を選ぶための値。面積（平方センチメートル）、長径と長さ（センチメートル）、時間（分）、左右、部位、種類など */
export type ChoiceValueInput = {
  /** 値の名前（例：面積） */
  name: string;
  /** 値。数か、procedureChoices の options の一つ */
  value: string;
};

export type CodingCheckRowInput = {
  icdPattern: string;
  kind: "原則使用不可" | "詳細不明" | "疑いの確認" | "手術との不一致" | "処置との不一致" | "根拠の値が必要";
  message: string;
  severity: "不可" | "警告";
};

export type CoefficientInput = {
  basic: string;
  emergency: string;
  function1: string;
  function2: string;
  transition: string;
};

export type CommentRowInput = {
  code: string;
  needsValue?: boolean | null | undefined;
  text: string;
};

export type ConfirmDraftInput = {
  /** 入院の記録にするときの入院 */
  hospitalizationId?: number | null | undefined;
  /** 入院の記録の実施日時。省けば今。退院した後のサマリーは、退院日の終わり */
  performedAt?: string | null | undefined;
  /** 外来診療録に入れるときの受付 */
  sessionId?: number | null | undefined;
};

export type CopaymentLimitInput = {
  ageGroup: "70歳未満" | "70歳以上";
  annualAmount?: string | null | undefined;
  baseAmount: string;
  baseMedicalCost?: string | null | undefined;
  incomeCategory: string;
  multipleAmount?: string | null | undefined;
  outpatientAmount?: string | null | undefined;
  outpatientAnnualAmount?: string | null | undefined;
};

export type CostEstimateInput = {
  answer: "進める" | "医師と相談する" | "考えたい";
  calculatedAmount: string;
  contents: string;
  highAmount: string;
  hospitalizationId?: number | null | undefined;
  language: string;
  lowAmount: string;
  patientId: number;
  sessionId?: number | null | undefined;
};

export type DailyCountInput = {
  count: number;
  date: string;
};

export type DepartmentChangeInput = {
  departmentId: number;
  doctorId: number;
  /** 転科日 */
  startDate: string;
};

export type DepartmentInput = {
  name: string;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

export type DisclosureConsentInput = {
  /** 渡す相手。事故に登録した保険会社 */
  accidentInsurerId: number;
  consentedOn: string;
  /** 渡してよい内容。一つ以上（BR-319） */
  documents: Array<"診断書" | "診療報酬明細書" | "後遺障害診断書" | "画像" | "照会への回答">;
  /** 署名した同意書。患者ファイルに保存したもの */
  patientFileId: number;
  signer: "本人" | "家族" | "法定代理人";
};

export type DiseaseInput = {
  /** 傷病名コード */
  diseaseCode: string;
  dpcRole?: "主傷病" | "入院の契機" | "医療資源を最も投入" | "医療資源を２番目に投入" | "入院時併存症" | "入院後発症疾患" | null | undefined;
  /** 転帰日 */
  endDate?: string | null | undefined;
  /** この保険のレセプトだけに載せる。空なら「すべて」（BR-064） */
  insuranceCombinationId?: number | null | undefined;
  isForStatistics?: boolean | null | undefined;
  /** 主病かどうか。特定疾患療養管理料などの判断に使う（BR-063） */
  isMain?: boolean | null | undefined;
  isSuspected?: boolean | null | undefined;
  isWorkRelated?: "不明" | "職務上" | "職務外" | null | undefined;
  /** 管理料の対象 */
  managementFee?: string | null | undefined;
  /** 修飾語。付ける順に渡す */
  modifiers?: Array<DiseaseModifierInput> | null | undefined;
  /** 転帰（A1） */
  outcome?: "治癒" | "軽快" | "中止" | "死亡" | "転医" | null | undefined;
  scope: "外来" | "入院" | "入院・外来";
  showsOnReceipt?: boolean | null | undefined;
  startDate: string;
  /** 原因となった事故。その事故を含むすべての保険組合せの文書に載り、支払方法を切り替えても作り直さない（BR-367） */
  trafficAccidentId?: number | null | undefined;
};

export type DiseaseModifierInput = {
  code: string;
  name: string;
  position: "接頭語" | "接尾語";
};

export type DiseaseRowInput = {
  code: string;
  icd10Code?: string | null | undefined;
  isSpecificDisease?: boolean | null | undefined;
  name: string;
};

/** A2：病棟の配置薬を使って、すでに投薬した記録 */
export type DoneAdministrationInput = {
  /** バーコードの認証をしていない理由（BR-129） */
  comment: string;
  /** 実施した日時。省けば、いま */
  performedAt?: string | null | undefined;
};

export type DosageUsageInput = {
  /** 頓用かどうか */
  isAsNeeded?: boolean | null | undefined;
  /** 用法（例：「1 日 3 回毎食後」） */
  name: string;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

export type DpcClassificationRowInput = {
  code: string;
  day1: number;
  day2: number;
  day3: number;
  diseaseName: string;
  /** 医科点数表で算定する分類か。入院日と点数は 0 にする */
  isFeeForService?: boolean | null | undefined;
  points1: number;
  points2: number;
  points3: number;
  /** 手術・処置等１の桁にまとめた値 */
  treatmentValues?: string | null | undefined;
};

export type DpcDefinitionRowInput = {
  branchFlag: string;
  /** 分類 1 件だけに関わるときの分類番号 */
  classificationCode?: string | null | undefined;
  code: string;
  kind: "ICD" | "病態等" | "年齢等" | "手術" | "手術・処置等１" | "手術・処置等２" | "定義副傷病" | "重症度等" | "出来高";
  majorCode: string;
  name: string;
  /** 自動では確かめられない条件 */
  note?: string | null | undefined;
  priority?: number | null | undefined;
  /** 薬や療法の見分け方 */
  rule?: string | null | undefined;
};

export type DpcFilesInput = {
  classifications: Array<DpcClassificationRowInput>;
  codingChecks?: Array<CodingCheckRowInput> | null | undefined;
  /** 大きいファイルを分けて送るときの、2 回目より後か。同じ適用開始日の分類に足す */
  continues?: boolean | null | undefined;
  definitions: Array<DpcDefinitionRowInput>;
  effectiveFrom: string;
};

export type EquipmentRowInput = {
  code: string;
  name: string;
  price: string;
  priceType?: "金額" | "購入価格" | "割合加算" | "乗算割合" | null | undefined;
  unit?: string | null | undefined;
};

export type ExpectedAmountInput = {
  amount: string;
  item: string;
};

export type ExplanationAnswerInput = {
  addedText?: string | null | undefined;
  decision?: "同意する" | "同意しない" | "考えたい" | null | undefined;
  decisionReason?: string | null | undefined;
  patientWords?: string | null | undefined;
  signatureFileId?: number | null | undefined;
  understanding?: "確かめた" | "確かめられなかった" | null | undefined;
};

export type ExplanationFormInput = {
  isImportant: boolean;
  name: string;
  /** 3 問まで */
  questions: Array<string>;
  /** 日本語を必ず一つ含める（BR-476） */
  texts: Array<ExplanationFormTextInput>;
  validFrom: string;
};

export type ExplanationFormTextInput = {
  backTranslation?: string | null | undefined;
  content: string;
  language: string;
  origin: "国の説明資料" | "専門家の翻訳" | "自院の日本語" | "機械翻訳";
};

export type ExplanationStartInput = {
  explanationFormId: number;
  hospitalizationId?: number | null | undefined;
  interpretation: "医療通訳（対面）" | "医療通訳（電話）" | "医療通訳（ビデオ）" | "院内の職員" | "家族や知人" | "翻訳機器" | "通訳なし";
  interpretationReason?: string | null | undefined;
  interpreterName?: string | null | undefined;
  isLateEntry: boolean;
  language: string;
  listener: string;
  patientId: number;
  sessionId?: number | null | undefined;
};

export type FacilityCriterionInput = {
  comparison: "以上" | "以下" | "未満";
  effectiveFrom: string;
  effectiveTo?: string | null | undefined;
  exclusion?: string | null | undefined;
  /** 届け出るときに使う様式 */
  formNumber?: string | null | undefined;
  formula: string;
  name: string;
  notation: string;
  periodType: "直近１月" | "直近３月" | "直近４月" | "直近６月" | "直近１年" | "前年１～１２月" | "前年度";
  rounding: "切上げ" | "切捨て" | "四捨五入" | "なし";
  threshold: string;
  toleranceMonths?: number | null | undefined;
};

/** これから届け出る施設基準 */
export type FacilityFilingInput = {
  /** BR-143：この届出で算定できる、同じグループのほかの区分の略称 */
  coveredNotations?: Array<string> | null | undefined;
  name: string;
  notation: string;
  /** 看護必要度の評価票の種類 */
  nursingNeedType?: "Ⅰ" | "Ⅱ" | null | undefined;
  /** 看護配置の区分。7 対 1 なら 7 */
  nursingRatio?: number | null | undefined;
  wardId?: number | null | undefined;
};

export type FacilityMedicineInput = {
  /** 血液製剤の種類。血液製剤のときは、次の三つも必ず入れる（BR-254） */
  bloodKind?: "赤血球・全血" | "血小板" | "血漿" | null | undefined;
  /** 1 袋の原材料になった血液の量（mL） */
  bloodSourceVolumeMl?: number | null | undefined;
  /** 1 袋の単位数 */
  bloodUnitsPerBag?: number | null | undefined;
  /** 1 袋の容量（mL） */
  bloodVolumeMl?: number | null | undefined;
  /** 選択できる剤形。複数あるときは「、」で区切る */
  dosageForms: string;
  kana?: string | null | undefined;
  /** 国のマスターのコード */
  medicineCode: string;
  /** 院内での名称 */
  name: string;
  searchKeyword?: string | null | undefined;
  unit: string;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

export type FacilityTaskInput = {
  dueOn: string;
  facilityStandardId?: number | null | undefined;
  formNumber?: string | null | undefined;
  graceUntil?: string | null | undefined;
  kind: "経過措置の再届出" | "８月の定例報告" | "変更届" | "実績報告";
  staffId?: number | null | undefined;
};

export type ForeignMedicineIngredientInput = {
  facilityMedicineId?: number | null | undefined;
  name: string;
  strength?: string | null | undefined;
};

export type ForeignMedicineInput = {
  approvalNumber?: string | null | undefined;
  country: string;
  dosageForm?: string | null | undefined;
  /** 辞書の薬を直すときに渡す */
  foreignMedicineId?: number | null | undefined;
  genericName?: string | null | undefined;
  ingredients: Array<ForeignMedicineIngredientInput>;
  isTraditional: boolean;
  name: string;
  sourceName: string;
  sourceUrl?: string | null | undefined;
};

export type HealthInsuranceInput = {
  /** 負担割合（割）。特別療養費は、いつも 10 割になる */
  burdenRate: number;
  insuranceSystem: "協会" | "組合" | "共済" | "国保" | "後期高齢者" | "国保（特別療養費）" | "後期高齢者（特別療養費）" | "公害" | "自費";
  insurerNumber: string;
  number: string;
  relationship: "本人" | "家族";
  symbol?: string | null | undefined;
  validFrom: string;
  validTo?: string | null | undefined;
};

export type HeardVitalInput = {
  name: string;
  value: string;
};

export type HintSettingInput = {
  /** 国のルールの語句に足す語句。1 行に一つ（BR-430）。「請求できないおそれ」には使えない */
  extraKeywords?: string | null | undefined;
  isEnabled: boolean;
  kind: "記録の不足" | "請求できないおそれ" | "算定漏れのおそれ";
  procedureCode: string;
  reason: string;
  /** 知らせる職種を変えるときだけ入れる */
  responsibleRole?: "医師" | "看護師" | "療法士" | null | undefined;
};

export type HospitalizationInput = {
  /** 入院元 */
  admissionSource?: string | null | undefined;
  admissionSourceName?: string | null | undefined;
  /** 入院日。未定なら空にする（A1） */
  admittedOn?: string | null | undefined;
  /** 室内の位置 */
  bedPosition?: number | null | undefined;
  departmentId: number;
  /** 担当医 */
  doctorId: number;
  /** 入院起算日。ほかの病院から日数を続けて数えるときに入力する（A2） */
  feeStartDate?: string | null | undefined;
  isCommunityCareTarget?: boolean | null | undefined;
  isEmergency?: boolean | null | undefined;
  /** 90 日ルールの例外かどうか */
  isOver90DaysExempt?: boolean | null | undefined;
  over90DaysReason?: string | null | undefined;
  /** 室料差額。空なら、病室に登録した額を使う */
  roomCharge?: string | null | undefined;
  /** 病室。未定なら空にする（A1） */
  roomId?: number | null | undefined;
  wardId: number;
};

export type ImagingDeviceInput = {
  displayOrder?: number | null | undefined;
  /** その性能の点数に必要な届出の略称 */
  facilityNotation?: string | null | undefined;
  /** デジタル撮影で、画像を電子媒体に保存するか */
  isDigital: boolean;
  method: "単純撮影" | "特殊撮影" | "造影剤使用撮影" | "乳房撮影" | "透視" | "CT" | "MRI";
  name: string;
  /** 性能。CT と MRI では必ず選ぶ（imagingPerformances で選べる値が分かる） */
  performance?: string | null | undefined;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

export type ImagingOptionInput = {
  /** 写真診断の区分。部位では必ず選ぶ */
  diagnosisClass?: "頭部・胸部・腹部・脊椎" | "その他" | null | undefined;
  displayOrder?: number | null | undefined;
  /** 左右があるか */
  hasLaterality?: boolean | null | undefined;
  kind: "部位" | "方向" | "条件";
  /** どの撮影の方法で使うか。空ならすべて */
  method?: "単純撮影" | "特殊撮影" | "造影剤使用撮影" | "乳房撮影" | "透視" | "CT" | "MRI" | null | undefined;
  name: string;
  /** 同一の部位とみなすまとまりの名前。同じ名前の部位は、枚数をまとめて数える */
  partGroup?: string | null | undefined;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

/** 照射。装置ごとに 1 件ずつ出す（BR-101） */
export type ImagingOrderInput = {
  /** 部位（imagingOptions の「部位」） */
  bodyPartOptionId: number;
  /** 撮影条件 */
  condition?: string | null | undefined;
  /** 造影剤（施設薬剤）。CT と MRI では、入れると造影ありになる */
  contrastMedicineId?: number | null | undefined;
  /** 造影の方法。CT と MRI では入れない（BR-258） */
  contrastMethod?: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null | undefined;
  /** 造影剤の量（院内の単位） */
  contrastQuantity?: string | null | undefined;
  /** 方向の名称（imagingOptions の「方向」） */
  directions?: Array<string> | null | undefined;
  /** 枚数。エックス線だけに入れる。省くと、方向の数にする（BR-257） */
  imageCount?: number | null | undefined;
  /** 装置（imagingDevices） */
  imagingDeviceId: number;
  /** 左右。左右がある部位では必ず選ぶ。両側とも悪いときは、右と左を別のオーダーにする（BR-257） */
  laterality?: "右" | "左" | "両側" | null | undefined;
  /** 補足 */
  supplement?: string | null | undefined;
};

export type InfectionInput = {
  endedOn?: string | null | undefined;
  /** 告知済み */
  isDisclosed?: boolean | null | undefined;
  /** 疑い */
  isSuspected?: boolean | null | undefined;
  /** 感染症名。候補から選ぶか、自由に書く */
  name: string;
  startedOn: string;
};

export type InjectionInput = {
  /** 「実施済」として作るときだけ入れる（A2） */
  administration?: DoneAdministrationInput | null | undefined;
  /** 期間の日数 */
  days?: number | null | undefined;
  rps: Array<InjectionRpInput>;
};

export type InjectionRpInput = {
  /** 速度 */
  infusionRate?: string | null | undefined;
  /** 手技（BR-097） */
  injectionTechnique?: string | null | undefined;
  /** 隔日投与のとき、間に空ける日数（A1） */
  intervalDays?: number | null | undefined;
  /** スケールによる指示か */
  isSlidingScale?: boolean | null | undefined;
  items: Array<RpItemInput>;
  /** 1 日の中の投与。3 回まで */
  timings?: Array<RpTimingInput> | null | undefined;
  usageNote?: string | null | undefined;
};

export type InpatientRecordInput = {
  clinicalDocumentTypeId: number;
  /** 本文。テンプレートの内容から書き始めてもよい */
  content: string;
  format?: "フリー" | "SOAP" | "フォーカス" | null | undefined;
  /** 実施日時。空なら、いま */
  performedAt?: string | null | undefined;
};

/** 自院の手がかりの内容。減点と返戻の理由は、どちらか一つ。診療行為と医薬品も、どちらか一つ */
export type InstitutionHintRuleInput = {
  medicineCode?: string | null | undefined;
  /** 起きたことと理由だけを書く。患者の名前や番号は書かない（BR-426） */
  message: string;
  procedureCode?: string | null | undefined;
  /** 知らせる条件。算定ルールと同じ「名前=値」を 1 行に一つ書き、すべてを満たすときに知らせる（例：病名!=架空の貧血） */
  requirement: string;
  responsibleRole: "医師" | "看護師" | "療法士";
  returnReasonId?: number | null | undefined;
  reviewAdjustmentId?: number | null | undefined;
};

/** 新しい保険の内容。省いたものは、通知の候補と、請求したときの保険から補う */
export type InsurerConfirmationInput = {
  burdenRate?: number | null | undefined;
  insuranceSystem?: "協会" | "組合" | "共済" | "国保" | "後期高齢者" | "国保（特別療養費）" | "後期高齢者（特別療養費）" | "公害" | "自費" | null | undefined;
  number?: string | null | undefined;
  relationship?: "本人" | "家族" | null | undefined;
  symbol?: string | null | undefined;
  validFrom?: string | null | undefined;
};

export type InsurerContactInput = {
  accidentInsurerId?: number | null | undefined;
  /** 連絡した日時。省けば今 */
  contactedAt?: string | null | undefined;
  content: string;
  direction: "受けた" | "かけた";
  kind: "一括対応の開始" | "一括対応の終了" | "治療の照会" | "減額の申し入れ" | "入金の問い合わせ" | "その他";
};

export type InsurerPaymentAllocationInput = {
  /** この明細書に割り当てる額 */
  amount: string;
  statementId: number;
};

export type InsurerPaymentInput = {
  /** 明細書ごとの割り当て。合計を、振込の額と同じにする（UC-085 A1） */
  allocations: Array<InsurerPaymentAllocationInput>;
  /** 振込の額 */
  amount: string;
  autoInsurerId: number;
  paidOn: string;
  /** 振込の名義 */
  transferName?: string | null | undefined;
};

export type LabTestInput = {
  /** 結果の小数点以下の桁数 */
  decimalPlaces?: number | null | undefined;
  femaleLowerLimit?: string | null | undefined;
  femaleUpperLimit?: string | null | undefined;
  formalName?: string | null | undefined;
  isClaimable?: boolean | null | undefined;
  isExternal?: boolean | null | undefined;
  /** 医師がオーダーできるか */
  isOrderable?: boolean | null | undefined;
  /** 17 桁（BR-019） */
  jlac10Code?: string | null | undefined;
  kana?: string | null | undefined;
  /** 検査機関。登録後は変えられない（BR-020） */
  laboratoryName?: string | null | undefined;
  /** 基準値。片方だけでもよい（BR-240） */
  maleLowerLimit?: string | null | undefined;
  maleUpperLimit?: string | null | undefined;
  name: string;
  parentTestId?: number | null | undefined;
  /** 請求する診療行為のコード。空なら請求しない（A2） */
  procedureCode?: string | null | undefined;
  resultCategory?: string | null | undefined;
  sortOrder?: number | null | undefined;
  /** 検査システムと対応するコード */
  testCode?: string | null | undefined;
  /** 結果の単位 */
  unit?: string | null | undefined;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

/** 検体検査。開始日が採取日になる */
export type LabTestOrderInput = {
  items: Array<LabTestOrderItemInput>;
};

export type LabTestOrderItemInput = {
  /** 至急か */
  isUrgent?: boolean | null | undefined;
  labTestId: number;
};

export type LabTestResultInput = {
  comment?: string | null | undefined;
  /** 結果の項目。親項目には入れない（BR-241） */
  labTestId: number;
  /** 値。まだ出ていなければ空にする（A3） */
  value?: string | null | undefined;
};

export type LongListedMedicineInput = {
  halfDifference: string;
  highestGenericPrice: string;
  insuredPrice: string;
  medicineCode: string;
};

/** A1：スキャンできないときに、手で入れる内容 */
export type ManualAdministrationInput = {
  /** 患者番号。完全に一致しなければならない（BR-128） */
  patientNumber: string;
  /** 実施した日時。省けば、いま */
  performedAt?: string | null | undefined;
  /** スキャンできない理由（BR-129） */
  reason: string;
  rpNumber: number;
};

export type MealFeeInput = {
  amount: string;
  incomeCategory?: string | null | undefined;
  kind: "食事（Ⅰ）" | "食事（Ⅰ）流動食のみ" | "食事（Ⅱ）" | "食事（Ⅱ）流動食のみ" | "特別食" | "食堂" | "温度・照明・給水" | "生活療養（Ⅰ）" | "生活療養（Ⅰ）流動食のみ" | "生活療養（Ⅱ）";
};

/** 食事の項目の、上書きできる内容 */
export type MealItemChangeInput = {
  /** 省けば変えない */
  displayOrder?: number | null | undefined;
  /** 省けば変えない */
  isSpecialDiet?: boolean | null | undefined;
  /** 変えると、過去の食事オーダーの表示も変わる（BR-252） */
  name: string;
};

export type MealItemInput = {
  category: "治療食" | "主食" | "副食" | "経管食" | "飲料";
  displayOrder?: number | null | undefined;
  /** 「なし」を表す項目か */
  isNone?: boolean | null | undefined;
  /** 特別食加算の対象になる治療食か（BR-263） */
  isSpecialDiet?: boolean | null | undefined;
  name: string;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

/** 入院中の食事。入院する前から出せる */
export type MealOrderInput = {
  /** 注意事項 */
  caution?: string | null | undefined;
  /** 治療食の項目。項目は mealItems で一覧できる */
  dietItemId?: number | null | undefined;
  /** 飲料の項目 */
  drinkItemId?: number | null | undefined;
  endDate?: string | null | undefined;
  /** 終了日の、どの食事まで続けるか */
  endTiming?: "朝" | "昼" | "夕" | null | undefined;
  /** 市販の流動食だけを使うか */
  isOnlyTubeProduct?: boolean | null | undefined;
  /** 副食の項目 */
  sideItemId?: number | null | undefined;
  /** 特別食加算の根拠になる傷病名 */
  specialDietDiseaseId?: number | null | undefined;
  /** 特別食加算の種類（BR-107、BR-263） */
  specialDietKind?: "治療食" | "要嚥下調整食" | null | undefined;
  /** 主食の項目 */
  stapleItemId?: number | null | undefined;
  /** 開始日の、どの食事から始めるか */
  startTiming: "朝" | "昼" | "夕";
  /** 経管食の項目 */
  tubeItemId?: number | null | undefined;
};

export type MeasurementInput = {
  measurementCategoryId: number;
  /** 記録日時。省けば今 */
  recordedAt?: string | null | undefined;
  values: Array<MeasurementValueInput>;
};

/** 登録した後でも変えられる内容。入力形式と選択肢は変えられない（BR-070） */
export type MeasurementItemChangeInput = {
  description?: string | null | undefined;
  isRequired?: boolean | null | undefined;
  isVisibleByDefault?: boolean | null | undefined;
  name: string;
  section?: string | null | undefined;
};

export type MeasurementItemInput = {
  /** 合計の方法。入力形式が「合計」のときだけ入れる */
  aggregateMethod?: "合計" | "平均" | "最大" | "最小" | null | undefined;
  /** 小数点以下の桁数。省けば整数 */
  decimalPlaces?: number | null | undefined;
  description?: string | null | undefined;
  /** 入力形式。後から変更できない（BR-070） */
  inputType: "文字" | "数字" | "日付" | "日時" | "時刻" | "単一選択" | "複数選択" | "ファイル" | "合計";
  isRequired?: boolean | null | undefined;
  isVisibleByDefault?: boolean | null | undefined;
  name: string;
  normalRanges?: Array<NormalRangeInput> | null | undefined;
  /** 選択肢。後から変更できない（BR-070） */
  options?: Array<MeasurementOptionInput> | null | undefined;
  section?: string | null | undefined;
  unit?: string | null | undefined;
};

export type MeasurementOptionInput = {
  label: string;
  score?: number | null | undefined;
};

export type MeasurementValueInput = {
  measurementItemId: number;
  memo?: string | null | undefined;
  /** 値。血糖は、1 人ずつの入力では「Hi」と「Lo」も受け付ける（BR-251）。選択肢は表示の文字で、複数のときは改行で区切る。ファイルは患者のファイルの番号 */
  value: string;
};

export type MedicalCategoryInput = {
  endDate?: string | null | undefined;
  /** 医療区分（1～3） */
  medicalCategory: number;
  startDate: string;
  /** 対象区分 */
  targetCategory: string;
};

export type MedicalInstitutionInput = {
  accidentInsuranceCode?: string | null | undefined;
  address: string;
  administratorName?: string | null | undefined;
  /** 直近 1 年間の救急搬送の受入件数。入院しなかった場合を含む（UC-054 BR-139） */
  annualAmbulanceCount?: number | null | undefined;
  /** 算定ナビを使い始める日。空なら使わない。日を消すと、すぐに止まる（UC-095 A3、NFR-056） */
  hintStartedOn?: string | null | undefined;
  institutionCode: string;
  /** リフィル処方を使うか（UC-034 BR-084） */
  isRefillEnabled?: boolean | null | undefined;
  isTaxExempt: boolean;
  name: string;
  /** 外来の会計で最初に印刷する帳票（UC-061） */
  outpatientDocuments?: Array<"領収書" | "明細書" | "処方箋" | "薬剤情報" | "お薬手帳のシール"> | null | undefined;
  /** 予定時刻から何分過ぎた投与に、予定超過の印を付けるか（UC-049 BR-126）。空なら、日が過ぎたものだけに付ける */
  overdueAfterMinutes?: number | null | undefined;
  phoneNumber: string;
  /** 0 円の入院の請求書を印刷しないか（UC-066 BR-191） */
  skipsZeroInvoice?: boolean | null | undefined;
  taxExemptFrom?: string | null | undefined;
};

export type MedicineRowInput = {
  code: string;
  dosageForm: "内用" | "外用" | "注射" | "歯科";
  /** 成分名 */
  ingredient?: string | null | undefined;
  isBiosimilar?: boolean | null | undefined;
  isNarcotic?: boolean | null | undefined;
  isOriginalWithGeneric?: boolean | null | undefined;
  isRefillable?: boolean | null | undefined;
  isSelfInjectable?: boolean | null | undefined;
  /** 薬価基準収載医薬品コード（12 桁） */
  listCode?: string | null | undefined;
  maxDays?: number | null | undefined;
  name: string;
  price: string;
  unit: string;
};

/** 国のファイル一式。渡さなかった種類は、前の版のまま続ける。渡した種類は、廃止するコードを除いて全件を入れる */
export type NationalMasterFilesInput = {
  /** この版で廃止するコード */
  abolishedCodes?: Array<string> | null | undefined;
  comments?: Array<CommentRowInput> | null | undefined;
  diseases?: Array<DiseaseRowInput> | null | undefined;
  effectiveFrom: string;
  equipment?: Array<EquipmentRowInput> | null | undefined;
  medicines?: Array<MedicineRowInput> | null | undefined;
  name: string;
  procedures?: Array<ProcedureRowInput> | null | undefined;
};

export type NonInsuredServiceInput = {
  category?: string | null | undefined;
  /** 院内とウェブサイトに掲示済みか */
  isPosted?: boolean | null | undefined;
  name: string;
  /** 文書による同意が必要か */
  needsConsent?: boolean | null | undefined;
  /** 税込金額。1 円未満は四捨五入する */
  priceWithTax: string;
  selectiveKind?: "評価療養" | "患者申出療養" | "選定療養" | "一部保険外療養" | null | undefined;
  /** 税率（0、8、10） */
  taxRate: number;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

export type NormalRangeInput = {
  ageGroup: "成人" | "学童" | "幼児" | "乳児";
  lowerLimit?: string | null | undefined;
  upperLimit?: string | null | undefined;
};

/** B 項目：患者の状態と、介助を実施したか */
export type NursingNeedBInput = {
  /** 衣服の着脱 */
  dressing: "自立" | "一部介助" | "全介助";
  /** 食事摂取 */
  eating: "自立" | "一部介助" | "全介助";
  /** 診療・療養上の指示が通じるか */
  followsInstructions: boolean;
  /** 危険行動があるか */
  hasDangerousBehavior: boolean;
  isDressingAssisted?: boolean | null | undefined;
  isEatingAssisted?: boolean | null | undefined;
  isOralCareAssisted?: boolean | null | undefined;
  isTransferAssisted?: boolean | null | undefined;
  /** 口腔清潔 */
  oralCare: "自立" | "要介助";
  /** 寝返り */
  rollingOver: "できる" | "何かにつかまればできる" | "できない";
  /** 移乗 */
  transfer: "自立" | "一部介助" | "全介助";
};

export type NursingNeedItemInput = {
  effectiveFrom: string;
  itemCode: string;
  maxDays?: number | null | undefined;
  medicineCode?: string | null | undefined;
  points: number;
  procedureCode?: string | null | undefined;
};

export type NursingPlanInput = {
  nursingProblemId: number;
  /** 計画の内容。省けば、看護問題のひな型の文章を入れる */
  plan?: string | null | undefined;
  /** 開始日時。省けば今 */
  startedAt?: string | null | undefined;
};

export type NursingProblemInput = {
  largeItem: string;
  middleItem?: string | null | undefined;
  smallItem?: string | null | undefined;
  template?: string | null | undefined;
};

/** 公式の計算例 1 件。種類によって使う欄が違う。expected の item は、計算結果の名前と合わせる */
export type OfficialExampleInput = {
  ageGroup?: "70歳未満" | "70歳以上" | null | undefined;
  /** 負担割合（割） */
  burdenRate?: number | null | undefined;
  /** DPC：係数 */
  coefficient?: string | null | undefined;
  /** 薬：日数 */
  days?: number | null | undefined;
  dpcCode?: string | null | undefined;
  expected: Array<ExpectedAmountInput>;
  /** DPC：入院の何日目からか */
  fromDay?: number | null | undefined;
  incomeCategory?: string | null | undefined;
  isMultiple?: boolean | null | undefined;
  kind: "診療行為の点数" | "一部保険外療養" | "長期収載品" | "高額療養費" | "食事の費用" | "DPC";
  mealKind?: "食事（Ⅰ）" | "食事（Ⅰ）流動食のみ" | "食事（Ⅱ）" | "食事（Ⅱ）流動食のみ" | "特別食" | "食堂" | "温度・照明・給水" | "生活療養（Ⅰ）" | "生活療養（Ⅰ）流動食のみ" | "生活療養（Ⅱ）" | null | undefined;
  meals?: number | null | undefined;
  medicalCost?: string | null | undefined;
  /** 薬：コード */
  medicineCode?: string | null | undefined;
  /** 診療行為の点数：コード */
  procedureCodes?: Array<string> | null | undefined;
  /** 薬：1 日分の数量 */
  quantityPerDay?: string | null | undefined;
  /** 診療日。空なら版の適用開始日 */
  serviceDate?: string | null | undefined;
  /** 出典（文書と例の番号） */
  source: string;
  /** DPC：入院の何日目までか */
  toDay?: number | null | undefined;
};

/** オーダーの変更。受付、入院、担当医は変えられない */
export type OrderChangeInput = {
  /** 示された注意を確認したうえで続けるか */
  acceptsWarnings?: boolean | null | undefined;
  insuranceCombinationId?: number | null | undefined;
  isDateUndecided?: boolean | null | undefined;
  note?: string | null | undefined;
  /** 省けば、元の日付のまま */
  startDate?: string | null | undefined;
};

export type OrderCostRuleInput = {
  /** 付ける選択式コメントのコード。リハビリの、コメントを付ける役割だけで使う */
  commentCode?: string | null | undefined;
  orderKind: "照射" | "輸血" | "リハビリ";
  /** 算定する行為のコード。コメントを付ける役割では入れない */
  procedureCode?: string | null | undefined;
  quantityBasis: "1回" | "枚数" | "輸血量の最初の200mL" | "輸血量の残り" | "単位数";
  /** 当てはまる条件。「名前=値」を 1 行に一つ書く（例：「撮影の方法=単純撮影」）。使える名前と値は orderCostConditions で分かる */
  requirement: string;
  role: "透視診断" | "写真診断" | "撮影" | "造影剤注入手技" | "造影剤使用加算" | "年齢の加算" | "電子画像管理加算" | "コンピューター断層診断" | "輸血料" | "リハビリの加算" | "起算日のコメント" | "状態のコメント";
  scoreTableRevisionId: number;
  /** 根拠（区分番号、通知の項目） */
  source: string;
};

/** すべてのオーダーに共通する部分 */
export type OrderHeaderInput = {
  /** 示された注意を確認したうえで続けるか */
  acceptsWarnings?: boolean | null | undefined;
  /** 担当医。医師が入力するときは本人になる。職員が代行入力するときは必ず選ぶ */
  doctorId?: number | null | undefined;
  /** 入院。外来のときは空 */
  hospitalizationId?: number | null | undefined;
  insuranceCombinationId?: number | null | undefined;
  /** 日付未定（BR-100） */
  isDateUndecided?: boolean | null | undefined;
  note?: string | null | undefined;
  /** 外来の受付。入院のときは空 */
  sessionId?: number | null | undefined;
  /** 開始日または実施日。省けば、外来は受付の日、入院は今日 */
  startDate?: string | null | undefined;
};

export type OrderSetInput = {
  accountingScope?: "外来のみ" | "入院のみ" | "入外共通" | null | undefined;
  items: Array<OrderSetItemInput>;
  kind: "外来診療録" | "入院オーダー" | "会計" | "会計依頼";
  name: string;
  orderSetFolderId?: number | null | undefined;
  /** 特定の患者だけに使うとき */
  patientId?: number | null | undefined;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

export type OrderSetItemInput = {
  /** 記録は文章、ほかは JSON。算定項目と傷病名は {"procedureCode":"…"}、{"diseaseCode":"…"} など。オーダーは {"type":"処方","input":{そのオーダーの入力}} */
  content: string;
  itemKind: "記録" | "オーダー" | "算定項目" | "傷病名";
};

export type OtcExemptIndicationInput = {
  diseaseCode?: string | null | undefined;
  indication: string;
};

/** 一部保険外療養の判断。処方する医師だけが入力する（BR-091） */
export type OtcJudgementInput = {
  /** 確認に使ったもの（受給者証、お薬手帳など） */
  evidence?: string | null | undefined;
  /** 支払わない理由。「―」のときに必要 */
  exemptReason?: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null | undefined;
  /** 「○」は支払う、「―」は支払わない */
  result: "○" | "―";
  /** 長期使用のとき、お薬手帳や紹介状で確認できた最も古い使用日（A2） */
  useStartedOn?: string | null | undefined;
};

export type OtcSimilarMedicineInput = {
  /** A1：OTC 薬にない効能 */
  exemptIndications?: Array<OtcExemptIndicationInput> | null | undefined;
  insuredPrice: string;
  isExemptForLactation?: boolean | null | undefined;
  isExemptForPregnancy?: boolean | null | undefined;
  longTermCondition?: string | null | undefined;
  medicineCode: string;
  quarterPrice: string;
};

export type OutsideClaimInput = {
  /** 入院料に包括された内容を、相手が算定したか */
  includesBundledServices?: boolean | null | undefined;
  /** PET などの高額な検査をしたか */
  includesExpensiveScan?: boolean | null | undefined;
  /** 相手が自分では請求せず、合議で精算するか（A2） */
  isSettledByAgreement?: boolean | null | undefined;
};

export type OutsideVisitInput = {
  /** 相手の医療機関が算定した内容 */
  claim?: OutsideClaimInput | null | undefined;
  departmentName: string;
  /** 医療機関コード。摘要に書くので必要（BR-056） */
  institutionCode: string;
  institutionName: string;
  reason: string;
  visitedOn: string;
};

export type PatientFileInput = {
  memo?: string | null | undefined;
  /** フォルダ。全患者で共通（BR-028） */
  patientFileFolderId?: number | null | undefined;
  title: string;
};

export type PatientForeignMedicineInput = {
  photoFileId?: number | null | undefined;
  readText?: string | null | undefined;
  usageByPatient?: string | null | undefined;
};

export type PatientInput = {
  address?: string | null | undefined;
  /** 分からなければ空のままでよい。会計の前に補う（A1） */
  birthDate?: string | null | undefined;
  diedAt?: string | null | undefined;
  formerName?: string | null | undefined;
  /** 練習用の患者（A2） */
  isTest?: boolean | null | undefined;
  kana: string;
  /** 保険証のとおりに書く */
  name: string;
  note?: string | null | undefined;
  patientNumber: string;
  phoneNumber?: string | null | undefined;
  postalCode?: string | null | undefined;
  sex: "男" | "女" | "不明";
};

export type PatientLanguageInput = {
  careRequest?: string | null | undefined;
  needsInterpreter: boolean;
  spokenLanguage?: string | null | undefined;
};

export type PatientNameInput = {
  kind: "ローマ字" | "漢字" | "読み" | "通称" | "以前の氏名";
  name: string;
  source: "在留カード" | "旅券" | "保険の資格確認" | "ほかの身分証" | "本人の申し出";
};

export type PatientSubsidyInput = {
  /** 自己負担の上限額。上限額管理票を使う制度と、生活保護の本人支払額で使う */
  ceilingAmount?: string | null | undefined;
  incomeCategory?: string | null | undefined;
  /** 負担者番号。医療券がまだ届いていなければ、仮の番号にして患者の備考に書く（A3） */
  payerNumber: string;
  /** 生活保護のときに選ぶ（A4） */
  publicAssistanceKind?: "本人支払額なし" | "本人支払額あり（入外合算）" | "本人支払額あり（入外別）" | null | undefined;
  publicSubsidyId: number;
  recipientNumber?: string | null | undefined;
  validFrom: string;
  validTo?: string | null | undefined;
};

export type PaymentInput = {
  /** 受け取った額。未収のまま登録するときは 0 */
  amount: string;
  /** 領収日時。省けば今 */
  paidAt?: string | null | undefined;
  /** 支払方法。0 円の領収では空 */
  paymentMethodId?: number | null | undefined;
};

export type PaymentMethodInput = {
  /** 入院で最初に選ばれるか */
  isDefaultInpatient?: boolean | null | undefined;
  /** 外来で最初に選ばれるか */
  isDefaultOutpatient?: boolean | null | undefined;
  name: string;
  sortOrder: number;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

/** 新しい支払方法（UC-081、UC-087、UC-088） */
export type PaymentRouteInput = {
  /** 労災で使う、患者の労災保険 */
  accidentInsuranceId?: number | null | undefined;
  /** 支払う保険会社。一括対応と、保険会社が一部負担金を払う健康保険では必ず要る。ほかの支払方法では使わない */
  accidentInsurerId?: number | null | undefined;
  /** 健康保険の一部負担金を払う人。省けば患者（UC-087 A2） */
  copaymentPayer?: "患者" | "保険会社" | null | undefined;
  /** 保険会社が認めた傷病と部位 */
  coveredRange?: string | null | undefined;
  /** 途中で止まることがあると患者に説明した日。一括対応では必ず要る（BR-318） */
  explainedOn?: string | null | undefined;
  /** 第三者行為による傷病届を、保険者に出した日。まだなら空にして、後で recordIllnessReport で登録する */
  illnessReportOn?: string | null | undefined;
  /** 健康保険で使う、ふだんの保険組合せ。公費も一緒に使うときに選ぶ。省けば、開始日に有効な医療保険だけ */
  insuranceCombinationId?: number | null | undefined;
  /** 確認中のほかの四つから選ぶ（BR-315） */
  method: "確認中" | "一括対応" | "窓口で全額" | "健康保険" | "労災";
};

/** 心電図、超音波などの生体検査 */
export type PhysiologicalOrderInput = {
  items: Array<PhysiologicalOrderItemInput>;
};

export type PhysiologicalOrderItemInput = {
  /** 備考 */
  comment?: string | null | undefined;
  /** 診療行為コード */
  procedureCode: string;
};

export type PregnancyAnswerInput = {
  /** 回答した日。省けば今日 */
  answeredOn?: string | null | undefined;
  isLactating: boolean;
  /** 確かめた方法。本人の申告（問診票）を基本とする */
  method: "問診票" | "口頭" | "母子健康手帳" | "診療録";
  pregnancy: "していない" | "妊娠中" | "可能性がある";
};

export type PrescriptionInput = {
  /** 院内か院外か */
  dispensing: "院内" | "院外";
  /** 区分。省けば、外来は「外来」、入院は締切の設定から決める（BR-082） */
  prescriptionType?: "定期" | "臨時" | "退院時" | "外来" | null | undefined;
  /** リフィルで使える回数（1～3）。病院が有効にしたときだけ選べる（BR-084） */
  refillCount?: number | null | undefined;
  rps: Array<PrescriptionRpInput>;
};

export type PrescriptionRpInput = {
  /** 外用薬の部位 */
  bodySite?: string | null | undefined;
  /** 日数。頓用でない内用薬に必要 */
  days?: number | null | undefined;
  dispensingInstruction?: "粉砕" | "混合" | "溶解" | "別包" | null | undefined;
  /** 剤形。一つの Rp の薬は、すべてこの剤形にする（BR-077） */
  dosageForm: "内用" | "外用" | "注射";
  dosageUsageId?: number | null | undefined;
  /** 貼付剤の枚数または日数が、上限を超える理由（BR-086） */
  excessReason?: string | null | undefined;
  /** 隔日投与のとき、間に空ける日数 */
  intervalDays?: number | null | undefined;
  /** 頓用。用法を選んだときは、用法の設定に従う */
  isAsNeeded?: boolean | null | undefined;
  /** 多剤投与に数えないか（14 日以内の臨時の投薬） */
  isExcludedFromPolypharmacy?: boolean | null | undefined;
  items: Array<RpItemInput>;
  /** 回数。頓用の内用薬に必要 */
  repeatCount?: number | null | undefined;
  timings?: Array<RpTimingInput> | null | undefined;
  /** 用法の補足、または自由記載の投与方法 */
  usageNote?: string | null | undefined;
};

export type PriorHospitalizationInput = {
  admittedOn: string;
  /** 退院日。まだ入院していて、そこから直接移ってくるときは空にする */
  dischargedOn?: string | null | undefined;
  diseaseName?: string | null | undefined;
  /** 入院料の種類。介護老人保健施設への入所は「介護老人保健施設」と書く */
  feeKind?: string | null | undefined;
  institutionCode?: string | null | undefined;
  institutionName: string;
  /** 自院と特別の関係にあるか（BR-049） */
  isSpecialRelation?: boolean | null | undefined;
  /** 選定療養の計算に使う日数 */
  selectiveDays?: number | null | undefined;
  /** 根拠。以前の医療機関に電話で問い合わせたときは「電話で照会」（A1） */
  source: "退院証明書" | "本人・家族" | "電話で照会";
};

export type ProcedureRowInput = {
  /** 年齢の下限。6歳、生後28日 など */
  ageFrom?: string | null | undefined;
  /** 年齢の上限（この年齢になる前の日まで）。6歳、生後28日、6歳の翌月、就学 など */
  ageTo?: string | null | undefined;
  blocksOutpatientManagement?: boolean | null | undefined;
  categoryCode: string;
  /** 同じ区分の中で、この項目を選ぶ条件。「面積>=100; 面積<=499.99」「部位=上腕|前腕」のように書く */
  choiceCondition?: string | null | undefined;
  code: string;
  facilityCriterion?: string | null | undefined;
  /** 病院か診療所の一方でだけ算定できるとき、そのほう */
  facilityKind?: "病院" | "診療所" | null | undefined;
  /** DPC の点数に含まれるか（国のマスターの DPC 適用区分） */
  isDpcBundled?: boolean | null | undefined;
  itemKind?: "基本" | "加算" | "通則加算" | "まとめ" | null | undefined;
  /** 区分番号の中の項目の番号（1、3イ、注3 など） */
  itemNumber?: string | null | undefined;
  judgmentGroup?: string | null | undefined;
  /** 名称の読み */
  kana?: string | null | undefined;
  name: string;
  needsNotification?: boolean | null | undefined;
  pointType?: "点数" | "金額" | "割合加算" | "割合減算" | "減点" | "手入力" | null | undefined;
  points: string;
  /** 割合の加算と減算を掛ける区分番号。「,」で並べる。「K000～K617-6」は続き、「K633/4」は区分の中の番号、「-」で始まるものは除くもの。「-注」は注の加算を除く。空なら、この項目と同じ区分（BR-529） */
  rateSections?: string | null | undefined;
  /** 点数表の区分番号（K○○○ など） */
  sectionCode?: string | null | undefined;
  /** 入院か外来の一方でだけ算定できるとき、そのほう */
  setting?: "入院" | "外来" | null | undefined;
  /** きざみ値の下限値（項番 31）。数量で点数が変わる行為では、四つの値をすべて入れる */
  stepFrom?: number | null | undefined;
  /** きざみ点数（項番 34） */
  stepPoints?: string | null | undefined;
  /** きざみ値（項番 33） */
  stepSize?: number | null | undefined;
  /** きざみ値の上限値（項番 32） */
  stepTo?: number | null | undefined;
  testGroup?: string | null | undefined;
};

export type PublicSubsidyInput = {
  appliesToInpatient: boolean;
  appliesToOutpatient: boolean;
  burdenRules: Array<BurdenRuleInput>;
  isCeilingManaged?: boolean | null | undefined;
  isRefundLater?: boolean | null | undefined;
  issuer: string;
  lawNumber?: string | null | undefined;
  mealSubsidy?: "有" | "無" | "半額" | null | undefined;
  name: string;
  regionCode?: string | null | undefined;
  showsOnReceipt?: boolean | null | undefined;
  validFrom: string;
  validTo?: string | null | undefined;
};

export type QualificationDeclarationInput = {
  /** 住所。複数あるときは 1 行に一つ書く */
  address?: string | null | undefined;
  /** 患者に連絡した日 */
  contactedOn?: string | null | undefined;
  /** 申立書に書かれた内容、または口頭で確認した内容 */
  content: string;
  /** 事業所名 */
  employerName?: string | null | undefined;
  /** 保険の種類 */
  insuranceKind?: "社保" | "国保" | "後期" | "その他" | "わからない" | null | undefined;
  /** 保険者の名称。分からなければ空 */
  insurerName?: string | null | undefined;
  /** 申立書を省略し、口頭で確認したか（BR-035） */
  isOral?: boolean | null | undefined;
  /** 連絡先 */
  phone?: string | null | undefined;
};

/** オンライン資格確認で得られる内容 */
export type QualificationInput = {
  birthDate: string;
  burdenRate: number;
  insuranceSystem: "協会" | "組合" | "共済" | "国保" | "後期高齢者" | "国保（特別療養費）" | "後期高齢者（特別療養費）" | "公害" | "自費";
  insurerNumber: string;
  /** 生活保護が、この医療機関に未委託か（BR-036） */
  isUncommissioned?: boolean | null | undefined;
  /** 資格を喪失していれば false */
  isValid?: boolean | null | undefined;
  kana?: string | null | undefined;
  name: string;
  number: string;
  patientNumber?: string | null | undefined;
  relationship: "本人" | "家族";
  sex: "男" | "女" | "不明";
  symbol?: string | null | undefined;
  validFrom: string;
  validTo?: string | null | undefined;
};

export type QualificationInquiryInput = {
  birthDate?: string | null | undefined;
  insurerNumber: string;
  number: string;
  symbol?: string | null | undefined;
};

export type ReceiptRemarkInput = {
  /** 選択式コメントのコード。省けば、自由記載 */
  commentCode?: string | null | undefined;
  /** コメントに記入する値 */
  commentValue?: string | null | undefined;
  /** この保険のレセプトだけに載せる。空なら「すべて」（BR-201） */
  insuranceCombinationId?: number | null | undefined;
  /** 開始月 */
  monthFrom: string;
  /** 終了月。空なら、毎月載せる */
  monthTo?: string | null | undefined;
  scope: "外来" | "入院";
  /** 自由記載の内容 */
  text?: string | null | undefined;
};

export type RecordInput = {
  /** 本文。図と写真は、患者のファイルとして保存し、本文の中に patient-file:番号 と書く */
  content: string;
  format?: "フリー" | "SOAP" | "フォーカス" | null | undefined;
};

export type RecordRequirementInput = {
  calculationRuleId: number;
  /** 探す語句。1 行に一つ書き、どれか一つがあれば見つかったとする（BR-422） */
  keywords: string;
  /** 画面に示す名前（例：「治療計画の要点」） */
  name: string;
  recordKind: "診療録" | "看護記録" | "リハビリ記録" | "手術記録" | "すべて";
  /** 書く職種（BR-413） */
  responsibleRole: "医師" | "看護師" | "療法士";
  role: "必要な記載" | "行ったことを示す語句";
  /** 根拠（通知の項目、疑義解釈の問番号）。必ず入れる（BR-424） */
  source: string;
};

export type RecordTemplateInput = {
  /** 記録の分類 */
  clinicalDocumentTypeId: number;
  /** 記録の書き始めに使う文章 */
  content: string;
  name: string;
};

export type RegularPrescriptionScheduleInput = {
  appliedFrom: string;
  /** 周期。7 日または 14 日（BR-022） */
  cycleDays: number;
  /** 締切日が処方日の何日前か（1～7） */
  deadlineDaysBefore: number;
  /** 締切時刻（例：17:00） */
  deadlineTime: string;
  name: string;
  prescriptionWeekday: "月" | "火" | "水" | "木" | "金" | "土" | "日";
  /** 適用する病棟。複数の病棟を一度に選べる（A1） */
  wardIds: Array<number>;
};

/** 急性期リハビリテーション加算の対象の状態と期間（BR-261） */
export type RehabilitationAcutePeriodInput = {
  /** 続いていれば空 */
  endedOn?: string | null | undefined;
  /** 感染症の疑いか。エだけで使い、開始日だけを対象にする */
  isSuspected?: boolean | null | undefined;
  startedOn: string;
  state: "ア" | "イ" | "ウ" | "エ";
};

export type RehabilitationInput = {
  /** 急性期の対象の状態と期間。いくつでも登録できる */
  acutePeriods?: Array<RehabilitationAcutePeriodInput> | null | undefined;
  /** 加算の起算日。省けば、起算日。心大血管と呼吸器では、7 日目を数えるもとの日（BR-259） */
  additionStartDate?: string | null | undefined;
  /** 加算の起算日の種別。省けば、起算日の種別と同じ */
  additionStartReason?: "発症日" | "手術日" | "急性増悪日" | null | undefined;
  /** 早期、初期、急性期、休日の加算の対象か。省けば、加算の期限から判断する。外来では入れない（BR-105） */
  additionTarget?: "対象" | "対象外" | null | undefined;
  /** 合併症 */
  complication?: string | null | undefined;
  /** 禁忌・注意事項 */
  contraindication?: string | null | undefined;
  diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器";
  /** 早期加算に使う入院日。省けば、引き継ぐときは転院前の入院日、そうでなければ今回の入院日 */
  earlyAdditionAdmissionDate?: string | null | undefined;
  /** 期間の最後の日 */
  endDate?: string | null | undefined;
  /** 治療方針・ゴール */
  goal?: string | null | undefined;
  hasOt?: boolean | null | undefined;
  hasPt?: boolean | null | undefined;
  hasSt?: boolean | null | undefined;
  /** 転院前のリハビリを引き継ぐか */
  isTransferredIn?: boolean | null | undefined;
  /** 実施場所 */
  location?: string | null | undefined;
  /** 作業療法の内容と備考 */
  otContent?: string | null | undefined;
  /** 診断名 */
  patientDiseaseId: number;
  /** 計画評価の実施日 */
  planEvaluatedOn?: string | null | undefined;
  previousAdmissionDate?: string | null | undefined;
  /** 理学療法の内容と備考 */
  ptContent?: string | null | undefined;
  /** 言語聴覚療法の内容と備考 */
  stContent?: string | null | undefined;
  /** 起算日 */
  startDateForLimit: string;
  /** 起算日の種別 */
  startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日";
};

export type RehabilitationRecordInput = {
  content: string;
  endedAt: string;
  /** 入院のときに選ぶ費用の、診療行為コード。外来では会計依頼で入力する（BR-133） */
  procedureCode?: string | null | undefined;
  startedAt: string;
  /** 単位数。入院のときは必須 */
  units?: number | null | undefined;
};

/** 後遺障害診断書の内容。下書きでは、書きかけでもよい。症状固定日は、事故に登録した日になる。等級の欄はない（BR-361） */
export type ResidualCertificateInput = {
  diseaseNames: string;
  findings?: Array<ResidualFindingInput> | null | undefined;
  inpatientDays: number;
  inpatientFrom?: string | null | undefined;
  inpatientTo?: string | null | undefined;
  objectiveFindings?: string | null | undefined;
  occupation?: string | null | undefined;
  outpatientActualDays: number;
  outpatientFrom?: string | null | undefined;
  outpatientTo?: string | null | undefined;
  /** 前からあった障害。なければ「なし」 */
  preExisting?: string | null | undefined;
  /** 症状が重くなる、または軽くなる見通し */
  prospect?: string | null | undefined;
  subjectiveSymptoms?: string | null | undefined;
};

/** 部位ごとの所見。関節の可動域では、左右の両方の値が要る。ほかの種類では、所見が要る（BR-362） */
export type ResidualFindingInput = {
  activeLeft?: number | null | undefined;
  /** 自動の値（度）。自動の値だけのときは、description に理由を書く */
  activeRight?: number | null | undefined;
  description?: string | null | undefined;
  kind: "関節の可動域" | "短縮" | "変形" | "欠損" | "傷あと" | "神経と精神" | "視力" | "聴力" | "その他";
  /** 運動の種類（屈曲、伸展など）。可動域だけで使う */
  movement?: string | null | undefined;
  passiveLeft?: number | null | undefined;
  /** 他動の値（度） */
  passiveRight?: number | null | undefined;
  site: string;
};

export type RoomInput = {
  /** 一人あたりの面積（㎡）。差額ベッドにする病室では必要（UC-057 BR-146） */
  areaPerBed?: string | null | undefined;
  bedCount: number;
  memo?: string | null | undefined;
  name: string;
  roomCharge?: string | null | undefined;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

/** Rp の中の薬品または器材。施設薬剤、医薬品コード、器材コードのうち、一つだけを入れる */
export type RpItemInput = {
  billingQuantity?: string | null | undefined;
  /** 自由コメント。一包化などを書く（BR-085） */
  comment?: string | null | undefined;
  /** 用量 */
  dose: string;
  equipmentCode?: string | null | undefined;
  facilityMedicineId?: number | null | undefined;
  /** 「変更不可」か「患者希望」の一方だけを選べる（BR-079） */
  genericSubstitution?: "変更不可" | "患者希望" | null | undefined;
  /** 持参薬 */
  isBroughtIn?: boolean | null | undefined;
  /** 自由コメントを処方箋の備考欄に印字するか（BR-085） */
  isCommentPrinted?: boolean | null | undefined;
  /** 病棟の配置薬 */
  isWardStock?: boolean | null | undefined;
  /** 国のマスターのコード。セットで使う。その薬の、最初に登録した施設薬剤になる */
  medicineCode?: string | null | undefined;
  /** 変更不可の理由（A4） */
  noSubstitutionReason?: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null | undefined;
  /** 処方の対象薬で、一部保険外療養の判断（UC-035）。後から入力してもよい */
  otcJudgement?: OtcJudgementInput | null | undefined;
  /** 医療上必要な理由 */
  selectedTreatmentReason?: string | null | undefined;
  /** 単位。省けば、施設薬剤または器材の単位 */
  unit?: string | null | undefined;
};

/** 1 日の中の、1 回の投与。時刻か時点のどちらかを入れる */
export type RpTimingInput = {
  scheduledTime?: string | null | undefined;
  timing?: "起床時" | "朝" | "昼" | "夕" | "眠前" | null | undefined;
};

export type SelfPayStandardInput = {
  validFrom: string;
  validTo?: string | null | undefined;
  yenPerPoint: string;
};

export type SessionInput = {
  /** 実日数に数えるか */
  countsAsVisitDay?: boolean | null | undefined;
  doctorId: number;
  /** 同じ日の同じ来院目的で、もう一度受け付ける。省けば断る（BR-030） */
  isRepeatVisit?: boolean | null | undefined;
  /** 当日の備考。この受付だけで有効（BR-031） */
  patientMemo?: string | null | undefined;
  scheduledAt: string;
  visitPurposeId: number;
};

/** 続きを読む位置。すでに読んだ中で、最後の受付の日時と番号 */
export type SessionPositionInput = {
  id: number;
  scheduledAt: string;
};

export type SimulatedReturnInput = {
  reasons: Array<SimulatedReturnReasonInput>;
  receiptNumber: number;
};

export type SimulatedReturnReasonInput = {
  /** 返戻区分。1～3 は原審査、4～9 は再審査 */
  category: number;
  /** 返戻事由コード */
  code: string;
  supplement?: string | null | undefined;
  text: string;
};

export type SimulatedReviewInput = {
  /** 患者番号を書かずに、元のレセプトが見つからない場面を再現する */
  hidesPatientNumber?: boolean | null | undefined;
  insurerChangedOn?: string | null | undefined;
  /** 診療行為、医薬品、特定器材のコード */
  itemCode?: string | null | undefined;
  itemName?: string | null | undefined;
  newInsurerNumber?: string | null | undefined;
  newNumber?: string | null | undefined;
  newSymbol?: string | null | undefined;
  pointDifference?: number | null | undefined;
  reason?: string | null | undefined;
  reasonCode?: string | null | undefined;
  receiptNumber: number;
};

export type SpecialNoteInput = {
  /** コードと略号（例：「10 第三」） */
  code: string;
  endDate?: string | null | undefined;
  startDate: string;
};

/** 変更できる内容だけを持つ。メールアドレスとロールは変更できない（BR-004） */
export type StaffChangeInput = {
  departmentId?: number | null | undefined;
  joinedOn?: string | null | undefined;
  kana?: string | null | undefined;
  name: string;
  narcoticLicenseNumber?: string | null | undefined;
  occupation?: string | null | undefined;
  retiredOn?: string | null | undefined;
};

export type StaffInput = {
  departmentId?: number | null | undefined;
  email: string;
  joinedOn?: string | null | undefined;
  kana?: string | null | undefined;
  name: string;
  narcoticLicenseNumber?: string | null | undefined;
  occupation?: string | null | undefined;
  role: "医師" | "職員";
};

export type StartDateFactsInput = {
  /** 悪性腫瘍または指定難病である。間隔の基準が 1 か月になる（BR-048） */
  isMalignancyOrIntractableDisease?: boolean | null | undefined;
  /** 前の病気が治った後に、再び発病した（A2） */
  isRecurrenceAfterCure?: boolean | null | undefined;
};

/** 欄の例外。診療行為、特定器材、区分番号のうち、一つだけを入れる */
export type StatementColumnExceptionInput = {
  equipmentCode?: string | null | undefined;
  /** 根拠となる取り決め */
  note?: string | null | undefined;
  procedureCode?: string | null | undefined;
  /** その区分のすべての診療行為に当てはまる */
  sectionCode?: string | null | undefined;
  /** 技術か薬剤等 */
  statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事";
};

/** 症状詳記。四つの項目は、すべて必須（BR-200） */
export type SymptomDescriptionInput = {
  /** 主たる疾患の臨床症状 */
  clinicalSymptoms: string;
  /** 主たる疾患の診察・検査所見 */
  findings: string;
  /** この保険のレセプトだけに載せる。空なら「すべて」（BR-201） */
  insuranceCombinationId?: number | null | undefined;
  monthFrom: string;
  monthTo?: string | null | undefined;
  /** 主な治療行為の必要性 */
  necessity: string;
  /** 主な治療行為の経過 */
  progress: string;
  scope: "外来" | "入院";
};

/** 交通事故の内容。加害者の氏名、住所、車両番号は登録しない（BR-314） */
export type TrafficAccidentInput = {
  accidentDate: string;
  /** 時刻（例：18:30） */
  accidentTime?: string | null | undefined;
  counterpart?: "保険あり" | "保険なし" | "逃げた" | "相手がいない" | "不明" | null | undefined;
  /** 自院の初診日。省けば今日 */
  firstVisitOn?: string | null | undefined;
  injuredSite?: string | null | undefined;
  /** 備考。文書には載せない */
  memo?: string | null | undefined;
  place?: string | null | undefined;
  policeReport?: "人身事故" | "物損事故" | "届出なし" | "不明" | null | undefined;
  previousFirstVisitOn?: string | null | undefined;
  previousInstitution?: string | null | undefined;
  situation?: "歩行中" | "自転車" | "運転中" | "同乗中" | "その他" | null | undefined;
  workRelation: "仕事中" | "通勤中" | "どちらでもない" | "不明";
};

export type TransferInput = {
  bedPosition?: number | null | undefined;
  /** 移動する日時 */
  movedAt: string;
  /** 変更後の室料差額。空なら、病室に登録した額を使う */
  roomCharge?: string | null | undefined;
  /** 病室。予定の段階では空でもよい */
  roomId?: number | null | undefined;
  wardId: number;
};

/** 輸血。開始日が予定日になる */
export type TransfusionInput = {
  /** 保存した同意書 */
  consentFileId?: number | null | undefined;
  /** 緊急の理由。緊急のときに入れる（A2） */
  emergencyReason?: string | null | undefined;
  /** 採用薬の血液製剤。facilityMedicines の bloodKind があるもの */
  facilityMedicineId: number;
  /** 血液型が確定しているか。医師が確認して入れる */
  isBloodTypeConfirmed: boolean;
  /** 予定時刻。「09:00」の形 */
  scheduledTime: string;
  /** 単位数 */
  units: number;
};

export type UninsuredChargeInput = {
  nonInsuredServiceId: number;
  /** 差額ベッドのときの病室 */
  roomId?: number | null | undefined;
};

/** BR-147：複数の費用を、一度に説明して同意を得られる */
export type UninsuredExplanationInput = {
  charges: Array<UninsuredChargeInput>;
  /** 入院中の費用のときに入れる。差額ベッドでは必要 */
  hospitalizationId?: number | null | undefined;
  /** 病棟管理の都合による入室か（BR-146） */
  isForWardConvenience?: boolean | null | undefined;
  /** 治療上、個室が必要か（BR-146） */
  isMedicallyNecessary?: boolean | null | undefined;
  patientId: number;
};

export type UnverifiedInsuranceInput = {
  /** 負担割合。不詳のときに選ぶ。過去の資格なら省くと、過去と同じにする */
  burdenRate?: number | null | undefined;
  /** 保険制度。不詳のときに、レセプトの種類と提出先を決めるために選ぶ。過去の資格なら省く */
  insuranceSystem?: "協会" | "組合" | "共済" | "国保" | "後期高齢者" | "国保（特別療養費）" | "後期高齢者（特別療養費）" | "公害" | "自費" | null | undefined;
  /** 過去の資格で請求して返戻になったか。不詳の書き方に変える（BR-255） */
  isReturned?: boolean | null | undefined;
  /** 本人か家族か。不詳のときに選ぶ */
  relationship?: "本人" | "家族" | null | undefined;
};

export type VisitPurposeInput = {
  name: string;
  sortOrder: number;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
};

export type WardInput = {
  isCommunityCare: boolean;
  /** DPC の対象病棟かどうか */
  isDpc?: boolean | null | undefined;
  name: string;
  validFrom?: string | null | undefined;
  validTo?: string | null | undefined;
  wardType: "一般" | "療養" | "地域包括ケア" | "回復期リハ" | "障害者施設等" | "緩和ケア" | "精神" | "その他";
};

export type WardMeasurementRowInput = {
  patientId: number;
  recordedAt?: string | null | undefined;
  values: Array<MeasurementValueInput>;
};

export type WardPlanInput = {
  /** 横の升目の数。4～40 */
  columns: number;
  items: Array<WardPlanItemInput>;
  /** 縦の升目の数。4～40 */
  rows: number;
};

export type WardPlanItemInput = {
  height: number;
  kind: "病室" | "ナースステーション" | "その他";
  /** 「その他」では必要。20 文字まで */
  label?: string | null | undefined;
  /** 病室のときに付ける。どの版の id でもよい */
  roomId?: number | null | undefined;
  width: number;
  x: number;
  y: number;
};

export type StartGuideAiMutationVariables = Exact<{ [key: string]: never; }>;


export type StartGuideAiMutation = { startGuideAi: boolean };

export type VerifyDemoPerformerMutationVariables = Exact<{
  password: string;
}>;


export type VerifyDemoPerformerMutation = { verifyPerformer: string };

export type LogoutMutationVariables = Exact<{
  refreshToken: string;
}>;


export type LogoutMutation = { logout: boolean };

export type RefreshLoginMutationVariables = Exact<{
  refreshToken: string;
}>;


export type RefreshLoginMutation = { refreshLogin: { accessToken: string } };

export type HomeQueryVariables = Exact<{ [key: string]: never; }>;


export type HomeQuery = { home: { staff: { id: number, name: string, role: "医師" | "職員", occupation: string | null }, medicalInstitution: { name: string } } };

export type LoginMutationVariables = Exact<{
  email: string;
  password: string;
  otp: string;
}>;


export type LoginMutation = { login: { accessToken: string, refreshToken: string, medicalInstitutions: Array<{ id: number, name: string }> } };

export type PatientBandQueryVariables = Exact<{
  patientId: number;
  today: string;
}>;


export type PatientBandQuery = { patient: { age: string | null, hasSameName: boolean, alerts: { allergyNames: Array<string>, hasInfection: boolean }, patient: { id: number, patientNumber: string, name: string, kana: string, formerName: string | null, birthDate: string | null, sex: "男" | "女" | "不明", postalCode: string | null, address: string | null, phoneNumber: string | null, note: string | null, isTest: boolean, diedAt: string | null } }, patientInsurances: { current: { burdenRate: number, insurance: { insuranceSystem: "協会" | "組合" | "共済" | "国保" | "後期高齢者" | "国保（特別療養費）" | "後期高齢者（特別療養費）" | "公害" | "自費" } } | null }, sessions: Array<{ session: { id: number, status: "受付" | "診察中" | "会計待" | "会計済" } }>, patientTrafficAccidents: Array<{ accident: { id: number } }> };

export type RegisterTrafficAccidentMutationVariables = Exact<{
  patientId: number;
  input: TrafficAccidentInput;
  accidentInsuranceId?: number | null | undefined;
  acceptsSameDate?: boolean | null | undefined;
}>;


export type RegisterTrafficAccidentMutation = { registerTrafficAccident: { accident: { id: number } } };

export type ChangeTrafficAccidentMutationVariables = Exact<{
  id: number;
  input: TrafficAccidentInput;
}>;


export type ChangeTrafficAccidentMutation = { changeTrafficAccident: { accident: { id: number } } };

export type AutoInsurersQueryVariables = Exact<{ [key: string]: never; }>;


export type AutoInsurersQuery = { autoInsurers: Array<{ id: number, name: string }> };

export type RegisterAutoInsurerMutationVariables = Exact<{
  input: AutoInsurerInput;
}>;


export type RegisterAutoInsurerMutation = { registerAutoInsurer: { id: number } };

export type AddAccidentInsurerMutationVariables = Exact<{
  accidentId: number;
  input: AccidentInsurerInput;
}>;


export type AddAccidentInsurerMutation = { addAccidentInsurer: { accident: { id: number } } };

export type ChangeAccidentInsurerMutationVariables = Exact<{
  id: number;
  input: AccidentInsurerInput;
}>;


export type ChangeAccidentInsurerMutation = { changeAccidentInsurer: { accident: { id: number } } };

export type RegisterDisclosureConsentMutationVariables = Exact<{
  accidentId: number;
  input: DisclosureConsentInput;
}>;


export type RegisterDisclosureConsentMutation = { registerDisclosureConsent: { accident: { id: number } } };

export type RecordInsurerContactMutationVariables = Exact<{
  accidentId: number;
  input: InsurerContactInput;
}>;


export type RecordInsurerContactMutation = { recordInsurerContact: { accident: { id: number } } };

export type TrafficAccidentListQueryVariables = Exact<{ [key: string]: never; }>;


export type TrafficAccidentListQuery = { trafficAccidentList: { hasMore: boolean, accidents: Array<{ patient: { id: number, patientNumber: string, name: string, kana: string }, accident: { id: number, accidentDate: string, status: "治療中" | "治癒" | "症状固定" | "転医" | "中止" | "死亡" }, route: { insurerName: string | null, route: { method: "確認中" | "一括対応" | "窓口で全額" | "健康保険" | "労災" } }, tasks: Array<{ kind: "支払方法が未定" | "仕事中か不明" | "同意書がない" | "傷病届が未提出" | "書類が未交付" | "請求の期限が近い", message: string, days: number | null }> }> } };

export type CertificateFieldsFragment = { doctorName: string, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", doctorId: number, periodStart: string, periodEnd: string, treatmentStartedOn: string, inpatientFrom: string | null, inpatientTo: string | null, inpatientDays: number, outpatientFrom: string | null, outpatientTo: string | null, outpatientActualDays: number, course: string, findings: string | null, initialConsciousness: string, preExisting: string, fixationKind: string | null, fixationFrom: string | null, fixationTo: string | null, attendantReason: string | null, attendantFrom: string | null, attendantTo: string | null, residualDisability: "なし" | "あり" | "未定", outcome: "治癒" | "継続" | "転医" | "中止" | "死亡", healedOn: string | null, confirmedAt: string | null }, diseases: Array<{ patientDiseaseId: number, displayName: string, startedOn: string }> };

export type FindingFieldsFragment = { kind: "関節の可動域" | "短縮" | "変形" | "欠損" | "傷あと" | "神経と精神" | "視力" | "聴力" | "その他", site: string, movement: string | null, passiveRight: number | null, passiveLeft: number | null, activeRight: number | null, activeLeft: number | null, description: string | null };

export type ResidualCertificateFieldsFragment = { doctorName: string, needsRevision: boolean, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", symptomFixedOn: string, occupation: string | null, diseaseNames: string, inpatientDays: number, outpatientActualDays: number, preExisting: string, subjectiveSymptoms: string, objectiveFindings: string, prospect: string, confirmedAt: string | null, handedOn: string | null, handedTo: "患者" | "保険会社" | null }, findings: Array<{ kind: "関節の可動域" | "短縮" | "変形" | "欠損" | "傷あと" | "神経と精神" | "視力" | "聴力" | "その他", site: string, movement: string | null, passiveRight: number | null, passiveLeft: number | null, activeRight: number | null, activeLeft: number | null, description: string | null }> };

export type TrafficAccidentFieldsFragment = { calculatedTotal: string | null, notices: Array<string>, accident: { id: number, patientId: number, status: "治療中" | "治癒" | "症状固定" | "転医" | "中止" | "死亡", accidentDate: string, accidentTime: string | null, firstVisitOn: string, workRelation: "仕事中" | "通勤中" | "どちらでもない" | "不明", situation: "歩行中" | "自転車" | "運転中" | "同乗中" | "その他" | null, counterpart: "保険あり" | "保険なし" | "逃げた" | "相手がいない" | "不明", policeReport: "人身事故" | "物損事故" | "届出なし" | "不明", place: string | null, injuredSite: string | null, previousInstitution: string | null, previousFirstVisitOn: string | null, memo: string | null, endedOn: string | null, endedBy: number | null, endChangedReason: string | null }, routes: Array<{ insuranceName: string, insurerName: string | null, explainedByName: string | null, route: { id: number, method: "確認中" | "一括対応" | "窓口で全額" | "健康保険" | "労災", startDate: string, endDate: string | null, endReason: "決定" | "保険会社がやめた" | "患者が希望した" | "登録を間違えた" | "治療が終わった" | "その他" | null, endNote: string | null, correctionNote: string | null, coveredRange: string | null, explainedOn: string | null, illnessReportStatus: "未提出" | "提出済" | null, illnessReportOn: string | null, copaymentPayer: "患者" | "保険会社" | null, trafficAccidentInsurerId: number | null } }>, insurers: Array<{ accidentInsurer: { id: number, autoInsurerId: number, role: "相手の任意保険" | "相手の自賠責" | "患者の人身傷害保険", claimNumber: string | null, policyNumber: string | null, contactPerson: string | null, contactPhone: string | null }, autoInsurer: { name: string } }>, consents: Array<{ insurerName: string, documents: Array<"診断書" | "診療報酬明細書" | "後遺障害診断書" | "画像" | "照会への回答">, consent: { id: number, trafficAccidentInsurerId: number, consentedOn: string, signer: "本人" | "家族" | "法定代理人", revokedOn: string | null } }>, contacts: Array<{ insurerName: string | null, staffName: string, contact: { id: number, contactedAt: string, direction: "受けた" | "かけた", kind: "一括対応の開始" | "一括対応の終了" | "治療の照会" | "減額の申し入れ" | "入金の問い合わせ" | "その他", content: string } }>, certificates: Array<{ doctorName: string, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", doctorId: number, periodStart: string, periodEnd: string, treatmentStartedOn: string, inpatientFrom: string | null, inpatientTo: string | null, inpatientDays: number, outpatientFrom: string | null, outpatientTo: string | null, outpatientActualDays: number, course: string, findings: string | null, initialConsciousness: string, preExisting: string, fixationKind: string | null, fixationFrom: string | null, fixationTo: string | null, attendantReason: string | null, attendantFrom: string | null, attendantTo: string | null, residualDisability: "なし" | "あり" | "未定", outcome: "治癒" | "継続" | "転医" | "中止" | "死亡", healedOn: string | null, confirmedAt: string | null }, diseases: Array<{ patientDiseaseId: number, displayName: string, startedOn: string }> }>, residualCertificates: Array<{ doctorName: string, needsRevision: boolean, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", symptomFixedOn: string, occupation: string | null, diseaseNames: string, inpatientDays: number, outpatientActualDays: number, preExisting: string, subjectiveSymptoms: string, objectiveFindings: string, prospect: string, confirmedAt: string | null, handedOn: string | null, handedTo: "患者" | "保険会社" | null }, findings: Array<{ kind: "関節の可動域" | "短縮" | "変形" | "欠損" | "傷あと" | "神経と精神" | "視力" | "聴力" | "その他", site: string, movement: string | null, passiveRight: number | null, passiveLeft: number | null, activeRight: number | null, activeLeft: number | null, description: string | null }> }>, deadlines: Array<{ kind: "傷害" | "後遺障害", lastDay: string, daysLeft: number }> };

export type PatientTrafficAccidentsQueryVariables = Exact<{
  patientId: number;
}>;


export type PatientTrafficAccidentsQuery = { patientTrafficAccidents: Array<{ calculatedTotal: string | null, notices: Array<string>, accident: { id: number, patientId: number, status: "治療中" | "治癒" | "症状固定" | "転医" | "中止" | "死亡", accidentDate: string, accidentTime: string | null, firstVisitOn: string, workRelation: "仕事中" | "通勤中" | "どちらでもない" | "不明", situation: "歩行中" | "自転車" | "運転中" | "同乗中" | "その他" | null, counterpart: "保険あり" | "保険なし" | "逃げた" | "相手がいない" | "不明", policeReport: "人身事故" | "物損事故" | "届出なし" | "不明", place: string | null, injuredSite: string | null, previousInstitution: string | null, previousFirstVisitOn: string | null, memo: string | null, endedOn: string | null, endedBy: number | null, endChangedReason: string | null }, routes: Array<{ insuranceName: string, insurerName: string | null, explainedByName: string | null, route: { id: number, method: "確認中" | "一括対応" | "窓口で全額" | "健康保険" | "労災", startDate: string, endDate: string | null, endReason: "決定" | "保険会社がやめた" | "患者が希望した" | "登録を間違えた" | "治療が終わった" | "その他" | null, endNote: string | null, correctionNote: string | null, coveredRange: string | null, explainedOn: string | null, illnessReportStatus: "未提出" | "提出済" | null, illnessReportOn: string | null, copaymentPayer: "患者" | "保険会社" | null, trafficAccidentInsurerId: number | null } }>, insurers: Array<{ accidentInsurer: { id: number, autoInsurerId: number, role: "相手の任意保険" | "相手の自賠責" | "患者の人身傷害保険", claimNumber: string | null, policyNumber: string | null, contactPerson: string | null, contactPhone: string | null }, autoInsurer: { name: string } }>, consents: Array<{ insurerName: string, documents: Array<"診断書" | "診療報酬明細書" | "後遺障害診断書" | "画像" | "照会への回答">, consent: { id: number, trafficAccidentInsurerId: number, consentedOn: string, signer: "本人" | "家族" | "法定代理人", revokedOn: string | null } }>, contacts: Array<{ insurerName: string | null, staffName: string, contact: { id: number, contactedAt: string, direction: "受けた" | "かけた", kind: "一括対応の開始" | "一括対応の終了" | "治療の照会" | "減額の申し入れ" | "入金の問い合わせ" | "その他", content: string } }>, certificates: Array<{ doctorName: string, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", doctorId: number, periodStart: string, periodEnd: string, treatmentStartedOn: string, inpatientFrom: string | null, inpatientTo: string | null, inpatientDays: number, outpatientFrom: string | null, outpatientTo: string | null, outpatientActualDays: number, course: string, findings: string | null, initialConsciousness: string, preExisting: string, fixationKind: string | null, fixationFrom: string | null, fixationTo: string | null, attendantReason: string | null, attendantFrom: string | null, attendantTo: string | null, residualDisability: "なし" | "あり" | "未定", outcome: "治癒" | "継続" | "転医" | "中止" | "死亡", healedOn: string | null, confirmedAt: string | null }, diseases: Array<{ patientDiseaseId: number, displayName: string, startedOn: string }> }>, residualCertificates: Array<{ doctorName: string, needsRevision: boolean, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", symptomFixedOn: string, occupation: string | null, diseaseNames: string, inpatientDays: number, outpatientActualDays: number, preExisting: string, subjectiveSymptoms: string, objectiveFindings: string, prospect: string, confirmedAt: string | null, handedOn: string | null, handedTo: "患者" | "保険会社" | null }, findings: Array<{ kind: "関節の可動域" | "短縮" | "変形" | "欠損" | "傷あと" | "神経と精神" | "視力" | "聴力" | "その他", site: string, movement: string | null, passiveRight: number | null, passiveLeft: number | null, activeRight: number | null, activeLeft: number | null, description: string | null }> }>, deadlines: Array<{ kind: "傷害" | "後遺障害", lastDay: string, daysLeft: number }> }> };

export type AmountFieldsFragment = { technical: string, medicine: string, examination: string, other: string, total: string };

export type AccidentMonthFieldsFragment = { treatmentMonth: string, scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, isOngoing: boolean, billedAmount: string, insurerName: string | null, revisedAmount: string | null, difference: string | null, amounts: { technical: string, medicine: string, examination: string, other: string, total: string }, missing: Array<{ kind: "会計が未確定" | "計算基準がない" | "診断書がない" | "診断書が下書き" | "同意書がない", message: string, assignee: string }>, route: { id: number, method: "確認中" | "一括対応" | "窓口で全額" | "健康保険" | "労災", startDate: string, endDate: string | null, patientTrafficAccidentId: number, copaymentPayer: "患者" | "保険会社" | null, trafficAccidentInsurerId: number | null }, patientPayment: { billedAmount: string, paidAmount: string, insurerPaidAmount: string, balance: string } | null, statement: { id: number, version: number, status: "作成中" | "確定" | "送付済" | "交付済" | "一部入金" | "入金済" | "取消済", purpose: "一括対応の請求" | "患者に交付" | "委任による請求" | "一部負担金の請求" | "第三者行為の写し", scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, technicalPoints: number, medicinePoints: number, technicalUnitPrice: string, medicineUnitPrice: string, technicalRatePercent: number, examinationAmount: string, billedAmount: string, sentOn: string | null, dueOn: string | null, needsRevision: boolean, accidentPaymentRouteId: number, accidentCertificateId: number | null, trafficAccidentInsurerId: number | null, shortfallHandling: "再請求する" | "応じる" | "患者に請求する" | "次の請求に回す" | "保険会社に返す" | null, shortfallReason: string | null } | null, collection: { paidAmount: string, remainingAmount: string, overpaidAmount: string, needsHandling: boolean, lateDays: number, delay: "黄" | "赤" | null, payments: Array<{ amount: string, isCanceled: boolean, payment: { id: number, paidOn: string } }> } | null };

export type StatementFieldsFragment = { id: number, version: number, status: "作成中" | "確定" | "送付済" | "交付済" | "一部入金" | "入金済" | "取消済", purpose: "一括対応の請求" | "患者に交付" | "委任による請求" | "一部負担金の請求" | "第三者行為の写し", scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, technicalPoints: number, medicinePoints: number, technicalUnitPrice: string, medicineUnitPrice: string, technicalRatePercent: number, examinationAmount: string, billedAmount: string, sentOn: string | null, dueOn: string | null, needsRevision: boolean, accidentPaymentRouteId: number, accidentCertificateId: number | null, trafficAccidentInsurerId: number | null, shortfallHandling: "再請求する" | "応じる" | "患者に請求する" | "次の請求に回す" | "保険会社に返す" | null, shortfallReason: string | null };

export type AccidentMonthsQueryVariables = Exact<{
  accidentId: number;
}>;


export type AccidentMonthsQuery = { accidentMonths: Array<{ treatmentMonth: string, scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, isOngoing: boolean, billedAmount: string, insurerName: string | null, revisedAmount: string | null, difference: string | null, amounts: { technical: string, medicine: string, examination: string, other: string, total: string }, missing: Array<{ kind: "会計が未確定" | "計算基準がない" | "診断書がない" | "診断書が下書き" | "同意書がない", message: string, assignee: string }>, route: { id: number, method: "確認中" | "一括対応" | "窓口で全額" | "健康保険" | "労災", startDate: string, endDate: string | null, patientTrafficAccidentId: number, copaymentPayer: "患者" | "保険会社" | null, trafficAccidentInsurerId: number | null }, patientPayment: { billedAmount: string, paidAmount: string, insurerPaidAmount: string, balance: string } | null, statement: { id: number, version: number, status: "作成中" | "確定" | "送付済" | "交付済" | "一部入金" | "入金済" | "取消済", purpose: "一括対応の請求" | "患者に交付" | "委任による請求" | "一部負担金の請求" | "第三者行為の写し", scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, technicalPoints: number, medicinePoints: number, technicalUnitPrice: string, medicineUnitPrice: string, technicalRatePercent: number, examinationAmount: string, billedAmount: string, sentOn: string | null, dueOn: string | null, needsRevision: boolean, accidentPaymentRouteId: number, accidentCertificateId: number | null, trafficAccidentInsurerId: number | null, shortfallHandling: "再請求する" | "応じる" | "患者に請求する" | "次の請求に回す" | "保険会社に返す" | null, shortfallReason: string | null } | null, collection: { paidAmount: string, remainingAmount: string, overpaidAmount: string, needsHandling: boolean, lateDays: number, delay: "黄" | "赤" | null, payments: Array<{ amount: string, isCanceled: boolean, payment: { id: number, paidOn: string } }> } | null }> };

export type PatientAccidentDatesQueryVariables = Exact<{
  patientId: number;
}>;


export type PatientAccidentDatesQuery = { patientTrafficAccidents: Array<{ accident: { id: number, accidentDate: string } }> };

export type PrepareAccidentCertificateQueryVariables = Exact<{
  accidentId: number;
  from: string;
  to: string;
}>;


export type PrepareAccidentCertificateQuery = { prepareAccidentCertificate: { certificate: { id: number, status: "下書き" | "確定" | "差し替え済", doctorId: number, periodStart: string, periodEnd: string, treatmentStartedOn: string, inpatientDays: number, outpatientActualDays: number, course: string, findings: string | null, initialConsciousness: string, preExisting: string, fixationKind: string | null, fixationFrom: string | null, fixationTo: string | null, attendantReason: string | null, attendantFrom: string | null, attendantTo: string | null, residualDisability: "なし" | "あり" | "未定", outcome: "治癒" | "継続" | "転医" | "中止" | "死亡", healedOn: string | null }, diseases: Array<{ patientDiseaseId: number }>, previous: { certificate: { periodStart: string, course: string } } | null, recorded: { inpatientDays: number, outpatientActualDays: number, inpatientFrom: string | null, inpatientTo: string | null, outpatientFrom: string | null, outpatientTo: string | null } } };

export type SaveAccidentCertificateMutationVariables = Exact<{
  accidentId: number;
  id?: number | null | undefined;
  input: AccidentCertificateInput;
}>;


export type SaveAccidentCertificateMutation = { saveAccidentCertificate: { certificate: { id: number } } };

export type ConfirmAccidentCertificateMutationVariables = Exact<{
  id: number;
}>;


export type ConfirmAccidentCertificateMutation = { confirmAccidentCertificate: { certificate: { id: number } } };

export type AccidentCertificateDocumentQueryVariables = Exact<{
  id: number;
}>;


export type AccidentCertificateDocumentQuery = { accidentCertificate: { patientName: string, patientBirthDate: string | null, patientAddress: string | null, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, certificate: { doctorName: string, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", doctorId: number, periodStart: string, periodEnd: string, treatmentStartedOn: string, inpatientFrom: string | null, inpatientTo: string | null, inpatientDays: number, outpatientFrom: string | null, outpatientTo: string | null, outpatientActualDays: number, course: string, findings: string | null, initialConsciousness: string, preExisting: string, fixationKind: string | null, fixationFrom: string | null, fixationTo: string | null, attendantReason: string | null, attendantFrom: string | null, attendantTo: string | null, residualDisability: "なし" | "あり" | "未定", outcome: "治癒" | "継続" | "転医" | "中止" | "死亡", healedOn: string | null, confirmedAt: string | null }, diseases: Array<{ patientDiseaseId: number, displayName: string, startedOn: string }> } } };

export type CertificateDocumentFieldsFragment = { patientName: string, patientBirthDate: string | null, patientAddress: string | null, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, certificate: { doctorName: string, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", doctorId: number, periodStart: string, periodEnd: string, treatmentStartedOn: string, inpatientFrom: string | null, inpatientTo: string | null, inpatientDays: number, outpatientFrom: string | null, outpatientTo: string | null, outpatientActualDays: number, course: string, findings: string | null, initialConsciousness: string, preExisting: string, fixationKind: string | null, fixationFrom: string | null, fixationTo: string | null, attendantReason: string | null, attendantFrom: string | null, attendantTo: string | null, residualDisability: "なし" | "あり" | "未定", outcome: "治癒" | "継続" | "転医" | "中止" | "死亡", healedOn: string | null, confirmedAt: string | null }, diseases: Array<{ patientDiseaseId: number, displayName: string, startedOn: string }> } };

export type EndAccidentTreatmentMutationVariables = Exact<{
  accidentId: number;
  status: "治療中" | "治癒" | "症状固定" | "転医" | "中止" | "死亡";
  on: string;
  changedReason?: string | null | undefined;
}>;


export type EndAccidentTreatmentMutation = { endAccidentTreatment: { notices: Array<string> } };

export type ResumeAccidentTreatmentMutationVariables = Exact<{
  accidentId: number;
  reason: string;
}>;


export type ResumeAccidentTreatmentMutation = { resumeAccidentTreatment: { notices: Array<string> } };

export type PrepareResidualCertificateQueryVariables = Exact<{
  accidentId: number;
}>;


export type PrepareResidualCertificateQuery = { prepareResidualCertificate: { accidentDate: string, certificate: { id: number, status: "下書き" | "確定" | "差し替え済", occupation: string | null, diseaseNames: string, inpatientDays: number, outpatientActualDays: number, preExisting: string, subjectiveSymptoms: string, objectiveFindings: string, prospect: string, symptomFixedOn: string }, findings: Array<{ kind: "関節の可動域" | "短縮" | "変形" | "欠損" | "傷あと" | "神経と精神" | "視力" | "聴力" | "その他", site: string, movement: string | null, passiveRight: number | null, passiveLeft: number | null, activeRight: number | null, activeLeft: number | null, description: string | null }>, recorded: { inpatientFrom: string | null, inpatientTo: string | null, outpatientFrom: string | null, outpatientTo: string | null } } };

export type SaveResidualCertificateMutationVariables = Exact<{
  accidentId: number;
  id?: number | null | undefined;
  input: ResidualCertificateInput;
}>;


export type SaveResidualCertificateMutation = { saveResidualCertificate: { certificate: { id: number } } };

export type ConfirmResidualCertificateMutationVariables = Exact<{
  id: number;
}>;


export type ConfirmResidualCertificateMutation = { confirmResidualCertificate: { certificate: { id: number } } };

export type RecordResidualHandoverMutationVariables = Exact<{
  id: number;
  to: "患者" | "保険会社";
  on: string;
  accidentInsurerId?: number | null | undefined;
}>;


export type RecordResidualHandoverMutation = { recordResidualCertificateHandover: { certificate: { id: number } } };

export type ResidualCertificateDocumentQueryVariables = Exact<{
  id: number;
}>;


export type ResidualCertificateDocumentQuery = { residualCertificate: { accidentDate: string, patientName: string, patientBirthDate: string | null, patientAddress: string | null, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, certificate: { doctorName: string, needsRevision: boolean, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", symptomFixedOn: string, occupation: string | null, diseaseNames: string, inpatientDays: number, outpatientActualDays: number, preExisting: string, subjectiveSymptoms: string, objectiveFindings: string, prospect: string, confirmedAt: string | null, handedOn: string | null, handedTo: "患者" | "保険会社" | null }, findings: Array<{ kind: "関節の可動域" | "短縮" | "変形" | "欠損" | "傷あと" | "神経と精神" | "視力" | "聴力" | "その他", site: string, movement: string | null, passiveRight: number | null, passiveLeft: number | null, activeRight: number | null, activeLeft: number | null, description: string | null }> } } };

export type InsurerClaimsQueryVariables = Exact<{ [key: string]: never; }>;


export type InsurerClaimsQuery = { insurerClaims: Array<{ isLate: boolean, claimNumber: string | null, patient: { id: number, patientNumber: string, name: string, kana: string }, accident: { id: number }, insurer: { id: number, name: string }, month: { treatmentMonth: string, scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, isOngoing: boolean, billedAmount: string, insurerName: string | null, revisedAmount: string | null, difference: string | null, amounts: { technical: string, medicine: string, examination: string, other: string, total: string }, missing: Array<{ kind: "会計が未確定" | "計算基準がない" | "診断書がない" | "診断書が下書き" | "同意書がない", message: string, assignee: string }>, route: { id: number, method: "確認中" | "一括対応" | "窓口で全額" | "健康保険" | "労災", startDate: string, endDate: string | null, patientTrafficAccidentId: number, copaymentPayer: "患者" | "保険会社" | null, trafficAccidentInsurerId: number | null }, patientPayment: { billedAmount: string, paidAmount: string, insurerPaidAmount: string, balance: string } | null, statement: { id: number, version: number, status: "作成中" | "確定" | "送付済" | "交付済" | "一部入金" | "入金済" | "取消済", purpose: "一括対応の請求" | "患者に交付" | "委任による請求" | "一部負担金の請求" | "第三者行為の写し", scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, technicalPoints: number, medicinePoints: number, technicalUnitPrice: string, medicineUnitPrice: string, technicalRatePercent: number, examinationAmount: string, billedAmount: string, sentOn: string | null, dueOn: string | null, needsRevision: boolean, accidentPaymentRouteId: number, accidentCertificateId: number | null, trafficAccidentInsurerId: number | null, shortfallHandling: "再請求する" | "応じる" | "患者に請求する" | "次の請求に回す" | "保険会社に返す" | null, shortfallReason: string | null } | null, collection: { paidAmount: string, remainingAmount: string, overpaidAmount: string, needsHandling: boolean, lateDays: number, delay: "黄" | "赤" | null, payments: Array<{ amount: string, isCanceled: boolean, payment: { id: number, paidOn: string } }> } | null } }> };

export type ConfirmAccidentStatementsMutationVariables = Exact<{
  inputs: Array<AccidentStatementInput> | AccidentStatementInput;
}>;


export type ConfirmAccidentStatementsMutation = { confirmAccidentStatements: Array<{ paymentRouteId: number, scope: "外来" | "入院", periodStart: string, reasons: Array<string> }> };

export type CancelInsurerPaymentMutationVariables = Exact<{
  id: number;
}>;


export type CancelInsurerPaymentMutation = { cancelInsurerPayment: { payment: { id: number } } };

export type RecordIllnessReportMutationVariables = Exact<{
  routeId: number;
  on: string;
}>;


export type RecordIllnessReportMutation = { recordIllnessReport: { accident: { id: number } } };

export type RevokeDisclosureConsentMutationVariables = Exact<{
  id: number;
  on: string;
}>;


export type RevokeDisclosureConsentMutation = { revokeDisclosureConsent: { accident: { id: number } } };

export type RegisterInsurerPaymentMutationVariables = Exact<{
  input: InsurerPaymentInput;
}>;


export type RegisterInsurerPaymentMutation = { registerInsurerPayment: { payment: { id: number } } };

export type SettleStatementDifferenceMutationVariables = Exact<{
  id: number;
  handling: "再請求する" | "応じる" | "患者に請求する" | "次の請求に回す" | "保険会社に返す";
  reason: string;
}>;


export type SettleStatementDifferenceMutation = { settleStatementDifference: { id: number } };

export type DecidePaymentRouteMutationVariables = Exact<{
  accidentId: number;
  startDate: string;
  input: PaymentRouteInput;
}>;


export type DecidePaymentRouteMutation = { decidePaymentRoute: { accident: { id: number } } };

export type SwitchPaymentRouteMutationVariables = Exact<{
  accidentId: number;
  startDate: string;
  input: PaymentRouteInput;
  reason: "決定" | "保険会社がやめた" | "患者が希望した" | "登録を間違えた" | "治療が終わった" | "その他";
  note?: string | null | undefined;
}>;


export type SwitchPaymentRouteMutation = { switchPaymentRoute: { accident: { id: number } } };

export type PreviewRouteSwitchQueryVariables = Exact<{
  accidentId: number;
  startDate: string;
  input: PaymentRouteInput;
}>;


export type PreviewRouteSwitchQuery = { previewRouteSwitch: { blockers: Array<string>, accountings: Array<{ date: string, paidAmount: string, isSettledInBatch: boolean }>, calendars: Array<{ dates: Array<string>, paidAmount: string, calendar: { yearMonth: string, isLocked: boolean } }>, statements: Array<{ hasRest: boolean, statement: { id: number, periodStart: string, periodEnd: string } }> } };

export type PreviewAccidentStatementQueryVariables = Exact<{
  input: AccidentStatementInput;
}>;


export type PreviewAccidentStatementQuery = { previewAccidentStatement: { amounts: { technical: string, medicine: string, examination: string, other: string, total: string }, statement: { autoLiabilityStandardId: number | null, id: number, version: number, status: "作成中" | "確定" | "送付済" | "交付済" | "一部入金" | "入金済" | "取消済", purpose: "一括対応の請求" | "患者に交付" | "委任による請求" | "一部負担金の請求" | "第三者行為の写し", scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, technicalPoints: number, medicinePoints: number, technicalUnitPrice: string, medicineUnitPrice: string, technicalRatePercent: number, examinationAmount: string, billedAmount: string, sentOn: string | null, dueOn: string | null, needsRevision: boolean, accidentPaymentRouteId: number, accidentCertificateId: number | null, trafficAccidentInsurerId: number | null, shortfallHandling: "再請求する" | "応じる" | "患者に請求する" | "次の請求に回す" | "保険会社に返す" | null, shortfallReason: string | null }, header: { recipientName: string | null, recipientDepartment: string | null, contactPerson: string | null, claimNumber: string | null, policyNumber: string | null, patientName: string, patientNumber: string, patientBirthDate: string | null, accidentDate: string, diseaseNames: Array<string>, institutionName: string, institutionAddress: string, institutionPhoneNumber: string }, lines: Array<{ categoryCode: string | null, name: string, remark: string | null, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事" | "文書料", points: number | null, amount: string | null, times: number }>, missing: Array<{ kind: "会計が未確定" | "計算基準がない" | "診断書がない" | "診断書が下書き" | "同意書がない", message: string, assignee: string }>, patientPayment: { billedAmount: string, paidAmount: string, balance: string } | null, feeInvoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } | null } };

export type AccidentStatementQueryVariables = Exact<{
  id: number;
}>;


export type AccidentStatementQuery = { accidentStatement: { amounts: { technical: string, medicine: string, examination: string, other: string, total: string }, statement: { autoLiabilityStandardId: number | null, id: number, version: number, status: "作成中" | "確定" | "送付済" | "交付済" | "一部入金" | "入金済" | "取消済", purpose: "一括対応の請求" | "患者に交付" | "委任による請求" | "一部負担金の請求" | "第三者行為の写し", scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, technicalPoints: number, medicinePoints: number, technicalUnitPrice: string, medicineUnitPrice: string, technicalRatePercent: number, examinationAmount: string, billedAmount: string, sentOn: string | null, dueOn: string | null, needsRevision: boolean, accidentPaymentRouteId: number, accidentCertificateId: number | null, trafficAccidentInsurerId: number | null, shortfallHandling: "再請求する" | "応じる" | "患者に請求する" | "次の請求に回す" | "保険会社に返す" | null, shortfallReason: string | null }, header: { recipientName: string | null, recipientDepartment: string | null, contactPerson: string | null, claimNumber: string | null, policyNumber: string | null, patientName: string, patientNumber: string, patientBirthDate: string | null, accidentDate: string, diseaseNames: Array<string>, institutionName: string, institutionAddress: string, institutionPhoneNumber: string }, lines: Array<{ categoryCode: string | null, name: string, remark: string | null, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事" | "文書料", points: number | null, amount: string | null, times: number }>, missing: Array<{ kind: "会計が未確定" | "計算基準がない" | "診断書がない" | "診断書が下書き" | "同意書がない", message: string, assignee: string }>, patientPayment: { billedAmount: string, paidAmount: string, balance: string } | null, feeInvoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } | null } };

export type ConfirmAccidentStatementMutationVariables = Exact<{
  input: AccidentStatementInput;
}>;


export type ConfirmAccidentStatementMutation = { confirmAccidentStatement: { statement: { id: number } } };

export type CancelAccidentStatementMutationVariables = Exact<{
  id: number;
}>;


export type CancelAccidentStatementMutation = { cancelAccidentStatement: { id: number } };

export type RecordStatementSentMutationVariables = Exact<{
  id: number;
  on: string;
}>;


export type RecordStatementSentMutation = { recordStatementSent: { id: number } };

export type ChangeStatementDueDateMutationVariables = Exact<{
  id: number;
  on: string;
}>;


export type ChangeStatementDueDateMutation = { changeStatementDueDate: { id: number } };

export type StatementCertificateQueryVariables = Exact<{
  id: number;
  accidentInsurerId?: number | null | undefined;
}>;


export type StatementCertificateQuery = { accidentCertificate: { patientName: string, patientBirthDate: string | null, patientAddress: string | null, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, certificate: { doctorName: string, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", doctorId: number, periodStart: string, periodEnd: string, treatmentStartedOn: string, inpatientFrom: string | null, inpatientTo: string | null, inpatientDays: number, outpatientFrom: string | null, outpatientTo: string | null, outpatientActualDays: number, course: string, findings: string | null, initialConsciousness: string, preExisting: string, fixationKind: string | null, fixationFrom: string | null, fixationTo: string | null, attendantReason: string | null, attendantFrom: string | null, attendantTo: string | null, residualDisability: "なし" | "あり" | "未定", outcome: "治癒" | "継続" | "転医" | "中止" | "死亡", healedOn: string | null, confirmedAt: string | null }, diseases: Array<{ patientDiseaseId: number, displayName: string, startedOn: string }> } } };

export type AccidentStatementViewFieldsFragment = { amounts: { technical: string, medicine: string, examination: string, other: string, total: string }, statement: { autoLiabilityStandardId: number | null, id: number, version: number, status: "作成中" | "確定" | "送付済" | "交付済" | "一部入金" | "入金済" | "取消済", purpose: "一括対応の請求" | "患者に交付" | "委任による請求" | "一部負担金の請求" | "第三者行為の写し", scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, technicalPoints: number, medicinePoints: number, technicalUnitPrice: string, medicineUnitPrice: string, technicalRatePercent: number, examinationAmount: string, billedAmount: string, sentOn: string | null, dueOn: string | null, needsRevision: boolean, accidentPaymentRouteId: number, accidentCertificateId: number | null, trafficAccidentInsurerId: number | null, shortfallHandling: "再請求する" | "応じる" | "患者に請求する" | "次の請求に回す" | "保険会社に返す" | null, shortfallReason: string | null }, header: { recipientName: string | null, recipientDepartment: string | null, contactPerson: string | null, claimNumber: string | null, policyNumber: string | null, patientName: string, patientNumber: string, patientBirthDate: string | null, accidentDate: string, diseaseNames: Array<string>, institutionName: string, institutionAddress: string, institutionPhoneNumber: string }, lines: Array<{ categoryCode: string | null, name: string, remark: string | null, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事" | "文書料", points: number | null, amount: string | null, times: number }>, missing: Array<{ kind: "会計が未確定" | "計算基準がない" | "診断書がない" | "診断書が下書き" | "同意書がない", message: string, assignee: string }>, patientPayment: { billedAmount: string, paidAmount: string, balance: string } | null, feeInvoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } | null };

export type InsurerMailingsQueryVariables = Exact<{
  ids: Array<number> | number;
}>;


export type InsurerMailingsQuery = { insurerMailings: Array<{ recipientName: string, recipientDepartment: string | null, recipientPostalCode: string | null, recipientAddress: string | null, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, totalAmount: string, statements: Array<{ amounts: { technical: string, medicine: string, examination: string, other: string, total: string }, statement: { autoLiabilityStandardId: number | null, id: number, version: number, status: "作成中" | "確定" | "送付済" | "交付済" | "一部入金" | "入金済" | "取消済", purpose: "一括対応の請求" | "患者に交付" | "委任による請求" | "一部負担金の請求" | "第三者行為の写し", scope: "外来" | "入院", periodStart: string, periodEnd: string, actualDays: number, technicalPoints: number, medicinePoints: number, technicalUnitPrice: string, medicineUnitPrice: string, technicalRatePercent: number, examinationAmount: string, billedAmount: string, sentOn: string | null, dueOn: string | null, needsRevision: boolean, accidentPaymentRouteId: number, accidentCertificateId: number | null, trafficAccidentInsurerId: number | null, shortfallHandling: "再請求する" | "応じる" | "患者に請求する" | "次の請求に回す" | "保険会社に返す" | null, shortfallReason: string | null }, header: { recipientName: string | null, recipientDepartment: string | null, contactPerson: string | null, claimNumber: string | null, policyNumber: string | null, patientName: string, patientNumber: string, patientBirthDate: string | null, accidentDate: string, diseaseNames: Array<string>, institutionName: string, institutionAddress: string, institutionPhoneNumber: string }, lines: Array<{ categoryCode: string | null, name: string, remark: string | null, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事" | "文書料", points: number | null, amount: string | null, times: number }>, missing: Array<{ kind: "会計が未確定" | "計算基準がない" | "診断書がない" | "診断書が下書き" | "同意書がない", message: string, assignee: string }>, patientPayment: { billedAmount: string, paidAmount: string, balance: string } | null, feeInvoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } | null }>, certificates: Array<{ patientName: string, patientBirthDate: string | null, patientAddress: string | null, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, certificate: { doctorName: string, certificate: { id: number, version: number, status: "下書き" | "確定" | "差し替え済", doctorId: number, periodStart: string, periodEnd: string, treatmentStartedOn: string, inpatientFrom: string | null, inpatientTo: string | null, inpatientDays: number, outpatientFrom: string | null, outpatientTo: string | null, outpatientActualDays: number, course: string, findings: string | null, initialConsciousness: string, preExisting: string, fixationKind: string | null, fixationFrom: string | null, fixationTo: string | null, attendantReason: string | null, attendantFrom: string | null, attendantTo: string | null, residualDisability: "なし" | "あり" | "未定", outcome: "治癒" | "継続" | "転医" | "中止" | "死亡", healedOn: string | null, confirmedAt: string | null }, diseases: Array<{ patientDiseaseId: number, displayName: string, startedOn: string }> } }> }> };

export type AdministerManuallyMutationVariables = Exact<{
  taskId: number;
  input: ManualAdministrationInput;
}>;


export type AdministerManuallyMutation = { administerManually: { status: "未投与" | "予定日超過" | "実施済" | "スキップ" } };

export type SkipTaskMutationVariables = Exact<{
  taskId: number;
  reason: string;
}>;


export type SkipTaskMutation = { skipTask: { status: "未投与" | "予定日超過" | "実施済" | "スキップ" } };

export type CancelAdministrationMutationVariables = Exact<{
  taskId: number;
  reason: string;
}>;


export type CancelAdministrationMutation = { cancelAdministration: { status: "未投与" | "予定日超過" | "実施済" | "スキップ" } };

export type AdministrationHistoryQueryVariables = Exact<{
  orderId: number;
}>;


export type AdministrationHistoryQuery = { administrationHistory: Array<{ event: "実施" | "スキップ" | "取消", occurredAt: string, staffName: string, note: string | null, verifiedByBarcode: boolean | null, rpNumber: number | null, task: { id: number, orderId: number, scheduledDate: string, scheduledTime: string | null, timing: string | null } }> };

export type TaskFieldsFragment = { id: number, orderId: number, scheduledDate: string, scheduledTime: string | null, timing: string | null };

export type AdministrationFieldsFragment = { performedAt: string, verifiedByBarcode: boolean, comment: string | null };

export type PrintCodeMutationVariables = Exact<{
  kind: "注射ラベル" | "リストバンド" | "ベッドネーム";
  patientId: number;
  date: string;
  taskIds?: Array<number> | number | null | undefined;
}>;


export type PrintCodeMutation = { printLabels: Array<{ label: { code: string } | null }> };

export type PerformerVerificationQueryVariables = Exact<{ [key: string]: never; }>;


export type PerformerVerificationQuery = { home: { staff: { performerVerifiedAt: string | null } } };

export type VerifyPerformerMutationVariables = Exact<{
  password: string;
}>;


export type VerifyPerformerMutation = { verifyPerformer: string };

export type VerifyAdministrationQueryVariables = Exact<{
  taskId: number;
  wristbandCode: string;
  labelCode?: string | null | undefined;
}>;


export type VerifyAdministrationQuery = { verifyAdministration: { status: "未投与" | "予定日超過" | "実施済" | "スキップ" } };

export type AdministerMutationVariables = Exact<{
  taskId: number;
  wristbandCode: string;
  labelCode: string;
}>;


export type AdministerMutation = { administer: { status: "未投与" | "予定日超過" | "実施済" | "スキップ" } };

export type AiRemainingQueryVariables = Exact<{ [key: string]: never; }>;


export type AiRemainingQuery = { aiRemaining: Array<{ function: "音声から記録" | "薬の写真" | "手引き", remaining: number | null }> };

export type AccidentChargeFieldsFragment = { method: "確認中" | "一括対応" | "窓口で全額" | "健康保険" | "労災" | null, payer: string | null, copayment: string | null, amounts: { technical: string, medicine: string, examination: string, other: string, total: string } | null };

export type AccidentFeeItemsOnQueryVariables = Exact<{
  on: string;
}>;


export type AccidentFeeItemsOnQuery = { accidentFeeItems: Array<{ id: number, code: string, name: string, appliesTo: "労災" | "自賠責" | "両方", valueType: "金額" | "点数", value: string, isUpperLimit: boolean }> };

export type AccountingSetsQueryVariables = Exact<{
  patientId: number;
  on: string;
}>;


export type AccountingSetsQuery = { orderSets: Array<{ orderSet: { id: number, name: string, accountingScope: "外来のみ" | "入院のみ" | "入外共通" | null }, items: Array<{ displayName: string }> }> };

export type AccountingItemsOfSetQueryVariables = Exact<{
  id: number;
  on: string;
}>;


export type AccountingItemsOfSetQuery = { accountingItemsOfSet: Array<{ procedureCode: string | null, medicineCode: string | null, equipmentCode: string | null, nonInsuredServiceId: number | null, quantity: string }> };

export type ItemFieldsFragment = { code: string | null, name: string, feeAmount: string | null, isExcluded: boolean, item: { id: number, quantity: string, commentMasterId: number | null, commentValue: string | null, medicalProcedureMasterId: number | null, bundledBy: "入院料" | "DPC" | "管理料" | "手術" | "なし" | "まとめ" | "回数の上限" | null, ratePercent: number | null, specialCharge: "一部保険外療養" | "長期収載品" | null, origin: "取り込み" | "自動" | "手動", mealFeeId: number | null, accidentFeeItemId: number | null, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事" | null, isColumnManual: boolean | null } };

export type UnitFieldsFragment = { insuranceName: string, isCommentOnly: boolean, orderId: number | null, totalPoints: number, unit: { id: number, categoryCode: string, claimType: "自動" | "常に出来高" | "入院料に包括" | "算定しない", insuranceCombinationId: number, departmentId: number | null, isAutoCalculated: boolean, accidentSite: "四肢" | "手" | null, points: number, feeAmount: string, times: number }, items: Array<{ code: string | null, name: string, feeAmount: string | null, isExcluded: boolean, item: { id: number, quantity: string, commentMasterId: number | null, commentValue: string | null, medicalProcedureMasterId: number | null, bundledBy: "入院料" | "DPC" | "管理料" | "手術" | "なし" | "まとめ" | "回数の上限" | null, ratePercent: number | null, specialCharge: "一部保険外療養" | "長期収載品" | null, origin: "取り込み" | "自動" | "手動", mealFeeId: number | null, accidentFeeItemId: number | null, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事" | null, isColumnManual: boolean | null } }> };

export type ProblemFieldsFragment = { id: number, severity: "赤（確定できない）" | "黄（請求に問題のおそれ）" | "青（要確認）", message: string, isDismissed: boolean, serviceDate: string | null, hintKey: string | null };

export type InvoiceFieldsFragment = { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } };

export type RevisionFieldsFragment = { staffName: string | null, revision: { id: number, editedAt: string, trigger: "確定して請求" | "自動取り込み" | "編集" | "自動算定" | "手動取り込み" | "初期化して取り込み直し", pointDifference: number } };

export type BillingCombinationsQueryVariables = Exact<{
  patientId: number;
  on?: string | null | undefined;
}>;


export type BillingCombinationsQuery = { insuranceCombinations: Array<{ id: number, name: string, patientHealthInsuranceId: number | null, patientAccidentInsuranceId: number | null, patientTrafficAccidentId: number | null }> };

export type InvoiceBatchQueryVariables = Exact<{
  id: number;
}>;


export type InvoiceBatchQuery = { invoiceBatch: { succeeded: number, failed: number, remaining: number, batch: { id: number, kind: "請求" | "領収" | "印刷", status: "処理中" | "完了" | "中断" }, lines: Array<{ yearMonth: string, item: { id: number, result: "成功" | "失敗" | "未処理", errorMessage: string | null }, patient: { name: string } }> } };

export type StopInvoiceBatchMutationVariables = Exact<{
  id: number;
}>;


export type StopInvoiceBatchMutation = { stopInvoiceBatch: { remaining: number } };

export type ConsentChoicesQueryVariables = Exact<{
  patientId: number;
  on: string;
}>;


export type ConsentChoicesQuery = { nonInsuredServices: Array<{ id: number, name: string, priceWithTax: string, selectiveKind: "評価療養" | "患者申出療養" | "選定療養" | "一部保険外療養" | null, needsConsent: boolean }>, hospitalizations: Array<{ hospitalization: { id: number, status: "入院予定" | "入院中" | "退院予定" | "退院済" }, ward: { name: string } | null, room: { name: string } | null }> };

export type UninsuredChargeCheckQueryVariables = Exact<{
  input: UninsuredExplanationInput;
}>;


export type UninsuredChargeCheckQuery = { uninsuredChargeCheck: Array<{ canCollect: boolean, reasons: Array<string>, explanation: string, service: { id: number, name: string } }> };

export type ExplainUninsuredChargesMutationVariables = Exact<{
  input: UninsuredExplanationInput;
}>;


export type ExplainUninsuredChargesMutation = { explainUninsuredCharges: Array<{ state: "説明済" | "同意済" | "同意しない" | "無効" }> };

export type UninsuredConsentsQueryVariables = Exact<{
  patientId: number;
}>;


export type UninsuredConsentsQuery = { uninsuredConsents: Array<{ serviceName: string, roomName: string | null, explainedByName: string, state: "説明済" | "同意済" | "同意しない" | "無効", consent: { id: number, amount: string, explainedAt: string, consentedOn: string | null, revokedOn: string | null, notCollectedReason: string | null } }> };

export type UninsuredConsentFormQueryVariables = Exact<{
  ids: Array<number> | number;
}>;


export type UninsuredConsentFormQuery = { uninsuredConsentForm: string };

export type RecordUninsuredConsentMutationVariables = Exact<{
  ids: Array<number> | number;
  fileId: number;
  consentedOn?: string | null | undefined;
}>;


export type RecordUninsuredConsentMutation = { recordUninsuredConsent: Array<{ state: "説明済" | "同意済" | "同意しない" | "無効" }> };

export type DeclineUninsuredConsentMutationVariables = Exact<{
  ids: Array<number> | number;
  reason: string;
}>;


export type DeclineUninsuredConsentMutation = { declineUninsuredConsent: Array<{ state: "説明済" | "同意済" | "同意しない" | "無効" }> };

export type RevokeUninsuredConsentMutationVariables = Exact<{
  id: number;
  revokedOn?: string | null | undefined;
}>;


export type RevokeUninsuredConsentMutation = { revokeUninsuredConsent: { state: "説明済" | "同意済" | "同意しない" | "無効" } };

export type DocumentHeaderFragment = { institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, visitedOn: string, doctorName: string };

export type PrivateLinesFragment = { name: string, amount: string, taxAmount: string | null };

export type MedicineLinesFragment = { header: { institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, visitedOn: string, doctorName: string }, medicines: Array<{ name: string, dose: string, usage: string, amount: string | null, comment: string | null }> };

export type OutpatientDocumentsQueryVariables = Exact<{
  sessionId: number;
  kinds?: Array<"領収書" | "明細書" | "処方箋" | "薬剤情報" | "お薬手帳のシール"> | "領収書" | "明細書" | "処方箋" | "薬剤情報" | "お薬手帳のシール" | null | undefined;
}>;


export type OutpatientDocumentsQuery = { outpatientDocuments: { receipt: { issuedOn: string, totalPoints: number, insuranceAmount: string, discountAmount: string, totalAmount: string, paidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", paidAt: string | null, header: { institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, visitedOn: string, doctorName: string }, charges: Array<{ insuranceName: string, points: number, burdenRate: number, amount: string, yenPerPoint: string, accident: { __typename: 'AccidentCharge' } | null }>, sections: Array<{ section: string, points: number }>, privateLines: Array<{ name: string, amount: string, taxAmount: string | null }> } | null, statement: { totalPoints: number, insuranceAmount: string, header: { institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, visitedOn: string, doctorName: string }, lines: Array<{ section: string, names: Array<string>, points: number, times: number }>, privateLines: Array<{ name: string, amount: string, taxAmount: string | null }> } | null, prescriptions: Array<{ title: string, exchangeNumber: string | null, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientName: string, patientBirthDate: string | null, patientAddress: string | null, doctorName: string, narcoticLicenseNumber: string | null, issuedOn: string, validUntil: string, refillCount: number | null, insurerNumber: string | null, insuranceSymbol: string | null, insuranceNumber: string | null, relationship: "本人" | "家族" | null, lines: Array<string>, remarks: Array<string>, subsidies: Array<{ payerNumber: string, recipientNumber: string | null }> }>, medicineInformation: { header: { institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, visitedOn: string, doctorName: string }, medicines: Array<{ name: string, dose: string, usage: string, amount: string | null, comment: string | null }> } | null, medicineNotebook: { header: { institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, visitedOn: string, doctorName: string }, medicines: Array<{ name: string, dose: string, usage: string, amount: string | null, comment: string | null }> } | null } };

export type InpatientDocumentFragment = { invoiceId: number, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, departmentName: string | null, yearMonth: string, from: string, to: string, issuedOn: string, totalPoints: number, insuranceAmount: string, mealAmount: string, discountAmount: string, totalAmount: string, charges: Array<{ insuranceName: string, points: number, burdenRate: number, insuranceAmount: string, yenPerPoint: string, accident: { __typename: 'AccidentCharge' } | null }>, sections: Array<{ section: string, points: number }>, privateLines: Array<{ name: string, amount: string, taxAmount: string | null }> };

export type InpatientReceiptQueryVariables = Exact<{
  paymentId: number;
}>;


export type InpatientReceiptQuery = { inpatientReceipt: { methodName: string | null, paidAt: string, receivedAmount: string, paidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { invoiceId: number, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, departmentName: string | null, yearMonth: string, from: string, to: string, issuedOn: string, totalPoints: number, insuranceAmount: string, mealAmount: string, discountAmount: string, totalAmount: string, charges: Array<{ insuranceName: string, points: number, burdenRate: number, insuranceAmount: string, yenPerPoint: string, accident: { __typename: 'AccidentCharge' } | null }>, sections: Array<{ section: string, points: number }>, privateLines: Array<{ name: string, amount: string, taxAmount: string | null }> } } };

export type AccidentReceiptQueryVariables = Exact<{
  paymentId: number;
}>;


export type AccidentReceiptQuery = { accidentInvoiceReceipt: { institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, issuedOn: string, periodStart: string, periodEnd: string, discountAmount: string, totalAmount: string, receivedAmount: string, methodName: string | null, paidAt: string, balance: string, balanceKind: "なし" | "未収" | "過入", lines: Array<{ name: string, amount: string }> } };

export type SettlementReceiptQueryVariables = Exact<{
  id: number;
}>;


export type SettlementReceiptQuery = { settlementReceipt: { institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, methodName: string, settlement: { totalAmount: string, settledAt: string, periodFrom: string, periodTo: string }, lines: Array<{ sessionId: number, visitedOn: string, visitKind: "初診" | "再診" | "なし", invoice: { amount: string } }> } };

export type ExportInvoiceBalancesQueryVariables = Exact<{
  scope: "外来" | "入院";
  from: string;
  to: string;
}>;


export type ExportInvoiceBalancesQuery = { exportInvoiceBalances: string };

export type InpatientCollectionsQueryVariables = Exact<{
  yearMonth: string;
}>;


export type InpatientCollectionsQuery = { inpatientCollections: Array<{ state: "未収" | "過入" | "全額領収", calendar: { id: number, hospitalizationId: number }, patient: { id: number, patientNumber: string, name: string, kana: string }, invoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } }> };

export type StartPaymentBatchMutationVariables = Exact<{
  invoiceIds: Array<number> | number;
  paymentMethodId?: number | null | undefined;
}>;


export type StartPaymentBatchMutation = { startInpatientPaymentBatch: { batch: { id: number } } };

export type PendingMachinePaymentsQueryVariables = Exact<{ [key: string]: never; }>;


export type PendingMachinePaymentsQuery = { pendingMachinePayments: Array<{ sentAmount: string, sentAt: string, paidAmount: string | null, patient: { id: number, patientNumber: string, name: string, kana: string }, invoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } }> };

export type HandleOrderCostMutationVariables = Exact<{
  accountingId: number;
  orderId: number;
  resolution: "会計に取り込む" | "初期化して取り込み直す" | "取り込まない" | "変更を確認済み";
}>;


export type HandleOrderCostMutation = { handleOrderCost: { canConfirm: boolean } };

export type OutpatientBillingsQueryVariables = Exact<{
  from: string;
  to: string;
}>;


export type OutpatientBillingsQuery = { outpatientBillings: Array<{ state: "未確定" | "要再確定" | "未収" | "過入" | "全額領収", redProblems: number, accounting: { id: number } | null, session: { id: number, scheduledAt: string }, patient: { id: number, patientNumber: string, name: string, kana: string }, invoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } | null }> };

export type InvoiceSessionsQueryVariables = Exact<{
  patientId: number;
}>;


export type InvoiceSessionsQuery = { patientInvoices: Array<{ invoice: { invoice: { id: number } }, session: { id: number, scheduledAt: string } | null }> };

export type SessionAccountingQueryVariables = Exact<{
  sessionId: number;
}>;


export type SessionAccountingQuery = { sessionAccounting: { canConfirm: boolean, totalPoints: number, insuranceAmount: string, privateAmount: string, patientAmount: string, accounting: { id: number, status: "未確定" | "確定" | "要再確定", visitKind: "初診" | "再診" | "なし" }, session: { id: number, status: "受付" | "診察中" | "会計待" | "会計済", scheduledAt: string, doctorId: number, patientId: number }, charges: Array<{ insuranceCombinationId: number, insuranceName: string, points: number, amount: string, isLimited: boolean, yenPerPoint: string, accident: { method: "確認中" | "一括対応" | "窓口で全額" | "健康保険" | "労災" | null, payer: string | null, copayment: string | null, amounts: { technical: string, medicine: string, examination: string, other: string, total: string } | null } | null }>, specialCharges: Array<{ kind: "一部保険外療養" | "長期収載品", medicineNames: Array<string>, total: string }>, units: Array<{ insuranceName: string, isCommentOnly: boolean, orderId: number | null, totalPoints: number, unit: { id: number, categoryCode: string, claimType: "自動" | "常に出来高" | "入院料に包括" | "算定しない", insuranceCombinationId: number, departmentId: number | null, isAutoCalculated: boolean, accidentSite: "四肢" | "手" | null, points: number, feeAmount: string, times: number }, items: Array<{ code: string | null, name: string, feeAmount: string | null, isExcluded: boolean, item: { id: number, quantity: string, commentMasterId: number | null, commentValue: string | null, medicalProcedureMasterId: number | null, bundledBy: "入院料" | "DPC" | "管理料" | "手術" | "なし" | "まとめ" | "回数の上限" | null, ratePercent: number | null, specialCharge: "一部保険外療養" | "長期収載品" | null, origin: "取り込み" | "自動" | "手動", mealFeeId: number | null, accidentFeeItemId: number | null, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事" | null, isColumnManual: boolean | null } }> }>, unimportedOrders: Array<{ orderId: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", reason: string | null, isOtherDepartment: boolean }>, conflicts: Array<{ orderId: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", isCanceled: boolean, conflict: { reason: "入院の重複" | "手動入力との重複" | "取り込み後のオーダー変更" } }>, problems: Array<{ id: number, severity: "赤（確定できない）" | "黄（請求に問題のおそれ）" | "青（要確認）", message: string, isDismissed: boolean, serviceDate: string | null, hintKey: string | null }>, invoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } | null } | null, outpatientRecord: { record: { id: number, content: string } | null } };

export type AccountingRevisionsQueryVariables = Exact<{
  accountingId: number;
}>;


export type AccountingRevisionsQuery = { accountingRevisions: Array<{ staffName: string | null, revision: { id: number, editedAt: string, trigger: "確定して請求" | "自動取り込み" | "編集" | "自動算定" | "手動取り込み" | "初期化して取り込み直し", pointDifference: number } }> };

export type OpenSessionAccountingMutationVariables = Exact<{
  sessionId: number;
}>;


export type OpenSessionAccountingMutation = { openSessionAccounting: { canConfirm: boolean } };

export type AddCalculationUnitMutationVariables = Exact<{
  accountingId: number;
  input: CalculationUnitInput;
}>;


export type AddCalculationUnitMutation = { addCalculationUnit: { canConfirm: boolean } };

export type UpdateCalculationUnitMutationVariables = Exact<{
  id: number;
  input: CalculationUnitChangeInput;
}>;


export type UpdateCalculationUnitMutation = { updateCalculationUnit: { canConfirm: boolean } };

export type UpdateCalculationItemMutationVariables = Exact<{
  id: number;
  quantity?: string | null | undefined;
  commentValue?: string | null | undefined;
  removesRate?: boolean | null | undefined;
}>;


export type UpdateCalculationItemMutation = { updateCalculationItem: { canConfirm: boolean } };

export type RemoveCalculationItemsMutationVariables = Exact<{
  ids: Array<number> | number;
}>;


export type RemoveCalculationItemsMutation = { removeCalculationItems: { canConfirm: boolean } };

export type ChangeVisitKindMutationVariables = Exact<{
  accountingId: number;
  visitKind: "初診" | "再診" | "なし";
}>;


export type ChangeVisitKindMutation = { changeVisitKind: { canConfirm: boolean } };

export type ReimportSessionAccountingMutationVariables = Exact<{
  accountingId: number;
}>;


export type ReimportSessionAccountingMutation = { reimportSessionAccounting: { canConfirm: boolean } };

export type ConfirmSessionAccountingMutationVariables = Exact<{
  accountingId: number;
  overriddenAmount?: string | null | undefined;
  usesCalculatedAmount?: boolean | null | undefined;
}>;


export type ConfirmSessionAccountingMutation = { confirmSessionAccounting: { difference: string | null, sessionAccounting: { invoice: { invoice: { id: number } } | null } } };

export type CancelAccountingConfirmationMutationVariables = Exact<{
  accountingId: number;
}>;


export type CancelAccountingConfirmationMutation = { cancelAccountingConfirmation: { canConfirm: boolean } };

export type BillingVisitsQueryVariables = Exact<{
  patientId: number;
  after?: SessionPositionInput | null | undefined;
}>;


export type BillingVisitsQuery = { patientAccountings: { hasMore: boolean, accountings: Array<{ totalPoints: number | null, session: { id: number, scheduledAt: string, status: "受付" | "診察中" | "会計待" | "会計済", visitPurposeId: number }, accounting: { status: "未確定" | "確定" | "要再確定" } | null, invoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } | null }> } };

export type BillingStaysQueryVariables = Exact<{
  patientId: number;
}>;


export type BillingStaysQuery = { hospitalizations: Array<{ hospitalization: { id: number, admittedOn: string | null, dischargedOn: string | null } }> };

export type StayMonthsQueryVariables = Exact<{
  hospitalizationId: number;
}>;


export type StayMonthsQuery = { costCalendars: Array<{ id: number, yearMonth: string }> };

export type PatientInvoicesQueryVariables = Exact<{
  patientId: number;
}>;


export type PatientInvoicesQuery = { patientInvoices: Array<{ calendar: { id: number } | null, accidentStatement: { id: number, periodStart: string, periodEnd: string, scope: "外来" | "入院" } | null, invoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } }> };

export type InvoicePaymentsQueryVariables = Exact<{
  invoiceId: number;
}>;


export type InvoicePaymentsQuery = { invoicePayments: { insuranceAmount: string, mealAmount: string, privateAmount: string, pastUnpaid: string, pastOverpaid: string, defaultPaymentMethodId: number | null, patient: { id: number, patientNumber: string, name: string }, invoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", specialCharges: Array<{ id: number, kind: "一部保険外療養" | "長期収載品", amount: string, taxAmount: string }>, invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } }, allocation: { insuranceUnpaid: string, privateUnpaid: string }, payments: Array<{ methodName: string | null, receiverName: string | null, isCanceled: boolean, payment: { id: number, amount: string, paidAt: string, paymentMethodId: number | null, batchSettlementId: number | null, canceledPaymentId: number | null, receivedBy: number | null } }> } };

export type RegisterPaymentMutationVariables = Exact<{
  invoiceId: number;
  input: PaymentInput;
}>;


export type RegisterPaymentMutation = { registerPayment: { pastUnpaid: string } };

export type UpdatePaymentMutationVariables = Exact<{
  id: number;
  input: PaymentInput;
}>;


export type UpdatePaymentMutation = { updatePayment: { pastUnpaid: string } };

export type CancelPaymentMutationVariables = Exact<{
  id: number;
}>;


export type CancelPaymentMutation = { cancelPayment: { pastUnpaid: string } };

export type DeletePaymentMutationVariables = Exact<{
  id: number;
}>;


export type DeletePaymentMutation = { deletePayment: { pastUnpaid: string } };

export type SetInvoiceDiscountMutationVariables = Exact<{
  invoiceId: number;
  amount: string;
}>;


export type SetInvoiceDiscountMutation = { setInvoiceDiscount: { pastUnpaid: string } };

export type SendToPaymentMachineMutationVariables = Exact<{
  invoiceId: number;
}>;


export type SendToPaymentMachineMutation = { sendToPaymentMachine: { pastUnpaid: string } };

export type PayAtSimulatedMachineMutationVariables = Exact<{
  invoiceId: number;
}>;


export type PayAtSimulatedMachineMutation = { payAtSimulatedMachine: boolean };

export type ReceivePaymentMachineResultMutationVariables = Exact<{
  invoiceId: number;
}>;


export type ReceivePaymentMachineResultMutation = { receivePaymentMachineResult: { pastUnpaid: string } };

export type SetInvoiceExcludedMutationVariables = Exact<{
  invoiceId: number;
  isExcluded: boolean;
}>;


export type SetInvoiceExcludedMutation = { setInvoiceExcludedFromCollection: { pastUnpaid: string } };

export type PaymentMethodsQueryVariables = Exact<{ [key: string]: never; }>;


export type PaymentMethodsQuery = { paymentMethods: Array<{ id: number, name: string }> };

export type DismissProblemMutationVariables = Exact<{
  id: number;
  isDismissed: boolean;
}>;


export type DismissProblemMutation = { dismissAccountingProblem: { id: number } };

export type BatchSettlementsQueryVariables = Exact<{
  patientId: number;
}>;


export type BatchSettlementsQuery = { batchSettlements: Array<{ id: number, periodFrom: string, periodTo: string, settledAt: string, canceledAt: string | null, totalAmount: string }> };

export type SettlementCandidatesQueryVariables = Exact<{
  patientId: number;
  from: string;
  to: string;
}>;


export type SettlementCandidatesQuery = { settlementCandidates: { totalAmount: string, lines: Array<{ sessionId: number, visitedOn: string, visitKind: "初診" | "再診" | "なし", invoice: { balance: string } }>, excluded: Array<{ sessionId: number, visitedOn: string, amount: string | null, reason: "未確定" | "要再確定" | "一部を領収済み" | "回収対象外" | "精算機で支払い済み" }> } };

export type SettleInvoicesMutationVariables = Exact<{
  patientId: number;
  from: string;
  to: string;
  methodId: number;
  total: string;
}>;


export type SettleInvoicesMutation = { settleInvoices: { settlement: { id: number } } };

export type CancelBatchSettlementMutationVariables = Exact<{
  id: number;
}>;


export type CancelBatchSettlementMutation = { cancelBatchSettlement: { id: number } };

export type TravelInsuranceStatementQueryVariables = Exact<{
  sessionId: number;
}>;


export type TravelInsuranceStatementQuery = { travelInsuranceStatement: { institutionName: string, institutionAddress: string | null, institutionPhoneNumber: string | null, patientNumber: string, romanName: string | null, officialName: string, birthDate: string | null, visitedOn: string, issuedOn: string, diseaseNames: Array<string>, totalAmount: string, paidAmount: string, lines: Array<{ section: string, sectionInEnglish: string, amount: string }> } };

export type SaveTravelInsuranceStatementMutationVariables = Exact<{
  sessionId: number;
}>;


export type SaveTravelInsuranceStatementMutation = { saveTravelInsuranceStatement: { id: number } };

export type ChangeStatementColumnMutationVariables = Exact<{
  itemId: number;
  column?: "技術" | "薬剤等" | "診察" | "その他" | "食事" | null | undefined;
}>;


export type ChangeStatementColumnMutation = { changeStatementColumn: boolean };

export type PatientCalendarQueryVariables = Exact<{
  patientId: number;
  from: string;
  to: string;
}>;


export type PatientCalendarQuery = { patientCalendar: { undatedOrderCount: number, days: Array<{ date: string, dayNumber: number | null }>, rows: Array<{ doctorName: string, startDate: string, endDate: string, isOpenEnded: boolean, order: { id: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済", startDate: string | null, endDate: string | null, note: string | null }, rp: { usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> } | null, content:
        | { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> }
        | { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null }
        | { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> }
        | { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null }
        | { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> }
        | { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> }
        | { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null }
       | null, doses: Array<{ status: "未投与" | "予定日超過" | "実施済" | "スキップ", performerName: string | null, task: { id: number, orderId: number, scheduledDate: string, scheduledTime: string | null, timing: string | null }, record: { performedAt: string, verifiedByBarcode: boolean, comment: string | null } | null }> }>, receptions: Array<{ orderId: number, reception: { id: number, performedAt: string | null } }>, rehabilitations: Array<{ record: { id: number, orderId: number | null, startedAt: string, isDeleted: boolean } }>, documents: Array<{ typeName: string, authorName: string, document: { id: number, performedAt: string, content: string } }>, measurements: Array<{ categoryName: string, item: { id: number, name: string, unit: string | null, inputType: "文字" | "数字" | "日付" | "日時" | "時刻" | "単一選択" | "複数選択" | "ファイル" | "合計" }, normalRange: { lowerLimit: string | null, upperLimit: string | null } | null, values: Array<{ measurementRecordId: number, recordedAt: string, recordedByName: string, value: string, abnormalFlag: "H" | "L" | null, memo: string | null }> }>, labTestResults: Array<{ name: string, rows: Array<{ labTest: { id: number, name: string, unit: string | null }, cells: Array<{ orderId: number, testedOn: string, result: { value: string, abnormalFlag: "H" | "L" | null } | null }> }> }>, latestBefore: Array<{ subject: "オーダー" | "数値と評価" | "検体検査の結果" | "文書記録", name: string, date: string }> } };

export type AccidentInsuranceMonthsQueryVariables = Exact<{
  patientId: number;
}>;


export type AccidentInsuranceMonthsQuery = { accidentInsuranceMonths: Array<{ insurance: { id: number, injuredOn: string | null }, months: Array<{ id: number, yearMonth: string, scope: "入外共通" | "外来" | "入院", outcome: string, newOrContinued: string, periodStart: string, periodEnd: string, actualDays: number | null, claimCount: number }> }> };

export type SuggestAccidentMonthQueryVariables = Exact<{
  id: number;
  scope?: "入外共通" | "外来" | "入院" | null | undefined;
  yearMonth: string;
}>;


export type SuggestAccidentMonthQuery = { suggestAccidentInsuranceMonth: { outcome: "治ゆ" | "継続" | "転医" | "中止" | "死亡", newOrContinued: "初診" | "転医始診" | "継続" | "再発", periodStart: string, periodEnd: string, claimCount: number } };

export type SaveAccidentMonthMutationVariables = Exact<{
  id: number;
  input: AccidentMonthInput;
}>;


export type SaveAccidentMonthMutation = { saveAccidentInsuranceMonth: { id: number } };

export type DecideAdjustmentMutationVariables = Exact<{
  id: number;
  decision: "未処理" | "受け入れ" | "再審査" | "修正して再請求";
  reason?: string | null | undefined;
}>;


export type DecideAdjustmentMutation = { decideReviewAdjustment: { isProcessed: boolean } };

export type ConfirmReviewedInsurerMutationVariables = Exact<{
  id: number;
  input?: InsurerConfirmationInput | null | undefined;
}>;


export type ConfirmReviewedInsurerMutation = { confirmReviewedInsurer: { isProcessed: boolean } };

export type ReviewMatchCandidatesQueryVariables = Exact<{
  id: number;
}>;


export type ReviewMatchCandidatesQuery = { reviewMatchCandidates: Array<{ insuranceName: string, patient: { patientNumber: string, name: string }, receipt: { id: number, totalPoints: number } }> };

export type MatchReviewAdjustmentMutationVariables = Exact<{
  id: number;
  receiptId: number;
}>;


export type MatchReviewAdjustmentMutation = { matchReviewAdjustment: { isProcessed: boolean } };

export type ClaimFileFieldsFragment = { deadline: string, file: { id: number, payer: "社会保険" | "国民健康保険" | "労災", purpose: "請求用" | "点検用", scope: "入外両方" | "入院のみ" | "外来のみ", status: "作成中" | "作成済" | "失敗" | "提出済" | "受理" | "差戻し", fileName: string, storageKey: string | null, laborOffice: string | null, receiptCount: number, totalPoints: number, generatedAt: string, submittedAt: string | null, resultMessage: string | null, returnFileId: number | null }, problems: Array<{ isExcluded: boolean, patient: { id: number, patientNumber: string, name: string } | null, error: { id: number, kind: "外来請求未確定" | "入院請求未確定" | "未取込オーダー" | "入院保険組合せ未登録" | "保険無効" | "公費無効" | "算定日なし" | "必須コメントなし" | "記録不可", message: string } }> };

export type ClaimFilesQueryVariables = Exact<{
  claimMonth: string;
}>;


export type ClaimFilesQuery = { claimFiles: Array<{ deadline: string, file: { id: number, payer: "社会保険" | "国民健康保険" | "労災", purpose: "請求用" | "点検用", scope: "入外両方" | "入院のみ" | "外来のみ", status: "作成中" | "作成済" | "失敗" | "提出済" | "受理" | "差戻し", fileName: string, storageKey: string | null, laborOffice: string | null, receiptCount: number, totalPoints: number, generatedAt: string, submittedAt: string | null, resultMessage: string | null, returnFileId: number | null }, problems: Array<{ isExcluded: boolean, patient: { id: number, patientNumber: string, name: string } | null, error: { id: number, kind: "外来請求未確定" | "入院請求未確定" | "未取込オーダー" | "入院保険組合せ未登録" | "保険無効" | "公費無効" | "算定日なし" | "必須コメントなし" | "記録不可", message: string } }> }> };

export type MonthReceiptsQueryVariables = Exact<{
  claimMonth: string;
}>;


export type MonthReceiptsQuery = { receipts: { receipts: Array<{ patient: { id: number }, receipt: { id: number, status: "通常" | "請求保留" | "システム保留" | "保留解除" } }> } };

export type StartClaimFileMutationVariables = Exact<{
  claimMonth: string;
  payer: "社会保険" | "国民健康保険" | "労災";
  purpose: "請求用" | "点検用";
  scope?: "入外両方" | "入院のみ" | "外来のみ" | null | undefined;
}>;


export type StartClaimFileMutation = { startClaimFile: { file: { id: number } } };

export type StartAccidentClaimFilesMutationVariables = Exact<{
  claimMonth: string;
  scope?: "入外両方" | "入院のみ" | "外来のみ" | null | undefined;
}>;


export type StartAccidentClaimFilesMutation = { startAccidentClaimFiles: Array<{ file: { id: number } }> };

export type SubmitClaimFileMutationVariables = Exact<{
  id: number;
}>;


export type SubmitClaimFileMutation = { submitClaimFile: { deadline: string } };

export type ConfirmClaimFileMutationVariables = Exact<{
  id: number;
}>;


export type ConfirmClaimFileMutation = { confirmClaimFile: { deadline: string } };

export type ReceiptsQueryVariables = Exact<{
  claimMonth: string;
}>;


export type ReceiptsQuery = { receipts: { receipts: Array<{ claimMonth: string, insuranceName: string, payer: "社会保険" | "国民健康保険" | "労災" | null, specialNotes: Array<string>, patient: { id: number, patientNumber: string, name: string, kana: string }, problems: Array<{ kind: "外来請求未確定" | "入院請求未確定" | "未取込オーダー" | "入院保険組合せ未登録" | "保険無効" | "公費無効" | "算定日なし" | "必須コメントなし" | "病名なし" | "会計の問題" | "記録不可", message: string, blocksClaim: boolean }>, receipt: { id: number, scope: "外来" | "入院", status: "通常" | "請求保留" | "システム保留" | "保留解除", treatmentMonth: string, periodStart: string, periodEnd: string, actualDays: number, totalPoints: number, insuranceCombinationId: number } }>, otherProblems: Array<{ patient: { id: number, name: string }, problem: { kind: "外来請求未確定" | "入院請求未確定" | "未取込オーダー" | "入院保険組合せ未登録" | "保険無効" | "公費無効" | "算定日なし" | "必須コメントなし" | "病名なし" | "会計の問題" | "記録不可", message: string, blocksClaim: boolean } }> }, heldReceipts: Array<{ claimMonth: string, insuranceName: string, payer: "社会保険" | "国民健康保険" | "労災" | null, specialNotes: Array<string>, patient: { id: number, patientNumber: string, name: string, kana: string }, problems: Array<{ kind: "外来請求未確定" | "入院請求未確定" | "未取込オーダー" | "入院保険組合せ未登録" | "保険無効" | "公費無効" | "算定日なし" | "必須コメントなし" | "病名なし" | "会計の問題" | "記録不可", message: string, blocksClaim: boolean }>, receipt: { id: number, scope: "外来" | "入院", status: "通常" | "請求保留" | "システム保留" | "保留解除", treatmentMonth: string, periodStart: string, periodEnd: string, actualDays: number, totalPoints: number, insuranceCombinationId: number } }> };

export type OpenReceiptsMutationVariables = Exact<{
  claimMonth: string;
}>;


export type OpenReceiptsMutation = { openReceipts: { claimMonth: string } };

export type ReleaseReceiptMutationVariables = Exact<{
  id: number;
  claimMonth: string;
  insuranceConfirmed?: boolean | null | undefined;
}>;


export type ReleaseReceiptMutation = { releaseReceipt: { claimMonth: string } };

export type SpecialNoteCodesQueryVariables = Exact<{ [key: string]: never; }>;


export type SpecialNoteCodesQuery = { specialNoteCodes: Array<{ label: string }> };

export type RegisterReceiptRemarkMutationVariables = Exact<{
  patientId: number;
  input: ReceiptRemarkInput;
}>;


export type RegisterReceiptRemarkMutation = { registerReceiptRemark: { id: number } };

export type UpdateReceiptRemarkMutationVariables = Exact<{
  id: number;
  input: ReceiptRemarkInput;
}>;


export type UpdateReceiptRemarkMutation = { updateReceiptRemark: { id: number } };

export type RegisterSymptomDescriptionsMutationVariables = Exact<{
  patientId: number;
  input: SymptomDescriptionInput;
}>;


export type RegisterSymptomDescriptionsMutation = { registerSymptomDescriptions: Array<{ id: number }> };

export type UpdateSymptomDescriptionsMutationVariables = Exact<{
  id: number;
  input: SymptomDescriptionInput;
}>;


export type UpdateSymptomDescriptionsMutation = { updateSymptomDescriptions: Array<{ id: number }> };

export type RegisterSpecialNoteMutationVariables = Exact<{
  patientId: number;
  input: SpecialNoteInput;
}>;


export type RegisterSpecialNoteMutation = { registerSpecialNote: { id: number } };

export type UpdateSpecialNoteMutationVariables = Exact<{
  id: number;
  input: SpecialNoteInput;
}>;


export type UpdateSpecialNoteMutation = { updateSpecialNote: { id: number } };

export type AdjustmentFieldsFragment = { doctorName: string | null, adjustment: { id: number, decision: "未処理" | "受け入れ" | "再審査" | "修正して再請求", itemName: string | null, pointDifference: number, reason: string | null, reasonCode: string | null, receiptId: number | null }, insurer: { currentInsurerNumber: string | null, insurerNumber: string, symbol: string | null, number: string | null, validFrom: string | null, isConfirmed: boolean } | null, request: { id: number, kind: "再審査" | "取下げ", status: "作成中" | "申出中" | "結果済", reason: string, result: "復活" | "原審どおり" | "取下げ済" | null, submittedOn: string | null } | null };

export type NoticeFieldsFragment = { isProcessed: boolean, notice: { id: number, kind: "受付処理結果" | "増減点連絡書" | "資格確認結果連絡書" | "枝番特定結果" | "支払通知", claimMonth: string, payer: "社会保険" | "国民健康保険", receivedAt: string, paidAmount: string | null }, receipts: Array<{ patientName: string, patientNumber: string | null, treatmentMonth: string, scope: "外来" | "入院", claimedPoints: number | null, receivablePoints: number | null, receivableAmount: string | null, patient: { id: number } | null, receipt: { id: number } | null, adjustments: Array<{ doctorName: string | null, adjustment: { id: number, decision: "未処理" | "受け入れ" | "再審査" | "修正して再請求", itemName: string | null, pointDifference: number, reason: string | null, reasonCode: string | null, receiptId: number | null }, insurer: { currentInsurerNumber: string | null, insurerNumber: string, symbol: string | null, number: string | null, validFrom: string | null, isConfirmed: boolean } | null, request: { id: number, kind: "再審査" | "取下げ", status: "作成中" | "申出中" | "結果済", reason: string, result: "復活" | "原審どおり" | "取下げ済" | null, submittedOn: string | null } | null }> }> };

export type ReviewNoticesQueryVariables = Exact<{
  from: string;
  to: string;
}>;


export type ReviewNoticesQuery = { reviewNotices: Array<{ isProcessed: boolean, notice: { id: number, kind: "受付処理結果" | "増減点連絡書" | "資格確認結果連絡書" | "枝番特定結果" | "支払通知", claimMonth: string, payer: "社会保険" | "国民健康保険", receivedAt: string, paidAmount: string | null }, receipts: Array<{ patientName: string, patientNumber: string | null, treatmentMonth: string, scope: "外来" | "入院", claimedPoints: number | null, receivablePoints: number | null, receivableAmount: string | null, patient: { id: number } | null, receipt: { id: number } | null, adjustments: Array<{ doctorName: string | null, adjustment: { id: number, decision: "未処理" | "受け入れ" | "再審査" | "修正して再請求", itemName: string | null, pointDifference: number, reason: string | null, reasonCode: string | null, receiptId: number | null }, insurer: { currentInsurerNumber: string | null, insurerNumber: string, symbol: string | null, number: string | null, validFrom: string | null, isConfirmed: boolean } | null, request: { id: number, kind: "再審査" | "取下げ", status: "作成中" | "申出中" | "結果済", reason: string, result: "復活" | "原審どおり" | "取下げ済" | null, submittedOn: string | null } | null }> }> }> };

export type AvailableReviewNoticesQueryVariables = Exact<{ [key: string]: never; }>;


export type AvailableReviewNoticesQuery = { availableReviewNotices: Array<{ id: number, fileName: string, kind: "受付処理結果" | "増減点連絡書" | "資格確認結果連絡書" | "枝番特定結果" | "支払通知", payer: "社会保険" | "国民健康保険", claimMonth: string }> };

export type DownloadReviewNoticeMutationVariables = Exact<{
  id: number;
}>;


export type DownloadReviewNoticeMutation = { downloadReviewNotice: { storageKey: string } };

export type ImportReviewNoticeMutationVariables = Exact<{
  storageKey: string;
}>;


export type ImportReviewNoticeMutation = { importReviewNotice: { isProcessed: boolean } };

export type RequestFieldsFragment = { id: number, kind: "再審査" | "取下げ", status: "作成中" | "申出中" | "結果済", reason: string, result: "復活" | "原審どおり" | "取下げ済" | null, submittedOn: string | null };

export type SubmitReassessmentMutationVariables = Exact<{
  requestId: number;
}>;


export type SubmitReassessmentMutation = { submitReassessment: { request: { id: number } } };

export type RecordReassessmentMutationVariables = Exact<{
  requestId: number;
  result: "復活" | "原審どおり" | "取下げ済";
}>;


export type RecordReassessmentMutation = { recordReassessmentResult: { id: number } };

export type ReassessmentDocumentQueryVariables = Exact<{
  requestId: number;
}>;


export type ReassessmentDocumentQuery = { reassessmentDocument: { claimMonth: string, insurerNumber: string | null, itemName: string | null, payer: "社会保険" | "国民健康保険", pointDifference: number | null, reviewReason: string | null, institution: { name: string, institutionCode: string, address: string, phoneNumber: string }, patient: { name: string, patientNumber: string }, receipt: { treatmentMonth: string, scope: "外来" | "入院", totalPoints: number }, request: { kind: "再審査" | "取下げ", reason: string, submittedOn: string | null } } };

export type ReceiptPreviewQueryVariables = Exact<{
  id: number;
  patientId: number;
  purpose: "請求用" | "点検用";
}>;


export type ReceiptPreviewQuery = { receiptPreview: { canBeClaimed: boolean, problems: Array<{ kind: "外来請求未確定" | "入院請求未確定" | "未取込オーダー" | "入院保険組合せ未登録" | "保険無効" | "公費無効" | "算定日なし" | "必須コメントなし" | "病名なし" | "会計の問題" | "記録不可", message: string, blocksClaim: boolean }>, outsidePrescriptions: Array<{ orderId: number, issuedOn: string, rps: Array<{ rp: { id: number }, items: Array<{ name: string }> }> }>, content: { patientName: string, totalPoints: number, dpcPoints: number, burdenRate: number | null, specialNotes: Array<string>, institution: { name: string, institutionCode: string }, patient: { birthDate: string | null, sex: "男" | "女" | "不明" }, insurance: { insurerNumber: string, symbol: string | null, number: string, relationship: "本人" | "家族" } | null, subsidies: Array<{ subsidy: { id: number, payerNumber: string, recipientNumber: string | null }, system: { name: string } }>, diseases: Array<{ disease: { id: number, displayName: string, isMain: boolean, startDate: string, outcome: "治癒" | "軽快" | "中止" | "死亡" | "転医" | null } }>, lines: Array<{ categoryCode: string, points: number, times: number, items: Array<{ code: string | null, name: string, quantity: string, isComment: boolean, isCombined: boolean, commentValue: string | null }> }>, meals: Array<{ name: string, count: number, amount: string }>, remarks: Array<{ id: number, text: string, commentMasterId: number | null, insuranceCombinationId: number | null, monthFrom: string, monthTo: string | null, scope: "外来" | "入院", orderId: number | null, hospitalizationId: number | null }>, symptomDescriptions: Array<{ id: number, category: string, text: string, insuranceCombinationId: number | null, monthFrom: string, monthTo: string | null, scope: "外来" | "入院" }> } }, receiptSpecialNotes: Array<{ id: number, code: string, startDate: string, endDate: string | null }> };

export type RemoveReceiptRemarkMutationVariables = Exact<{
  id: number;
}>;


export type RemoveReceiptRemarkMutation = { removeReceiptRemark: boolean };

export type RemoveSymptomDescriptionsMutationVariables = Exact<{
  id: number;
}>;


export type RemoveSymptomDescriptionsMutation = { removeSymptomDescriptions: boolean };

export type RemoveSpecialNoteMutationVariables = Exact<{
  id: number;
}>;


export type RemoveSpecialNoteMutation = { removeSpecialNote: boolean };

export type ReceiptProblemFieldsFragment = { kind: "外来請求未確定" | "入院請求未確定" | "未取込オーダー" | "入院保険組合せ未登録" | "保険無効" | "公費無効" | "算定日なし" | "必須コメントなし" | "病名なし" | "会計の問題" | "記録不可", message: string, blocksClaim: boolean };

export type ReceiptFieldsFragment = { claimMonth: string, insuranceName: string, payer: "社会保険" | "国民健康保険" | "労災" | null, specialNotes: Array<string>, patient: { id: number, patientNumber: string, name: string, kana: string }, problems: Array<{ kind: "外来請求未確定" | "入院請求未確定" | "未取込オーダー" | "入院保険組合せ未登録" | "保険無効" | "公費無効" | "算定日なし" | "必須コメントなし" | "病名なし" | "会計の問題" | "記録不可", message: string, blocksClaim: boolean }>, receipt: { id: number, scope: "外来" | "入院", status: "通常" | "請求保留" | "システム保留" | "保留解除", treatmentMonth: string, periodStart: string, periodEnd: string, actualDays: number, totalPoints: number, insuranceCombinationId: number } };

export type HoldReceiptMutationVariables = Exact<{
  id: number;
}>;


export type HoldReceiptMutation = { holdReceipt: { claimMonth: string } };

export type ReturnFilesQueryVariables = Exact<{
  from: string;
  to: string;
}>;


export type ReturnFilesQuery = { returnFiles: Array<{ notice: string, file: { id: number, kind: "原審査（HEN）" | "再審査（SAH）", payer: "社会保険" | "国民健康保険", processedMonth: string, uploadedAt: string, submittedAt: string | null }, receipts: Array<{ receiptNumber: number, patientName: string, scope: "外来" | "入院", state: "未修正" | "修正済" | "再請求済" | "月遅れ請求", treatmentMonth: string, patient: { id: number, patientNumber: string } | null, receipt: { id: number, status: "通常" | "請求保留" | "システム保留" | "保留解除" } | null, reasons: Array<{ id: number, code: string | null, reason: string, isFixed: boolean }> }> }> };

export type AvailableReturnFilesQueryVariables = Exact<{ [key: string]: never; }>;


export type AvailableReturnFilesQuery = { availableReturnFiles: Array<{ id: number, fileName: string, kind: "原審査（HEN）" | "再審査（SAH）", payer: "社会保険" | "国民健康保険", processedOn: string, downloadableUntil: string }> };

export type DownloadReturnFileMutationVariables = Exact<{
  id: number;
}>;


export type DownloadReturnFileMutation = { downloadReturnFile: { storageKey: string } };

export type ImportReturnFileMutationVariables = Exact<{
  storageKey: string;
}>;


export type ImportReturnFileMutation = { importReturnFile: { file: { id: number } } };

export type MarkReturnReasonMutationVariables = Exact<{
  id: number;
  isFixed: boolean;
}>;


export type MarkReturnReasonMutation = { markReturnReason: { notice: string } };

export type CreateReclaimFileMutationVariables = Exact<{
  id: number;
  claimMonth: string;
}>;


export type CreateReclaimFileMutation = { createReclaimFile: { file: { id: number, payer: "社会保険" | "国民健康保険" | "労災" } } };

export type StatisticFieldsFragment = { code: string | null, name: string, count: number, reducedPoints: number };

export type ReviewStatisticsQueryVariables = Exact<{
  from: string;
  to: string;
}>;


export type ReviewStatisticsQuery = { reviewStatistics: { totalCount: number, totalReducedPoints: number, byItem: Array<{ code: string | null, name: string, count: number, reducedPoints: number }>, byReason: Array<{ code: string | null, name: string, count: number, reducedPoints: number }>, byDoctor: Array<{ code: string | null, name: string, count: number, reducedPoints: number }> } };

export type ClaimWithdrawalsQueryVariables = Exact<{
  statuses?: Array<"作成中" | "申出中" | "結果済"> | "作成中" | "申出中" | "結果済" | null | undefined;
  month?: string | null | undefined;
}>;


export type ClaimWithdrawalsQuery = { claimWithdrawals: Array<{ claimMonth: string, payer: "社会保険" | "国民健康保険" | null, patient: { id: number, patientNumber: string, name: string }, receipt: { id: number, treatmentMonth: string, scope: "外来" | "入院" }, request: { id: number, kind: "再審査" | "取下げ", status: "作成中" | "申出中" | "結果済", reason: string, result: "復活" | "原審どおり" | "取下げ済" | null, submittedOn: string | null } }> };

export type CreateClaimWithdrawalMutationVariables = Exact<{
  receiptId: number;
  reason: string;
}>;


export type CreateClaimWithdrawalMutation = { createClaimWithdrawal: { id: number } };

export type FinishConsultationMutationVariables = Exact<{
  sessionId: number;
}>;


export type FinishConsultationMutation = { finishConsultation: { isEditable: boolean } };

export type OlderRecordsQueryVariables = Exact<{
  sessionId: number;
  before: string;
}>;


export type OlderRecordsQuery = { pastOutpatientRecords: Array<{ id: number, content: string, status: "未承認" | "承認済" | "削除済", patientId: number, authorId: number, performedAt: string, sessionId: number | null }> };

export type QuoteRecordMutationVariables = Exact<{
  sessionId: number;
  documentId: number;
}>;


export type QuoteRecordMutation = { quoteRecord: { id: number } };

export type CopyOrderMutationVariables = Exact<{
  orderId: number;
  header: OrderHeaderInput;
}>;


export type CopyOrderMutation = { copyOrder: { doctorName: string } };

export type SinceLastQueryVariables = Exact<{
  patientId: number;
  from: string;
  to: string;
}>;


export type SinceLastQuery = { labTestResults: Array<{ name: string, rows: Array<{ labTest: { id: number, name: string, unit: string | null }, range: { lowerLimit: string | null, upperLimit: string | null } | null, cells: Array<{ testedOn: string, result: { value: string, abnormalFlag: "H" | "L" | null } | null }> }> }>, measurementCategories: Array<{ items: Array<{ item: { id: number, name: string, unit: string | null } }> }>, measurements: Array<{ record: { recordedAt: string }, values: Array<{ measurementItemId: number, value: string, abnormalFlag: "H" | "L" | null }> }> };

export type RecordTemplatesQueryVariables = Exact<{ [key: string]: never; }>;


export type RecordTemplatesQuery = { recordTemplates: Array<{ id: number, name: string, content: string }> };

export type InsertRecordTemplateMutationVariables = Exact<{
  sessionId: number;
  id: number;
}>;


export type InsertRecordTemplateMutation = { insertRecordTemplate: { id: number } };

export type RecordDocumentFragment = { id: number, content: string, status: "未承認" | "承認済" | "削除済", patientId: number, authorId: number, performedAt: string, sessionId: number | null };

export type OutpatientRecordQueryVariables = Exact<{
  sessionId: number;
}>;


export type OutpatientRecordQuery = { outpatientRecord: { editorName: string | null, isEditable: boolean, aiConfirmedBy: string | null, session: { id: number, status: "受付" | "診察中" | "会計待" | "会計済", patientId: number, doctorId: number, scheduledAt: string, patientMemo: string | null, visitPurposeId: number }, record: { id: number, content: string, status: "未承認" | "承認済" | "削除済", patientId: number, authorId: number, performedAt: string, sessionId: number | null } | null, pastRecords: Array<{ id: number, content: string, status: "未承認" | "承認済" | "削除済", patientId: number, authorId: number, performedAt: string, sessionId: number | null }> } };

export type OpenConfirmationsQueryVariables = Exact<{ [key: string]: never; }>;


export type OpenConfirmationsQuery = { confirmationRequests: Array<{ id: number, patientId: number, clinicalDocumentId: number | null, patientDiseaseId: number | null, requestedBy: number }> };

export type OpenOutpatientRecordMutationVariables = Exact<{
  sessionId: number;
}>;


export type OpenOutpatientRecordMutation = { openOutpatientRecord: { isEditable: boolean } };

export type CloseOutpatientRecordMutationVariables = Exact<{
  sessionId: number;
}>;


export type CloseOutpatientRecordMutation = { closeOutpatientRecord: boolean };

export type KeepOutpatientRecordOpenMutationVariables = Exact<{
  sessionId: number;
}>;


export type KeepOutpatientRecordOpenMutation = { keepOutpatientRecordOpen: boolean };

export type SaveOutpatientRecordMutationVariables = Exact<{
  sessionId: number;
  input: RecordInput;
}>;


export type SaveOutpatientRecordMutation = { saveOutpatientRecord: { id: number } };

export type SearchDiseasesQueryVariables = Exact<{
  keyword: string;
}>;


export type SearchDiseasesQuery = { searchDiseases: Array<{ code: string, name: string, icd10Code: string | null }> };

export type ComposeDiseaseQueryVariables = Exact<{
  code: string;
  modifiers?: Array<DiseaseModifierInput> | DiseaseModifierInput | null | undefined;
  isSuspected?: boolean | null | undefined;
}>;


export type ComposeDiseaseQuery = { composeDisease: { displayName: string, icd10Code: string | null } };

export type RegisterDiseaseMutationVariables = Exact<{
  patientId: number;
  doctorId?: number | null | undefined;
  input: DiseaseInput;
}>;


export type RegisterDiseaseMutation = { registerPatientDisease: { disease: { id: number } } };

export type UpdateDiseaseMutationVariables = Exact<{
  id: number;
  doctorId?: number | null | undefined;
  input: DiseaseInput;
}>;


export type UpdateDiseaseMutation = { updatePatientDisease: { disease: { id: number } } };

export type PatientDiseasesQueryVariables = Exact<{
  patientId: number;
}>;


export type PatientDiseasesQuery = { patientDiseases: Array<{ disease: { id: number, displayName: string, isMain: boolean, isSuspected: boolean, scope: "外来" | "入院" | "入院・外来", startDate: string, endDate: string | null, outcome: "治癒" | "軽快" | "中止" | "死亡" | "転医" | null, status: "未承認" | "承認済", dpcRole: "主傷病" | "入院の契機" | "医療資源を最も投入" | "医療資源を２番目に投入" | "入院時併存症" | "入院後発症疾患" | null, insuranceCombinationId: number | null, showsOnReceipt: boolean, isForStatistics: boolean | null, isWorkRelated: "不明" | "職務上" | "職務外" | null, managementFee: string | null, patientTrafficAccidentId: number | null }, master: { code: string, name: string, icd10Code: string | null }, modifiers: Array<{ modifierCode: string, name: string, position: "接頭語" | "接尾語" }> }> };

export type InsuranceCombinationsQueryVariables = Exact<{
  patientId: number;
  on: string;
}>;


export type InsuranceCombinationsQuery = { insuranceCombinations: Array<{ id: number, name: string }> };

export type UpdateDiseaseOutcomesMutationVariables = Exact<{
  ids: Array<number> | number;
  outcome: "治癒" | "軽快" | "中止" | "死亡" | "転医";
  endDate: string;
  doctorId?: number | null | undefined;
}>;


export type UpdateDiseaseOutcomesMutation = { updateDiseaseOutcomes: Array<{ disease: { id: number } }> };

export type CostEstimatePreviewQueryVariables = Exact<{
  sessionId?: number | null | undefined;
  hospitalizationId?: number | null | undefined;
  through?: string | null | undefined;
}>;


export type CostEstimatePreviewQuery = { previewCostEstimate: { hasJapaneseInsurance: boolean, insuranceName: string, yenPerPoint: string, points: string, calculatedAmount: string, burdenLimit: string | null, contents: Array<string>, problems: Array<string> } };

export type CostEstimatesQueryVariables = Exact<{
  patientId: number;
}>;


export type CostEstimatesQuery = { costEstimates: Array<{ currentAmount: string, isNearLimit: boolean, estimate: { id: number, sessionId: number | null, hospitalizationId: number | null, lowAmount: string, highAmount: string, presentedBy: number, presentedAt: string, answer: "進める" | "医師と相談する" | "考えたい" } }> };

export type SaveCostEstimateMutationVariables = Exact<{
  input: CostEstimateInput;
}>;


export type SaveCostEstimateMutation = { saveCostEstimate: { isNearLimit: boolean } };

export type SelfPayStandardsQueryVariables = Exact<{ [key: string]: never; }>;


export type SelfPayStandardsQuery = { selfPayStandards: Array<{ id: number, yenPerPoint: string, validFrom: string, validTo: string | null }> };

export type SaveSelfPayStandardMutationVariables = Exact<{
  id?: number | null | undefined;
  input: SelfPayStandardInput;
}>;


export type SaveSelfPayStandardMutation = { saveSelfPayStandard: { id: number } };

export type DeleteSelfPayStandardMutationVariables = Exact<{
  id: number;
}>;


export type DeleteSelfPayStandardMutation = { deleteSelfPayStandard: boolean };

export type SaveExplanationMutationVariables = Exact<{
  id: number;
  input: ExplanationAnswerInput;
}>;


export type SaveExplanationMutation = { saveExplanation: { formName: string, formVersion: number, isImportant: boolean, questions: Array<string>, missing: Array<string>, record: { id: number, patientId: number, sessionId: number | null, hospitalizationId: number | null, explanationFormId: number, explainedBy: number, listener: string, language: string, interpretation: "医療通訳（対面）" | "医療通訳（電話）" | "医療通訳（ビデオ）" | "院内の職員" | "家族や知人" | "翻訳機器" | "通訳なし", interpreterName: string | null, interpretationReason: string | null, shownJapanese: string, shownTranslation: string | null, addedText: string | null, patientWords: string | null, understanding: "確かめた" | "確かめられなかった" | null, decision: "同意する" | "同意しない" | "考えたい" | null, decisionReason: string | null, signatureFileId: number | null, startedAt: string, endedAt: string | null, isLateEntry: boolean, status: "下書き" | "確定" | "訂正済", previousRecordId: number | null, correctionReason: string | null } } };

export type DiscardExplanationMutationVariables = Exact<{
  id: number;
}>;


export type DiscardExplanationMutation = { discardExplanation: boolean };

export type ConfirmExplanationMutationVariables = Exact<{
  id: number;
}>;


export type ConfirmExplanationMutation = { confirmExplanation: { formName: string, formVersion: number, isImportant: boolean, questions: Array<string>, missing: Array<string>, record: { id: number, patientId: number, sessionId: number | null, hospitalizationId: number | null, explanationFormId: number, explainedBy: number, listener: string, language: string, interpretation: "医療通訳（対面）" | "医療通訳（電話）" | "医療通訳（ビデオ）" | "院内の職員" | "家族や知人" | "翻訳機器" | "通訳なし", interpreterName: string | null, interpretationReason: string | null, shownJapanese: string, shownTranslation: string | null, addedText: string | null, patientWords: string | null, understanding: "確かめた" | "確かめられなかった" | null, decision: "同意する" | "同意しない" | "考えたい" | null, decisionReason: string | null, signatureFileId: number | null, startedAt: string, endedAt: string | null, isLateEntry: boolean, status: "下書き" | "確定" | "訂正済", previousRecordId: number | null, correctionReason: string | null } } };

export type CorrectExplanationMutationVariables = Exact<{
  id: number;
  reason: string;
}>;


export type CorrectExplanationMutation = { correctExplanation: { formName: string, formVersion: number, isImportant: boolean, questions: Array<string>, missing: Array<string>, record: { id: number, patientId: number, sessionId: number | null, hospitalizationId: number | null, explanationFormId: number, explainedBy: number, listener: string, language: string, interpretation: "医療通訳（対面）" | "医療通訳（電話）" | "医療通訳（ビデオ）" | "院内の職員" | "家族や知人" | "翻訳機器" | "通訳なし", interpreterName: string | null, interpretationReason: string | null, shownJapanese: string, shownTranslation: string | null, addedText: string | null, patientWords: string | null, understanding: "確かめた" | "確かめられなかった" | null, decision: "同意する" | "同意しない" | "考えたい" | null, decisionReason: string | null, signatureFileId: number | null, startedAt: string, endedAt: string | null, isLateEntry: boolean, status: "下書き" | "確定" | "訂正済", previousRecordId: number | null, correctionReason: string | null } } };

export type StartExplanationMutationVariables = Exact<{
  input: ExplanationStartInput;
}>;


export type StartExplanationMutation = { startExplanation: { formName: string, formVersion: number, isImportant: boolean, questions: Array<string>, missing: Array<string>, record: { id: number, patientId: number, sessionId: number | null, hospitalizationId: number | null, explanationFormId: number, explainedBy: number, listener: string, language: string, interpretation: "医療通訳（対面）" | "医療通訳（電話）" | "医療通訳（ビデオ）" | "院内の職員" | "家族や知人" | "翻訳機器" | "通訳なし", interpreterName: string | null, interpretationReason: string | null, shownJapanese: string, shownTranslation: string | null, addedText: string | null, patientWords: string | null, understanding: "確かめた" | "確かめられなかった" | null, decision: "同意する" | "同意しない" | "考えたい" | null, decisionReason: string | null, signatureFileId: number | null, startedAt: string, endedAt: string | null, isLateEntry: boolean, status: "下書き" | "確定" | "訂正済", previousRecordId: number | null, correctionReason: string | null } } };

export type ExplanationFormFieldsFragment = { state: "承認待ち" | "開始前" | "使用中" | "終了", usedCount: number, problems: Array<string>, form: { id: number, name: string, version: number, isImportant: boolean, questions: string | null, registeredBy: number, approvedBy: number | null, validFrom: string, validTo: string | null }, texts: Array<{ id: number, language: string, content: string, origin: "国の説明資料" | "専門家の翻訳" | "自院の日本語" | "機械翻訳", backTranslation: string | null, status: "下書き" | "承認済" | "日本語と不一致" }> };

export type ExplanationRecordFieldsFragment = { formName: string, formVersion: number, isImportant: boolean, questions: Array<string>, missing: Array<string>, record: { id: number, patientId: number, sessionId: number | null, hospitalizationId: number | null, explanationFormId: number, explainedBy: number, listener: string, language: string, interpretation: "医療通訳（対面）" | "医療通訳（電話）" | "医療通訳（ビデオ）" | "院内の職員" | "家族や知人" | "翻訳機器" | "通訳なし", interpreterName: string | null, interpretationReason: string | null, shownJapanese: string, shownTranslation: string | null, addedText: string | null, patientWords: string | null, understanding: "確かめた" | "確かめられなかった" | null, decision: "同意する" | "同意しない" | "考えたい" | null, decisionReason: string | null, signatureFileId: number | null, startedAt: string, endedAt: string | null, isLateEntry: boolean, status: "下書き" | "確定" | "訂正済", previousRecordId: number | null, correctionReason: string | null } };

export type ExplanationFormsQueryVariables = Exact<{ [key: string]: never; }>;


export type ExplanationFormsQuery = { explanationForms: Array<{ state: "承認待ち" | "開始前" | "使用中" | "終了", usedCount: number, problems: Array<string>, form: { id: number, name: string, version: number, isImportant: boolean, questions: string | null, registeredBy: number, approvedBy: number | null, validFrom: string, validTo: string | null }, texts: Array<{ id: number, language: string, content: string, origin: "国の説明資料" | "専門家の翻訳" | "自院の日本語" | "機械翻訳", backTranslation: string | null, status: "下書き" | "承認済" | "日本語と不一致" }> }> };

export type ExplanationRecordsQueryVariables = Exact<{
  patientId: number;
}>;


export type ExplanationRecordsQuery = { explanationRecords: Array<{ formName: string, formVersion: number, isImportant: boolean, questions: Array<string>, missing: Array<string>, record: { id: number, patientId: number, sessionId: number | null, hospitalizationId: number | null, explanationFormId: number, explainedBy: number, listener: string, language: string, interpretation: "医療通訳（対面）" | "医療通訳（電話）" | "医療通訳（ビデオ）" | "院内の職員" | "家族や知人" | "翻訳機器" | "通訳なし", interpreterName: string | null, interpretationReason: string | null, shownJapanese: string, shownTranslation: string | null, addedText: string | null, patientWords: string | null, understanding: "確かめた" | "確かめられなかった" | null, decision: "同意する" | "同意しない" | "考えたい" | null, decisionReason: string | null, signatureFileId: number | null, startedAt: string, endedAt: string | null, isLateEntry: boolean, status: "下書き" | "確定" | "訂正済", previousRecordId: number | null, correctionReason: string | null } }> };

export type SaveExplanationFormMutationVariables = Exact<{
  id?: number | null | undefined;
  input: ExplanationFormInput;
}>;


export type SaveExplanationFormMutation = { saveExplanationForm: { state: "承認待ち" | "開始前" | "使用中" | "終了", usedCount: number, problems: Array<string>, form: { id: number, name: string, version: number, isImportant: boolean, questions: string | null, registeredBy: number, approvedBy: number | null, validFrom: string, validTo: string | null }, texts: Array<{ id: number, language: string, content: string, origin: "国の説明資料" | "専門家の翻訳" | "自院の日本語" | "機械翻訳", backTranslation: string | null, status: "下書き" | "承認済" | "日本語と不一致" }> } };

export type ApproveExplanationFormMutationVariables = Exact<{
  id: number;
}>;


export type ApproveExplanationFormMutation = { approveExplanationForm: { state: "承認待ち" | "開始前" | "使用中" | "終了", usedCount: number, problems: Array<string>, form: { id: number, name: string, version: number, isImportant: boolean, questions: string | null, registeredBy: number, approvedBy: number | null, validFrom: string, validTo: string | null }, texts: Array<{ id: number, language: string, content: string, origin: "国の説明資料" | "専門家の翻訳" | "自院の日本語" | "機械翻訳", backTranslation: string | null, status: "下書き" | "承認済" | "日本語と不一致" }> } };

export type DeleteExplanationFormMutationVariables = Exact<{
  id: number;
}>;


export type DeleteExplanationFormMutation = { deleteExplanationForm: boolean };

export type FacilityFilingQueryVariables = Exact<{
  id: number;
}>;


export type FacilityFilingQuery = { facilityFiling: { canSubmit: boolean, formNumbers: Array<string>, standard: { id: number, name: string, notation: string | null }, criteria: Array<{ from: string, to: string, months: number, shortage: string | null, criterion: { id: number, name: string, notation: string, comparison: "以上" | "以下" | "未満", threshold: string, formula: string, exclusion: string | null, formNumber: string | null, periodType: "直近１月" | "直近３月" | "直近４月" | "直近６月" | "直近１年" | "前年１～１２月" | "前年度" }, result: { value: string, numerator: string, denominator: string, judgement: "適合" | "一時的変動" | "不適合", decision: "経過観察" | "改善" | "変更届" | null, yearMonth: string } | null }> } };

export type RecalculateFacilityFilingMutationVariables = Exact<{
  id: number;
}>;


export type RecalculateFacilityFilingMutation = { recalculateFacilityFiling: { canSubmit: boolean } };

export type ExportFacilityFilingQueryVariables = Exact<{
  id: number;
}>;


export type ExportFacilityFilingQuery = { exportFacilityFiling: string };

export type SubmitFacilityFilingMutationVariables = Exact<{
  id: number;
  submittedOn?: string | null | undefined;
}>;


export type SubmitFacilityFilingMutation = { submitFacilityFiling: { id: number } };

export type WardStaffingQueryVariables = Exact<{
  wardId: number;
  yearMonth: string;
}>;


export type WardStaffingQuery = { wardStaffing: { meetsRatio: boolean, nightExcessHours: string, nightExcessMonths: number, nightNurses: string, notice: string | null, nursingRatio: number, patientsFrom: string, patientsTo: string, report: { averageNightHours: string, averagePatients: number, nursesPerDay: string, requiredNurses: number, status: "未確定" | "確定" }, people: Array<{ countedHours: string, excludedHours: string, isNurse: boolean, nightExclusion: string | null, nightHours: string, staff: { id: number, name: string, occupation: string | null }, shifts: Array<{ id: number, startsAt: string, endsAt: string, excludedMinutes: number, nightMinutes: number, isNightOnly: boolean }> }> } };

export type ImportNursingShiftsMutationVariables = Exact<{
  wardId: number;
  yearMonth: string;
  nightStartsAt: string;
  csv: string;
  isCheckOnly?: boolean | null | undefined;
}>;


export type ImportNursingShiftsMutation = { importNursingShifts: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type CorrectNursingShiftMutationVariables = Exact<{
  id: number;
  excludedMinutes: number;
  nightMinutes: number;
}>;


export type CorrectNursingShiftMutation = { correctNursingShift: { meetsRatio: boolean } };

export type ConfirmWardStaffingMutationVariables = Exact<{
  wardId: number;
  yearMonth: string;
}>;


export type ConfirmWardStaffingMutation = { confirmWardStaffing: { meetsRatio: boolean } };

export type ExportForm9QueryVariables = Exact<{
  wardId: number;
  yearMonth: string;
}>;


export type ExportForm9Query = { exportForm9: string };

export type PrepareFacilityFilingMutationVariables = Exact<{
  input: FacilityFilingInput;
}>;


export type PrepareFacilityFilingMutation = { prepareFacilityFiling: { standard: { id: number } } };

export type RegisterAcceptedStandardMutationVariables = Exact<{
  input: AcceptedStandardInput;
}>;


export type RegisterAcceptedStandardMutation = { registerAcceptedStandard: { id: number } };

export type RegisterFacilityTaskMutationVariables = Exact<{
  input: FacilityTaskInput;
}>;


export type RegisterFacilityTaskMutation = { registerFacilityTask: { id: number } };

export type EnterCriterionResultMutationVariables = Exact<{
  criterionId: number;
  standardId: number;
  yearMonth: string;
  numerator: string;
  denominator: string;
}>;


export type EnterCriterionResultMutation = { enterCriterionResult: { id: number } };

export type DecideFacilityCriterionMutationVariables = Exact<{
  criterionId: number;
  standardId: number;
  yearMonth: string;
  decision: "経過観察" | "改善" | "変更届";
}>;


export type DecideFacilityCriterionMutation = { decideFacilityCriterion: { id: number } };

export type CompleteFacilityTaskMutationVariables = Exact<{
  id: number;
}>;


export type CompleteFacilityTaskMutation = { completeFacilityTask: { id: number } };

export type AcceptFacilityFilingMutationVariables = Exact<{
  id: number;
  number: string;
  acceptedOn: string;
  transitionalUntil?: string | null | undefined;
}>;


export type AcceptFacilityFilingMutation = { acceptFacilityFiling: { validFrom: string } };

export type ReturnFacilityFilingMutationVariables = Exact<{
  id: number;
  reason: string;
}>;


export type ReturnFacilityFilingMutation = { returnFacilityFiling: { id: number } };

export type WithdrawFacilityStandardMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type WithdrawFacilityStandardMutation = { withdrawFacilityStandard: { id: number } };

export type SaveFacilityFilingCopyMutationVariables = Exact<{
  id: number;
  storageKey: string;
}>;


export type SaveFacilityFilingCopyMutation = { saveFacilityFilingCopy: { id: number } };

export type RecalculateFacilityCriteriaMutationVariables = Exact<{
  yearMonth: string;
}>;


export type RecalculateFacilityCriteriaMutation = { recalculateFacilityCriteria: Array<{ mark: "緑" | "黄" | "灰" | "赤" }> };

export type CriterionFieldsFragment = { id: number, name: string, notation: string, comparison: "以上" | "以下" | "未満", threshold: string, formula: string, exclusion: string | null, formNumber: string | null, periodType: "直近１月" | "直近３月" | "直近４月" | "直近６月" | "直近１年" | "前年１～１２月" | "前年度" };

export type CriterionResultFieldsFragment = { value: string, numerator: string, denominator: string, judgement: "適合" | "一時的変動" | "不適合", decision: "経過観察" | "改善" | "変更届" | null, yearMonth: string };

export type FacilityTaskFieldsFragment = { id: number, kind: "経過措置の再届出" | "８月の定例報告" | "変更届" | "実績報告", dueOn: string, graceUntil: string | null, formNumber: string | null, facilityStandardId: number | null, completedOn: string | null };

export type FacilityStandardsQueryVariables = Exact<{
  yearMonth: string;
}>;


export type FacilityStandardsQuery = { facilityStandards: Array<{ id: number, name: string, notation: string | null, status: "準備中" | "審査中" | "受理" | "停止中" | "辞退" | null, wardId: number | null, acceptanceNumber: string | null, acceptedOn: string | null, submittedOn: string | null, validFrom: string, validTo: string | null, returnedReason: string | null, coveredNotations: string | null, copyStorageKey: string | null, nursingRatio: number | null, nursingNeedType: "Ⅰ" | "Ⅱ" | null, transitionalUntil: string | null, suspendedFrom: string | null, suspendedTo: string | null }>, facilityCriteriaStatus: Array<{ mark: "緑" | "黄" | "灰" | "赤", standard: { id: number }, criteria: Array<{ mark: "緑" | "黄" | "灰" | "赤", isAutomatic: boolean, isUnconfirmed: boolean, margin: string | null, unmetMonths: number, toleratedMonths: number, changeDueOn: string | null, changeEffectiveFrom: string | null, criterion: { id: number, name: string, notation: string, comparison: "以上" | "以下" | "未満", threshold: string, formula: string, exclusion: string | null, formNumber: string | null, periodType: "直近１月" | "直近３月" | "直近４月" | "直近６月" | "直近１年" | "前年１～１２月" | "前年度" }, result: { value: string, numerator: string, denominator: string, judgement: "適合" | "一時的変動" | "不適合", decision: "経過観察" | "改善" | "変更届" | null, yearMonth: string } | null }> }>, facilityTasks: Array<{ id: number, kind: "経過措置の再届出" | "８月の定例報告" | "変更届" | "実績報告", dueOn: string, graceUntil: string | null, formNumber: string | null, facilityStandardId: number | null, completedOn: string | null }>, facilityTaskNotices: Array<{ daysLeft: number, task: { id: number } }> };

export type PatientFileFoldersQueryVariables = Exact<{ [key: string]: never; }>;


export type PatientFileFoldersQuery = { patientFileFolders: Array<{ id: number, name: string }> };

export type UpdatePatientFileMutationVariables = Exact<{
  id: number;
  input: PatientFileInput;
}>;


export type UpdatePatientFileMutation = { updatePatientFile: { id: number } };

export type DeletePatientFileMutationVariables = Exact<{
  id: number;
}>;


export type DeletePatientFileMutation = { deletePatientFile: boolean };

export type PatientFilesQueryVariables = Exact<{
  patientId: number;
}>;


export type PatientFilesQuery = { patientFiles: Array<{ id: number, title: string, memo: string | null, mimeType: string, storageKey: string, uploadedAt: string, patientFileFolderId: number | null }> };

export type SavePatientFileMutationVariables = Exact<{
  patientId: number;
  storageKey: string;
  input: PatientFileInput;
}>;


export type SavePatientFileMutation = { savePatientFile: { id: number } };

export type ForeignMedicineCandidateQueryVariables = Exact<{
  id: number;
}>;


export type ForeignMedicineCandidateQuery = { foreignMedicineCandidate: { result: "読めた" | "一部だけ読めた" | "読めない", madeBy: "本物" | "見本" | "上限で見本" | "応答なしで見本" | null, lines: Array<string>, candidate: { country: string | null, name: string | null, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, ingredients: Array<{ name: string, strength: string | null }> }, known: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null } };

export type CheckForeignMedicineMutationVariables = Exact<{
  id: number;
  input: ForeignMedicineInput;
}>;


export type CheckForeignMedicineMutation = { checkForeignMedicine: { record: { id: number, patientId: number, photoFileId: number | null, readText: string | null, usageByPatient: string | null, status: "確認待ち" | "患者確認済" | "確認済" | "成分不明", patientConfirmedAt: string | null, checkedBy: number | null, checkedAt: string | null, endedOn: string | null }, medicine: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null, matches: Array<{ ingredientName: string, facilityMedicineId: number | null, facilityMedicineName: string | null, currentOrders: Array<string>, allergyNames: Array<string> }> } };

export type GiveUpForeignMedicineMutationVariables = Exact<{
  id: number;
}>;


export type GiveUpForeignMedicineMutation = { markForeignMedicineUnknown: { record: { id: number, patientId: number, photoFileId: number | null, readText: string | null, usageByPatient: string | null, status: "確認待ち" | "患者確認済" | "確認済" | "成分不明", patientConfirmedAt: string | null, checkedBy: number | null, checkedAt: string | null, endedOn: string | null }, medicine: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null, matches: Array<{ ingredientName: string, facilityMedicineId: number | null, facilityMedicineName: string | null, currentOrders: Array<string>, allergyNames: Array<string> }> } };

export type ForeignMedicineFieldsFragment = { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> };

export type PatientForeignMedicineFieldsFragment = { record: { id: number, patientId: number, photoFileId: number | null, readText: string | null, usageByPatient: string | null, status: "確認待ち" | "患者確認済" | "確認済" | "成分不明", patientConfirmedAt: string | null, checkedBy: number | null, checkedAt: string | null, endedOn: string | null }, medicine: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null, matches: Array<{ ingredientName: string, facilityMedicineId: number | null, facilityMedicineName: string | null, currentOrders: Array<string>, allergyNames: Array<string> }> };

export type ForeignMedicineReadingFieldsFragment = { result: "読めた" | "一部だけ読めた" | "読めない", madeBy: "本物" | "見本" | "上限で見本" | "応答なしで見本" | null, lines: Array<string>, candidate: { country: string | null, name: string | null, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, ingredients: Array<{ name: string, strength: string | null }> }, known: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null };

export type PatientForeignMedicinesQueryVariables = Exact<{
  patientId: number;
}>;


export type PatientForeignMedicinesQuery = { patientForeignMedicines: Array<{ record: { id: number, patientId: number, photoFileId: number | null, readText: string | null, usageByPatient: string | null, status: "確認待ち" | "患者確認済" | "確認済" | "成分不明", patientConfirmedAt: string | null, checkedBy: number | null, checkedAt: string | null, endedOn: string | null }, medicine: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null, matches: Array<{ ingredientName: string, facilityMedicineId: number | null, facilityMedicineName: string | null, currentOrders: Array<string>, allergyNames: Array<string> }> }> };

export type EndForeignMedicineMutationVariables = Exact<{
  id: number;
  endedOn?: string | null | undefined;
}>;


export type EndForeignMedicineMutation = { endForeignMedicine: { record: { id: number, patientId: number, photoFileId: number | null, readText: string | null, usageByPatient: string | null, status: "確認待ち" | "患者確認済" | "確認済" | "成分不明", patientConfirmedAt: string | null, checkedBy: number | null, checkedAt: string | null, endedOn: string | null }, medicine: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null, matches: Array<{ ingredientName: string, facilityMedicineId: number | null, facilityMedicineName: string | null, currentOrders: Array<string>, allergyNames: Array<string> }> } };

export type ConfirmForeignMedicineByPatientMutationVariables = Exact<{
  id: number;
  usageByPatient: string;
}>;


export type ConfirmForeignMedicineByPatientMutation = { confirmForeignMedicineByPatient: { record: { id: number, patientId: number, photoFileId: number | null, readText: string | null, usageByPatient: string | null, status: "確認待ち" | "患者確認済" | "確認済" | "成分不明", patientConfirmedAt: string | null, checkedBy: number | null, checkedAt: string | null, endedOn: string | null }, medicine: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null, matches: Array<{ ingredientName: string, facilityMedicineId: number | null, facilityMedicineName: string | null, currentOrders: Array<string>, allergyNames: Array<string> }> } };

export type DeletePatientForeignMedicineMutationVariables = Exact<{
  id: number;
}>;


export type DeletePatientForeignMedicineMutation = { deletePatientForeignMedicine: boolean };

export type ReadForeignMedicineMutationVariables = Exact<{
  storageKey: string;
}>;


export type ReadForeignMedicineMutation = { readForeignMedicine: { result: "読めた" | "一部だけ読めた" | "読めない", madeBy: "本物" | "見本" | "上限で見本" | "応答なしで見本" | null, lines: Array<string>, candidate: { country: string | null, name: string | null, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, ingredients: Array<{ name: string, strength: string | null }> }, known: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null } };

export type SavePatientForeignMedicineMutationVariables = Exact<{
  patientId: number;
  input: PatientForeignMedicineInput;
}>;


export type SavePatientForeignMedicineMutation = { savePatientForeignMedicine: { record: { id: number, patientId: number, photoFileId: number | null, readText: string | null, usageByPatient: string | null, status: "確認待ち" | "患者確認済" | "確認済" | "成分不明", patientConfirmedAt: string | null, checkedBy: number | null, checkedAt: string | null, endedOn: string | null }, medicine: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null, matches: Array<{ ingredientName: string, facilityMedicineId: number | null, facilityMedicineName: string | null, currentOrders: Array<string>, allergyNames: Array<string> }> } };

export type MarkForeignMedicineUnknownMutationVariables = Exact<{
  id: number;
}>;


export type MarkForeignMedicineUnknownMutation = { markForeignMedicineUnknown: { record: { id: number, patientId: number, photoFileId: number | null, readText: string | null, usageByPatient: string | null, status: "確認待ち" | "患者確認済" | "確認済" | "成分不明", patientConfirmedAt: string | null, checkedBy: number | null, checkedAt: string | null, endedOn: string | null }, medicine: { needsReview: boolean, medicine: { id: number, country: string, name: string, genericName: string | null, approvalNumber: string | null, dosageForm: string | null, isTraditional: boolean, sourceName: string, sourceUrl: string | null, checkedBy: number, checkedOn: string }, ingredients: Array<{ id: number, name: string, strength: string | null, facilityMedicineId: number | null, facilityMedicineName: string | null }> } | null, matches: Array<{ ingredientName: string, facilityMedicineId: number | null, facilityMedicineName: string | null, currentOrders: Array<string>, allergyNames: Array<string> }> } };

export type InstitutionHintRulesQueryVariables = Exact<{ [key: string]: never; }>;


export type InstitutionHintRulesQuery = { institutionHintRules: Array<{ itemName: string | null, checkedByName: string | null, registeredByName: string, origin: string, rule: { id: number, reviewAdjustmentId: number | null, returnReasonId: number | null, procedureCode: string | null, medicineCode: string | null, requirement: string, message: string, responsibleRole: "医師" | "看護師" | "療法士", status: "下書き" | "有効" | "停止", validFrom: string | null, stoppedOn: string | null, stopReason: string | null, registeredAt: string } }> };

export type HintRuleDraftQueryVariables = Exact<{
  reviewAdjustmentId?: number | null | undefined;
  returnReasonId?: number | null | undefined;
}>;


export type HintRuleDraftQuery = { institutionHintRuleDraft: { procedureCode: string | null, medicineCode: string | null, itemName: string | null, origin: string, requirement: string, message: string, responsibleRole: "医師" | "看護師" | "療法士", pastCount: number, pastPoints: number, nationalRules: Array<{ id: number, ruleType: "加算" | "包括" | "背反" | "算定回数" | "施設基準" | "病名" | "年齢" | "読み替え" | "準用" | "割合" | "時間帯" | "主たるもの" | "建物の人数" | "範囲の包括" | "条件" | "時間の加算", source: string | null }> } };

export type TryHintRuleQueryVariables = Exact<{
  input: InstitutionHintRuleInput;
}>;


export type TryHintRuleQuery = { tryInstitutionHintRule: { matched: number, total: number, isTooMany: boolean, includesOriginal: boolean, examples: Array<{ serviceDate: string, sessionId: number | null, hospitalizationId: number | null, patient: { name: string, patientNumber: string } }> } };

export type SaveHintRuleMutationVariables = Exact<{
  id?: number | null | undefined;
  input: InstitutionHintRuleInput;
}>;


export type SaveHintRuleMutation = { saveInstitutionHintRule: { origin: string } };

export type ActivateHintRuleMutationVariables = Exact<{
  id: number;
  checkedBy: number;
  validFrom: string;
}>;


export type ActivateHintRuleMutation = { activateInstitutionHintRule: { origin: string } };

export type StopHintRuleMutationVariables = Exact<{
  id: number;
  reason: string;
}>;


export type StopHintRuleMutation = { stopInstitutionHintRule: { origin: string } };

export type HintStatisticsQueryVariables = Exact<{
  from: string;
  to: string;
  departmentId?: number | null | undefined;
  isInpatient?: boolean | null | undefined;
}>;


export type HintStatisticsQuery = { calculationHintStatistics: Array<{ procedureCode: string, itemName: string, kind: "記録の不足" | "請求できないおそれ" | "算定漏れのおそれ", shown: number, resolved: number, notDone: number, notApplicable: number, alreadyWritten: number, proceeded: number, confirmedPoints: number, needsReview: boolean, setting: { isEnabled: boolean, extraKeywords: string | null, responsibleRole: "医師" | "看護師" | "療法士" | null, reason: string } | null }> };

export type HintExcerptsQueryVariables = Exact<{
  procedureCode: string;
  kind: "記録の不足" | "請求できないおそれ" | "算定漏れのおそれ";
  from: string;
  to: string;
}>;


export type HintExcerptsQuery = { hintExcerpts: Array<{ serviceDate: string, text: string }> };

export type TryHintSettingQueryVariables = Exact<{
  input: HintSettingInput;
}>;


export type TryHintSettingQuery = { tryHintSetting: { shownBefore: number, shownAfter: number } };

export type SaveHintSettingMutationVariables = Exact<{
  input: HintSettingInput;
}>;


export type SaveHintSettingMutation = { saveHintSetting: { id: number } };

export type HintSettingsQueryVariables = Exact<{ [key: string]: never; }>;


export type HintSettingsQuery = { hintSettings: Array<{ itemName: string, changedByName: string, isAbolished: boolean, setting: { id: number, procedureCode: string, kind: "記録の不足" | "請求できないおそれ" | "算定漏れのおそれ", isEnabled: boolean, extraKeywords: string | null, responsibleRole: "医師" | "看護師" | "療法士" | null, reason: string, validFrom: string } }> };

export type HintFieldsFragment = { itemName: string | null, answeredByName: string | null, canAnswer: boolean, patient: { id: number, patientNumber: string, name: string }, hint: { id: number, sessionId: number | null, hospitalizationId: number | null, serviceDate: string, lastServiceDate: string | null, hintKey: string, kind: "記録の不足" | "請求できないおそれ" | "算定漏れのおそれ", severity: "赤（確定できない）" | "黄（請求に問題のおそれ）" | "青（要確認）", message: string, source: string, responsibleRole: "医師" | "看護師" | "療法士", status: "表示中" | "解消" | "見送り", answer: "行っていない" | "当てはまらない" | "書いてある" | "このまま進める" | null, answeredAt: string | null } };

export type RefreshHintsMutationVariables = Exact<{
  sessionId: number;
}>;


export type RefreshHintsMutation = { refreshCalculationHints: { isEnabled: boolean, isAvailable: boolean, hints: Array<{ itemName: string | null, answeredByName: string | null, canAnswer: boolean, patient: { id: number, patientNumber: string, name: string }, hint: { id: number, sessionId: number | null, hospitalizationId: number | null, serviceDate: string, lastServiceDate: string | null, hintKey: string, kind: "記録の不足" | "請求できないおそれ" | "算定漏れのおそれ", severity: "赤（確定できない）" | "黄（請求に問題のおそれ）" | "青（要確認）", message: string, source: string, responsibleRole: "医師" | "看護師" | "療法士", status: "表示中" | "解消" | "見送り", answer: "行っていない" | "当てはまらない" | "書いてある" | "このまま進める" | null, answeredAt: string | null } }> } };

export type HintsQueryVariables = Exact<{
  sessionId?: number | null | undefined;
  hospitalizationId?: number | null | undefined;
}>;


export type HintsQuery = { calculationHints: Array<{ itemName: string | null, answeredByName: string | null, canAnswer: boolean, patient: { id: number, patientNumber: string, name: string }, hint: { id: number, sessionId: number | null, hospitalizationId: number | null, serviceDate: string, lastServiceDate: string | null, hintKey: string, kind: "記録の不足" | "請求できないおそれ" | "算定漏れのおそれ", severity: "赤（確定できない）" | "黄（請求に問題のおそれ）" | "青（要確認）", message: string, source: string, responsibleRole: "医師" | "看護師" | "療法士", status: "表示中" | "解消" | "見送り", answer: "行っていない" | "当てはまらない" | "書いてある" | "このまま進める" | null, answeredAt: string | null } }> };

export type OpenHintsQueryVariables = Exact<{ [key: string]: never; }>;


export type OpenHintsQuery = { openCalculationHints: Array<{ itemName: string | null, answeredByName: string | null, canAnswer: boolean, patient: { id: number, patientNumber: string, name: string }, hint: { id: number, sessionId: number | null, hospitalizationId: number | null, serviceDate: string, lastServiceDate: string | null, hintKey: string, kind: "記録の不足" | "請求できないおそれ" | "算定漏れのおそれ", severity: "赤（確定できない）" | "黄（請求に問題のおそれ）" | "青（要確認）", message: string, source: string, responsibleRole: "医師" | "看護師" | "療法士", status: "表示中" | "解消" | "見送り", answer: "行っていない" | "当てはまらない" | "書いてある" | "このまま進める" | null, answeredAt: string | null } }> };

export type AnswerHintMutationVariables = Exact<{
  id: number;
  answer: "行っていない" | "当てはまらない" | "書いてある" | "このまま進める";
}>;


export type AnswerHintMutation = { answerCalculationHint: { itemName: string | null, answeredByName: string | null, canAnswer: boolean, patient: { id: number, patientNumber: string, name: string }, hint: { id: number, sessionId: number | null, hospitalizationId: number | null, serviceDate: string, lastServiceDate: string | null, hintKey: string, kind: "記録の不足" | "請求できないおそれ" | "算定漏れのおそれ", severity: "赤（確定できない）" | "黄（請求に問題のおそれ）" | "青（要確認）", message: string, source: string, responsibleRole: "医師" | "看護師" | "療法士", status: "表示中" | "解消" | "見送り", answer: "行っていない" | "当てはまらない" | "書いてある" | "このまま進める" | null, answeredAt: string | null } } };

export type ReassignHintMutationVariables = Exact<{
  id: number;
  responsibleRole: "医師" | "看護師" | "療法士";
}>;


export type ReassignHintMutation = { reassignCalculationHint: { itemName: string | null, answeredByName: string | null, canAnswer: boolean, patient: { id: number, patientNumber: string, name: string }, hint: { id: number, sessionId: number | null, hospitalizationId: number | null, serviceDate: string, lastServiceDate: string | null, hintKey: string, kind: "記録の不足" | "請求できないおそれ" | "算定漏れのおそれ", severity: "赤（確定できない）" | "黄（請求に問題のおそれ）" | "青（要確認）", message: string, source: string, responsibleRole: "医師" | "看護師" | "療法士", status: "表示中" | "解消" | "見送り", answer: "行っていない" | "当てはまらない" | "書いてある" | "このまま進める" | null, answeredAt: string | null } } };

export type InquiryFieldsFragment = { doctorName: string, requestedByName: string, repliedByName: string | null, sessionId: number | null, hospitalizationId: number | null, source: string | null, overdueDays: number, patient: { id: number, patientNumber: string, name: string }, inquiry: { id: number, sessionAccountingId: number | null, costCalendarId: number | null, serviceDate: string, subject: string, questionType: "行ったかどうか" | "診断したものがあるか" | "記録のどこにあるか" | "その他", question: string | null, requestedAt: string, doctorId: number, dueOn: string, status: "返事待ち" | "返事あり" | "完了" | "取消", answer: "記録を直した" | "行っていない" | "当てはまらない" | "書いてある" | null, reply: string | null, repliedAt: string | null } };

export type InquiriesQueryVariables = Exact<{
  statuses?: Array<"返事待ち" | "返事あり" | "完了" | "取消"> | "返事待ち" | "返事あり" | "完了" | "取消" | null | undefined;
  doctorId?: number | null | undefined;
  sessionAccountingId?: number | null | undefined;
  costCalendarId?: number | null | undefined;
}>;


export type InquiriesQuery = { calculationInquiries: Array<{ doctorName: string, requestedByName: string, repliedByName: string | null, sessionId: number | null, hospitalizationId: number | null, source: string | null, overdueDays: number, patient: { id: number, patientNumber: string, name: string }, inquiry: { id: number, sessionAccountingId: number | null, costCalendarId: number | null, serviceDate: string, subject: string, questionType: "行ったかどうか" | "診断したものがあるか" | "記録のどこにあるか" | "その他", question: string | null, requestedAt: string, doctorId: number, dueOn: string, status: "返事待ち" | "返事あり" | "完了" | "取消", answer: "記録を直した" | "行っていない" | "当てはまらない" | "書いてある" | null, reply: string | null, repliedAt: string | null } }> };

export type InquiryDraftQueryVariables = Exact<{
  problemReportId: number;
}>;


export type InquiryDraftQuery = { calculationInquiryDraft: { serviceDate: string, subject: string, source: string | null, doctorId: number, dueOn: string, latestDueOn: string | null, sentCount: number, patient: { name: string, patientNumber: string } } };

export type SendInquiryMutationVariables = Exact<{
  input: CalculationInquiryInput;
}>;


export type SendInquiryMutation = { sendCalculationInquiry: { doctorName: string, requestedByName: string, repliedByName: string | null, sessionId: number | null, hospitalizationId: number | null, source: string | null, overdueDays: number, patient: { id: number, patientNumber: string, name: string }, inquiry: { id: number, sessionAccountingId: number | null, costCalendarId: number | null, serviceDate: string, subject: string, questionType: "行ったかどうか" | "診断したものがあるか" | "記録のどこにあるか" | "その他", question: string | null, requestedAt: string, doctorId: number, dueOn: string, status: "返事待ち" | "返事あり" | "完了" | "取消", answer: "記録を直した" | "行っていない" | "当てはまらない" | "書いてある" | null, reply: string | null, repliedAt: string | null } } };

export type ReplyInquiryMutationVariables = Exact<{
  id: number;
  answer: "記録を直した" | "行っていない" | "当てはまらない" | "書いてある";
  reply?: string | null | undefined;
}>;


export type ReplyInquiryMutation = { replyCalculationInquiry: { doctorName: string, requestedByName: string, repliedByName: string | null, sessionId: number | null, hospitalizationId: number | null, source: string | null, overdueDays: number, patient: { id: number, patientNumber: string, name: string }, inquiry: { id: number, sessionAccountingId: number | null, costCalendarId: number | null, serviceDate: string, subject: string, questionType: "行ったかどうか" | "診断したものがあるか" | "記録のどこにあるか" | "その他", question: string | null, requestedAt: string, doctorId: number, dueOn: string, status: "返事待ち" | "返事あり" | "完了" | "取消", answer: "記録を直した" | "行っていない" | "当てはまらない" | "書いてある" | null, reply: string | null, repliedAt: string | null } } };

export type FinishInquiryMutationVariables = Exact<{
  id: number;
}>;


export type FinishInquiryMutation = { finishCalculationInquiry: { doctorName: string, requestedByName: string, repliedByName: string | null, sessionId: number | null, hospitalizationId: number | null, source: string | null, overdueDays: number, patient: { id: number, patientNumber: string, name: string }, inquiry: { id: number, sessionAccountingId: number | null, costCalendarId: number | null, serviceDate: string, subject: string, questionType: "行ったかどうか" | "診断したものがあるか" | "記録のどこにあるか" | "その他", question: string | null, requestedAt: string, doctorId: number, dueOn: string, status: "返事待ち" | "返事あり" | "完了" | "取消", answer: "記録を直した" | "行っていない" | "当てはまらない" | "書いてある" | null, reply: string | null, repliedAt: string | null } } };

export type CancelInquiryMutationVariables = Exact<{
  id: number;
}>;


export type CancelInquiryMutation = { cancelCalculationInquiry: { doctorName: string, requestedByName: string, repliedByName: string | null, sessionId: number | null, hospitalizationId: number | null, source: string | null, overdueDays: number, patient: { id: number, patientNumber: string, name: string }, inquiry: { id: number, sessionAccountingId: number | null, costCalendarId: number | null, serviceDate: string, subject: string, questionType: "行ったかどうか" | "診断したものがあるか" | "記録のどこにあるか" | "その他", question: string | null, requestedAt: string, doctorId: number, dueOn: string, status: "返事待ち" | "返事あり" | "完了" | "取消", answer: "記録を直した" | "行っていない" | "当てはまらない" | "書いてある" | null, reply: string | null, repliedAt: string | null } } };

export type RecordRequirementsQueryVariables = Exact<{
  revisionId: number;
}>;


export type RecordRequirementsQuery = { recordRequirements: Array<{ id: number, calculationRuleId: number, role: "必要な記載" | "行ったことを示す語句", name: string, keywords: string, recordKind: "診療録" | "看護記録" | "リハビリ記録" | "手術記録" | "すべて", responsibleRole: "医師" | "看護師" | "療法士", source: string }> };

export type RulesForRequirementsQueryVariables = Exact<{
  revisionId: number;
}>;


export type RulesForRequirementsQuery = { calculationRules: Array<{ id: number, ruleType: "加算" | "包括" | "背反" | "算定回数" | "施設基準" | "病名" | "年齢" | "読み替え" | "準用" | "割合" | "時間帯" | "主たるもの" | "建物の人数" | "範囲の包括" | "条件" | "時間の加算", medicalProcedureMasterId: number, needsRecord: boolean, needsDocument: boolean, source: string | null }> };

export type SaveRecordRequirementMutationVariables = Exact<{
  id?: number | null | undefined;
  input: RecordRequirementInput;
}>;


export type SaveRecordRequirementMutation = { saveRecordRequirement: { id: number } };

export type RemoveRecordRequirementMutationVariables = Exact<{
  id: number;
}>;


export type RemoveRecordRequirementMutation = { removeRecordRequirement: boolean };

export type TryRecordKeywordsQueryVariables = Exact<{
  keywords: string;
  text: string;
}>;


export type TryRecordKeywordsQuery = { tryRecordKeywords: { missing: Array<string>, warnings: Array<string>, found: Array<{ keyword: string, start: number, end: number }> } };

export type ImportInpatientCostsMutationVariables = Exact<{
  hospitalizationId: number;
  from?: string | null | undefined;
  to?: string | null | undefined;
}>;


export type ImportInpatientCostsMutation = { importInpatientCosts: Array<{ id: number }> };

export type ChangeCalendarCountsMutationVariables = Exact<{
  unitId: number;
  counts: Array<DailyCountInput> | DailyCountInput;
}>;


export type ChangeCalendarCountsMutation = { changeCalendarCounts: { totalPoints: number } };

export type ChangeCalendarRowMutationVariables = Exact<{
  change: CalendarUnitChangeInput;
}>;


export type ChangeCalendarRowMutation = { changeCalendarRow: { totalPoints: number } };

export type LockCostCalendarMutationVariables = Exact<{
  id: number;
}>;


export type LockCostCalendarMutation = { lockCostCalendar: { isLocked: boolean } };

export type UnlockCostCalendarMutationVariables = Exact<{
  id: number;
}>;


export type UnlockCostCalendarMutation = { unlockCostCalendar: { isLocked: boolean } };

export type ResolveInpatientCostConflictMutationVariables = Exact<{
  id: number;
  resolution: "会計に取り込む" | "初期化して取り込み直す" | "取り込まない" | "変更を確認済み";
}>;


export type ResolveInpatientCostConflictMutation = { resolveInpatientCostConflict: { totalPoints: number } };

export type SetHospitalizationInsuranceMutationVariables = Exact<{
  id: number;
  combinationId: number;
  startDate: string;
}>;


export type SetHospitalizationInsuranceMutation = { setHospitalizationInsurance: { insuranceName: string } };

export type DeleteCostCalendarMutationVariables = Exact<{
  id: number;
}>;


export type DeleteCostCalendarMutation = { deleteCostCalendar: boolean };

export type CostCalendarRevisionsQueryVariables = Exact<{
  calendarId: number;
}>;


export type CostCalendarRevisionsQuery = { costCalendarRevisions: Array<{ staffName: string | null, revision: { id: number, editedAt: string, trigger: "確定して請求" | "自動取り込み" | "編集" | "自動算定" | "手動取り込み" | "初期化して取り込み直し", pointDifference: number } }> };

export type CalendarInvoiceQueryVariables = Exact<{
  yearMonth: string;
}>;


export type CalendarInvoiceQuery = { inpatientBillings: Array<{ state: "未作成" | "退院請求の対象" | "定期請求の対象" | "作成済み" | "作成後に変更あり", calendar: { id: number }, invoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } | null }> };

export type CostCalendarsQueryVariables = Exact<{
  hospitalizationId: number;
}>;


export type CostCalendarsQuery = { costCalendars: Array<{ id: number, yearMonth: string }>, hospitalization: { insuranceName: string, hospitalization: { id: number, status: "入院予定" | "入院中" | "退院予定" | "退院済", admittedOn: string | null, dischargedOn: string | null }, patient: { id: number, patientNumber: string, name: string }, alerts: { allergyNames: Array<string>, hasInfection: boolean }, ward: { name: string } | null, room: { name: string, bedCount: number } | null, location: { bedPosition: number | null } | null }, movementHistory: { locations: Array<{ isCompleted: boolean, movedAt: string | null, wardId: number }>, departments: Array<{ isCompleted: boolean, startDate: string | null, departmentId: number }> } };

export type CostCalendarQueryVariables = Exact<{
  id: number;
}>;


export type CostCalendarQuery = { costCalendar: { totalPoints: number, dpcPoints: number, patientAmount: string, privateAmount: string, burdenProblems: Array<string>, missingDates: Array<string>, calendar: { id: number, yearMonth: string, isLocked: boolean, hospitalizationId: number }, patient: { id: number, name: string }, charges: Array<{ insuranceCombinationId: number, insuranceName: string, insuranceAmount: string, mealAmount: string, isLimited: boolean, yenPerPoint: string, accident: { method: "確認中" | "一括対応" | "窓口で全額" | "健康保険" | "労災" | null, payer: string | null, copayment: string | null, amounts: { technical: string, medicine: string, examination: string, other: string, total: string } | null } | null }>, rows: Array<{ departmentName: string | null, insuranceName: string, totalPoints: number, unit: { id: number, categoryCode: string, claimType: "自動" | "常に出来高" | "入院料に包括" | "算定しない", insuranceCombinationId: number, departmentId: number | null, isAutoCalculated: boolean, accidentSite: "四肢" | "手" | null, points: number, feeAmount: string, times: number }, items: Array<{ code: string | null, name: string, feeAmount: string | null, isExcluded: boolean, item: { id: number, quantity: string, commentMasterId: number | null, commentValue: string | null, medicalProcedureMasterId: number | null, bundledBy: "入院料" | "DPC" | "管理料" | "手術" | "なし" | "まとめ" | "回数の上限" | null, ratePercent: number | null, specialCharge: "一部保険外療養" | "長期収載品" | null, origin: "取り込み" | "自動" | "手動", mealFeeId: number | null, accidentFeeItemId: number | null, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事" | null, isColumnManual: boolean | null } }>, days: Array<{ date: string, count: number }> }>, conflicts: Array<{ serviceDate: string, orderKind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血" | null, conflict: { id: number, reason: "入院の重複" | "手動入力との重複" | "取り込み後のオーダー変更" } }>, problems: Array<{ id: number, severity: "赤（確定できない）" | "黄（請求に問題のおそれ）" | "青（要確認）", message: string, isDismissed: boolean, serviceDate: string | null, hintKey: string | null }> } };

export type CopyFromPreviousMonthMutationVariables = Exact<{
  calendarId: number;
  unitIds: Array<number> | number;
}>;


export type CopyFromPreviousMonthMutation = { copyFromPreviousMonth: { totalPoints: number } };

export type CostCalendarDayQueryVariables = Exact<{
  calendarId: number;
  date: string;
}>;


export type CostCalendarDayQuery = { costCalendarDay: { totalPoints: number, units: Array<{ insuranceName: string, isCommentOnly: boolean, orderId: number | null, totalPoints: number, unit: { id: number, categoryCode: string, claimType: "自動" | "常に出来高" | "入院料に包括" | "算定しない", insuranceCombinationId: number, departmentId: number | null, isAutoCalculated: boolean, accidentSite: "四肢" | "手" | null, points: number, feeAmount: string, times: number }, items: Array<{ code: string | null, name: string, feeAmount: string | null, isExcluded: boolean, item: { id: number, quantity: string, commentMasterId: number | null, commentValue: string | null, medicalProcedureMasterId: number | null, bundledBy: "入院料" | "DPC" | "管理料" | "手術" | "なし" | "まとめ" | "回数の上限" | null, ratePercent: number | null, specialCharge: "一部保険外療養" | "長期収載品" | null, origin: "取り込み" | "自動" | "手動", mealFeeId: number | null, accidentFeeItemId: number | null, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事" | null, isColumnManual: boolean | null } }> }>, bundledItems: Array<{ calculationItemId: number, name: string, bundledBy: "入院料" | "DPC" | "管理料" | "手術" | "なし" | "まとめ" | "回数の上限" | null, containers: Array<string> }>, problems: Array<{ id: number, severity: "赤（確定できない）" | "黄（請求に問題のおそれ）" | "青（要確認）", message: string, isDismissed: boolean, serviceDate: string | null, hintKey: string | null }> } };

export type EditCalendarDayMutationVariables = Exact<{
  calendarId: number;
  date: string;
  changes?: Array<CalendarUnitChangeInput> | CalendarUnitChangeInput | null | undefined;
  additions?: Array<CalculationUnitInput> | CalculationUnitInput | null | undefined;
}>;


export type EditCalendarDayMutation = { editCalendarDay: { totalPoints: number } };

export type DpcClassFragment = { code: string, diseaseName: string, day1: number, day2: number, day3: number, points1: number, points2: number, points3: number, isFeeForService: boolean };

export type DpcCodingQueryVariables = Exact<{
  hospitalizationId: number;
}>;


export type DpcCodingQuery = { dpcCoding: { periodStart: string, isSameSeries: boolean, obstacles: Array<string>, doubts: Array<string>, feeForServiceReason: string | null, feeForServiceTreatments: Array<string>, bundledTreatments: Array<string>, coding: { status: "暫定" | "確定", decidedAt: string } | null, classification: { code: string, diseaseName: string, day1: number, day2: number, day3: number, points1: number, points2: number, points3: number, isFeeForService: boolean } | null, candidates: Array<{ judgements: Array<string>, classification: { code: string, diseaseName: string, day1: number, day2: number, day3: number, points1: number, points2: number, points3: number, isFeeForService: boolean } }>, stage: { period: string, dayNumber: number, points: number } | null, diseases: Array<{ disease: { id: number, displayName: string, dpcRole: "主傷病" | "入院の契機" | "医療資源を最も投入" | "医療資源を２番目に投入" | "入院時併存症" | "入院後発症疾患" | null }, master: { icd10Code: string | null } }>, monthlyAmounts: Array<{ id: number, yearMonth: string, days1: number, days2: number, days3: number, points: number, adjustmentPoints: number | null }> } };

export type DecideDpcCodingMutationVariables = Exact<{
  hospitalizationId: number;
  code?: string | null | undefined;
}>;


export type DecideDpcCodingMutation = { decideDpcCoding: { periodStart: string } };

export type ConfirmDpcCodingMutationVariables = Exact<{
  hospitalizationId: number;
  code?: string | null | undefined;
}>;


export type ConfirmDpcCodingMutation = { confirmDpcCoding: { periodStart: string } };

export type SwitchDpcToFeeForServiceMutationVariables = Exact<{
  hospitalizationId: number;
  reason: string;
}>;


export type SwitchDpcToFeeForServiceMutation = { switchDpcToFeeForService: { periodStart: string } };

export type EstimateInpatientChargesQueryVariables = Exact<{
  hospitalizationId: number;
  through: string;
}>;


export type EstimateInpatientChargesQuery = { estimateInpatientCharges: { totalAmount: string, months: Array<{ yearMonth: string, points: number, amount: string, problems: Array<string> }> } };

export type InpatientBillingsQueryVariables = Exact<{
  yearMonth: string;
}>;


export type InpatientBillingsQuery = { inpatientBillings: Array<{ state: "未作成" | "退院請求の対象" | "定期請求の対象" | "作成済み" | "作成後に変更あり", redProblems: number, calendar: { id: number, isLocked: boolean }, hospitalization: { id: number, admittedOn: string | null, dischargedOn: string | null, status: "入院予定" | "入院中" | "退院予定" | "退院済" }, patient: { id: number, patientNumber: string, name: string, kana: string }, invoice: { amount: string, paidAmount: string, insurerPaidAmount: string, balance: string, balanceKind: "なし" | "未収" | "過入", invoice: { id: number, patientId: number, status: "作成済（未確定）" | "確定済" | "請求後変更" | "取消済", issuedOn: string, excludedFromCollection: boolean, sessionAccountingId: number | null, costCalendarId: number | null, accidentStatementId: number | null, overriddenAmount: string | null, overriddenMealAmount: string | null, discountAmount: string } } | null }> };

export type FailedCostSyncsQueryVariables = Exact<{
  date: string;
}>;


export type FailedCostSyncsQuery = { inpatientCostSyncs: Array<{ patient: { id: number, name: string } }> };

export type StartInvoiceBatchMutationVariables = Exact<{
  calendarIds: Array<number> | number;
}>;


export type StartInvoiceBatchMutation = { startInpatientInvoiceBatch: { batch: { id: number } } };

export type CreateInpatientInvoiceMutationVariables = Exact<{
  calendarId: number;
  overriddenAmount?: string | null | undefined;
  overriddenMealAmount?: string | null | undefined;
}>;


export type CreateInpatientInvoiceMutation = { createInpatientInvoice: { calendar: { id: number } } };

export type ConfirmInpatientInvoicesMutationVariables = Exact<{
  ids: Array<number> | number;
}>;


export type ConfirmInpatientInvoicesMutation = { confirmInpatientInvoices: Array<{ calendar: { id: number } }> };

export type CancelInpatientInvoiceMutationVariables = Exact<{
  id: number;
}>;


export type CancelInpatientInvoiceMutation = { cancelInpatientInvoice: { calendar: { id: number } } };

export type PrintInpatientInvoicesMutationVariables = Exact<{
  ids: Array<number> | number;
}>;


export type PrintInpatientInvoicesMutation = { printInpatientInvoices: { skippedInvoiceIds: Array<number>, documents: Array<{ invoiceId: number, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientNumber: string, patientName: string, departmentName: string | null, yearMonth: string, from: string, to: string, issuedOn: string, totalPoints: number, insuranceAmount: string, mealAmount: string, discountAmount: string, totalAmount: string, charges: Array<{ insuranceName: string, points: number, burdenRate: number, insuranceAmount: string, yenPerPoint: string, accident: { __typename: 'AccidentCharge' } | null }>, sections: Array<{ section: string, points: number }>, privateLines: Array<{ name: string, amount: string, taxAmount: string | null }> }> } };

export type ImportLabResultsMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportLabResultsMutation = { importLabTestResults: { accepted: Array<{ line: number, orderId: number, labTestName: string, value: string, abnormalFlag: "H" | "L" | null }>, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type LabResultsQueryVariables = Exact<{
  patientId: number;
  from: string;
  to: string;
}>;


export type LabResultsQuery = { labTestResults: Array<{ name: string, rows: Array<{ labTest: { id: number, name: string, unit: string | null }, range: { lowerLimit: string | null, upperLimit: string | null } | null, cells: Array<{ orderId: number, testedOn: string, isWaiting: boolean, result: { value: string, abnormalFlag: "H" | "L" | null, comment: string | null } | null }> }> }> };

export type LabResultSheetQueryVariables = Exact<{
  orderId: number;
  patientId: number;
  from: string;
  to: string;
}>;


export type LabResultSheetQuery = { labTestResultSheet: { entries: Array<{ category: string, enteredByName: string | null, labTest: { id: number, name: string, unit: string | null }, range: { lowerLimit: string | null, upperLimit: string | null } | null, result: { value: string, abnormalFlag: "H" | "L" | null, comment: string | null, source: "入力" | "取り込み", enteredAt: string } | null }> }, labTestResults: Array<{ rows: Array<{ labTest: { id: number }, cells: Array<{ testedOn: string, result: { value: string } | null }> }> }> };

export type EnterLabResultsMutationVariables = Exact<{
  orderId: number;
  results: Array<LabTestResultInput> | LabTestResultInput;
}>;


export type EnterLabResultsMutation = { enterLabTestResults: { order: { id: number } } };

export type LabResultHistoryQueryVariables = Exact<{
  orderId: number;
  labTestId: number;
}>;


export type LabResultHistoryQuery = { labTestResultHistory: Array<{ enteredByName: string, result: { id: number, value: string, enteredAt: string } }> };

export type SavePatientLanguageMutationVariables = Exact<{
  patientId: number;
  input: PatientLanguageInput;
}>;


export type SavePatientLanguageMutation = { savePatientLanguage: { patientId: number, spokenLanguage: string | null, needsInterpreter: boolean, careRequest: string | null, suggestedName: string | null, unagreedExplanations: Array<string>, names: Array<{ id: number, kind: "ローマ字" | "漢字" | "読み" | "通称" | "以前の氏名", name: string, source: "在留カード" | "旅券" | "保険の資格確認" | "ほかの身分証" | "本人の申し出", confirmedBy: number, confirmedAt: string }> } };

export type PatientLanguageFieldsFragment = { patientId: number, spokenLanguage: string | null, needsInterpreter: boolean, careRequest: string | null, suggestedName: string | null, unagreedExplanations: Array<string>, names: Array<{ id: number, kind: "ローマ字" | "漢字" | "読み" | "通称" | "以前の氏名", name: string, source: "在留カード" | "旅券" | "保険の資格確認" | "ほかの身分証" | "本人の申し出", confirmedBy: number, confirmedAt: string }> };

export type PatientLanguageQueryVariables = Exact<{
  patientId: number;
}>;


export type PatientLanguageQuery = { patientLanguage: { patientId: number, spokenLanguage: string | null, needsInterpreter: boolean, careRequest: string | null, suggestedName: string | null, unagreedExplanations: Array<string>, names: Array<{ id: number, kind: "ローマ字" | "漢字" | "読み" | "通称" | "以前の氏名", name: string, source: "在留カード" | "旅券" | "保険の資格確認" | "ほかの身分証" | "本人の申し出", confirmedBy: number, confirmedAt: string }> } };

export type PatientLanguagesQueryVariables = Exact<{
  patientIds: Array<number> | number;
}>;


export type PatientLanguagesQuery = { patientLanguages: Array<{ patientId: number, spokenLanguage: string | null, needsInterpreter: boolean, careRequest: string | null, suggestedName: string | null, unagreedExplanations: Array<string>, names: Array<{ id: number, kind: "ローマ字" | "漢字" | "読み" | "通称" | "以前の氏名", name: string, source: "在留カード" | "旅券" | "保険の資格確認" | "ほかの身分証" | "本人の申し出", confirmedBy: number, confirmedAt: string }> }> };

export type SavePatientNameMutationVariables = Exact<{
  id?: number | null | undefined;
  patientId: number;
  input: PatientNameInput;
}>;


export type SavePatientNameMutation = { savePatientName: { patientId: number, spokenLanguage: string | null, needsInterpreter: boolean, careRequest: string | null, suggestedName: string | null, unagreedExplanations: Array<string>, names: Array<{ id: number, kind: "ローマ字" | "漢字" | "読み" | "通称" | "以前の氏名", name: string, source: "在留カード" | "旅券" | "保険の資格確認" | "ほかの身分証" | "本人の申し出", confirmedBy: number, confirmedAt: string }> } };

export type DeletePatientNameMutationVariables = Exact<{
  id: number;
}>;


export type DeletePatientNameMutation = { deletePatientName: { patientId: number, spokenLanguage: string | null, needsInterpreter: boolean, careRequest: string | null, suggestedName: string | null, unagreedExplanations: Array<string>, names: Array<{ id: number, kind: "ローマ字" | "漢字" | "読み" | "通称" | "以前の氏名", name: string, source: "在留カード" | "旅券" | "保険の資格確認" | "ほかの身分証" | "本人の申し出", confirmedBy: number, confirmedAt: string }> } };

export type SimilarPatientsQueryVariables = Exact<{
  name: string;
  birthDate?: string | null | undefined;
}>;


export type SimilarPatientsQuery = { similarPatients: Array<{ matchedKind: "ローマ字" | "漢字" | "読み" | "通称" | "以前の氏名" | null, matchedName: string, isSameBirthDate: boolean, patient: { patient: { id: number, patientNumber: string, name: string, birthDate: string | null, address: string | null } } }> };

export type AcceptInvitationMutationVariables = Exact<{
  email: string;
  invitationCode: string;
  password: string;
}>;


export type AcceptInvitationMutation = { acceptInvitation: string };

export type ActivateAccountMutationVariables = Exact<{
  email: string;
  otp: string;
}>;


export type ActivateAccountMutation = { activateAccount: boolean };

export type RequestPasswordResetMutationVariables = Exact<{
  email: string;
}>;


export type RequestPasswordResetMutation = { requestPasswordReset: boolean };

export type ResetPasswordMutationVariables = Exact<{
  email: string;
  code: string;
  password: string;
}>;


export type ResetPasswordMutation = { resetPassword: boolean };

export type MeasurementCategoriesQueryVariables = Exact<{ [key: string]: never; }>;


export type MeasurementCategoriesQuery = { measurementCategories: Array<{ category: { id: number, name: string } }> };

export type SaveMeasurementMutationVariables = Exact<{
  patientId: number;
  input: MeasurementInput;
}>;


export type SaveMeasurementMutation = { saveMeasurement: { recordedBy: string } };

export type UpdateMeasurementMutationVariables = Exact<{
  id: number;
  values: Array<MeasurementValueInput> | MeasurementValueInput;
  recordedAt?: string | null | undefined;
}>;


export type UpdateMeasurementMutation = { updateMeasurement: { recordedBy: string } };

export type DeleteMeasurementMutationVariables = Exact<{
  id: number;
}>;


export type DeleteMeasurementMutation = { deleteMeasurement: { recordedBy: string } };

export type MeasurementRevisionsQueryVariables = Exact<{
  id: number;
}>;


export type MeasurementRevisionsQuery = { measurementRevisions: Array<{ editedBy: string, revision: { id: number, editedAt: string, content: string } }> };

export type MeasurementSheetQueryVariables = Exact<{
  patientId: number;
  categoryId: number;
}>;


export type MeasurementSheetQuery = { measurementSheet: { items: Array<{ isVisible: boolean, item: { id: number, name: string, section: string | null, unit: string | null, description: string | null, inputType: "文字" | "数字" | "日付" | "日時" | "時刻" | "単一選択" | "複数選択" | "ファイル" | "合計", decimalPlaces: number | null, isRequired: boolean, acceptsOutOfRange: boolean, aggregateMethod: "合計" | "平均" | "最大" | "最小" | null }, normalRange: { lowerLimit: string | null, upperLimit: string | null } | null, options: Array<{ label: string, score: number | null }> }> } };

export type MeasurementsQueryVariables = Exact<{
  patientId: number;
  categoryId: number;
  from: string;
  to: string;
}>;


export type MeasurementsQuery = { measurements: Array<{ recordedBy: string, updatedBy: string | null, record: { id: number, recordedAt: string, updatedAt: string | null }, values: Array<{ measurementItemId: number, value: string, memo: string | null, abnormalFlag: "H" | "L" | null }> }> };

export type StayForMedicalCategoryQueryVariables = Exact<{
  patientId: number;
}>;


export type StayForMedicalCategoryQuery = { hospitalizations: Array<{ hospitalization: { id: number, status: "入院予定" | "入院中" | "退院予定" | "退院済" }, ward: { wardType: "一般" | "療養" | "地域包括ケア" | "回復期リハ" | "障害者施設等" | "緩和ケア" | "精神" | "その他" } | null }> };

export type MedicalCategoriesQueryVariables = Exact<{
  hospitalizationId: number;
}>;


export type MedicalCategoriesQuery = { medicalCategories: Array<{ id: number, medicalCategory: number, targetCategory: string, startDate: string, endDate: string | null }> };

export type RegisterMedicalCategoryMutationVariables = Exact<{
  hospitalizationId: number;
  input: MedicalCategoryInput;
}>;


export type RegisterMedicalCategoryMutation = { registerMedicalCategory: { id: number } };

export type UpdateMedicalCategoryMutationVariables = Exact<{
  id: number;
  input: MedicalCategoryInput;
}>;


export type UpdateMedicalCategoryMutation = { updateMedicalCategory: { id: number } };

export type SetItemVisibilityMutationVariables = Exact<{
  patientId: number;
  itemId: number;
  isVisible: boolean;
}>;


export type SetItemVisibilityMutation = { setMeasurementItemVisibility: { isVisible: boolean } };

export type AllergiesForOrderQueryVariables = Exact<{
  patientId: number;
  kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血";
}>;


export type AllergiesForOrderQuery = { allergiesForOrder: { category: "薬剤" | "食品" | "その他", isNone: boolean, isUnconfirmed: boolean, active: Array<{ name: string }> } };

export type PrescriptionSheetFragment = { title: string, exchangeNumber: string | null, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientName: string, patientBirthDate: string | null, patientAddress: string | null, doctorName: string, narcoticLicenseNumber: string | null, issuedOn: string, validUntil: string, refillCount: number | null, insurerNumber: string | null, insuranceSymbol: string | null, insuranceNumber: string | null, relationship: "本人" | "家族" | null, lines: Array<string>, remarks: Array<string>, subsidies: Array<{ payerNumber: string, recipientNumber: string | null }> };

export type PrescriptionIssuesQueryVariables = Exact<{
  orderId: number;
}>;


export type PrescriptionIssuesQuery = { prescriptionIssues: Array<{ id: number, issueType: "電子" | "紙（引換番号あり）" | "紙（引換番号なし）", registeredAt: string | null, status: "登録済" | "失敗" | "取消済" | "再登録により無効", exchangeNumber: string | null }> };

export type PrescriptionSheetQueryVariables = Exact<{
  orderId: number;
}>;


export type PrescriptionSheetQuery = { prescriptionSheet: { title: string, exchangeNumber: string | null, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientName: string, patientBirthDate: string | null, patientAddress: string | null, doctorName: string, narcoticLicenseNumber: string | null, issuedOn: string, validUntil: string, refillCount: number | null, insurerNumber: string | null, insuranceSymbol: string | null, insuranceNumber: string | null, relationship: "本人" | "家族" | null, lines: Array<string>, remarks: Array<string>, subsidies: Array<{ payerNumber: string, recipientNumber: string | null }> } };

export type IssuePrescriptionMutationVariables = Exact<{
  orderId: number;
  issueType: "電子" | "紙（引換番号あり）" | "紙（引換番号なし）";
}>;


export type IssuePrescriptionMutation = { issuePrescription: { notice: string | null, sheet: { title: string, exchangeNumber: string | null, institutionName: string, institutionAddress: string, institutionPhoneNumber: string, patientName: string, patientBirthDate: string | null, patientAddress: string | null, doctorName: string, narcoticLicenseNumber: string | null, issuedOn: string, validUntil: string, refillCount: number | null, insurerNumber: string | null, insuranceSymbol: string | null, insuranceNumber: string | null, relationship: "本人" | "家族" | null, lines: Array<string>, remarks: Array<string>, subsidies: Array<{ payerNumber: string, recipientNumber: string | null }> } | null } };

export type AuthenticateWithHpkiMutationVariables = Exact<{
  pin: string;
}>;


export type AuthenticateWithHpkiMutation = { authenticateWithHpki: string };

export type CancelPrescriptionIssueMutationVariables = Exact<{
  id: number;
}>;


export type CancelPrescriptionIssueMutation = { cancelPrescriptionIssue: { id: number } };

export type SearchMedicinesQueryVariables = Exact<{
  keyword: string;
  on?: string | null | undefined;
}>;


export type SearchMedicinesQuery = { searchMedicines: Array<{ facilityMedicine: { id: number, name: string, unit: string, dosageForms: string, bloodKind: "赤血球・全血" | "血小板" | "血漿" | null }, medicine: { isNarcotic: boolean, isSelfInjectable: boolean, maxDays: number | null } }> };

export type SearchPhysiologicalTestsQueryVariables = Exact<{
  keyword: string;
  on?: string | null | undefined;
  setting?: "入院" | "外来" | null | undefined;
}>;


export type SearchPhysiologicalTestsQuery = { searchPhysiologicalTests: Array<{ code: string, name: string, sectionCode: string | null, points: string, pointType: "点数" | "金額" | "割合加算" | "割合減算" | "減点" | "手入力", itemKind: "基本" | "加算" | "通則加算" | "まとめ" | null }> };

export type SearchAccountingItemsQueryVariables = Exact<{
  keyword: string;
  on?: string | null | undefined;
  setting?: "入院" | "外来" | null | undefined;
}>;


export type SearchAccountingItemsQuery = { searchAccountingItems: { totalProcedures: number, procedures: Array<{ code: string, name: string, sectionCode: string | null, points: string, pointType: "点数" | "金額" | "割合加算" | "割合減算" | "減点" | "手入力", itemKind: "基本" | "加算" | "通則加算" | "まとめ" | null }>, medicines: Array<{ facilityMedicine: { id: number, name: string, unit: string }, medicine: { code: string } }>, equipment: Array<{ code: string, name: string, unit: string | null }>, nonInsuredServices: Array<{ id: number, name: string }> } };

export type SearchNationalMedicinesQueryVariables = Exact<{
  keyword: string;
  on?: string | null | undefined;
}>;


export type SearchNationalMedicinesQuery = { searchNationalMedicines: Array<{ code: string, name: string, unit: string, price: string, dosageForm: "内用" | "外用" | "注射" | "歯科" }> };

export type SearchCommentsQueryVariables = Exact<{
  keyword: string;
}>;


export type SearchCommentsQuery = { searchComments: Array<{ code: string, text: string, needsValue: boolean }> };

export type OrderPrescriptionMutationVariables = Exact<{
  header: OrderHeaderInput;
  input: PrescriptionInput;
}>;


export type OrderPrescriptionMutation = { orderPrescription: { doctorName: string } };

export type OrderInjectionMutationVariables = Exact<{
  header: OrderHeaderInput;
  input: InjectionInput;
}>;


export type OrderInjectionMutation = { orderInjection: { doctorName: string } };

export type OrderLabTestsMutationVariables = Exact<{
  header: OrderHeaderInput;
  input: LabTestOrderInput;
}>;


export type OrderLabTestsMutation = { orderLabTests: { doctorName: string } };

export type OrderPhysiologicalTestsMutationVariables = Exact<{
  header: OrderHeaderInput;
  input: PhysiologicalOrderInput;
}>;


export type OrderPhysiologicalTestsMutation = { orderPhysiologicalTests: { doctorName: string } };

export type OrderImagingMutationVariables = Exact<{
  header: OrderHeaderInput;
  input: ImagingOrderInput;
}>;


export type OrderImagingMutation = { orderImaging: { doctorName: string } };

export type OrderRehabilitationMutationVariables = Exact<{
  header: OrderHeaderInput;
  input: RehabilitationInput;
}>;


export type OrderRehabilitationMutation = { orderRehabilitation: { doctorName: string } };

export type OrderMealMutationVariables = Exact<{
  header: OrderHeaderInput;
  input: MealOrderInput;
}>;


export type OrderMealMutation = { orderMeal: { doctorName: string } };

export type RequestAccountingMutationVariables = Exact<{
  header: OrderHeaderInput;
  input: AccountingRequestInput;
}>;


export type RequestAccountingMutation = { requestAccounting: { doctorName: string } };

export type OrderTransfusionMutationVariables = Exact<{
  header: OrderHeaderInput;
  input: TransfusionInput;
}>;


export type OrderTransfusionMutation = { orderTransfusion: { doctorName: string } };

export type ChangePrescriptionMutationVariables = Exact<{
  id: number;
  change: OrderChangeInput;
  input: PrescriptionInput;
}>;


export type ChangePrescriptionMutation = { changePrescription: { doctorName: string } };

export type ChangeInjectionMutationVariables = Exact<{
  id: number;
  change: OrderChangeInput;
  input: InjectionInput;
}>;


export type ChangeInjectionMutation = { changeInjection: { doctorName: string } };

export type ChangeLabTestsMutationVariables = Exact<{
  id: number;
  change: OrderChangeInput;
  input: LabTestOrderInput;
}>;


export type ChangeLabTestsMutation = { changeLabTests: { doctorName: string } };

export type ChangePhysiologicalTestsMutationVariables = Exact<{
  id: number;
  change: OrderChangeInput;
  input: PhysiologicalOrderInput;
}>;


export type ChangePhysiologicalTestsMutation = { changePhysiologicalTests: { doctorName: string } };

export type ChangeImagingMutationVariables = Exact<{
  id: number;
  change: OrderChangeInput;
  input: ImagingOrderInput;
}>;


export type ChangeImagingMutation = { changeImaging: { doctorName: string } };

export type ChangeMealMutationVariables = Exact<{
  id: number;
  change: OrderChangeInput;
  input: MealOrderInput;
}>;


export type ChangeMealMutation = { changeMeal: { doctorName: string } };

export type ChangeAccountingRequestMutationVariables = Exact<{
  id: number;
  change: OrderChangeInput;
  input: AccountingRequestInput;
}>;


export type ChangeAccountingRequestMutation = { changeAccountingRequest: { doctorName: string } };

export type ChangeTransfusionMutationVariables = Exact<{
  id: number;
  change: OrderChangeInput;
  input: TransfusionInput;
}>;


export type ChangeTransfusionMutation = { changeTransfusion: { doctorName: string } };

export type UpdateRehabilitationMutationVariables = Exact<{
  orderId: number;
  startDate: string;
  note?: string | null | undefined;
  input: RehabilitationInput;
}>;


export type UpdateRehabilitationMutation = { updateRehabilitation: { doctorName: string } };

export type ConfirmOrderCancellationMutationVariables = Exact<{
  id: number;
}>;


export type ConfirmOrderCancellationMutation = { confirmOrderCancellation: { doctorName: string } };

export type JudgeOtcSimilarMutationVariables = Exact<{
  orderRpItemId: number;
  input: OtcJudgementInput;
}>;


export type JudgeOtcSimilarMutation = { judgeOtcSimilar: { doctorName: string } };

export type StandardRehabilitationLimitQueryVariables = Exact<{
  diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器";
  startDateForLimit: string;
}>;


export type StandardRehabilitationLimitQuery = { standardRehabilitationLimit: string };

export type OrderMastersQueryVariables = Exact<{
  on: string;
  patientId: number;
  hasPatient: boolean;
  needsBlood: boolean;
}>;


export type OrderMastersQuery = { labTests: Array<{ id: number, name: string, resultCategory: string | null }>, imagingDevices: Array<{ id: number, name: string, method: "単純撮影" | "特殊撮影" | "造影剤使用撮影" | "乳房撮影" | "透視" | "CT" | "MRI" }>, imagingOptions: Array<{ id: number, kind: "部位" | "方向" | "条件", name: string, method: "単純撮影" | "特殊撮影" | "造影剤使用撮影" | "乳房撮影" | "透視" | "CT" | "MRI" | null, hasLaterality: boolean }>, mealItems: Array<{ id: number, category: "治療食" | "主食" | "副食" | "経管食" | "飲料", name: string }>, patientDiseases?: Array<{ disease: { id: number, displayName: string, endDate: string | null } }>, transfusionReadiness?: { consentFiles: Array<{ id: number, title: string }> }, facilityMedicines?: Array<{ facilityMedicine: { id: number, name: string, bloodKind: "赤血球・全血" | "血小板" | "血漿" | null } }> };

export type CancelOrderMutationVariables = Exact<{
  id: number;
  reason: string;
}>;


export type CancelOrderMutation = { cancelOrder: { doctorName: string } };

export type DiscontinueOrderMutationVariables = Exact<{
  id: number;
  from: string;
  rpNumber?: number | null | undefined;
  reason?: string | null | undefined;
}>;


export type DiscontinueOrderMutation = { discontinueOrder: { doctorName: string } };

export type DecideOrderDateMutationVariables = Exact<{
  id: number;
  date: string;
}>;


export type DecideOrderDateMutation = { decideOrderDate: { doctorName: string } };

export type OrderHistoryQueryVariables = Exact<{
  orderId: number;
}>;


export type OrderHistoryQuery = { orderHistory: Array<{ changedAt: string, changedBy: string, status: string, reason: string | null, changes: string | null }> };

export type RpFieldsFragment = { usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> };

type OrderContentFields_AccountingRequestContent_Fragment = { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> };

type OrderContentFields_ImagingContent_Fragment = { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null };

type OrderContentFields_Injection_Fragment = { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> };

type OrderContentFields_LabTestContent_Fragment = { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> };

type OrderContentFields_MealContent_Fragment = { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null };

type OrderContentFields_PhysiologicalContent_Fragment = { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> };

type OrderContentFields_Prescription_Fragment = { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> };

type OrderContentFields_RehabilitationContent_Fragment = { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> };

type OrderContentFields_TransfusionContent_Fragment = { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null };

export type OrderContentFieldsFragment =
  | OrderContentFields_AccountingRequestContent_Fragment
  | OrderContentFields_ImagingContent_Fragment
  | OrderContentFields_Injection_Fragment
  | OrderContentFields_LabTestContent_Fragment
  | OrderContentFields_MealContent_Fragment
  | OrderContentFields_PhysiologicalContent_Fragment
  | OrderContentFields_Prescription_Fragment
  | OrderContentFields_RehabilitationContent_Fragment
  | OrderContentFields_TransfusionContent_Fragment
;

export type OrderFieldsFragment = { createdByName: string, doctorName: string, order: { id: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", scope: "外来" | "入院", status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済", sessionId: number | null, hospitalizationId: number | null, patientId: number, doctorId: number, createdBy: number, startDate: string | null, endDate: string | null, note: string | null, refillCount: number | null, insuranceCombinationId: number | null }, content:
    | { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> }
    | { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null }
    | { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
    | { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> }
    | { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null }
    | { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> }
    | { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
    | { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> }
    | { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null }
   };

export type OtcSimilarCheckQueryVariables = Exact<{
  patientId: number;
  medicineIds: Array<number> | number;
  isInpatient: boolean;
  on: string;
}>;


export type OtcSimilarCheckQuery = { otcSimilarCheck: { automaticReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, pregnancyNotice: string | null, pregnancyAnswer: { answeredOn: string, pregnancy: "していない" | "妊娠中" | "可能性がある", isLactating: boolean, method: "問診票" | "口頭" | "母子健康手帳" | "診療録" } | null, medicines: Array<{ facilityMedicineId: number, suggestedResult: "○" | "―" | null, usedSince: string | null, longTermFrom: string | null, master: { isExemptForPregnancy: boolean, isExemptForLactation: boolean, longTermCondition: string | null }, exemptIndications: Array<{ indication: string }>, previous: { prescribedOn: string, judgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null } } | null }> } };

export type PatientOrdersQueryVariables = Exact<{
  patientId: number;
  kind?: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血" | null | undefined;
  after?: number | null | undefined;
}>;


export type PatientOrdersQuery = { patientOrders: { hasMoreEnded: boolean, activeOrders: Array<{ createdByName: string, doctorName: string, order: { id: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", scope: "外来" | "入院", status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済", sessionId: number | null, hospitalizationId: number | null, patientId: number, doctorId: number, createdBy: number, startDate: string | null, endDate: string | null, note: string | null, refillCount: number | null, insuranceCombinationId: number | null }, content:
        | { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> }
        | { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null }
        | { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> }
        | { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null }
        | { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> }
        | { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> }
        | { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null }
       }>, endedOrders: Array<{ createdByName: string, doctorName: string, order: { id: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", scope: "外来" | "入院", status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済", sessionId: number | null, hospitalizationId: number | null, patientId: number, doctorId: number, createdBy: number, startDate: string | null, endDate: string | null, note: string | null, refillCount: number | null, insuranceCombinationId: number | null }, content:
        | { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> }
        | { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null }
        | { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> }
        | { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null }
        | { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> }
        | { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> }
        | { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null }
       }> } };

export type RecordPregnancyAnswerMutationVariables = Exact<{
  patientId: number;
  input: PregnancyAnswerInput;
}>;


export type RecordPregnancyAnswerMutation = { recordPregnancyAnswer: { id: number } };

export type PrescriptionSettingsQueryVariables = Exact<{
  on: string;
}>;


export type PrescriptionSettingsQuery = { dosageUsages: Array<{ id: number, name: string, isAsNeeded: boolean }>, hospitalSettings: { medicalInstitution: { isRefillEnabled: boolean } } };

export type PrescriptionDefaultsQueryVariables = Exact<{
  hospitalizationId: number;
}>;


export type PrescriptionDefaultsQuery = { prescriptionDefaults: { prescriptionType: "定期" | "臨時" | "退院時" | "外来", startDate: string, days: number | null } };

export type ProcedureChoicesQueryVariables = Exact<{
  sectionCode: string;
  on?: string | null | undefined;
  setting?: "入院" | "外来" | null | undefined;
}>;


export type ProcedureChoicesQuery = { procedureChoices: { values: Array<{ name: string, options: Array<string> }>, procedures: Array<{ code: string, name: string, points: string, itemKind: "基本" | "加算" | "通則加算" | "まとめ" | null, choiceCondition: string | null }> } };

export type SessionOrdersQueryVariables = Exact<{
  sessionId: number;
}>;


export type SessionOrdersQuery = { orders: Array<{ createdByName: string, doctorName: string, order: { id: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", scope: "外来" | "入院", status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済", sessionId: number | null, hospitalizationId: number | null, patientId: number, doctorId: number, createdBy: number, startDate: string | null, endDate: string | null, note: string | null, refillCount: number | null, insuranceCombinationId: number | null }, content:
      | { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> }
      | { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null }
      | { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
      | { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> }
      | { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null }
      | { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> }
      | { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
      | { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> }
      | { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null }
     }> };

export type OrderSetChoicesQueryVariables = Exact<{
  patientId: number;
  on: string;
}>;


export type OrderSetChoicesQuery = { orderSets: Array<{ orderSet: { id: number, kind: "外来診療録" | "入院オーダー" | "会計" | "会計依頼", name: string, orderSetFolderId: number | null }, items: Array<{ itemKind: "記録" | "オーダー" | "算定項目" | "傷病名" }> }>, orderSetFolders: Array<{ id: number, name: string }>, clinicalDocumentTypes: Array<{ id: number, name: string }> };

export type ExpandedSetQueryVariables = Exact<{
  id: number;
  patientId: number;
  startDate: string;
}>;


export type ExpandedSetQuery = { expandOrderSet: { items: Array<{ itemKind: "記録" | "オーダー" | "算定項目" | "傷病名", content: string, displayName: string, unusableCodes: Array<string> }> } };

export type ApplyOrderSetMutationVariables = Exact<{
  id: number;
  header: OrderHeaderInput;
  items: Array<OrderSetItemInput> | OrderSetItemInput;
  documentTypeId?: number | null | undefined;
}>;


export type ApplyOrderSetMutation = { applyOrderSet: { orders: Array<{ doctorName: string }> } };

export type PatientAlertsFragment = { allergyNames: Array<string>, hasInfection: boolean };

export type PatientInfectionsQueryVariables = Exact<{
  patientId: number;
}>;


export type PatientInfectionsQuery = { patientPrecautions: { infections: Array<{ id: number, name: string, isSuspected: boolean, startedOn: string, endedOn: string | null }> } };

export type ChangeBurdenRateMutationVariables = Exact<{
  id: number;
  burdenRate: number;
  effectiveFrom: string;
}>;


export type ChangeBurdenRateMutation = { changeBurdenRate: { warnings: Array<string> } };

export type RecordOtherPaymentMutationVariables = Exact<{
  patientSubsidyId: number;
  amount: string;
  paidOn: string;
}>;


export type RecordOtherPaymentMutation = { recordOtherInstitutionPayment: { id: number } };

export type RemoveOtherPaymentMutationVariables = Exact<{
  id: number;
}>;


export type RemoveOtherPaymentMutation = { removeOtherInstitutionPayment: boolean };

export type RegisterAllergyMutationVariables = Exact<{
  patientId: number;
  input: AllergyInput;
}>;


export type RegisterAllergyMutation = { registerPatientAllergy: { allergies: Array<{ id: number }> } };

export type UpdateAllergyMutationVariables = Exact<{
  id: number;
  input: AllergyInput;
}>;


export type UpdateAllergyMutation = { updatePatientAllergy: { allergies: Array<{ id: number }> } };

export type DeleteAllergyMutationVariables = Exact<{
  id: number;
}>;


export type DeleteAllergyMutation = { deletePatientAllergy: { allergies: Array<{ id: number }> } };

export type RegisterInfectionMutationVariables = Exact<{
  patientId: number;
  input: InfectionInput;
}>;


export type RegisterInfectionMutation = { registerPatientInfection: { infections: Array<{ id: number }> } };

export type UpdateInfectionMutationVariables = Exact<{
  id: number;
  input: InfectionInput;
}>;


export type UpdateInfectionMutation = { updatePatientInfection: { infections: Array<{ id: number }> } };

export type DeleteInfectionMutationVariables = Exact<{
  id: number;
}>;


export type DeleteInfectionMutation = { deletePatientInfection: { infections: Array<{ id: number }> } };

export type PatientPrecautionsQueryVariables = Exact<{
  patientId: number;
}>;


export type PatientPrecautionsQuery = { patientPrecautions: { allergies: Array<{ id: number, category: "薬剤" | "食品" | "その他", name: string, medicineCode: string | null, startedOn: string, endedOn: string | null }>, infections: Array<{ id: number, name: string, isSuspected: boolean, isDisclosed: boolean, startedOn: string, endedOn: string | null }>, statuses: Array<{ category: "薬剤" | "食品" | "その他", isNone: boolean, isUnconfirmed: boolean, lastRecordedBy: string | null, lastRecord: { id: number, kind: "確認" | "変更", recordedAt: string, recordedBy: number } | null, active: Array<{ name: string }> }> } };

export type ConfirmAllergiesMutationVariables = Exact<{
  patientId: number;
  category: "薬剤" | "食品" | "その他";
}>;


export type ConfirmAllergiesMutation = { confirmAllergies: { statuses: Array<{ category: "薬剤" | "食品" | "その他" }> } };

export type CancelAllergyConfirmationMutationVariables = Exact<{
  id: number;
}>;


export type CancelAllergyConfirmationMutation = { cancelAllergyConfirmation: { statuses: Array<{ category: "薬剤" | "食品" | "その他" }> } };

export type RegisterHealthInsuranceMutationVariables = Exact<{
  patientId: number;
  input: HealthInsuranceInput;
}>;


export type RegisterHealthInsuranceMutation = { registerHealthInsurance: { warnings: Array<string> } };

export type UpdateHealthInsuranceMutationVariables = Exact<{
  id: number;
  input: HealthInsuranceInput;
}>;


export type UpdateHealthInsuranceMutation = { updateHealthInsurance: { warnings: Array<string> } };

export type RegisterAccidentInsuranceMutationVariables = Exact<{
  patientId: number;
  input: AccidentInsuranceInput;
}>;


export type RegisterAccidentInsuranceMutation = { registerAccidentInsurance: { id: number } };

export type UpdateAccidentInsuranceMutationVariables = Exact<{
  id: number;
  input: AccidentInsuranceInput;
}>;


export type UpdateAccidentInsuranceMutation = { updateAccidentInsurance: { id: number } };

export type RemoveAccidentInsuranceMutationVariables = Exact<{
  id: number;
}>;


export type RemoveAccidentInsuranceMutation = { removeAccidentInsurance: boolean };

export type RegisterPatientSubsidyMutationVariables = Exact<{
  patientId: number;
  input: PatientSubsidyInput;
}>;


export type RegisterPatientSubsidyMutation = { registerPatientSubsidy: { warnings: Array<string> } };

export type UpdatePatientSubsidyMutationVariables = Exact<{
  id: number;
  input: PatientSubsidyInput;
}>;


export type UpdatePatientSubsidyMutation = { updatePatientSubsidy: { warnings: Array<string> } };

export type SaveCeilingAmountMutationVariables = Exact<{
  patientId: number;
  id?: number | null | undefined;
  input: CeilingAmountInput;
}>;


export type SaveCeilingAmountMutation = { saveCeilingAmount: { id: number } };

export type SaveBurdenExemptionMutationVariables = Exact<{
  patientId: number;
  id?: number | null | undefined;
  input: BurdenExemptionInput;
}>;


export type SaveBurdenExemptionMutation = { saveBurdenExemption: { id: number } };

export type SaveCareInsuranceMutationVariables = Exact<{
  patientId: number;
  id?: number | null | undefined;
  input: CareInsuranceInput;
}>;


export type SaveCareInsuranceMutation = { saveCareInsurance: { id: number } };

export type DefaultBurdenRateQueryVariables = Exact<{
  patientId: number;
  insuranceSystem: "協会" | "組合" | "共済" | "国保" | "後期高齢者" | "国保（特別療養費）" | "後期高齢者（特別療養費）" | "公害" | "自費";
  validFrom: string;
}>;


export type DefaultBurdenRateQuery = { defaultBurdenRate: number | null };

export type PublicSubsidyChoicesQueryVariables = Exact<{
  on: string;
}>;


export type PublicSubsidyChoicesQuery = { publicSubsidies: Array<{ subsidy: { id: number, lawNumber: string | null, name: string } }> };

export type LaborOfficesQueryVariables = Exact<{
  name: string;
}>;


export type LaborOfficesQuery = { laborOffices: Array<{ code: string, bureauCode: string, name: string }> };

export type PatientCoverageQueryVariables = Exact<{
  patientId: number;
}>;


export type PatientCoverageQuery = { patientInsurances: { notices: Array<string>, healthInsurances: Array<{ isClaimable: boolean, warnings: Array<string>, insurance: { id: number, insuranceSystem: "協会" | "組合" | "共済" | "国保" | "後期高齢者" | "国保（特別療養費）" | "後期高齢者（特別療養費）" | "公害" | "自費", insurerNumber: string, symbol: string | null, number: string, relationship: "本人" | "家族", burdenRate: number, validFrom: string, validTo: string | null } }>, accidentInsurances: Array<{ id: number, kind: "短期給付" | "その他（UKE を出力しない）", accidentType: "業務災害" | "通勤災害" | null, laborInsuranceNumber: string | null, injuredOn: string | null, businessName: string | null, businessAddress: string | null, laborOffice: string | null, memo: string | null }> }, patientSubsidies: Array<{ warnings: Array<string>, subsidy: { name: string, lawNumber: string | null, isCeilingManaged: boolean }, patientSubsidy: { id: number, publicSubsidyId: number, payerNumber: string, recipientNumber: string | null, incomeCategory: string | null, ceilingAmount: string | null, validFrom: string, validTo: string | null }, otherInstitutionPayments: Array<{ id: number, amount: string, paidOn: string }> }>, patientLimits: { isBurdenZero: boolean, ceilingAmounts: Array<{ id: number, incomeCategory: "区分ア" | "区分イ" | "区分ウ" | "区分エ" | "区分オ" | "区分オ（境）" | "現役並みⅠ" | "現役並みⅡ" | "現役並みⅢ" | "一般Ⅰ" | "一般Ⅱ" | "住民税非課税Ⅰ" | "住民税非課税Ⅰ（境）" | "住民税非課税Ⅰ（老福）" | "住民税非課税Ⅱ", isMultipleApplicable: boolean, isLongTerm: boolean, highCostCount: number | null, validFrom: string, validTo: string | null }>, burdenExemptions: Array<{ id: number, kind: "減額" | "免除" | "支払猶予", validFrom: string, validTo: string | null }>, careInsurances: Array<{ id: number, careLevel: string, certificationStatus: "有" | "無" | "不明", validFrom: string | null, validTo: string | null }> }, insuranceCombinations: Array<{ id: number, name: string }> };

export type EncountersQueryVariables = Exact<{
  patientId: number;
  today: string;
}>;


export type EncountersQuery = { hospitalizations: Array<{ hospitalization: { id: number, status: "入院予定" | "入院中" | "退院予定" | "退院済", admittedOn: string | null, dischargedOn: string | null }, doctor: { id: number } | null, ward: { name: string } | null }>, sessions: Array<{ session: { id: number, status: "受付" | "診察中" | "会計待" | "会計済", doctorId: number } }>, patientSessions: { sessions: Array<{ session: { id: number } }> } };

export type PatientBasicsFragment = { id: number, patientNumber: string, name: string, kana: string, formerName: string | null, birthDate: string | null, sex: "男" | "女" | "不明", postalCode: string | null, address: string | null, phoneNumber: string | null, note: string | null, isTest: boolean, diedAt: string | null };

export type RegisterPatientMutationVariables = Exact<{
  input: PatientInput;
}>;


export type RegisterPatientMutation = { registerPatient: { patient: { id: number, patientNumber: string, name: string, kana: string, formerName: string | null, birthDate: string | null, sex: "男" | "女" | "不明", postalCode: string | null, address: string | null, phoneNumber: string | null, note: string | null, isTest: boolean, diedAt: string | null } } };

export type UpdatePatientMutationVariables = Exact<{
  id: number;
  input: PatientInput;
}>;


export type UpdatePatientMutation = { updatePatient: { patient: { id: number, patientNumber: string, name: string, kana: string, formerName: string | null, birthDate: string | null, sex: "男" | "女" | "不明", postalCode: string | null, address: string | null, phoneNumber: string | null, note: string | null, isTest: boolean, diedAt: string | null } } };

export type NextPatientNumberQueryVariables = Exact<{ [key: string]: never; }>;


export type NextPatientNumberQuery = { nextPatientNumber: string };

export type PatientChoicesQueryVariables = Exact<{
  search: string;
}>;


export type PatientChoicesQuery = { patients: Array<{ age: string | null, hasSameName: boolean, patient: { id: number, patientNumber: string, name: string, kana: string, sex: "男" | "女" | "不明", birthDate: string | null, address: string | null } }> };

export type PatientCandidatesQueryVariables = Exact<{
  search: string;
}>;


export type PatientCandidatesQuery = { patientCandidates: { total: number, rows: Array<{ lastVisitedOn: string | null, todayVisitPurposes: Array<string>, isInHospital: boolean, patient: { age: string | null, patient: { id: number, patientNumber: string, name: string, kana: string, sex: "男" | "女" | "不明" } } }> } };

export type PatientListQueryVariables = Exact<{
  category: "すべて" | "入院中" | "入院予定" | "退院済み";
  search: string;
  doctorId?: number | null | undefined;
  wardId?: number | null | undefined;
  limit: number;
}>;


export type PatientListQuery = { patientList: Array<{ lastVisitedOn: string | null, patient: { age: string | null, hasSameName: boolean, alerts: { allergyNames: Array<string>, hasInfection: boolean }, patient: { id: number, patientNumber: string, name: string, kana: string, sex: "男" | "女" | "不明", note: string | null } }, hospitalization: { dayNumber: number | null, hospitalization: { status: "入院予定" | "入院中" | "退院予定" | "退院済", admittedOn: string | null, dischargedOn: string | null }, ward: { name: string } | null, room: { name: string } | null, location: { bedPosition: number | null } | null, doctor: { name: string } | null } | null }> };

export type PatientCountsQueryVariables = Exact<{
  search: string;
  doctorId?: number | null | undefined;
  wardId?: number | null | undefined;
}>;


export type PatientCountsQuery = { patientListCounts: Array<{ category: "すべて" | "入院中" | "入院予定" | "退院済み", count: number }> };

export type PriorStaysQueryVariables = Exact<{
  patientId: number;
}>;


export type PriorStaysQuery = { hospitalizations: Array<{ isStartDateUnverified: boolean, hospitalization: { id: number, status: "入院予定" | "入院中" | "退院予定" | "退院済", admittedOn: string | null, dischargedOn: string | null, feeStartDate: string | null, priorDays: number | null } }>, priorHospitalizations: Array<{ id: number, institutionName: string, institutionCode: string | null, admittedOn: string, dischargedOn: string | null, diseaseName: string | null, feeKind: string | null, source: "退院証明書" | "本人・家族" | "電話で照会", isSpecialRelation: boolean, selectiveDays: number | null }> };

export type StartDateProposalQueryVariables = Exact<{
  hospitalizationId: number;
  facts?: StartDateFactsInput | null | undefined;
}>;


export type StartDateProposalQuery = { proposeStartDate: { basis: Array<string>, feeStartDate: string, priorDays: number, reason: "新規" | "通算" | "治癒後の再発" | "３月以上の経過" | "難病等で１月以上の経過" } };

export type RegisterPriorStayMutationVariables = Exact<{
  patientId: number;
  input: PriorHospitalizationInput;
}>;


export type RegisterPriorStayMutation = { registerPriorHospitalization: { id: number } };

export type UpdatePriorStayMutationVariables = Exact<{
  id: number;
  input: PriorHospitalizationInput;
}>;


export type UpdatePriorStayMutation = { updatePriorHospitalization: { id: number } };

export type RemovePriorStayMutationVariables = Exact<{
  id: number;
}>;


export type RemovePriorStayMutation = { removePriorHospitalization: boolean };

export type ConfirmStartDateMutationVariables = Exact<{
  hospitalizationId: number;
  facts?: StartDateFactsInput | null | undefined;
}>;


export type ConfirmStartDateMutation = { confirmStartDate: { hospitalization: { id: number } } };

export type InsuranceConfirmationsQueryVariables = Exact<{
  patientId: number;
}>;


export type InsuranceConfirmationsQuery = { insuranceConfirmations: Array<{ id: number, targetKind: "保険証" | "公費" | "限度額" | "特定疾病" | "減免・猶予" | "介護保険", method: "手動" | "マイナンバーカード" | "保険証番号" | "データ移行", confirmedAt: string, confirmedBy: number | null }> };

export type PatientVisitsQueryVariables = Exact<{
  patientId: number;
  after?: SessionPositionInput | null | undefined;
}>;


export type PatientVisitsQuery = { patientSessions: { hasMore: boolean, sessions: Array<{ hasRecord: boolean, session: { id: number, scheduledAt: string, status: "受付" | "診察中" | "会計待" | "会計済" }, visitPurpose: { name: string }, doctor: { name: string } }> } };

export type MissingQualificationQueryVariables = Exact<{
  patientId: number;
}>;


export type MissingQualificationQuery = { patient: { patient: { address: string | null, phoneNumber: string | null } }, missingQualification: { canConfirmOrally: boolean, itemsToConfirm: Array<string>, registeredInsurances: Array<{ id: number, insuranceSystem: "協会" | "組合" | "共済" | "国保" | "後期高齢者" | "国保（特別療養費）" | "後期高齢者（特別療養費）" | "公害" | "自費", burdenRate: number, validFrom: string, validTo: string | null }> } };

export type DeclareQualificationMutationVariables = Exact<{
  patientId: number;
  input: QualificationDeclarationInput;
}>;


export type DeclareQualificationMutation = { declareQualification: { id: number } };

export type UpdateDeclarationMutationVariables = Exact<{
  id: number;
  input: QualificationDeclarationInput;
}>;


export type UpdateDeclarationMutation = { updateQualificationDeclaration: { id: number } };

export type QualificationAnswerFragment = { message: string, check: { id: number, result: "一致" | "変更あり" | "無効", appliedAt: string | null }, qualification: { name: string, kana: string | null, birthDate: string, sex: "男" | "女" | "不明", isUncommissioned: boolean }, patient: { id: number, name: string, patientNumber: string } | null, differences: Array<{ item: string, registered: string | null, fetched: string | null }> };

export type PlaceCardMutationVariables = Exact<{
  qualification: QualificationInput;
}>;


export type PlaceCardMutation = { placeSimulatedCard: boolean };

export type CheckByCardMutationVariables = Exact<{ [key: string]: never; }>;


export type CheckByCardMutation = { checkQualificationByCard: { message: string, check: { id: number, result: "一致" | "変更あり" | "無効", appliedAt: string | null }, qualification: { name: string, kana: string | null, birthDate: string, sex: "男" | "女" | "不明", isUncommissioned: boolean }, patient: { id: number, name: string, patientNumber: string } | null, differences: Array<{ item: string, registered: string | null, fetched: string | null }> } };

export type CheckByNumberMutationVariables = Exact<{
  inquiry: QualificationInquiryInput;
}>;


export type CheckByNumberMutation = { checkQualificationByNumber: { message: string, check: { id: number, result: "一致" | "変更あり" | "無効", appliedAt: string | null }, qualification: { name: string, kana: string | null, birthDate: string, sex: "男" | "女" | "不明", isUncommissioned: boolean }, patient: { id: number, name: string, patientNumber: string } | null, differences: Array<{ item: string, registered: string | null, fetched: string | null }> } };

export type LinkCheckMutationVariables = Exact<{
  checkId: number;
  patientId: number;
}>;


export type LinkCheckMutation = { linkQualificationCheck: { message: string, check: { id: number, result: "一致" | "変更あり" | "無効", appliedAt: string | null }, qualification: { name: string, kana: string | null, birthDate: string, sex: "男" | "女" | "不明", isUncommissioned: boolean }, patient: { id: number, name: string, patientNumber: string } | null, differences: Array<{ item: string, registered: string | null, fetched: string | null }> } };

export type ApplyQualificationMutationVariables = Exact<{
  checkId: number;
}>;


export type ApplyQualificationMutation = { applyQualification: { id: number } };

export type RegisterSessionMutationVariables = Exact<{
  patientId: number;
  input: SessionInput;
}>;


export type RegisterSessionMutation = { registerSession: { session: { id: number } } };

export type UpdateSessionMutationVariables = Exact<{
  id: number;
  input: SessionInput;
}>;


export type UpdateSessionMutation = { updateSession: { session: { id: number } } };

export type SameDaySessionsQueryVariables = Exact<{
  on: string;
  patientId: number;
}>;


export type SameDaySessionsQuery = { sessions: Array<{ session: { id: number, status: "受付" | "診察中" | "会計待" | "会計済", scheduledAt: string }, visitPurpose: { id: number, name: string } }> };

export type CancelSessionMutationVariables = Exact<{
  id: number;
}>;


export type CancelSessionMutation = { cancelSession: boolean };

export type QualificationStateQueryVariables = Exact<{
  patientId: number;
  yearMonth: string;
}>;


export type QualificationStateQuery = { patientInsurances: { current: { burdenRate: number, insurance: { insuranceSystem: "協会" | "組合" | "共済" | "国保" | "後期高齢者" | "国保（特別療養費）" | "後期高齢者（特別療養費）" | "公害" | "自費" } } | null }, missingQualification: { openDeclarations: Array<{ id: number, isOral: boolean, content: string, insuranceKind: "社保" | "国保" | "後期" | "その他" | "わからない" | null, insurerName: string | null, employerName: string | null, address: string | null, phone: string | null, contactedOn: string | null, claimInsuranceId: number | null }> }, unverifiedClaim: { kind: "現在の資格" | "過去の資格" | "資格不詳", insurerNumber: string, symbol: string | null, number: string, remarks: Array<string>, missingItems: Array<string>, insurance: { id: number } | null } | null };

export type DeclarationFragment = { id: number, isOral: boolean, content: string, insuranceKind: "社保" | "国保" | "後期" | "その他" | "わからない" | null, insurerName: string | null, employerName: string | null, address: string | null, phone: string | null, contactedOn: string | null, claimInsuranceId: number | null };

export type ConfirmManuallyMutationVariables = Exact<{
  patientId: number;
}>;


export type ConfirmManuallyMutation = { confirmInsuranceManually: { id: number } };

export type SessionsQueryVariables = Exact<{
  on: string;
  doctorId?: number | null | undefined;
}>;


export type SessionsQuery = { sessions: Array<{ session: { id: number, status: "受付" | "診察中" | "会計待" | "会計済", scheduledAt: string, patientMemo: string | null, countsAsVisitDay: boolean }, patient: { id: number, patientNumber: string, name: string, kana: string, sex: "男" | "女" | "不明", birthDate: string | null }, alerts: { allergyNames: Array<string>, hasInfection: boolean }, visitPurpose: { id: number, name: string }, doctor: { id: number, name: string }, qualification: { insuranceConfirmedAt: string | null, hasOpenDeclaration: boolean, lastCheck: { checkedAt: string, method: "マイナンバーカード" | "保険証番号", result: "一致" | "変更あり" | "無効" } | null } }> };

export type SessionRowFragment = { session: { id: number, status: "受付" | "診察中" | "会計待" | "会計済", scheduledAt: string, patientMemo: string | null, countsAsVisitDay: boolean }, patient: { id: number, patientNumber: string, name: string, kana: string, sex: "男" | "女" | "不明", birthDate: string | null }, alerts: { allergyNames: Array<string>, hasInfection: boolean }, visitPurpose: { id: number, name: string }, doctor: { id: number, name: string }, qualification: { insuranceConfirmedAt: string | null, hasOpenDeclaration: boolean, lastCheck: { checkedAt: string, method: "マイナンバーカード" | "保険証番号", result: "一致" | "変更あり" | "無効" } | null } };

export type CardOwnerQueryVariables = Exact<{
  patientId: number;
}>;


export type CardOwnerQuery = { patient: { patient: { patientNumber: string, name: string, kana: string, birthDate: string | null, sex: "男" | "女" | "不明" } }, patientInsurances: { current: { burdenRate: number, insurance: { insuranceSystem: "協会" | "組合" | "共済" | "国保" | "後期高齢者" | "国保（特別療養費）" | "後期高齢者（特別療養費）" | "公害" | "自費", insurerNumber: string, symbol: string | null, number: string, relationship: "本人" | "家族", validFrom: string, validTo: string | null } } | null } };

export type RegisterUnverifiedMutationVariables = Exact<{
  patientId: number;
  yearMonth: string;
  input: UnverifiedInsuranceInput;
}>;


export type RegisterUnverifiedMutation = { registerUnverifiedInsurance: { id: number } };

export type DraftFieldsFragment = { notice: string, madeBy: "本物" | "見本" | "上限で見本" | "応答なしで見本", draft: { id: number, kind: "診察SOAP" | "看護記録" | "リハビリ記録" | "IC" | "退院サマリー" | "看護サマリー" | "リハビリサマリー", draft: string, transcript: string | null }, vitals: Array<{ name: string, value: string }> };

export type UpdateAiDraftMutationVariables = Exact<{
  id: number;
  draft: string;
  vitals?: Array<HeardVitalInput> | HeardVitalInput | null | undefined;
}>;


export type UpdateAiDraftMutation = { updateAiDraft: { notice: string } };

export type ConfirmAiDraftMutationVariables = Exact<{
  id: number;
  input: ConfirmDraftInput;
}>;


export type ConfirmAiDraftMutation = { confirmAiDraft: { confirmedBy: string | null } };

export type DiscardAiDraftMutationVariables = Exact<{
  id: number;
}>;


export type DiscardAiDraftMutation = { discardAiDraft: { notice: string } };

export type RecordChoicesQueryVariables = Exact<{ [key: string]: never; }>;


export type RecordChoicesQuery = { clinicalDocumentTypes: Array<{ id: number, name: string }>, recordTemplates: Array<{ id: number, name: string, content: string, clinicalDocumentTypeId: number }> };

export type AddInpatientRecordMutationVariables = Exact<{
  hospitalizationId: number;
  input: InpatientRecordInput;
}>;


export type AddInpatientRecordMutation = { addInpatientRecord: { record: { id: number } } };

export type UpdateInpatientRecordMutationVariables = Exact<{
  id: number;
  input: InpatientRecordInput;
}>;


export type UpdateInpatientRecordMutation = { updateInpatientRecord: { record: { id: number } } };

export type NursingPlansQueryVariables = Exact<{
  patientId: number;
}>;


export type NursingPlansQuery = { nursingPlans: Array<{ plan: { id: number, plan: string, startedAt: string, endedAt: string | null, endReason: string | null }, problem: { id: number, largeItem: string, middleItem: string | null, smallItem: string | null } }> };

export type ProblemNameFragment = { id: number, largeItem: string, middleItem: string | null, smallItem: string | null };

export type NursingProblemsQueryVariables = Exact<{ [key: string]: never; }>;


export type NursingProblemsQuery = { nursingProblems: Array<{ template: string | null, id: number, largeItem: string, middleItem: string | null, smallItem: string | null }> };

export type RegisterNursingPlanMutationVariables = Exact<{
  patientId: number;
  input: NursingPlanInput;
}>;


export type RegisterNursingPlanMutation = { registerNursingPlan: { plan: { id: number } } };

export type UpdateNursingPlanMutationVariables = Exact<{
  id: number;
  plan: string;
}>;


export type UpdateNursingPlanMutation = { updateNursingPlan: { plan: { id: number } } };

export type EndNursingPlanMutationVariables = Exact<{
  id: number;
  endedAt: string;
  reason: string;
}>;


export type EndNursingPlanMutation = { endNursingPlan: { plan: { id: number } } };

export type InpatientRecordsQueryVariables = Exact<{
  hospitalizationId: number;
}>;


export type InpatientRecordsQuery = { inpatientRecords: Array<{ aiConfirmedBy: string | null, author: { name: string }, type: { id: number, name: string }, record: { format: "フリー" | "SOAP" | "フォーカス" | null, hospitalizationId: number | null, id: number, content: string, status: "未承認" | "承認済" | "削除済", patientId: number, authorId: number, performedAt: string, sessionId: number | null } }> };

export type OutpatientRecordsQueryVariables = Exact<{
  sessionId: number;
  before: string;
  isFirst: boolean;
}>;


export type OutpatientRecordsQuery = { outpatientRecord?: { record: { id: number, content: string, status: "未承認" | "承認済" | "削除済", patientId: number, authorId: number, performedAt: string, sessionId: number | null } | null }, pastOutpatientRecords: Array<{ id: number, content: string, status: "未承認" | "承認済" | "削除済", patientId: number, authorId: number, performedAt: string, sessionId: number | null }> };

export type DraftFromRecordingMutationVariables = Exact<{
  patientId: number;
  kind: "診察SOAP" | "看護記録" | "リハビリ記録" | "IC" | "退院サマリー" | "看護サマリー" | "リハビリサマリー";
  keys: Array<string> | string;
}>;


export type DraftFromRecordingMutation = { draftFromRecording: { notice: string, madeBy: "本物" | "見本" | "上限で見本" | "応答なしで見本", draft: { id: number, kind: "診察SOAP" | "看護記録" | "リハビリ記録" | "IC" | "退院サマリー" | "看護サマリー" | "リハビリサマリー", draft: string, transcript: string | null }, vitals: Array<{ name: string, value: string }> } };

export type DeleteInpatientRecordMutationVariables = Exact<{
  id: number;
}>;


export type DeleteInpatientRecordMutation = { deleteInpatientRecord: { record: { id: number } } };

export type ReopenNursingPlanMutationVariables = Exact<{
  id: number;
}>;


export type ReopenNursingPlanMutation = { reopenNursingPlan: { plan: { id: number } } };

export type DeleteRehabilitationRecordMutationVariables = Exact<{
  id: number;
}>;


export type DeleteRehabilitationRecordMutation = { deleteRehabilitationRecord: { record: { id: number } } };

export type RehabilitationProgressQueryVariables = Exact<{
  orderId: number;
}>;


export type RehabilitationProgressQuery = { rehabilitationProgress: { remainingDays: number | null, earlyAdditionRemainingDays: number | null, order: { order: { id: number } }, records: Array<{ notice: string | null, therapistName: string, procedure: { name: string } | null, record: { id: number, startedAt: string, endedAt: string, units: number, content: string, isDeleted: boolean } }> } };

export type RecordRehabilitationMutationVariables = Exact<{
  orderId: number;
  input: RehabilitationRecordInput;
}>;


export type RecordRehabilitationMutation = { recordRehabilitation: { record: { id: number } } };

export type DocumentRevisionsQueryVariables = Exact<{
  documentId: number;
}>;


export type DocumentRevisionsQuery = { documentRevisions: Array<{ editedBy: { name: string }, revision: { id: number, content: string, editedAt: string } }> };

export type DraftSummaryMutationVariables = Exact<{
  patientId: number;
  kind: "診察SOAP" | "看護記録" | "リハビリ記録" | "IC" | "退院サマリー" | "看護サマリー" | "リハビリサマリー";
  from: string;
  to: string;
}>;


export type DraftSummaryMutation = { draftSummary: { notice: string, madeBy: "本物" | "見本" | "上限で見本" | "応答なしで見本", draft: { id: number, kind: "診察SOAP" | "看護記録" | "リハビリ記録" | "IC" | "退院サマリー" | "看護サマリー" | "リハビリサマリー", draft: string, transcript: string | null }, vitals: Array<{ name: string, value: string }> } };

export type AcceptOrdersMutationVariables = Exact<{
  ids: Array<number> | number;
}>;


export type AcceptOrdersMutation = { acceptOrders: Array<{ doctorName: string }> };

export type ApproveAllMutationVariables = Exact<{
  orderIds: Array<number> | number;
  confirmationRequestIds: Array<number> | number;
}>;


export type ApproveAllMutation = { approveAll: { orders: number, confirmations: number } };

export type DiscardChangeMutationVariables = Exact<{
  id: number;
}>;


export type DiscardChangeMutation = { decideConfirmation: { id: number } };

export type InjectionLabelPreviewQueryVariables = Exact<{
  patientId: number;
  date: string;
}>;


export type InjectionLabelPreviewQuery = { labelPreview: Array<{ isAlreadyPrinted: boolean, task: { task: { id: number } } | null }> };

export type PrintInjectionLabelsMutationVariables = Exact<{
  patientId: number;
  date: string;
  taskIds: Array<number> | number;
}>;


export type PrintInjectionLabelsMutation = { printLabels: Array<{ label: { id: number, code: string } | null, patient: { id: number, patientNumber: string, name: string }, task: { wardName: string | null, roomName: string | null, task: { id: number, orderId: number, scheduledDate: string, scheduledTime: string | null, timing: string | null }, rp: { usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> } | null } | null }> };

export type RequestOrderCorrectionMutationVariables = Exact<{
  id: number;
  reason: string;
}>;


export type RequestOrderCorrectionMutation = { requestOrderCorrection: { doctorName: string } };

export type RequestOrderRevisionMutationVariables = Exact<{
  id: number;
  reason: string;
}>;


export type RequestOrderRevisionMutation = { requestOrderRevision: { wardName: string | null } };

export type ReceiveAtDepartmentMutationVariables = Exact<{
  orderId: number;
}>;


export type ReceiveAtDepartmentMutation = { receiveAtDepartment: { wardName: string | null } };

export type PerformAtDepartmentMutationVariables = Exact<{
  orderId: number;
}>;


export type PerformAtDepartmentMutation = { performAtDepartment: { wardName: string | null } };

export type CancelDepartmentReceptionMutationVariables = Exact<{
  orderId: number;
  reason?: string | null | undefined;
}>;


export type CancelDepartmentReceptionMutation = { cancelDepartmentReception: { wardName: string | null } };

export type RequestPatientFragment = { id: number, patientNumber: string, name: string };

export type DepartmentOrderFieldsFragment = { wardName: string | null, roomName: string | null, receivedByName: string | null, performedByName: string | null, patient: { id: number, patientNumber: string, name: string }, alerts: { allergyNames: Array<string>, hasInfection: boolean }, reception: { status: "受付済" | "実施済" | "取消", receivedAt: string, performedAt: string | null } | null, order: { createdByName: string, doctorName: string, order: { id: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", scope: "外来" | "入院", status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済", sessionId: number | null, hospitalizationId: number | null, patientId: number, doctorId: number, createdBy: number, startDate: string | null, endDate: string | null, note: string | null, refillCount: number | null, insuranceCombinationId: number | null }, content:
      | { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> }
      | { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null }
      | { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
      | { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> }
      | { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null }
      | { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> }
      | { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
      | { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> }
      | { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null }
     } };

export type RequestsQueryVariables = Exact<{
  date: string;
}>;


export type RequestsQuery = { orderRequests: Array<{ wardName: string | null, roomName: string | null, changes: string | null, patient: { id: number, patientNumber: string, name: string }, alerts: { allergyNames: Array<string>, hasInfection: boolean }, request: { createdByName: string, doctorName: string, order: { id: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", scope: "外来" | "入院", status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済", sessionId: number | null, hospitalizationId: number | null, patientId: number, doctorId: number, createdBy: number, startDate: string | null, endDate: string | null, note: string | null, refillCount: number | null, insuranceCombinationId: number | null }, content:
        | { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> }
        | { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null }
        | { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> }
        | { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null }
        | { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> }
        | { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> }
        | { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null }
       }, previous: { createdByName: string, doctorName: string, order: { id: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", scope: "外来" | "入院", status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済", sessionId: number | null, hospitalizationId: number | null, patientId: number, doctorId: number, createdBy: number, startDate: string | null, endDate: string | null, note: string | null, refillCount: number | null, insuranceCombinationId: number | null }, content:
        | { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> }
        | { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null }
        | { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> }
        | { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null }
        | { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> }
        | { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> }
        | { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null }
       } | null }>, confirmationRequests: Array<{ id: number, doctorId: number, requestedByName: string, editedAt: string | null, scope: "外来" | "入院" | "入院・外来" | null, currentContent: string | null, previousContent: string | null, diseaseName: string | null, diseaseStartDate: string | null, patient: { id: number, patientNumber: string, name: string }, alerts: { allergyNames: Array<string>, hasInfection: boolean } }>, laboratory: Array<{ wardName: string | null, roomName: string | null, receivedByName: string | null, performedByName: string | null, patient: { id: number, patientNumber: string, name: string }, alerts: { allergyNames: Array<string>, hasInfection: boolean }, reception: { status: "受付済" | "実施済" | "取消", receivedAt: string, performedAt: string | null } | null, order: { createdByName: string, doctorName: string, order: { id: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", scope: "外来" | "入院", status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済", sessionId: number | null, hospitalizationId: number | null, patientId: number, doctorId: number, createdBy: number, startDate: string | null, endDate: string | null, note: string | null, refillCount: number | null, insuranceCombinationId: number | null }, content:
        | { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> }
        | { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null }
        | { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> }
        | { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null }
        | { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> }
        | { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> }
        | { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null }
       } }>, radiology: Array<{ wardName: string | null, roomName: string | null, receivedByName: string | null, performedByName: string | null, patient: { id: number, patientNumber: string, name: string }, alerts: { allergyNames: Array<string>, hasInfection: boolean }, reception: { status: "受付済" | "実施済" | "取消", receivedAt: string, performedAt: string | null } | null, order: { createdByName: string, doctorName: string, order: { id: number, kind: "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血", scope: "外来" | "入院", status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済", sessionId: number | null, hospitalizationId: number | null, patientId: number, doctorId: number, createdBy: number, startDate: string | null, endDate: string | null, note: string | null, refillCount: number | null, insuranceCombinationId: number | null }, content:
        | { __typename: 'AccountingRequestContent', undecided: Array<{ sectionCode: string, name: string, choiceValues: string | null, quantity: string, note: string | null }>, requests: Array<{ code: string | null, name: string, item: { medicalProcedureMasterId: number | null, facilityMedicineId: number | null, equipmentMasterId: number | null, nonInsuredServiceId: number | null, quantity: string, minutes: number | null, note: string | null } }> }
        | { __typename: 'ImagingContent', imaging: { imagingDeviceId: number | null, modality: string, bodyPartOptionId: number | null, bodyPart: string, laterality: "右" | "左" | "両側" | null, directions: string | null, imageCount: number | null, condition: string | null, contrastMethod: "点滴注射" | "動脈注射" | "注腸" | "その他の注入" | "嚥下造影" | "手技なし" | null, contrastMedicineId: number | null, contrastQuantity: string | null, supplement: string | null }, contrastMedicine: { id: number, name: string, unit: string } | null }
        | { __typename: 'Injection', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'LabTestContent', tests: Array<{ item: { isUrgent: boolean }, labTest: { id: number, name: string } }> }
        | { __typename: 'MealContent', meal: { startTiming: "朝" | "昼" | "夕", endTiming: "朝" | "昼" | "夕" | null, dietItemId: number | null, specialDietKind: "治療食" | "要嚥下調整食" | null, specialDietDisease: string | null, isOnlyTubeProduct: boolean, stapleItemId: number | null, sideItemId: number | null, tubeItemId: number | null, drinkItemId: number | null, caution: string | null }, diet: { name: string } | null, staple: { name: string } | null, side: { name: string } | null, tube: { name: string } | null, drink: { name: string } | null }
        | { __typename: 'PhysiologicalContent', procedures: Array<{ item: { comment: string | null }, procedure: { code: string, name: string } }> }
        | { __typename: 'Prescription', rps: Array<{ usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> }> }
        | { __typename: 'RehabilitationContent', rehabilitation: { diseaseCategory: "心大血管" | "脳血管" | "廃用症候群" | "運動器" | "呼吸器", patientDiseaseId: number, startReason: "発症日" | "手術日" | "急性増悪日" | "治療開始日", startDateForLimit: string, hasPt: boolean, hasOt: boolean, hasSt: boolean, ptContent: string | null, otContent: string | null, stContent: string | null, complication: string | null, contraindication: string | null, goal: string | null, location: string | null, planEvaluatedOn: string | null, additionTarget: "対象" | "対象外" | null, additionStartReason: "発症日" | "手術日" | "急性増悪日" | null, additionStartDate: string | null, earlyAdditionAdmissionDate: string | null, previousAdmissionDate: string | null, isTransferredIn: boolean }, disease: { displayName: string }, acutePeriods: Array<{ state: "ア" | "イ" | "ウ" | "エ", isSuspected: boolean, startedOn: string, endedOn: string | null }>, additionPeriods: Array<{ addition: "早期" | "初期" | "急性期" | "休日", to: string }> }
        | { __typename: 'TransfusionContent', bags: number | null, transfusion: { facilityMedicineId: number | null, product: string, units: number, scheduledTime: string | null, bloodTypeConfirmed: boolean, consentFileId: number | null, emergencyReason: string | null }, medicine: { unit: string } | null }
       } }>, accidentCertificatesToConfirm: Array<{ patient: { id: number, patientNumber: string, name: string }, accident: { id: number, accidentDate: string }, certificate: { certificate: { id: number, doctorId: number, periodStart: string, periodEnd: string, course: string } } }>, scheduledTasks: Array<{ status: "未投与" | "予定日超過" | "実施済" | "スキップ", performerName: string | null, wardName: string | null, roomName: string | null, patient: { id: number, patientNumber: string, name: string }, alerts: { allergyNames: Array<string>, hasInfection: boolean }, order: { doctorId: number }, task: { id: number, orderId: number, scheduledDate: string, scheduledTime: string | null, timing: string | null }, rp: { usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> } | null }> };

export type WorkCountsQueryVariables = Exact<{
  statuses?: Array<"未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済"> | "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済" | null | undefined;
  kinds?: Array<"処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血"> | "処方" | "注射" | "検体検査" | "生体検査" | "照射" | "リハビリ" | "食事" | "会計依頼" | "輸血" | null | undefined;
  doctorId?: number | null | undefined;
  isDoctor: boolean;
}>;


export type WorkCountsQuery = { orderRequests: Array<{ request: { order: { id: number, status: "未承認" | "未受諾" | "準備中" | "有効" | "取消未承認" | "取消済" | "取消確認済" } } }>, confirmationRequests?: Array<{ currentContent: string | null, diseaseName: string | null }>, accidentCertificatesToConfirm?: Array<{ certificate: { certificate: { id: number } } }> };

export type AccidentFeeItemsQueryVariables = Exact<{ [key: string]: never; }>;


export type AccidentFeeItemsQuery = { accidentFeeItems: Array<{ id: number, code: string, name: string, appliesTo: "労災" | "自賠責" | "両方", valueType: "金額" | "点数", value: string, isUpperLimit: boolean, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事" | null, usesTechnicalRate: boolean, categoryCode: string, replacesSectionCode: string | null, maxDays: number | null, maxTimes: number | null, basis: string, validFrom: string, validTo: string | null }> };

export type RegisterAccidentFeeItemMutationVariables = Exact<{
  input: AccidentFeeItemInput;
}>;


export type RegisterAccidentFeeItemMutation = { registerAccidentFeeItem: { id: number } };

export type ChangeAccidentFeeItemMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: AccidentFeeItemInput;
}>;


export type ChangeAccidentFeeItemMutation = { changeAccidentFeeItem: { id: number } };

export type EndAccidentFeeItemMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndAccidentFeeItemMutation = { endAccidentFeeItem: { id: number } };

export type AutoLiabilityStandardsQueryVariables = Exact<{ [key: string]: never; }>;


export type AutoLiabilityStandardsQuery = { autoLiabilityStandards: Array<{ registeredByName: string, standard: { id: number, method: "自賠責の基準" | "自院の単価", technicalUnitPrice: string, medicineUnitPrice: string, technicalRatePercent: number, certificateServiceId: number, statementServiceId: number | null, residualCertificateServiceId: number | null, validFrom: string, validTo: string | null }, certificateService: { name: string, priceWithTax: string }, statementService: { name: string, priceWithTax: string } | null, residualCertificateService: { name: string, priceWithTax: string } | null, exceptions: Array<{ code: string, name: string, itemClass: { id: number, medicalProcedureMasterId: number | null, equipmentMasterId: number | null, sectionCode: string | null, statementColumn: "技術" | "薬剤等" | "診察" | "その他" | "食事", note: string | null } }> }> };

export type DocumentFeesQueryVariables = Exact<{
  on: string;
}>;


export type DocumentFeesQuery = { nonInsuredServices: Array<{ id: number, name: string, category: string | null, priceWithTax: string }> };

export type VerifyAutoLiabilityStandardQueryVariables = Exact<{
  input: AutoLiabilityStandardInput;
}>;


export type VerifyAutoLiabilityStandardQuery = { verifyAutoLiabilityStandard: Array<{ number: number, description: string, isMatched: boolean, actual: { technical: string, medicine: string, examination: string, other: string, total: string }, expected: { total: string }, withStandard: { total: string } }> };

export type RegisterAutoLiabilityStandardMutationVariables = Exact<{
  effectiveFrom: string;
  input: AutoLiabilityStandardInput;
}>;


export type RegisterAutoLiabilityStandardMutation = { registerAutoLiabilityStandard: { standard: { id: number } } };

export type SetStatementColumnExceptionsMutationVariables = Exact<{
  standardId: number;
  exceptions: Array<StatementColumnExceptionInput> | StatementColumnExceptionInput;
}>;


export type SetStatementColumnExceptionsMutation = { setStatementColumnExceptions: { standard: { id: number } } };

export type CalculationRulePageQueryVariables = Exact<{
  revisionId: number;
  page: number;
  size: number;
  keyword?: string | null | undefined;
  ruleType?: "加算" | "包括" | "背反" | "算定回数" | "施設基準" | "病名" | "年齢" | "読み替え" | "準用" | "割合" | "時間帯" | "主たるもの" | "建物の人数" | "範囲の包括" | "条件" | "時間の加算" | null | undefined;
}>;


export type CalculationRulePageQuery = { calculationRulePage: { total: number, rows: Array<{ rule: { id: number, ruleType: "加算" | "包括" | "背反" | "算定回数" | "施設基準" | "病名" | "年齢" | "読み替え" | "準用" | "割合" | "時間帯" | "主たるもの" | "建物の人数" | "範囲の包括" | "条件" | "時間の加算", requirement: string | null, unit: "日" | "週" | "月" | "入院中" | "一連" | null, maxCount: number | null, countScope: "外来のみ" | "入院のみ" | "入外通算" | "診療科ごと" | "紹介先ごと" | null, startPoint: "入院日" | "転棟日" | "初回算定日" | "発症日" | "手術日" | "計画作成日" | "診療開始日" | null, maxDays: number | null, ratePercent: number | null, ageFrom: number | null, ageTo: number | null, timeCondition: "時間外" | "休日" | "深夜" | "夜間・早朝" | null, referenceDate: "診療日" | "入院日" | "開始日" | "手術日", needsRecord: boolean, needsDocument: boolean, note: string | null, source: string | null }, procedure: { code: string, name: string }, relatedProcedure: { code: string, name: string } | null }> } };

export type RuleFieldsQueryVariables = Exact<{
  ruleType: "加算" | "包括" | "背反" | "算定回数" | "施設基準" | "病名" | "年齢" | "読み替え" | "準用" | "割合" | "時間帯" | "主たるもの" | "建物の人数" | "範囲の包括" | "条件" | "時間の加算";
}>;


export type RuleFieldsQuery = { ruleFields: Array<{ name: string, isRequired: boolean, meaning: string }> };

export type RegisterCalculationRuleMutationVariables = Exact<{
  input: CalculationRuleInput;
}>;


export type RegisterCalculationRuleMutation = { registerCalculationRule: { id: number } };

export type UpdateCalculationRuleMutationVariables = Exact<{
  id: number;
  input: CalculationRuleInput;
}>;


export type UpdateCalculationRuleMutation = { updateCalculationRule: { id: number } };

export type DeleteCalculationRuleMutationVariables = Exact<{
  id: number;
}>;


export type DeleteCalculationRuleMutation = { deleteCalculationRule: boolean };

export type CopyCalculationRulesMutationVariables = Exact<{
  from: number;
  to: number;
}>;


export type CopyCalculationRulesMutation = { copyCalculationRules: { copied: number, copiedOrderCosts: number, abolished: Array<{ ruleType: "加算" | "包括" | "背反" | "算定回数" | "施設基準" | "病名" | "年齢" | "読み替え" | "準用" | "割合" | "時間帯" | "主たるもの" | "建物の人数" | "範囲の包括" | "条件" | "時間の加算", medicalProcedureMasterId: number, source: string | null }>, abolishedOrderCosts: Array<{ source: string }> } };

export type ChargedMedicinesQueryVariables = Exact<{
  on: string;
}>;


export type ChargedMedicinesQuery = { chargeStandards: { otcSimilarMedicines: Array<{ id: number, medicineMasterId: number, quarterPrice: string, insuredPrice: string, isExemptForPregnancy: boolean, isExemptForLactation: boolean, longTermCondition: string | null, effectiveFrom: string, effectiveTo: string | null }>, otcExemptIndications: Array<{ id: number, otcSimilarMedicineId: number, indication: string }>, longListedMedicines: Array<{ id: number, medicineMasterId: number, highestGenericPrice: string, halfDifference: string, insuredPrice: string, effectiveFrom: string, effectiveTo: string | null }> } };

export type UpdateOtcSimilarMedicinesMutationVariables = Exact<{
  effectiveFrom: string;
  rows: Array<OtcSimilarMedicineInput> | OtcSimilarMedicineInput;
  abolished: Array<string> | string;
}>;


export type UpdateOtcSimilarMedicinesMutation = { updateOtcSimilarMedicines: Array<{ id: number }> };

export type UpdateLongListedMedicinesMutationVariables = Exact<{
  effectiveFrom: string;
  rows: Array<LongListedMedicineInput> | LongListedMedicineInput;
  abolished: Array<string> | string;
}>;


export type UpdateLongListedMedicinesMutation = { updateLongListedMedicines: Array<{ id: number }> };

export type RegisterOtcExemptIndicationsMutationVariables = Exact<{
  id: number;
  indications: Array<OtcExemptIndicationInput> | OtcExemptIndicationInput;
}>;


export type RegisterOtcExemptIndicationsMutation = { registerOtcExemptIndications: Array<{ id: number }> };

export type ProcedureNameQueryVariables = Exact<{
  code: string;
  date: string;
}>;


export type ProcedureNameQuery = { procedureOn: { name: string } | null };

export type MedicineNameQueryVariables = Exact<{
  code: string;
  date: string;
}>;


export type MedicineNameQuery = { medicineOn: { name: string } | null };

export type ChargeStandardsQueryVariables = Exact<{
  on: string;
}>;


export type ChargeStandardsQuery = { chargeStandards: { copaymentLimits: Array<{ id: number, ageGroup: "70歳未満" | "70歳以上", incomeCategory: string, baseAmount: string, baseMedicalCost: string | null, multipleAmount: string | null, outpatientAmount: string | null, outpatientAnnualAmount: string | null, annualAmount: string | null, effectiveFrom: string, effectiveTo: string | null }>, mealFees: Array<{ id: number, kind: "食事（Ⅰ）" | "食事（Ⅰ）流動食のみ" | "食事（Ⅱ）" | "食事（Ⅱ）流動食のみ" | "特別食" | "食堂" | "温度・照明・給水" | "生活療養（Ⅰ）" | "生活療養（Ⅰ）流動食のみ" | "生活療養（Ⅱ）", incomeCategory: string | null, amount: string, effectiveFrom: string, effectiveTo: string | null }> } };

export type UpdateCopaymentLimitsMutationVariables = Exact<{
  effectiveFrom: string;
  rows: Array<CopaymentLimitInput> | CopaymentLimitInput;
  abolished: Array<string> | string;
}>;


export type UpdateCopaymentLimitsMutation = { updateCopaymentLimits: Array<{ id: number }> };

export type UpdateMealFeesMutationVariables = Exact<{
  effectiveFrom: string;
  rows: Array<MealFeeInput> | MealFeeInput;
  abolished: Array<string> | string;
}>;


export type UpdateMealFeesMutation = { updateMealFees: Array<{ id: number }> };

export type HospitalSettingsQueryVariables = Exact<{ [key: string]: never; }>;


export type HospitalSettingsQuery = { hospitalSettings: { medicalInstitution: { name: string, institutionCode: string, address: string, phoneNumber: string, accidentInsuranceCode: string | null, administratorName: string | null, annualAmbulanceCount: number | null, isRefillEnabled: boolean, isTaxExempt: boolean, taxExemptFrom: string | null, outpatientDocuments: string, overdueAfterMinutes: number | null, skipsZeroInvoice: boolean, hintStartedOn: string | null }, wards: Array<{ ward: { id: number, name: string, wardType: "一般" | "療養" | "地域包括ケア" | "回復期リハ" | "障害者施設等" | "緩和ケア" | "精神" | "その他", isCommunityCare: boolean, isDpc: boolean, validFrom: string | null, validTo: string | null }, rooms: Array<{ id: number, name: string, bedCount: number, areaPerBed: string | null, roomCharge: string | null, memo: string | null, validFrom: string | null, validTo: string | null }> }> } };

export type UpdateMedicalInstitutionMutationVariables = Exact<{
  input: MedicalInstitutionInput;
}>;


export type UpdateMedicalInstitutionMutation = { updateMedicalInstitution: { id: number } };

export type RegisterWardMutationVariables = Exact<{
  input: WardInput;
}>;


export type RegisterWardMutation = { registerWard: { id: number } };

export type ChangeWardMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: WardInput;
}>;


export type ChangeWardMutation = { changeWard: { id: number } };

export type EndWardMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndWardMutation = { endWard: { id: number } };

export type RegisterRoomMutationVariables = Exact<{
  wardId: number;
  input: RoomInput;
}>;


export type RegisterRoomMutation = { registerRoom: { id: number } };

export type ChangeRoomMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: RoomInput;
}>;


export type ChangeRoomMutation = { changeRoom: { id: number } };

export type EndRoomMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndRoomMutation = { endRoom: { id: number } };

export type AllDepartmentsQueryVariables = Exact<{ [key: string]: never; }>;


export type AllDepartmentsQuery = { departments: Array<{ id: number, name: string, validFrom: string | null, validTo: string | null }> };

export type RegisterDepartmentMutationVariables = Exact<{
  input: DepartmentInput;
}>;


export type RegisterDepartmentMutation = { registerDepartment: { id: number } };

export type ChangeDepartmentMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: DepartmentInput;
}>;


export type ChangeDepartmentMutation = { changeDepartment: { id: number } };

export type EndDepartmentMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndDepartmentMutation = { endDepartment: { id: number } };

export type ImportDepartmentsMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportDepartmentsMutation = { importDepartments: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type AllVisitPurposesQueryVariables = Exact<{ [key: string]: never; }>;


export type AllVisitPurposesQuery = { visitPurposes: Array<{ id: number, name: string, sortOrder: number, validFrom: string | null, validTo: string | null }> };

export type RegisterVisitPurposeMutationVariables = Exact<{
  input: VisitPurposeInput;
}>;


export type RegisterVisitPurposeMutation = { registerVisitPurpose: { id: number } };

export type ChangeVisitPurposeMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: VisitPurposeInput;
}>;


export type ChangeVisitPurposeMutation = { changeVisitPurpose: { id: number } };

export type EndVisitPurposeMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndVisitPurposeMutation = { endVisitPurpose: { id: number } };

export type ImportVisitPurposesMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportVisitPurposesMutation = { importVisitPurposes: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type AllPaymentMethodsQueryVariables = Exact<{ [key: string]: never; }>;


export type AllPaymentMethodsQuery = { paymentMethods: Array<{ id: number, name: string, sortOrder: number, isDefaultOutpatient: boolean, isDefaultInpatient: boolean, validFrom: string | null, validTo: string | null }> };

export type RegisterPaymentMethodMutationVariables = Exact<{
  input: PaymentMethodInput;
}>;


export type RegisterPaymentMethodMutation = { registerPaymentMethod: { id: number } };

export type ChangePaymentMethodMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: PaymentMethodInput;
}>;


export type ChangePaymentMethodMutation = { changePaymentMethod: { id: number } };

export type EndPaymentMethodMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndPaymentMethodMutation = { endPaymentMethod: { id: number } };

export type ImportPaymentMethodsMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportPaymentMethodsMutation = { importPaymentMethods: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type AllNonInsuredServicesQueryVariables = Exact<{ [key: string]: never; }>;


export type AllNonInsuredServicesQuery = { nonInsuredServices: Array<{ id: number, name: string, category: string | null, selectiveKind: "評価療養" | "患者申出療養" | "選定療養" | "一部保険外療養" | null, needsConsent: boolean, isPosted: boolean, priceWithTax: string, taxRate: number, validFrom: string | null, validTo: string | null }> };

export type RegisterNonInsuredServiceMutationVariables = Exact<{
  input: NonInsuredServiceInput;
}>;


export type RegisterNonInsuredServiceMutation = { registerNonInsuredService: { id: number } };

export type ChangeNonInsuredServiceMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: NonInsuredServiceInput;
}>;


export type ChangeNonInsuredServiceMutation = { changeNonInsuredService: { id: number } };

export type EndNonInsuredServiceMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndNonInsuredServiceMutation = { endNonInsuredService: { id: number } };

export type ImportNonInsuredServicesMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportNonInsuredServicesMutation = { importNonInsuredServices: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type AllDosageUsagesQueryVariables = Exact<{ [key: string]: never; }>;


export type AllDosageUsagesQuery = { dosageUsages: Array<{ id: number, name: string, isAsNeeded: boolean, validFrom: string | null, validTo: string | null }> };

export type RegisterDosageUsageMutationVariables = Exact<{
  input: DosageUsageInput;
}>;


export type RegisterDosageUsageMutation = { registerDosageUsage: { id: number } };

export type ChangeDosageUsageMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: DosageUsageInput;
}>;


export type ChangeDosageUsageMutation = { changeDosageUsage: { id: number } };

export type EndDosageUsageMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndDosageUsageMutation = { endDosageUsage: { id: number } };

export type ImportDosageUsagesMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportDosageUsagesMutation = { importDosageUsages: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type AllLabTestsQueryVariables = Exact<{ [key: string]: never; }>;


export type AllLabTestsQuery = { labTests: Array<{ id: number, name: string, formalName: string | null, kana: string | null, jlac10Code: string | null, testCode: string | null, parentTestId: number | null, medicalProcedureMasterId: number | null, isOrderable: boolean, isClaimable: boolean, isExternal: boolean, laboratoryName: string | null, resultCategory: string | null, sortOrder: number | null, unit: string | null, decimalPlaces: number | null, maleLowerLimit: string | null, maleUpperLimit: string | null, femaleLowerLimit: string | null, femaleUpperLimit: string | null, validFrom: string | null, validTo: string | null }> };

export type RegisterLabTestMutationVariables = Exact<{
  input: LabTestInput;
}>;


export type RegisterLabTestMutation = { registerLabTest: { id: number } };

export type ChangeLabTestMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: LabTestInput;
}>;


export type ChangeLabTestMutation = { changeLabTest: { id: number } };

export type EndLabTestMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndLabTestMutation = { endLabTest: { id: number } };

export type AllLabTestGroupsQueryVariables = Exact<{ [key: string]: never; }>;


export type AllLabTestGroupsQuery = { labTestGroups: Array<{ group: { id: number, name: string }, labTests: Array<{ id: number, name: string }> }> };

export type RegisterLabTestGroupMutationVariables = Exact<{
  name: string;
  labTestIds: Array<number> | number;
}>;


export type RegisterLabTestGroupMutation = { registerLabTestGroup: { group: { id: number } } };

export type UpdateLabTestGroupMutationVariables = Exact<{
  id: number;
  name: string;
  labTestIds: Array<number> | number;
}>;


export type UpdateLabTestGroupMutation = { updateLabTestGroup: { group: { id: number } } };

export type AdoptedMedicinesQueryVariables = Exact<{ [key: string]: never; }>;


export type AdoptedMedicinesQuery = { facilityMedicines: Array<{ isUsable: boolean, facilityMedicine: { id: number, name: string, kana: string | null, searchKeyword: string | null, dosageForms: string, unit: string, bloodKind: "赤血球・全血" | "血小板" | "血漿" | null, bloodUnitsPerBag: number | null, bloodVolumeMl: number | null, bloodSourceVolumeMl: number | null, validFrom: string | null, validTo: string | null }, medicine: { code: string, name: string, price: string, unit: string } }> };

export type RegisterFacilityMedicineMutationVariables = Exact<{
  input: FacilityMedicineInput;
}>;


export type RegisterFacilityMedicineMutation = { registerFacilityMedicine: { id: number } };

export type ChangeFacilityMedicineMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: FacilityMedicineInput;
}>;


export type ChangeFacilityMedicineMutation = { changeFacilityMedicine: { id: number } };

export type EndFacilityMedicineMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndFacilityMedicineMutation = { endFacilityMedicine: { id: number } };

export type ImportFacilityMedicinesMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportFacilityMedicinesMutation = { importFacilityMedicines: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type PreviewNationalMastersQueryVariables = Exact<{
  files: NationalMasterFilesInput;
}>;


export type PreviewNationalMastersQuery = { previewNationalMasters: { problems: Array<string>, differences: Array<{ master: string, code: string, change: string, before: string | null, after: string | null }> } };

export type ImportNationalMastersMutationVariables = Exact<{
  files: NationalMasterFilesInput;
}>;


export type ImportNationalMastersMutation = { importNationalMasters: { id: number } };

export type ImportDpcMastersMutationVariables = Exact<{
  files: DpcFilesInput;
}>;


export type ImportDpcMastersMutation = { importDpcMasters: { classifications: number, definitions: number, codingChecks: number } };

export type ProcedureNamesQueryVariables = Exact<{
  ids: Array<number> | number;
}>;


export type ProcedureNamesQuery = { medicalProcedures: Array<{ id: number, code: string, name: string }> };

export type MedicineNamesQueryVariables = Exact<{
  ids: Array<number> | number;
}>;


export type MedicineNamesQuery = { medicines: Array<{ id: number, code: string, name: string }> };

export type CommentNamesQueryVariables = Exact<{
  ids: Array<number> | number;
}>;


export type CommentNamesQuery = { comments: Array<{ id: number, code: string, name: string }> };

export type VerifyRevisionQueryVariables = Exact<{
  id: number;
  examples: Array<OfficialExampleInput> | OfficialExampleInput;
}>;


export type VerifyRevisionQuery = { verifyRevision: { examples: number, differences: Array<{ source: string, item: string, expected: string, actual: string | null, basis: string }> } };

export type ConfirmRevisionMutationVariables = Exact<{
  id: number;
  examples: Array<OfficialExampleInput> | OfficialExampleInput;
}>;


export type ConfirmRevisionMutation = { confirmRevision: { revision: { id: number } } };

export type AccountingsToRecalculateQueryVariables = Exact<{
  id: number;
}>;


export type AccountingsToRecalculateQuery = { accountingsToRecalculate: Array<{ sessionAccountingId: number | null, costCalendarId: number | null, serviceDate: string | null, yearMonth: string | null }> };

export type HospitalCoefficientQueryVariables = Exact<{
  on: string;
}>;


export type HospitalCoefficientQuery = { dpcHospitalCoefficient: { total: string, coefficient: { basic: string, function1: string, function2: string, emergency: string, transition: string, effectiveFrom: string, effectiveTo: string | null } } | null };

export type RegisterDpcHospitalCoefficientMutationVariables = Exact<{
  effectiveFrom: string;
  input: CoefficientInput;
}>;


export type RegisterDpcHospitalCoefficientMutation = { registerDpcHospitalCoefficient: { total: string } };

export type AllOrderCostRulesQueryVariables = Exact<{
  revisionId: number;
}>;


export type AllOrderCostRulesQuery = { orderCostRules: Array<{ id: number, orderKind: "照射" | "輸血" | "リハビリ", requirement: string, role: "透視診断" | "写真診断" | "撮影" | "造影剤注入手技" | "造影剤使用加算" | "年齢の加算" | "電子画像管理加算" | "コンピューター断層診断" | "輸血料" | "リハビリの加算" | "起算日のコメント" | "状態のコメント", quantityBasis: "1回" | "枚数" | "輸血量の最初の200mL" | "輸血量の残り" | "単位数", medicalProcedureMasterId: number | null, commentMasterId: number | null, source: string }> };

export type OrderCostConditionsQueryVariables = Exact<{
  kind: "照射" | "輸血" | "リハビリ";
}>;


export type OrderCostConditionsQuery = { orderCostConditions: Array<{ name: string, values: Array<string> }> };

export type RegisterOrderCostRuleMutationVariables = Exact<{
  input: OrderCostRuleInput;
}>;


export type RegisterOrderCostRuleMutation = { registerOrderCostRule: { id: number } };

export type UpdateOrderCostRuleMutationVariables = Exact<{
  id: number;
  input: OrderCostRuleInput;
}>;


export type UpdateOrderCostRuleMutation = { updateOrderCostRule: { id: number } };

export type DeleteOrderCostRuleMutationVariables = Exact<{
  id: number;
}>;


export type DeleteOrderCostRuleMutation = { deleteOrderCostRule: boolean };

export type AllMealItemsQueryVariables = Exact<{ [key: string]: never; }>;


export type AllMealItemsQuery = { mealItems: Array<{ id: number, category: "治療食" | "主食" | "副食" | "経管食" | "飲料", name: string, isNone: boolean, isSpecialDiet: boolean, displayOrder: number, validFrom: string | null, validTo: string | null }> };

export type RegisterMealItemMutationVariables = Exact<{
  input: MealItemInput;
}>;


export type RegisterMealItemMutation = { registerMealItem: { id: number } };

export type UpdateMealItemMutationVariables = Exact<{
  id: number;
  input: MealItemChangeInput;
}>;


export type UpdateMealItemMutation = { updateMealItem: { id: number } };

export type EndMealItemMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndMealItemMutation = { endMealItem: { id: number } };

export type ImportMealItemsMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportMealItemsMutation = { importMealItems: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type AllImagingDevicesQueryVariables = Exact<{ [key: string]: never; }>;


export type AllImagingDevicesQuery = { imagingDevices: Array<{ id: number, name: string, method: "単純撮影" | "特殊撮影" | "造影剤使用撮影" | "乳房撮影" | "透視" | "CT" | "MRI", performance: string | null, facilityNotation: string | null, isDigital: boolean, displayOrder: number, validFrom: string | null, validTo: string | null }> };

export type RegisterImagingDeviceMutationVariables = Exact<{
  input: ImagingDeviceInput;
}>;


export type RegisterImagingDeviceMutation = { registerImagingDevice: { id: number } };

export type ChangeImagingDeviceMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: ImagingDeviceInput;
}>;


export type ChangeImagingDeviceMutation = { changeImagingDevice: { id: number } };

export type EndImagingDeviceMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndImagingDeviceMutation = { endImagingDevice: { id: number } };

export type ImportImagingDevicesMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportImagingDevicesMutation = { importImagingDevices: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type ImagingPerformancesQueryVariables = Exact<{
  method: "単純撮影" | "特殊撮影" | "造影剤使用撮影" | "乳房撮影" | "透視" | "CT" | "MRI";
}>;


export type ImagingPerformancesQuery = { imagingPerformances: Array<string> };

export type AllImagingOptionsQueryVariables = Exact<{ [key: string]: never; }>;


export type AllImagingOptionsQuery = { imagingOptions: Array<{ id: number, kind: "部位" | "方向" | "条件", method: "単純撮影" | "特殊撮影" | "造影剤使用撮影" | "乳房撮影" | "透視" | "CT" | "MRI" | null, name: string, diagnosisClass: "頭部・胸部・腹部・脊椎" | "その他" | null, partGroup: string | null, hasLaterality: boolean, displayOrder: number, validFrom: string | null, validTo: string | null }> };

export type RegisterImagingOptionMutationVariables = Exact<{
  input: ImagingOptionInput;
}>;


export type RegisterImagingOptionMutation = { registerImagingOption: { id: number } };

export type ChangeImagingOptionMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: ImagingOptionInput;
}>;


export type ChangeImagingOptionMutation = { changeImagingOption: { id: number } };

export type EndImagingOptionMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndImagingOptionMutation = { endImagingOption: { id: number } };

export type ImportImagingOptionsMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportImagingOptionsMutation = { importImagingOptions: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type AllPublicSubsidiesQueryVariables = Exact<{ [key: string]: never; }>;


export type AllPublicSubsidiesQuery = { publicSubsidies: Array<{ subsidy: { id: number, lawNumber: string | null, name: string, issuer: string, regionCode: string | null, appliesToOutpatient: boolean, appliesToInpatient: boolean, mealSubsidy: "有" | "無" | "半額", isCeilingManaged: boolean, isRefundLater: boolean, showsOnReceipt: boolean, validFrom: string, validTo: string | null }, burdenRules: Array<{ scope: "外来" | "入院" | "入外通算", incomeCategory: string | null, calculationType: "負担なし" | "月上限" | "日上限" | "初診時のみ" | "月初回のみ" | "定率と上限" | "医療費の分数", burdenRate: number | null, burdenNumerator: number | null, burdenDenominator: number | null, timeCondition: "常に" | "時間内のみ" | "時間外のみ", counterRounding: "10円未満四捨五入" | "1円未満四捨五入" | "なし", claimRounding: "10円未満四捨五入" | "1円未満四捨五入" | "なし", dailyLimit: string | null, monthlyLimit: string | null, monthlyDaysLimit: number | null, benefitLimit: string | null }> }> };

export type RegisterPublicSubsidyMutationVariables = Exact<{
  input: PublicSubsidyInput;
}>;


export type RegisterPublicSubsidyMutation = { registerPublicSubsidy: { subsidy: { id: number } } };

export type RevisePublicSubsidyMutationVariables = Exact<{
  id: number;
  input: PublicSubsidyInput;
}>;


export type RevisePublicSubsidyMutation = { revisePublicSubsidy: { subsidy: { id: number } } };

export type DocumentTypeSettingsQueryVariables = Exact<{ [key: string]: never; }>;


export type DocumentTypeSettingsQuery = { clinicalDocumentTypes: Array<{ id: number, name: string, isFixed: boolean, sortOrder: number }> };

export type AddClinicalDocumentTypeMutationVariables = Exact<{
  name: string;
  sortOrder: number;
}>;


export type AddClinicalDocumentTypeMutation = { addClinicalDocumentType: { id: number } };

export type UpdateClinicalDocumentTypeMutationVariables = Exact<{
  id: number;
  name: string;
  sortOrder: number;
}>;


export type UpdateClinicalDocumentTypeMutation = { updateClinicalDocumentType: { id: number } };

export type DeleteClinicalDocumentTypeMutationVariables = Exact<{
  id: number;
}>;


export type DeleteClinicalDocumentTypeMutation = { deleteClinicalDocumentType: boolean };

export type AllMeasurementCategoriesQueryVariables = Exact<{ [key: string]: never; }>;


export type AllMeasurementCategoriesQuery = { measurementCategories: Array<{ category: { id: number, name: string, sortOrder: number }, items: Array<{ item: { id: number, name: string, section: string | null, description: string | null, inputType: "文字" | "数字" | "日付" | "日時" | "時刻" | "単一選択" | "複数選択" | "ファイル" | "合計", unit: string | null, decimalPlaces: number | null, aggregateMethod: "合計" | "平均" | "最大" | "最小" | null, isRequired: boolean, isVisibleByDefault: boolean, abolishedOn: string | null }, options: Array<{ label: string, score: number | null }>, normalRanges: Array<{ ageGroup: "成人" | "学童" | "幼児" | "乳児", lowerLimit: string | null, upperLimit: string | null }> }> }> };

export type RegisterMeasurementCategoryMutationVariables = Exact<{
  name: string;
  sortOrder: number;
}>;


export type RegisterMeasurementCategoryMutation = { registerMeasurementCategory: { id: number } };

export type RegisterMeasurementItemMutationVariables = Exact<{
  categoryId: number;
  input: MeasurementItemInput;
}>;


export type RegisterMeasurementItemMutation = { registerMeasurementItem: { id: number } };

export type UpdateMeasurementItemMutationVariables = Exact<{
  id: number;
  input: MeasurementItemChangeInput;
}>;


export type UpdateMeasurementItemMutation = { updateMeasurementItem: { id: number } };

export type AbolishMeasurementItemMutationVariables = Exact<{
  id: number;
}>;


export type AbolishMeasurementItemMutation = { abolishMeasurementItem: { id: number } };

export type ChangeNormalRangesMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  ranges: Array<NormalRangeInput> | NormalRangeInput;
}>;


export type ChangeNormalRangesMutation = { changeNormalRanges: Array<{ id: number }> };

export type NursingProblemSettingsQueryVariables = Exact<{ [key: string]: never; }>;


export type NursingProblemSettingsQuery = { nursingProblems: Array<{ id: number, largeItem: string, middleItem: string | null, smallItem: string | null, template: string | null }> };

export type RegisterNursingProblemMutationVariables = Exact<{
  input: NursingProblemInput;
}>;


export type RegisterNursingProblemMutation = { registerNursingProblem: { id: number } };

export type UpdateNursingProblemMutationVariables = Exact<{
  id: number;
  input: NursingProblemInput;
}>;


export type UpdateNursingProblemMutation = { updateNursingProblem: { id: number } };

export type RemoveNursingProblemMutationVariables = Exact<{
  id: number;
}>;


export type RemoveNursingProblemMutation = { removeNursingProblem: boolean };

export type ImportNursingProblemsMutationVariables = Exact<{
  csv: string;
  isCheckOnly: boolean;
}>;


export type ImportNursingProblemsMutation = { importNursingProblems: { registered: number, rejected: Array<{ line: number, reasons: Array<string> }> } };

export type FolderSettingsQueryVariables = Exact<{ [key: string]: never; }>;


export type FolderSettingsQuery = { patientFileFolders: Array<{ id: number, name: string }> };

export type RegisterPatientFileFolderMutationVariables = Exact<{
  name: string;
}>;


export type RegisterPatientFileFolderMutation = { registerPatientFileFolder: { id: number } };

export type RenamePatientFileFolderMutationVariables = Exact<{
  id: number;
  name: string;
}>;


export type RenamePatientFileFolderMutation = { renamePatientFileFolder: { id: number } };

export type RemovePatientFileFolderMutationVariables = Exact<{
  id: number;
}>;


export type RemovePatientFileFolderMutation = { removePatientFileFolder: boolean };

export type AllFacilityCriteriaQueryVariables = Exact<{ [key: string]: never; }>;


export type AllFacilityCriteriaQuery = { facilityCriteria: Array<{ id: number, notation: string, name: string, formula: string, exclusion: string | null, periodType: "直近１月" | "直近３月" | "直近４月" | "直近６月" | "直近１年" | "前年１～１２月" | "前年度", threshold: string, comparison: "以上" | "以下" | "未満", toleranceMonths: number | null, formNumber: string | null, rounding: "切上げ" | "切捨て" | "四捨五入" | "なし", effectiveFrom: string, effectiveTo: string | null }> };

export type RegisterFacilityCriterionMutationVariables = Exact<{
  input: FacilityCriterionInput;
}>;


export type RegisterFacilityCriterionMutation = { registerFacilityCriterion: { id: number } };

export type EndFacilityCriterionMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndFacilityCriterionMutation = { endFacilityCriterion: { id: number } };

export type AllNursingNeedItemsQueryVariables = Exact<{ [key: string]: never; }>;


export type AllNursingNeedItemsQuery = { nursingNeedItems: Array<{ id: number, itemCode: string, points: number, maxDays: number | null, medicalProcedureMasterId: number | null, medicineMasterId: number | null, effectiveFrom: string }> };

export type RegisterNursingNeedItemMutationVariables = Exact<{
  input: NursingNeedItemInput;
}>;


export type RegisterNursingNeedItemMutation = { registerNursingNeedItem: { id: number } };

export type ScoreTableRevisionsQueryVariables = Exact<{ [key: string]: never; }>;


export type ScoreTableRevisionsQuery = { scoreTableRevisions: Array<{ id: number, name: string, effectiveFrom: string, status: "準備中" | "確定", confirmedAt: string | null }> };

export type RegularPrescriptionPlansQueryVariables = Exact<{ [key: string]: never; }>;


export type RegularPrescriptionPlansQuery = { regularPrescriptionPlans: Array<{ wardIds: Array<number>, schedule: { id: number, name: string, cycleDays: number, prescriptionWeekday: "月" | "火" | "水" | "木" | "金" | "土" | "日", deadlineDaysBefore: number, deadlineTime: string, appliedFrom: string }, dates: Array<{ id: number, prescriptionDate: string, deadlineAt: string, isModified: boolean }> }> };

export type RegisterRegularPrescriptionScheduleMutationVariables = Exact<{
  input: RegularPrescriptionScheduleInput;
}>;


export type RegisterRegularPrescriptionScheduleMutation = { registerRegularPrescriptionSchedule: { schedule: { id: number } } };

export type AddRegularPrescriptionDateMutationVariables = Exact<{
  scheduleId: number;
  date: string;
  deadlineAt?: string | null | undefined;
}>;


export type AddRegularPrescriptionDateMutation = { addRegularPrescriptionDate: { id: number } };

export type ChangeRegularPrescriptionDateMutationVariables = Exact<{
  id: number;
  date: string;
  deadlineAt?: string | null | undefined;
}>;


export type ChangeRegularPrescriptionDateMutation = { changeRegularPrescriptionDate: { id: number } };

export type RemoveRegularPrescriptionDateMutationVariables = Exact<{
  id: number;
}>;


export type RemoveRegularPrescriptionDateMutation = { removeRegularPrescriptionDate: boolean };

export type AllOrderSetsQueryVariables = Exact<{
  on: string;
}>;


export type AllOrderSetsQuery = { orderSets: Array<{ orderSet: { id: number, name: string, kind: "外来診療録" | "入院オーダー" | "会計" | "会計依頼", accountingScope: "外来のみ" | "入院のみ" | "入外共通" | null, orderSetFolderId: number | null, validFrom: string | null, validTo: string | null }, items: Array<{ itemKind: "記録" | "オーダー" | "算定項目" | "傷病名", displayName: string, content: string }> }>, facilityMedicines: Array<{ facilityMedicine: { id: number }, medicine: { code: string } }>, orderSetsWithAbolishedCodes: Array<{ codes: Array<string>, orderSet: { id: number } }>, orderSetFolders: Array<{ id: number, name: string }> };

export type OrderSetContentQueryVariables = Exact<{
  id: number;
  on: string;
}>;


export type OrderSetContentQuery = { expandOrderSet: { items: Array<{ itemKind: "記録" | "オーダー" | "算定項目" | "傷病名", content: string, displayName: string, unusableCodes: Array<string> }> } };

export type RegisterOrderSetMutationVariables = Exact<{
  input: OrderSetInput;
}>;


export type RegisterOrderSetMutation = { registerOrderSet: { orderSet: { id: number } } };

export type ChangeOrderSetMutationVariables = Exact<{
  id: number;
  effectiveFrom: string;
  input: OrderSetInput;
}>;


export type ChangeOrderSetMutation = { changeOrderSet: { orderSet: { id: number } } };

export type UpdateOrderSetMutationVariables = Exact<{
  id: number;
  input: OrderSetInput;
}>;


export type UpdateOrderSetMutation = { updateOrderSet: { orderSet: { id: number } } };

export type EndOrderSetMutationVariables = Exact<{
  id: number;
  lastDay: string;
}>;


export type EndOrderSetMutation = { endOrderSet: { id: number } };

export type RegisterOrderSetFolderMutationVariables = Exact<{
  name: string;
}>;


export type RegisterOrderSetFolderMutation = { registerOrderSetFolder: { id: number } };

export type AllRecordTemplatesQueryVariables = Exact<{ [key: string]: never; }>;


export type AllRecordTemplatesQuery = { recordTemplates: Array<{ id: number, name: string, clinicalDocumentTypeId: number, content: string }>, clinicalDocumentTypes: Array<{ id: number, name: string }> };

export type RegisterRecordTemplateMutationVariables = Exact<{
  input: RecordTemplateInput;
}>;


export type RegisterRecordTemplateMutation = { registerRecordTemplate: { id: number } };

export type UpdateRecordTemplateMutationVariables = Exact<{
  id: number;
  input: RecordTemplateInput;
}>;


export type UpdateRecordTemplateMutation = { updateRecordTemplate: { id: number } };

export type RemoveRecordTemplateMutationVariables = Exact<{
  id: number;
}>;


export type RemoveRecordTemplateMutation = { removeRecordTemplate: boolean };

export type StaffSettingsQueryVariables = Exact<{ [key: string]: never; }>;


export type StaffSettingsQuery = { doctorOccupations: Array<string>, otherOccupations: Array<string>, staffMembers: Array<{ permissions: Array<"職員の招待" | "定期処方締切の設定" | "マスター編集">, staff: { id: number, name: string, kana: string | null, email: string, role: "医師" | "職員", occupation: string | null, departmentId: number | null, narcoticLicenseNumber: string | null, joinedOn: string | null, retiredOn: string | null } }> };

export type InviteStaffMutationVariables = Exact<{
  input: StaffInput;
}>;


export type InviteStaffMutation = { inviteStaff: { id: number } };

export type UpdateStaffMutationVariables = Exact<{
  id: number;
  input: StaffChangeInput;
}>;


export type UpdateStaffMutation = { updateStaff: { id: number } };

export type DeleteStaffAccountMutationVariables = Exact<{
  id: number;
}>;


export type DeleteStaffAccountMutation = { deleteStaffAccount: { id: number } };

export type GrantPermissionMutationVariables = Exact<{
  id: number;
  permission: "職員の招待" | "定期処方締切の設定" | "マスター編集";
}>;


export type GrantPermissionMutation = { grantPermission: { permissions: Array<"職員の招待" | "定期処方締切の設定" | "マスター編集"> } };

export type RevokePermissionMutationVariables = Exact<{
  id: number;
  permission: "職員の招待" | "定期処方締切の設定" | "マスター編集";
}>;


export type RevokePermissionMutation = { revokePermission: { permissions: Array<"職員の招待" | "定期処方締切の設定" | "マスター編集"> } };

export type SetSimulatedQualificationSystemMutationVariables = Exact<{
  isAvailable: boolean;
}>;


export type SetSimulatedQualificationSystemMutation = { setSimulatedQualificationSystem: boolean };

export type SetSimulatedPaymentMachineMutationVariables = Exact<{
  isAvailable: boolean;
}>;


export type SetSimulatedPaymentMachineMutation = { setSimulatedPaymentMachine: boolean };

export type SimulatorStatusQueryVariables = Exact<{ [key: string]: never; }>;


export type SimulatorStatusQuery = { simulatorStatus: { claimRejection: string | null, isPaymentMachineAvailable: boolean, isPrescriptionServiceAvailable: boolean, isQualificationSystemAvailable: boolean } };

export type SetSimulatedPrescriptionServiceMutationVariables = Exact<{
  isAvailable: boolean;
}>;


export type SetSimulatedPrescriptionServiceMutation = { setSimulatedPrescriptionService: boolean };

export type SetSimulatedClaimRejectionMutationVariables = Exact<{
  reason?: string | null | undefined;
}>;


export type SetSimulatedClaimRejectionMutation = { setSimulatedClaimRejection: { claimRejection: string | null } };

export type AcceptedClaimFilesQueryVariables = Exact<{
  claimMonth: string;
}>;


export type AcceptedClaimFilesQuery = { claimFiles: Array<{ file: { id: number, payer: "社会保険" | "国民健康保険" | "労災", fileName: string, status: "作成中" | "作成済" | "失敗" | "提出済" | "受理" | "差戻し", receiptCount: number } }> };

export type ReturnSimulatedReceiptsMutationVariables = Exact<{
  claimFileId: number;
  claims: Array<SimulatedReturnInput> | SimulatedReturnInput;
}>;


export type ReturnSimulatedReceiptsMutation = { returnSimulatedReceipts: { fileName: string } };

export type IssueSimulatedNoticeMutationVariables = Exact<{
  claimFileId: number;
  kind: "受付処理結果" | "増減点連絡書" | "資格確認結果連絡書" | "枝番特定結果" | "支払通知";
  changes: Array<SimulatedReviewInput> | SimulatedReviewInput;
  paidAmount?: string | null | undefined;
}>;


export type IssueSimulatedNoticeMutation = { issueSimulatedNotice: { fileName: string } };

export type PlanHospitalizationMutationVariables = Exact<{
  patientId: number;
  input: HospitalizationInput;
}>;


export type PlanHospitalizationMutation = { planHospitalization: { hospitalization: { id: number } } };

export type UpdateHospitalizationMutationVariables = Exact<{
  id: number;
  input: HospitalizationInput;
}>;


export type UpdateHospitalizationMutation = { updateHospitalization: { hospitalization: { id: number } } };

export type OtherStaysQueryVariables = Exact<{
  patientId: number;
}>;


export type OtherStaysQuery = { hospitalizations: Array<{ hospitalization: { id: number, status: "入院予定" | "入院中" | "退院予定" | "退院済" } }> };

export type BedChoicesQueryVariables = Exact<{
  on: string;
}>;


export type BedChoicesQuery = { availableWards: Array<{ ward: { id: number, name: string }, rooms: Array<{ id: number, name: string, bedCount: number, roomCharge: string | null }> }>, wardStatus: { wards: Array<{ rooms: Array<{ room: { id: number, bedCount: number }, patients: Array<{ hospitalizationId: number, bedPosition: number | null }> }> }> } };

export type AssessNursingNeedMutationVariables = Exact<{
  id: number;
  date: string;
  input: NursingNeedBInput;
}>;


export type AssessNursingNeedMutation = { assessNursingNeed: { state: "未評価" | "評価済" | "引き継ぎ" | "対象外" } };

export type ExcludeFromNursingNeedMutationVariables = Exact<{
  id: number;
  date: string;
  reason: "15歳未満" | "産科" | "短期滞在手術" | "その他";
}>;


export type ExcludeFromNursingNeedMutation = { excludeFromNursingNeed: { state: "未評価" | "評価済" | "引き継ぎ" | "対象外" } };

export type NursingNeedsQueryVariables = Exact<{
  wardId: number;
  date: string;
  monthStart: string;
}>;


export type NursingNeedsQuery = { nursingNeeds: Array<{ hospitalizationId: number, dayNumber: number, isAssessmentDay: boolean, isAlwaysExcluded: boolean, state: "未評価" | "評価済" | "引き継ぎ" | "対象外", excludedReason: "15歳未満" | "産科" | "短期滞在手術" | "その他" | null, aPoints: number, bPoints: number, cPoints: number, items: Array<string>, bDetail: string | null, bAssessedOn: string | null, meetsStandard: boolean, patient: { patientNumber: string, name: string } }>, nursingNeedSummary: { nursingNeedType: "Ⅰ" | "Ⅱ" | null, matchingDays: number, assessedDays: number, ratio: string, ambulanceCoefficient: string | null, index: string | null, unassessedDays: number } };

export type PrintPatientLabelMutationVariables = Exact<{
  kind: "注射ラベル" | "リストバンド" | "ベッドネーム";
  patientId: number;
}>;


export type PrintPatientLabelMutation = { printLabels: Array<{ kind: "注射ラベル" | "リストバンド" | "ベッドネーム", label: { code: string } | null, patient: { patientNumber: string, name: string, kana: string, birthDate: string | null, sex: "男" | "女" | "不明" }, stay: { ward: { name: string } | null, room: { name: string, bedCount: number } | null, location: { bedPosition: number | null } | null, department: { name: string } | null, doctor: { name: string } | null } | null }> };

export type SaveWardPlanMutationVariables = Exact<{
  wardId: number;
  version: number;
  input: WardPlanInput;
}>;


export type SaveWardPlanMutation = { saveWardPlan: { version: number } };

export type DeleteWardPlanMutationVariables = Exact<{
  wardId: number;
  version: number;
}>;


export type DeleteWardPlanMutation = { deleteWardPlan: boolean };

export type WardPlanQueryVariables = Exact<{
  wardId: number;
  on: string;
}>;


export type WardPlanQuery = { wardPlan: { columns: number, rows: number, version: number, items: Array<{ kind: "病室" | "ナースステーション" | "その他", roomId: number | null, label: string | null, x: number, y: number, width: number, height: number }> } | null };

export type RoomConsentsQueryVariables = Exact<{
  patientId: number;
}>;


export type RoomConsentsQuery = { uninsuredConsents: Array<{ state: "説明済" | "同意済" | "同意しない" | "無効", consent: { roomId: number | null } }> };

export type UpdateRoomMemoMutationVariables = Exact<{
  roomId: number;
  memo?: string | null | undefined;
}>;


export type UpdateRoomMemoMutation = { updateRoomMemo: { id: number } };

export type PlanTransferMutationVariables = Exact<{
  id: number;
  input: TransferInput;
}>;


export type PlanTransferMutation = { planTransfer: { id: number } };

export type PlanDepartmentChangeMutationVariables = Exact<{
  id: number;
  input: DepartmentChangeInput;
}>;


export type PlanDepartmentChangeMutation = { planDepartmentChange: { id: number } };

export type PlanDischargeMutationVariables = Exact<{
  id: number;
  plannedOn: string;
  plannedAt?: string | null | undefined;
}>;


export type PlanDischargeMutation = { planDischarge: { dayNumber: number | null } };

export type CompleteAdmissionMutationVariables = Exact<{
  id: number;
  admittedAt?: string | null | undefined;
}>;


export type CompleteAdmissionMutation = { completeAdmission: { dayNumber: number | null } };

export type CompleteDischargeMutationVariables = Exact<{
  id: number;
  dischargedAt?: string | null | undefined;
  destination: string;
}>;


export type CompleteDischargeMutation = { completeDischarge: { dayNumber: number | null } };

export type RegisterOutsideVisitMutationVariables = Exact<{
  id: number;
  input: OutsideVisitInput;
}>;


export type RegisterOutsideVisitMutation = { registerOutsideVisit: { explanation: string } };

export type UpdateOutsideVisitMutationVariables = Exact<{
  id: number;
  input: OutsideVisitInput;
}>;


export type UpdateOutsideVisitMutation = { updateOutsideVisit: { explanation: string } };

export type RemoveOutsideVisitMutationVariables = Exact<{
  id: number;
}>;


export type RemoveOutsideVisitMutation = { removeOutsideVisit: boolean };

export type PrepareOutsideVisitQueryVariables = Exact<{
  id: number;
  visitedOn: string;
  claim: OutsideClaimInput;
}>;


export type PrepareOutsideVisitQuery = { prepareOutsideVisit: { deductionPercent: number, settlement: "他院が請求" | "当院が請求し合議", ward: { isDpc: boolean }, referralLetters: Array<{ id: number, title: string, storageKey: string }> } };

export type CancelHospitalizationMutationVariables = Exact<{
  id: number;
}>;


export type CancelHospitalizationMutation = { cancelHospitalization: boolean };

export type CancelDischargeMutationVariables = Exact<{
  id: number;
}>;


export type CancelDischargeMutation = { cancelDischarge: { dayNumber: number | null } };

export type CompleteTransferMutationVariables = Exact<{
  id: number;
  actual?: TransferInput | null | undefined;
}>;


export type CompleteTransferMutation = { completeTransfer: { dayNumber: number | null } };

export type CancelTransferMutationVariables = Exact<{
  id: number;
}>;


export type CancelTransferMutation = { cancelTransfer: boolean };

export type CompleteDepartmentChangeMutationVariables = Exact<{
  id: number;
  actual?: DepartmentChangeInput | null | undefined;
}>;


export type CompleteDepartmentChangeMutation = { completeDepartmentChange: { dayNumber: number | null } };

export type CancelDepartmentChangeMutationVariables = Exact<{
  id: number;
}>;


export type CancelDepartmentChangeMutation = { cancelDepartmentChange: boolean };

export type StayQueryVariables = Exact<{
  id: number;
}>;


export type StayQuery = { hospitalization: { dayNumber: number | null, isStartDateUnverified: boolean, hospitalization: { id: number, status: "入院予定" | "入院中" | "退院予定" | "退院済", admittedOn: string | null, dischargedOn: string | null, dischargedAt: string | null, feeStartDate: string | null, dischargeDestination: string | null, admissionSource: string | null, admissionSourceName: string | null, isEmergency: boolean, isCommunityCareTarget: boolean, isOver90DaysExempt: boolean, over90DaysReason: string | null }, patient: { id: number, patientNumber: string, name: string, birthDate: string | null, sex: "男" | "女" | "不明" }, location: { bedPosition: number | null } | null, ward: { id: number, name: string } | null, room: { id: number, name: string, bedCount: number } | null, department: { id: number, name: string } | null, doctor: { id: number, name: string } | null }, movementHistory: { locations: Array<{ id: number, isCompleted: boolean, movedAt: string | null, wardId: number, roomId: number | null, bedPosition: number | null }>, departments: Array<{ id: number, isCompleted: boolean, startDate: string | null, departmentId: number, doctorId: number }> }, outsideVisits: Array<{ explanation: string, outsideVisit: { id: number, visitedOn: string, institutionName: string, institutionCode: string | null, departmentName: string, reason: string, deductionPercent: number, settlement: "他院が請求" | "当院が請求し合議", claim: { includesBundledServices: boolean, includesExpensiveScan: boolean, isSettledByAgreement: boolean } | null } }> };

export type WardTasksQueryVariables = Exact<{
  wardId: number;
  date: string;
}>;


export type WardTasksQuery = { scheduledTasks: Array<{ status: "未投与" | "予定日超過" | "実施済" | "スキップ", isOverdue: boolean, performerName: string | null, roomName: string | null, patient: { id: number, patientNumber: string, name: string }, alerts: { allergyNames: Array<string>, hasInfection: boolean }, task: { id: number, orderId: number, scheduledDate: string, scheduledTime: string | null, timing: string | null }, rp: { usageName: string | null, rp: { id: number, rpNumber: number, dosageForm: "内用" | "外用" | "注射", prescriptionType: "定期" | "臨時" | "退院時" | "外来" | null, dispensing: "院内" | "院外" | null, dosageUsageId: number | null, usageNote: string | null, isAsNeeded: boolean, days: number | null, repeatCount: number | null, intervalDays: number | null, isExcludedFromPolypharmacy: boolean, dispensingInstruction: "粉砕" | "混合" | "溶解" | "別包" | null, bodySite: string | null, excessReason: string | null, injectionTechnique: string | null, infusionRate: string | null, isSlidingScale: boolean, discontinuedFrom: string | null }, timings: Array<{ scheduledTime: string | null, timing: "起床時" | "朝" | "昼" | "夕" | "眠前" | null }>, items: Array<{ code: string, name: string, isNarcotic: boolean, item: { id: number, facilityMedicineId: number | null, equipmentMasterId: number | null, dose: string, unit: string, billingQuantity: string | null, isBroughtIn: boolean, isWardStock: boolean, genericSubstitution: "変更不可" | "患者希望" | null, noSubstitutionReason: "効能効果" | "副作用・相互作用" | "ガイドライン" | "剤形" | "在庫状況等" | null, selectedTreatmentReason: string | null, comment: string | null, isCommentPrinted: boolean }, otcSimilarJudgement: { result: "○" | "―", exemptReason: "18歳年度末まで" | "がん" | "指定難病・小児慢性" | "国の公費" | "入院時" | "検査・処置・手術" | "長期使用" | "OTCにない効能" | "妊婦・授乳婦" | null, evidence: string | null, useStartedOn: string | null } | null }> } | null, record: { performedAt: string, verifiedByBarcode: boolean, comment: string | null } | null }> };

export type PatientByWristbandQueryVariables = Exact<{
  code: string;
}>;


export type PatientByWristbandQuery = { patientByWristband: { patient: { id: number, name: string } } };

export type DischargedPatientsQueryVariables = Exact<{
  wardId?: number | null | undefined;
}>;


export type DischargedPatientsQuery = { patientList: Array<{ hospitalization: { hospitalization: { id: number, dischargedOn: string | null }, ward: { name: string } | null, room: { name: string } | null } | null, patient: { patient: { id: number, patientNumber: string, name: string, kana: string, sex: "男" | "女" | "不明" } } }> };

export type WardOverviewQueryVariables = Exact<{
  date: string;
}>;


export type WardOverviewQuery = { wardOverview: { bedCount: number, occupiedBeds: number, occupancyRate: string | null, wards: Array<{ bedCount: number, occupiedBeds: number, ward: { id: number, name: string, wardType: "一般" | "療養" | "地域包括ケア" | "回復期リハ" | "障害者施設等" | "緩和ケア" | "精神" | "その他" } }> } };

export type WardMovementFieldsFragment = { kind: "入院" | "移動" | "退院", hospitalizationId: number, plannedOn: string | null, patient: { id: number, patientNumber: string, name: string, kana: string, sex: "男" | "女" | "不明" }, fromWard: { name: string } | null, fromRoom: { name: string } | null, toWard: { name: string } | null, toRoom: { id: number, name: string } | null };

export type WardStatusQueryVariables = Exact<{
  date: string;
  wardId?: number | null | undefined;
}>;


export type WardStatusQuery = { wardStatus: { unassigned: Array<{ kind: "入院" | "移動" | "退院", hospitalizationId: number, plannedOn: string | null, patient: { id: number, patientNumber: string, name: string, kana: string, sex: "男" | "女" | "不明" }, fromWard: { name: string } | null, fromRoom: { name: string } | null, toWard: { name: string } | null, toRoom: { id: number, name: string } | null }>, arrivals: Array<{ kind: "入院" | "移動" | "退院", hospitalizationId: number, plannedOn: string | null, patient: { id: number, patientNumber: string, name: string, kana: string, sex: "男" | "女" | "不明" }, fromWard: { name: string } | null, fromRoom: { name: string } | null, toWard: { name: string } | null, toRoom: { id: number, name: string } | null }>, departures: Array<{ kind: "入院" | "移動" | "退院", hospitalizationId: number, plannedOn: string | null, patient: { id: number, patientNumber: string, name: string, kana: string, sex: "男" | "女" | "不明" }, fromWard: { name: string } | null, fromRoom: { name: string } | null, toWard: { name: string } | null, toRoom: { id: number, name: string } | null }>, wards: Array<{ occupancy: { ward: { id: number, name: string } }, rooms: Array<{ occupiedBeds: number, sex: "男" | "女" | "混" | "不明" | null, room: { id: number, name: string, wardId: number, bedCount: number, roomCharge: string | null, memo: string | null }, patients: Array<{ hospitalizationId: number, bedPosition: number | null, dayNumber: number, plannedDischargeOn: string | null, daysUntilDischarge: number | null, patient: { id: number, patientNumber: string, name: string, kana: string, birthDate: string | null, sex: "男" | "女" | "不明" }, alerts: { allergyNames: Array<string>, hasInfection: boolean }, department: { name: string } | null, doctor: { id: number, name: string } | null }> }> }> } };

export type WardWorkQueryVariables = Exact<{
  wardId: number;
  date: string;
  needsAssessment: boolean;
}>;


export type WardWorkQuery = { scheduledTasks: Array<{ status: "未投与" | "予定日超過" | "実施済" | "スキップ", rp: { usageName: string | null } | null }>, nursingNeeds?: Array<{ state: "未評価" | "評価済" | "引き継ぎ" | "対象外" }> };

export type VitalsCategoryQueryVariables = Exact<{ [key: string]: never; }>;


export type VitalsCategoryQuery = { measurementCategories: Array<{ category: { id: number, name: string, isStandard: boolean } }> };

export type WardMeasurementSheetsQueryVariables = Exact<{
  wardId: number;
  categoryId: number;
}>;


export type WardMeasurementSheetsQuery = { wardMeasurementSheets: Array<{ patient: { id: number, patientNumber: string, name: string }, items: Array<{ isVisible: boolean, item: { id: number, name: string, unit: string | null, inputType: "文字" | "数字" | "日付" | "日時" | "時刻" | "単一選択" | "複数選択" | "ファイル" | "合計", decimalPlaces: number | null }, normalRange: { lowerLimit: string | null, upperLimit: string | null } | null }> }> };

export type SaveWardMeasurementsMutationVariables = Exact<{
  categoryId: number;
  rows: Array<WardMeasurementRowInput> | WardMeasurementRowInput;
}>;


export type SaveWardMeasurementsMutation = { saveWardMeasurements: Array<{ recordedBy: string }> };

export type DoctorsQueryVariables = Exact<{ [key: string]: never; }>;


export type DoctorsQuery = { staffMembers: Array<{ staff: { id: number, name: string, role: "医師" | "職員", joinedOn: string | null, retiredOn: string | null } }> };

export type WardsQueryVariables = Exact<{ [key: string]: never; }>;


export type WardsQuery = { hospitalSettings: { wards: Array<{ ward: { id: number, name: string, validTo: string | null, isDpc: boolean }, rooms: Array<{ id: number, name: string, bedCount: number, validTo: string | null }> }> } };

export type VisitPurposesQueryVariables = Exact<{
  on?: string | null | undefined;
}>;


export type VisitPurposesQuery = { visitPurposes: Array<{ id: number, name: string }> };

export type DepartmentsQueryVariables = Exact<{
  on?: string | null | undefined;
}>;


export type DepartmentsQuery = { departments: Array<{ id: number, name: string }> };

export type MeQueryVariables = Exact<{ [key: string]: never; }>;


export type MeQuery = { home: { permissions: Array<"職員の招待" | "定期処方締切の設定" | "マスター編集">, medicalInstitution: { name: string, hintStartedOn: string | null }, staff: { id: number, name: string, role: "医師" | "職員", occupation: string | null, hpkiVerifiedAt: string | null } } };

export type StaffNamesQueryVariables = Exact<{ [key: string]: never; }>;


export type StaffNamesQuery = { staffMembers: Array<{ staff: { id: number, name: string } }> };

export class TypedDocumentString<TResult, TVariables>
  extends String
  implements DocumentTypeDecoration<TResult, TVariables>
{
  __apiType?: NonNullable<DocumentTypeDecoration<TResult, TVariables>['__apiType']>;
  private value: string;
  public __meta__?: Record<string, any> | undefined;

  constructor(value: string, __meta__?: Record<string, any> | undefined) {
    super(value);
    this.value = value;
    this.__meta__ = __meta__;
  }

  override toString(): string & DocumentTypeDecoration<TResult, TVariables> {
    return this.value;
  }
}
export const CertificateFieldsFragmentDoc = new TypedDocumentString(`
    fragment CertificateFields on AccidentCertificateView {
  doctorName
  certificate {
    id
    version
    status
    doctorId
    periodStart
    periodEnd
    treatmentStartedOn
    inpatientFrom
    inpatientTo
    inpatientDays
    outpatientFrom
    outpatientTo
    outpatientActualDays
    course
    findings
    initialConsciousness
    preExisting
    fixationKind
    fixationFrom
    fixationTo
    attendantReason
    attendantFrom
    attendantTo
    residualDisability
    outcome
    healedOn
    confirmedAt
  }
  diseases {
    patientDiseaseId
    displayName
    startedOn
  }
}
    `, {"fragmentName":"CertificateFields"}) as unknown as TypedDocumentString<CertificateFieldsFragment, unknown>;
export const FindingFieldsFragmentDoc = new TypedDocumentString(`
    fragment FindingFields on ResidualDisabilityFinding {
  kind
  site
  movement
  passiveRight
  passiveLeft
  activeRight
  activeLeft
  description
}
    `, {"fragmentName":"FindingFields"}) as unknown as TypedDocumentString<FindingFieldsFragment, unknown>;
export const ResidualCertificateFieldsFragmentDoc = new TypedDocumentString(`
    fragment ResidualCertificateFields on ResidualCertificateView {
  doctorName
  needsRevision
  certificate {
    id
    version
    status
    symptomFixedOn
    occupation
    diseaseNames
    inpatientDays
    outpatientActualDays
    preExisting
    subjectiveSymptoms
    objectiveFindings
    prospect
    confirmedAt
    handedOn
    handedTo
  }
  findings {
    ...FindingFields
  }
}
    fragment FindingFields on ResidualDisabilityFinding {
  kind
  site
  movement
  passiveRight
  passiveLeft
  activeRight
  activeLeft
  description
}`, {"fragmentName":"ResidualCertificateFields"}) as unknown as TypedDocumentString<ResidualCertificateFieldsFragment, unknown>;
export const TrafficAccidentFieldsFragmentDoc = new TypedDocumentString(`
    fragment TrafficAccidentFields on TrafficAccidentView {
  calculatedTotal
  notices
  accident {
    id
    patientId
    status
    accidentDate
    accidentTime
    firstVisitOn
    workRelation
    situation
    counterpart
    policeReport
    place
    injuredSite
    previousInstitution
    previousFirstVisitOn
    memo
    endedOn
    endedBy
    endChangedReason
  }
  routes {
    insuranceName
    insurerName
    explainedByName
    route {
      id
      method
      startDate
      endDate
      endReason
      endNote
      correctionNote
      coveredRange
      explainedOn
      illnessReportStatus
      illnessReportOn
      copaymentPayer
      trafficAccidentInsurerId
    }
  }
  insurers {
    accidentInsurer {
      id
      autoInsurerId
      role
      claimNumber
      policyNumber
      contactPerson
      contactPhone
    }
    autoInsurer {
      name
    }
  }
  consents {
    insurerName
    documents
    consent {
      id
      trafficAccidentInsurerId
      consentedOn
      signer
      revokedOn
    }
  }
  contacts {
    insurerName
    staffName
    contact {
      id
      contactedAt
      direction
      kind
      content
    }
  }
  certificates {
    ...CertificateFields
  }
  residualCertificates {
    ...ResidualCertificateFields
  }
  deadlines {
    kind
    lastDay
    daysLeft
  }
}
    fragment CertificateFields on AccidentCertificateView {
  doctorName
  certificate {
    id
    version
    status
    doctorId
    periodStart
    periodEnd
    treatmentStartedOn
    inpatientFrom
    inpatientTo
    inpatientDays
    outpatientFrom
    outpatientTo
    outpatientActualDays
    course
    findings
    initialConsciousness
    preExisting
    fixationKind
    fixationFrom
    fixationTo
    attendantReason
    attendantFrom
    attendantTo
    residualDisability
    outcome
    healedOn
    confirmedAt
  }
  diseases {
    patientDiseaseId
    displayName
    startedOn
  }
}
fragment FindingFields on ResidualDisabilityFinding {
  kind
  site
  movement
  passiveRight
  passiveLeft
  activeRight
  activeLeft
  description
}
fragment ResidualCertificateFields on ResidualCertificateView {
  doctorName
  needsRevision
  certificate {
    id
    version
    status
    symptomFixedOn
    occupation
    diseaseNames
    inpatientDays
    outpatientActualDays
    preExisting
    subjectiveSymptoms
    objectiveFindings
    prospect
    confirmedAt
    handedOn
    handedTo
  }
  findings {
    ...FindingFields
  }
}`, {"fragmentName":"TrafficAccidentFields"}) as unknown as TypedDocumentString<TrafficAccidentFieldsFragment, unknown>;
export const AmountFieldsFragmentDoc = new TypedDocumentString(`
    fragment AmountFields on StatementAmounts {
  technical
  medicine
  examination
  other
  total
}
    `, {"fragmentName":"AmountFields"}) as unknown as TypedDocumentString<AmountFieldsFragment, unknown>;
export const StatementFieldsFragmentDoc = new TypedDocumentString(`
    fragment StatementFields on AccidentStatement {
  id
  version
  status
  purpose
  scope
  periodStart
  periodEnd
  actualDays
  technicalPoints
  medicinePoints
  technicalUnitPrice
  medicineUnitPrice
  technicalRatePercent
  examinationAmount
  billedAmount
  sentOn
  dueOn
  needsRevision
  accidentPaymentRouteId
  accidentCertificateId
  trafficAccidentInsurerId
  shortfallHandling
  shortfallReason
}
    `, {"fragmentName":"StatementFields"}) as unknown as TypedDocumentString<StatementFieldsFragment, unknown>;
export const AccidentMonthFieldsFragmentDoc = new TypedDocumentString(`
    fragment AccidentMonthFields on AccidentMonth {
  treatmentMonth
  scope
  periodStart
  periodEnd
  actualDays
  isOngoing
  billedAmount
  insurerName
  revisedAmount
  difference
  amounts {
    ...AmountFields
  }
  missing {
    kind
    message
    assignee
  }
  route {
    id
    method
    startDate
    endDate
    patientTrafficAccidentId
    copaymentPayer
    trafficAccidentInsurerId
  }
  patientPayment {
    billedAmount
    paidAmount
    insurerPaidAmount
    balance
  }
  statement {
    ...StatementFields
  }
  collection {
    paidAmount
    remainingAmount
    overpaidAmount
    needsHandling
    lateDays
    delay
    payments {
      amount
      isCanceled
      payment {
        id
        paidOn
      }
    }
  }
}
    fragment AmountFields on StatementAmounts {
  technical
  medicine
  examination
  other
  total
}
fragment StatementFields on AccidentStatement {
  id
  version
  status
  purpose
  scope
  periodStart
  periodEnd
  actualDays
  technicalPoints
  medicinePoints
  technicalUnitPrice
  medicineUnitPrice
  technicalRatePercent
  examinationAmount
  billedAmount
  sentOn
  dueOn
  needsRevision
  accidentPaymentRouteId
  accidentCertificateId
  trafficAccidentInsurerId
  shortfallHandling
  shortfallReason
}`, {"fragmentName":"AccidentMonthFields"}) as unknown as TypedDocumentString<AccidentMonthFieldsFragment, unknown>;
export const CertificateDocumentFieldsFragmentDoc = new TypedDocumentString(`
    fragment CertificateDocumentFields on AccidentCertificateDocument {
  patientName
  patientBirthDate
  patientAddress
  institutionName
  institutionAddress
  institutionPhoneNumber
  certificate {
    ...CertificateFields
  }
}
    fragment CertificateFields on AccidentCertificateView {
  doctorName
  certificate {
    id
    version
    status
    doctorId
    periodStart
    periodEnd
    treatmentStartedOn
    inpatientFrom
    inpatientTo
    inpatientDays
    outpatientFrom
    outpatientTo
    outpatientActualDays
    course
    findings
    initialConsciousness
    preExisting
    fixationKind
    fixationFrom
    fixationTo
    attendantReason
    attendantFrom
    attendantTo
    residualDisability
    outcome
    healedOn
    confirmedAt
  }
  diseases {
    patientDiseaseId
    displayName
    startedOn
  }
}`, {"fragmentName":"CertificateDocumentFields"}) as unknown as TypedDocumentString<CertificateDocumentFieldsFragment, unknown>;
export const InvoiceFieldsFragmentDoc = new TypedDocumentString(`
    fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}
    `, {"fragmentName":"InvoiceFields"}) as unknown as TypedDocumentString<InvoiceFieldsFragment, unknown>;
export const AccidentStatementViewFieldsFragmentDoc = new TypedDocumentString(`
    fragment AccidentStatementViewFields on AccidentStatementView {
  amounts {
    ...AmountFields
  }
  statement {
    ...StatementFields
    autoLiabilityStandardId
  }
  header {
    recipientName
    recipientDepartment
    contactPerson
    claimNumber
    policyNumber
    patientName
    patientNumber
    patientBirthDate
    accidentDate
    diseaseNames
    institutionName
    institutionAddress
    institutionPhoneNumber
  }
  lines {
    categoryCode
    name
    remark
    statementColumn
    points
    amount
    times
  }
  missing {
    kind
    message
    assignee
  }
  patientPayment {
    billedAmount
    paidAmount
    balance
  }
  feeInvoice {
    ...InvoiceFields
  }
}
    fragment AmountFields on StatementAmounts {
  technical
  medicine
  examination
  other
  total
}
fragment StatementFields on AccidentStatement {
  id
  version
  status
  purpose
  scope
  periodStart
  periodEnd
  actualDays
  technicalPoints
  medicinePoints
  technicalUnitPrice
  medicineUnitPrice
  technicalRatePercent
  examinationAmount
  billedAmount
  sentOn
  dueOn
  needsRevision
  accidentPaymentRouteId
  accidentCertificateId
  trafficAccidentInsurerId
  shortfallHandling
  shortfallReason
}
fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`, {"fragmentName":"AccidentStatementViewFields"}) as unknown as TypedDocumentString<AccidentStatementViewFieldsFragment, unknown>;
export const TaskFieldsFragmentDoc = new TypedDocumentString(`
    fragment TaskFields on Task {
  id
  orderId
  scheduledDate
  scheduledTime
  timing
}
    `, {"fragmentName":"TaskFields"}) as unknown as TypedDocumentString<TaskFieldsFragment, unknown>;
export const AdministrationFieldsFragmentDoc = new TypedDocumentString(`
    fragment AdministrationFields on AdministrationRecord {
  performedAt
  verifiedByBarcode
  comment
}
    `, {"fragmentName":"AdministrationFields"}) as unknown as TypedDocumentString<AdministrationFieldsFragment, unknown>;
export const AccidentChargeFieldsFragmentDoc = new TypedDocumentString(`
    fragment AccidentChargeFields on AccidentCharge {
  method
  payer
  copayment
  amounts {
    technical
    medicine
    examination
    other
    total
  }
}
    `, {"fragmentName":"AccidentChargeFields"}) as unknown as TypedDocumentString<AccidentChargeFieldsFragment, unknown>;
export const ItemFieldsFragmentDoc = new TypedDocumentString(`
    fragment ItemFields on CalculationItemView {
  code
  name
  feeAmount
  isExcluded
  item {
    id
    quantity
    commentMasterId
    commentValue
    medicalProcedureMasterId
    bundledBy
    ratePercent
    specialCharge
    origin
    mealFeeId
    accidentFeeItemId
    statementColumn
    isColumnManual
  }
}
    `, {"fragmentName":"ItemFields"}) as unknown as TypedDocumentString<ItemFieldsFragment, unknown>;
export const UnitFieldsFragmentDoc = new TypedDocumentString(`
    fragment UnitFields on CalculationUnitView {
  insuranceName
  isCommentOnly
  orderId
  totalPoints
  unit {
    id
    categoryCode
    claimType
    insuranceCombinationId
    departmentId
    isAutoCalculated
    accidentSite
    points
    feeAmount
    times
  }
  items {
    ...ItemFields
  }
}
    fragment ItemFields on CalculationItemView {
  code
  name
  feeAmount
  isExcluded
  item {
    id
    quantity
    commentMasterId
    commentValue
    medicalProcedureMasterId
    bundledBy
    ratePercent
    specialCharge
    origin
    mealFeeId
    accidentFeeItemId
    statementColumn
    isColumnManual
  }
}`, {"fragmentName":"UnitFields"}) as unknown as TypedDocumentString<UnitFieldsFragment, unknown>;
export const ProblemFieldsFragmentDoc = new TypedDocumentString(`
    fragment ProblemFields on AccountingProblemReport {
  id
  severity
  message
  isDismissed
  serviceDate
  hintKey
}
    `, {"fragmentName":"ProblemFields"}) as unknown as TypedDocumentString<ProblemFieldsFragment, unknown>;
export const RevisionFieldsFragmentDoc = new TypedDocumentString(`
    fragment RevisionFields on AccountingRevisionView {
  staffName
  revision {
    id
    editedAt
    trigger
    pointDifference
  }
}
    `, {"fragmentName":"RevisionFields"}) as unknown as TypedDocumentString<RevisionFieldsFragment, unknown>;
export const DocumentHeaderFragmentDoc = new TypedDocumentString(`
    fragment DocumentHeader on DocumentHeader {
  institutionName
  institutionAddress
  institutionPhoneNumber
  patientNumber
  patientName
  visitedOn
  doctorName
}
    `, {"fragmentName":"DocumentHeader"}) as unknown as TypedDocumentString<DocumentHeaderFragment, unknown>;
export const MedicineLinesFragmentDoc = new TypedDocumentString(`
    fragment MedicineLines on MedicineDocument {
  header {
    ...DocumentHeader
  }
  medicines {
    name
    dose
    usage
    amount
    comment
  }
}
    fragment DocumentHeader on DocumentHeader {
  institutionName
  institutionAddress
  institutionPhoneNumber
  patientNumber
  patientName
  visitedOn
  doctorName
}`, {"fragmentName":"MedicineLines"}) as unknown as TypedDocumentString<MedicineLinesFragment, unknown>;
export const PrivateLinesFragmentDoc = new TypedDocumentString(`
    fragment PrivateLines on PrivateLine {
  name
  amount
  taxAmount
}
    `, {"fragmentName":"PrivateLines"}) as unknown as TypedDocumentString<PrivateLinesFragment, unknown>;
export const InpatientDocumentFragmentDoc = new TypedDocumentString(`
    fragment InpatientDocument on InpatientInvoiceDocument {
  invoiceId
  institutionName
  institutionAddress
  institutionPhoneNumber
  patientNumber
  patientName
  departmentName
  yearMonth
  from
  to
  issuedOn
  charges {
    insuranceName
    points
    burdenRate
    insuranceAmount
    yenPerPoint
    accident {
      __typename
    }
  }
  sections {
    section
    points
  }
  totalPoints
  insuranceAmount
  mealAmount
  privateLines {
    ...PrivateLines
  }
  discountAmount
  totalAmount
}
    fragment PrivateLines on PrivateLine {
  name
  amount
  taxAmount
}`, {"fragmentName":"InpatientDocument"}) as unknown as TypedDocumentString<InpatientDocumentFragment, unknown>;
export const ClaimFileFieldsFragmentDoc = new TypedDocumentString(`
    fragment ClaimFileFields on ClaimFileView {
  deadline
  file {
    id
    payer
    purpose
    scope
    status
    fileName
    storageKey
    laborOffice
    receiptCount
    totalPoints
    generatedAt
    submittedAt
    resultMessage
    returnFileId
  }
  problems {
    isExcluded
    patient {
      id
      patientNumber
      name
    }
    error {
      id
      kind
      message
    }
  }
}
    `, {"fragmentName":"ClaimFileFields"}) as unknown as TypedDocumentString<ClaimFileFieldsFragment, unknown>;
export const RequestFieldsFragmentDoc = new TypedDocumentString(`
    fragment RequestFields on ReassessmentRequest {
  id
  kind
  status
  reason
  result
  submittedOn
}
    `, {"fragmentName":"RequestFields"}) as unknown as TypedDocumentString<RequestFieldsFragment, unknown>;
export const AdjustmentFieldsFragmentDoc = new TypedDocumentString(`
    fragment AdjustmentFields on ReviewAdjustmentView {
  doctorName
  adjustment {
    id
    decision
    itemName
    pointDifference
    reason
    reasonCode
    receiptId
  }
  insurer {
    currentInsurerNumber
    insurerNumber
    symbol
    number
    validFrom
    isConfirmed
  }
  request {
    ...RequestFields
  }
}
    fragment RequestFields on ReassessmentRequest {
  id
  kind
  status
  reason
  result
  submittedOn
}`, {"fragmentName":"AdjustmentFields"}) as unknown as TypedDocumentString<AdjustmentFieldsFragment, unknown>;
export const NoticeFieldsFragmentDoc = new TypedDocumentString(`
    fragment NoticeFields on ReviewNoticeView {
  isProcessed
  notice {
    id
    kind
    claimMonth
    payer
    receivedAt
    paidAmount
  }
  receipts {
    patientName
    patientNumber
    treatmentMonth
    scope
    claimedPoints
    receivablePoints
    receivableAmount
    patient {
      id
    }
    receipt {
      id
    }
    adjustments {
      ...AdjustmentFields
    }
  }
}
    fragment AdjustmentFields on ReviewAdjustmentView {
  doctorName
  adjustment {
    id
    decision
    itemName
    pointDifference
    reason
    reasonCode
    receiptId
  }
  insurer {
    currentInsurerNumber
    insurerNumber
    symbol
    number
    validFrom
    isConfirmed
  }
  request {
    ...RequestFields
  }
}
fragment RequestFields on ReassessmentRequest {
  id
  kind
  status
  reason
  result
  submittedOn
}`, {"fragmentName":"NoticeFields"}) as unknown as TypedDocumentString<NoticeFieldsFragment, unknown>;
export const ReceiptProblemFieldsFragmentDoc = new TypedDocumentString(`
    fragment ReceiptProblemFields on ReceiptProblem {
  kind
  message
  blocksClaim
}
    `, {"fragmentName":"ReceiptProblemFields"}) as unknown as TypedDocumentString<ReceiptProblemFieldsFragment, unknown>;
export const ReceiptFieldsFragmentDoc = new TypedDocumentString(`
    fragment ReceiptFields on ReceiptView {
  claimMonth
  insuranceName
  payer
  specialNotes
  patient {
    id
    patientNumber
    name
    kana
  }
  problems {
    ...ReceiptProblemFields
  }
  receipt {
    id
    scope
    status
    treatmentMonth
    periodStart
    periodEnd
    actualDays
    totalPoints
    insuranceCombinationId
  }
}
    fragment ReceiptProblemFields on ReceiptProblem {
  kind
  message
  blocksClaim
}`, {"fragmentName":"ReceiptFields"}) as unknown as TypedDocumentString<ReceiptFieldsFragment, unknown>;
export const StatisticFieldsFragmentDoc = new TypedDocumentString(`
    fragment StatisticFields on ReviewStatistic {
  code
  name
  count
  reducedPoints
}
    `, {"fragmentName":"StatisticFields"}) as unknown as TypedDocumentString<StatisticFieldsFragment, unknown>;
export const RecordDocumentFragmentDoc = new TypedDocumentString(`
    fragment RecordDocument on ClinicalDocument {
  id
  content
  status
  patientId
  authorId
  performedAt
  sessionId
}
    `, {"fragmentName":"RecordDocument"}) as unknown as TypedDocumentString<RecordDocumentFragment, unknown>;
export const ExplanationFormFieldsFragmentDoc = new TypedDocumentString(`
    fragment ExplanationFormFields on ExplanationFormView {
  form {
    id
    name
    version
    isImportant
    questions
    registeredBy
    approvedBy
    validFrom
    validTo
  }
  texts {
    id
    language
    content
    origin
    backTranslation
    status
  }
  state
  usedCount
  problems
}
    `, {"fragmentName":"ExplanationFormFields"}) as unknown as TypedDocumentString<ExplanationFormFieldsFragment, unknown>;
export const ExplanationRecordFieldsFragmentDoc = new TypedDocumentString(`
    fragment ExplanationRecordFields on ExplanationRecordView {
  record {
    id
    patientId
    sessionId
    hospitalizationId
    explanationFormId
    explainedBy
    listener
    language
    interpretation
    interpreterName
    interpretationReason
    shownJapanese
    shownTranslation
    addedText
    patientWords
    understanding
    decision
    decisionReason
    signatureFileId
    startedAt
    endedAt
    isLateEntry
    status
    previousRecordId
    correctionReason
  }
  formName
  formVersion
  isImportant
  questions
  missing
}
    `, {"fragmentName":"ExplanationRecordFields"}) as unknown as TypedDocumentString<ExplanationRecordFieldsFragment, unknown>;
export const CriterionFieldsFragmentDoc = new TypedDocumentString(`
    fragment CriterionFields on FacilityCriterion {
  id
  name
  notation
  comparison
  threshold
  formula
  exclusion
  formNumber
  periodType
}
    `, {"fragmentName":"CriterionFields"}) as unknown as TypedDocumentString<CriterionFieldsFragment, unknown>;
export const CriterionResultFieldsFragmentDoc = new TypedDocumentString(`
    fragment CriterionResultFields on FacilityCriterionResult {
  value
  numerator
  denominator
  judgement
  decision
  yearMonth
}
    `, {"fragmentName":"CriterionResultFields"}) as unknown as TypedDocumentString<CriterionResultFieldsFragment, unknown>;
export const FacilityTaskFieldsFragmentDoc = new TypedDocumentString(`
    fragment FacilityTaskFields on FacilityTask {
  id
  kind
  dueOn
  graceUntil
  formNumber
  facilityStandardId
  completedOn
}
    `, {"fragmentName":"FacilityTaskFields"}) as unknown as TypedDocumentString<FacilityTaskFieldsFragment, unknown>;
export const ForeignMedicineFieldsFragmentDoc = new TypedDocumentString(`
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}
    `, {"fragmentName":"ForeignMedicineFields"}) as unknown as TypedDocumentString<ForeignMedicineFieldsFragment, unknown>;
export const PatientForeignMedicineFieldsFragmentDoc = new TypedDocumentString(`
    fragment PatientForeignMedicineFields on PatientForeignMedicineView {
  record {
    id
    patientId
    photoFileId
    readText
    usageByPatient
    status
    patientConfirmedAt
    checkedBy
    checkedAt
    endedOn
  }
  medicine {
    ...ForeignMedicineFields
  }
  matches {
    ingredientName
    facilityMedicineId
    facilityMedicineName
    currentOrders
    allergyNames
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}`, {"fragmentName":"PatientForeignMedicineFields"}) as unknown as TypedDocumentString<PatientForeignMedicineFieldsFragment, unknown>;
export const ForeignMedicineReadingFieldsFragmentDoc = new TypedDocumentString(`
    fragment ForeignMedicineReadingFields on ForeignMedicineReading {
  result
  madeBy
  lines
  candidate {
    country
    name
    genericName
    approvalNumber
    dosageForm
    ingredients {
      name
      strength
    }
  }
  known {
    ...ForeignMedicineFields
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}`, {"fragmentName":"ForeignMedicineReadingFields"}) as unknown as TypedDocumentString<ForeignMedicineReadingFieldsFragment, unknown>;
export const HintFieldsFragmentDoc = new TypedDocumentString(`
    fragment HintFields on CalculationHintView {
  itemName
  answeredByName
  canAnswer
  patient {
    id
    patientNumber
    name
  }
  hint {
    id
    sessionId
    hospitalizationId
    serviceDate
    lastServiceDate
    hintKey
    kind
    severity
    message
    source
    responsibleRole
    status
    answer
    answeredAt
  }
}
    `, {"fragmentName":"HintFields"}) as unknown as TypedDocumentString<HintFieldsFragment, unknown>;
export const InquiryFieldsFragmentDoc = new TypedDocumentString(`
    fragment InquiryFields on CalculationInquiryView {
  doctorName
  requestedByName
  repliedByName
  sessionId
  hospitalizationId
  source
  overdueDays
  patient {
    id
    patientNumber
    name
  }
  inquiry {
    id
    sessionAccountingId
    costCalendarId
    serviceDate
    subject
    questionType
    question
    requestedAt
    doctorId
    dueOn
    status
    answer
    reply
    repliedAt
  }
}
    `, {"fragmentName":"InquiryFields"}) as unknown as TypedDocumentString<InquiryFieldsFragment, unknown>;
export const DpcClassFragmentDoc = new TypedDocumentString(`
    fragment DpcClass on DpcClassification {
  code
  diseaseName
  day1
  day2
  day3
  points1
  points2
  points3
  isFeeForService
}
    `, {"fragmentName":"DpcClass"}) as unknown as TypedDocumentString<DpcClassFragment, unknown>;
export const PatientLanguageFieldsFragmentDoc = new TypedDocumentString(`
    fragment PatientLanguageFields on PatientLanguage {
  patientId
  spokenLanguage
  needsInterpreter
  careRequest
  names {
    id
    kind
    name
    source
    confirmedBy
    confirmedAt
  }
  suggestedName
  unagreedExplanations
}
    `, {"fragmentName":"PatientLanguageFields"}) as unknown as TypedDocumentString<PatientLanguageFieldsFragment, unknown>;
export const PrescriptionSheetFragmentDoc = new TypedDocumentString(`
    fragment PrescriptionSheet on PrescriptionSheet {
  title
  exchangeNumber
  institutionName
  institutionAddress
  institutionPhoneNumber
  patientName
  patientBirthDate
  patientAddress
  doctorName
  narcoticLicenseNumber
  issuedOn
  validUntil
  refillCount
  insurerNumber
  insuranceSymbol
  insuranceNumber
  relationship
  subsidies {
    payerNumber
    recipientNumber
  }
  lines
  remarks
}
    `, {"fragmentName":"PrescriptionSheet"}) as unknown as TypedDocumentString<PrescriptionSheetFragment, unknown>;
export const PatientBasicsFragmentDoc = new TypedDocumentString(`
    fragment PatientBasics on Patient {
  id
  patientNumber
  name
  kana
  formerName
  birthDate
  sex
  postalCode
  address
  phoneNumber
  note
  isTest
  diedAt
}
    `, {"fragmentName":"PatientBasics"}) as unknown as TypedDocumentString<PatientBasicsFragment, unknown>;
export const QualificationAnswerFragmentDoc = new TypedDocumentString(`
    fragment QualificationAnswer on QualificationResult {
  message
  check {
    id
    result
    appliedAt
  }
  qualification {
    name
    kana
    birthDate
    sex
    isUncommissioned
  }
  patient {
    id
    name
    patientNumber
  }
  differences {
    item
    registered
    fetched
  }
}
    `, {"fragmentName":"QualificationAnswer"}) as unknown as TypedDocumentString<QualificationAnswerFragment, unknown>;
export const DeclarationFragmentDoc = new TypedDocumentString(`
    fragment Declaration on QualificationDeclaration {
  id
  isOral
  content
  insuranceKind
  insurerName
  employerName
  address
  phone
  contactedOn
  claimInsuranceId
}
    `, {"fragmentName":"Declaration"}) as unknown as TypedDocumentString<DeclarationFragment, unknown>;
export const PatientAlertsFragmentDoc = new TypedDocumentString(`
    fragment PatientAlerts on PatientAlerts {
  allergyNames
  hasInfection
}
    `, {"fragmentName":"PatientAlerts"}) as unknown as TypedDocumentString<PatientAlertsFragment, unknown>;
export const SessionRowFragmentDoc = new TypedDocumentString(`
    fragment SessionRow on SessionView {
  session {
    id
    status
    scheduledAt
    patientMemo
    countsAsVisitDay
  }
  patient {
    id
    patientNumber
    name
    kana
    sex
    birthDate
  }
  alerts {
    ...PatientAlerts
  }
  visitPurpose {
    id
    name
  }
  doctor {
    id
    name
  }
  qualification {
    insuranceConfirmedAt
    hasOpenDeclaration
    lastCheck {
      checkedAt
      method
      result
    }
  }
}
    fragment PatientAlerts on PatientAlerts {
  allergyNames
  hasInfection
}`, {"fragmentName":"SessionRow"}) as unknown as TypedDocumentString<SessionRowFragment, unknown>;
export const DraftFieldsFragmentDoc = new TypedDocumentString(`
    fragment DraftFields on AiDraftView {
  notice
  madeBy
  draft {
    id
    kind
    draft
    transcript
  }
  vitals {
    name
    value
  }
}
    `, {"fragmentName":"DraftFields"}) as unknown as TypedDocumentString<DraftFieldsFragment, unknown>;
export const ProblemNameFragmentDoc = new TypedDocumentString(`
    fragment ProblemName on NursingProblem {
  id
  largeItem
  middleItem
  smallItem
}
    `, {"fragmentName":"ProblemName"}) as unknown as TypedDocumentString<ProblemNameFragment, unknown>;
export const RequestPatientFragmentDoc = new TypedDocumentString(`
    fragment RequestPatient on Patient {
  id
  patientNumber
  name
}
    `, {"fragmentName":"RequestPatient"}) as unknown as TypedDocumentString<RequestPatientFragment, unknown>;
export const RpFieldsFragmentDoc = new TypedDocumentString(`
    fragment RpFields on RpView {
  usageName
  rp {
    id
    rpNumber
    dosageForm
    prescriptionType
    dispensing
    dosageUsageId
    usageNote
    isAsNeeded
    days
    repeatCount
    intervalDays
    isExcludedFromPolypharmacy
    dispensingInstruction
    bodySite
    excessReason
    injectionTechnique
    infusionRate
    isSlidingScale
    discontinuedFrom
  }
  timings {
    scheduledTime
    timing
  }
  items {
    code
    name
    isNarcotic
    item {
      id
      facilityMedicineId
      equipmentMasterId
      dose
      unit
      billingQuantity
      isBroughtIn
      isWardStock
      genericSubstitution
      noSubstitutionReason
      selectedTreatmentReason
      comment
      isCommentPrinted
    }
    otcSimilarJudgement {
      result
      exemptReason
      evidence
      useStartedOn
    }
  }
}
    `, {"fragmentName":"RpFields"}) as unknown as TypedDocumentString<RpFieldsFragment, unknown>;
export const OrderContentFieldsFragmentDoc = new TypedDocumentString(`
    fragment OrderContentFields on OrderContent {
  __typename
  ... on Prescription {
    rps {
      ...RpFields
    }
  }
  ... on Injection {
    rps {
      ...RpFields
    }
  }
  ... on LabTestContent {
    tests: items {
      item {
        isUrgent
      }
      labTest {
        id
        name
      }
    }
  }
  ... on PhysiologicalContent {
    procedures: items {
      item {
        comment
      }
      procedure {
        code
        name
      }
    }
  }
  ... on ImagingContent {
    imaging: detail {
      imagingDeviceId
      modality
      bodyPartOptionId
      bodyPart
      laterality
      directions
      imageCount
      condition
      contrastMethod
      contrastMedicineId
      contrastQuantity
      supplement
    }
    contrastMedicine {
      id
      name
      unit
    }
  }
  ... on RehabilitationContent {
    rehabilitation: detail {
      diseaseCategory
      patientDiseaseId
      startReason
      startDateForLimit
      hasPt
      hasOt
      hasSt
      ptContent
      otContent
      stContent
      complication
      contraindication
      goal
      location
      planEvaluatedOn
      additionTarget
      additionStartReason
      additionStartDate
      earlyAdditionAdmissionDate
      previousAdmissionDate
      isTransferredIn
    }
    disease {
      displayName
    }
    acutePeriods {
      state
      isSuspected
      startedOn
      endedOn
    }
    additionPeriods {
      addition
      to
    }
  }
  ... on MealContent {
    meal: detail {
      startTiming
      endTiming
      dietItemId
      specialDietKind
      specialDietDisease
      isOnlyTubeProduct
      stapleItemId
      sideItemId
      tubeItemId
      drinkItemId
      caution
    }
    diet {
      name
    }
    staple {
      name
    }
    side {
      name
    }
    tube {
      name
    }
    drink {
      name
    }
  }
  ... on AccountingRequestContent {
    undecided {
      sectionCode
      name
      choiceValues
      quantity
      note
    }
    requests: items {
      code
      name
      item {
        medicalProcedureMasterId
        facilityMedicineId
        equipmentMasterId
        nonInsuredServiceId
        quantity
        minutes
        note
      }
    }
  }
  ... on TransfusionContent {
    transfusion: detail {
      facilityMedicineId
      product
      units
      scheduledTime
      bloodTypeConfirmed
      consentFileId
      emergencyReason
    }
    bags
    medicine {
      unit
    }
  }
}
    fragment RpFields on RpView {
  usageName
  rp {
    id
    rpNumber
    dosageForm
    prescriptionType
    dispensing
    dosageUsageId
    usageNote
    isAsNeeded
    days
    repeatCount
    intervalDays
    isExcludedFromPolypharmacy
    dispensingInstruction
    bodySite
    excessReason
    injectionTechnique
    infusionRate
    isSlidingScale
    discontinuedFrom
  }
  timings {
    scheduledTime
    timing
  }
  items {
    code
    name
    isNarcotic
    item {
      id
      facilityMedicineId
      equipmentMasterId
      dose
      unit
      billingQuantity
      isBroughtIn
      isWardStock
      genericSubstitution
      noSubstitutionReason
      selectedTreatmentReason
      comment
      isCommentPrinted
    }
    otcSimilarJudgement {
      result
      exemptReason
      evidence
      useStartedOn
    }
  }
}`, {"fragmentName":"OrderContentFields"}) as unknown as TypedDocumentString<OrderContentFieldsFragment, unknown>;
export const OrderFieldsFragmentDoc = new TypedDocumentString(`
    fragment OrderFields on OrderView {
  createdByName
  doctorName
  order {
    id
    kind
    scope
    status
    sessionId
    hospitalizationId
    patientId
    doctorId
    createdBy
    startDate
    endDate
    note
    refillCount
    insuranceCombinationId
  }
  content {
    ...OrderContentFields
  }
}
    fragment RpFields on RpView {
  usageName
  rp {
    id
    rpNumber
    dosageForm
    prescriptionType
    dispensing
    dosageUsageId
    usageNote
    isAsNeeded
    days
    repeatCount
    intervalDays
    isExcludedFromPolypharmacy
    dispensingInstruction
    bodySite
    excessReason
    injectionTechnique
    infusionRate
    isSlidingScale
    discontinuedFrom
  }
  timings {
    scheduledTime
    timing
  }
  items {
    code
    name
    isNarcotic
    item {
      id
      facilityMedicineId
      equipmentMasterId
      dose
      unit
      billingQuantity
      isBroughtIn
      isWardStock
      genericSubstitution
      noSubstitutionReason
      selectedTreatmentReason
      comment
      isCommentPrinted
    }
    otcSimilarJudgement {
      result
      exemptReason
      evidence
      useStartedOn
    }
  }
}
fragment OrderContentFields on OrderContent {
  __typename
  ... on Prescription {
    rps {
      ...RpFields
    }
  }
  ... on Injection {
    rps {
      ...RpFields
    }
  }
  ... on LabTestContent {
    tests: items {
      item {
        isUrgent
      }
      labTest {
        id
        name
      }
    }
  }
  ... on PhysiologicalContent {
    procedures: items {
      item {
        comment
      }
      procedure {
        code
        name
      }
    }
  }
  ... on ImagingContent {
    imaging: detail {
      imagingDeviceId
      modality
      bodyPartOptionId
      bodyPart
      laterality
      directions
      imageCount
      condition
      contrastMethod
      contrastMedicineId
      contrastQuantity
      supplement
    }
    contrastMedicine {
      id
      name
      unit
    }
  }
  ... on RehabilitationContent {
    rehabilitation: detail {
      diseaseCategory
      patientDiseaseId
      startReason
      startDateForLimit
      hasPt
      hasOt
      hasSt
      ptContent
      otContent
      stContent
      complication
      contraindication
      goal
      location
      planEvaluatedOn
      additionTarget
      additionStartReason
      additionStartDate
      earlyAdditionAdmissionDate
      previousAdmissionDate
      isTransferredIn
    }
    disease {
      displayName
    }
    acutePeriods {
      state
      isSuspected
      startedOn
      endedOn
    }
    additionPeriods {
      addition
      to
    }
  }
  ... on MealContent {
    meal: detail {
      startTiming
      endTiming
      dietItemId
      specialDietKind
      specialDietDisease
      isOnlyTubeProduct
      stapleItemId
      sideItemId
      tubeItemId
      drinkItemId
      caution
    }
    diet {
      name
    }
    staple {
      name
    }
    side {
      name
    }
    tube {
      name
    }
    drink {
      name
    }
  }
  ... on AccountingRequestContent {
    undecided {
      sectionCode
      name
      choiceValues
      quantity
      note
    }
    requests: items {
      code
      name
      item {
        medicalProcedureMasterId
        facilityMedicineId
        equipmentMasterId
        nonInsuredServiceId
        quantity
        minutes
        note
      }
    }
  }
  ... on TransfusionContent {
    transfusion: detail {
      facilityMedicineId
      product
      units
      scheduledTime
      bloodTypeConfirmed
      consentFileId
      emergencyReason
    }
    bags
    medicine {
      unit
    }
  }
}`, {"fragmentName":"OrderFields"}) as unknown as TypedDocumentString<OrderFieldsFragment, unknown>;
export const DepartmentOrderFieldsFragmentDoc = new TypedDocumentString(`
    fragment DepartmentOrderFields on DepartmentOrderView {
  wardName
  roomName
  receivedByName
  performedByName
  patient {
    ...RequestPatient
  }
  alerts {
    ...PatientAlerts
  }
  reception {
    status
    receivedAt
    performedAt
  }
  order {
    ...OrderFields
  }
}
    fragment RpFields on RpView {
  usageName
  rp {
    id
    rpNumber
    dosageForm
    prescriptionType
    dispensing
    dosageUsageId
    usageNote
    isAsNeeded
    days
    repeatCount
    intervalDays
    isExcludedFromPolypharmacy
    dispensingInstruction
    bodySite
    excessReason
    injectionTechnique
    infusionRate
    isSlidingScale
    discontinuedFrom
  }
  timings {
    scheduledTime
    timing
  }
  items {
    code
    name
    isNarcotic
    item {
      id
      facilityMedicineId
      equipmentMasterId
      dose
      unit
      billingQuantity
      isBroughtIn
      isWardStock
      genericSubstitution
      noSubstitutionReason
      selectedTreatmentReason
      comment
      isCommentPrinted
    }
    otcSimilarJudgement {
      result
      exemptReason
      evidence
      useStartedOn
    }
  }
}
fragment OrderContentFields on OrderContent {
  __typename
  ... on Prescription {
    rps {
      ...RpFields
    }
  }
  ... on Injection {
    rps {
      ...RpFields
    }
  }
  ... on LabTestContent {
    tests: items {
      item {
        isUrgent
      }
      labTest {
        id
        name
      }
    }
  }
  ... on PhysiologicalContent {
    procedures: items {
      item {
        comment
      }
      procedure {
        code
        name
      }
    }
  }
  ... on ImagingContent {
    imaging: detail {
      imagingDeviceId
      modality
      bodyPartOptionId
      bodyPart
      laterality
      directions
      imageCount
      condition
      contrastMethod
      contrastMedicineId
      contrastQuantity
      supplement
    }
    contrastMedicine {
      id
      name
      unit
    }
  }
  ... on RehabilitationContent {
    rehabilitation: detail {
      diseaseCategory
      patientDiseaseId
      startReason
      startDateForLimit
      hasPt
      hasOt
      hasSt
      ptContent
      otContent
      stContent
      complication
      contraindication
      goal
      location
      planEvaluatedOn
      additionTarget
      additionStartReason
      additionStartDate
      earlyAdditionAdmissionDate
      previousAdmissionDate
      isTransferredIn
    }
    disease {
      displayName
    }
    acutePeriods {
      state
      isSuspected
      startedOn
      endedOn
    }
    additionPeriods {
      addition
      to
    }
  }
  ... on MealContent {
    meal: detail {
      startTiming
      endTiming
      dietItemId
      specialDietKind
      specialDietDisease
      isOnlyTubeProduct
      stapleItemId
      sideItemId
      tubeItemId
      drinkItemId
      caution
    }
    diet {
      name
    }
    staple {
      name
    }
    side {
      name
    }
    tube {
      name
    }
    drink {
      name
    }
  }
  ... on AccountingRequestContent {
    undecided {
      sectionCode
      name
      choiceValues
      quantity
      note
    }
    requests: items {
      code
      name
      item {
        medicalProcedureMasterId
        facilityMedicineId
        equipmentMasterId
        nonInsuredServiceId
        quantity
        minutes
        note
      }
    }
  }
  ... on TransfusionContent {
    transfusion: detail {
      facilityMedicineId
      product
      units
      scheduledTime
      bloodTypeConfirmed
      consentFileId
      emergencyReason
    }
    bags
    medicine {
      unit
    }
  }
}
fragment OrderFields on OrderView {
  createdByName
  doctorName
  order {
    id
    kind
    scope
    status
    sessionId
    hospitalizationId
    patientId
    doctorId
    createdBy
    startDate
    endDate
    note
    refillCount
    insuranceCombinationId
  }
  content {
    ...OrderContentFields
  }
}
fragment PatientAlerts on PatientAlerts {
  allergyNames
  hasInfection
}
fragment RequestPatient on Patient {
  id
  patientNumber
  name
}`, {"fragmentName":"DepartmentOrderFields"}) as unknown as TypedDocumentString<DepartmentOrderFieldsFragment, unknown>;
export const WardMovementFieldsFragmentDoc = new TypedDocumentString(`
    fragment WardMovementFields on WardMovement {
  kind
  hospitalizationId
  plannedOn
  patient {
    id
    patientNumber
    name
    kana
    sex
  }
  fromWard {
    name
  }
  fromRoom {
    name
  }
  toWard {
    name
  }
  toRoom {
    id
    name
  }
}
    `, {"fragmentName":"WardMovementFields"}) as unknown as TypedDocumentString<WardMovementFieldsFragment, unknown>;
export const StartGuideAiDocument = new TypedDocumentString(`
    mutation StartGuideAi {
  startGuideAi
}
    `) as unknown as TypedDocumentString<StartGuideAiMutation, StartGuideAiMutationVariables>;
export const VerifyDemoPerformerDocument = new TypedDocumentString(`
    mutation VerifyDemoPerformer($password: String!) {
  verifyPerformer(password: $password)
}
    `) as unknown as TypedDocumentString<VerifyDemoPerformerMutation, VerifyDemoPerformerMutationVariables>;
export const LogoutDocument = new TypedDocumentString(`
    mutation Logout($refreshToken: String!) {
  logout(refreshToken: $refreshToken)
}
    `) as unknown as TypedDocumentString<LogoutMutation, LogoutMutationVariables>;
export const RefreshLoginDocument = new TypedDocumentString(`
    mutation RefreshLogin($refreshToken: String!) {
  refreshLogin(refreshToken: $refreshToken) {
    accessToken
  }
}
    `) as unknown as TypedDocumentString<RefreshLoginMutation, RefreshLoginMutationVariables>;
export const HomeDocument = new TypedDocumentString(`
    query Home {
  home {
    staff {
      id
      name
      role
      occupation
    }
    medicalInstitution {
      name
    }
  }
}
    `) as unknown as TypedDocumentString<HomeQuery, HomeQueryVariables>;
export const LoginDocument = new TypedDocumentString(`
    mutation Login($email: String!, $password: String!, $otp: String!) {
  login(email: $email, password: $password, otp: $otp) {
    accessToken
    refreshToken
    medicalInstitutions {
      id
      name
    }
  }
}
    `) as unknown as TypedDocumentString<LoginMutation, LoginMutationVariables>;
export const PatientBandDocument = new TypedDocumentString(`
    query PatientBand($patientId: Long!, $today: Date!) {
  patient(id: $patientId) {
    age
    hasSameName
    alerts {
      ...PatientAlerts
    }
    patient {
      ...PatientBasics
    }
  }
  patientInsurances(patientId: $patientId) {
    current {
      burdenRate
      insurance {
        insuranceSystem
      }
    }
  }
  sessions(on: $today, patientId: $patientId) {
    session {
      id
      status
    }
  }
  patientTrafficAccidents(patientId: $patientId) {
    accident {
      id
    }
  }
}
    fragment PatientAlerts on PatientAlerts {
  allergyNames
  hasInfection
}
fragment PatientBasics on Patient {
  id
  patientNumber
  name
  kana
  formerName
  birthDate
  sex
  postalCode
  address
  phoneNumber
  note
  isTest
  diedAt
}`) as unknown as TypedDocumentString<PatientBandQuery, PatientBandQueryVariables>;
export const RegisterTrafficAccidentDocument = new TypedDocumentString(`
    mutation RegisterTrafficAccident($patientId: Long!, $input: TrafficAccidentInput!, $accidentInsuranceId: Long, $acceptsSameDate: Boolean) {
  registerTrafficAccident(
    patientId: $patientId
    input: $input
    accidentInsuranceId: $accidentInsuranceId
    acceptsSameDate: $acceptsSameDate
  ) {
    accident {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterTrafficAccidentMutation, RegisterTrafficAccidentMutationVariables>;
export const ChangeTrafficAccidentDocument = new TypedDocumentString(`
    mutation ChangeTrafficAccident($id: Long!, $input: TrafficAccidentInput!) {
  changeTrafficAccident(id: $id, input: $input) {
    accident {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ChangeTrafficAccidentMutation, ChangeTrafficAccidentMutationVariables>;
export const AutoInsurersDocument = new TypedDocumentString(`
    query AutoInsurers {
  autoInsurers {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<AutoInsurersQuery, AutoInsurersQueryVariables>;
export const RegisterAutoInsurerDocument = new TypedDocumentString(`
    mutation RegisterAutoInsurer($input: AutoInsurerInput!) {
  registerAutoInsurer(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterAutoInsurerMutation, RegisterAutoInsurerMutationVariables>;
export const AddAccidentInsurerDocument = new TypedDocumentString(`
    mutation AddAccidentInsurer($accidentId: Long!, $input: AccidentInsurerInput!) {
  addAccidentInsurer(accidentId: $accidentId, input: $input) {
    accident {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<AddAccidentInsurerMutation, AddAccidentInsurerMutationVariables>;
export const ChangeAccidentInsurerDocument = new TypedDocumentString(`
    mutation ChangeAccidentInsurer($id: Long!, $input: AccidentInsurerInput!) {
  changeAccidentInsurer(id: $id, input: $input) {
    accident {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ChangeAccidentInsurerMutation, ChangeAccidentInsurerMutationVariables>;
export const RegisterDisclosureConsentDocument = new TypedDocumentString(`
    mutation RegisterDisclosureConsent($accidentId: Long!, $input: DisclosureConsentInput!) {
  registerDisclosureConsent(accidentId: $accidentId, input: $input) {
    accident {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterDisclosureConsentMutation, RegisterDisclosureConsentMutationVariables>;
export const RecordInsurerContactDocument = new TypedDocumentString(`
    mutation RecordInsurerContact($accidentId: Long!, $input: InsurerContactInput!) {
  recordInsurerContact(accidentId: $accidentId, input: $input) {
    accident {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RecordInsurerContactMutation, RecordInsurerContactMutationVariables>;
export const TrafficAccidentListDocument = new TypedDocumentString(`
    query TrafficAccidentList {
  trafficAccidentList(limit: 500) {
    hasMore
    accidents {
      patient {
        id
        patientNumber
        name
        kana
      }
      accident {
        id
        accidentDate
        status
      }
      route {
        insurerName
        route {
          method
        }
      }
      tasks {
        kind
        message
        days
      }
    }
  }
}
    `) as unknown as TypedDocumentString<TrafficAccidentListQuery, TrafficAccidentListQueryVariables>;
export const PatientTrafficAccidentsDocument = new TypedDocumentString(`
    query PatientTrafficAccidents($patientId: Long!) {
  patientTrafficAccidents(patientId: $patientId) {
    ...TrafficAccidentFields
  }
}
    fragment CertificateFields on AccidentCertificateView {
  doctorName
  certificate {
    id
    version
    status
    doctorId
    periodStart
    periodEnd
    treatmentStartedOn
    inpatientFrom
    inpatientTo
    inpatientDays
    outpatientFrom
    outpatientTo
    outpatientActualDays
    course
    findings
    initialConsciousness
    preExisting
    fixationKind
    fixationFrom
    fixationTo
    attendantReason
    attendantFrom
    attendantTo
    residualDisability
    outcome
    healedOn
    confirmedAt
  }
  diseases {
    patientDiseaseId
    displayName
    startedOn
  }
}
fragment FindingFields on ResidualDisabilityFinding {
  kind
  site
  movement
  passiveRight
  passiveLeft
  activeRight
  activeLeft
  description
}
fragment ResidualCertificateFields on ResidualCertificateView {
  doctorName
  needsRevision
  certificate {
    id
    version
    status
    symptomFixedOn
    occupation
    diseaseNames
    inpatientDays
    outpatientActualDays
    preExisting
    subjectiveSymptoms
    objectiveFindings
    prospect
    confirmedAt
    handedOn
    handedTo
  }
  findings {
    ...FindingFields
  }
}
fragment TrafficAccidentFields on TrafficAccidentView {
  calculatedTotal
  notices
  accident {
    id
    patientId
    status
    accidentDate
    accidentTime
    firstVisitOn
    workRelation
    situation
    counterpart
    policeReport
    place
    injuredSite
    previousInstitution
    previousFirstVisitOn
    memo
    endedOn
    endedBy
    endChangedReason
  }
  routes {
    insuranceName
    insurerName
    explainedByName
    route {
      id
      method
      startDate
      endDate
      endReason
      endNote
      correctionNote
      coveredRange
      explainedOn
      illnessReportStatus
      illnessReportOn
      copaymentPayer
      trafficAccidentInsurerId
    }
  }
  insurers {
    accidentInsurer {
      id
      autoInsurerId
      role
      claimNumber
      policyNumber
      contactPerson
      contactPhone
    }
    autoInsurer {
      name
    }
  }
  consents {
    insurerName
    documents
    consent {
      id
      trafficAccidentInsurerId
      consentedOn
      signer
      revokedOn
    }
  }
  contacts {
    insurerName
    staffName
    contact {
      id
      contactedAt
      direction
      kind
      content
    }
  }
  certificates {
    ...CertificateFields
  }
  residualCertificates {
    ...ResidualCertificateFields
  }
  deadlines {
    kind
    lastDay
    daysLeft
  }
}`) as unknown as TypedDocumentString<PatientTrafficAccidentsQuery, PatientTrafficAccidentsQueryVariables>;
export const AccidentMonthsDocument = new TypedDocumentString(`
    query AccidentMonths($accidentId: Long!) {
  accidentMonths(accidentId: $accidentId) {
    ...AccidentMonthFields
  }
}
    fragment AmountFields on StatementAmounts {
  technical
  medicine
  examination
  other
  total
}
fragment AccidentMonthFields on AccidentMonth {
  treatmentMonth
  scope
  periodStart
  periodEnd
  actualDays
  isOngoing
  billedAmount
  insurerName
  revisedAmount
  difference
  amounts {
    ...AmountFields
  }
  missing {
    kind
    message
    assignee
  }
  route {
    id
    method
    startDate
    endDate
    patientTrafficAccidentId
    copaymentPayer
    trafficAccidentInsurerId
  }
  patientPayment {
    billedAmount
    paidAmount
    insurerPaidAmount
    balance
  }
  statement {
    ...StatementFields
  }
  collection {
    paidAmount
    remainingAmount
    overpaidAmount
    needsHandling
    lateDays
    delay
    payments {
      amount
      isCanceled
      payment {
        id
        paidOn
      }
    }
  }
}
fragment StatementFields on AccidentStatement {
  id
  version
  status
  purpose
  scope
  periodStart
  periodEnd
  actualDays
  technicalPoints
  medicinePoints
  technicalUnitPrice
  medicineUnitPrice
  technicalRatePercent
  examinationAmount
  billedAmount
  sentOn
  dueOn
  needsRevision
  accidentPaymentRouteId
  accidentCertificateId
  trafficAccidentInsurerId
  shortfallHandling
  shortfallReason
}`) as unknown as TypedDocumentString<AccidentMonthsQuery, AccidentMonthsQueryVariables>;
export const PatientAccidentDatesDocument = new TypedDocumentString(`
    query PatientAccidentDates($patientId: Long!) {
  patientTrafficAccidents(patientId: $patientId) {
    accident {
      id
      accidentDate
    }
  }
}
    `) as unknown as TypedDocumentString<PatientAccidentDatesQuery, PatientAccidentDatesQueryVariables>;
export const PrepareAccidentCertificateDocument = new TypedDocumentString(`
    query PrepareAccidentCertificate($accidentId: Long!, $from: Date!, $to: Date!) {
  prepareAccidentCertificate(accidentId: $accidentId, from: $from, to: $to) {
    certificate {
      id
      status
      doctorId
      periodStart
      periodEnd
      treatmentStartedOn
      inpatientDays
      outpatientActualDays
      course
      findings
      initialConsciousness
      preExisting
      fixationKind
      fixationFrom
      fixationTo
      attendantReason
      attendantFrom
      attendantTo
      residualDisability
      outcome
      healedOn
    }
    diseases {
      patientDiseaseId
    }
    previous {
      certificate {
        periodStart
        course
      }
    }
    recorded {
      inpatientDays
      outpatientActualDays
      inpatientFrom
      inpatientTo
      outpatientFrom
      outpatientTo
    }
  }
}
    `) as unknown as TypedDocumentString<PrepareAccidentCertificateQuery, PrepareAccidentCertificateQueryVariables>;
export const SaveAccidentCertificateDocument = new TypedDocumentString(`
    mutation SaveAccidentCertificate($accidentId: Long!, $id: Long, $input: AccidentCertificateInput!) {
  saveAccidentCertificate(accidentId: $accidentId, id: $id, input: $input) {
    certificate {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<SaveAccidentCertificateMutation, SaveAccidentCertificateMutationVariables>;
export const ConfirmAccidentCertificateDocument = new TypedDocumentString(`
    mutation ConfirmAccidentCertificate($id: Long!) {
  confirmAccidentCertificate(id: $id) {
    certificate {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ConfirmAccidentCertificateMutation, ConfirmAccidentCertificateMutationVariables>;
export const AccidentCertificateDocumentDocument = new TypedDocumentString(`
    query AccidentCertificateDocument($id: Long!) {
  accidentCertificate(id: $id) {
    ...CertificateDocumentFields
  }
}
    fragment CertificateFields on AccidentCertificateView {
  doctorName
  certificate {
    id
    version
    status
    doctorId
    periodStart
    periodEnd
    treatmentStartedOn
    inpatientFrom
    inpatientTo
    inpatientDays
    outpatientFrom
    outpatientTo
    outpatientActualDays
    course
    findings
    initialConsciousness
    preExisting
    fixationKind
    fixationFrom
    fixationTo
    attendantReason
    attendantFrom
    attendantTo
    residualDisability
    outcome
    healedOn
    confirmedAt
  }
  diseases {
    patientDiseaseId
    displayName
    startedOn
  }
}
fragment CertificateDocumentFields on AccidentCertificateDocument {
  patientName
  patientBirthDate
  patientAddress
  institutionName
  institutionAddress
  institutionPhoneNumber
  certificate {
    ...CertificateFields
  }
}`) as unknown as TypedDocumentString<AccidentCertificateDocumentQuery, AccidentCertificateDocumentQueryVariables>;
export const EndAccidentTreatmentDocument = new TypedDocumentString(`
    mutation EndAccidentTreatment($accidentId: Long!, $status: PatientTrafficAccidentStatus!, $on: Date!, $changedReason: String) {
  endAccidentTreatment(
    accidentId: $accidentId
    status: $status
    on: $on
    changedReason: $changedReason
  ) {
    notices
  }
}
    `) as unknown as TypedDocumentString<EndAccidentTreatmentMutation, EndAccidentTreatmentMutationVariables>;
export const ResumeAccidentTreatmentDocument = new TypedDocumentString(`
    mutation ResumeAccidentTreatment($accidentId: Long!, $reason: String!) {
  resumeAccidentTreatment(accidentId: $accidentId, reason: $reason) {
    notices
  }
}
    `) as unknown as TypedDocumentString<ResumeAccidentTreatmentMutation, ResumeAccidentTreatmentMutationVariables>;
export const PrepareResidualCertificateDocument = new TypedDocumentString(`
    query PrepareResidualCertificate($accidentId: Long!) {
  prepareResidualCertificate(accidentId: $accidentId) {
    certificate {
      id
      status
      occupation
      diseaseNames
      inpatientDays
      outpatientActualDays
      preExisting
      subjectiveSymptoms
      objectiveFindings
      prospect
      symptomFixedOn
    }
    findings {
      ...FindingFields
    }
    accidentDate
    recorded {
      inpatientFrom
      inpatientTo
      outpatientFrom
      outpatientTo
    }
  }
}
    fragment FindingFields on ResidualDisabilityFinding {
  kind
  site
  movement
  passiveRight
  passiveLeft
  activeRight
  activeLeft
  description
}`) as unknown as TypedDocumentString<PrepareResidualCertificateQuery, PrepareResidualCertificateQueryVariables>;
export const SaveResidualCertificateDocument = new TypedDocumentString(`
    mutation SaveResidualCertificate($accidentId: Long!, $id: Long, $input: ResidualCertificateInput!) {
  saveResidualCertificate(accidentId: $accidentId, id: $id, input: $input) {
    certificate {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<SaveResidualCertificateMutation, SaveResidualCertificateMutationVariables>;
export const ConfirmResidualCertificateDocument = new TypedDocumentString(`
    mutation ConfirmResidualCertificate($id: Long!) {
  confirmResidualCertificate(id: $id) {
    certificate {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ConfirmResidualCertificateMutation, ConfirmResidualCertificateMutationVariables>;
export const RecordResidualHandoverDocument = new TypedDocumentString(`
    mutation RecordResidualHandover($id: Long!, $to: ResidualDisabilityCertificateHandedTo!, $on: Date!, $accidentInsurerId: Long) {
  recordResidualCertificateHandover(
    id: $id
    to: $to
    on: $on
    accidentInsurerId: $accidentInsurerId
  ) {
    certificate {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RecordResidualHandoverMutation, RecordResidualHandoverMutationVariables>;
export const ResidualCertificateDocumentDocument = new TypedDocumentString(`
    query ResidualCertificateDocument($id: Long!) {
  residualCertificate(id: $id) {
    accidentDate
    patientName
    patientBirthDate
    patientAddress
    institutionName
    institutionAddress
    institutionPhoneNumber
    certificate {
      ...ResidualCertificateFields
    }
  }
}
    fragment FindingFields on ResidualDisabilityFinding {
  kind
  site
  movement
  passiveRight
  passiveLeft
  activeRight
  activeLeft
  description
}
fragment ResidualCertificateFields on ResidualCertificateView {
  doctorName
  needsRevision
  certificate {
    id
    version
    status
    symptomFixedOn
    occupation
    diseaseNames
    inpatientDays
    outpatientActualDays
    preExisting
    subjectiveSymptoms
    objectiveFindings
    prospect
    confirmedAt
    handedOn
    handedTo
  }
  findings {
    ...FindingFields
  }
}`) as unknown as TypedDocumentString<ResidualCertificateDocumentQuery, ResidualCertificateDocumentQueryVariables>;
export const InsurerClaimsDocument = new TypedDocumentString(`
    query InsurerClaims {
  insurerClaims {
    isLate
    claimNumber
    patient {
      id
      patientNumber
      name
      kana
    }
    accident {
      id
    }
    insurer {
      id
      name
    }
    month {
      ...AccidentMonthFields
    }
  }
}
    fragment AmountFields on StatementAmounts {
  technical
  medicine
  examination
  other
  total
}
fragment AccidentMonthFields on AccidentMonth {
  treatmentMonth
  scope
  periodStart
  periodEnd
  actualDays
  isOngoing
  billedAmount
  insurerName
  revisedAmount
  difference
  amounts {
    ...AmountFields
  }
  missing {
    kind
    message
    assignee
  }
  route {
    id
    method
    startDate
    endDate
    patientTrafficAccidentId
    copaymentPayer
    trafficAccidentInsurerId
  }
  patientPayment {
    billedAmount
    paidAmount
    insurerPaidAmount
    balance
  }
  statement {
    ...StatementFields
  }
  collection {
    paidAmount
    remainingAmount
    overpaidAmount
    needsHandling
    lateDays
    delay
    payments {
      amount
      isCanceled
      payment {
        id
        paidOn
      }
    }
  }
}
fragment StatementFields on AccidentStatement {
  id
  version
  status
  purpose
  scope
  periodStart
  periodEnd
  actualDays
  technicalPoints
  medicinePoints
  technicalUnitPrice
  medicineUnitPrice
  technicalRatePercent
  examinationAmount
  billedAmount
  sentOn
  dueOn
  needsRevision
  accidentPaymentRouteId
  accidentCertificateId
  trafficAccidentInsurerId
  shortfallHandling
  shortfallReason
}`) as unknown as TypedDocumentString<InsurerClaimsQuery, InsurerClaimsQueryVariables>;
export const ConfirmAccidentStatementsDocument = new TypedDocumentString(`
    mutation ConfirmAccidentStatements($inputs: [AccidentStatementInput!]!) {
  confirmAccidentStatements(inputs: $inputs) {
    paymentRouteId
    scope
    periodStart
    reasons
  }
}
    `) as unknown as TypedDocumentString<ConfirmAccidentStatementsMutation, ConfirmAccidentStatementsMutationVariables>;
export const CancelInsurerPaymentDocument = new TypedDocumentString(`
    mutation CancelInsurerPayment($id: Long!) {
  cancelInsurerPayment(id: $id) {
    payment {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<CancelInsurerPaymentMutation, CancelInsurerPaymentMutationVariables>;
export const RecordIllnessReportDocument = new TypedDocumentString(`
    mutation RecordIllnessReport($routeId: Long!, $on: Date!) {
  recordIllnessReport(routeId: $routeId, on: $on) {
    accident {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RecordIllnessReportMutation, RecordIllnessReportMutationVariables>;
export const RevokeDisclosureConsentDocument = new TypedDocumentString(`
    mutation RevokeDisclosureConsent($id: Long!, $on: Date!) {
  revokeDisclosureConsent(id: $id, on: $on) {
    accident {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RevokeDisclosureConsentMutation, RevokeDisclosureConsentMutationVariables>;
export const RegisterInsurerPaymentDocument = new TypedDocumentString(`
    mutation RegisterInsurerPayment($input: InsurerPaymentInput!) {
  registerInsurerPayment(input: $input) {
    payment {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterInsurerPaymentMutation, RegisterInsurerPaymentMutationVariables>;
export const SettleStatementDifferenceDocument = new TypedDocumentString(`
    mutation SettleStatementDifference($id: Long!, $handling: AccidentStatementShortfallHandling!, $reason: String!) {
  settleStatementDifference(id: $id, handling: $handling, reason: $reason) {
    id
  }
}
    `) as unknown as TypedDocumentString<SettleStatementDifferenceMutation, SettleStatementDifferenceMutationVariables>;
export const DecidePaymentRouteDocument = new TypedDocumentString(`
    mutation DecidePaymentRoute($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!) {
  decidePaymentRoute(
    accidentId: $accidentId
    startDate: $startDate
    input: $input
  ) {
    accident {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<DecidePaymentRouteMutation, DecidePaymentRouteMutationVariables>;
export const SwitchPaymentRouteDocument = new TypedDocumentString(`
    mutation SwitchPaymentRoute($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!, $reason: AccidentPaymentRouteEndReason!, $note: String) {
  switchPaymentRoute(
    accidentId: $accidentId
    startDate: $startDate
    input: $input
    reason: $reason
    note: $note
  ) {
    accident {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<SwitchPaymentRouteMutation, SwitchPaymentRouteMutationVariables>;
export const PreviewRouteSwitchDocument = new TypedDocumentString(`
    query PreviewRouteSwitch($accidentId: Long!, $startDate: Date!, $input: PaymentRouteInput!) {
  previewRouteSwitch(
    accidentId: $accidentId
    startDate: $startDate
    input: $input
  ) {
    blockers
    accountings {
      date
      paidAmount
      isSettledInBatch
    }
    calendars {
      calendar {
        yearMonth
        isLocked
      }
      dates
      paidAmount
    }
    statements {
      hasRest
      statement {
        id
        periodStart
        periodEnd
      }
    }
  }
}
    `) as unknown as TypedDocumentString<PreviewRouteSwitchQuery, PreviewRouteSwitchQueryVariables>;
export const PreviewAccidentStatementDocument = new TypedDocumentString(`
    query PreviewAccidentStatement($input: AccidentStatementInput!) {
  previewAccidentStatement(input: $input) {
    ...AccidentStatementViewFields
  }
}
    fragment AmountFields on StatementAmounts {
  technical
  medicine
  examination
  other
  total
}
fragment StatementFields on AccidentStatement {
  id
  version
  status
  purpose
  scope
  periodStart
  periodEnd
  actualDays
  technicalPoints
  medicinePoints
  technicalUnitPrice
  medicineUnitPrice
  technicalRatePercent
  examinationAmount
  billedAmount
  sentOn
  dueOn
  needsRevision
  accidentPaymentRouteId
  accidentCertificateId
  trafficAccidentInsurerId
  shortfallHandling
  shortfallReason
}
fragment AccidentStatementViewFields on AccidentStatementView {
  amounts {
    ...AmountFields
  }
  statement {
    ...StatementFields
    autoLiabilityStandardId
  }
  header {
    recipientName
    recipientDepartment
    contactPerson
    claimNumber
    policyNumber
    patientName
    patientNumber
    patientBirthDate
    accidentDate
    diseaseNames
    institutionName
    institutionAddress
    institutionPhoneNumber
  }
  lines {
    categoryCode
    name
    remark
    statementColumn
    points
    amount
    times
  }
  missing {
    kind
    message
    assignee
  }
  patientPayment {
    billedAmount
    paidAmount
    balance
  }
  feeInvoice {
    ...InvoiceFields
  }
}
fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<PreviewAccidentStatementQuery, PreviewAccidentStatementQueryVariables>;
export const AccidentStatementDocument = new TypedDocumentString(`
    query AccidentStatement($id: Long!) {
  accidentStatement(id: $id) {
    ...AccidentStatementViewFields
  }
}
    fragment AmountFields on StatementAmounts {
  technical
  medicine
  examination
  other
  total
}
fragment StatementFields on AccidentStatement {
  id
  version
  status
  purpose
  scope
  periodStart
  periodEnd
  actualDays
  technicalPoints
  medicinePoints
  technicalUnitPrice
  medicineUnitPrice
  technicalRatePercent
  examinationAmount
  billedAmount
  sentOn
  dueOn
  needsRevision
  accidentPaymentRouteId
  accidentCertificateId
  trafficAccidentInsurerId
  shortfallHandling
  shortfallReason
}
fragment AccidentStatementViewFields on AccidentStatementView {
  amounts {
    ...AmountFields
  }
  statement {
    ...StatementFields
    autoLiabilityStandardId
  }
  header {
    recipientName
    recipientDepartment
    contactPerson
    claimNumber
    policyNumber
    patientName
    patientNumber
    patientBirthDate
    accidentDate
    diseaseNames
    institutionName
    institutionAddress
    institutionPhoneNumber
  }
  lines {
    categoryCode
    name
    remark
    statementColumn
    points
    amount
    times
  }
  missing {
    kind
    message
    assignee
  }
  patientPayment {
    billedAmount
    paidAmount
    balance
  }
  feeInvoice {
    ...InvoiceFields
  }
}
fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<AccidentStatementQuery, AccidentStatementQueryVariables>;
export const ConfirmAccidentStatementDocument = new TypedDocumentString(`
    mutation ConfirmAccidentStatement($input: AccidentStatementInput!) {
  confirmAccidentStatement(input: $input) {
    statement {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ConfirmAccidentStatementMutation, ConfirmAccidentStatementMutationVariables>;
export const CancelAccidentStatementDocument = new TypedDocumentString(`
    mutation CancelAccidentStatement($id: Long!) {
  cancelAccidentStatement(id: $id) {
    id
  }
}
    `) as unknown as TypedDocumentString<CancelAccidentStatementMutation, CancelAccidentStatementMutationVariables>;
export const RecordStatementSentDocument = new TypedDocumentString(`
    mutation RecordStatementSent($id: Long!, $on: Date!) {
  recordStatementSent(id: $id, on: $on) {
    id
  }
}
    `) as unknown as TypedDocumentString<RecordStatementSentMutation, RecordStatementSentMutationVariables>;
export const ChangeStatementDueDateDocument = new TypedDocumentString(`
    mutation ChangeStatementDueDate($id: Long!, $on: Date!) {
  changeStatementDueDate(id: $id, on: $on) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeStatementDueDateMutation, ChangeStatementDueDateMutationVariables>;
export const StatementCertificateDocument = new TypedDocumentString(`
    query StatementCertificate($id: Long!, $accidentInsurerId: Long) {
  accidentCertificate(id: $id, accidentInsurerId: $accidentInsurerId) {
    ...CertificateDocumentFields
  }
}
    fragment CertificateFields on AccidentCertificateView {
  doctorName
  certificate {
    id
    version
    status
    doctorId
    periodStart
    periodEnd
    treatmentStartedOn
    inpatientFrom
    inpatientTo
    inpatientDays
    outpatientFrom
    outpatientTo
    outpatientActualDays
    course
    findings
    initialConsciousness
    preExisting
    fixationKind
    fixationFrom
    fixationTo
    attendantReason
    attendantFrom
    attendantTo
    residualDisability
    outcome
    healedOn
    confirmedAt
  }
  diseases {
    patientDiseaseId
    displayName
    startedOn
  }
}
fragment CertificateDocumentFields on AccidentCertificateDocument {
  patientName
  patientBirthDate
  patientAddress
  institutionName
  institutionAddress
  institutionPhoneNumber
  certificate {
    ...CertificateFields
  }
}`) as unknown as TypedDocumentString<StatementCertificateQuery, StatementCertificateQueryVariables>;
export const InsurerMailingsDocument = new TypedDocumentString(`
    query InsurerMailings($ids: [Long!]!) {
  insurerMailings(statementIds: $ids) {
    recipientName
    recipientDepartment
    recipientPostalCode
    recipientAddress
    institutionName
    institutionAddress
    institutionPhoneNumber
    totalAmount
    statements {
      ...AccidentStatementViewFields
    }
    certificates {
      ...CertificateDocumentFields
    }
  }
}
    fragment CertificateFields on AccidentCertificateView {
  doctorName
  certificate {
    id
    version
    status
    doctorId
    periodStart
    periodEnd
    treatmentStartedOn
    inpatientFrom
    inpatientTo
    inpatientDays
    outpatientFrom
    outpatientTo
    outpatientActualDays
    course
    findings
    initialConsciousness
    preExisting
    fixationKind
    fixationFrom
    fixationTo
    attendantReason
    attendantFrom
    attendantTo
    residualDisability
    outcome
    healedOn
    confirmedAt
  }
  diseases {
    patientDiseaseId
    displayName
    startedOn
  }
}
fragment AmountFields on StatementAmounts {
  technical
  medicine
  examination
  other
  total
}
fragment StatementFields on AccidentStatement {
  id
  version
  status
  purpose
  scope
  periodStart
  periodEnd
  actualDays
  technicalPoints
  medicinePoints
  technicalUnitPrice
  medicineUnitPrice
  technicalRatePercent
  examinationAmount
  billedAmount
  sentOn
  dueOn
  needsRevision
  accidentPaymentRouteId
  accidentCertificateId
  trafficAccidentInsurerId
  shortfallHandling
  shortfallReason
}
fragment CertificateDocumentFields on AccidentCertificateDocument {
  patientName
  patientBirthDate
  patientAddress
  institutionName
  institutionAddress
  institutionPhoneNumber
  certificate {
    ...CertificateFields
  }
}
fragment AccidentStatementViewFields on AccidentStatementView {
  amounts {
    ...AmountFields
  }
  statement {
    ...StatementFields
    autoLiabilityStandardId
  }
  header {
    recipientName
    recipientDepartment
    contactPerson
    claimNumber
    policyNumber
    patientName
    patientNumber
    patientBirthDate
    accidentDate
    diseaseNames
    institutionName
    institutionAddress
    institutionPhoneNumber
  }
  lines {
    categoryCode
    name
    remark
    statementColumn
    points
    amount
    times
  }
  missing {
    kind
    message
    assignee
  }
  patientPayment {
    billedAmount
    paidAmount
    balance
  }
  feeInvoice {
    ...InvoiceFields
  }
}
fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<InsurerMailingsQuery, InsurerMailingsQueryVariables>;
export const AdministerManuallyDocument = new TypedDocumentString(`
    mutation AdministerManually($taskId: Long!, $input: ManualAdministrationInput!) {
  administerManually(taskId: $taskId, input: $input) {
    status
  }
}
    `) as unknown as TypedDocumentString<AdministerManuallyMutation, AdministerManuallyMutationVariables>;
export const SkipTaskDocument = new TypedDocumentString(`
    mutation SkipTask($taskId: Long!, $reason: String!) {
  skipTask(taskId: $taskId, reason: $reason) {
    status
  }
}
    `) as unknown as TypedDocumentString<SkipTaskMutation, SkipTaskMutationVariables>;
export const CancelAdministrationDocument = new TypedDocumentString(`
    mutation CancelAdministration($taskId: Long!, $reason: String!) {
  cancelAdministration(taskId: $taskId, reason: $reason) {
    status
  }
}
    `) as unknown as TypedDocumentString<CancelAdministrationMutation, CancelAdministrationMutationVariables>;
export const AdministrationHistoryDocument = new TypedDocumentString(`
    query AdministrationHistory($orderId: Long!) {
  administrationHistory(orderId: $orderId) {
    event
    occurredAt
    staffName
    note
    verifiedByBarcode
    rpNumber
    task {
      ...TaskFields
    }
  }
}
    fragment TaskFields on Task {
  id
  orderId
  scheduledDate
  scheduledTime
  timing
}`) as unknown as TypedDocumentString<AdministrationHistoryQuery, AdministrationHistoryQueryVariables>;
export const PrintCodeDocument = new TypedDocumentString(`
    mutation PrintCode($kind: BarcodeLabelKind!, $patientId: Long!, $date: Date!, $taskIds: [Long!]) {
  printLabels(kind: $kind, patientId: $patientId, date: $date, taskIds: $taskIds) {
    label {
      code
    }
  }
}
    `) as unknown as TypedDocumentString<PrintCodeMutation, PrintCodeMutationVariables>;
export const PerformerVerificationDocument = new TypedDocumentString(`
    query PerformerVerification {
  home {
    staff {
      performerVerifiedAt
    }
  }
}
    `) as unknown as TypedDocumentString<PerformerVerificationQuery, PerformerVerificationQueryVariables>;
export const VerifyPerformerDocument = new TypedDocumentString(`
    mutation VerifyPerformer($password: String!) {
  verifyPerformer(password: $password)
}
    `) as unknown as TypedDocumentString<VerifyPerformerMutation, VerifyPerformerMutationVariables>;
export const VerifyAdministrationDocument = new TypedDocumentString(`
    query VerifyAdministration($taskId: Long!, $wristbandCode: String!, $labelCode: String) {
  verifyAdministration(
    taskId: $taskId
    wristbandCode: $wristbandCode
    labelCode: $labelCode
  ) {
    status
  }
}
    `) as unknown as TypedDocumentString<VerifyAdministrationQuery, VerifyAdministrationQueryVariables>;
export const AdministerDocument = new TypedDocumentString(`
    mutation Administer($taskId: Long!, $wristbandCode: String!, $labelCode: String!) {
  administer(
    taskId: $taskId
    wristbandCode: $wristbandCode
    labelCode: $labelCode
  ) {
    status
  }
}
    `) as unknown as TypedDocumentString<AdministerMutation, AdministerMutationVariables>;
export const AiRemainingDocument = new TypedDocumentString(`
    query AiRemaining {
  aiRemaining {
    function
    remaining
  }
}
    `) as unknown as TypedDocumentString<AiRemainingQuery, AiRemainingQueryVariables>;
export const AccidentFeeItemsOnDocument = new TypedDocumentString(`
    query AccidentFeeItemsOn($on: Date!) {
  accidentFeeItems(on: $on) {
    id
    code
    name
    appliesTo
    valueType
    value
    isUpperLimit
  }
}
    `) as unknown as TypedDocumentString<AccidentFeeItemsOnQuery, AccidentFeeItemsOnQueryVariables>;
export const AccountingSetsDocument = new TypedDocumentString(`
    query AccountingSets($patientId: Long!, $on: Date!) {
  orderSets(kind: "会計", patientId: $patientId, on: $on) {
    orderSet {
      id
      name
      accountingScope
    }
    items {
      displayName
    }
  }
}
    `) as unknown as TypedDocumentString<AccountingSetsQuery, AccountingSetsQueryVariables>;
export const AccountingItemsOfSetDocument = new TypedDocumentString(`
    query AccountingItemsOfSet($id: Long!, $on: Date!) {
  accountingItemsOfSet(orderSetId: $id, on: $on) {
    procedureCode
    medicineCode
    equipmentCode
    nonInsuredServiceId
    quantity
  }
}
    `) as unknown as TypedDocumentString<AccountingItemsOfSetQuery, AccountingItemsOfSetQueryVariables>;
export const BillingCombinationsDocument = new TypedDocumentString(`
    query BillingCombinations($patientId: Long!, $on: Date) {
  insuranceCombinations(patientId: $patientId, on: $on) {
    id
    name
    patientHealthInsuranceId
    patientAccidentInsuranceId
    patientTrafficAccidentId
  }
}
    `) as unknown as TypedDocumentString<BillingCombinationsQuery, BillingCombinationsQueryVariables>;
export const InvoiceBatchDocument = new TypedDocumentString(`
    query InvoiceBatch($id: Long!) {
  invoiceBatch(id: $id) {
    succeeded
    failed
    remaining
    batch {
      id
      kind
      status
    }
    lines {
      item {
        id
        result
        errorMessage
      }
      patient {
        name
      }
      yearMonth
    }
  }
}
    `) as unknown as TypedDocumentString<InvoiceBatchQuery, InvoiceBatchQueryVariables>;
export const StopInvoiceBatchDocument = new TypedDocumentString(`
    mutation StopInvoiceBatch($id: Long!) {
  stopInvoiceBatch(id: $id) {
    remaining
  }
}
    `) as unknown as TypedDocumentString<StopInvoiceBatchMutation, StopInvoiceBatchMutationVariables>;
export const ConsentChoicesDocument = new TypedDocumentString(`
    query ConsentChoices($patientId: Long!, $on: Date!) {
  nonInsuredServices(on: $on) {
    id
    name
    priceWithTax
    selectiveKind
    needsConsent
  }
  hospitalizations(patientId: $patientId) {
    hospitalization {
      id
      status
    }
    ward {
      name
    }
    room {
      name
    }
  }
}
    `) as unknown as TypedDocumentString<ConsentChoicesQuery, ConsentChoicesQueryVariables>;
export const UninsuredChargeCheckDocument = new TypedDocumentString(`
    query UninsuredChargeCheck($input: UninsuredExplanationInput!) {
  uninsuredChargeCheck(input: $input) {
    service {
      id
      name
    }
    canCollect
    reasons
    explanation
  }
}
    `) as unknown as TypedDocumentString<UninsuredChargeCheckQuery, UninsuredChargeCheckQueryVariables>;
export const ExplainUninsuredChargesDocument = new TypedDocumentString(`
    mutation ExplainUninsuredCharges($input: UninsuredExplanationInput!) {
  explainUninsuredCharges(input: $input) {
    state
  }
}
    `) as unknown as TypedDocumentString<ExplainUninsuredChargesMutation, ExplainUninsuredChargesMutationVariables>;
export const UninsuredConsentsDocument = new TypedDocumentString(`
    query UninsuredConsents($patientId: Long!) {
  uninsuredConsents(patientId: $patientId) {
    serviceName
    roomName
    explainedByName
    state
    consent {
      id
      amount
      explainedAt
      consentedOn
      revokedOn
      notCollectedReason
    }
  }
}
    `) as unknown as TypedDocumentString<UninsuredConsentsQuery, UninsuredConsentsQueryVariables>;
export const UninsuredConsentFormDocument = new TypedDocumentString(`
    query UninsuredConsentForm($ids: [Long!]!) {
  uninsuredConsentForm(ids: $ids)
}
    `) as unknown as TypedDocumentString<UninsuredConsentFormQuery, UninsuredConsentFormQueryVariables>;
export const RecordUninsuredConsentDocument = new TypedDocumentString(`
    mutation RecordUninsuredConsent($ids: [Long!]!, $fileId: Long!, $consentedOn: Date) {
  recordUninsuredConsent(
    ids: $ids
    patientFileId: $fileId
    consentedOn: $consentedOn
  ) {
    state
  }
}
    `) as unknown as TypedDocumentString<RecordUninsuredConsentMutation, RecordUninsuredConsentMutationVariables>;
export const DeclineUninsuredConsentDocument = new TypedDocumentString(`
    mutation DeclineUninsuredConsent($ids: [Long!]!, $reason: String!) {
  declineUninsuredConsent(ids: $ids, reason: $reason) {
    state
  }
}
    `) as unknown as TypedDocumentString<DeclineUninsuredConsentMutation, DeclineUninsuredConsentMutationVariables>;
export const RevokeUninsuredConsentDocument = new TypedDocumentString(`
    mutation RevokeUninsuredConsent($id: Long!, $revokedOn: Date) {
  revokeUninsuredConsent(id: $id, revokedOn: $revokedOn) {
    state
  }
}
    `) as unknown as TypedDocumentString<RevokeUninsuredConsentMutation, RevokeUninsuredConsentMutationVariables>;
export const OutpatientDocumentsDocument = new TypedDocumentString(`
    query OutpatientDocuments($sessionId: Long!, $kinds: [OutpatientDocumentKind!]) {
  outpatientDocuments(sessionId: $sessionId, kinds: $kinds) {
    receipt {
      header {
        ...DocumentHeader
      }
      issuedOn
      charges {
        insuranceName
        points
        burdenRate
        amount
        yenPerPoint
        accident {
          __typename
        }
      }
      sections {
        section
        points
      }
      totalPoints
      insuranceAmount
      privateLines {
        ...PrivateLines
      }
      discountAmount
      totalAmount
      paidAmount
      balance
      balanceKind
      paidAt
    }
    statement {
      header {
        ...DocumentHeader
      }
      lines {
        section
        names
        points
        times
      }
      totalPoints
      privateLines {
        ...PrivateLines
      }
      insuranceAmount
    }
    prescriptions {
      ...PrescriptionSheet
    }
    medicineInformation {
      ...MedicineLines
    }
    medicineNotebook {
      ...MedicineLines
    }
  }
}
    fragment DocumentHeader on DocumentHeader {
  institutionName
  institutionAddress
  institutionPhoneNumber
  patientNumber
  patientName
  visitedOn
  doctorName
}
fragment PrivateLines on PrivateLine {
  name
  amount
  taxAmount
}
fragment MedicineLines on MedicineDocument {
  header {
    ...DocumentHeader
  }
  medicines {
    name
    dose
    usage
    amount
    comment
  }
}
fragment PrescriptionSheet on PrescriptionSheet {
  title
  exchangeNumber
  institutionName
  institutionAddress
  institutionPhoneNumber
  patientName
  patientBirthDate
  patientAddress
  doctorName
  narcoticLicenseNumber
  issuedOn
  validUntil
  refillCount
  insurerNumber
  insuranceSymbol
  insuranceNumber
  relationship
  subsidies {
    payerNumber
    recipientNumber
  }
  lines
  remarks
}`) as unknown as TypedDocumentString<OutpatientDocumentsQuery, OutpatientDocumentsQueryVariables>;
export const InpatientReceiptDocument = new TypedDocumentString(`
    query InpatientReceipt($paymentId: Long!) {
  inpatientReceipt(paymentId: $paymentId) {
    invoice {
      ...InpatientDocument
    }
    methodName
    paidAt
    receivedAmount
    paidAmount
    balance
    balanceKind
  }
}
    fragment PrivateLines on PrivateLine {
  name
  amount
  taxAmount
}
fragment InpatientDocument on InpatientInvoiceDocument {
  invoiceId
  institutionName
  institutionAddress
  institutionPhoneNumber
  patientNumber
  patientName
  departmentName
  yearMonth
  from
  to
  issuedOn
  charges {
    insuranceName
    points
    burdenRate
    insuranceAmount
    yenPerPoint
    accident {
      __typename
    }
  }
  sections {
    section
    points
  }
  totalPoints
  insuranceAmount
  mealAmount
  privateLines {
    ...PrivateLines
  }
  discountAmount
  totalAmount
}`) as unknown as TypedDocumentString<InpatientReceiptQuery, InpatientReceiptQueryVariables>;
export const AccidentReceiptDocument = new TypedDocumentString(`
    query AccidentReceipt($paymentId: Long!) {
  accidentInvoiceReceipt(paymentId: $paymentId) {
    institutionName
    institutionAddress
    institutionPhoneNumber
    patientNumber
    patientName
    issuedOn
    periodStart
    periodEnd
    lines {
      name
      amount
    }
    discountAmount
    totalAmount
    receivedAmount
    methodName
    paidAt
    balance
    balanceKind
  }
}
    `) as unknown as TypedDocumentString<AccidentReceiptQuery, AccidentReceiptQueryVariables>;
export const SettlementReceiptDocument = new TypedDocumentString(`
    query SettlementReceipt($id: Long!) {
  settlementReceipt(id: $id) {
    institutionName
    institutionAddress
    institutionPhoneNumber
    patientNumber
    patientName
    methodName
    settlement {
      totalAmount
      settledAt
      periodFrom
      periodTo
    }
    lines {
      sessionId
      visitedOn
      visitKind
      invoice {
        amount
      }
    }
  }
}
    `) as unknown as TypedDocumentString<SettlementReceiptQuery, SettlementReceiptQueryVariables>;
export const ExportInvoiceBalancesDocument = new TypedDocumentString(`
    query ExportInvoiceBalances($scope: CollectionScope!, $from: Date!, $to: Date!) {
  exportInvoiceBalances(scope: $scope, from: $from, to: $to)
}
    `) as unknown as TypedDocumentString<ExportInvoiceBalancesQuery, ExportInvoiceBalancesQueryVariables>;
export const InpatientCollectionsDocument = new TypedDocumentString(`
    query InpatientCollections($yearMonth: String!) {
  inpatientCollections(yearMonth: $yearMonth) {
    state
    calendar {
      id
      hospitalizationId
    }
    patient {
      id
      patientNumber
      name
      kana
    }
    invoice {
      ...InvoiceFields
    }
  }
}
    fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<InpatientCollectionsQuery, InpatientCollectionsQueryVariables>;
export const StartPaymentBatchDocument = new TypedDocumentString(`
    mutation StartPaymentBatch($invoiceIds: [Long!]!, $paymentMethodId: Long) {
  startInpatientPaymentBatch(
    invoiceIds: $invoiceIds
    paymentMethodId: $paymentMethodId
  ) {
    batch {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<StartPaymentBatchMutation, StartPaymentBatchMutationVariables>;
export const PendingMachinePaymentsDocument = new TypedDocumentString(`
    query PendingMachinePayments {
  pendingMachinePayments {
    sentAmount
    sentAt
    paidAmount
    patient {
      id
      patientNumber
      name
      kana
    }
    invoice {
      ...InvoiceFields
    }
  }
}
    fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<PendingMachinePaymentsQuery, PendingMachinePaymentsQueryVariables>;
export const HandleOrderCostDocument = new TypedDocumentString(`
    mutation HandleOrderCost($accountingId: Long!, $orderId: Long!, $resolution: CostSyncConflictResolution!) {
  handleOrderCost(
    sessionAccountingId: $accountingId
    orderId: $orderId
    resolution: $resolution
  ) {
    canConfirm
  }
}
    `) as unknown as TypedDocumentString<HandleOrderCostMutation, HandleOrderCostMutationVariables>;
export const OutpatientBillingsDocument = new TypedDocumentString(`
    query OutpatientBillings($from: Date!, $to: Date!) {
  outpatientBillings(from: $from, to: $to) {
    state
    redProblems
    accounting {
      id
    }
    session {
      id
      scheduledAt
    }
    patient {
      id
      patientNumber
      name
      kana
    }
    invoice {
      ...InvoiceFields
    }
  }
}
    fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<OutpatientBillingsQuery, OutpatientBillingsQueryVariables>;
export const InvoiceSessionsDocument = new TypedDocumentString(`
    query InvoiceSessions($patientId: Long!) {
  patientInvoices(patientId: $patientId) {
    invoice {
      invoice {
        id
      }
    }
    session {
      id
      scheduledAt
    }
  }
}
    `) as unknown as TypedDocumentString<InvoiceSessionsQuery, InvoiceSessionsQueryVariables>;
export const SessionAccountingDocument = new TypedDocumentString(`
    query SessionAccounting($sessionId: Long!) {
  sessionAccounting(sessionId: $sessionId) {
    canConfirm
    totalPoints
    insuranceAmount
    privateAmount
    patientAmount
    accounting {
      id
      status
      visitKind
    }
    session {
      id
      status
      scheduledAt
      doctorId
      patientId
    }
    charges {
      insuranceCombinationId
      insuranceName
      points
      amount
      isLimited
      yenPerPoint
      accident {
        ...AccidentChargeFields
      }
    }
    specialCharges {
      kind
      medicineNames
      total
    }
    units {
      ...UnitFields
    }
    unimportedOrders {
      orderId
      kind
      reason
      isOtherDepartment
    }
    conflicts {
      orderId
      kind
      isCanceled
      conflict {
        reason
      }
    }
    problems {
      ...ProblemFields
    }
    invoice {
      ...InvoiceFields
    }
  }
  outpatientRecord(sessionId: $sessionId) {
    record {
      id
      content
    }
  }
}
    fragment AccidentChargeFields on AccidentCharge {
  method
  payer
  copayment
  amounts {
    technical
    medicine
    examination
    other
    total
  }
}
fragment ItemFields on CalculationItemView {
  code
  name
  feeAmount
  isExcluded
  item {
    id
    quantity
    commentMasterId
    commentValue
    medicalProcedureMasterId
    bundledBy
    ratePercent
    specialCharge
    origin
    mealFeeId
    accidentFeeItemId
    statementColumn
    isColumnManual
  }
}
fragment UnitFields on CalculationUnitView {
  insuranceName
  isCommentOnly
  orderId
  totalPoints
  unit {
    id
    categoryCode
    claimType
    insuranceCombinationId
    departmentId
    isAutoCalculated
    accidentSite
    points
    feeAmount
    times
  }
  items {
    ...ItemFields
  }
}
fragment ProblemFields on AccountingProblemReport {
  id
  severity
  message
  isDismissed
  serviceDate
  hintKey
}
fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<SessionAccountingQuery, SessionAccountingQueryVariables>;
export const AccountingRevisionsDocument = new TypedDocumentString(`
    query AccountingRevisions($accountingId: Long!) {
  accountingRevisions(sessionAccountingId: $accountingId) {
    ...RevisionFields
  }
}
    fragment RevisionFields on AccountingRevisionView {
  staffName
  revision {
    id
    editedAt
    trigger
    pointDifference
  }
}`) as unknown as TypedDocumentString<AccountingRevisionsQuery, AccountingRevisionsQueryVariables>;
export const OpenSessionAccountingDocument = new TypedDocumentString(`
    mutation OpenSessionAccounting($sessionId: Long!) {
  openSessionAccounting(sessionId: $sessionId) {
    canConfirm
  }
}
    `) as unknown as TypedDocumentString<OpenSessionAccountingMutation, OpenSessionAccountingMutationVariables>;
export const AddCalculationUnitDocument = new TypedDocumentString(`
    mutation AddCalculationUnit($accountingId: Long!, $input: CalculationUnitInput!) {
  addCalculationUnit(sessionAccountingId: $accountingId, input: $input) {
    canConfirm
  }
}
    `) as unknown as TypedDocumentString<AddCalculationUnitMutation, AddCalculationUnitMutationVariables>;
export const UpdateCalculationUnitDocument = new TypedDocumentString(`
    mutation UpdateCalculationUnit($id: Long!, $input: CalculationUnitChangeInput!) {
  updateCalculationUnit(calculationUnitId: $id, input: $input) {
    canConfirm
  }
}
    `) as unknown as TypedDocumentString<UpdateCalculationUnitMutation, UpdateCalculationUnitMutationVariables>;
export const UpdateCalculationItemDocument = new TypedDocumentString(`
    mutation UpdateCalculationItem($id: Long!, $quantity: Decimal, $commentValue: String, $removesRate: Boolean) {
  updateCalculationItem(
    calculationItemId: $id
    quantity: $quantity
    commentValue: $commentValue
    removesRate: $removesRate
  ) {
    canConfirm
  }
}
    `) as unknown as TypedDocumentString<UpdateCalculationItemMutation, UpdateCalculationItemMutationVariables>;
export const RemoveCalculationItemsDocument = new TypedDocumentString(`
    mutation RemoveCalculationItems($ids: [Long!]!) {
  removeCalculationItems(calculationItemIds: $ids) {
    canConfirm
  }
}
    `) as unknown as TypedDocumentString<RemoveCalculationItemsMutation, RemoveCalculationItemsMutationVariables>;
export const ChangeVisitKindDocument = new TypedDocumentString(`
    mutation ChangeVisitKind($accountingId: Long!, $visitKind: SessionAccountingVisitKind!) {
  changeVisitKind(sessionAccountingId: $accountingId, visitKind: $visitKind) {
    canConfirm
  }
}
    `) as unknown as TypedDocumentString<ChangeVisitKindMutation, ChangeVisitKindMutationVariables>;
export const ReimportSessionAccountingDocument = new TypedDocumentString(`
    mutation ReimportSessionAccounting($accountingId: Long!) {
  reimportSessionAccounting(sessionAccountingId: $accountingId) {
    canConfirm
  }
}
    `) as unknown as TypedDocumentString<ReimportSessionAccountingMutation, ReimportSessionAccountingMutationVariables>;
export const ConfirmSessionAccountingDocument = new TypedDocumentString(`
    mutation ConfirmSessionAccounting($accountingId: Long!, $overriddenAmount: Decimal, $usesCalculatedAmount: Boolean) {
  confirmSessionAccounting(
    sessionAccountingId: $accountingId
    overriddenAmount: $overriddenAmount
    usesCalculatedAmount: $usesCalculatedAmount
  ) {
    difference
    sessionAccounting {
      invoice {
        invoice {
          id
        }
      }
    }
  }
}
    `) as unknown as TypedDocumentString<ConfirmSessionAccountingMutation, ConfirmSessionAccountingMutationVariables>;
export const CancelAccountingConfirmationDocument = new TypedDocumentString(`
    mutation CancelAccountingConfirmation($accountingId: Long!) {
  cancelAccountingConfirmation(sessionAccountingId: $accountingId) {
    canConfirm
  }
}
    `) as unknown as TypedDocumentString<CancelAccountingConfirmationMutation, CancelAccountingConfirmationMutationVariables>;
export const BillingVisitsDocument = new TypedDocumentString(`
    query BillingVisits($patientId: Long!, $after: SessionPositionInput) {
  patientAccountings(patientId: $patientId, after: $after) {
    hasMore
    accountings {
      session {
        id
        scheduledAt
        status
        visitPurposeId
      }
      totalPoints
      accounting {
        status
      }
      invoice {
        ...InvoiceFields
      }
    }
  }
}
    fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<BillingVisitsQuery, BillingVisitsQueryVariables>;
export const BillingStaysDocument = new TypedDocumentString(`
    query BillingStays($patientId: Long!) {
  hospitalizations(patientId: $patientId) {
    hospitalization {
      id
      admittedOn
      dischargedOn
    }
  }
}
    `) as unknown as TypedDocumentString<BillingStaysQuery, BillingStaysQueryVariables>;
export const StayMonthsDocument = new TypedDocumentString(`
    query StayMonths($hospitalizationId: Long!) {
  costCalendars(hospitalizationId: $hospitalizationId) {
    id
    yearMonth
  }
}
    `) as unknown as TypedDocumentString<StayMonthsQuery, StayMonthsQueryVariables>;
export const PatientInvoicesDocument = new TypedDocumentString(`
    query PatientInvoices($patientId: Long!) {
  patientInvoices(patientId: $patientId) {
    calendar {
      id
    }
    accidentStatement {
      id
      periodStart
      periodEnd
      scope
    }
    invoice {
      ...InvoiceFields
    }
  }
}
    fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<PatientInvoicesQuery, PatientInvoicesQueryVariables>;
export const InvoicePaymentsDocument = new TypedDocumentString(`
    query InvoicePayments($invoiceId: Long!) {
  invoicePayments(invoiceId: $invoiceId) {
    patient {
      id
      patientNumber
      name
    }
    invoice {
      ...InvoiceFields
      specialCharges {
        id
        kind
        amount
        taxAmount
      }
    }
    insuranceAmount
    mealAmount
    privateAmount
    allocation {
      insuranceUnpaid
      privateUnpaid
    }
    payments {
      methodName
      receiverName
      isCanceled
      payment {
        id
        amount
        paidAt
        paymentMethodId
        batchSettlementId
        canceledPaymentId
        receivedBy
      }
    }
    pastUnpaid
    pastOverpaid
    defaultPaymentMethodId
  }
}
    fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<InvoicePaymentsQuery, InvoicePaymentsQueryVariables>;
export const RegisterPaymentDocument = new TypedDocumentString(`
    mutation RegisterPayment($invoiceId: Long!, $input: PaymentInput!) {
  registerPayment(invoiceId: $invoiceId, input: $input) {
    pastUnpaid
  }
}
    `) as unknown as TypedDocumentString<RegisterPaymentMutation, RegisterPaymentMutationVariables>;
export const UpdatePaymentDocument = new TypedDocumentString(`
    mutation UpdatePayment($id: Long!, $input: PaymentInput!) {
  updatePayment(paymentId: $id, input: $input) {
    pastUnpaid
  }
}
    `) as unknown as TypedDocumentString<UpdatePaymentMutation, UpdatePaymentMutationVariables>;
export const CancelPaymentDocument = new TypedDocumentString(`
    mutation CancelPayment($id: Long!) {
  cancelPayment(paymentId: $id) {
    pastUnpaid
  }
}
    `) as unknown as TypedDocumentString<CancelPaymentMutation, CancelPaymentMutationVariables>;
export const DeletePaymentDocument = new TypedDocumentString(`
    mutation DeletePayment($id: Long!) {
  deletePayment(paymentId: $id) {
    pastUnpaid
  }
}
    `) as unknown as TypedDocumentString<DeletePaymentMutation, DeletePaymentMutationVariables>;
export const SetInvoiceDiscountDocument = new TypedDocumentString(`
    mutation SetInvoiceDiscount($invoiceId: Long!, $amount: Decimal!) {
  setInvoiceDiscount(invoiceId: $invoiceId, amount: $amount) {
    pastUnpaid
  }
}
    `) as unknown as TypedDocumentString<SetInvoiceDiscountMutation, SetInvoiceDiscountMutationVariables>;
export const SendToPaymentMachineDocument = new TypedDocumentString(`
    mutation SendToPaymentMachine($invoiceId: Long!) {
  sendToPaymentMachine(invoiceId: $invoiceId) {
    pastUnpaid
  }
}
    `) as unknown as TypedDocumentString<SendToPaymentMachineMutation, SendToPaymentMachineMutationVariables>;
export const PayAtSimulatedMachineDocument = new TypedDocumentString(`
    mutation PayAtSimulatedMachine($invoiceId: Long!) {
  payAtSimulatedMachine(invoiceId: $invoiceId)
}
    `) as unknown as TypedDocumentString<PayAtSimulatedMachineMutation, PayAtSimulatedMachineMutationVariables>;
export const ReceivePaymentMachineResultDocument = new TypedDocumentString(`
    mutation ReceivePaymentMachineResult($invoiceId: Long!) {
  receivePaymentMachineResult(invoiceId: $invoiceId) {
    pastUnpaid
  }
}
    `) as unknown as TypedDocumentString<ReceivePaymentMachineResultMutation, ReceivePaymentMachineResultMutationVariables>;
export const SetInvoiceExcludedDocument = new TypedDocumentString(`
    mutation SetInvoiceExcluded($invoiceId: Long!, $isExcluded: Boolean!) {
  setInvoiceExcludedFromCollection(invoiceId: $invoiceId, isExcluded: $isExcluded) {
    pastUnpaid
  }
}
    `) as unknown as TypedDocumentString<SetInvoiceExcludedMutation, SetInvoiceExcludedMutationVariables>;
export const PaymentMethodsDocument = new TypedDocumentString(`
    query PaymentMethods {
  paymentMethods {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<PaymentMethodsQuery, PaymentMethodsQueryVariables>;
export const DismissProblemDocument = new TypedDocumentString(`
    mutation DismissProblem($id: Long!, $isDismissed: Boolean!) {
  dismissAccountingProblem(id: $id, isDismissed: $isDismissed) {
    id
  }
}
    `) as unknown as TypedDocumentString<DismissProblemMutation, DismissProblemMutationVariables>;
export const BatchSettlementsDocument = new TypedDocumentString(`
    query BatchSettlements($patientId: Long!) {
  batchSettlements(patientId: $patientId) {
    id
    periodFrom
    periodTo
    settledAt
    canceledAt
    totalAmount
  }
}
    `) as unknown as TypedDocumentString<BatchSettlementsQuery, BatchSettlementsQueryVariables>;
export const SettlementCandidatesDocument = new TypedDocumentString(`
    query SettlementCandidates($patientId: Long!, $from: Date!, $to: Date!) {
  settlementCandidates(patientId: $patientId, from: $from, to: $to) {
    totalAmount
    lines {
      sessionId
      visitedOn
      visitKind
      invoice {
        balance
      }
    }
    excluded {
      sessionId
      visitedOn
      amount
      reason
    }
  }
}
    `) as unknown as TypedDocumentString<SettlementCandidatesQuery, SettlementCandidatesQueryVariables>;
export const SettleInvoicesDocument = new TypedDocumentString(`
    mutation SettleInvoices($patientId: Long!, $from: Date!, $to: Date!, $methodId: Long!, $total: Decimal!) {
  settleInvoices(
    patientId: $patientId
    from: $from
    to: $to
    paymentMethodId: $methodId
    confirmedTotal: $total
  ) {
    settlement {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<SettleInvoicesMutation, SettleInvoicesMutationVariables>;
export const CancelBatchSettlementDocument = new TypedDocumentString(`
    mutation CancelBatchSettlement($id: Long!) {
  cancelBatchSettlement(id: $id) {
    id
  }
}
    `) as unknown as TypedDocumentString<CancelBatchSettlementMutation, CancelBatchSettlementMutationVariables>;
export const TravelInsuranceStatementDocument = new TypedDocumentString(`
    query TravelInsuranceStatement($sessionId: Long!) {
  travelInsuranceStatement(sessionId: $sessionId) {
    institutionName
    institutionAddress
    institutionPhoneNumber
    patientNumber
    romanName
    officialName
    birthDate
    visitedOn
    issuedOn
    lines {
      section
      sectionInEnglish
      amount
    }
    diseaseNames
    totalAmount
    paidAmount
  }
}
    `) as unknown as TypedDocumentString<TravelInsuranceStatementQuery, TravelInsuranceStatementQueryVariables>;
export const SaveTravelInsuranceStatementDocument = new TypedDocumentString(`
    mutation SaveTravelInsuranceStatement($sessionId: Long!) {
  saveTravelInsuranceStatement(sessionId: $sessionId) {
    id
  }
}
    `) as unknown as TypedDocumentString<SaveTravelInsuranceStatementMutation, SaveTravelInsuranceStatementMutationVariables>;
export const ChangeStatementColumnDocument = new TypedDocumentString(`
    mutation ChangeStatementColumn($itemId: Long!, $column: StatementColumn) {
  changeStatementColumn(calculationItemId: $itemId, column: $column)
}
    `) as unknown as TypedDocumentString<ChangeStatementColumnMutation, ChangeStatementColumnMutationVariables>;
export const PatientCalendarDocument = new TypedDocumentString(`
    query PatientCalendar($patientId: Long!, $from: Date!, $to: Date!) {
  patientCalendar(patientId: $patientId, from: $from, to: $to) {
    undatedOrderCount
    days {
      date
      dayNumber
    }
    rows {
      doctorName
      startDate
      endDate
      isOpenEnded
      order {
        id
        kind
        status
        startDate
        endDate
        note
      }
      rp {
        ...RpFields
      }
      content {
        ...OrderContentFields
      }
      doses {
        status
        performerName
        task {
          ...TaskFields
        }
        record {
          ...AdministrationFields
        }
      }
    }
    receptions {
      orderId
      reception {
        id
        performedAt
      }
    }
    rehabilitations {
      record {
        id
        orderId
        startedAt
        isDeleted
      }
    }
    documents {
      typeName
      authorName
      document {
        id
        performedAt
        content
      }
    }
    measurements {
      categoryName
      item {
        id
        name
        unit
        inputType
      }
      normalRange {
        lowerLimit
        upperLimit
      }
      values {
        measurementRecordId
        recordedAt
        recordedByName
        value
        abnormalFlag
        memo
      }
    }
    labTestResults {
      name
      rows {
        labTest {
          id
          name
          unit
        }
        cells {
          orderId
          testedOn
          result {
            value
            abnormalFlag
          }
        }
      }
    }
    latestBefore {
      subject
      name
      date
    }
  }
}
    fragment TaskFields on Task {
  id
  orderId
  scheduledDate
  scheduledTime
  timing
}
fragment AdministrationFields on AdministrationRecord {
  performedAt
  verifiedByBarcode
  comment
}
fragment RpFields on RpView {
  usageName
  rp {
    id
    rpNumber
    dosageForm
    prescriptionType
    dispensing
    dosageUsageId
    usageNote
    isAsNeeded
    days
    repeatCount
    intervalDays
    isExcludedFromPolypharmacy
    dispensingInstruction
    bodySite
    excessReason
    injectionTechnique
    infusionRate
    isSlidingScale
    discontinuedFrom
  }
  timings {
    scheduledTime
    timing
  }
  items {
    code
    name
    isNarcotic
    item {
      id
      facilityMedicineId
      equipmentMasterId
      dose
      unit
      billingQuantity
      isBroughtIn
      isWardStock
      genericSubstitution
      noSubstitutionReason
      selectedTreatmentReason
      comment
      isCommentPrinted
    }
    otcSimilarJudgement {
      result
      exemptReason
      evidence
      useStartedOn
    }
  }
}
fragment OrderContentFields on OrderContent {
  __typename
  ... on Prescription {
    rps {
      ...RpFields
    }
  }
  ... on Injection {
    rps {
      ...RpFields
    }
  }
  ... on LabTestContent {
    tests: items {
      item {
        isUrgent
      }
      labTest {
        id
        name
      }
    }
  }
  ... on PhysiologicalContent {
    procedures: items {
      item {
        comment
      }
      procedure {
        code
        name
      }
    }
  }
  ... on ImagingContent {
    imaging: detail {
      imagingDeviceId
      modality
      bodyPartOptionId
      bodyPart
      laterality
      directions
      imageCount
      condition
      contrastMethod
      contrastMedicineId
      contrastQuantity
      supplement
    }
    contrastMedicine {
      id
      name
      unit
    }
  }
  ... on RehabilitationContent {
    rehabilitation: detail {
      diseaseCategory
      patientDiseaseId
      startReason
      startDateForLimit
      hasPt
      hasOt
      hasSt
      ptContent
      otContent
      stContent
      complication
      contraindication
      goal
      location
      planEvaluatedOn
      additionTarget
      additionStartReason
      additionStartDate
      earlyAdditionAdmissionDate
      previousAdmissionDate
      isTransferredIn
    }
    disease {
      displayName
    }
    acutePeriods {
      state
      isSuspected
      startedOn
      endedOn
    }
    additionPeriods {
      addition
      to
    }
  }
  ... on MealContent {
    meal: detail {
      startTiming
      endTiming
      dietItemId
      specialDietKind
      specialDietDisease
      isOnlyTubeProduct
      stapleItemId
      sideItemId
      tubeItemId
      drinkItemId
      caution
    }
    diet {
      name
    }
    staple {
      name
    }
    side {
      name
    }
    tube {
      name
    }
    drink {
      name
    }
  }
  ... on AccountingRequestContent {
    undecided {
      sectionCode
      name
      choiceValues
      quantity
      note
    }
    requests: items {
      code
      name
      item {
        medicalProcedureMasterId
        facilityMedicineId
        equipmentMasterId
        nonInsuredServiceId
        quantity
        minutes
        note
      }
    }
  }
  ... on TransfusionContent {
    transfusion: detail {
      facilityMedicineId
      product
      units
      scheduledTime
      bloodTypeConfirmed
      consentFileId
      emergencyReason
    }
    bags
    medicine {
      unit
    }
  }
}`) as unknown as TypedDocumentString<PatientCalendarQuery, PatientCalendarQueryVariables>;
export const AccidentInsuranceMonthsDocument = new TypedDocumentString(`
    query AccidentInsuranceMonths($patientId: Long!) {
  accidentInsuranceMonths(patientId: $patientId) {
    insurance {
      id
      injuredOn
    }
    months {
      id
      yearMonth
      scope
      outcome
      newOrContinued
      periodStart
      periodEnd
      actualDays
      claimCount
    }
  }
}
    `) as unknown as TypedDocumentString<AccidentInsuranceMonthsQuery, AccidentInsuranceMonthsQueryVariables>;
export const SuggestAccidentMonthDocument = new TypedDocumentString(`
    query SuggestAccidentMonth($id: Long!, $scope: AccidentInsuranceMonthScope, $yearMonth: String!) {
  suggestAccidentInsuranceMonth(
    accidentInsuranceId: $id
    scope: $scope
    yearMonth: $yearMonth
  ) {
    outcome
    newOrContinued
    periodStart
    periodEnd
    claimCount
  }
}
    `) as unknown as TypedDocumentString<SuggestAccidentMonthQuery, SuggestAccidentMonthQueryVariables>;
export const SaveAccidentMonthDocument = new TypedDocumentString(`
    mutation SaveAccidentMonth($id: Long!, $input: AccidentMonthInput!) {
  saveAccidentInsuranceMonth(accidentInsuranceId: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<SaveAccidentMonthMutation, SaveAccidentMonthMutationVariables>;
export const DecideAdjustmentDocument = new TypedDocumentString(`
    mutation DecideAdjustment($id: Long!, $decision: ReviewAdjustmentDecision!, $reason: String) {
  decideReviewAdjustment(id: $id, decision: $decision, reason: $reason) {
    isProcessed
  }
}
    `) as unknown as TypedDocumentString<DecideAdjustmentMutation, DecideAdjustmentMutationVariables>;
export const ConfirmReviewedInsurerDocument = new TypedDocumentString(`
    mutation ConfirmReviewedInsurer($id: Long!, $input: InsurerConfirmationInput) {
  confirmReviewedInsurer(id: $id, input: $input) {
    isProcessed
  }
}
    `) as unknown as TypedDocumentString<ConfirmReviewedInsurerMutation, ConfirmReviewedInsurerMutationVariables>;
export const ReviewMatchCandidatesDocument = new TypedDocumentString(`
    query ReviewMatchCandidates($id: Long!) {
  reviewMatchCandidates(adjustmentId: $id) {
    insuranceName
    patient {
      patientNumber
      name
    }
    receipt {
      id
      totalPoints
    }
  }
}
    `) as unknown as TypedDocumentString<ReviewMatchCandidatesQuery, ReviewMatchCandidatesQueryVariables>;
export const MatchReviewAdjustmentDocument = new TypedDocumentString(`
    mutation MatchReviewAdjustment($id: Long!, $receiptId: Long!) {
  matchReviewAdjustment(id: $id, receiptId: $receiptId) {
    isProcessed
  }
}
    `) as unknown as TypedDocumentString<MatchReviewAdjustmentMutation, MatchReviewAdjustmentMutationVariables>;
export const ClaimFilesDocument = new TypedDocumentString(`
    query ClaimFiles($claimMonth: String!) {
  claimFiles(claimMonth: $claimMonth) {
    ...ClaimFileFields
  }
}
    fragment ClaimFileFields on ClaimFileView {
  deadline
  file {
    id
    payer
    purpose
    scope
    status
    fileName
    storageKey
    laborOffice
    receiptCount
    totalPoints
    generatedAt
    submittedAt
    resultMessage
    returnFileId
  }
  problems {
    isExcluded
    patient {
      id
      patientNumber
      name
    }
    error {
      id
      kind
      message
    }
  }
}`) as unknown as TypedDocumentString<ClaimFilesQuery, ClaimFilesQueryVariables>;
export const MonthReceiptsDocument = new TypedDocumentString(`
    query MonthReceipts($claimMonth: String!) {
  receipts(claimMonth: $claimMonth) {
    receipts {
      patient {
        id
      }
      receipt {
        id
        status
      }
    }
  }
}
    `) as unknown as TypedDocumentString<MonthReceiptsQuery, MonthReceiptsQueryVariables>;
export const StartClaimFileDocument = new TypedDocumentString(`
    mutation StartClaimFile($claimMonth: String!, $payer: UkeFilePayer!, $purpose: UkeFilePurpose!, $scope: UkeFileScope) {
  startClaimFile(
    claimMonth: $claimMonth
    payer: $payer
    purpose: $purpose
    scope: $scope
  ) {
    file {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<StartClaimFileMutation, StartClaimFileMutationVariables>;
export const StartAccidentClaimFilesDocument = new TypedDocumentString(`
    mutation StartAccidentClaimFiles($claimMonth: String!, $scope: UkeFileScope) {
  startAccidentClaimFiles(claimMonth: $claimMonth, scope: $scope) {
    file {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<StartAccidentClaimFilesMutation, StartAccidentClaimFilesMutationVariables>;
export const SubmitClaimFileDocument = new TypedDocumentString(`
    mutation SubmitClaimFile($id: Long!) {
  submitClaimFile(id: $id) {
    deadline
  }
}
    `) as unknown as TypedDocumentString<SubmitClaimFileMutation, SubmitClaimFileMutationVariables>;
export const ConfirmClaimFileDocument = new TypedDocumentString(`
    mutation ConfirmClaimFile($id: Long!) {
  confirmClaimFile(id: $id) {
    deadline
  }
}
    `) as unknown as TypedDocumentString<ConfirmClaimFileMutation, ConfirmClaimFileMutationVariables>;
export const ReceiptsDocument = new TypedDocumentString(`
    query Receipts($claimMonth: String!) {
  receipts(claimMonth: $claimMonth) {
    receipts {
      ...ReceiptFields
    }
    otherProblems {
      patient {
        id
        name
      }
      problem {
        ...ReceiptProblemFields
      }
    }
  }
  heldReceipts {
    ...ReceiptFields
  }
}
    fragment ReceiptProblemFields on ReceiptProblem {
  kind
  message
  blocksClaim
}
fragment ReceiptFields on ReceiptView {
  claimMonth
  insuranceName
  payer
  specialNotes
  patient {
    id
    patientNumber
    name
    kana
  }
  problems {
    ...ReceiptProblemFields
  }
  receipt {
    id
    scope
    status
    treatmentMonth
    periodStart
    periodEnd
    actualDays
    totalPoints
    insuranceCombinationId
  }
}`) as unknown as TypedDocumentString<ReceiptsQuery, ReceiptsQueryVariables>;
export const OpenReceiptsDocument = new TypedDocumentString(`
    mutation OpenReceipts($claimMonth: String!) {
  openReceipts(claimMonth: $claimMonth) {
    claimMonth
  }
}
    `) as unknown as TypedDocumentString<OpenReceiptsMutation, OpenReceiptsMutationVariables>;
export const ReleaseReceiptDocument = new TypedDocumentString(`
    mutation ReleaseReceipt($id: Long!, $claimMonth: String!, $insuranceConfirmed: Boolean) {
  releaseReceipt(
    id: $id
    claimMonth: $claimMonth
    insuranceConfirmed: $insuranceConfirmed
  ) {
    claimMonth
  }
}
    `) as unknown as TypedDocumentString<ReleaseReceiptMutation, ReleaseReceiptMutationVariables>;
export const SpecialNoteCodesDocument = new TypedDocumentString(`
    query SpecialNoteCodes {
  specialNoteCodes {
    label
  }
}
    `) as unknown as TypedDocumentString<SpecialNoteCodesQuery, SpecialNoteCodesQueryVariables>;
export const RegisterReceiptRemarkDocument = new TypedDocumentString(`
    mutation RegisterReceiptRemark($patientId: Long!, $input: ReceiptRemarkInput!) {
  registerReceiptRemark(patientId: $patientId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterReceiptRemarkMutation, RegisterReceiptRemarkMutationVariables>;
export const UpdateReceiptRemarkDocument = new TypedDocumentString(`
    mutation UpdateReceiptRemark($id: Long!, $input: ReceiptRemarkInput!) {
  updateReceiptRemark(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateReceiptRemarkMutation, UpdateReceiptRemarkMutationVariables>;
export const RegisterSymptomDescriptionsDocument = new TypedDocumentString(`
    mutation RegisterSymptomDescriptions($patientId: Long!, $input: SymptomDescriptionInput!) {
  registerSymptomDescriptions(patientId: $patientId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterSymptomDescriptionsMutation, RegisterSymptomDescriptionsMutationVariables>;
export const UpdateSymptomDescriptionsDocument = new TypedDocumentString(`
    mutation UpdateSymptomDescriptions($id: Long!, $input: SymptomDescriptionInput!) {
  updateSymptomDescriptions(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateSymptomDescriptionsMutation, UpdateSymptomDescriptionsMutationVariables>;
export const RegisterSpecialNoteDocument = new TypedDocumentString(`
    mutation RegisterSpecialNote($patientId: Long!, $input: SpecialNoteInput!) {
  registerSpecialNote(patientId: $patientId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterSpecialNoteMutation, RegisterSpecialNoteMutationVariables>;
export const UpdateSpecialNoteDocument = new TypedDocumentString(`
    mutation UpdateSpecialNote($id: Long!, $input: SpecialNoteInput!) {
  updateSpecialNote(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateSpecialNoteMutation, UpdateSpecialNoteMutationVariables>;
export const ReviewNoticesDocument = new TypedDocumentString(`
    query ReviewNotices($from: String!, $to: String!) {
  reviewNotices(from: $from, to: $to) {
    ...NoticeFields
  }
}
    fragment AdjustmentFields on ReviewAdjustmentView {
  doctorName
  adjustment {
    id
    decision
    itemName
    pointDifference
    reason
    reasonCode
    receiptId
  }
  insurer {
    currentInsurerNumber
    insurerNumber
    symbol
    number
    validFrom
    isConfirmed
  }
  request {
    ...RequestFields
  }
}
fragment NoticeFields on ReviewNoticeView {
  isProcessed
  notice {
    id
    kind
    claimMonth
    payer
    receivedAt
    paidAmount
  }
  receipts {
    patientName
    patientNumber
    treatmentMonth
    scope
    claimedPoints
    receivablePoints
    receivableAmount
    patient {
      id
    }
    receipt {
      id
    }
    adjustments {
      ...AdjustmentFields
    }
  }
}
fragment RequestFields on ReassessmentRequest {
  id
  kind
  status
  reason
  result
  submittedOn
}`) as unknown as TypedDocumentString<ReviewNoticesQuery, ReviewNoticesQueryVariables>;
export const AvailableReviewNoticesDocument = new TypedDocumentString(`
    query AvailableReviewNotices {
  availableReviewNotices {
    id
    fileName
    kind
    payer
    claimMonth
  }
}
    `) as unknown as TypedDocumentString<AvailableReviewNoticesQuery, AvailableReviewNoticesQueryVariables>;
export const DownloadReviewNoticeDocument = new TypedDocumentString(`
    mutation DownloadReviewNotice($id: Long!) {
  downloadReviewNotice(id: $id) {
    storageKey
  }
}
    `) as unknown as TypedDocumentString<DownloadReviewNoticeMutation, DownloadReviewNoticeMutationVariables>;
export const ImportReviewNoticeDocument = new TypedDocumentString(`
    mutation ImportReviewNotice($storageKey: String!) {
  importReviewNotice(storageKey: $storageKey) {
    isProcessed
  }
}
    `) as unknown as TypedDocumentString<ImportReviewNoticeMutation, ImportReviewNoticeMutationVariables>;
export const SubmitReassessmentDocument = new TypedDocumentString(`
    mutation SubmitReassessment($requestId: Long!) {
  submitReassessment(requestId: $requestId) {
    request {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<SubmitReassessmentMutation, SubmitReassessmentMutationVariables>;
export const RecordReassessmentDocument = new TypedDocumentString(`
    mutation RecordReassessment($requestId: Long!, $result: ReassessmentRequestResult!) {
  recordReassessmentResult(requestId: $requestId, result: $result) {
    id
  }
}
    `) as unknown as TypedDocumentString<RecordReassessmentMutation, RecordReassessmentMutationVariables>;
export const ReassessmentDocumentDocument = new TypedDocumentString(`
    query ReassessmentDocument($requestId: Long!) {
  reassessmentDocument(requestId: $requestId) {
    claimMonth
    insurerNumber
    itemName
    payer
    pointDifference
    reviewReason
    institution {
      name
      institutionCode
      address
      phoneNumber
    }
    patient {
      name
      patientNumber
    }
    receipt {
      treatmentMonth
      scope
      totalPoints
    }
    request {
      kind
      reason
      submittedOn
    }
  }
}
    `) as unknown as TypedDocumentString<ReassessmentDocumentQuery, ReassessmentDocumentQueryVariables>;
export const ReceiptPreviewDocument = new TypedDocumentString(`
    query ReceiptPreview($id: Long!, $patientId: Long!, $purpose: UkeFilePurpose!) {
  receiptPreview(id: $id, purpose: $purpose) {
    canBeClaimed
    problems {
      ...ReceiptProblemFields
    }
    outsidePrescriptions {
      orderId
      issuedOn
      rps {
        rp {
          id
        }
        items {
          name
        }
      }
    }
    content {
      patientName
      totalPoints
      dpcPoints
      burdenRate
      specialNotes
      institution {
        name
        institutionCode
      }
      patient {
        birthDate
        sex
      }
      insurance {
        insurerNumber
        symbol
        number
        relationship
      }
      subsidies {
        subsidy {
          id
          payerNumber
          recipientNumber
        }
        system {
          name
        }
      }
      diseases {
        disease {
          id
          displayName
          isMain
          startDate
          outcome
        }
      }
      lines {
        categoryCode
        points
        times
        items {
          code
          name
          quantity
          isComment
          isCombined
          commentValue
        }
      }
      meals {
        name
        count
        amount
      }
      remarks {
        id
        text
        commentMasterId
        insuranceCombinationId
        monthFrom
        monthTo
        scope
        orderId
        hospitalizationId
      }
      symptomDescriptions {
        id
        category
        text
        insuranceCombinationId
        monthFrom
        monthTo
        scope
      }
    }
  }
  receiptSpecialNotes(patientId: $patientId) {
    id
    code
    startDate
    endDate
  }
}
    fragment ReceiptProblemFields on ReceiptProblem {
  kind
  message
  blocksClaim
}`) as unknown as TypedDocumentString<ReceiptPreviewQuery, ReceiptPreviewQueryVariables>;
export const RemoveReceiptRemarkDocument = new TypedDocumentString(`
    mutation RemoveReceiptRemark($id: Long!) {
  removeReceiptRemark(id: $id)
}
    `) as unknown as TypedDocumentString<RemoveReceiptRemarkMutation, RemoveReceiptRemarkMutationVariables>;
export const RemoveSymptomDescriptionsDocument = new TypedDocumentString(`
    mutation RemoveSymptomDescriptions($id: Long!) {
  removeSymptomDescriptions(id: $id)
}
    `) as unknown as TypedDocumentString<RemoveSymptomDescriptionsMutation, RemoveSymptomDescriptionsMutationVariables>;
export const RemoveSpecialNoteDocument = new TypedDocumentString(`
    mutation RemoveSpecialNote($id: Long!) {
  removeSpecialNote(id: $id)
}
    `) as unknown as TypedDocumentString<RemoveSpecialNoteMutation, RemoveSpecialNoteMutationVariables>;
export const HoldReceiptDocument = new TypedDocumentString(`
    mutation HoldReceipt($id: Long!) {
  holdReceipt(id: $id) {
    claimMonth
  }
}
    `) as unknown as TypedDocumentString<HoldReceiptMutation, HoldReceiptMutationVariables>;
export const ReturnFilesDocument = new TypedDocumentString(`
    query ReturnFiles($from: String!, $to: String!) {
  returnFiles(from: $from, to: $to) {
    notice
    file {
      id
      kind
      payer
      processedMonth
      uploadedAt
      submittedAt
    }
    receipts {
      receiptNumber
      patientName
      scope
      state
      treatmentMonth
      patient {
        id
        patientNumber
      }
      receipt {
        id
        status
      }
      reasons {
        id
        code
        reason
        isFixed
      }
    }
  }
}
    `) as unknown as TypedDocumentString<ReturnFilesQuery, ReturnFilesQueryVariables>;
export const AvailableReturnFilesDocument = new TypedDocumentString(`
    query AvailableReturnFiles {
  availableReturnFiles {
    id
    fileName
    kind
    payer
    processedOn
    downloadableUntil
  }
}
    `) as unknown as TypedDocumentString<AvailableReturnFilesQuery, AvailableReturnFilesQueryVariables>;
export const DownloadReturnFileDocument = new TypedDocumentString(`
    mutation DownloadReturnFile($id: Long!) {
  downloadReturnFile(id: $id) {
    storageKey
  }
}
    `) as unknown as TypedDocumentString<DownloadReturnFileMutation, DownloadReturnFileMutationVariables>;
export const ImportReturnFileDocument = new TypedDocumentString(`
    mutation ImportReturnFile($storageKey: String!) {
  importReturnFile(storageKey: $storageKey) {
    file {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ImportReturnFileMutation, ImportReturnFileMutationVariables>;
export const MarkReturnReasonDocument = new TypedDocumentString(`
    mutation MarkReturnReason($id: Long!, $isFixed: Boolean!) {
  markReturnReason(id: $id, isFixed: $isFixed) {
    notice
  }
}
    `) as unknown as TypedDocumentString<MarkReturnReasonMutation, MarkReturnReasonMutationVariables>;
export const CreateReclaimFileDocument = new TypedDocumentString(`
    mutation CreateReclaimFile($id: Long!, $claimMonth: String!) {
  createReclaimFile(returnFileId: $id, claimMonth: $claimMonth) {
    file {
      id
      payer
    }
  }
}
    `) as unknown as TypedDocumentString<CreateReclaimFileMutation, CreateReclaimFileMutationVariables>;
export const ReviewStatisticsDocument = new TypedDocumentString(`
    query ReviewStatistics($from: String!, $to: String!) {
  reviewStatistics(from: $from, to: $to) {
    totalCount
    totalReducedPoints
    byItem {
      ...StatisticFields
    }
    byReason {
      ...StatisticFields
    }
    byDoctor {
      ...StatisticFields
    }
  }
}
    fragment StatisticFields on ReviewStatistic {
  code
  name
  count
  reducedPoints
}`) as unknown as TypedDocumentString<ReviewStatisticsQuery, ReviewStatisticsQueryVariables>;
export const ClaimWithdrawalsDocument = new TypedDocumentString(`
    query ClaimWithdrawals($statuses: [ReassessmentRequestStatus!], $month: String) {
  claimWithdrawals(statuses: $statuses, treatmentMonth: $month) {
    claimMonth
    payer
    patient {
      id
      patientNumber
      name
    }
    receipt {
      id
      treatmentMonth
      scope
    }
    request {
      ...RequestFields
    }
  }
}
    fragment RequestFields on ReassessmentRequest {
  id
  kind
  status
  reason
  result
  submittedOn
}`) as unknown as TypedDocumentString<ClaimWithdrawalsQuery, ClaimWithdrawalsQueryVariables>;
export const CreateClaimWithdrawalDocument = new TypedDocumentString(`
    mutation CreateClaimWithdrawal($receiptId: Long!, $reason: String!) {
  createClaimWithdrawal(receiptId: $receiptId, reason: $reason) {
    id
  }
}
    `) as unknown as TypedDocumentString<CreateClaimWithdrawalMutation, CreateClaimWithdrawalMutationVariables>;
export const FinishConsultationDocument = new TypedDocumentString(`
    mutation FinishConsultation($sessionId: Long!) {
  finishConsultation(sessionId: $sessionId) {
    isEditable
  }
}
    `) as unknown as TypedDocumentString<FinishConsultationMutation, FinishConsultationMutationVariables>;
export const OlderRecordsDocument = new TypedDocumentString(`
    query OlderRecords($sessionId: Long!, $before: DateTime!) {
  pastOutpatientRecords(sessionId: $sessionId, before: $before) {
    ...RecordDocument
  }
}
    fragment RecordDocument on ClinicalDocument {
  id
  content
  status
  patientId
  authorId
  performedAt
  sessionId
}`) as unknown as TypedDocumentString<OlderRecordsQuery, OlderRecordsQueryVariables>;
export const QuoteRecordDocument = new TypedDocumentString(`
    mutation QuoteRecord($sessionId: Long!, $documentId: Long!) {
  quoteRecord(sessionId: $sessionId, clinicalDocumentId: $documentId) {
    id
  }
}
    `) as unknown as TypedDocumentString<QuoteRecordMutation, QuoteRecordMutationVariables>;
export const CopyOrderDocument = new TypedDocumentString(`
    mutation CopyOrder($orderId: Long!, $header: OrderHeaderInput!) {
  copyOrder(orderId: $orderId, header: $header) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<CopyOrderMutation, CopyOrderMutationVariables>;
export const SinceLastDocument = new TypedDocumentString(`
    query SinceLast($patientId: Long!, $from: Date!, $to: Date!) {
  labTestResults(patientId: $patientId, from: $from, to: $to) {
    name
    rows {
      labTest {
        id
        name
        unit
      }
      range {
        lowerLimit
        upperLimit
      }
      cells {
        testedOn
        result {
          value
          abnormalFlag
        }
      }
    }
  }
  measurementCategories {
    items {
      item {
        id
        name
        unit
      }
    }
  }
  measurements(patientId: $patientId, from: $from, to: $to) {
    record {
      recordedAt
    }
    values {
      measurementItemId
      value
      abnormalFlag
    }
  }
}
    `) as unknown as TypedDocumentString<SinceLastQuery, SinceLastQueryVariables>;
export const RecordTemplatesDocument = new TypedDocumentString(`
    query RecordTemplates {
  recordTemplates {
    id
    name
    content
  }
}
    `) as unknown as TypedDocumentString<RecordTemplatesQuery, RecordTemplatesQueryVariables>;
export const InsertRecordTemplateDocument = new TypedDocumentString(`
    mutation InsertRecordTemplate($sessionId: Long!, $id: Long!) {
  insertRecordTemplate(sessionId: $sessionId, recordTemplateId: $id) {
    id
  }
}
    `) as unknown as TypedDocumentString<InsertRecordTemplateMutation, InsertRecordTemplateMutationVariables>;
export const OutpatientRecordDocument = new TypedDocumentString(`
    query OutpatientRecord($sessionId: Long!) {
  outpatientRecord(sessionId: $sessionId) {
    session {
      id
      status
      patientId
      doctorId
      scheduledAt
      patientMemo
      visitPurposeId
    }
    record {
      ...RecordDocument
    }
    pastRecords {
      ...RecordDocument
    }
    editorName
    isEditable
    aiConfirmedBy
  }
}
    fragment RecordDocument on ClinicalDocument {
  id
  content
  status
  patientId
  authorId
  performedAt
  sessionId
}`) as unknown as TypedDocumentString<OutpatientRecordQuery, OutpatientRecordQueryVariables>;
export const OpenConfirmationsDocument = new TypedDocumentString(`
    query OpenConfirmations {
  confirmationRequests {
    id
    patientId
    clinicalDocumentId
    patientDiseaseId
    requestedBy
  }
}
    `) as unknown as TypedDocumentString<OpenConfirmationsQuery, OpenConfirmationsQueryVariables>;
export const OpenOutpatientRecordDocument = new TypedDocumentString(`
    mutation OpenOutpatientRecord($sessionId: Long!) {
  openOutpatientRecord(sessionId: $sessionId) {
    isEditable
  }
}
    `) as unknown as TypedDocumentString<OpenOutpatientRecordMutation, OpenOutpatientRecordMutationVariables>;
export const CloseOutpatientRecordDocument = new TypedDocumentString(`
    mutation CloseOutpatientRecord($sessionId: Long!) {
  closeOutpatientRecord(sessionId: $sessionId)
}
    `) as unknown as TypedDocumentString<CloseOutpatientRecordMutation, CloseOutpatientRecordMutationVariables>;
export const KeepOutpatientRecordOpenDocument = new TypedDocumentString(`
    mutation KeepOutpatientRecordOpen($sessionId: Long!) {
  keepOutpatientRecordOpen(sessionId: $sessionId)
}
    `) as unknown as TypedDocumentString<KeepOutpatientRecordOpenMutation, KeepOutpatientRecordOpenMutationVariables>;
export const SaveOutpatientRecordDocument = new TypedDocumentString(`
    mutation SaveOutpatientRecord($sessionId: Long!, $input: RecordInput!) {
  saveOutpatientRecord(sessionId: $sessionId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<SaveOutpatientRecordMutation, SaveOutpatientRecordMutationVariables>;
export const SearchDiseasesDocument = new TypedDocumentString(`
    query SearchDiseases($keyword: String!) {
  searchDiseases(keyword: $keyword) {
    code
    name
    icd10Code
  }
}
    `) as unknown as TypedDocumentString<SearchDiseasesQuery, SearchDiseasesQueryVariables>;
export const ComposeDiseaseDocument = new TypedDocumentString(`
    query ComposeDisease($code: String!, $modifiers: [DiseaseModifierInput!], $isSuspected: Boolean) {
  composeDisease(
    diseaseCode: $code
    modifiers: $modifiers
    isSuspected: $isSuspected
  ) {
    displayName
    icd10Code
  }
}
    `) as unknown as TypedDocumentString<ComposeDiseaseQuery, ComposeDiseaseQueryVariables>;
export const RegisterDiseaseDocument = new TypedDocumentString(`
    mutation RegisterDisease($patientId: Long!, $doctorId: Long, $input: DiseaseInput!) {
  registerPatientDisease(
    patientId: $patientId
    doctorId: $doctorId
    input: $input
  ) {
    disease {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterDiseaseMutation, RegisterDiseaseMutationVariables>;
export const UpdateDiseaseDocument = new TypedDocumentString(`
    mutation UpdateDisease($id: Long!, $doctorId: Long, $input: DiseaseInput!) {
  updatePatientDisease(id: $id, doctorId: $doctorId, input: $input) {
    disease {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<UpdateDiseaseMutation, UpdateDiseaseMutationVariables>;
export const PatientDiseasesDocument = new TypedDocumentString(`
    query PatientDiseases($patientId: Long!) {
  patientDiseases(patientId: $patientId) {
    disease {
      id
      displayName
      isMain
      isSuspected
      scope
      startDate
      endDate
      outcome
      status
      dpcRole
      insuranceCombinationId
      showsOnReceipt
      isForStatistics
      isWorkRelated
      managementFee
      patientTrafficAccidentId
    }
    master {
      code
      name
      icd10Code
    }
    modifiers {
      modifierCode
      name
      position
    }
  }
}
    `) as unknown as TypedDocumentString<PatientDiseasesQuery, PatientDiseasesQueryVariables>;
export const InsuranceCombinationsDocument = new TypedDocumentString(`
    query InsuranceCombinations($patientId: Long!, $on: Date!) {
  insuranceCombinations(patientId: $patientId, on: $on) {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<InsuranceCombinationsQuery, InsuranceCombinationsQueryVariables>;
export const UpdateDiseaseOutcomesDocument = new TypedDocumentString(`
    mutation UpdateDiseaseOutcomes($ids: [Long!]!, $outcome: PatientDiseaseOutcome!, $endDate: Date!, $doctorId: Long) {
  updateDiseaseOutcomes(
    ids: $ids
    outcome: $outcome
    endDate: $endDate
    doctorId: $doctorId
  ) {
    disease {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<UpdateDiseaseOutcomesMutation, UpdateDiseaseOutcomesMutationVariables>;
export const CostEstimatePreviewDocument = new TypedDocumentString(`
    query CostEstimatePreview($sessionId: Long, $hospitalizationId: Long, $through: Date) {
  previewCostEstimate(
    sessionId: $sessionId
    hospitalizationId: $hospitalizationId
    through: $through
  ) {
    hasJapaneseInsurance
    insuranceName
    yenPerPoint
    points
    calculatedAmount
    burdenLimit
    contents
    problems
  }
}
    `) as unknown as TypedDocumentString<CostEstimatePreviewQuery, CostEstimatePreviewQueryVariables>;
export const CostEstimatesDocument = new TypedDocumentString(`
    query CostEstimates($patientId: Long!) {
  costEstimates(patientId: $patientId) {
    estimate {
      id
      sessionId
      hospitalizationId
      lowAmount
      highAmount
      presentedBy
      presentedAt
      answer
    }
    currentAmount
    isNearLimit
  }
}
    `) as unknown as TypedDocumentString<CostEstimatesQuery, CostEstimatesQueryVariables>;
export const SaveCostEstimateDocument = new TypedDocumentString(`
    mutation SaveCostEstimate($input: CostEstimateInput!) {
  saveCostEstimate(input: $input) {
    isNearLimit
  }
}
    `) as unknown as TypedDocumentString<SaveCostEstimateMutation, SaveCostEstimateMutationVariables>;
export const SelfPayStandardsDocument = new TypedDocumentString(`
    query SelfPayStandards {
  selfPayStandards {
    id
    yenPerPoint
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<SelfPayStandardsQuery, SelfPayStandardsQueryVariables>;
export const SaveSelfPayStandardDocument = new TypedDocumentString(`
    mutation SaveSelfPayStandard($id: Long, $input: SelfPayStandardInput!) {
  saveSelfPayStandard(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<SaveSelfPayStandardMutation, SaveSelfPayStandardMutationVariables>;
export const DeleteSelfPayStandardDocument = new TypedDocumentString(`
    mutation DeleteSelfPayStandard($id: Long!) {
  deleteSelfPayStandard(id: $id)
}
    `) as unknown as TypedDocumentString<DeleteSelfPayStandardMutation, DeleteSelfPayStandardMutationVariables>;
export const SaveExplanationDocument = new TypedDocumentString(`
    mutation SaveExplanation($id: Long!, $input: ExplanationAnswerInput!) {
  saveExplanation(id: $id, input: $input) {
    ...ExplanationRecordFields
  }
}
    fragment ExplanationRecordFields on ExplanationRecordView {
  record {
    id
    patientId
    sessionId
    hospitalizationId
    explanationFormId
    explainedBy
    listener
    language
    interpretation
    interpreterName
    interpretationReason
    shownJapanese
    shownTranslation
    addedText
    patientWords
    understanding
    decision
    decisionReason
    signatureFileId
    startedAt
    endedAt
    isLateEntry
    status
    previousRecordId
    correctionReason
  }
  formName
  formVersion
  isImportant
  questions
  missing
}`) as unknown as TypedDocumentString<SaveExplanationMutation, SaveExplanationMutationVariables>;
export const DiscardExplanationDocument = new TypedDocumentString(`
    mutation DiscardExplanation($id: Long!) {
  discardExplanation(id: $id)
}
    `) as unknown as TypedDocumentString<DiscardExplanationMutation, DiscardExplanationMutationVariables>;
export const ConfirmExplanationDocument = new TypedDocumentString(`
    mutation ConfirmExplanation($id: Long!) {
  confirmExplanation(id: $id) {
    ...ExplanationRecordFields
  }
}
    fragment ExplanationRecordFields on ExplanationRecordView {
  record {
    id
    patientId
    sessionId
    hospitalizationId
    explanationFormId
    explainedBy
    listener
    language
    interpretation
    interpreterName
    interpretationReason
    shownJapanese
    shownTranslation
    addedText
    patientWords
    understanding
    decision
    decisionReason
    signatureFileId
    startedAt
    endedAt
    isLateEntry
    status
    previousRecordId
    correctionReason
  }
  formName
  formVersion
  isImportant
  questions
  missing
}`) as unknown as TypedDocumentString<ConfirmExplanationMutation, ConfirmExplanationMutationVariables>;
export const CorrectExplanationDocument = new TypedDocumentString(`
    mutation CorrectExplanation($id: Long!, $reason: String!) {
  correctExplanation(id: $id, reason: $reason) {
    ...ExplanationRecordFields
  }
}
    fragment ExplanationRecordFields on ExplanationRecordView {
  record {
    id
    patientId
    sessionId
    hospitalizationId
    explanationFormId
    explainedBy
    listener
    language
    interpretation
    interpreterName
    interpretationReason
    shownJapanese
    shownTranslation
    addedText
    patientWords
    understanding
    decision
    decisionReason
    signatureFileId
    startedAt
    endedAt
    isLateEntry
    status
    previousRecordId
    correctionReason
  }
  formName
  formVersion
  isImportant
  questions
  missing
}`) as unknown as TypedDocumentString<CorrectExplanationMutation, CorrectExplanationMutationVariables>;
export const StartExplanationDocument = new TypedDocumentString(`
    mutation StartExplanation($input: ExplanationStartInput!) {
  startExplanation(input: $input) {
    ...ExplanationRecordFields
  }
}
    fragment ExplanationRecordFields on ExplanationRecordView {
  record {
    id
    patientId
    sessionId
    hospitalizationId
    explanationFormId
    explainedBy
    listener
    language
    interpretation
    interpreterName
    interpretationReason
    shownJapanese
    shownTranslation
    addedText
    patientWords
    understanding
    decision
    decisionReason
    signatureFileId
    startedAt
    endedAt
    isLateEntry
    status
    previousRecordId
    correctionReason
  }
  formName
  formVersion
  isImportant
  questions
  missing
}`) as unknown as TypedDocumentString<StartExplanationMutation, StartExplanationMutationVariables>;
export const ExplanationFormsDocument = new TypedDocumentString(`
    query ExplanationForms {
  explanationForms {
    ...ExplanationFormFields
  }
}
    fragment ExplanationFormFields on ExplanationFormView {
  form {
    id
    name
    version
    isImportant
    questions
    registeredBy
    approvedBy
    validFrom
    validTo
  }
  texts {
    id
    language
    content
    origin
    backTranslation
    status
  }
  state
  usedCount
  problems
}`) as unknown as TypedDocumentString<ExplanationFormsQuery, ExplanationFormsQueryVariables>;
export const ExplanationRecordsDocument = new TypedDocumentString(`
    query ExplanationRecords($patientId: Long!) {
  explanationRecords(patientId: $patientId) {
    ...ExplanationRecordFields
  }
}
    fragment ExplanationRecordFields on ExplanationRecordView {
  record {
    id
    patientId
    sessionId
    hospitalizationId
    explanationFormId
    explainedBy
    listener
    language
    interpretation
    interpreterName
    interpretationReason
    shownJapanese
    shownTranslation
    addedText
    patientWords
    understanding
    decision
    decisionReason
    signatureFileId
    startedAt
    endedAt
    isLateEntry
    status
    previousRecordId
    correctionReason
  }
  formName
  formVersion
  isImportant
  questions
  missing
}`) as unknown as TypedDocumentString<ExplanationRecordsQuery, ExplanationRecordsQueryVariables>;
export const SaveExplanationFormDocument = new TypedDocumentString(`
    mutation SaveExplanationForm($id: Long, $input: ExplanationFormInput!) {
  saveExplanationForm(id: $id, input: $input) {
    ...ExplanationFormFields
  }
}
    fragment ExplanationFormFields on ExplanationFormView {
  form {
    id
    name
    version
    isImportant
    questions
    registeredBy
    approvedBy
    validFrom
    validTo
  }
  texts {
    id
    language
    content
    origin
    backTranslation
    status
  }
  state
  usedCount
  problems
}`) as unknown as TypedDocumentString<SaveExplanationFormMutation, SaveExplanationFormMutationVariables>;
export const ApproveExplanationFormDocument = new TypedDocumentString(`
    mutation ApproveExplanationForm($id: Long!) {
  approveExplanationForm(id: $id) {
    ...ExplanationFormFields
  }
}
    fragment ExplanationFormFields on ExplanationFormView {
  form {
    id
    name
    version
    isImportant
    questions
    registeredBy
    approvedBy
    validFrom
    validTo
  }
  texts {
    id
    language
    content
    origin
    backTranslation
    status
  }
  state
  usedCount
  problems
}`) as unknown as TypedDocumentString<ApproveExplanationFormMutation, ApproveExplanationFormMutationVariables>;
export const DeleteExplanationFormDocument = new TypedDocumentString(`
    mutation DeleteExplanationForm($id: Long!) {
  deleteExplanationForm(id: $id)
}
    `) as unknown as TypedDocumentString<DeleteExplanationFormMutation, DeleteExplanationFormMutationVariables>;
export const FacilityFilingDocument = new TypedDocumentString(`
    query FacilityFiling($id: Long!) {
  facilityFiling(id: $id) {
    canSubmit
    formNumbers
    standard {
      id
      name
      notation
    }
    criteria {
      from
      to
      months
      shortage
      criterion {
        ...CriterionFields
      }
      result {
        ...CriterionResultFields
      }
    }
  }
}
    fragment CriterionFields on FacilityCriterion {
  id
  name
  notation
  comparison
  threshold
  formula
  exclusion
  formNumber
  periodType
}
fragment CriterionResultFields on FacilityCriterionResult {
  value
  numerator
  denominator
  judgement
  decision
  yearMonth
}`) as unknown as TypedDocumentString<FacilityFilingQuery, FacilityFilingQueryVariables>;
export const RecalculateFacilityFilingDocument = new TypedDocumentString(`
    mutation RecalculateFacilityFiling($id: Long!) {
  recalculateFacilityFiling(id: $id) {
    canSubmit
  }
}
    `) as unknown as TypedDocumentString<RecalculateFacilityFilingMutation, RecalculateFacilityFilingMutationVariables>;
export const ExportFacilityFilingDocument = new TypedDocumentString(`
    query ExportFacilityFiling($id: Long!) {
  exportFacilityFiling(id: $id)
}
    `) as unknown as TypedDocumentString<ExportFacilityFilingQuery, ExportFacilityFilingQueryVariables>;
export const SubmitFacilityFilingDocument = new TypedDocumentString(`
    mutation SubmitFacilityFiling($id: Long!, $submittedOn: Date) {
  submitFacilityFiling(id: $id, submittedOn: $submittedOn) {
    id
  }
}
    `) as unknown as TypedDocumentString<SubmitFacilityFilingMutation, SubmitFacilityFilingMutationVariables>;
export const WardStaffingDocument = new TypedDocumentString(`
    query WardStaffing($wardId: Long!, $yearMonth: String!) {
  wardStaffing(wardId: $wardId, yearMonth: $yearMonth) {
    meetsRatio
    nightExcessHours
    nightExcessMonths
    nightNurses
    notice
    nursingRatio
    patientsFrom
    patientsTo
    report {
      averageNightHours
      averagePatients
      nursesPerDay
      requiredNurses
      status
    }
    people {
      countedHours
      excludedHours
      isNurse
      nightExclusion
      nightHours
      staff {
        id
        name
        occupation
      }
      shifts {
        id
        startsAt
        endsAt
        excludedMinutes
        nightMinutes
        isNightOnly
      }
    }
  }
}
    `) as unknown as TypedDocumentString<WardStaffingQuery, WardStaffingQueryVariables>;
export const ImportNursingShiftsDocument = new TypedDocumentString(`
    mutation ImportNursingShifts($wardId: Long!, $yearMonth: String!, $nightStartsAt: String!, $csv: String!, $isCheckOnly: Boolean) {
  importNursingShifts(
    wardId: $wardId
    yearMonth: $yearMonth
    nightStartsAt: $nightStartsAt
    csv: $csv
    isCheckOnly: $isCheckOnly
  ) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportNursingShiftsMutation, ImportNursingShiftsMutationVariables>;
export const CorrectNursingShiftDocument = new TypedDocumentString(`
    mutation CorrectNursingShift($id: Long!, $excludedMinutes: Int!, $nightMinutes: Int!) {
  correctNursingShift(
    id: $id
    excludedMinutes: $excludedMinutes
    nightMinutes: $nightMinutes
  ) {
    meetsRatio
  }
}
    `) as unknown as TypedDocumentString<CorrectNursingShiftMutation, CorrectNursingShiftMutationVariables>;
export const ConfirmWardStaffingDocument = new TypedDocumentString(`
    mutation ConfirmWardStaffing($wardId: Long!, $yearMonth: String!) {
  confirmWardStaffing(wardId: $wardId, yearMonth: $yearMonth) {
    meetsRatio
  }
}
    `) as unknown as TypedDocumentString<ConfirmWardStaffingMutation, ConfirmWardStaffingMutationVariables>;
export const ExportForm9Document = new TypedDocumentString(`
    query ExportForm9($wardId: Long!, $yearMonth: String!) {
  exportForm9(wardId: $wardId, yearMonth: $yearMonth)
}
    `) as unknown as TypedDocumentString<ExportForm9Query, ExportForm9QueryVariables>;
export const PrepareFacilityFilingDocument = new TypedDocumentString(`
    mutation PrepareFacilityFiling($input: FacilityFilingInput!) {
  prepareFacilityFiling(input: $input) {
    standard {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<PrepareFacilityFilingMutation, PrepareFacilityFilingMutationVariables>;
export const RegisterAcceptedStandardDocument = new TypedDocumentString(`
    mutation RegisterAcceptedStandard($input: AcceptedStandardInput!) {
  registerAcceptedStandard(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterAcceptedStandardMutation, RegisterAcceptedStandardMutationVariables>;
export const RegisterFacilityTaskDocument = new TypedDocumentString(`
    mutation RegisterFacilityTask($input: FacilityTaskInput!) {
  registerFacilityTask(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterFacilityTaskMutation, RegisterFacilityTaskMutationVariables>;
export const EnterCriterionResultDocument = new TypedDocumentString(`
    mutation EnterCriterionResult($criterionId: Long!, $standardId: Long!, $yearMonth: String!, $numerator: Decimal!, $denominator: Decimal!) {
  enterCriterionResult(
    facilityCriterionId: $criterionId
    facilityStandardId: $standardId
    yearMonth: $yearMonth
    numerator: $numerator
    denominator: $denominator
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<EnterCriterionResultMutation, EnterCriterionResultMutationVariables>;
export const DecideFacilityCriterionDocument = new TypedDocumentString(`
    mutation DecideFacilityCriterion($criterionId: Long!, $standardId: Long!, $yearMonth: String!, $decision: FacilityCriterionResultDecision!) {
  decideFacilityCriterion(
    facilityCriterionId: $criterionId
    facilityStandardId: $standardId
    yearMonth: $yearMonth
    decision: $decision
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<DecideFacilityCriterionMutation, DecideFacilityCriterionMutationVariables>;
export const CompleteFacilityTaskDocument = new TypedDocumentString(`
    mutation CompleteFacilityTask($id: Long!) {
  completeFacilityTask(id: $id) {
    id
  }
}
    `) as unknown as TypedDocumentString<CompleteFacilityTaskMutation, CompleteFacilityTaskMutationVariables>;
export const AcceptFacilityFilingDocument = new TypedDocumentString(`
    mutation AcceptFacilityFiling($id: Long!, $number: String!, $acceptedOn: Date!, $transitionalUntil: Date) {
  acceptFacilityFiling(
    id: $id
    acceptanceNumber: $number
    acceptedOn: $acceptedOn
    transitionalUntil: $transitionalUntil
  ) {
    validFrom
  }
}
    `) as unknown as TypedDocumentString<AcceptFacilityFilingMutation, AcceptFacilityFilingMutationVariables>;
export const ReturnFacilityFilingDocument = new TypedDocumentString(`
    mutation ReturnFacilityFiling($id: Long!, $reason: String!) {
  returnFacilityFiling(id: $id, reason: $reason) {
    id
  }
}
    `) as unknown as TypedDocumentString<ReturnFacilityFilingMutation, ReturnFacilityFilingMutationVariables>;
export const WithdrawFacilityStandardDocument = new TypedDocumentString(`
    mutation WithdrawFacilityStandard($id: Long!, $lastDay: Date!) {
  withdrawFacilityStandard(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<WithdrawFacilityStandardMutation, WithdrawFacilityStandardMutationVariables>;
export const SaveFacilityFilingCopyDocument = new TypedDocumentString(`
    mutation SaveFacilityFilingCopy($id: Long!, $storageKey: String!) {
  saveFacilityFilingCopy(id: $id, storageKey: $storageKey) {
    id
  }
}
    `) as unknown as TypedDocumentString<SaveFacilityFilingCopyMutation, SaveFacilityFilingCopyMutationVariables>;
export const RecalculateFacilityCriteriaDocument = new TypedDocumentString(`
    mutation RecalculateFacilityCriteria($yearMonth: String!) {
  recalculateFacilityCriteria(yearMonth: $yearMonth) {
    mark
  }
}
    `) as unknown as TypedDocumentString<RecalculateFacilityCriteriaMutation, RecalculateFacilityCriteriaMutationVariables>;
export const FacilityStandardsDocument = new TypedDocumentString(`
    query FacilityStandards($yearMonth: String!) {
  facilityStandards {
    id
    name
    notation
    status
    wardId
    acceptanceNumber
    acceptedOn
    submittedOn
    validFrom
    validTo
    returnedReason
    coveredNotations
    copyStorageKey
    nursingRatio
    nursingNeedType
    transitionalUntil
    suspendedFrom
    suspendedTo
  }
  facilityCriteriaStatus(yearMonth: $yearMonth) {
    mark
    standard {
      id
    }
    criteria {
      mark
      isAutomatic
      isUnconfirmed
      margin
      unmetMonths
      toleratedMonths
      changeDueOn
      changeEffectiveFrom
      criterion {
        ...CriterionFields
      }
      result {
        ...CriterionResultFields
      }
    }
  }
  facilityTasks {
    ...FacilityTaskFields
  }
  facilityTaskNotices {
    daysLeft
    task {
      id
    }
  }
}
    fragment CriterionFields on FacilityCriterion {
  id
  name
  notation
  comparison
  threshold
  formula
  exclusion
  formNumber
  periodType
}
fragment CriterionResultFields on FacilityCriterionResult {
  value
  numerator
  denominator
  judgement
  decision
  yearMonth
}
fragment FacilityTaskFields on FacilityTask {
  id
  kind
  dueOn
  graceUntil
  formNumber
  facilityStandardId
  completedOn
}`) as unknown as TypedDocumentString<FacilityStandardsQuery, FacilityStandardsQueryVariables>;
export const PatientFileFoldersDocument = new TypedDocumentString(`
    query PatientFileFolders {
  patientFileFolders {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<PatientFileFoldersQuery, PatientFileFoldersQueryVariables>;
export const UpdatePatientFileDocument = new TypedDocumentString(`
    mutation UpdatePatientFile($id: Long!, $input: PatientFileInput!) {
  updatePatientFile(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdatePatientFileMutation, UpdatePatientFileMutationVariables>;
export const DeletePatientFileDocument = new TypedDocumentString(`
    mutation DeletePatientFile($id: Long!) {
  deletePatientFile(id: $id, acceptsWarnings: true)
}
    `) as unknown as TypedDocumentString<DeletePatientFileMutation, DeletePatientFileMutationVariables>;
export const PatientFilesDocument = new TypedDocumentString(`
    query PatientFiles($patientId: Long!) {
  patientFiles(patientId: $patientId) {
    id
    title
    memo
    mimeType
    storageKey
    uploadedAt
    patientFileFolderId
  }
}
    `) as unknown as TypedDocumentString<PatientFilesQuery, PatientFilesQueryVariables>;
export const SavePatientFileDocument = new TypedDocumentString(`
    mutation SavePatientFile($patientId: Long!, $storageKey: String!, $input: PatientFileInput!) {
  savePatientFile(patientId: $patientId, storageKey: $storageKey, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<SavePatientFileMutation, SavePatientFileMutationVariables>;
export const ForeignMedicineCandidateDocument = new TypedDocumentString(`
    query ForeignMedicineCandidate($id: Long!) {
  foreignMedicineCandidate(id: $id) {
    ...ForeignMedicineReadingFields
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}
fragment ForeignMedicineReadingFields on ForeignMedicineReading {
  result
  madeBy
  lines
  candidate {
    country
    name
    genericName
    approvalNumber
    dosageForm
    ingredients {
      name
      strength
    }
  }
  known {
    ...ForeignMedicineFields
  }
}`) as unknown as TypedDocumentString<ForeignMedicineCandidateQuery, ForeignMedicineCandidateQueryVariables>;
export const CheckForeignMedicineDocument = new TypedDocumentString(`
    mutation CheckForeignMedicine($id: Long!, $input: ForeignMedicineInput!) {
  checkForeignMedicine(id: $id, input: $input) {
    ...PatientForeignMedicineFields
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}
fragment PatientForeignMedicineFields on PatientForeignMedicineView {
  record {
    id
    patientId
    photoFileId
    readText
    usageByPatient
    status
    patientConfirmedAt
    checkedBy
    checkedAt
    endedOn
  }
  medicine {
    ...ForeignMedicineFields
  }
  matches {
    ingredientName
    facilityMedicineId
    facilityMedicineName
    currentOrders
    allergyNames
  }
}`) as unknown as TypedDocumentString<CheckForeignMedicineMutation, CheckForeignMedicineMutationVariables>;
export const GiveUpForeignMedicineDocument = new TypedDocumentString(`
    mutation GiveUpForeignMedicine($id: Long!) {
  markForeignMedicineUnknown(id: $id) {
    ...PatientForeignMedicineFields
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}
fragment PatientForeignMedicineFields on PatientForeignMedicineView {
  record {
    id
    patientId
    photoFileId
    readText
    usageByPatient
    status
    patientConfirmedAt
    checkedBy
    checkedAt
    endedOn
  }
  medicine {
    ...ForeignMedicineFields
  }
  matches {
    ingredientName
    facilityMedicineId
    facilityMedicineName
    currentOrders
    allergyNames
  }
}`) as unknown as TypedDocumentString<GiveUpForeignMedicineMutation, GiveUpForeignMedicineMutationVariables>;
export const PatientForeignMedicinesDocument = new TypedDocumentString(`
    query PatientForeignMedicines($patientId: Long!) {
  patientForeignMedicines(patientId: $patientId) {
    ...PatientForeignMedicineFields
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}
fragment PatientForeignMedicineFields on PatientForeignMedicineView {
  record {
    id
    patientId
    photoFileId
    readText
    usageByPatient
    status
    patientConfirmedAt
    checkedBy
    checkedAt
    endedOn
  }
  medicine {
    ...ForeignMedicineFields
  }
  matches {
    ingredientName
    facilityMedicineId
    facilityMedicineName
    currentOrders
    allergyNames
  }
}`) as unknown as TypedDocumentString<PatientForeignMedicinesQuery, PatientForeignMedicinesQueryVariables>;
export const EndForeignMedicineDocument = new TypedDocumentString(`
    mutation EndForeignMedicine($id: Long!, $endedOn: Date) {
  endForeignMedicine(id: $id, endedOn: $endedOn) {
    ...PatientForeignMedicineFields
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}
fragment PatientForeignMedicineFields on PatientForeignMedicineView {
  record {
    id
    patientId
    photoFileId
    readText
    usageByPatient
    status
    patientConfirmedAt
    checkedBy
    checkedAt
    endedOn
  }
  medicine {
    ...ForeignMedicineFields
  }
  matches {
    ingredientName
    facilityMedicineId
    facilityMedicineName
    currentOrders
    allergyNames
  }
}`) as unknown as TypedDocumentString<EndForeignMedicineMutation, EndForeignMedicineMutationVariables>;
export const ConfirmForeignMedicineByPatientDocument = new TypedDocumentString(`
    mutation ConfirmForeignMedicineByPatient($id: Long!, $usageByPatient: String!) {
  confirmForeignMedicineByPatient(id: $id, usageByPatient: $usageByPatient) {
    ...PatientForeignMedicineFields
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}
fragment PatientForeignMedicineFields on PatientForeignMedicineView {
  record {
    id
    patientId
    photoFileId
    readText
    usageByPatient
    status
    patientConfirmedAt
    checkedBy
    checkedAt
    endedOn
  }
  medicine {
    ...ForeignMedicineFields
  }
  matches {
    ingredientName
    facilityMedicineId
    facilityMedicineName
    currentOrders
    allergyNames
  }
}`) as unknown as TypedDocumentString<ConfirmForeignMedicineByPatientMutation, ConfirmForeignMedicineByPatientMutationVariables>;
export const DeletePatientForeignMedicineDocument = new TypedDocumentString(`
    mutation DeletePatientForeignMedicine($id: Long!) {
  deletePatientForeignMedicine(id: $id)
}
    `) as unknown as TypedDocumentString<DeletePatientForeignMedicineMutation, DeletePatientForeignMedicineMutationVariables>;
export const ReadForeignMedicineDocument = new TypedDocumentString(`
    mutation ReadForeignMedicine($storageKey: String!) {
  readForeignMedicine(storageKey: $storageKey) {
    ...ForeignMedicineReadingFields
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}
fragment ForeignMedicineReadingFields on ForeignMedicineReading {
  result
  madeBy
  lines
  candidate {
    country
    name
    genericName
    approvalNumber
    dosageForm
    ingredients {
      name
      strength
    }
  }
  known {
    ...ForeignMedicineFields
  }
}`) as unknown as TypedDocumentString<ReadForeignMedicineMutation, ReadForeignMedicineMutationVariables>;
export const SavePatientForeignMedicineDocument = new TypedDocumentString(`
    mutation SavePatientForeignMedicine($patientId: Long!, $input: PatientForeignMedicineInput!) {
  savePatientForeignMedicine(patientId: $patientId, input: $input) {
    ...PatientForeignMedicineFields
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}
fragment PatientForeignMedicineFields on PatientForeignMedicineView {
  record {
    id
    patientId
    photoFileId
    readText
    usageByPatient
    status
    patientConfirmedAt
    checkedBy
    checkedAt
    endedOn
  }
  medicine {
    ...ForeignMedicineFields
  }
  matches {
    ingredientName
    facilityMedicineId
    facilityMedicineName
    currentOrders
    allergyNames
  }
}`) as unknown as TypedDocumentString<SavePatientForeignMedicineMutation, SavePatientForeignMedicineMutationVariables>;
export const MarkForeignMedicineUnknownDocument = new TypedDocumentString(`
    mutation MarkForeignMedicineUnknown($id: Long!) {
  markForeignMedicineUnknown(id: $id) {
    ...PatientForeignMedicineFields
  }
}
    fragment ForeignMedicineFields on ForeignMedicineView {
  medicine {
    id
    country
    name
    genericName
    approvalNumber
    dosageForm
    isTraditional
    sourceName
    sourceUrl
    checkedBy
    checkedOn
  }
  ingredients {
    id
    name
    strength
    facilityMedicineId
    facilityMedicineName
  }
  needsReview
}
fragment PatientForeignMedicineFields on PatientForeignMedicineView {
  record {
    id
    patientId
    photoFileId
    readText
    usageByPatient
    status
    patientConfirmedAt
    checkedBy
    checkedAt
    endedOn
  }
  medicine {
    ...ForeignMedicineFields
  }
  matches {
    ingredientName
    facilityMedicineId
    facilityMedicineName
    currentOrders
    allergyNames
  }
}`) as unknown as TypedDocumentString<MarkForeignMedicineUnknownMutation, MarkForeignMedicineUnknownMutationVariables>;
export const InstitutionHintRulesDocument = new TypedDocumentString(`
    query InstitutionHintRules {
  institutionHintRules {
    itemName
    checkedByName
    registeredByName
    origin
    rule {
      id
      reviewAdjustmentId
      returnReasonId
      procedureCode
      medicineCode
      requirement
      message
      responsibleRole
      status
      validFrom
      stoppedOn
      stopReason
      registeredAt
    }
  }
}
    `) as unknown as TypedDocumentString<InstitutionHintRulesQuery, InstitutionHintRulesQueryVariables>;
export const HintRuleDraftDocument = new TypedDocumentString(`
    query HintRuleDraft($reviewAdjustmentId: Long, $returnReasonId: Long) {
  institutionHintRuleDraft(
    reviewAdjustmentId: $reviewAdjustmentId
    returnReasonId: $returnReasonId
  ) {
    procedureCode
    medicineCode
    itemName
    origin
    requirement
    message
    responsibleRole
    pastCount
    pastPoints
    nationalRules {
      id
      ruleType
      source
    }
  }
}
    `) as unknown as TypedDocumentString<HintRuleDraftQuery, HintRuleDraftQueryVariables>;
export const TryHintRuleDocument = new TypedDocumentString(`
    query TryHintRule($input: InstitutionHintRuleInput!) {
  tryInstitutionHintRule(input: $input) {
    matched
    total
    isTooMany
    includesOriginal
    examples {
      serviceDate
      sessionId
      hospitalizationId
      patient {
        name
        patientNumber
      }
    }
  }
}
    `) as unknown as TypedDocumentString<TryHintRuleQuery, TryHintRuleQueryVariables>;
export const SaveHintRuleDocument = new TypedDocumentString(`
    mutation SaveHintRule($id: Long, $input: InstitutionHintRuleInput!) {
  saveInstitutionHintRule(id: $id, input: $input) {
    origin
  }
}
    `) as unknown as TypedDocumentString<SaveHintRuleMutation, SaveHintRuleMutationVariables>;
export const ActivateHintRuleDocument = new TypedDocumentString(`
    mutation ActivateHintRule($id: Long!, $checkedBy: Long!, $validFrom: Date!) {
  activateInstitutionHintRule(
    id: $id
    checkedBy: $checkedBy
    validFrom: $validFrom
  ) {
    origin
  }
}
    `) as unknown as TypedDocumentString<ActivateHintRuleMutation, ActivateHintRuleMutationVariables>;
export const StopHintRuleDocument = new TypedDocumentString(`
    mutation StopHintRule($id: Long!, $reason: String!) {
  stopInstitutionHintRule(id: $id, reason: $reason) {
    origin
  }
}
    `) as unknown as TypedDocumentString<StopHintRuleMutation, StopHintRuleMutationVariables>;
export const HintStatisticsDocument = new TypedDocumentString(`
    query HintStatistics($from: Date!, $to: Date!, $departmentId: Long, $isInpatient: Boolean) {
  calculationHintStatistics(
    from: $from
    to: $to
    departmentId: $departmentId
    isInpatient: $isInpatient
  ) {
    procedureCode
    itemName
    kind
    shown
    resolved
    notDone
    notApplicable
    alreadyWritten
    proceeded
    confirmedPoints
    needsReview
    setting {
      isEnabled
      extraKeywords
      responsibleRole
      reason
    }
  }
}
    `) as unknown as TypedDocumentString<HintStatisticsQuery, HintStatisticsQueryVariables>;
export const HintExcerptsDocument = new TypedDocumentString(`
    query HintExcerpts($procedureCode: String!, $kind: CalculationHintKind!, $from: Date!, $to: Date!) {
  hintExcerpts(procedureCode: $procedureCode, kind: $kind, from: $from, to: $to) {
    serviceDate
    text
  }
}
    `) as unknown as TypedDocumentString<HintExcerptsQuery, HintExcerptsQueryVariables>;
export const TryHintSettingDocument = new TypedDocumentString(`
    query TryHintSetting($input: HintSettingInput!) {
  tryHintSetting(input: $input) {
    shownBefore
    shownAfter
  }
}
    `) as unknown as TypedDocumentString<TryHintSettingQuery, TryHintSettingQueryVariables>;
export const SaveHintSettingDocument = new TypedDocumentString(`
    mutation SaveHintSetting($input: HintSettingInput!) {
  saveHintSetting(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<SaveHintSettingMutation, SaveHintSettingMutationVariables>;
export const HintSettingsDocument = new TypedDocumentString(`
    query HintSettings {
  hintSettings {
    itemName
    changedByName
    isAbolished
    setting {
      id
      procedureCode
      kind
      isEnabled
      extraKeywords
      responsibleRole
      reason
      validFrom
    }
  }
}
    `) as unknown as TypedDocumentString<HintSettingsQuery, HintSettingsQueryVariables>;
export const RefreshHintsDocument = new TypedDocumentString(`
    mutation RefreshHints($sessionId: Long!) {
  refreshCalculationHints(sessionId: $sessionId) {
    isEnabled
    isAvailable
    hints {
      ...HintFields
    }
  }
}
    fragment HintFields on CalculationHintView {
  itemName
  answeredByName
  canAnswer
  patient {
    id
    patientNumber
    name
  }
  hint {
    id
    sessionId
    hospitalizationId
    serviceDate
    lastServiceDate
    hintKey
    kind
    severity
    message
    source
    responsibleRole
    status
    answer
    answeredAt
  }
}`) as unknown as TypedDocumentString<RefreshHintsMutation, RefreshHintsMutationVariables>;
export const HintsDocument = new TypedDocumentString(`
    query Hints($sessionId: Long, $hospitalizationId: Long) {
  calculationHints(sessionId: $sessionId, hospitalizationId: $hospitalizationId) {
    ...HintFields
  }
}
    fragment HintFields on CalculationHintView {
  itemName
  answeredByName
  canAnswer
  patient {
    id
    patientNumber
    name
  }
  hint {
    id
    sessionId
    hospitalizationId
    serviceDate
    lastServiceDate
    hintKey
    kind
    severity
    message
    source
    responsibleRole
    status
    answer
    answeredAt
  }
}`) as unknown as TypedDocumentString<HintsQuery, HintsQueryVariables>;
export const OpenHintsDocument = new TypedDocumentString(`
    query OpenHints {
  openCalculationHints {
    ...HintFields
  }
}
    fragment HintFields on CalculationHintView {
  itemName
  answeredByName
  canAnswer
  patient {
    id
    patientNumber
    name
  }
  hint {
    id
    sessionId
    hospitalizationId
    serviceDate
    lastServiceDate
    hintKey
    kind
    severity
    message
    source
    responsibleRole
    status
    answer
    answeredAt
  }
}`) as unknown as TypedDocumentString<OpenHintsQuery, OpenHintsQueryVariables>;
export const AnswerHintDocument = new TypedDocumentString(`
    mutation AnswerHint($id: Long!, $answer: CalculationHintAnswer!) {
  answerCalculationHint(id: $id, answer: $answer) {
    ...HintFields
  }
}
    fragment HintFields on CalculationHintView {
  itemName
  answeredByName
  canAnswer
  patient {
    id
    patientNumber
    name
  }
  hint {
    id
    sessionId
    hospitalizationId
    serviceDate
    lastServiceDate
    hintKey
    kind
    severity
    message
    source
    responsibleRole
    status
    answer
    answeredAt
  }
}`) as unknown as TypedDocumentString<AnswerHintMutation, AnswerHintMutationVariables>;
export const ReassignHintDocument = new TypedDocumentString(`
    mutation ReassignHint($id: Long!, $responsibleRole: ResponsibleRole!) {
  reassignCalculationHint(id: $id, responsibleRole: $responsibleRole) {
    ...HintFields
  }
}
    fragment HintFields on CalculationHintView {
  itemName
  answeredByName
  canAnswer
  patient {
    id
    patientNumber
    name
  }
  hint {
    id
    sessionId
    hospitalizationId
    serviceDate
    lastServiceDate
    hintKey
    kind
    severity
    message
    source
    responsibleRole
    status
    answer
    answeredAt
  }
}`) as unknown as TypedDocumentString<ReassignHintMutation, ReassignHintMutationVariables>;
export const InquiriesDocument = new TypedDocumentString(`
    query Inquiries($statuses: [CalculationInquiryStatus!], $doctorId: Long, $sessionAccountingId: Long, $costCalendarId: Long) {
  calculationInquiries(
    statuses: $statuses
    doctorId: $doctorId
    sessionAccountingId: $sessionAccountingId
    costCalendarId: $costCalendarId
  ) {
    ...InquiryFields
  }
}
    fragment InquiryFields on CalculationInquiryView {
  doctorName
  requestedByName
  repliedByName
  sessionId
  hospitalizationId
  source
  overdueDays
  patient {
    id
    patientNumber
    name
  }
  inquiry {
    id
    sessionAccountingId
    costCalendarId
    serviceDate
    subject
    questionType
    question
    requestedAt
    doctorId
    dueOn
    status
    answer
    reply
    repliedAt
  }
}`) as unknown as TypedDocumentString<InquiriesQuery, InquiriesQueryVariables>;
export const InquiryDraftDocument = new TypedDocumentString(`
    query InquiryDraft($problemReportId: Long!) {
  calculationInquiryDraft(problemReportId: $problemReportId) {
    serviceDate
    subject
    source
    doctorId
    dueOn
    latestDueOn
    sentCount
    patient {
      name
      patientNumber
    }
  }
}
    `) as unknown as TypedDocumentString<InquiryDraftQuery, InquiryDraftQueryVariables>;
export const SendInquiryDocument = new TypedDocumentString(`
    mutation SendInquiry($input: CalculationInquiryInput!) {
  sendCalculationInquiry(input: $input) {
    ...InquiryFields
  }
}
    fragment InquiryFields on CalculationInquiryView {
  doctorName
  requestedByName
  repliedByName
  sessionId
  hospitalizationId
  source
  overdueDays
  patient {
    id
    patientNumber
    name
  }
  inquiry {
    id
    sessionAccountingId
    costCalendarId
    serviceDate
    subject
    questionType
    question
    requestedAt
    doctorId
    dueOn
    status
    answer
    reply
    repliedAt
  }
}`) as unknown as TypedDocumentString<SendInquiryMutation, SendInquiryMutationVariables>;
export const ReplyInquiryDocument = new TypedDocumentString(`
    mutation ReplyInquiry($id: Long!, $answer: CalculationInquiryAnswer!, $reply: String) {
  replyCalculationInquiry(id: $id, answer: $answer, reply: $reply) {
    ...InquiryFields
  }
}
    fragment InquiryFields on CalculationInquiryView {
  doctorName
  requestedByName
  repliedByName
  sessionId
  hospitalizationId
  source
  overdueDays
  patient {
    id
    patientNumber
    name
  }
  inquiry {
    id
    sessionAccountingId
    costCalendarId
    serviceDate
    subject
    questionType
    question
    requestedAt
    doctorId
    dueOn
    status
    answer
    reply
    repliedAt
  }
}`) as unknown as TypedDocumentString<ReplyInquiryMutation, ReplyInquiryMutationVariables>;
export const FinishInquiryDocument = new TypedDocumentString(`
    mutation FinishInquiry($id: Long!) {
  finishCalculationInquiry(id: $id) {
    ...InquiryFields
  }
}
    fragment InquiryFields on CalculationInquiryView {
  doctorName
  requestedByName
  repliedByName
  sessionId
  hospitalizationId
  source
  overdueDays
  patient {
    id
    patientNumber
    name
  }
  inquiry {
    id
    sessionAccountingId
    costCalendarId
    serviceDate
    subject
    questionType
    question
    requestedAt
    doctorId
    dueOn
    status
    answer
    reply
    repliedAt
  }
}`) as unknown as TypedDocumentString<FinishInquiryMutation, FinishInquiryMutationVariables>;
export const CancelInquiryDocument = new TypedDocumentString(`
    mutation CancelInquiry($id: Long!) {
  cancelCalculationInquiry(id: $id) {
    ...InquiryFields
  }
}
    fragment InquiryFields on CalculationInquiryView {
  doctorName
  requestedByName
  repliedByName
  sessionId
  hospitalizationId
  source
  overdueDays
  patient {
    id
    patientNumber
    name
  }
  inquiry {
    id
    sessionAccountingId
    costCalendarId
    serviceDate
    subject
    questionType
    question
    requestedAt
    doctorId
    dueOn
    status
    answer
    reply
    repliedAt
  }
}`) as unknown as TypedDocumentString<CancelInquiryMutation, CancelInquiryMutationVariables>;
export const RecordRequirementsDocument = new TypedDocumentString(`
    query RecordRequirements($revisionId: Long!) {
  recordRequirements(scoreTableRevisionId: $revisionId) {
    id
    calculationRuleId
    role
    name
    keywords
    recordKind
    responsibleRole
    source
  }
}
    `) as unknown as TypedDocumentString<RecordRequirementsQuery, RecordRequirementsQueryVariables>;
export const RulesForRequirementsDocument = new TypedDocumentString(`
    query RulesForRequirements($revisionId: Long!) {
  calculationRules(scoreTableRevisionId: $revisionId) {
    id
    ruleType
    medicalProcedureMasterId
    needsRecord
    needsDocument
    source
  }
}
    `) as unknown as TypedDocumentString<RulesForRequirementsQuery, RulesForRequirementsQueryVariables>;
export const SaveRecordRequirementDocument = new TypedDocumentString(`
    mutation SaveRecordRequirement($id: Long, $input: RecordRequirementInput!) {
  saveRecordRequirement(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<SaveRecordRequirementMutation, SaveRecordRequirementMutationVariables>;
export const RemoveRecordRequirementDocument = new TypedDocumentString(`
    mutation RemoveRecordRequirement($id: Long!) {
  removeRecordRequirement(id: $id)
}
    `) as unknown as TypedDocumentString<RemoveRecordRequirementMutation, RemoveRecordRequirementMutationVariables>;
export const TryRecordKeywordsDocument = new TypedDocumentString(`
    query TryRecordKeywords($keywords: String!, $text: String!) {
  tryRecordKeywords(keywords: $keywords, text: $text) {
    missing
    warnings
    found {
      keyword
      start
      end
    }
  }
}
    `) as unknown as TypedDocumentString<TryRecordKeywordsQuery, TryRecordKeywordsQueryVariables>;
export const ImportInpatientCostsDocument = new TypedDocumentString(`
    mutation ImportInpatientCosts($hospitalizationId: Long!, $from: Date, $to: Date) {
  importInpatientCosts(
    hospitalizationId: $hospitalizationId
    from: $from
    to: $to
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<ImportInpatientCostsMutation, ImportInpatientCostsMutationVariables>;
export const ChangeCalendarCountsDocument = new TypedDocumentString(`
    mutation ChangeCalendarCounts($unitId: Long!, $counts: [DailyCountInput!]!) {
  changeCalendarCounts(calculationUnitId: $unitId, counts: $counts) {
    totalPoints
  }
}
    `) as unknown as TypedDocumentString<ChangeCalendarCountsMutation, ChangeCalendarCountsMutationVariables>;
export const ChangeCalendarRowDocument = new TypedDocumentString(`
    mutation ChangeCalendarRow($change: CalendarUnitChangeInput!) {
  changeCalendarRow(change: $change) {
    totalPoints
  }
}
    `) as unknown as TypedDocumentString<ChangeCalendarRowMutation, ChangeCalendarRowMutationVariables>;
export const LockCostCalendarDocument = new TypedDocumentString(`
    mutation LockCostCalendar($id: Long!) {
  lockCostCalendar(id: $id) {
    isLocked
  }
}
    `) as unknown as TypedDocumentString<LockCostCalendarMutation, LockCostCalendarMutationVariables>;
export const UnlockCostCalendarDocument = new TypedDocumentString(`
    mutation UnlockCostCalendar($id: Long!) {
  unlockCostCalendar(id: $id) {
    isLocked
  }
}
    `) as unknown as TypedDocumentString<UnlockCostCalendarMutation, UnlockCostCalendarMutationVariables>;
export const ResolveInpatientCostConflictDocument = new TypedDocumentString(`
    mutation ResolveInpatientCostConflict($id: Long!, $resolution: CostSyncConflictResolution!) {
  resolveInpatientCostConflict(conflictId: $id, resolution: $resolution) {
    totalPoints
  }
}
    `) as unknown as TypedDocumentString<ResolveInpatientCostConflictMutation, ResolveInpatientCostConflictMutationVariables>;
export const SetHospitalizationInsuranceDocument = new TypedDocumentString(`
    mutation SetHospitalizationInsurance($id: Long!, $combinationId: Long!, $startDate: Date!) {
  setHospitalizationInsurance(
    hospitalizationId: $id
    insuranceCombinationId: $combinationId
    startDate: $startDate
  ) {
    insuranceName
  }
}
    `) as unknown as TypedDocumentString<SetHospitalizationInsuranceMutation, SetHospitalizationInsuranceMutationVariables>;
export const DeleteCostCalendarDocument = new TypedDocumentString(`
    mutation DeleteCostCalendar($id: Long!) {
  deleteCostCalendar(id: $id)
}
    `) as unknown as TypedDocumentString<DeleteCostCalendarMutation, DeleteCostCalendarMutationVariables>;
export const CostCalendarRevisionsDocument = new TypedDocumentString(`
    query CostCalendarRevisions($calendarId: Long!) {
  costCalendarRevisions(calendarId: $calendarId) {
    ...RevisionFields
  }
}
    fragment RevisionFields on AccountingRevisionView {
  staffName
  revision {
    id
    editedAt
    trigger
    pointDifference
  }
}`) as unknown as TypedDocumentString<CostCalendarRevisionsQuery, CostCalendarRevisionsQueryVariables>;
export const CalendarInvoiceDocument = new TypedDocumentString(`
    query CalendarInvoice($yearMonth: String!) {
  inpatientBillings(yearMonth: $yearMonth) {
    state
    calendar {
      id
    }
    invoice {
      ...InvoiceFields
    }
  }
}
    fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<CalendarInvoiceQuery, CalendarInvoiceQueryVariables>;
export const CostCalendarsDocument = new TypedDocumentString(`
    query CostCalendars($hospitalizationId: Long!) {
  costCalendars(hospitalizationId: $hospitalizationId) {
    id
    yearMonth
  }
  hospitalization(id: $hospitalizationId) {
    insuranceName
    hospitalization {
      id
      status
      admittedOn
      dischargedOn
    }
    patient {
      id
      patientNumber
      name
    }
    alerts {
      ...PatientAlerts
    }
    ward {
      name
    }
    room {
      name
      bedCount
    }
    location {
      bedPosition
    }
  }
  movementHistory(hospitalizationId: $hospitalizationId) {
    locations {
      isCompleted
      movedAt
      wardId
    }
    departments {
      isCompleted
      startDate
      departmentId
    }
  }
}
    fragment PatientAlerts on PatientAlerts {
  allergyNames
  hasInfection
}`) as unknown as TypedDocumentString<CostCalendarsQuery, CostCalendarsQueryVariables>;
export const CostCalendarDocument = new TypedDocumentString(`
    query CostCalendar($id: Long!) {
  costCalendar(id: $id) {
    totalPoints
    dpcPoints
    patientAmount
    privateAmount
    burdenProblems
    missingDates
    calendar {
      id
      yearMonth
      isLocked
      hospitalizationId
    }
    patient {
      id
      name
    }
    charges {
      insuranceCombinationId
      insuranceName
      insuranceAmount
      mealAmount
      isLimited
      yenPerPoint
      accident {
        ...AccidentChargeFields
      }
    }
    rows {
      departmentName
      insuranceName
      totalPoints
      unit {
        id
        categoryCode
        claimType
        insuranceCombinationId
        departmentId
        isAutoCalculated
        accidentSite
        points
        feeAmount
        times
      }
      items {
        ...ItemFields
      }
      days {
        date
        count
      }
    }
    conflicts {
      serviceDate
      orderKind
      conflict {
        id
        reason
      }
    }
    problems {
      ...ProblemFields
    }
  }
}
    fragment AccidentChargeFields on AccidentCharge {
  method
  payer
  copayment
  amounts {
    technical
    medicine
    examination
    other
    total
  }
}
fragment ItemFields on CalculationItemView {
  code
  name
  feeAmount
  isExcluded
  item {
    id
    quantity
    commentMasterId
    commentValue
    medicalProcedureMasterId
    bundledBy
    ratePercent
    specialCharge
    origin
    mealFeeId
    accidentFeeItemId
    statementColumn
    isColumnManual
  }
}
fragment ProblemFields on AccountingProblemReport {
  id
  severity
  message
  isDismissed
  serviceDate
  hintKey
}`) as unknown as TypedDocumentString<CostCalendarQuery, CostCalendarQueryVariables>;
export const CopyFromPreviousMonthDocument = new TypedDocumentString(`
    mutation CopyFromPreviousMonth($calendarId: Long!, $unitIds: [Long!]!) {
  copyFromPreviousMonth(calendarId: $calendarId, calculationUnitIds: $unitIds) {
    totalPoints
  }
}
    `) as unknown as TypedDocumentString<CopyFromPreviousMonthMutation, CopyFromPreviousMonthMutationVariables>;
export const CostCalendarDayDocument = new TypedDocumentString(`
    query CostCalendarDay($calendarId: Long!, $date: Date!) {
  costCalendarDay(calendarId: $calendarId, date: $date) {
    totalPoints
    units {
      ...UnitFields
    }
    bundledItems {
      calculationItemId
      name
      bundledBy
      containers
    }
    problems {
      ...ProblemFields
    }
  }
}
    fragment ItemFields on CalculationItemView {
  code
  name
  feeAmount
  isExcluded
  item {
    id
    quantity
    commentMasterId
    commentValue
    medicalProcedureMasterId
    bundledBy
    ratePercent
    specialCharge
    origin
    mealFeeId
    accidentFeeItemId
    statementColumn
    isColumnManual
  }
}
fragment UnitFields on CalculationUnitView {
  insuranceName
  isCommentOnly
  orderId
  totalPoints
  unit {
    id
    categoryCode
    claimType
    insuranceCombinationId
    departmentId
    isAutoCalculated
    accidentSite
    points
    feeAmount
    times
  }
  items {
    ...ItemFields
  }
}
fragment ProblemFields on AccountingProblemReport {
  id
  severity
  message
  isDismissed
  serviceDate
  hintKey
}`) as unknown as TypedDocumentString<CostCalendarDayQuery, CostCalendarDayQueryVariables>;
export const EditCalendarDayDocument = new TypedDocumentString(`
    mutation EditCalendarDay($calendarId: Long!, $date: Date!, $changes: [CalendarUnitChangeInput!], $additions: [CalculationUnitInput!]) {
  editCalendarDay(
    calendarId: $calendarId
    date: $date
    changes: $changes
    additions: $additions
  ) {
    totalPoints
  }
}
    `) as unknown as TypedDocumentString<EditCalendarDayMutation, EditCalendarDayMutationVariables>;
export const DpcCodingDocument = new TypedDocumentString(`
    query DpcCoding($hospitalizationId: Long!) {
  dpcCoding(hospitalizationId: $hospitalizationId) {
    periodStart
    isSameSeries
    obstacles
    doubts
    feeForServiceReason
    feeForServiceTreatments
    bundledTreatments
    coding {
      status
      decidedAt
    }
    classification {
      ...DpcClass
    }
    candidates {
      judgements
      classification {
        ...DpcClass
      }
    }
    stage {
      period
      dayNumber
      points
    }
    diseases {
      disease {
        id
        displayName
        dpcRole
      }
      master {
        icd10Code
      }
    }
    monthlyAmounts {
      id
      yearMonth
      days1
      days2
      days3
      points
      adjustmentPoints
    }
  }
}
    fragment DpcClass on DpcClassification {
  code
  diseaseName
  day1
  day2
  day3
  points1
  points2
  points3
  isFeeForService
}`) as unknown as TypedDocumentString<DpcCodingQuery, DpcCodingQueryVariables>;
export const DecideDpcCodingDocument = new TypedDocumentString(`
    mutation DecideDpcCoding($hospitalizationId: Long!, $code: String) {
  decideDpcCoding(
    hospitalizationId: $hospitalizationId
    classificationCode: $code
  ) {
    periodStart
  }
}
    `) as unknown as TypedDocumentString<DecideDpcCodingMutation, DecideDpcCodingMutationVariables>;
export const ConfirmDpcCodingDocument = new TypedDocumentString(`
    mutation ConfirmDpcCoding($hospitalizationId: Long!, $code: String) {
  confirmDpcCoding(
    hospitalizationId: $hospitalizationId
    classificationCode: $code
  ) {
    periodStart
  }
}
    `) as unknown as TypedDocumentString<ConfirmDpcCodingMutation, ConfirmDpcCodingMutationVariables>;
export const SwitchDpcToFeeForServiceDocument = new TypedDocumentString(`
    mutation SwitchDpcToFeeForService($hospitalizationId: Long!, $reason: String!) {
  switchDpcToFeeForService(hospitalizationId: $hospitalizationId, reason: $reason) {
    periodStart
  }
}
    `) as unknown as TypedDocumentString<SwitchDpcToFeeForServiceMutation, SwitchDpcToFeeForServiceMutationVariables>;
export const EstimateInpatientChargesDocument = new TypedDocumentString(`
    query EstimateInpatientCharges($hospitalizationId: Long!, $through: Date!) {
  estimateInpatientCharges(
    hospitalizationId: $hospitalizationId
    through: $through
  ) {
    totalAmount
    months {
      yearMonth
      points
      amount
      problems
    }
  }
}
    `) as unknown as TypedDocumentString<EstimateInpatientChargesQuery, EstimateInpatientChargesQueryVariables>;
export const InpatientBillingsDocument = new TypedDocumentString(`
    query InpatientBillings($yearMonth: String!) {
  inpatientBillings(yearMonth: $yearMonth) {
    state
    redProblems
    calendar {
      id
      isLocked
    }
    hospitalization {
      id
      admittedOn
      dischargedOn
      status
    }
    patient {
      id
      patientNumber
      name
      kana
    }
    invoice {
      ...InvoiceFields
    }
  }
}
    fragment InvoiceFields on InvoiceView {
  amount
  paidAmount
  insurerPaidAmount
  balance
  balanceKind
  invoice {
    id
    patientId
    status
    issuedOn
    excludedFromCollection
    sessionAccountingId
    costCalendarId
    accidentStatementId
    overriddenAmount
    overriddenMealAmount
    discountAmount
  }
}`) as unknown as TypedDocumentString<InpatientBillingsQuery, InpatientBillingsQueryVariables>;
export const FailedCostSyncsDocument = new TypedDocumentString(`
    query FailedCostSyncs($date: Date!) {
  inpatientCostSyncs(date: $date, status: "失敗") {
    patient {
      id
      name
    }
  }
}
    `) as unknown as TypedDocumentString<FailedCostSyncsQuery, FailedCostSyncsQueryVariables>;
export const StartInvoiceBatchDocument = new TypedDocumentString(`
    mutation StartInvoiceBatch($calendarIds: [Long!]!) {
  startInpatientInvoiceBatch(costCalendarIds: $calendarIds) {
    batch {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<StartInvoiceBatchMutation, StartInvoiceBatchMutationVariables>;
export const CreateInpatientInvoiceDocument = new TypedDocumentString(`
    mutation CreateInpatientInvoice($calendarId: Long!, $overriddenAmount: Decimal, $overriddenMealAmount: Decimal) {
  createInpatientInvoice(
    costCalendarId: $calendarId
    overriddenAmount: $overriddenAmount
    overriddenMealAmount: $overriddenMealAmount
  ) {
    calendar {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<CreateInpatientInvoiceMutation, CreateInpatientInvoiceMutationVariables>;
export const ConfirmInpatientInvoicesDocument = new TypedDocumentString(`
    mutation ConfirmInpatientInvoices($ids: [Long!]!) {
  confirmInpatientInvoices(invoiceIds: $ids) {
    calendar {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ConfirmInpatientInvoicesMutation, ConfirmInpatientInvoicesMutationVariables>;
export const CancelInpatientInvoiceDocument = new TypedDocumentString(`
    mutation CancelInpatientInvoice($id: Long!) {
  cancelInpatientInvoice(invoiceId: $id) {
    calendar {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<CancelInpatientInvoiceMutation, CancelInpatientInvoiceMutationVariables>;
export const PrintInpatientInvoicesDocument = new TypedDocumentString(`
    mutation PrintInpatientInvoices($ids: [Long!]!) {
  printInpatientInvoices(invoiceIds: $ids) {
    skippedInvoiceIds
    documents {
      ...InpatientDocument
    }
  }
}
    fragment PrivateLines on PrivateLine {
  name
  amount
  taxAmount
}
fragment InpatientDocument on InpatientInvoiceDocument {
  invoiceId
  institutionName
  institutionAddress
  institutionPhoneNumber
  patientNumber
  patientName
  departmentName
  yearMonth
  from
  to
  issuedOn
  charges {
    insuranceName
    points
    burdenRate
    insuranceAmount
    yenPerPoint
    accident {
      __typename
    }
  }
  sections {
    section
    points
  }
  totalPoints
  insuranceAmount
  mealAmount
  privateLines {
    ...PrivateLines
  }
  discountAmount
  totalAmount
}`) as unknown as TypedDocumentString<PrintInpatientInvoicesMutation, PrintInpatientInvoicesMutationVariables>;
export const ImportLabResultsDocument = new TypedDocumentString(`
    mutation ImportLabResults($csv: String!, $isCheckOnly: Boolean!) {
  importLabTestResults(csv: $csv, isCheckOnly: $isCheckOnly) {
    accepted {
      line
      orderId
      labTestName
      value
      abnormalFlag
    }
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportLabResultsMutation, ImportLabResultsMutationVariables>;
export const LabResultsDocument = new TypedDocumentString(`
    query LabResults($patientId: Long!, $from: Date!, $to: Date!) {
  labTestResults(patientId: $patientId, from: $from, to: $to) {
    name
    rows {
      labTest {
        id
        name
        unit
      }
      range {
        lowerLimit
        upperLimit
      }
      cells {
        orderId
        testedOn
        isWaiting
        result {
          value
          abnormalFlag
          comment
        }
      }
    }
  }
}
    `) as unknown as TypedDocumentString<LabResultsQuery, LabResultsQueryVariables>;
export const LabResultSheetDocument = new TypedDocumentString(`
    query LabResultSheet($orderId: Long!, $patientId: Long!, $from: Date!, $to: Date!) {
  labTestResultSheet(orderId: $orderId) {
    entries {
      category
      enteredByName
      labTest {
        id
        name
        unit
      }
      range {
        lowerLimit
        upperLimit
      }
      result {
        value
        abnormalFlag
        comment
        source
        enteredAt
      }
    }
  }
  labTestResults(patientId: $patientId, from: $from, to: $to) {
    rows {
      labTest {
        id
      }
      cells {
        testedOn
        result {
          value
        }
      }
    }
  }
}
    `) as unknown as TypedDocumentString<LabResultSheetQuery, LabResultSheetQueryVariables>;
export const EnterLabResultsDocument = new TypedDocumentString(`
    mutation EnterLabResults($orderId: Long!, $results: [LabTestResultInput!]!) {
  enterLabTestResults(orderId: $orderId, results: $results) {
    order {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<EnterLabResultsMutation, EnterLabResultsMutationVariables>;
export const LabResultHistoryDocument = new TypedDocumentString(`
    query LabResultHistory($orderId: Long!, $labTestId: Long!) {
  labTestResultHistory(orderId: $orderId, labTestId: $labTestId) {
    enteredByName
    result {
      id
      value
      enteredAt
    }
  }
}
    `) as unknown as TypedDocumentString<LabResultHistoryQuery, LabResultHistoryQueryVariables>;
export const SavePatientLanguageDocument = new TypedDocumentString(`
    mutation SavePatientLanguage($patientId: Long!, $input: PatientLanguageInput!) {
  savePatientLanguage(patientId: $patientId, input: $input) {
    ...PatientLanguageFields
  }
}
    fragment PatientLanguageFields on PatientLanguage {
  patientId
  spokenLanguage
  needsInterpreter
  careRequest
  names {
    id
    kind
    name
    source
    confirmedBy
    confirmedAt
  }
  suggestedName
  unagreedExplanations
}`) as unknown as TypedDocumentString<SavePatientLanguageMutation, SavePatientLanguageMutationVariables>;
export const PatientLanguageDocument = new TypedDocumentString(`
    query PatientLanguage($patientId: Long!) {
  patientLanguage(patientId: $patientId) {
    ...PatientLanguageFields
  }
}
    fragment PatientLanguageFields on PatientLanguage {
  patientId
  spokenLanguage
  needsInterpreter
  careRequest
  names {
    id
    kind
    name
    source
    confirmedBy
    confirmedAt
  }
  suggestedName
  unagreedExplanations
}`) as unknown as TypedDocumentString<PatientLanguageQuery, PatientLanguageQueryVariables>;
export const PatientLanguagesDocument = new TypedDocumentString(`
    query PatientLanguages($patientIds: [Long!]!) {
  patientLanguages(patientIds: $patientIds) {
    ...PatientLanguageFields
  }
}
    fragment PatientLanguageFields on PatientLanguage {
  patientId
  spokenLanguage
  needsInterpreter
  careRequest
  names {
    id
    kind
    name
    source
    confirmedBy
    confirmedAt
  }
  suggestedName
  unagreedExplanations
}`) as unknown as TypedDocumentString<PatientLanguagesQuery, PatientLanguagesQueryVariables>;
export const SavePatientNameDocument = new TypedDocumentString(`
    mutation SavePatientName($id: Long, $patientId: Long!, $input: PatientNameInput!) {
  savePatientName(id: $id, patientId: $patientId, input: $input) {
    ...PatientLanguageFields
  }
}
    fragment PatientLanguageFields on PatientLanguage {
  patientId
  spokenLanguage
  needsInterpreter
  careRequest
  names {
    id
    kind
    name
    source
    confirmedBy
    confirmedAt
  }
  suggestedName
  unagreedExplanations
}`) as unknown as TypedDocumentString<SavePatientNameMutation, SavePatientNameMutationVariables>;
export const DeletePatientNameDocument = new TypedDocumentString(`
    mutation DeletePatientName($id: Long!) {
  deletePatientName(id: $id) {
    ...PatientLanguageFields
  }
}
    fragment PatientLanguageFields on PatientLanguage {
  patientId
  spokenLanguage
  needsInterpreter
  careRequest
  names {
    id
    kind
    name
    source
    confirmedBy
    confirmedAt
  }
  suggestedName
  unagreedExplanations
}`) as unknown as TypedDocumentString<DeletePatientNameMutation, DeletePatientNameMutationVariables>;
export const SimilarPatientsDocument = new TypedDocumentString(`
    query SimilarPatients($name: String!, $birthDate: Date) {
  similarPatients(name: $name, birthDate: $birthDate) {
    patient {
      patient {
        id
        patientNumber
        name
        birthDate
        address
      }
    }
    matchedKind
    matchedName
    isSameBirthDate
  }
}
    `) as unknown as TypedDocumentString<SimilarPatientsQuery, SimilarPatientsQueryVariables>;
export const AcceptInvitationDocument = new TypedDocumentString(`
    mutation AcceptInvitation($email: String!, $invitationCode: String!, $password: String!) {
  acceptInvitation(
    email: $email
    invitationCode: $invitationCode
    password: $password
  )
}
    `) as unknown as TypedDocumentString<AcceptInvitationMutation, AcceptInvitationMutationVariables>;
export const ActivateAccountDocument = new TypedDocumentString(`
    mutation ActivateAccount($email: String!, $otp: String!) {
  activateAccount(email: $email, otp: $otp)
}
    `) as unknown as TypedDocumentString<ActivateAccountMutation, ActivateAccountMutationVariables>;
export const RequestPasswordResetDocument = new TypedDocumentString(`
    mutation RequestPasswordReset($email: String!) {
  requestPasswordReset(email: $email)
}
    `) as unknown as TypedDocumentString<RequestPasswordResetMutation, RequestPasswordResetMutationVariables>;
export const ResetPasswordDocument = new TypedDocumentString(`
    mutation ResetPassword($email: String!, $code: String!, $password: String!) {
  resetPassword(email: $email, code: $code, password: $password)
}
    `) as unknown as TypedDocumentString<ResetPasswordMutation, ResetPasswordMutationVariables>;
export const MeasurementCategoriesDocument = new TypedDocumentString(`
    query MeasurementCategories {
  measurementCategories {
    category {
      id
      name
    }
  }
}
    `) as unknown as TypedDocumentString<MeasurementCategoriesQuery, MeasurementCategoriesQueryVariables>;
export const SaveMeasurementDocument = new TypedDocumentString(`
    mutation SaveMeasurement($patientId: Long!, $input: MeasurementInput!) {
  saveMeasurement(patientId: $patientId, input: $input) {
    recordedBy
  }
}
    `) as unknown as TypedDocumentString<SaveMeasurementMutation, SaveMeasurementMutationVariables>;
export const UpdateMeasurementDocument = new TypedDocumentString(`
    mutation UpdateMeasurement($id: Long!, $values: [MeasurementValueInput!]!, $recordedAt: DateTime) {
  updateMeasurement(id: $id, values: $values, recordedAt: $recordedAt) {
    recordedBy
  }
}
    `) as unknown as TypedDocumentString<UpdateMeasurementMutation, UpdateMeasurementMutationVariables>;
export const DeleteMeasurementDocument = new TypedDocumentString(`
    mutation DeleteMeasurement($id: Long!) {
  deleteMeasurement(id: $id) {
    recordedBy
  }
}
    `) as unknown as TypedDocumentString<DeleteMeasurementMutation, DeleteMeasurementMutationVariables>;
export const MeasurementRevisionsDocument = new TypedDocumentString(`
    query MeasurementRevisions($id: Long!) {
  measurementRevisions(measurementRecordId: $id) {
    editedBy
    revision {
      id
      editedAt
      content
    }
  }
}
    `) as unknown as TypedDocumentString<MeasurementRevisionsQuery, MeasurementRevisionsQueryVariables>;
export const MeasurementSheetDocument = new TypedDocumentString(`
    query MeasurementSheet($patientId: Long!, $categoryId: Long!) {
  measurementSheet(patientId: $patientId, measurementCategoryId: $categoryId) {
    items {
      isVisible
      item {
        id
        name
        section
        unit
        description
        inputType
        decimalPlaces
        isRequired
        acceptsOutOfRange
        aggregateMethod
      }
      normalRange {
        lowerLimit
        upperLimit
      }
      options {
        label
        score
      }
    }
  }
}
    `) as unknown as TypedDocumentString<MeasurementSheetQuery, MeasurementSheetQueryVariables>;
export const MeasurementsDocument = new TypedDocumentString(`
    query Measurements($patientId: Long!, $categoryId: Long!, $from: Date!, $to: Date!) {
  measurements(
    patientId: $patientId
    measurementCategoryId: $categoryId
    from: $from
    to: $to
  ) {
    recordedBy
    updatedBy
    record {
      id
      recordedAt
      updatedAt
    }
    values {
      measurementItemId
      value
      memo
      abnormalFlag
    }
  }
}
    `) as unknown as TypedDocumentString<MeasurementsQuery, MeasurementsQueryVariables>;
export const StayForMedicalCategoryDocument = new TypedDocumentString(`
    query StayForMedicalCategory($patientId: Long!) {
  hospitalizations(patientId: $patientId) {
    hospitalization {
      id
      status
    }
    ward {
      wardType
    }
  }
}
    `) as unknown as TypedDocumentString<StayForMedicalCategoryQuery, StayForMedicalCategoryQueryVariables>;
export const MedicalCategoriesDocument = new TypedDocumentString(`
    query MedicalCategories($hospitalizationId: Long!) {
  medicalCategories(hospitalizationId: $hospitalizationId) {
    id
    medicalCategory
    targetCategory
    startDate
    endDate
  }
}
    `) as unknown as TypedDocumentString<MedicalCategoriesQuery, MedicalCategoriesQueryVariables>;
export const RegisterMedicalCategoryDocument = new TypedDocumentString(`
    mutation RegisterMedicalCategory($hospitalizationId: Long!, $input: MedicalCategoryInput!) {
  registerMedicalCategory(hospitalizationId: $hospitalizationId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterMedicalCategoryMutation, RegisterMedicalCategoryMutationVariables>;
export const UpdateMedicalCategoryDocument = new TypedDocumentString(`
    mutation UpdateMedicalCategory($id: Long!, $input: MedicalCategoryInput!) {
  updateMedicalCategory(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateMedicalCategoryMutation, UpdateMedicalCategoryMutationVariables>;
export const SetItemVisibilityDocument = new TypedDocumentString(`
    mutation SetItemVisibility($patientId: Long!, $itemId: Long!, $isVisible: Boolean!) {
  setMeasurementItemVisibility(
    patientId: $patientId
    measurementItemId: $itemId
    isVisible: $isVisible
  ) {
    isVisible
  }
}
    `) as unknown as TypedDocumentString<SetItemVisibilityMutation, SetItemVisibilityMutationVariables>;
export const AllergiesForOrderDocument = new TypedDocumentString(`
    query AllergiesForOrder($patientId: Long!, $kind: OrderKind!) {
  allergiesForOrder(patientId: $patientId, kind: $kind) {
    category
    isNone
    isUnconfirmed
    active {
      name
    }
  }
}
    `) as unknown as TypedDocumentString<AllergiesForOrderQuery, AllergiesForOrderQueryVariables>;
export const PrescriptionIssuesDocument = new TypedDocumentString(`
    query PrescriptionIssues($orderId: Long!) {
  prescriptionIssues(orderId: $orderId) {
    id
    issueType
    registeredAt
    status
    exchangeNumber
  }
}
    `) as unknown as TypedDocumentString<PrescriptionIssuesQuery, PrescriptionIssuesQueryVariables>;
export const PrescriptionSheetDocument = new TypedDocumentString(`
    query PrescriptionSheet($orderId: Long!) {
  prescriptionSheet(orderId: $orderId) {
    ...PrescriptionSheet
  }
}
    fragment PrescriptionSheet on PrescriptionSheet {
  title
  exchangeNumber
  institutionName
  institutionAddress
  institutionPhoneNumber
  patientName
  patientBirthDate
  patientAddress
  doctorName
  narcoticLicenseNumber
  issuedOn
  validUntil
  refillCount
  insurerNumber
  insuranceSymbol
  insuranceNumber
  relationship
  subsidies {
    payerNumber
    recipientNumber
  }
  lines
  remarks
}`) as unknown as TypedDocumentString<PrescriptionSheetQuery, PrescriptionSheetQueryVariables>;
export const IssuePrescriptionDocument = new TypedDocumentString(`
    mutation IssuePrescription($orderId: Long!, $issueType: ElectronicPrescriptionIssueType!) {
  issuePrescription(orderId: $orderId, issueType: $issueType) {
    notice
    sheet {
      ...PrescriptionSheet
    }
  }
}
    fragment PrescriptionSheet on PrescriptionSheet {
  title
  exchangeNumber
  institutionName
  institutionAddress
  institutionPhoneNumber
  patientName
  patientBirthDate
  patientAddress
  doctorName
  narcoticLicenseNumber
  issuedOn
  validUntil
  refillCount
  insurerNumber
  insuranceSymbol
  insuranceNumber
  relationship
  subsidies {
    payerNumber
    recipientNumber
  }
  lines
  remarks
}`) as unknown as TypedDocumentString<IssuePrescriptionMutation, IssuePrescriptionMutationVariables>;
export const AuthenticateWithHpkiDocument = new TypedDocumentString(`
    mutation AuthenticateWithHpki($pin: String!) {
  authenticateWithHpki(pin: $pin)
}
    `) as unknown as TypedDocumentString<AuthenticateWithHpkiMutation, AuthenticateWithHpkiMutationVariables>;
export const CancelPrescriptionIssueDocument = new TypedDocumentString(`
    mutation CancelPrescriptionIssue($id: Long!) {
  cancelPrescriptionIssue(id: $id) {
    id
  }
}
    `) as unknown as TypedDocumentString<CancelPrescriptionIssueMutation, CancelPrescriptionIssueMutationVariables>;
export const SearchMedicinesDocument = new TypedDocumentString(`
    query SearchMedicines($keyword: String!, $on: Date) {
  searchMedicines(keyword: $keyword, on: $on) {
    facilityMedicine {
      id
      name
      unit
      dosageForms
      bloodKind
    }
    medicine {
      isNarcotic
      isSelfInjectable
      maxDays
    }
  }
}
    `) as unknown as TypedDocumentString<SearchMedicinesQuery, SearchMedicinesQueryVariables>;
export const SearchPhysiologicalTestsDocument = new TypedDocumentString(`
    query SearchPhysiologicalTests($keyword: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {
  searchPhysiologicalTests(keyword: $keyword, on: $on, setting: $setting) {
    code
    name
    sectionCode
    points
    pointType
    itemKind
  }
}
    `) as unknown as TypedDocumentString<SearchPhysiologicalTestsQuery, SearchPhysiologicalTestsQueryVariables>;
export const SearchAccountingItemsDocument = new TypedDocumentString(`
    query SearchAccountingItems($keyword: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {
  searchAccountingItems(keyword: $keyword, on: $on, setting: $setting) {
    totalProcedures
    procedures {
      code
      name
      sectionCode
      points
      pointType
      itemKind
    }
    medicines {
      facilityMedicine {
        id
        name
        unit
      }
      medicine {
        code
      }
    }
    equipment {
      code
      name
      unit
    }
    nonInsuredServices {
      id
      name
    }
  }
}
    `) as unknown as TypedDocumentString<SearchAccountingItemsQuery, SearchAccountingItemsQueryVariables>;
export const SearchNationalMedicinesDocument = new TypedDocumentString(`
    query SearchNationalMedicines($keyword: String!, $on: Date) {
  searchNationalMedicines(keyword: $keyword, on: $on) {
    code
    name
    unit
    price
    dosageForm
  }
}
    `) as unknown as TypedDocumentString<SearchNationalMedicinesQuery, SearchNationalMedicinesQueryVariables>;
export const SearchCommentsDocument = new TypedDocumentString(`
    query SearchComments($keyword: String!) {
  searchComments(keyword: $keyword) {
    code
    text
    needsValue
  }
}
    `) as unknown as TypedDocumentString<SearchCommentsQuery, SearchCommentsQueryVariables>;
export const OrderPrescriptionDocument = new TypedDocumentString(`
    mutation OrderPrescription($header: OrderHeaderInput!, $input: PrescriptionInput!) {
  orderPrescription(header: $header, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<OrderPrescriptionMutation, OrderPrescriptionMutationVariables>;
export const OrderInjectionDocument = new TypedDocumentString(`
    mutation OrderInjection($header: OrderHeaderInput!, $input: InjectionInput!) {
  orderInjection(header: $header, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<OrderInjectionMutation, OrderInjectionMutationVariables>;
export const OrderLabTestsDocument = new TypedDocumentString(`
    mutation OrderLabTests($header: OrderHeaderInput!, $input: LabTestOrderInput!) {
  orderLabTests(header: $header, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<OrderLabTestsMutation, OrderLabTestsMutationVariables>;
export const OrderPhysiologicalTestsDocument = new TypedDocumentString(`
    mutation OrderPhysiologicalTests($header: OrderHeaderInput!, $input: PhysiologicalOrderInput!) {
  orderPhysiologicalTests(header: $header, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<OrderPhysiologicalTestsMutation, OrderPhysiologicalTestsMutationVariables>;
export const OrderImagingDocument = new TypedDocumentString(`
    mutation OrderImaging($header: OrderHeaderInput!, $input: ImagingOrderInput!) {
  orderImaging(header: $header, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<OrderImagingMutation, OrderImagingMutationVariables>;
export const OrderRehabilitationDocument = new TypedDocumentString(`
    mutation OrderRehabilitation($header: OrderHeaderInput!, $input: RehabilitationInput!) {
  orderRehabilitation(header: $header, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<OrderRehabilitationMutation, OrderRehabilitationMutationVariables>;
export const OrderMealDocument = new TypedDocumentString(`
    mutation OrderMeal($header: OrderHeaderInput!, $input: MealOrderInput!) {
  orderMeal(header: $header, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<OrderMealMutation, OrderMealMutationVariables>;
export const RequestAccountingDocument = new TypedDocumentString(`
    mutation RequestAccounting($header: OrderHeaderInput!, $input: AccountingRequestInput!) {
  requestAccounting(header: $header, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<RequestAccountingMutation, RequestAccountingMutationVariables>;
export const OrderTransfusionDocument = new TypedDocumentString(`
    mutation OrderTransfusion($header: OrderHeaderInput!, $input: TransfusionInput!) {
  orderTransfusion(header: $header, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<OrderTransfusionMutation, OrderTransfusionMutationVariables>;
export const ChangePrescriptionDocument = new TypedDocumentString(`
    mutation ChangePrescription($id: Long!, $change: OrderChangeInput!, $input: PrescriptionInput!) {
  changePrescription(id: $id, change: $change, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<ChangePrescriptionMutation, ChangePrescriptionMutationVariables>;
export const ChangeInjectionDocument = new TypedDocumentString(`
    mutation ChangeInjection($id: Long!, $change: OrderChangeInput!, $input: InjectionInput!) {
  changeInjection(id: $id, change: $change, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<ChangeInjectionMutation, ChangeInjectionMutationVariables>;
export const ChangeLabTestsDocument = new TypedDocumentString(`
    mutation ChangeLabTests($id: Long!, $change: OrderChangeInput!, $input: LabTestOrderInput!) {
  changeLabTests(id: $id, change: $change, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<ChangeLabTestsMutation, ChangeLabTestsMutationVariables>;
export const ChangePhysiologicalTestsDocument = new TypedDocumentString(`
    mutation ChangePhysiologicalTests($id: Long!, $change: OrderChangeInput!, $input: PhysiologicalOrderInput!) {
  changePhysiologicalTests(id: $id, change: $change, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<ChangePhysiologicalTestsMutation, ChangePhysiologicalTestsMutationVariables>;
export const ChangeImagingDocument = new TypedDocumentString(`
    mutation ChangeImaging($id: Long!, $change: OrderChangeInput!, $input: ImagingOrderInput!) {
  changeImaging(id: $id, change: $change, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<ChangeImagingMutation, ChangeImagingMutationVariables>;
export const ChangeMealDocument = new TypedDocumentString(`
    mutation ChangeMeal($id: Long!, $change: OrderChangeInput!, $input: MealOrderInput!) {
  changeMeal(id: $id, change: $change, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<ChangeMealMutation, ChangeMealMutationVariables>;
export const ChangeAccountingRequestDocument = new TypedDocumentString(`
    mutation ChangeAccountingRequest($id: Long!, $change: OrderChangeInput!, $input: AccountingRequestInput!) {
  changeAccountingRequest(id: $id, change: $change, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<ChangeAccountingRequestMutation, ChangeAccountingRequestMutationVariables>;
export const ChangeTransfusionDocument = new TypedDocumentString(`
    mutation ChangeTransfusion($id: Long!, $change: OrderChangeInput!, $input: TransfusionInput!) {
  changeTransfusion(id: $id, change: $change, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<ChangeTransfusionMutation, ChangeTransfusionMutationVariables>;
export const UpdateRehabilitationDocument = new TypedDocumentString(`
    mutation UpdateRehabilitation($orderId: Long!, $startDate: Date!, $note: String, $input: RehabilitationInput!) {
  updateRehabilitation(
    orderId: $orderId
    startDate: $startDate
    note: $note
    input: $input
  ) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<UpdateRehabilitationMutation, UpdateRehabilitationMutationVariables>;
export const ConfirmOrderCancellationDocument = new TypedDocumentString(`
    mutation ConfirmOrderCancellation($id: Long!) {
  confirmOrderCancellation(id: $id) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<ConfirmOrderCancellationMutation, ConfirmOrderCancellationMutationVariables>;
export const JudgeOtcSimilarDocument = new TypedDocumentString(`
    mutation JudgeOtcSimilar($orderRpItemId: Long!, $input: OtcJudgementInput!) {
  judgeOtcSimilar(orderRpItemId: $orderRpItemId, input: $input) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<JudgeOtcSimilarMutation, JudgeOtcSimilarMutationVariables>;
export const StandardRehabilitationLimitDocument = new TypedDocumentString(`
    query StandardRehabilitationLimit($diseaseCategory: RehabilitationOrderDetailDiseaseCategory!, $startDateForLimit: Date!) {
  standardRehabilitationLimit(
    diseaseCategory: $diseaseCategory
    startDateForLimit: $startDateForLimit
  )
}
    `) as unknown as TypedDocumentString<StandardRehabilitationLimitQuery, StandardRehabilitationLimitQueryVariables>;
export const OrderMastersDocument = new TypedDocumentString(`
    query OrderMasters($on: Date!, $patientId: Long!, $hasPatient: Boolean!, $needsBlood: Boolean!) {
  labTests(on: $on, onlyOrderable: true) {
    id
    name
    resultCategory
  }
  imagingDevices(on: $on) {
    id
    name
    method
  }
  imagingOptions(on: $on) {
    id
    kind
    name
    method
    hasLaterality
  }
  mealItems(on: $on) {
    id
    category
    name
  }
  patientDiseases(patientId: $patientId) @include(if: $hasPatient) {
    disease {
      id
      displayName
      endDate
    }
  }
  transfusionReadiness(patientId: $patientId) @include(if: $hasPatient) {
    consentFiles {
      id
      title
    }
  }
  facilityMedicines(on: $on) @include(if: $needsBlood) {
    facilityMedicine {
      id
      name
      bloodKind
    }
  }
}
    `) as unknown as TypedDocumentString<OrderMastersQuery, OrderMastersQueryVariables>;
export const CancelOrderDocument = new TypedDocumentString(`
    mutation CancelOrder($id: Long!, $reason: String!) {
  cancelOrder(id: $id, reason: $reason) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<CancelOrderMutation, CancelOrderMutationVariables>;
export const DiscontinueOrderDocument = new TypedDocumentString(`
    mutation DiscontinueOrder($id: Long!, $from: Date!, $rpNumber: Int, $reason: String) {
  discontinueOrder(id: $id, from: $from, rpNumber: $rpNumber, reason: $reason) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<DiscontinueOrderMutation, DiscontinueOrderMutationVariables>;
export const DecideOrderDateDocument = new TypedDocumentString(`
    mutation DecideOrderDate($id: Long!, $date: Date!) {
  decideOrderDate(id: $id, date: $date) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<DecideOrderDateMutation, DecideOrderDateMutationVariables>;
export const OrderHistoryDocument = new TypedDocumentString(`
    query OrderHistory($orderId: Long!) {
  orderHistory(orderId: $orderId) {
    changedAt
    changedBy
    status
    reason
    changes
  }
}
    `) as unknown as TypedDocumentString<OrderHistoryQuery, OrderHistoryQueryVariables>;
export const OtcSimilarCheckDocument = new TypedDocumentString(`
    query OtcSimilarCheck($patientId: Long!, $medicineIds: [Long!]!, $isInpatient: Boolean!, $on: Date!) {
  otcSimilarCheck(
    patientId: $patientId
    facilityMedicineIds: $medicineIds
    isInpatient: $isInpatient
    on: $on
  ) {
    automaticReason
    pregnancyNotice
    pregnancyAnswer {
      answeredOn
      pregnancy
      isLactating
      method
    }
    medicines {
      facilityMedicineId
      suggestedResult
      usedSince
      longTermFrom
      master {
        isExemptForPregnancy
        isExemptForLactation
        longTermCondition
      }
      exemptIndications {
        indication
      }
      previous {
        prescribedOn
        judgement {
          result
          exemptReason
        }
      }
    }
  }
}
    `) as unknown as TypedDocumentString<OtcSimilarCheckQuery, OtcSimilarCheckQueryVariables>;
export const PatientOrdersDocument = new TypedDocumentString(`
    query PatientOrders($patientId: Long!, $kind: OrderKind, $after: Long) {
  patientOrders(
    patientId: $patientId
    kind: $kind
    includesCancelled: true
    after: $after
  ) {
    hasMoreEnded
    activeOrders {
      ...OrderFields
    }
    endedOrders {
      ...OrderFields
    }
  }
}
    fragment RpFields on RpView {
  usageName
  rp {
    id
    rpNumber
    dosageForm
    prescriptionType
    dispensing
    dosageUsageId
    usageNote
    isAsNeeded
    days
    repeatCount
    intervalDays
    isExcludedFromPolypharmacy
    dispensingInstruction
    bodySite
    excessReason
    injectionTechnique
    infusionRate
    isSlidingScale
    discontinuedFrom
  }
  timings {
    scheduledTime
    timing
  }
  items {
    code
    name
    isNarcotic
    item {
      id
      facilityMedicineId
      equipmentMasterId
      dose
      unit
      billingQuantity
      isBroughtIn
      isWardStock
      genericSubstitution
      noSubstitutionReason
      selectedTreatmentReason
      comment
      isCommentPrinted
    }
    otcSimilarJudgement {
      result
      exemptReason
      evidence
      useStartedOn
    }
  }
}
fragment OrderContentFields on OrderContent {
  __typename
  ... on Prescription {
    rps {
      ...RpFields
    }
  }
  ... on Injection {
    rps {
      ...RpFields
    }
  }
  ... on LabTestContent {
    tests: items {
      item {
        isUrgent
      }
      labTest {
        id
        name
      }
    }
  }
  ... on PhysiologicalContent {
    procedures: items {
      item {
        comment
      }
      procedure {
        code
        name
      }
    }
  }
  ... on ImagingContent {
    imaging: detail {
      imagingDeviceId
      modality
      bodyPartOptionId
      bodyPart
      laterality
      directions
      imageCount
      condition
      contrastMethod
      contrastMedicineId
      contrastQuantity
      supplement
    }
    contrastMedicine {
      id
      name
      unit
    }
  }
  ... on RehabilitationContent {
    rehabilitation: detail {
      diseaseCategory
      patientDiseaseId
      startReason
      startDateForLimit
      hasPt
      hasOt
      hasSt
      ptContent
      otContent
      stContent
      complication
      contraindication
      goal
      location
      planEvaluatedOn
      additionTarget
      additionStartReason
      additionStartDate
      earlyAdditionAdmissionDate
      previousAdmissionDate
      isTransferredIn
    }
    disease {
      displayName
    }
    acutePeriods {
      state
      isSuspected
      startedOn
      endedOn
    }
    additionPeriods {
      addition
      to
    }
  }
  ... on MealContent {
    meal: detail {
      startTiming
      endTiming
      dietItemId
      specialDietKind
      specialDietDisease
      isOnlyTubeProduct
      stapleItemId
      sideItemId
      tubeItemId
      drinkItemId
      caution
    }
    diet {
      name
    }
    staple {
      name
    }
    side {
      name
    }
    tube {
      name
    }
    drink {
      name
    }
  }
  ... on AccountingRequestContent {
    undecided {
      sectionCode
      name
      choiceValues
      quantity
      note
    }
    requests: items {
      code
      name
      item {
        medicalProcedureMasterId
        facilityMedicineId
        equipmentMasterId
        nonInsuredServiceId
        quantity
        minutes
        note
      }
    }
  }
  ... on TransfusionContent {
    transfusion: detail {
      facilityMedicineId
      product
      units
      scheduledTime
      bloodTypeConfirmed
      consentFileId
      emergencyReason
    }
    bags
    medicine {
      unit
    }
  }
}
fragment OrderFields on OrderView {
  createdByName
  doctorName
  order {
    id
    kind
    scope
    status
    sessionId
    hospitalizationId
    patientId
    doctorId
    createdBy
    startDate
    endDate
    note
    refillCount
    insuranceCombinationId
  }
  content {
    ...OrderContentFields
  }
}`) as unknown as TypedDocumentString<PatientOrdersQuery, PatientOrdersQueryVariables>;
export const RecordPregnancyAnswerDocument = new TypedDocumentString(`
    mutation RecordPregnancyAnswer($patientId: Long!, $input: PregnancyAnswerInput!) {
  recordPregnancyAnswer(patientId: $patientId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RecordPregnancyAnswerMutation, RecordPregnancyAnswerMutationVariables>;
export const PrescriptionSettingsDocument = new TypedDocumentString(`
    query PrescriptionSettings($on: Date!) {
  dosageUsages(on: $on) {
    id
    name
    isAsNeeded
  }
  hospitalSettings {
    medicalInstitution {
      isRefillEnabled
    }
  }
}
    `) as unknown as TypedDocumentString<PrescriptionSettingsQuery, PrescriptionSettingsQueryVariables>;
export const PrescriptionDefaultsDocument = new TypedDocumentString(`
    query PrescriptionDefaults($hospitalizationId: Long!) {
  prescriptionDefaults(hospitalizationId: $hospitalizationId) {
    prescriptionType
    startDate
    days
  }
}
    `) as unknown as TypedDocumentString<PrescriptionDefaultsQuery, PrescriptionDefaultsQueryVariables>;
export const ProcedureChoicesDocument = new TypedDocumentString(`
    query ProcedureChoices($sectionCode: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {
  procedureChoices(sectionCode: $sectionCode, on: $on, setting: $setting) {
    values {
      name
      options
    }
    procedures {
      code
      name
      points
      itemKind
      choiceCondition
    }
  }
}
    `) as unknown as TypedDocumentString<ProcedureChoicesQuery, ProcedureChoicesQueryVariables>;
export const SessionOrdersDocument = new TypedDocumentString(`
    query SessionOrders($sessionId: Long!) {
  orders(sessionId: $sessionId) {
    ...OrderFields
  }
}
    fragment RpFields on RpView {
  usageName
  rp {
    id
    rpNumber
    dosageForm
    prescriptionType
    dispensing
    dosageUsageId
    usageNote
    isAsNeeded
    days
    repeatCount
    intervalDays
    isExcludedFromPolypharmacy
    dispensingInstruction
    bodySite
    excessReason
    injectionTechnique
    infusionRate
    isSlidingScale
    discontinuedFrom
  }
  timings {
    scheduledTime
    timing
  }
  items {
    code
    name
    isNarcotic
    item {
      id
      facilityMedicineId
      equipmentMasterId
      dose
      unit
      billingQuantity
      isBroughtIn
      isWardStock
      genericSubstitution
      noSubstitutionReason
      selectedTreatmentReason
      comment
      isCommentPrinted
    }
    otcSimilarJudgement {
      result
      exemptReason
      evidence
      useStartedOn
    }
  }
}
fragment OrderContentFields on OrderContent {
  __typename
  ... on Prescription {
    rps {
      ...RpFields
    }
  }
  ... on Injection {
    rps {
      ...RpFields
    }
  }
  ... on LabTestContent {
    tests: items {
      item {
        isUrgent
      }
      labTest {
        id
        name
      }
    }
  }
  ... on PhysiologicalContent {
    procedures: items {
      item {
        comment
      }
      procedure {
        code
        name
      }
    }
  }
  ... on ImagingContent {
    imaging: detail {
      imagingDeviceId
      modality
      bodyPartOptionId
      bodyPart
      laterality
      directions
      imageCount
      condition
      contrastMethod
      contrastMedicineId
      contrastQuantity
      supplement
    }
    contrastMedicine {
      id
      name
      unit
    }
  }
  ... on RehabilitationContent {
    rehabilitation: detail {
      diseaseCategory
      patientDiseaseId
      startReason
      startDateForLimit
      hasPt
      hasOt
      hasSt
      ptContent
      otContent
      stContent
      complication
      contraindication
      goal
      location
      planEvaluatedOn
      additionTarget
      additionStartReason
      additionStartDate
      earlyAdditionAdmissionDate
      previousAdmissionDate
      isTransferredIn
    }
    disease {
      displayName
    }
    acutePeriods {
      state
      isSuspected
      startedOn
      endedOn
    }
    additionPeriods {
      addition
      to
    }
  }
  ... on MealContent {
    meal: detail {
      startTiming
      endTiming
      dietItemId
      specialDietKind
      specialDietDisease
      isOnlyTubeProduct
      stapleItemId
      sideItemId
      tubeItemId
      drinkItemId
      caution
    }
    diet {
      name
    }
    staple {
      name
    }
    side {
      name
    }
    tube {
      name
    }
    drink {
      name
    }
  }
  ... on AccountingRequestContent {
    undecided {
      sectionCode
      name
      choiceValues
      quantity
      note
    }
    requests: items {
      code
      name
      item {
        medicalProcedureMasterId
        facilityMedicineId
        equipmentMasterId
        nonInsuredServiceId
        quantity
        minutes
        note
      }
    }
  }
  ... on TransfusionContent {
    transfusion: detail {
      facilityMedicineId
      product
      units
      scheduledTime
      bloodTypeConfirmed
      consentFileId
      emergencyReason
    }
    bags
    medicine {
      unit
    }
  }
}
fragment OrderFields on OrderView {
  createdByName
  doctorName
  order {
    id
    kind
    scope
    status
    sessionId
    hospitalizationId
    patientId
    doctorId
    createdBy
    startDate
    endDate
    note
    refillCount
    insuranceCombinationId
  }
  content {
    ...OrderContentFields
  }
}`) as unknown as TypedDocumentString<SessionOrdersQuery, SessionOrdersQueryVariables>;
export const OrderSetChoicesDocument = new TypedDocumentString(`
    query OrderSetChoices($patientId: Long!, $on: Date!) {
  orderSets(patientId: $patientId, on: $on) {
    orderSet {
      id
      kind
      name
      orderSetFolderId
    }
    items {
      itemKind
    }
  }
  orderSetFolders {
    id
    name
  }
  clinicalDocumentTypes {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<OrderSetChoicesQuery, OrderSetChoicesQueryVariables>;
export const ExpandedSetDocument = new TypedDocumentString(`
    query ExpandedSet($id: Long!, $patientId: Long!, $startDate: Date!) {
  expandOrderSet(orderSetId: $id, patientId: $patientId, startDate: $startDate) {
    items {
      itemKind
      content
      displayName
      unusableCodes
    }
  }
}
    `) as unknown as TypedDocumentString<ExpandedSetQuery, ExpandedSetQueryVariables>;
export const ApplyOrderSetDocument = new TypedDocumentString(`
    mutation ApplyOrderSet($id: Long!, $header: OrderHeaderInput!, $items: [OrderSetItemInput!]!, $documentTypeId: Long) {
  applyOrderSet(
    orderSetId: $id
    header: $header
    items: $items
    clinicalDocumentTypeId: $documentTypeId
  ) {
    orders {
      doctorName
    }
  }
}
    `) as unknown as TypedDocumentString<ApplyOrderSetMutation, ApplyOrderSetMutationVariables>;
export const PatientInfectionsDocument = new TypedDocumentString(`
    query PatientInfections($patientId: Long!) {
  patientPrecautions(patientId: $patientId) {
    infections {
      id
      name
      isSuspected
      startedOn
      endedOn
    }
  }
}
    `) as unknown as TypedDocumentString<PatientInfectionsQuery, PatientInfectionsQueryVariables>;
export const ChangeBurdenRateDocument = new TypedDocumentString(`
    mutation ChangeBurdenRate($id: Long!, $burdenRate: Int!, $effectiveFrom: Date!) {
  changeBurdenRate(
    id: $id
    burdenRate: $burdenRate
    effectiveFrom: $effectiveFrom
  ) {
    warnings
  }
}
    `) as unknown as TypedDocumentString<ChangeBurdenRateMutation, ChangeBurdenRateMutationVariables>;
export const RecordOtherPaymentDocument = new TypedDocumentString(`
    mutation RecordOtherPayment($patientSubsidyId: Long!, $amount: Decimal!, $paidOn: Date!) {
  recordOtherInstitutionPayment(
    patientSubsidyId: $patientSubsidyId
    amount: $amount
    paidOn: $paidOn
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<RecordOtherPaymentMutation, RecordOtherPaymentMutationVariables>;
export const RemoveOtherPaymentDocument = new TypedDocumentString(`
    mutation RemoveOtherPayment($id: Long!) {
  removeOtherInstitutionPayment(id: $id)
}
    `) as unknown as TypedDocumentString<RemoveOtherPaymentMutation, RemoveOtherPaymentMutationVariables>;
export const RegisterAllergyDocument = new TypedDocumentString(`
    mutation RegisterAllergy($patientId: Long!, $input: AllergyInput!) {
  registerPatientAllergy(patientId: $patientId, input: $input) {
    allergies {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterAllergyMutation, RegisterAllergyMutationVariables>;
export const UpdateAllergyDocument = new TypedDocumentString(`
    mutation UpdateAllergy($id: Long!, $input: AllergyInput!) {
  updatePatientAllergy(id: $id, input: $input) {
    allergies {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<UpdateAllergyMutation, UpdateAllergyMutationVariables>;
export const DeleteAllergyDocument = new TypedDocumentString(`
    mutation DeleteAllergy($id: Long!) {
  deletePatientAllergy(id: $id) {
    allergies {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<DeleteAllergyMutation, DeleteAllergyMutationVariables>;
export const RegisterInfectionDocument = new TypedDocumentString(`
    mutation RegisterInfection($patientId: Long!, $input: InfectionInput!) {
  registerPatientInfection(patientId: $patientId, input: $input) {
    infections {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterInfectionMutation, RegisterInfectionMutationVariables>;
export const UpdateInfectionDocument = new TypedDocumentString(`
    mutation UpdateInfection($id: Long!, $input: InfectionInput!) {
  updatePatientInfection(id: $id, input: $input) {
    infections {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<UpdateInfectionMutation, UpdateInfectionMutationVariables>;
export const DeleteInfectionDocument = new TypedDocumentString(`
    mutation DeleteInfection($id: Long!) {
  deletePatientInfection(id: $id) {
    infections {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<DeleteInfectionMutation, DeleteInfectionMutationVariables>;
export const PatientPrecautionsDocument = new TypedDocumentString(`
    query PatientPrecautions($patientId: Long!) {
  patientPrecautions(patientId: $patientId) {
    allergies {
      id
      category
      name
      medicineCode
      startedOn
      endedOn
    }
    infections {
      id
      name
      isSuspected
      isDisclosed
      startedOn
      endedOn
    }
    statuses {
      category
      isNone
      isUnconfirmed
      lastRecordedBy
      lastRecord {
        id
        kind
        recordedAt
        recordedBy
      }
      active {
        name
      }
    }
  }
}
    `) as unknown as TypedDocumentString<PatientPrecautionsQuery, PatientPrecautionsQueryVariables>;
export const ConfirmAllergiesDocument = new TypedDocumentString(`
    mutation ConfirmAllergies($patientId: Long!, $category: PatientAllergyCategory!) {
  confirmAllergies(patientId: $patientId, category: $category) {
    statuses {
      category
    }
  }
}
    `) as unknown as TypedDocumentString<ConfirmAllergiesMutation, ConfirmAllergiesMutationVariables>;
export const CancelAllergyConfirmationDocument = new TypedDocumentString(`
    mutation CancelAllergyConfirmation($id: Long!) {
  cancelAllergyConfirmation(id: $id) {
    statuses {
      category
    }
  }
}
    `) as unknown as TypedDocumentString<CancelAllergyConfirmationMutation, CancelAllergyConfirmationMutationVariables>;
export const RegisterHealthInsuranceDocument = new TypedDocumentString(`
    mutation RegisterHealthInsurance($patientId: Long!, $input: HealthInsuranceInput!) {
  registerHealthInsurance(patientId: $patientId, input: $input) {
    warnings
  }
}
    `) as unknown as TypedDocumentString<RegisterHealthInsuranceMutation, RegisterHealthInsuranceMutationVariables>;
export const UpdateHealthInsuranceDocument = new TypedDocumentString(`
    mutation UpdateHealthInsurance($id: Long!, $input: HealthInsuranceInput!) {
  updateHealthInsurance(id: $id, input: $input) {
    warnings
  }
}
    `) as unknown as TypedDocumentString<UpdateHealthInsuranceMutation, UpdateHealthInsuranceMutationVariables>;
export const RegisterAccidentInsuranceDocument = new TypedDocumentString(`
    mutation RegisterAccidentInsurance($patientId: Long!, $input: AccidentInsuranceInput!) {
  registerAccidentInsurance(patientId: $patientId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterAccidentInsuranceMutation, RegisterAccidentInsuranceMutationVariables>;
export const UpdateAccidentInsuranceDocument = new TypedDocumentString(`
    mutation UpdateAccidentInsurance($id: Long!, $input: AccidentInsuranceInput!) {
  updateAccidentInsurance(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateAccidentInsuranceMutation, UpdateAccidentInsuranceMutationVariables>;
export const RemoveAccidentInsuranceDocument = new TypedDocumentString(`
    mutation RemoveAccidentInsurance($id: Long!) {
  removeAccidentInsurance(id: $id)
}
    `) as unknown as TypedDocumentString<RemoveAccidentInsuranceMutation, RemoveAccidentInsuranceMutationVariables>;
export const RegisterPatientSubsidyDocument = new TypedDocumentString(`
    mutation RegisterPatientSubsidy($patientId: Long!, $input: PatientSubsidyInput!) {
  registerPatientSubsidy(patientId: $patientId, input: $input) {
    warnings
  }
}
    `) as unknown as TypedDocumentString<RegisterPatientSubsidyMutation, RegisterPatientSubsidyMutationVariables>;
export const UpdatePatientSubsidyDocument = new TypedDocumentString(`
    mutation UpdatePatientSubsidy($id: Long!, $input: PatientSubsidyInput!) {
  updatePatientSubsidy(id: $id, input: $input) {
    warnings
  }
}
    `) as unknown as TypedDocumentString<UpdatePatientSubsidyMutation, UpdatePatientSubsidyMutationVariables>;
export const SaveCeilingAmountDocument = new TypedDocumentString(`
    mutation SaveCeilingAmount($patientId: Long!, $id: Long, $input: CeilingAmountInput!) {
  saveCeilingAmount(patientId: $patientId, id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<SaveCeilingAmountMutation, SaveCeilingAmountMutationVariables>;
export const SaveBurdenExemptionDocument = new TypedDocumentString(`
    mutation SaveBurdenExemption($patientId: Long!, $id: Long, $input: BurdenExemptionInput!) {
  saveBurdenExemption(patientId: $patientId, id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<SaveBurdenExemptionMutation, SaveBurdenExemptionMutationVariables>;
export const SaveCareInsuranceDocument = new TypedDocumentString(`
    mutation SaveCareInsurance($patientId: Long!, $id: Long, $input: CareInsuranceInput!) {
  saveCareInsurance(patientId: $patientId, id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<SaveCareInsuranceMutation, SaveCareInsuranceMutationVariables>;
export const DefaultBurdenRateDocument = new TypedDocumentString(`
    query DefaultBurdenRate($patientId: Long!, $insuranceSystem: PatientHealthInsuranceInsuranceSystem!, $validFrom: Date!) {
  defaultBurdenRate(
    patientId: $patientId
    insuranceSystem: $insuranceSystem
    validFrom: $validFrom
  )
}
    `) as unknown as TypedDocumentString<DefaultBurdenRateQuery, DefaultBurdenRateQueryVariables>;
export const PublicSubsidyChoicesDocument = new TypedDocumentString(`
    query PublicSubsidyChoices($on: Date!) {
  publicSubsidies(on: $on) {
    subsidy {
      id
      lawNumber
      name
    }
  }
}
    `) as unknown as TypedDocumentString<PublicSubsidyChoicesQuery, PublicSubsidyChoicesQueryVariables>;
export const LaborOfficesDocument = new TypedDocumentString(`
    query LaborOffices($name: String!) {
  laborOffices(name: $name) {
    code
    bureauCode
    name
  }
}
    `) as unknown as TypedDocumentString<LaborOfficesQuery, LaborOfficesQueryVariables>;
export const PatientCoverageDocument = new TypedDocumentString(`
    query PatientCoverage($patientId: Long!) {
  patientInsurances(patientId: $patientId) {
    notices
    healthInsurances {
      isClaimable
      warnings
      insurance {
        id
        insuranceSystem
        insurerNumber
        symbol
        number
        relationship
        burdenRate
        validFrom
        validTo
      }
    }
    accidentInsurances {
      id
      kind
      accidentType
      laborInsuranceNumber
      injuredOn
      businessName
      businessAddress
      laborOffice
      memo
    }
  }
  patientSubsidies(patientId: $patientId) {
    warnings
    subsidy {
      name
      lawNumber
      isCeilingManaged
    }
    patientSubsidy {
      id
      publicSubsidyId
      payerNumber
      recipientNumber
      incomeCategory
      ceilingAmount
      validFrom
      validTo
    }
    otherInstitutionPayments {
      id
      amount
      paidOn
    }
  }
  patientLimits(patientId: $patientId) {
    isBurdenZero
    ceilingAmounts {
      id
      incomeCategory
      isMultipleApplicable
      isLongTerm
      highCostCount
      validFrom
      validTo
    }
    burdenExemptions {
      id
      kind
      validFrom
      validTo
    }
    careInsurances {
      id
      careLevel
      certificationStatus
      validFrom
      validTo
    }
  }
  insuranceCombinations(patientId: $patientId) {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<PatientCoverageQuery, PatientCoverageQueryVariables>;
export const EncountersDocument = new TypedDocumentString(`
    query Encounters($patientId: Long!, $today: Date!) {
  hospitalizations(patientId: $patientId) {
    hospitalization {
      id
      status
      admittedOn
      dischargedOn
    }
    doctor {
      id
    }
    ward {
      name
    }
  }
  sessions(on: $today, patientId: $patientId) {
    session {
      id
      status
      doctorId
    }
  }
  patientSessions(patientId: $patientId, limit: 1) {
    sessions {
      session {
        id
      }
    }
  }
}
    `) as unknown as TypedDocumentString<EncountersQuery, EncountersQueryVariables>;
export const RegisterPatientDocument = new TypedDocumentString(`
    mutation RegisterPatient($input: PatientInput!) {
  registerPatient(input: $input) {
    patient {
      ...PatientBasics
    }
  }
}
    fragment PatientBasics on Patient {
  id
  patientNumber
  name
  kana
  formerName
  birthDate
  sex
  postalCode
  address
  phoneNumber
  note
  isTest
  diedAt
}`) as unknown as TypedDocumentString<RegisterPatientMutation, RegisterPatientMutationVariables>;
export const UpdatePatientDocument = new TypedDocumentString(`
    mutation UpdatePatient($id: Long!, $input: PatientInput!) {
  updatePatient(id: $id, input: $input) {
    patient {
      ...PatientBasics
    }
  }
}
    fragment PatientBasics on Patient {
  id
  patientNumber
  name
  kana
  formerName
  birthDate
  sex
  postalCode
  address
  phoneNumber
  note
  isTest
  diedAt
}`) as unknown as TypedDocumentString<UpdatePatientMutation, UpdatePatientMutationVariables>;
export const NextPatientNumberDocument = new TypedDocumentString(`
    query NextPatientNumber {
  nextPatientNumber
}
    `) as unknown as TypedDocumentString<NextPatientNumberQuery, NextPatientNumberQueryVariables>;
export const PatientChoicesDocument = new TypedDocumentString(`
    query PatientChoices($search: String!) {
  patients(search: $search, limit: 8) {
    age
    hasSameName
    patient {
      id
      patientNumber
      name
      kana
      sex
      birthDate
      address
    }
  }
}
    `) as unknown as TypedDocumentString<PatientChoicesQuery, PatientChoicesQueryVariables>;
export const PatientCandidatesDocument = new TypedDocumentString(`
    query PatientCandidates($search: String!) {
  patientCandidates(search: $search) {
    total
    rows {
      lastVisitedOn
      todayVisitPurposes
      isInHospital
      patient {
        age
        patient {
          id
          patientNumber
          name
          kana
          sex
        }
      }
    }
  }
}
    `) as unknown as TypedDocumentString<PatientCandidatesQuery, PatientCandidatesQueryVariables>;
export const PatientListDocument = new TypedDocumentString(`
    query PatientList($category: PatientListCategory!, $search: String!, $doctorId: Long, $wardId: Long, $limit: Int!) {
  patientList(
    category: $category
    search: $search
    doctorId: $doctorId
    wardId: $wardId
    limit: $limit
  ) {
    lastVisitedOn
    patient {
      age
      hasSameName
      alerts {
        ...PatientAlerts
      }
      patient {
        id
        patientNumber
        name
        kana
        sex
        note
      }
    }
    hospitalization {
      dayNumber
      hospitalization {
        status
        admittedOn
        dischargedOn
      }
      ward {
        name
      }
      room {
        name
      }
      location {
        bedPosition
      }
      doctor {
        name
      }
    }
  }
}
    fragment PatientAlerts on PatientAlerts {
  allergyNames
  hasInfection
}`) as unknown as TypedDocumentString<PatientListQuery, PatientListQueryVariables>;
export const PatientCountsDocument = new TypedDocumentString(`
    query PatientCounts($search: String!, $doctorId: Long, $wardId: Long) {
  patientListCounts(search: $search, doctorId: $doctorId, wardId: $wardId) {
    category
    count
  }
}
    `) as unknown as TypedDocumentString<PatientCountsQuery, PatientCountsQueryVariables>;
export const PriorStaysDocument = new TypedDocumentString(`
    query PriorStays($patientId: Long!) {
  hospitalizations(patientId: $patientId) {
    isStartDateUnverified
    hospitalization {
      id
      status
      admittedOn
      dischargedOn
      feeStartDate
      priorDays
    }
  }
  priorHospitalizations(patientId: $patientId) {
    id
    institutionName
    institutionCode
    admittedOn
    dischargedOn
    diseaseName
    feeKind
    source
    isSpecialRelation
    selectiveDays
  }
}
    `) as unknown as TypedDocumentString<PriorStaysQuery, PriorStaysQueryVariables>;
export const StartDateProposalDocument = new TypedDocumentString(`
    query StartDateProposal($hospitalizationId: Long!, $facts: StartDateFactsInput) {
  proposeStartDate(hospitalizationId: $hospitalizationId, facts: $facts) {
    basis
    feeStartDate
    priorDays
    reason
  }
}
    `) as unknown as TypedDocumentString<StartDateProposalQuery, StartDateProposalQueryVariables>;
export const RegisterPriorStayDocument = new TypedDocumentString(`
    mutation RegisterPriorStay($patientId: Long!, $input: PriorHospitalizationInput!) {
  registerPriorHospitalization(patientId: $patientId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterPriorStayMutation, RegisterPriorStayMutationVariables>;
export const UpdatePriorStayDocument = new TypedDocumentString(`
    mutation UpdatePriorStay($id: Long!, $input: PriorHospitalizationInput!) {
  updatePriorHospitalization(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdatePriorStayMutation, UpdatePriorStayMutationVariables>;
export const RemovePriorStayDocument = new TypedDocumentString(`
    mutation RemovePriorStay($id: Long!) {
  removePriorHospitalization(id: $id)
}
    `) as unknown as TypedDocumentString<RemovePriorStayMutation, RemovePriorStayMutationVariables>;
export const ConfirmStartDateDocument = new TypedDocumentString(`
    mutation ConfirmStartDate($hospitalizationId: Long!, $facts: StartDateFactsInput) {
  confirmStartDate(hospitalizationId: $hospitalizationId, facts: $facts) {
    hospitalization {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ConfirmStartDateMutation, ConfirmStartDateMutationVariables>;
export const InsuranceConfirmationsDocument = new TypedDocumentString(`
    query InsuranceConfirmations($patientId: Long!) {
  insuranceConfirmations(patientId: $patientId) {
    id
    targetKind
    method
    confirmedAt
    confirmedBy
  }
}
    `) as unknown as TypedDocumentString<InsuranceConfirmationsQuery, InsuranceConfirmationsQueryVariables>;
export const PatientVisitsDocument = new TypedDocumentString(`
    query PatientVisits($patientId: Long!, $after: SessionPositionInput) {
  patientSessions(patientId: $patientId, after: $after) {
    hasMore
    sessions {
      hasRecord
      session {
        id
        scheduledAt
        status
      }
      visitPurpose {
        name
      }
      doctor {
        name
      }
    }
  }
}
    `) as unknown as TypedDocumentString<PatientVisitsQuery, PatientVisitsQueryVariables>;
export const MissingQualificationDocument = new TypedDocumentString(`
    query MissingQualification($patientId: Long!) {
  patient(id: $patientId) {
    patient {
      address
      phoneNumber
    }
  }
  missingQualification(patientId: $patientId) {
    canConfirmOrally
    itemsToConfirm
    registeredInsurances {
      id
      insuranceSystem
      burdenRate
      validFrom
      validTo
    }
  }
}
    `) as unknown as TypedDocumentString<MissingQualificationQuery, MissingQualificationQueryVariables>;
export const DeclareQualificationDocument = new TypedDocumentString(`
    mutation DeclareQualification($patientId: Long!, $input: QualificationDeclarationInput!) {
  declareQualification(patientId: $patientId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<DeclareQualificationMutation, DeclareQualificationMutationVariables>;
export const UpdateDeclarationDocument = new TypedDocumentString(`
    mutation UpdateDeclaration($id: Long!, $input: QualificationDeclarationInput!) {
  updateQualificationDeclaration(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateDeclarationMutation, UpdateDeclarationMutationVariables>;
export const PlaceCardDocument = new TypedDocumentString(`
    mutation PlaceCard($qualification: QualificationInput!) {
  placeSimulatedCard(qualification: $qualification)
}
    `) as unknown as TypedDocumentString<PlaceCardMutation, PlaceCardMutationVariables>;
export const CheckByCardDocument = new TypedDocumentString(`
    mutation CheckByCard {
  checkQualificationByCard {
    ...QualificationAnswer
  }
}
    fragment QualificationAnswer on QualificationResult {
  message
  check {
    id
    result
    appliedAt
  }
  qualification {
    name
    kana
    birthDate
    sex
    isUncommissioned
  }
  patient {
    id
    name
    patientNumber
  }
  differences {
    item
    registered
    fetched
  }
}`) as unknown as TypedDocumentString<CheckByCardMutation, CheckByCardMutationVariables>;
export const CheckByNumberDocument = new TypedDocumentString(`
    mutation CheckByNumber($inquiry: QualificationInquiryInput!) {
  checkQualificationByNumber(inquiry: $inquiry) {
    ...QualificationAnswer
  }
}
    fragment QualificationAnswer on QualificationResult {
  message
  check {
    id
    result
    appliedAt
  }
  qualification {
    name
    kana
    birthDate
    sex
    isUncommissioned
  }
  patient {
    id
    name
    patientNumber
  }
  differences {
    item
    registered
    fetched
  }
}`) as unknown as TypedDocumentString<CheckByNumberMutation, CheckByNumberMutationVariables>;
export const LinkCheckDocument = new TypedDocumentString(`
    mutation LinkCheck($checkId: Long!, $patientId: Long!) {
  linkQualificationCheck(checkId: $checkId, patientId: $patientId) {
    ...QualificationAnswer
  }
}
    fragment QualificationAnswer on QualificationResult {
  message
  check {
    id
    result
    appliedAt
  }
  qualification {
    name
    kana
    birthDate
    sex
    isUncommissioned
  }
  patient {
    id
    name
    patientNumber
  }
  differences {
    item
    registered
    fetched
  }
}`) as unknown as TypedDocumentString<LinkCheckMutation, LinkCheckMutationVariables>;
export const ApplyQualificationDocument = new TypedDocumentString(`
    mutation ApplyQualification($checkId: Long!) {
  applyQualification(checkId: $checkId) {
    id
  }
}
    `) as unknown as TypedDocumentString<ApplyQualificationMutation, ApplyQualificationMutationVariables>;
export const RegisterSessionDocument = new TypedDocumentString(`
    mutation RegisterSession($patientId: Long!, $input: SessionInput!) {
  registerSession(patientId: $patientId, input: $input) {
    session {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterSessionMutation, RegisterSessionMutationVariables>;
export const UpdateSessionDocument = new TypedDocumentString(`
    mutation UpdateSession($id: Long!, $input: SessionInput!) {
  updateSession(id: $id, input: $input) {
    session {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<UpdateSessionMutation, UpdateSessionMutationVariables>;
export const SameDaySessionsDocument = new TypedDocumentString(`
    query SameDaySessions($on: Date!, $patientId: Long!) {
  sessions(on: $on, patientId: $patientId) {
    session {
      id
      status
      scheduledAt
    }
    visitPurpose {
      id
      name
    }
  }
}
    `) as unknown as TypedDocumentString<SameDaySessionsQuery, SameDaySessionsQueryVariables>;
export const CancelSessionDocument = new TypedDocumentString(`
    mutation CancelSession($id: Long!) {
  cancelSession(id: $id)
}
    `) as unknown as TypedDocumentString<CancelSessionMutation, CancelSessionMutationVariables>;
export const QualificationStateDocument = new TypedDocumentString(`
    query QualificationState($patientId: Long!, $yearMonth: String!) {
  patientInsurances(patientId: $patientId) {
    current {
      burdenRate
      insurance {
        insuranceSystem
      }
    }
  }
  missingQualification(patientId: $patientId) {
    openDeclarations {
      ...Declaration
    }
  }
  unverifiedClaim(patientId: $patientId, yearMonth: $yearMonth) {
    kind
    insurerNumber
    symbol
    number
    remarks
    missingItems
    insurance {
      id
    }
  }
}
    fragment Declaration on QualificationDeclaration {
  id
  isOral
  content
  insuranceKind
  insurerName
  employerName
  address
  phone
  contactedOn
  claimInsuranceId
}`) as unknown as TypedDocumentString<QualificationStateQuery, QualificationStateQueryVariables>;
export const ConfirmManuallyDocument = new TypedDocumentString(`
    mutation ConfirmManually($patientId: Long!) {
  confirmInsuranceManually(patientId: $patientId, targetKind: "保険証") {
    id
  }
}
    `) as unknown as TypedDocumentString<ConfirmManuallyMutation, ConfirmManuallyMutationVariables>;
export const SessionsDocument = new TypedDocumentString(`
    query Sessions($on: Date!, $doctorId: Long) {
  sessions(on: $on, doctorId: $doctorId) {
    ...SessionRow
  }
}
    fragment PatientAlerts on PatientAlerts {
  allergyNames
  hasInfection
}
fragment SessionRow on SessionView {
  session {
    id
    status
    scheduledAt
    patientMemo
    countsAsVisitDay
  }
  patient {
    id
    patientNumber
    name
    kana
    sex
    birthDate
  }
  alerts {
    ...PatientAlerts
  }
  visitPurpose {
    id
    name
  }
  doctor {
    id
    name
  }
  qualification {
    insuranceConfirmedAt
    hasOpenDeclaration
    lastCheck {
      checkedAt
      method
      result
    }
  }
}`) as unknown as TypedDocumentString<SessionsQuery, SessionsQueryVariables>;
export const CardOwnerDocument = new TypedDocumentString(`
    query CardOwner($patientId: Long!) {
  patient(id: $patientId) {
    patient {
      patientNumber
      name
      kana
      birthDate
      sex
    }
  }
  patientInsurances(patientId: $patientId) {
    current {
      burdenRate
      insurance {
        insuranceSystem
        insurerNumber
        symbol
        number
        relationship
        validFrom
        validTo
      }
    }
  }
}
    `) as unknown as TypedDocumentString<CardOwnerQuery, CardOwnerQueryVariables>;
export const RegisterUnverifiedDocument = new TypedDocumentString(`
    mutation RegisterUnverified($patientId: Long!, $yearMonth: String!, $input: UnverifiedInsuranceInput!) {
  registerUnverifiedInsurance(
    patientId: $patientId
    yearMonth: $yearMonth
    input: $input
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterUnverifiedMutation, RegisterUnverifiedMutationVariables>;
export const UpdateAiDraftDocument = new TypedDocumentString(`
    mutation UpdateAiDraft($id: Long!, $draft: String!, $vitals: [HeardVitalInput!]) {
  updateAiDraft(id: $id, draft: $draft, vitals: $vitals) {
    notice
  }
}
    `) as unknown as TypedDocumentString<UpdateAiDraftMutation, UpdateAiDraftMutationVariables>;
export const ConfirmAiDraftDocument = new TypedDocumentString(`
    mutation ConfirmAiDraft($id: Long!, $input: ConfirmDraftInput!) {
  confirmAiDraft(id: $id, input: $input) {
    confirmedBy
  }
}
    `) as unknown as TypedDocumentString<ConfirmAiDraftMutation, ConfirmAiDraftMutationVariables>;
export const DiscardAiDraftDocument = new TypedDocumentString(`
    mutation DiscardAiDraft($id: Long!) {
  discardAiDraft(id: $id) {
    notice
  }
}
    `) as unknown as TypedDocumentString<DiscardAiDraftMutation, DiscardAiDraftMutationVariables>;
export const RecordChoicesDocument = new TypedDocumentString(`
    query RecordChoices {
  clinicalDocumentTypes {
    id
    name
  }
  recordTemplates {
    id
    name
    content
    clinicalDocumentTypeId
  }
}
    `) as unknown as TypedDocumentString<RecordChoicesQuery, RecordChoicesQueryVariables>;
export const AddInpatientRecordDocument = new TypedDocumentString(`
    mutation AddInpatientRecord($hospitalizationId: Long!, $input: InpatientRecordInput!) {
  addInpatientRecord(hospitalizationId: $hospitalizationId, input: $input) {
    record {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<AddInpatientRecordMutation, AddInpatientRecordMutationVariables>;
export const UpdateInpatientRecordDocument = new TypedDocumentString(`
    mutation UpdateInpatientRecord($id: Long!, $input: InpatientRecordInput!) {
  updateInpatientRecord(id: $id, input: $input) {
    record {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<UpdateInpatientRecordMutation, UpdateInpatientRecordMutationVariables>;
export const NursingPlansDocument = new TypedDocumentString(`
    query NursingPlans($patientId: Long!) {
  nursingPlans(patientId: $patientId) {
    plan {
      id
      plan
      startedAt
      endedAt
      endReason
    }
    problem {
      ...ProblemName
    }
  }
}
    fragment ProblemName on NursingProblem {
  id
  largeItem
  middleItem
  smallItem
}`) as unknown as TypedDocumentString<NursingPlansQuery, NursingPlansQueryVariables>;
export const NursingProblemsDocument = new TypedDocumentString(`
    query NursingProblems {
  nursingProblems {
    ...ProblemName
    template
  }
}
    fragment ProblemName on NursingProblem {
  id
  largeItem
  middleItem
  smallItem
}`) as unknown as TypedDocumentString<NursingProblemsQuery, NursingProblemsQueryVariables>;
export const RegisterNursingPlanDocument = new TypedDocumentString(`
    mutation RegisterNursingPlan($patientId: Long!, $input: NursingPlanInput!) {
  registerNursingPlan(patientId: $patientId, input: $input) {
    plan {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterNursingPlanMutation, RegisterNursingPlanMutationVariables>;
export const UpdateNursingPlanDocument = new TypedDocumentString(`
    mutation UpdateNursingPlan($id: Long!, $plan: String!) {
  updateNursingPlan(id: $id, plan: $plan) {
    plan {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<UpdateNursingPlanMutation, UpdateNursingPlanMutationVariables>;
export const EndNursingPlanDocument = new TypedDocumentString(`
    mutation EndNursingPlan($id: Long!, $endedAt: DateTime!, $reason: String!) {
  endNursingPlan(id: $id, endedAt: $endedAt, reason: $reason) {
    plan {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<EndNursingPlanMutation, EndNursingPlanMutationVariables>;
export const InpatientRecordsDocument = new TypedDocumentString(`
    query InpatientRecords($hospitalizationId: Long!) {
  inpatientRecords(hospitalizationId: $hospitalizationId, includesDeleted: true) {
    aiConfirmedBy
    author {
      name
    }
    type {
      id
      name
    }
    record {
      ...RecordDocument
      format
      hospitalizationId
    }
  }
}
    fragment RecordDocument on ClinicalDocument {
  id
  content
  status
  patientId
  authorId
  performedAt
  sessionId
}`) as unknown as TypedDocumentString<InpatientRecordsQuery, InpatientRecordsQueryVariables>;
export const OutpatientRecordsDocument = new TypedDocumentString(`
    query OutpatientRecords($sessionId: Long!, $before: DateTime!, $isFirst: Boolean!) {
  outpatientRecord(sessionId: $sessionId) @include(if: $isFirst) {
    record {
      ...RecordDocument
    }
  }
  pastOutpatientRecords(sessionId: $sessionId, before: $before) {
    ...RecordDocument
  }
}
    fragment RecordDocument on ClinicalDocument {
  id
  content
  status
  patientId
  authorId
  performedAt
  sessionId
}`) as unknown as TypedDocumentString<OutpatientRecordsQuery, OutpatientRecordsQueryVariables>;
export const DraftFromRecordingDocument = new TypedDocumentString(`
    mutation DraftFromRecording($patientId: Long!, $kind: AiDraftKind!, $keys: [String!]!) {
  draftFromRecording(patientId: $patientId, kind: $kind, recordingKeys: $keys) {
    ...DraftFields
  }
}
    fragment DraftFields on AiDraftView {
  notice
  madeBy
  draft {
    id
    kind
    draft
    transcript
  }
  vitals {
    name
    value
  }
}`) as unknown as TypedDocumentString<DraftFromRecordingMutation, DraftFromRecordingMutationVariables>;
export const DeleteInpatientRecordDocument = new TypedDocumentString(`
    mutation DeleteInpatientRecord($id: Long!) {
  deleteInpatientRecord(id: $id) {
    record {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<DeleteInpatientRecordMutation, DeleteInpatientRecordMutationVariables>;
export const ReopenNursingPlanDocument = new TypedDocumentString(`
    mutation ReopenNursingPlan($id: Long!) {
  reopenNursingPlan(id: $id) {
    plan {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ReopenNursingPlanMutation, ReopenNursingPlanMutationVariables>;
export const DeleteRehabilitationRecordDocument = new TypedDocumentString(`
    mutation DeleteRehabilitationRecord($id: Long!) {
  deleteRehabilitationRecord(id: $id) {
    record {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<DeleteRehabilitationRecordMutation, DeleteRehabilitationRecordMutationVariables>;
export const RehabilitationProgressDocument = new TypedDocumentString(`
    query RehabilitationProgress($orderId: Long!) {
  rehabilitationProgress(orderId: $orderId) {
    order {
      order {
        id
      }
    }
    remainingDays
    earlyAdditionRemainingDays
    records {
      notice
      therapistName
      procedure {
        name
      }
      record {
        id
        startedAt
        endedAt
        units
        content
        isDeleted
      }
    }
  }
}
    `) as unknown as TypedDocumentString<RehabilitationProgressQuery, RehabilitationProgressQueryVariables>;
export const RecordRehabilitationDocument = new TypedDocumentString(`
    mutation RecordRehabilitation($orderId: Long!, $input: RehabilitationRecordInput!) {
  recordRehabilitation(orderId: $orderId, input: $input) {
    record {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RecordRehabilitationMutation, RecordRehabilitationMutationVariables>;
export const DocumentRevisionsDocument = new TypedDocumentString(`
    query DocumentRevisions($documentId: Long!) {
  documentRevisions(clinicalDocumentId: $documentId) {
    editedBy {
      name
    }
    revision {
      id
      content
      editedAt
    }
  }
}
    `) as unknown as TypedDocumentString<DocumentRevisionsQuery, DocumentRevisionsQueryVariables>;
export const DraftSummaryDocument = new TypedDocumentString(`
    mutation DraftSummary($patientId: Long!, $kind: AiDraftKind!, $from: Date!, $to: Date!) {
  draftSummary(patientId: $patientId, kind: $kind, from: $from, to: $to) {
    ...DraftFields
  }
}
    fragment DraftFields on AiDraftView {
  notice
  madeBy
  draft {
    id
    kind
    draft
    transcript
  }
  vitals {
    name
    value
  }
}`) as unknown as TypedDocumentString<DraftSummaryMutation, DraftSummaryMutationVariables>;
export const AcceptOrdersDocument = new TypedDocumentString(`
    mutation AcceptOrders($ids: [Long!]!) {
  acceptOrders(ids: $ids) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<AcceptOrdersMutation, AcceptOrdersMutationVariables>;
export const ApproveAllDocument = new TypedDocumentString(`
    mutation ApproveAll($orderIds: [Long!]!, $confirmationRequestIds: [Long!]!) {
  approveAll(orderIds: $orderIds, confirmationRequestIds: $confirmationRequestIds) {
    orders
    confirmations
  }
}
    `) as unknown as TypedDocumentString<ApproveAllMutation, ApproveAllMutationVariables>;
export const DiscardChangeDocument = new TypedDocumentString(`
    mutation DiscardChange($id: Long!) {
  decideConfirmation(id: $id, isApproved: false) {
    id
  }
}
    `) as unknown as TypedDocumentString<DiscardChangeMutation, DiscardChangeMutationVariables>;
export const InjectionLabelPreviewDocument = new TypedDocumentString(`
    query InjectionLabelPreview($patientId: Long!, $date: Date!) {
  labelPreview(kind: "注射ラベル", patientId: $patientId, date: $date) {
    isAlreadyPrinted
    task {
      task {
        id
      }
    }
  }
}
    `) as unknown as TypedDocumentString<InjectionLabelPreviewQuery, InjectionLabelPreviewQueryVariables>;
export const PrintInjectionLabelsDocument = new TypedDocumentString(`
    mutation PrintInjectionLabels($patientId: Long!, $date: Date!, $taskIds: [Long!]!) {
  printLabels(
    kind: "注射ラベル"
    patientId: $patientId
    date: $date
    taskIds: $taskIds
  ) {
    label {
      id
      code
    }
    patient {
      ...RequestPatient
    }
    task {
      wardName
      roomName
      task {
        ...TaskFields
      }
      rp {
        ...RpFields
      }
    }
  }
}
    fragment TaskFields on Task {
  id
  orderId
  scheduledDate
  scheduledTime
  timing
}
fragment RpFields on RpView {
  usageName
  rp {
    id
    rpNumber
    dosageForm
    prescriptionType
    dispensing
    dosageUsageId
    usageNote
    isAsNeeded
    days
    repeatCount
    intervalDays
    isExcludedFromPolypharmacy
    dispensingInstruction
    bodySite
    excessReason
    injectionTechnique
    infusionRate
    isSlidingScale
    discontinuedFrom
  }
  timings {
    scheduledTime
    timing
  }
  items {
    code
    name
    isNarcotic
    item {
      id
      facilityMedicineId
      equipmentMasterId
      dose
      unit
      billingQuantity
      isBroughtIn
      isWardStock
      genericSubstitution
      noSubstitutionReason
      selectedTreatmentReason
      comment
      isCommentPrinted
    }
    otcSimilarJudgement {
      result
      exemptReason
      evidence
      useStartedOn
    }
  }
}
fragment RequestPatient on Patient {
  id
  patientNumber
  name
}`) as unknown as TypedDocumentString<PrintInjectionLabelsMutation, PrintInjectionLabelsMutationVariables>;
export const RequestOrderCorrectionDocument = new TypedDocumentString(`
    mutation RequestOrderCorrection($id: Long!, $reason: String!) {
  requestOrderCorrection(id: $id, reason: $reason) {
    doctorName
  }
}
    `) as unknown as TypedDocumentString<RequestOrderCorrectionMutation, RequestOrderCorrectionMutationVariables>;
export const RequestOrderRevisionDocument = new TypedDocumentString(`
    mutation RequestOrderRevision($id: Long!, $reason: String!) {
  requestOrderRevision(orderId: $id, reason: $reason) {
    wardName
  }
}
    `) as unknown as TypedDocumentString<RequestOrderRevisionMutation, RequestOrderRevisionMutationVariables>;
export const ReceiveAtDepartmentDocument = new TypedDocumentString(`
    mutation ReceiveAtDepartment($orderId: Long!) {
  receiveAtDepartment(orderId: $orderId) {
    wardName
  }
}
    `) as unknown as TypedDocumentString<ReceiveAtDepartmentMutation, ReceiveAtDepartmentMutationVariables>;
export const PerformAtDepartmentDocument = new TypedDocumentString(`
    mutation PerformAtDepartment($orderId: Long!) {
  performAtDepartment(orderId: $orderId) {
    wardName
  }
}
    `) as unknown as TypedDocumentString<PerformAtDepartmentMutation, PerformAtDepartmentMutationVariables>;
export const CancelDepartmentReceptionDocument = new TypedDocumentString(`
    mutation CancelDepartmentReception($orderId: Long!, $reason: String) {
  cancelDepartmentReception(orderId: $orderId, reason: $reason) {
    wardName
  }
}
    `) as unknown as TypedDocumentString<CancelDepartmentReceptionMutation, CancelDepartmentReceptionMutationVariables>;
export const RequestsDocument = new TypedDocumentString(`
    query Requests($date: Date!) {
  orderRequests(statuses: ["未承認", "取消未承認", "未受諾", "準備中", "取消済"]) {
    wardName
    roomName
    changes
    patient {
      ...RequestPatient
    }
    alerts {
      ...PatientAlerts
    }
    request {
      ...OrderFields
    }
    previous {
      ...OrderFields
    }
  }
  confirmationRequests(status: "未確認") {
    id
    doctorId
    requestedByName
    editedAt
    scope
    currentContent
    previousContent
    diseaseName
    diseaseStartDate
    patient {
      ...RequestPatient
    }
    alerts {
      ...PatientAlerts
    }
  }
  laboratory: departmentOrders(department: "検査", date: $date) {
    ...DepartmentOrderFields
  }
  radiology: departmentOrders(department: "放射", date: $date) {
    ...DepartmentOrderFields
  }
  accidentCertificatesToConfirm {
    patient {
      ...RequestPatient
    }
    accident {
      id
      accidentDate
    }
    certificate {
      certificate {
        id
        doctorId
        periodStart
        periodEnd
        course
      }
    }
  }
  scheduledTasks(from: $date) {
    status
    performerName
    wardName
    roomName
    patient {
      ...RequestPatient
    }
    alerts {
      ...PatientAlerts
    }
    order {
      doctorId
    }
    task {
      ...TaskFields
    }
    rp {
      ...RpFields
    }
  }
}
    fragment TaskFields on Task {
  id
  orderId
  scheduledDate
  scheduledTime
  timing
}
fragment RpFields on RpView {
  usageName
  rp {
    id
    rpNumber
    dosageForm
    prescriptionType
    dispensing
    dosageUsageId
    usageNote
    isAsNeeded
    days
    repeatCount
    intervalDays
    isExcludedFromPolypharmacy
    dispensingInstruction
    bodySite
    excessReason
    injectionTechnique
    infusionRate
    isSlidingScale
    discontinuedFrom
  }
  timings {
    scheduledTime
    timing
  }
  items {
    code
    name
    isNarcotic
    item {
      id
      facilityMedicineId
      equipmentMasterId
      dose
      unit
      billingQuantity
      isBroughtIn
      isWardStock
      genericSubstitution
      noSubstitutionReason
      selectedTreatmentReason
      comment
      isCommentPrinted
    }
    otcSimilarJudgement {
      result
      exemptReason
      evidence
      useStartedOn
    }
  }
}
fragment OrderContentFields on OrderContent {
  __typename
  ... on Prescription {
    rps {
      ...RpFields
    }
  }
  ... on Injection {
    rps {
      ...RpFields
    }
  }
  ... on LabTestContent {
    tests: items {
      item {
        isUrgent
      }
      labTest {
        id
        name
      }
    }
  }
  ... on PhysiologicalContent {
    procedures: items {
      item {
        comment
      }
      procedure {
        code
        name
      }
    }
  }
  ... on ImagingContent {
    imaging: detail {
      imagingDeviceId
      modality
      bodyPartOptionId
      bodyPart
      laterality
      directions
      imageCount
      condition
      contrastMethod
      contrastMedicineId
      contrastQuantity
      supplement
    }
    contrastMedicine {
      id
      name
      unit
    }
  }
  ... on RehabilitationContent {
    rehabilitation: detail {
      diseaseCategory
      patientDiseaseId
      startReason
      startDateForLimit
      hasPt
      hasOt
      hasSt
      ptContent
      otContent
      stContent
      complication
      contraindication
      goal
      location
      planEvaluatedOn
      additionTarget
      additionStartReason
      additionStartDate
      earlyAdditionAdmissionDate
      previousAdmissionDate
      isTransferredIn
    }
    disease {
      displayName
    }
    acutePeriods {
      state
      isSuspected
      startedOn
      endedOn
    }
    additionPeriods {
      addition
      to
    }
  }
  ... on MealContent {
    meal: detail {
      startTiming
      endTiming
      dietItemId
      specialDietKind
      specialDietDisease
      isOnlyTubeProduct
      stapleItemId
      sideItemId
      tubeItemId
      drinkItemId
      caution
    }
    diet {
      name
    }
    staple {
      name
    }
    side {
      name
    }
    tube {
      name
    }
    drink {
      name
    }
  }
  ... on AccountingRequestContent {
    undecided {
      sectionCode
      name
      choiceValues
      quantity
      note
    }
    requests: items {
      code
      name
      item {
        medicalProcedureMasterId
        facilityMedicineId
        equipmentMasterId
        nonInsuredServiceId
        quantity
        minutes
        note
      }
    }
  }
  ... on TransfusionContent {
    transfusion: detail {
      facilityMedicineId
      product
      units
      scheduledTime
      bloodTypeConfirmed
      consentFileId
      emergencyReason
    }
    bags
    medicine {
      unit
    }
  }
}
fragment OrderFields on OrderView {
  createdByName
  doctorName
  order {
    id
    kind
    scope
    status
    sessionId
    hospitalizationId
    patientId
    doctorId
    createdBy
    startDate
    endDate
    note
    refillCount
    insuranceCombinationId
  }
  content {
    ...OrderContentFields
  }
}
fragment PatientAlerts on PatientAlerts {
  allergyNames
  hasInfection
}
fragment RequestPatient on Patient {
  id
  patientNumber
  name
}
fragment DepartmentOrderFields on DepartmentOrderView {
  wardName
  roomName
  receivedByName
  performedByName
  patient {
    ...RequestPatient
  }
  alerts {
    ...PatientAlerts
  }
  reception {
    status
    receivedAt
    performedAt
  }
  order {
    ...OrderFields
  }
}`) as unknown as TypedDocumentString<RequestsQuery, RequestsQueryVariables>;
export const WorkCountsDocument = new TypedDocumentString(`
    query WorkCounts($statuses: [OrderStatus!], $kinds: [OrderKind!], $doctorId: Long, $isDoctor: Boolean!) {
  orderRequests(statuses: $statuses, kinds: $kinds, doctorId: $doctorId) {
    request {
      order {
        id
        status
      }
    }
  }
  confirmationRequests(doctorId: $doctorId, status: "未確認") @include(if: $isDoctor) {
    currentContent
    diseaseName
  }
  accidentCertificatesToConfirm @include(if: $isDoctor) {
    certificate {
      certificate {
        id
      }
    }
  }
}
    `) as unknown as TypedDocumentString<WorkCountsQuery, WorkCountsQueryVariables>;
export const AccidentFeeItemsDocument = new TypedDocumentString(`
    query AccidentFeeItems {
  accidentFeeItems(includesAll: true) {
    id
    code
    name
    appliesTo
    valueType
    value
    isUpperLimit
    statementColumn
    usesTechnicalRate
    categoryCode
    replacesSectionCode
    maxDays
    maxTimes
    basis
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<AccidentFeeItemsQuery, AccidentFeeItemsQueryVariables>;
export const RegisterAccidentFeeItemDocument = new TypedDocumentString(`
    mutation RegisterAccidentFeeItem($input: AccidentFeeItemInput!) {
  registerAccidentFeeItem(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterAccidentFeeItemMutation, RegisterAccidentFeeItemMutationVariables>;
export const ChangeAccidentFeeItemDocument = new TypedDocumentString(`
    mutation ChangeAccidentFeeItem($id: Long!, $effectiveFrom: Date!, $input: AccidentFeeItemInput!) {
  changeAccidentFeeItem(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeAccidentFeeItemMutation, ChangeAccidentFeeItemMutationVariables>;
export const EndAccidentFeeItemDocument = new TypedDocumentString(`
    mutation EndAccidentFeeItem($id: Long!, $lastDay: Date!) {
  endAccidentFeeItem(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndAccidentFeeItemMutation, EndAccidentFeeItemMutationVariables>;
export const AutoLiabilityStandardsDocument = new TypedDocumentString(`
    query AutoLiabilityStandards {
  autoLiabilityStandards {
    standard {
      id
      method
      technicalUnitPrice
      medicineUnitPrice
      technicalRatePercent
      certificateServiceId
      statementServiceId
      residualCertificateServiceId
      validFrom
      validTo
    }
    certificateService {
      name
      priceWithTax
    }
    statementService {
      name
      priceWithTax
    }
    residualCertificateService {
      name
      priceWithTax
    }
    exceptions {
      code
      name
      itemClass {
        id
        medicalProcedureMasterId
        equipmentMasterId
        sectionCode
        statementColumn
        note
      }
    }
    registeredByName
  }
}
    `) as unknown as TypedDocumentString<AutoLiabilityStandardsQuery, AutoLiabilityStandardsQueryVariables>;
export const DocumentFeesDocument = new TypedDocumentString(`
    query DocumentFees($on: Date!) {
  nonInsuredServices(on: $on) {
    id
    name
    category
    priceWithTax
  }
}
    `) as unknown as TypedDocumentString<DocumentFeesQuery, DocumentFeesQueryVariables>;
export const VerifyAutoLiabilityStandardDocument = new TypedDocumentString(`
    query VerifyAutoLiabilityStandard($input: AutoLiabilityStandardInput!) {
  verifyAutoLiabilityStandard(input: $input) {
    number
    description
    isMatched
    actual {
      technical
      medicine
      examination
      other
      total
    }
    expected {
      total
    }
    withStandard {
      total
    }
  }
}
    `) as unknown as TypedDocumentString<VerifyAutoLiabilityStandardQuery, VerifyAutoLiabilityStandardQueryVariables>;
export const RegisterAutoLiabilityStandardDocument = new TypedDocumentString(`
    mutation RegisterAutoLiabilityStandard($effectiveFrom: Date!, $input: AutoLiabilityStandardInput!) {
  registerAutoLiabilityStandard(effectiveFrom: $effectiveFrom, input: $input) {
    standard {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterAutoLiabilityStandardMutation, RegisterAutoLiabilityStandardMutationVariables>;
export const SetStatementColumnExceptionsDocument = new TypedDocumentString(`
    mutation SetStatementColumnExceptions($standardId: Long!, $exceptions: [StatementColumnExceptionInput!]!) {
  setStatementColumnExceptions(standardId: $standardId, exceptions: $exceptions) {
    standard {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<SetStatementColumnExceptionsMutation, SetStatementColumnExceptionsMutationVariables>;
export const CalculationRulePageDocument = new TypedDocumentString(`
    query CalculationRulePage($revisionId: Long!, $page: Int!, $size: Int!, $keyword: String, $ruleType: CalculationRuleRuleType) {
  calculationRulePage(
    scoreTableRevisionId: $revisionId
    page: $page
    size: $size
    keyword: $keyword
    ruleType: $ruleType
  ) {
    total
    rows {
      rule {
        id
        ruleType
        requirement
        unit
        maxCount
        countScope
        startPoint
        maxDays
        ratePercent
        ageFrom
        ageTo
        timeCondition
        referenceDate
        needsRecord
        needsDocument
        note
        source
      }
      procedure {
        code
        name
      }
      relatedProcedure {
        code
        name
      }
    }
  }
}
    `) as unknown as TypedDocumentString<CalculationRulePageQuery, CalculationRulePageQueryVariables>;
export const RuleFieldsDocument = new TypedDocumentString(`
    query RuleFields($ruleType: CalculationRuleRuleType!) {
  ruleFields(ruleType: $ruleType) {
    name
    isRequired
    meaning
  }
}
    `) as unknown as TypedDocumentString<RuleFieldsQuery, RuleFieldsQueryVariables>;
export const RegisterCalculationRuleDocument = new TypedDocumentString(`
    mutation RegisterCalculationRule($input: CalculationRuleInput!) {
  registerCalculationRule(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterCalculationRuleMutation, RegisterCalculationRuleMutationVariables>;
export const UpdateCalculationRuleDocument = new TypedDocumentString(`
    mutation UpdateCalculationRule($id: Long!, $input: CalculationRuleInput!) {
  updateCalculationRule(ruleId: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateCalculationRuleMutation, UpdateCalculationRuleMutationVariables>;
export const DeleteCalculationRuleDocument = new TypedDocumentString(`
    mutation DeleteCalculationRule($id: Long!) {
  deleteCalculationRule(ruleId: $id)
}
    `) as unknown as TypedDocumentString<DeleteCalculationRuleMutation, DeleteCalculationRuleMutationVariables>;
export const CopyCalculationRulesDocument = new TypedDocumentString(`
    mutation CopyCalculationRules($from: Long!, $to: Long!) {
  copyCalculationRules(fromRevisionId: $from, toRevisionId: $to) {
    copied
    copiedOrderCosts
    abolished {
      ruleType
      medicalProcedureMasterId
      source
    }
    abolishedOrderCosts {
      source
    }
  }
}
    `) as unknown as TypedDocumentString<CopyCalculationRulesMutation, CopyCalculationRulesMutationVariables>;
export const ChargedMedicinesDocument = new TypedDocumentString(`
    query ChargedMedicines($on: Date!) {
  chargeStandards(on: $on) {
    otcSimilarMedicines {
      id
      medicineMasterId
      quarterPrice
      insuredPrice
      isExemptForPregnancy
      isExemptForLactation
      longTermCondition
      effectiveFrom
      effectiveTo
    }
    otcExemptIndications {
      id
      otcSimilarMedicineId
      indication
    }
    longListedMedicines {
      id
      medicineMasterId
      highestGenericPrice
      halfDifference
      insuredPrice
      effectiveFrom
      effectiveTo
    }
  }
}
    `) as unknown as TypedDocumentString<ChargedMedicinesQuery, ChargedMedicinesQueryVariables>;
export const UpdateOtcSimilarMedicinesDocument = new TypedDocumentString(`
    mutation UpdateOtcSimilarMedicines($effectiveFrom: Date!, $rows: [OtcSimilarMedicineInput!]!, $abolished: [String!]!) {
  updateOtcSimilarMedicines(
    effectiveFrom: $effectiveFrom
    rows: $rows
    abolishedCodes: $abolished
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateOtcSimilarMedicinesMutation, UpdateOtcSimilarMedicinesMutationVariables>;
export const UpdateLongListedMedicinesDocument = new TypedDocumentString(`
    mutation UpdateLongListedMedicines($effectiveFrom: Date!, $rows: [LongListedMedicineInput!]!, $abolished: [String!]!) {
  updateLongListedMedicines(
    effectiveFrom: $effectiveFrom
    rows: $rows
    abolishedCodes: $abolished
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateLongListedMedicinesMutation, UpdateLongListedMedicinesMutationVariables>;
export const RegisterOtcExemptIndicationsDocument = new TypedDocumentString(`
    mutation RegisterOtcExemptIndications($id: Long!, $indications: [OtcExemptIndicationInput!]!) {
  registerOtcExemptIndications(
    otcSimilarMedicineId: $id
    indications: $indications
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterOtcExemptIndicationsMutation, RegisterOtcExemptIndicationsMutationVariables>;
export const ProcedureNameDocument = new TypedDocumentString(`
    query ProcedureName($code: String!, $date: Date!) {
  procedureOn(code: $code, date: $date) {
    name
  }
}
    `) as unknown as TypedDocumentString<ProcedureNameQuery, ProcedureNameQueryVariables>;
export const MedicineNameDocument = new TypedDocumentString(`
    query MedicineName($code: String!, $date: Date!) {
  medicineOn(code: $code, date: $date) {
    name
  }
}
    `) as unknown as TypedDocumentString<MedicineNameQuery, MedicineNameQueryVariables>;
export const ChargeStandardsDocument = new TypedDocumentString(`
    query ChargeStandards($on: Date!) {
  chargeStandards(on: $on) {
    copaymentLimits {
      id
      ageGroup
      incomeCategory
      baseAmount
      baseMedicalCost
      multipleAmount
      outpatientAmount
      outpatientAnnualAmount
      annualAmount
      effectiveFrom
      effectiveTo
    }
    mealFees {
      id
      kind
      incomeCategory
      amount
      effectiveFrom
      effectiveTo
    }
  }
}
    `) as unknown as TypedDocumentString<ChargeStandardsQuery, ChargeStandardsQueryVariables>;
export const UpdateCopaymentLimitsDocument = new TypedDocumentString(`
    mutation UpdateCopaymentLimits($effectiveFrom: Date!, $rows: [CopaymentLimitInput!]!, $abolished: [String!]!) {
  updateCopaymentLimits(
    effectiveFrom: $effectiveFrom
    rows: $rows
    abolishedCategories: $abolished
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateCopaymentLimitsMutation, UpdateCopaymentLimitsMutationVariables>;
export const UpdateMealFeesDocument = new TypedDocumentString(`
    mutation UpdateMealFees($effectiveFrom: Date!, $rows: [MealFeeInput!]!, $abolished: [String!]!) {
  updateMealFees(
    effectiveFrom: $effectiveFrom
    rows: $rows
    abolishedCategories: $abolished
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateMealFeesMutation, UpdateMealFeesMutationVariables>;
export const HospitalSettingsDocument = new TypedDocumentString(`
    query HospitalSettings {
  hospitalSettings {
    medicalInstitution {
      name
      institutionCode
      address
      phoneNumber
      accidentInsuranceCode
      administratorName
      annualAmbulanceCount
      isRefillEnabled
      isTaxExempt
      taxExemptFrom
      outpatientDocuments
      overdueAfterMinutes
      skipsZeroInvoice
      hintStartedOn
    }
    wards {
      ward {
        id
        name
        wardType
        isCommunityCare
        isDpc
        validFrom
        validTo
      }
      rooms {
        id
        name
        bedCount
        areaPerBed
        roomCharge
        memo
        validFrom
        validTo
      }
    }
  }
}
    `) as unknown as TypedDocumentString<HospitalSettingsQuery, HospitalSettingsQueryVariables>;
export const UpdateMedicalInstitutionDocument = new TypedDocumentString(`
    mutation UpdateMedicalInstitution($input: MedicalInstitutionInput!) {
  updateMedicalInstitution(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateMedicalInstitutionMutation, UpdateMedicalInstitutionMutationVariables>;
export const RegisterWardDocument = new TypedDocumentString(`
    mutation RegisterWard($input: WardInput!) {
  registerWard(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterWardMutation, RegisterWardMutationVariables>;
export const ChangeWardDocument = new TypedDocumentString(`
    mutation ChangeWard($id: Long!, $effectiveFrom: Date!, $input: WardInput!) {
  changeWard(wardId: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeWardMutation, ChangeWardMutationVariables>;
export const EndWardDocument = new TypedDocumentString(`
    mutation EndWard($id: Long!, $lastDay: Date!) {
  endWard(wardId: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndWardMutation, EndWardMutationVariables>;
export const RegisterRoomDocument = new TypedDocumentString(`
    mutation RegisterRoom($wardId: Long!, $input: RoomInput!) {
  registerRoom(wardId: $wardId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterRoomMutation, RegisterRoomMutationVariables>;
export const ChangeRoomDocument = new TypedDocumentString(`
    mutation ChangeRoom($id: Long!, $effectiveFrom: Date!, $input: RoomInput!) {
  changeRoom(roomId: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeRoomMutation, ChangeRoomMutationVariables>;
export const EndRoomDocument = new TypedDocumentString(`
    mutation EndRoom($id: Long!, $lastDay: Date!) {
  endRoom(roomId: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndRoomMutation, EndRoomMutationVariables>;
export const AllDepartmentsDocument = new TypedDocumentString(`
    query AllDepartments {
  departments(includesAll: true) {
    id
    name
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<AllDepartmentsQuery, AllDepartmentsQueryVariables>;
export const RegisterDepartmentDocument = new TypedDocumentString(`
    mutation RegisterDepartment($input: DepartmentInput!) {
  registerDepartment(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterDepartmentMutation, RegisterDepartmentMutationVariables>;
export const ChangeDepartmentDocument = new TypedDocumentString(`
    mutation ChangeDepartment($id: Long!, $effectiveFrom: Date!, $input: DepartmentInput!) {
  changeDepartment(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeDepartmentMutation, ChangeDepartmentMutationVariables>;
export const EndDepartmentDocument = new TypedDocumentString(`
    mutation EndDepartment($id: Long!, $lastDay: Date!) {
  endDepartment(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndDepartmentMutation, EndDepartmentMutationVariables>;
export const ImportDepartmentsDocument = new TypedDocumentString(`
    mutation ImportDepartments($csv: String!, $isCheckOnly: Boolean!) {
  importDepartments(csv: $csv, isCheckOnly: $isCheckOnly) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportDepartmentsMutation, ImportDepartmentsMutationVariables>;
export const AllVisitPurposesDocument = new TypedDocumentString(`
    query AllVisitPurposes {
  visitPurposes(includesAll: true) {
    id
    name
    sortOrder
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<AllVisitPurposesQuery, AllVisitPurposesQueryVariables>;
export const RegisterVisitPurposeDocument = new TypedDocumentString(`
    mutation RegisterVisitPurpose($input: VisitPurposeInput!) {
  registerVisitPurpose(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterVisitPurposeMutation, RegisterVisitPurposeMutationVariables>;
export const ChangeVisitPurposeDocument = new TypedDocumentString(`
    mutation ChangeVisitPurpose($id: Long!, $effectiveFrom: Date!, $input: VisitPurposeInput!) {
  changeVisitPurpose(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeVisitPurposeMutation, ChangeVisitPurposeMutationVariables>;
export const EndVisitPurposeDocument = new TypedDocumentString(`
    mutation EndVisitPurpose($id: Long!, $lastDay: Date!) {
  endVisitPurpose(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndVisitPurposeMutation, EndVisitPurposeMutationVariables>;
export const ImportVisitPurposesDocument = new TypedDocumentString(`
    mutation ImportVisitPurposes($csv: String!, $isCheckOnly: Boolean!) {
  importVisitPurposes(csv: $csv, isCheckOnly: $isCheckOnly) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportVisitPurposesMutation, ImportVisitPurposesMutationVariables>;
export const AllPaymentMethodsDocument = new TypedDocumentString(`
    query AllPaymentMethods {
  paymentMethods(includesAll: true) {
    id
    name
    sortOrder
    isDefaultOutpatient
    isDefaultInpatient
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<AllPaymentMethodsQuery, AllPaymentMethodsQueryVariables>;
export const RegisterPaymentMethodDocument = new TypedDocumentString(`
    mutation RegisterPaymentMethod($input: PaymentMethodInput!) {
  registerPaymentMethod(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterPaymentMethodMutation, RegisterPaymentMethodMutationVariables>;
export const ChangePaymentMethodDocument = new TypedDocumentString(`
    mutation ChangePaymentMethod($id: Long!, $effectiveFrom: Date!, $input: PaymentMethodInput!) {
  changePaymentMethod(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangePaymentMethodMutation, ChangePaymentMethodMutationVariables>;
export const EndPaymentMethodDocument = new TypedDocumentString(`
    mutation EndPaymentMethod($id: Long!, $lastDay: Date!) {
  endPaymentMethod(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndPaymentMethodMutation, EndPaymentMethodMutationVariables>;
export const ImportPaymentMethodsDocument = new TypedDocumentString(`
    mutation ImportPaymentMethods($csv: String!, $isCheckOnly: Boolean!) {
  importPaymentMethods(csv: $csv, isCheckOnly: $isCheckOnly) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportPaymentMethodsMutation, ImportPaymentMethodsMutationVariables>;
export const AllNonInsuredServicesDocument = new TypedDocumentString(`
    query AllNonInsuredServices {
  nonInsuredServices(includesAll: true) {
    id
    name
    category
    selectiveKind
    needsConsent
    isPosted
    priceWithTax
    taxRate
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<AllNonInsuredServicesQuery, AllNonInsuredServicesQueryVariables>;
export const RegisterNonInsuredServiceDocument = new TypedDocumentString(`
    mutation RegisterNonInsuredService($input: NonInsuredServiceInput!) {
  registerNonInsuredService(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterNonInsuredServiceMutation, RegisterNonInsuredServiceMutationVariables>;
export const ChangeNonInsuredServiceDocument = new TypedDocumentString(`
    mutation ChangeNonInsuredService($id: Long!, $effectiveFrom: Date!, $input: NonInsuredServiceInput!) {
  changeNonInsuredService(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeNonInsuredServiceMutation, ChangeNonInsuredServiceMutationVariables>;
export const EndNonInsuredServiceDocument = new TypedDocumentString(`
    mutation EndNonInsuredService($id: Long!, $lastDay: Date!) {
  endNonInsuredService(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndNonInsuredServiceMutation, EndNonInsuredServiceMutationVariables>;
export const ImportNonInsuredServicesDocument = new TypedDocumentString(`
    mutation ImportNonInsuredServices($csv: String!, $isCheckOnly: Boolean!) {
  importNonInsuredServices(csv: $csv, isCheckOnly: $isCheckOnly) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportNonInsuredServicesMutation, ImportNonInsuredServicesMutationVariables>;
export const AllDosageUsagesDocument = new TypedDocumentString(`
    query AllDosageUsages {
  dosageUsages(includesAll: true) {
    id
    name
    isAsNeeded
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<AllDosageUsagesQuery, AllDosageUsagesQueryVariables>;
export const RegisterDosageUsageDocument = new TypedDocumentString(`
    mutation RegisterDosageUsage($input: DosageUsageInput!) {
  registerDosageUsage(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterDosageUsageMutation, RegisterDosageUsageMutationVariables>;
export const ChangeDosageUsageDocument = new TypedDocumentString(`
    mutation ChangeDosageUsage($id: Long!, $effectiveFrom: Date!, $input: DosageUsageInput!) {
  changeDosageUsage(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeDosageUsageMutation, ChangeDosageUsageMutationVariables>;
export const EndDosageUsageDocument = new TypedDocumentString(`
    mutation EndDosageUsage($id: Long!, $lastDay: Date!) {
  endDosageUsage(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndDosageUsageMutation, EndDosageUsageMutationVariables>;
export const ImportDosageUsagesDocument = new TypedDocumentString(`
    mutation ImportDosageUsages($csv: String!, $isCheckOnly: Boolean!) {
  importDosageUsages(csv: $csv, isCheckOnly: $isCheckOnly) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportDosageUsagesMutation, ImportDosageUsagesMutationVariables>;
export const AllLabTestsDocument = new TypedDocumentString(`
    query AllLabTests {
  labTests(includesAll: true) {
    id
    name
    formalName
    kana
    jlac10Code
    testCode
    parentTestId
    medicalProcedureMasterId
    isOrderable
    isClaimable
    isExternal
    laboratoryName
    resultCategory
    sortOrder
    unit
    decimalPlaces
    maleLowerLimit
    maleUpperLimit
    femaleLowerLimit
    femaleUpperLimit
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<AllLabTestsQuery, AllLabTestsQueryVariables>;
export const RegisterLabTestDocument = new TypedDocumentString(`
    mutation RegisterLabTest($input: LabTestInput!) {
  registerLabTest(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterLabTestMutation, RegisterLabTestMutationVariables>;
export const ChangeLabTestDocument = new TypedDocumentString(`
    mutation ChangeLabTest($id: Long!, $effectiveFrom: Date!, $input: LabTestInput!) {
  changeLabTest(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeLabTestMutation, ChangeLabTestMutationVariables>;
export const EndLabTestDocument = new TypedDocumentString(`
    mutation EndLabTest($id: Long!, $lastDay: Date!) {
  endLabTest(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndLabTestMutation, EndLabTestMutationVariables>;
export const AllLabTestGroupsDocument = new TypedDocumentString(`
    query AllLabTestGroups {
  labTestGroups {
    group {
      id
      name
    }
    labTests {
      id
      name
    }
  }
}
    `) as unknown as TypedDocumentString<AllLabTestGroupsQuery, AllLabTestGroupsQueryVariables>;
export const RegisterLabTestGroupDocument = new TypedDocumentString(`
    mutation RegisterLabTestGroup($name: String!, $labTestIds: [Long!]!) {
  registerLabTestGroup(name: $name, labTestIds: $labTestIds) {
    group {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterLabTestGroupMutation, RegisterLabTestGroupMutationVariables>;
export const UpdateLabTestGroupDocument = new TypedDocumentString(`
    mutation UpdateLabTestGroup($id: Long!, $name: String!, $labTestIds: [Long!]!) {
  updateLabTestGroup(id: $id, name: $name, labTestIds: $labTestIds) {
    group {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<UpdateLabTestGroupMutation, UpdateLabTestGroupMutationVariables>;
export const AdoptedMedicinesDocument = new TypedDocumentString(`
    query AdoptedMedicines {
  facilityMedicines(includesAll: true) {
    isUsable
    facilityMedicine {
      id
      name
      kana
      searchKeyword
      dosageForms
      unit
      bloodKind
      bloodUnitsPerBag
      bloodVolumeMl
      bloodSourceVolumeMl
      validFrom
      validTo
    }
    medicine {
      code
      name
      price
      unit
    }
  }
}
    `) as unknown as TypedDocumentString<AdoptedMedicinesQuery, AdoptedMedicinesQueryVariables>;
export const RegisterFacilityMedicineDocument = new TypedDocumentString(`
    mutation RegisterFacilityMedicine($input: FacilityMedicineInput!) {
  registerFacilityMedicine(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterFacilityMedicineMutation, RegisterFacilityMedicineMutationVariables>;
export const ChangeFacilityMedicineDocument = new TypedDocumentString(`
    mutation ChangeFacilityMedicine($id: Long!, $effectiveFrom: Date!, $input: FacilityMedicineInput!) {
  changeFacilityMedicine(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeFacilityMedicineMutation, ChangeFacilityMedicineMutationVariables>;
export const EndFacilityMedicineDocument = new TypedDocumentString(`
    mutation EndFacilityMedicine($id: Long!, $lastDay: Date!) {
  endFacilityMedicine(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndFacilityMedicineMutation, EndFacilityMedicineMutationVariables>;
export const ImportFacilityMedicinesDocument = new TypedDocumentString(`
    mutation ImportFacilityMedicines($csv: String!, $isCheckOnly: Boolean!) {
  importFacilityMedicines(csv: $csv, isCheckOnly: $isCheckOnly) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportFacilityMedicinesMutation, ImportFacilityMedicinesMutationVariables>;
export const PreviewNationalMastersDocument = new TypedDocumentString(`
    query PreviewNationalMasters($files: NationalMasterFilesInput!) {
  previewNationalMasters(files: $files) {
    problems
    differences {
      master
      code
      change
      before
      after
    }
  }
}
    `) as unknown as TypedDocumentString<PreviewNationalMastersQuery, PreviewNationalMastersQueryVariables>;
export const ImportNationalMastersDocument = new TypedDocumentString(`
    mutation ImportNationalMasters($files: NationalMasterFilesInput!) {
  importNationalMasters(files: $files) {
    id
  }
}
    `) as unknown as TypedDocumentString<ImportNationalMastersMutation, ImportNationalMastersMutationVariables>;
export const ImportDpcMastersDocument = new TypedDocumentString(`
    mutation ImportDpcMasters($files: DpcFilesInput!) {
  importDpcMasters(files: $files) {
    classifications
    definitions
    codingChecks
  }
}
    `) as unknown as TypedDocumentString<ImportDpcMastersMutation, ImportDpcMastersMutationVariables>;
export const ProcedureNamesDocument = new TypedDocumentString(`
    query ProcedureNames($ids: [Long!]!) {
  medicalProcedures(ids: $ids) {
    id
    code
    name
  }
}
    `) as unknown as TypedDocumentString<ProcedureNamesQuery, ProcedureNamesQueryVariables>;
export const MedicineNamesDocument = new TypedDocumentString(`
    query MedicineNames($ids: [Long!]!) {
  medicines(ids: $ids) {
    id
    code
    name
  }
}
    `) as unknown as TypedDocumentString<MedicineNamesQuery, MedicineNamesQueryVariables>;
export const CommentNamesDocument = new TypedDocumentString(`
    query CommentNames($ids: [Long!]!) {
  comments(ids: $ids) {
    id
    code
    name: text
  }
}
    `) as unknown as TypedDocumentString<CommentNamesQuery, CommentNamesQueryVariables>;
export const VerifyRevisionDocument = new TypedDocumentString(`
    query VerifyRevision($id: Long!, $examples: [OfficialExampleInput!]!) {
  verifyRevision(revisionId: $id, examples: $examples) {
    examples
    differences {
      source
      item
      expected
      actual
      basis
    }
  }
}
    `) as unknown as TypedDocumentString<VerifyRevisionQuery, VerifyRevisionQueryVariables>;
export const ConfirmRevisionDocument = new TypedDocumentString(`
    mutation ConfirmRevision($id: Long!, $examples: [OfficialExampleInput!]!) {
  confirmRevision(revisionId: $id, examples: $examples) {
    revision {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ConfirmRevisionMutation, ConfirmRevisionMutationVariables>;
export const AccountingsToRecalculateDocument = new TypedDocumentString(`
    query AccountingsToRecalculate($id: Long!) {
  accountingsToRecalculate(revisionId: $id) {
    sessionAccountingId
    costCalendarId
    serviceDate
    yearMonth
  }
}
    `) as unknown as TypedDocumentString<AccountingsToRecalculateQuery, AccountingsToRecalculateQueryVariables>;
export const HospitalCoefficientDocument = new TypedDocumentString(`
    query HospitalCoefficient($on: Date!) {
  dpcHospitalCoefficient(on: $on) {
    total
    coefficient {
      basic
      function1
      function2
      emergency
      transition
      effectiveFrom
      effectiveTo
    }
  }
}
    `) as unknown as TypedDocumentString<HospitalCoefficientQuery, HospitalCoefficientQueryVariables>;
export const RegisterDpcHospitalCoefficientDocument = new TypedDocumentString(`
    mutation RegisterDpcHospitalCoefficient($effectiveFrom: Date!, $input: CoefficientInput!) {
  registerDpcHospitalCoefficient(effectiveFrom: $effectiveFrom, input: $input) {
    total
  }
}
    `) as unknown as TypedDocumentString<RegisterDpcHospitalCoefficientMutation, RegisterDpcHospitalCoefficientMutationVariables>;
export const AllOrderCostRulesDocument = new TypedDocumentString(`
    query AllOrderCostRules($revisionId: Long!) {
  orderCostRules(scoreTableRevisionId: $revisionId) {
    id
    orderKind
    requirement
    role
    quantityBasis
    medicalProcedureMasterId
    commentMasterId
    source
  }
}
    `) as unknown as TypedDocumentString<AllOrderCostRulesQuery, AllOrderCostRulesQueryVariables>;
export const OrderCostConditionsDocument = new TypedDocumentString(`
    query OrderCostConditions($kind: OrderCostRuleOrderKind!) {
  orderCostConditions(orderKind: $kind) {
    name
    values
  }
}
    `) as unknown as TypedDocumentString<OrderCostConditionsQuery, OrderCostConditionsQueryVariables>;
export const RegisterOrderCostRuleDocument = new TypedDocumentString(`
    mutation RegisterOrderCostRule($input: OrderCostRuleInput!) {
  registerOrderCostRule(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterOrderCostRuleMutation, RegisterOrderCostRuleMutationVariables>;
export const UpdateOrderCostRuleDocument = new TypedDocumentString(`
    mutation UpdateOrderCostRule($id: Long!, $input: OrderCostRuleInput!) {
  updateOrderCostRule(ruleId: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateOrderCostRuleMutation, UpdateOrderCostRuleMutationVariables>;
export const DeleteOrderCostRuleDocument = new TypedDocumentString(`
    mutation DeleteOrderCostRule($id: Long!) {
  deleteOrderCostRule(ruleId: $id)
}
    `) as unknown as TypedDocumentString<DeleteOrderCostRuleMutation, DeleteOrderCostRuleMutationVariables>;
export const AllMealItemsDocument = new TypedDocumentString(`
    query AllMealItems {
  mealItems(includesAll: true) {
    id
    category
    name
    isNone
    isSpecialDiet
    displayOrder
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<AllMealItemsQuery, AllMealItemsQueryVariables>;
export const RegisterMealItemDocument = new TypedDocumentString(`
    mutation RegisterMealItem($input: MealItemInput!) {
  registerMealItem(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterMealItemMutation, RegisterMealItemMutationVariables>;
export const UpdateMealItemDocument = new TypedDocumentString(`
    mutation UpdateMealItem($id: Long!, $input: MealItemChangeInput!) {
  updateMealItem(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateMealItemMutation, UpdateMealItemMutationVariables>;
export const EndMealItemDocument = new TypedDocumentString(`
    mutation EndMealItem($id: Long!, $lastDay: Date!) {
  endMealItem(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndMealItemMutation, EndMealItemMutationVariables>;
export const ImportMealItemsDocument = new TypedDocumentString(`
    mutation ImportMealItems($csv: String!, $isCheckOnly: Boolean!) {
  importMealItems(csv: $csv, isCheckOnly: $isCheckOnly) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportMealItemsMutation, ImportMealItemsMutationVariables>;
export const AllImagingDevicesDocument = new TypedDocumentString(`
    query AllImagingDevices {
  imagingDevices(includesAll: true) {
    id
    name
    method
    performance
    facilityNotation
    isDigital
    displayOrder
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<AllImagingDevicesQuery, AllImagingDevicesQueryVariables>;
export const RegisterImagingDeviceDocument = new TypedDocumentString(`
    mutation RegisterImagingDevice($input: ImagingDeviceInput!) {
  registerImagingDevice(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterImagingDeviceMutation, RegisterImagingDeviceMutationVariables>;
export const ChangeImagingDeviceDocument = new TypedDocumentString(`
    mutation ChangeImagingDevice($id: Long!, $effectiveFrom: Date!, $input: ImagingDeviceInput!) {
  changeImagingDevice(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeImagingDeviceMutation, ChangeImagingDeviceMutationVariables>;
export const EndImagingDeviceDocument = new TypedDocumentString(`
    mutation EndImagingDevice($id: Long!, $lastDay: Date!) {
  endImagingDevice(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndImagingDeviceMutation, EndImagingDeviceMutationVariables>;
export const ImportImagingDevicesDocument = new TypedDocumentString(`
    mutation ImportImagingDevices($csv: String!, $isCheckOnly: Boolean!) {
  importImagingDevices(csv: $csv, isCheckOnly: $isCheckOnly) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportImagingDevicesMutation, ImportImagingDevicesMutationVariables>;
export const ImagingPerformancesDocument = new TypedDocumentString(`
    query ImagingPerformances($method: ImagingDeviceMethod!) {
  imagingPerformances(method: $method)
}
    `) as unknown as TypedDocumentString<ImagingPerformancesQuery, ImagingPerformancesQueryVariables>;
export const AllImagingOptionsDocument = new TypedDocumentString(`
    query AllImagingOptions {
  imagingOptions(includesAll: true) {
    id
    kind
    method
    name
    diagnosisClass
    partGroup
    hasLaterality
    displayOrder
    validFrom
    validTo
  }
}
    `) as unknown as TypedDocumentString<AllImagingOptionsQuery, AllImagingOptionsQueryVariables>;
export const RegisterImagingOptionDocument = new TypedDocumentString(`
    mutation RegisterImagingOption($input: ImagingOptionInput!) {
  registerImagingOption(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterImagingOptionMutation, RegisterImagingOptionMutationVariables>;
export const ChangeImagingOptionDocument = new TypedDocumentString(`
    mutation ChangeImagingOption($id: Long!, $effectiveFrom: Date!, $input: ImagingOptionInput!) {
  changeImagingOption(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeImagingOptionMutation, ChangeImagingOptionMutationVariables>;
export const EndImagingOptionDocument = new TypedDocumentString(`
    mutation EndImagingOption($id: Long!, $lastDay: Date!) {
  endImagingOption(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndImagingOptionMutation, EndImagingOptionMutationVariables>;
export const ImportImagingOptionsDocument = new TypedDocumentString(`
    mutation ImportImagingOptions($csv: String!, $isCheckOnly: Boolean!) {
  importImagingOptions(csv: $csv, isCheckOnly: $isCheckOnly) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportImagingOptionsMutation, ImportImagingOptionsMutationVariables>;
export const AllPublicSubsidiesDocument = new TypedDocumentString(`
    query AllPublicSubsidies {
  publicSubsidies {
    subsidy {
      id
      lawNumber
      name
      issuer
      regionCode
      appliesToOutpatient
      appliesToInpatient
      mealSubsidy
      isCeilingManaged
      isRefundLater
      showsOnReceipt
      validFrom
      validTo
    }
    burdenRules {
      scope
      incomeCategory
      calculationType
      burdenRate
      burdenNumerator
      burdenDenominator
      timeCondition
      counterRounding
      claimRounding
      dailyLimit
      monthlyLimit
      monthlyDaysLimit
      benefitLimit
    }
  }
}
    `) as unknown as TypedDocumentString<AllPublicSubsidiesQuery, AllPublicSubsidiesQueryVariables>;
export const RegisterPublicSubsidyDocument = new TypedDocumentString(`
    mutation RegisterPublicSubsidy($input: PublicSubsidyInput!) {
  registerPublicSubsidy(input: $input) {
    subsidy {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterPublicSubsidyMutation, RegisterPublicSubsidyMutationVariables>;
export const RevisePublicSubsidyDocument = new TypedDocumentString(`
    mutation RevisePublicSubsidy($id: Long!, $input: PublicSubsidyInput!) {
  revisePublicSubsidy(publicSubsidyId: $id, input: $input) {
    subsidy {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RevisePublicSubsidyMutation, RevisePublicSubsidyMutationVariables>;
export const DocumentTypeSettingsDocument = new TypedDocumentString(`
    query DocumentTypeSettings {
  clinicalDocumentTypes {
    id
    name
    isFixed
    sortOrder
  }
}
    `) as unknown as TypedDocumentString<DocumentTypeSettingsQuery, DocumentTypeSettingsQueryVariables>;
export const AddClinicalDocumentTypeDocument = new TypedDocumentString(`
    mutation AddClinicalDocumentType($name: String!, $sortOrder: Int!) {
  addClinicalDocumentType(name: $name, sortOrder: $sortOrder) {
    id
  }
}
    `) as unknown as TypedDocumentString<AddClinicalDocumentTypeMutation, AddClinicalDocumentTypeMutationVariables>;
export const UpdateClinicalDocumentTypeDocument = new TypedDocumentString(`
    mutation UpdateClinicalDocumentType($id: Long!, $name: String!, $sortOrder: Int!) {
  updateClinicalDocumentType(id: $id, name: $name, sortOrder: $sortOrder) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateClinicalDocumentTypeMutation, UpdateClinicalDocumentTypeMutationVariables>;
export const DeleteClinicalDocumentTypeDocument = new TypedDocumentString(`
    mutation DeleteClinicalDocumentType($id: Long!) {
  deleteClinicalDocumentType(id: $id)
}
    `) as unknown as TypedDocumentString<DeleteClinicalDocumentTypeMutation, DeleteClinicalDocumentTypeMutationVariables>;
export const AllMeasurementCategoriesDocument = new TypedDocumentString(`
    query AllMeasurementCategories {
  measurementCategories {
    category {
      id
      name
      sortOrder
    }
    items {
      item {
        id
        name
        section
        description
        inputType
        unit
        decimalPlaces
        aggregateMethod
        isRequired
        isVisibleByDefault
        abolishedOn
      }
      options {
        label
        score
      }
      normalRanges {
        ageGroup
        lowerLimit
        upperLimit
      }
    }
  }
}
    `) as unknown as TypedDocumentString<AllMeasurementCategoriesQuery, AllMeasurementCategoriesQueryVariables>;
export const RegisterMeasurementCategoryDocument = new TypedDocumentString(`
    mutation RegisterMeasurementCategory($name: String!, $sortOrder: Int!) {
  registerMeasurementCategory(name: $name, sortOrder: $sortOrder) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterMeasurementCategoryMutation, RegisterMeasurementCategoryMutationVariables>;
export const RegisterMeasurementItemDocument = new TypedDocumentString(`
    mutation RegisterMeasurementItem($categoryId: Long!, $input: MeasurementItemInput!) {
  registerMeasurementItem(measurementCategoryId: $categoryId, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterMeasurementItemMutation, RegisterMeasurementItemMutationVariables>;
export const UpdateMeasurementItemDocument = new TypedDocumentString(`
    mutation UpdateMeasurementItem($id: Long!, $input: MeasurementItemChangeInput!) {
  updateMeasurementItem(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateMeasurementItemMutation, UpdateMeasurementItemMutationVariables>;
export const AbolishMeasurementItemDocument = new TypedDocumentString(`
    mutation AbolishMeasurementItem($id: Long!) {
  abolishMeasurementItem(id: $id) {
    id
  }
}
    `) as unknown as TypedDocumentString<AbolishMeasurementItemMutation, AbolishMeasurementItemMutationVariables>;
export const ChangeNormalRangesDocument = new TypedDocumentString(`
    mutation ChangeNormalRanges($id: Long!, $effectiveFrom: Date!, $ranges: [NormalRangeInput!]!) {
  changeNormalRanges(
    measurementItemId: $id
    effectiveFrom: $effectiveFrom
    ranges: $ranges
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeNormalRangesMutation, ChangeNormalRangesMutationVariables>;
export const NursingProblemSettingsDocument = new TypedDocumentString(`
    query NursingProblemSettings {
  nursingProblems {
    id
    largeItem
    middleItem
    smallItem
    template
  }
}
    `) as unknown as TypedDocumentString<NursingProblemSettingsQuery, NursingProblemSettingsQueryVariables>;
export const RegisterNursingProblemDocument = new TypedDocumentString(`
    mutation RegisterNursingProblem($input: NursingProblemInput!) {
  registerNursingProblem(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterNursingProblemMutation, RegisterNursingProblemMutationVariables>;
export const UpdateNursingProblemDocument = new TypedDocumentString(`
    mutation UpdateNursingProblem($id: Long!, $input: NursingProblemInput!) {
  updateNursingProblem(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateNursingProblemMutation, UpdateNursingProblemMutationVariables>;
export const RemoveNursingProblemDocument = new TypedDocumentString(`
    mutation RemoveNursingProblem($id: Long!) {
  removeNursingProblem(id: $id)
}
    `) as unknown as TypedDocumentString<RemoveNursingProblemMutation, RemoveNursingProblemMutationVariables>;
export const ImportNursingProblemsDocument = new TypedDocumentString(`
    mutation ImportNursingProblems($csv: String!, $isCheckOnly: Boolean!) {
  importNursingProblems(csv: $csv, isCheckOnly: $isCheckOnly) {
    registered
    rejected {
      line
      reasons
    }
  }
}
    `) as unknown as TypedDocumentString<ImportNursingProblemsMutation, ImportNursingProblemsMutationVariables>;
export const FolderSettingsDocument = new TypedDocumentString(`
    query FolderSettings {
  patientFileFolders {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<FolderSettingsQuery, FolderSettingsQueryVariables>;
export const RegisterPatientFileFolderDocument = new TypedDocumentString(`
    mutation RegisterPatientFileFolder($name: String!) {
  registerPatientFileFolder(name: $name) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterPatientFileFolderMutation, RegisterPatientFileFolderMutationVariables>;
export const RenamePatientFileFolderDocument = new TypedDocumentString(`
    mutation RenamePatientFileFolder($id: Long!, $name: String!) {
  renamePatientFileFolder(id: $id, name: $name) {
    id
  }
}
    `) as unknown as TypedDocumentString<RenamePatientFileFolderMutation, RenamePatientFileFolderMutationVariables>;
export const RemovePatientFileFolderDocument = new TypedDocumentString(`
    mutation RemovePatientFileFolder($id: Long!) {
  removePatientFileFolder(id: $id)
}
    `) as unknown as TypedDocumentString<RemovePatientFileFolderMutation, RemovePatientFileFolderMutationVariables>;
export const AllFacilityCriteriaDocument = new TypedDocumentString(`
    query AllFacilityCriteria {
  facilityCriteria {
    id
    notation
    name
    formula
    exclusion
    periodType
    threshold
    comparison
    toleranceMonths
    formNumber
    rounding
    effectiveFrom
    effectiveTo
  }
}
    `) as unknown as TypedDocumentString<AllFacilityCriteriaQuery, AllFacilityCriteriaQueryVariables>;
export const RegisterFacilityCriterionDocument = new TypedDocumentString(`
    mutation RegisterFacilityCriterion($input: FacilityCriterionInput!) {
  registerFacilityCriterion(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterFacilityCriterionMutation, RegisterFacilityCriterionMutationVariables>;
export const EndFacilityCriterionDocument = new TypedDocumentString(`
    mutation EndFacilityCriterion($id: Long!, $lastDay: Date!) {
  endFacilityCriterion(id: $id, effectiveTo: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndFacilityCriterionMutation, EndFacilityCriterionMutationVariables>;
export const AllNursingNeedItemsDocument = new TypedDocumentString(`
    query AllNursingNeedItems {
  nursingNeedItems {
    id
    itemCode
    points
    maxDays
    medicalProcedureMasterId
    medicineMasterId
    effectiveFrom
  }
}
    `) as unknown as TypedDocumentString<AllNursingNeedItemsQuery, AllNursingNeedItemsQueryVariables>;
export const RegisterNursingNeedItemDocument = new TypedDocumentString(`
    mutation RegisterNursingNeedItem($input: NursingNeedItemInput!) {
  registerNursingNeedItem(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterNursingNeedItemMutation, RegisterNursingNeedItemMutationVariables>;
export const ScoreTableRevisionsDocument = new TypedDocumentString(`
    query ScoreTableRevisions {
  scoreTableRevisions {
    id
    name
    effectiveFrom
    status
    confirmedAt
  }
}
    `) as unknown as TypedDocumentString<ScoreTableRevisionsQuery, ScoreTableRevisionsQueryVariables>;
export const RegularPrescriptionPlansDocument = new TypedDocumentString(`
    query RegularPrescriptionPlans {
  regularPrescriptionPlans {
    schedule {
      id
      name
      cycleDays
      prescriptionWeekday
      deadlineDaysBefore
      deadlineTime
      appliedFrom
    }
    wardIds
    dates {
      id
      prescriptionDate
      deadlineAt
      isModified
    }
  }
}
    `) as unknown as TypedDocumentString<RegularPrescriptionPlansQuery, RegularPrescriptionPlansQueryVariables>;
export const RegisterRegularPrescriptionScheduleDocument = new TypedDocumentString(`
    mutation RegisterRegularPrescriptionSchedule($input: RegularPrescriptionScheduleInput!) {
  registerRegularPrescriptionSchedule(input: $input) {
    schedule {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterRegularPrescriptionScheduleMutation, RegisterRegularPrescriptionScheduleMutationVariables>;
export const AddRegularPrescriptionDateDocument = new TypedDocumentString(`
    mutation AddRegularPrescriptionDate($scheduleId: Long!, $date: Date!, $deadlineAt: DateTime) {
  addRegularPrescriptionDate(
    scheduleId: $scheduleId
    date: $date
    deadlineAt: $deadlineAt
  ) {
    id
  }
}
    `) as unknown as TypedDocumentString<AddRegularPrescriptionDateMutation, AddRegularPrescriptionDateMutationVariables>;
export const ChangeRegularPrescriptionDateDocument = new TypedDocumentString(`
    mutation ChangeRegularPrescriptionDate($id: Long!, $date: Date!, $deadlineAt: DateTime) {
  changeRegularPrescriptionDate(id: $id, date: $date, deadlineAt: $deadlineAt) {
    id
  }
}
    `) as unknown as TypedDocumentString<ChangeRegularPrescriptionDateMutation, ChangeRegularPrescriptionDateMutationVariables>;
export const RemoveRegularPrescriptionDateDocument = new TypedDocumentString(`
    mutation RemoveRegularPrescriptionDate($id: Long!) {
  removeRegularPrescriptionDate(id: $id)
}
    `) as unknown as TypedDocumentString<RemoveRegularPrescriptionDateMutation, RemoveRegularPrescriptionDateMutationVariables>;
export const AllOrderSetsDocument = new TypedDocumentString(`
    query AllOrderSets($on: Date!) {
  orderSets(on: $on, includesAll: true) {
    orderSet {
      id
      name
      kind
      accountingScope
      orderSetFolderId
      validFrom
      validTo
    }
    items {
      itemKind
      displayName
      content
    }
  }
  facilityMedicines(on: $on, includesAll: true) {
    facilityMedicine {
      id
    }
    medicine {
      code
    }
  }
  orderSetsWithAbolishedCodes(on: $on) {
    orderSet {
      id
    }
    codes
  }
  orderSetFolders {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<AllOrderSetsQuery, AllOrderSetsQueryVariables>;
export const OrderSetContentDocument = new TypedDocumentString(`
    query OrderSetContent($id: Long!, $on: Date!) {
  expandOrderSet(orderSetId: $id, startDate: $on) {
    items {
      itemKind
      content
      displayName
      unusableCodes
    }
  }
}
    `) as unknown as TypedDocumentString<OrderSetContentQuery, OrderSetContentQueryVariables>;
export const RegisterOrderSetDocument = new TypedDocumentString(`
    mutation RegisterOrderSet($input: OrderSetInput!) {
  registerOrderSet(input: $input) {
    orderSet {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<RegisterOrderSetMutation, RegisterOrderSetMutationVariables>;
export const ChangeOrderSetDocument = new TypedDocumentString(`
    mutation ChangeOrderSet($id: Long!, $effectiveFrom: Date!, $input: OrderSetInput!) {
  changeOrderSet(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
    orderSet {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<ChangeOrderSetMutation, ChangeOrderSetMutationVariables>;
export const UpdateOrderSetDocument = new TypedDocumentString(`
    mutation UpdateOrderSet($id: Long!, $input: OrderSetInput!) {
  updateOrderSet(id: $id, input: $input) {
    orderSet {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<UpdateOrderSetMutation, UpdateOrderSetMutationVariables>;
export const EndOrderSetDocument = new TypedDocumentString(`
    mutation EndOrderSet($id: Long!, $lastDay: Date!) {
  endOrderSet(id: $id, lastDay: $lastDay) {
    id
  }
}
    `) as unknown as TypedDocumentString<EndOrderSetMutation, EndOrderSetMutationVariables>;
export const RegisterOrderSetFolderDocument = new TypedDocumentString(`
    mutation RegisterOrderSetFolder($name: String!) {
  registerOrderSetFolder(name: $name) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterOrderSetFolderMutation, RegisterOrderSetFolderMutationVariables>;
export const AllRecordTemplatesDocument = new TypedDocumentString(`
    query AllRecordTemplates {
  recordTemplates {
    id
    name
    clinicalDocumentTypeId
    content
  }
  clinicalDocumentTypes {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<AllRecordTemplatesQuery, AllRecordTemplatesQueryVariables>;
export const RegisterRecordTemplateDocument = new TypedDocumentString(`
    mutation RegisterRecordTemplate($input: RecordTemplateInput!) {
  registerRecordTemplate(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<RegisterRecordTemplateMutation, RegisterRecordTemplateMutationVariables>;
export const UpdateRecordTemplateDocument = new TypedDocumentString(`
    mutation UpdateRecordTemplate($id: Long!, $input: RecordTemplateInput!) {
  updateRecordTemplate(id: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateRecordTemplateMutation, UpdateRecordTemplateMutationVariables>;
export const RemoveRecordTemplateDocument = new TypedDocumentString(`
    mutation RemoveRecordTemplate($id: Long!) {
  removeRecordTemplate(id: $id)
}
    `) as unknown as TypedDocumentString<RemoveRecordTemplateMutation, RemoveRecordTemplateMutationVariables>;
export const StaffSettingsDocument = new TypedDocumentString(`
    query StaffSettings {
  staffMembers {
    permissions
    staff {
      id
      name
      kana
      email
      role
      occupation
      departmentId
      narcoticLicenseNumber
      joinedOn
      retiredOn
    }
  }
  doctorOccupations: occupations(role: "医師")
  otherOccupations: occupations(role: "職員")
}
    `) as unknown as TypedDocumentString<StaffSettingsQuery, StaffSettingsQueryVariables>;
export const InviteStaffDocument = new TypedDocumentString(`
    mutation InviteStaff($input: StaffInput!) {
  inviteStaff(input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<InviteStaffMutation, InviteStaffMutationVariables>;
export const UpdateStaffDocument = new TypedDocumentString(`
    mutation UpdateStaff($id: Long!, $input: StaffChangeInput!) {
  updateStaff(staffId: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateStaffMutation, UpdateStaffMutationVariables>;
export const DeleteStaffAccountDocument = new TypedDocumentString(`
    mutation DeleteStaffAccount($id: Long!) {
  deleteStaffAccount(staffId: $id) {
    id
  }
}
    `) as unknown as TypedDocumentString<DeleteStaffAccountMutation, DeleteStaffAccountMutationVariables>;
export const GrantPermissionDocument = new TypedDocumentString(`
    mutation GrantPermission($id: Long!, $permission: StaffPermissionPermission!) {
  grantPermission(staffId: $id, permission: $permission) {
    permissions
  }
}
    `) as unknown as TypedDocumentString<GrantPermissionMutation, GrantPermissionMutationVariables>;
export const RevokePermissionDocument = new TypedDocumentString(`
    mutation RevokePermission($id: Long!, $permission: StaffPermissionPermission!) {
  revokePermission(staffId: $id, permission: $permission) {
    permissions
  }
}
    `) as unknown as TypedDocumentString<RevokePermissionMutation, RevokePermissionMutationVariables>;
export const SetSimulatedQualificationSystemDocument = new TypedDocumentString(`
    mutation SetSimulatedQualificationSystem($isAvailable: Boolean!) {
  setSimulatedQualificationSystem(isAvailable: $isAvailable)
}
    `) as unknown as TypedDocumentString<SetSimulatedQualificationSystemMutation, SetSimulatedQualificationSystemMutationVariables>;
export const SetSimulatedPaymentMachineDocument = new TypedDocumentString(`
    mutation SetSimulatedPaymentMachine($isAvailable: Boolean!) {
  setSimulatedPaymentMachine(isAvailable: $isAvailable)
}
    `) as unknown as TypedDocumentString<SetSimulatedPaymentMachineMutation, SetSimulatedPaymentMachineMutationVariables>;
export const SimulatorStatusDocument = new TypedDocumentString(`
    query SimulatorStatus {
  simulatorStatus {
    claimRejection
    isPaymentMachineAvailable
    isPrescriptionServiceAvailable
    isQualificationSystemAvailable
  }
}
    `) as unknown as TypedDocumentString<SimulatorStatusQuery, SimulatorStatusQueryVariables>;
export const SetSimulatedPrescriptionServiceDocument = new TypedDocumentString(`
    mutation SetSimulatedPrescriptionService($isAvailable: Boolean!) {
  setSimulatedPrescriptionService(isAvailable: $isAvailable)
}
    `) as unknown as TypedDocumentString<SetSimulatedPrescriptionServiceMutation, SetSimulatedPrescriptionServiceMutationVariables>;
export const SetSimulatedClaimRejectionDocument = new TypedDocumentString(`
    mutation SetSimulatedClaimRejection($reason: String) {
  setSimulatedClaimRejection(reason: $reason) {
    claimRejection
  }
}
    `) as unknown as TypedDocumentString<SetSimulatedClaimRejectionMutation, SetSimulatedClaimRejectionMutationVariables>;
export const AcceptedClaimFilesDocument = new TypedDocumentString(`
    query AcceptedClaimFiles($claimMonth: String!) {
  claimFiles(claimMonth: $claimMonth) {
    file {
      id
      payer
      fileName
      status
      receiptCount
    }
  }
}
    `) as unknown as TypedDocumentString<AcceptedClaimFilesQuery, AcceptedClaimFilesQueryVariables>;
export const ReturnSimulatedReceiptsDocument = new TypedDocumentString(`
    mutation ReturnSimulatedReceipts($claimFileId: Long!, $claims: [SimulatedReturnInput!]!) {
  returnSimulatedReceipts(claimFileId: $claimFileId, claims: $claims) {
    fileName
  }
}
    `) as unknown as TypedDocumentString<ReturnSimulatedReceiptsMutation, ReturnSimulatedReceiptsMutationVariables>;
export const IssueSimulatedNoticeDocument = new TypedDocumentString(`
    mutation IssueSimulatedNotice($claimFileId: Long!, $kind: ReviewNoticeKind!, $changes: [SimulatedReviewInput!]!, $paidAmount: Decimal) {
  issueSimulatedNotice(
    claimFileId: $claimFileId
    kind: $kind
    changes: $changes
    paidAmount: $paidAmount
  ) {
    fileName
  }
}
    `) as unknown as TypedDocumentString<IssueSimulatedNoticeMutation, IssueSimulatedNoticeMutationVariables>;
export const PlanHospitalizationDocument = new TypedDocumentString(`
    mutation PlanHospitalization($patientId: Long!, $input: HospitalizationInput!) {
  planHospitalization(patientId: $patientId, input: $input) {
    hospitalization {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<PlanHospitalizationMutation, PlanHospitalizationMutationVariables>;
export const UpdateHospitalizationDocument = new TypedDocumentString(`
    mutation UpdateHospitalization($id: Long!, $input: HospitalizationInput!) {
  updateHospitalization(id: $id, input: $input) {
    hospitalization {
      id
    }
  }
}
    `) as unknown as TypedDocumentString<UpdateHospitalizationMutation, UpdateHospitalizationMutationVariables>;
export const OtherStaysDocument = new TypedDocumentString(`
    query OtherStays($patientId: Long!) {
  hospitalizations(patientId: $patientId) {
    hospitalization {
      id
      status
    }
  }
}
    `) as unknown as TypedDocumentString<OtherStaysQuery, OtherStaysQueryVariables>;
export const BedChoicesDocument = new TypedDocumentString(`
    query BedChoices($on: Date!) {
  availableWards(on: $on) {
    ward {
      id
      name
    }
    rooms {
      id
      name
      bedCount
      roomCharge
    }
  }
  wardStatus(date: $on) {
    wards {
      rooms {
        room {
          id
          bedCount
        }
        patients {
          hospitalizationId
          bedPosition
        }
      }
    }
  }
}
    `) as unknown as TypedDocumentString<BedChoicesQuery, BedChoicesQueryVariables>;
export const AssessNursingNeedDocument = new TypedDocumentString(`
    mutation AssessNursingNeed($id: Long!, $date: Date!, $input: NursingNeedBInput!) {
  assessNursingNeed(hospitalizationId: $id, date: $date, input: $input) {
    state
  }
}
    `) as unknown as TypedDocumentString<AssessNursingNeedMutation, AssessNursingNeedMutationVariables>;
export const ExcludeFromNursingNeedDocument = new TypedDocumentString(`
    mutation ExcludeFromNursingNeed($id: Long!, $date: Date!, $reason: NursingNeedAssessmentExcludedReason!) {
  excludeFromNursingNeed(hospitalizationId: $id, date: $date, reason: $reason) {
    state
  }
}
    `) as unknown as TypedDocumentString<ExcludeFromNursingNeedMutation, ExcludeFromNursingNeedMutationVariables>;
export const NursingNeedsDocument = new TypedDocumentString(`
    query NursingNeeds($wardId: Long!, $date: Date!, $monthStart: Date!) {
  nursingNeeds(wardId: $wardId, date: $date) {
    hospitalizationId
    dayNumber
    isAssessmentDay
    isAlwaysExcluded
    state
    excludedReason
    aPoints
    bPoints
    cPoints
    items
    bDetail
    bAssessedOn
    meetsStandard
    patient {
      patientNumber
      name
    }
  }
  nursingNeedSummary(wardId: $wardId, from: $monthStart, to: $date) {
    nursingNeedType
    matchingDays
    assessedDays
    ratio
    ambulanceCoefficient
    index
    unassessedDays
  }
}
    `) as unknown as TypedDocumentString<NursingNeedsQuery, NursingNeedsQueryVariables>;
export const PrintPatientLabelDocument = new TypedDocumentString(`
    mutation PrintPatientLabel($kind: BarcodeLabelKind!, $patientId: Long!) {
  printLabels(kind: $kind, patientId: $patientId) {
    kind
    label {
      code
    }
    patient {
      patientNumber
      name
      kana
      birthDate
      sex
    }
    stay {
      ward {
        name
      }
      room {
        name
        bedCount
      }
      location {
        bedPosition
      }
      department {
        name
      }
      doctor {
        name
      }
    }
  }
}
    `) as unknown as TypedDocumentString<PrintPatientLabelMutation, PrintPatientLabelMutationVariables>;
export const SaveWardPlanDocument = new TypedDocumentString(`
    mutation SaveWardPlan($wardId: Long!, $version: Int!, $input: WardPlanInput!) {
  saveWardPlan(wardId: $wardId, version: $version, input: $input) {
    version
  }
}
    `) as unknown as TypedDocumentString<SaveWardPlanMutation, SaveWardPlanMutationVariables>;
export const DeleteWardPlanDocument = new TypedDocumentString(`
    mutation DeleteWardPlan($wardId: Long!, $version: Int!) {
  deleteWardPlan(wardId: $wardId, version: $version)
}
    `) as unknown as TypedDocumentString<DeleteWardPlanMutation, DeleteWardPlanMutationVariables>;
export const WardPlanDocument = new TypedDocumentString(`
    query WardPlan($wardId: Long!, $on: Date!) {
  wardPlan(wardId: $wardId, on: $on) {
    columns
    rows
    version
    items {
      kind
      roomId
      label
      x
      y
      width
      height
    }
  }
}
    `) as unknown as TypedDocumentString<WardPlanQuery, WardPlanQueryVariables>;
export const RoomConsentsDocument = new TypedDocumentString(`
    query RoomConsents($patientId: Long!) {
  uninsuredConsents(patientId: $patientId) {
    state
    consent {
      roomId
    }
  }
}
    `) as unknown as TypedDocumentString<RoomConsentsQuery, RoomConsentsQueryVariables>;
export const UpdateRoomMemoDocument = new TypedDocumentString(`
    mutation UpdateRoomMemo($roomId: Long!, $memo: String) {
  updateRoomMemo(roomId: $roomId, memo: $memo) {
    id
  }
}
    `) as unknown as TypedDocumentString<UpdateRoomMemoMutation, UpdateRoomMemoMutationVariables>;
export const PlanTransferDocument = new TypedDocumentString(`
    mutation PlanTransfer($id: Long!, $input: TransferInput!) {
  planTransfer(hospitalizationId: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<PlanTransferMutation, PlanTransferMutationVariables>;
export const PlanDepartmentChangeDocument = new TypedDocumentString(`
    mutation PlanDepartmentChange($id: Long!, $input: DepartmentChangeInput!) {
  planDepartmentChange(hospitalizationId: $id, input: $input) {
    id
  }
}
    `) as unknown as TypedDocumentString<PlanDepartmentChangeMutation, PlanDepartmentChangeMutationVariables>;
export const PlanDischargeDocument = new TypedDocumentString(`
    mutation PlanDischarge($id: Long!, $plannedOn: Date!, $plannedAt: DateTime) {
  planDischarge(
    hospitalizationId: $id
    plannedOn: $plannedOn
    plannedAt: $plannedAt
  ) {
    dayNumber
  }
}
    `) as unknown as TypedDocumentString<PlanDischargeMutation, PlanDischargeMutationVariables>;
export const CompleteAdmissionDocument = new TypedDocumentString(`
    mutation CompleteAdmission($id: Long!, $admittedAt: DateTime) {
  completeAdmission(id: $id, admittedAt: $admittedAt) {
    dayNumber
  }
}
    `) as unknown as TypedDocumentString<CompleteAdmissionMutation, CompleteAdmissionMutationVariables>;
export const CompleteDischargeDocument = new TypedDocumentString(`
    mutation CompleteDischarge($id: Long!, $dischargedAt: DateTime, $destination: String!) {
  completeDischarge(
    hospitalizationId: $id
    dischargedAt: $dischargedAt
    dischargeDestination: $destination
  ) {
    dayNumber
  }
}
    `) as unknown as TypedDocumentString<CompleteDischargeMutation, CompleteDischargeMutationVariables>;
export const RegisterOutsideVisitDocument = new TypedDocumentString(`
    mutation RegisterOutsideVisit($id: Long!, $input: OutsideVisitInput!) {
  registerOutsideVisit(hospitalizationId: $id, input: $input) {
    explanation
  }
}
    `) as unknown as TypedDocumentString<RegisterOutsideVisitMutation, RegisterOutsideVisitMutationVariables>;
export const UpdateOutsideVisitDocument = new TypedDocumentString(`
    mutation UpdateOutsideVisit($id: Long!, $input: OutsideVisitInput!) {
  updateOutsideVisit(id: $id, input: $input) {
    explanation
  }
}
    `) as unknown as TypedDocumentString<UpdateOutsideVisitMutation, UpdateOutsideVisitMutationVariables>;
export const RemoveOutsideVisitDocument = new TypedDocumentString(`
    mutation RemoveOutsideVisit($id: Long!) {
  removeOutsideVisit(id: $id)
}
    `) as unknown as TypedDocumentString<RemoveOutsideVisitMutation, RemoveOutsideVisitMutationVariables>;
export const PrepareOutsideVisitDocument = new TypedDocumentString(`
    query PrepareOutsideVisit($id: Long!, $visitedOn: Date!, $claim: OutsideClaimInput!) {
  prepareOutsideVisit(
    hospitalizationId: $id
    visitedOn: $visitedOn
    claim: $claim
  ) {
    deductionPercent
    settlement
    ward {
      isDpc
    }
    referralLetters {
      id
      title
      storageKey
    }
  }
}
    `) as unknown as TypedDocumentString<PrepareOutsideVisitQuery, PrepareOutsideVisitQueryVariables>;
export const CancelHospitalizationDocument = new TypedDocumentString(`
    mutation CancelHospitalization($id: Long!) {
  cancelHospitalization(id: $id)
}
    `) as unknown as TypedDocumentString<CancelHospitalizationMutation, CancelHospitalizationMutationVariables>;
export const CancelDischargeDocument = new TypedDocumentString(`
    mutation CancelDischarge($id: Long!) {
  cancelDischarge(hospitalizationId: $id) {
    dayNumber
  }
}
    `) as unknown as TypedDocumentString<CancelDischargeMutation, CancelDischargeMutationVariables>;
export const CompleteTransferDocument = new TypedDocumentString(`
    mutation CompleteTransfer($id: Long!, $actual: TransferInput) {
  completeTransfer(id: $id, actual: $actual) {
    dayNumber
  }
}
    `) as unknown as TypedDocumentString<CompleteTransferMutation, CompleteTransferMutationVariables>;
export const CancelTransferDocument = new TypedDocumentString(`
    mutation CancelTransfer($id: Long!) {
  cancelTransfer(id: $id)
}
    `) as unknown as TypedDocumentString<CancelTransferMutation, CancelTransferMutationVariables>;
export const CompleteDepartmentChangeDocument = new TypedDocumentString(`
    mutation CompleteDepartmentChange($id: Long!, $actual: DepartmentChangeInput) {
  completeDepartmentChange(id: $id, actual: $actual) {
    dayNumber
  }
}
    `) as unknown as TypedDocumentString<CompleteDepartmentChangeMutation, CompleteDepartmentChangeMutationVariables>;
export const CancelDepartmentChangeDocument = new TypedDocumentString(`
    mutation CancelDepartmentChange($id: Long!) {
  cancelDepartmentChange(id: $id)
}
    `) as unknown as TypedDocumentString<CancelDepartmentChangeMutation, CancelDepartmentChangeMutationVariables>;
export const StayDocument = new TypedDocumentString(`
    query Stay($id: Long!) {
  hospitalization(id: $id) {
    dayNumber
    isStartDateUnverified
    hospitalization {
      id
      status
      admittedOn
      dischargedOn
      dischargedAt
      feeStartDate
      dischargeDestination
      admissionSource
      admissionSourceName
      isEmergency
      isCommunityCareTarget
      isOver90DaysExempt
      over90DaysReason
    }
    patient {
      id
      patientNumber
      name
      birthDate
      sex
    }
    location {
      bedPosition
    }
    ward {
      id
      name
    }
    room {
      id
      name
      bedCount
    }
    department {
      id
      name
    }
    doctor {
      id
      name
    }
  }
  movementHistory(hospitalizationId: $id) {
    locations {
      id
      isCompleted
      movedAt
      wardId
      roomId
      bedPosition
    }
    departments {
      id
      isCompleted
      startDate
      departmentId
      doctorId
    }
  }
  outsideVisits(hospitalizationId: $id) {
    explanation
    outsideVisit {
      id
      visitedOn
      institutionName
      institutionCode
      departmentName
      reason
      deductionPercent
      settlement
      claim {
        includesBundledServices
        includesExpensiveScan
        isSettledByAgreement
      }
    }
  }
}
    `) as unknown as TypedDocumentString<StayQuery, StayQueryVariables>;
export const WardTasksDocument = new TypedDocumentString(`
    query WardTasks($wardId: Long!, $date: Date!) {
  scheduledTasks(wardId: $wardId, from: $date) {
    status
    isOverdue
    performerName
    roomName
    patient {
      id
      patientNumber
      name
    }
    alerts {
      ...PatientAlerts
    }
    task {
      ...TaskFields
    }
    rp {
      ...RpFields
    }
    record {
      ...AdministrationFields
    }
  }
}
    fragment TaskFields on Task {
  id
  orderId
  scheduledDate
  scheduledTime
  timing
}
fragment AdministrationFields on AdministrationRecord {
  performedAt
  verifiedByBarcode
  comment
}
fragment RpFields on RpView {
  usageName
  rp {
    id
    rpNumber
    dosageForm
    prescriptionType
    dispensing
    dosageUsageId
    usageNote
    isAsNeeded
    days
    repeatCount
    intervalDays
    isExcludedFromPolypharmacy
    dispensingInstruction
    bodySite
    excessReason
    injectionTechnique
    infusionRate
    isSlidingScale
    discontinuedFrom
  }
  timings {
    scheduledTime
    timing
  }
  items {
    code
    name
    isNarcotic
    item {
      id
      facilityMedicineId
      equipmentMasterId
      dose
      unit
      billingQuantity
      isBroughtIn
      isWardStock
      genericSubstitution
      noSubstitutionReason
      selectedTreatmentReason
      comment
      isCommentPrinted
    }
    otcSimilarJudgement {
      result
      exemptReason
      evidence
      useStartedOn
    }
  }
}
fragment PatientAlerts on PatientAlerts {
  allergyNames
  hasInfection
}`) as unknown as TypedDocumentString<WardTasksQuery, WardTasksQueryVariables>;
export const PatientByWristbandDocument = new TypedDocumentString(`
    query PatientByWristband($code: String!) {
  patientByWristband(code: $code) {
    patient {
      id
      name
    }
  }
}
    `) as unknown as TypedDocumentString<PatientByWristbandQuery, PatientByWristbandQueryVariables>;
export const DischargedPatientsDocument = new TypedDocumentString(`
    query DischargedPatients($wardId: Long) {
  patientList(category: "退院済み", wardId: $wardId, limit: 100) {
    hospitalization {
      hospitalization {
        id
        dischargedOn
      }
      ward {
        name
      }
      room {
        name
      }
    }
    patient {
      patient {
        id
        patientNumber
        name
        kana
        sex
      }
    }
  }
}
    `) as unknown as TypedDocumentString<DischargedPatientsQuery, DischargedPatientsQueryVariables>;
export const WardOverviewDocument = new TypedDocumentString(`
    query WardOverview($date: Date!) {
  wardOverview(date: $date) {
    bedCount
    occupiedBeds
    occupancyRate
    wards {
      bedCount
      occupiedBeds
      ward {
        id
        name
        wardType
      }
    }
  }
}
    `) as unknown as TypedDocumentString<WardOverviewQuery, WardOverviewQueryVariables>;
export const WardStatusDocument = new TypedDocumentString(`
    query WardStatus($date: Date!, $wardId: Long) {
  wardStatus(date: $date, wardId: $wardId) {
    unassigned {
      ...WardMovementFields
    }
    arrivals {
      ...WardMovementFields
    }
    departures {
      ...WardMovementFields
    }
    wards {
      occupancy {
        ward {
          id
          name
        }
      }
      rooms {
        occupiedBeds
        sex
        room {
          id
          name
          wardId
          bedCount
          roomCharge
          memo
        }
        patients {
          hospitalizationId
          bedPosition
          dayNumber
          plannedDischargeOn
          daysUntilDischarge
          patient {
            id
            patientNumber
            name
            kana
            birthDate
            sex
          }
          alerts {
            ...PatientAlerts
          }
          department {
            name
          }
          doctor {
            id
            name
          }
        }
      }
    }
  }
}
    fragment PatientAlerts on PatientAlerts {
  allergyNames
  hasInfection
}
fragment WardMovementFields on WardMovement {
  kind
  hospitalizationId
  plannedOn
  patient {
    id
    patientNumber
    name
    kana
    sex
  }
  fromWard {
    name
  }
  fromRoom {
    name
  }
  toWard {
    name
  }
  toRoom {
    id
    name
  }
}`) as unknown as TypedDocumentString<WardStatusQuery, WardStatusQueryVariables>;
export const WardWorkDocument = new TypedDocumentString(`
    query WardWork($wardId: Long!, $date: Date!, $needsAssessment: Boolean!) {
  scheduledTasks(wardId: $wardId, from: $date) {
    status
    rp {
      usageName
    }
  }
  nursingNeeds(wardId: $wardId, date: $date) @include(if: $needsAssessment) {
    state
  }
}
    `) as unknown as TypedDocumentString<WardWorkQuery, WardWorkQueryVariables>;
export const VitalsCategoryDocument = new TypedDocumentString(`
    query VitalsCategory {
  measurementCategories {
    category {
      id
      name
      isStandard
    }
  }
}
    `) as unknown as TypedDocumentString<VitalsCategoryQuery, VitalsCategoryQueryVariables>;
export const WardMeasurementSheetsDocument = new TypedDocumentString(`
    query WardMeasurementSheets($wardId: Long!, $categoryId: Long!) {
  wardMeasurementSheets(wardId: $wardId, measurementCategoryId: $categoryId) {
    patient {
      id
      patientNumber
      name
    }
    items {
      isVisible
      item {
        id
        name
        unit
        inputType
        decimalPlaces
      }
      normalRange {
        lowerLimit
        upperLimit
      }
    }
  }
}
    `) as unknown as TypedDocumentString<WardMeasurementSheetsQuery, WardMeasurementSheetsQueryVariables>;
export const SaveWardMeasurementsDocument = new TypedDocumentString(`
    mutation SaveWardMeasurements($categoryId: Long!, $rows: [WardMeasurementRowInput!]!) {
  saveWardMeasurements(measurementCategoryId: $categoryId, rows: $rows) {
    recordedBy
  }
}
    `) as unknown as TypedDocumentString<SaveWardMeasurementsMutation, SaveWardMeasurementsMutationVariables>;
export const DoctorsDocument = new TypedDocumentString(`
    query Doctors {
  staffMembers {
    staff {
      id
      name
      role
      joinedOn
      retiredOn
    }
  }
}
    `) as unknown as TypedDocumentString<DoctorsQuery, DoctorsQueryVariables>;
export const WardsDocument = new TypedDocumentString(`
    query Wards {
  hospitalSettings {
    wards {
      ward {
        id
        name
        validTo
        isDpc
      }
      rooms {
        id
        name
        bedCount
        validTo
      }
    }
  }
}
    `) as unknown as TypedDocumentString<WardsQuery, WardsQueryVariables>;
export const VisitPurposesDocument = new TypedDocumentString(`
    query VisitPurposes($on: Date) {
  visitPurposes(on: $on) {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<VisitPurposesQuery, VisitPurposesQueryVariables>;
export const DepartmentsDocument = new TypedDocumentString(`
    query Departments($on: Date) {
  departments(on: $on) {
    id
    name
  }
}
    `) as unknown as TypedDocumentString<DepartmentsQuery, DepartmentsQueryVariables>;
export const MeDocument = new TypedDocumentString(`
    query Me {
  home {
    permissions
    medicalInstitution {
      name
      hintStartedOn
    }
    staff {
      id
      name
      role
      occupation
      hpkiVerifiedAt
    }
  }
}
    `) as unknown as TypedDocumentString<MeQuery, MeQueryVariables>;
export const StaffNamesDocument = new TypedDocumentString(`
    query StaffNames {
  staffMembers {
    staff {
      id
      name
    }
  }
}
    `) as unknown as TypedDocumentString<StaffNamesQuery, StaffNamesQueryVariables>;