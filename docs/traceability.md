# Henry トレーサビリティ表 v1.0 ※

このページは、ほかの四つの文書をつなぐ。要求、ユースケース、エンティティのどれかを変えるときは、まずここでどこに影響するかを確認する。

**すべての文書が守るルール**

- どの要求にも一つ以上のユースケースがあり、どのユースケースにも一つ以上の要求がある。
- 一つのユースケースは 1～6 件の要求に対応し、4～8 の手順を持ち、書き込むエンティティは 9 個以下である。例外は、マスターを表ごとに持つ UC-004 と UC-010 である。
- どのエンティティにも、書き込むユースケースが一つ以上ある（UC-003 と UC-075 は読み取りだけを行う）。どの状態にも、どのユースケースで変わるかを明記する。
- ユースケースが使うデータは、すべて番号の小さいユースケースが先に書き込む。例外は、後から足した UC-074 と UC-076 である。UC-074 は UC-034、UC-037、UC-042 が使うので UC-034 より先に、UC-076 は UC-075 が使うので UC-075 より先に実装する。
- ルールの内容は BR を正とし、制約（C）にはその根拠を書く。両者が食い違うときは、先に BR を直す。
- どの非機能要求にも、技術スタックの何で実現するかを明記する。

## 1. 数量

| 領域 | 要求 | ユースケース | 業務ルール | エンティティ | 主なモジュール |
|---|---|---|---|---|---|
| 医療機関・アカウント | FR-001～003 | UC-001～003 | BR-001～008、BR-274、BR-277、BR-541～544 | 7 | カルテ |
| 国のマスター・算定ルール | FR-004～010 | UC-004～009 | BR-009～017、BR-265、BR-276、BR-495～503、BR-529～530、BR-533、BR-546 | 27 | レセコン |
| 院内マスター | FR-011～015 | UC-010～013 | BR-018～023、BR-240、BR-252～254、BR-278 | 20 | オーダー |
| 患者・受付 | FR-016～018、FR-130 | UC-014～016、UC-074 | BR-024～031、BR-220～224、BR-233～234、BR-489～491 | 6 | カルテ |
| 保険・資格 | FR-019～031 | UC-017～021 | BR-032～047、BR-255、BR-272、BR-492 | 12 | カルテ |
| 入退院 | FR-032～037、FR-133 | UC-022～026、UC-077 | BR-048～056、BR-246～249、BR-279～280 | 6 | カルテ |
| 電子カルテ | FR-038～053 | UC-027～033 | BR-057～076、BR-235～236、BR-251、BR-270、BR-493、BR-522 | 19 | カルテ |
| オーダー | FR-054～070 | UC-034～047 | BR-077～121、BR-237、BR-256～264、BR-271、BR-273、BR-275、BR-494、BR-513、BR-527～528 | 17 | オーダー |
| 実施・部門 | FR-071～077、FR-131、FR-132 | UC-048～052、UC-075、UC-076 | BR-122～133、BR-225～232、BR-238～239、BR-241～245、BR-250、BR-534 | 6 | オーダー |
| 施設基準 | FR-078～084 | UC-053～056 | BR-134～145 | 6 | レセコン |
| 外来会計 | FR-085～099 | UC-057～062 | BR-146～172、BR-266～268、BR-281～282、BR-485～488、BR-504～512、BR-514、BR-516～517、BR-531、BR-536～537、BR-539～540 | 14 | レセコン |
| 入院会計 | FR-100～119 | UC-063～067 | BR-173～196、BR-269、BR-518～521、BR-523～526、BR-532、BR-535、BR-538、BR-545 | 8 | レセコン |
| レセプト・請求 | FR-120～129 | UC-068～073 | BR-197～219、BR-515 | 12 | レセコン |
| 合計 | 133 | 77 | 344 | 160 | － |

このほかに、非機能要求が 46 件、制約が 41 件ある。

自賠責の分は、上の数に含めない。対応表と状態の変化は、[自賠責 補足文書](kurasecon-medi-jibaiseki-v1.0.md)の 7 章にある ※。算定ナビの分は、[算定ナビ 補足文書](kurasecon-medi-santei-navi-v1.0.md)の 7 章にある ※。外国人患者の受入れの分は、[外国人患者の受入れ 補足文書](kurasecon-medi-gaikokujin-v1.0.md)の 8 章にある ※。

| 分 | 要求 | ユースケース | 業務ルール | エンティティ | 非機能要求 | 制約 |
|---|---|---|---|---|---|---|
| 既存 | 133 | 77 | 344 | 160 | 46 | 41 |
| 自賠責 | 25 | 12 | 68 | 18 | 4 | 10 |
| 算定ナビ | 13 | 6 | 33 | 5 | 6 | 4 |
| 外国人患者の受入れ | 17 | 6 | 31 | 10 | 5 | 4 |
| 合計 | 188 | 101 | 474 | 193 | 61 | 59 |

## 2. 要求の対応

「Henry の現状」は、Henry 自体にその機能があるかどうかを示す。本プロジェクトの進み具合とは関係がない。

| 要求 | タイトル | ユースケース | 主なエンティティ | モジュール | シミュレーター | Henry の現状 |
|---|---|---|---|---|---|---|
| FR-001 | 医療機関、病棟、病室 | UC-001 | WARD、ROOM、WARD_PLAN、WARD_PLAN_ITEM | カルテ | － | 提供済み |
| FR-002 | アカウントと権限 | UC-002 | STAFF、STAFF_PERMISSION | カルテ | － | 提供済み |
| FR-003 | ログイン | UC-003 | STAFF | カルテ | － | 提供済み |
| FR-004 | 国のマスターの取り込み | UC-004 | SCORE_TABLE_REVISION、MEDICAL_PROCEDURE_MASTER、MEDICINE_MASTER、EQUIPMENT_MASTER、COMMENT_MASTER、DISEASE_MASTER、PROCEDURE_EXCLUSION、PROCEDURE_BUNDLE、PROCEDURE_BUNDLE_MEMBER、PROCEDURE_COUNT_LIMIT、PROCEDURE_WARD_FEE、PROCEDURE_WARD_ADDITION | カルテ、オーダー、レセコン | － | 提供済み |
| FR-005 | 種類ごとのルール登録※ | UC-005 | CALCULATION_RULE、ORDER_COST_RULE、MEDICAL_PROCEDURE_MASTER | オーダー、レセコン | － | 未提供 |
| FR-006 | どの日のルールを使うかの判断※ | UC-005 | CALCULATION_RULE | レセコン | － | 未提供 |
| FR-007 | 自己負担と特別の料金の基準の更新※ | UC-006 | COPAYMENT_LIMIT、MEAL_FEE、OTC_SIMILAR_MEDICINE、OTC_EXEMPT_INDICATION、LONG_LISTED_MEDICINE | オーダー、レセコン | － | 未提供 |
| FR-008 | 公費制度の登録※ | UC-007 | PUBLIC_SUBSIDY、PUBLIC_SUBSIDY_BURDEN_RULE | カルテ | － | 未提供 |
| FR-009 | DPC マスターの更新※ | UC-008 | DPC_CLASSIFICATION、DPC_DEFINITION、DPC_HOSPITAL_COEFFICIENT、CODING_CHECK_RULE | レセコン | － | 未提供 |
| FR-010 | 計算例との照合後の確定※ | UC-009 | SCORE_TABLE_REVISION | レセコン | － | 未提供 |
| FR-011 | 院内マスター | UC-010 | MEDICINE_MASTER、EQUIPMENT_MASTER、NON_INSURED_SERVICE、DEPARTMENT、MEAL_ITEM、IMAGING_DEVICE、IMAGING_OPTION | カルテ、オーダー | － | 提供済み |
| FR-012 | 採用薬マスター | UC-010 | FACILITY_MEDICINE | オーダー | － | 提供済み |
| FR-013 | 検査マスター | UC-011 | LAB_TEST_MASTER | オーダー | － | 限定提供 |
| FR-014 | 改定時のセット点検 | UC-012 | SCORE_TABLE_REVISION | レセコン | － | 提供済み |
| FR-015 | 定期処方の締切 | UC-013 | REGULAR_PRESCRIPTION_SCHEDULE、REGULAR_PRESCRIPTION_SCHEDULE_WARD、REGULAR_PRESCRIPTION_DATE | オーダー | － | 提供済み |
| FR-016 | 患者の登録 | UC-014 | PATIENT | カルテ | － | 提供済み |
| FR-017 | 患者ファイル | UC-015 | PATIENT_FILE、PATIENT_FILE_FOLDER | カルテ | － | 提供済み |
| FR-018 | 外来受付 | UC-016 | SESSION | カルテ | － | 提供済み |
| FR-019 | オンライン資格確認 | UC-017 | QUALIFICATION_CHECK | カルテ | オンライン資格確認システム、カードリーダー | 提供済み |
| FR-020 | 資格の差異の表示 | UC-017 | QUALIFICATION_CHECK | カルテ | － | 提供済み |
| FR-021 | 確認履歴 | UC-017 | INSURANCE_CONFIRMATION | カルテ | － | 提供済み |
| FR-022 | 資格情報がない場合の請求※ | UC-018 | QUALIFICATION_DECLARATION | カルテ | － | 未提供 |
| FR-023 | 保険の登録 | UC-019 | PATIENT_HEALTH_INSURANCE、INSURANCE_COMBINATION | カルテ | － | 提供済み |
| FR-024 | 年齢による切り替えと通知 | UC-019 | PATIENT_HEALTH_INSURANCE、PATIENT | カルテ | － | 提供済み |
| FR-025 | 特別療養費 | UC-019 | PATIENT_HEALTH_INSURANCE | カルテ | － | 提供済み |
| FR-026 | 公費の登録 | UC-020 | PUBLIC_SUBSIDY、PATIENT_PUBLIC_SUBSIDY、OTHER_INSTITUTION_PAYMENT、INSURANCE_COMBINATION_SUBSIDY | カルテ | － | 提供済み |
| FR-027 | 公費の例外ルール | UC-020 | PUBLIC_SUBSIDY_BURDEN_RULE | カルテ | － | 提供済み |
| FR-028 | 生活保護 | UC-020 | PATIENT_PUBLIC_SUBSIDY | カルテ | － | 提供済み |
| FR-029 | 限度額適用認定 | UC-021 | PATIENT_CEILING_AMOUNT_APPLICATION | カルテ | － | 提供済み |
| FR-030 | 減免と徴収猶予 | UC-021 | PATIENT_BURDEN_EXEMPTION | カルテ | － | 提供済み |
| FR-031 | 介護保険 | UC-021 | PATIENT_CARE_INSURANCE | カルテ | － | 提供済み |
| FR-032 | 過去 3 か月の入院歴※ | UC-022 | PRIOR_HOSPITALIZATION | カルテ | － | 未提供 |
| FR-033 | 入院の登録 | UC-023 | HOSPITALIZATION、HOSPITALIZATION_INSURANCE | カルテ | － | 提供済み |
| FR-034 | 転棟と転室 | UC-024 | HOSPITALIZATION_LOCATION | カルテ | － | 提供済み |
| FR-035 | 転科と担当医の変更 | UC-024 | HOSPITALIZATION_DEPARTMENT | カルテ | － | 提供済み |
| FR-036 | 退院 | UC-025 | HOSPITALIZATION | カルテ | － | 提供済み |
| FR-037 | 入院中の他医療機関受診※ | UC-026 | OUTSIDE_VISIT | カルテ | － | 未提供 |
| FR-133 | 病棟の状況 | UC-077 | ROOM、HOSPITALIZATION_LOCATION | カルテ | － | 提供済み |
| FR-038 | 外来診療録 | UC-027 | CLINICAL_DOCUMENT | カルテ | － | 提供済み |
| FR-039 | 過去の記録の引用 | UC-027 | CLINICAL_DOCUMENT | カルテ | － | 提供済み |
| FR-040 | 記録テンプレート | UC-012、UC-027、UC-028 | RECORD_TEMPLATE | カルテ | － | 提供済み |
| FR-041 | 図と写真 | UC-027 | CLINICAL_DOCUMENT、PATIENT_FILE | カルテ | － | 提供済み |
| FR-042 | 同時編集の防止 | UC-027 | EDIT_LOCK | カルテ | － | 提供済み |
| FR-043 | 変更履歴 | UC-027 | CLINICAL_DOCUMENT_REVISION | カルテ | － | 提供済み |
| FR-044 | 入院診療録 | UC-028 | CLINICAL_DOCUMENT | カルテ | － | 提供済み |
| FR-045 | 各職種の記録 | UC-028 | CLINICAL_DOCUMENT_TYPE | カルテ | － | 提供済み |
| FR-046 | 傷病名 | UC-029 | PATIENT_DISEASE、PATIENT_DISEASE_MODIFIER、DISEASE_MASTER | カルテ | － | 提供済み |
| FR-047 | バイタルサイン | UC-030 | MEASUREMENT_RECORD、MEASUREMENT_VALUE、NORMAL_RANGE | カルテ | － | 提供済み |
| FR-048 | バイタルの一括入力 | UC-030 | MEASUREMENT_RECORD | カルテ | － | 提供済み |
| FR-049 | 独自の評価表 | UC-030 | MEASUREMENT_CATEGORY、MEASUREMENT_ITEM、MEASUREMENT_ITEM_OPTION、PATIENT_MEASUREMENT_ITEM_VISIBILITY | カルテ | － | 提供済み |
| FR-050 | ADL と医療区分 | UC-030 | MEASUREMENT_VALUE、HOSPITALIZATION_MEDICAL_CATEGORY | カルテ | － | 提供済み |
| FR-051 | 看護計画 | UC-031 | NURSING_PROBLEM、NURSING_PLAN | カルテ | － | 提供済み |
| FR-052 | 音声による記録の作成 | UC-032 | AI_DRAFT、MEASUREMENT_RECORD | カルテ | － | 提供済み |
| FR-053 | サマリーの自動作成 | UC-033 | AI_DRAFT | カルテ | － | 提供済み |
| FR-054 | 処方オーダー | UC-034 | ORDER、ORDER_RP、ORDER_RP_ITEM、ORDER_RP_TIMING、DOSAGE_USAGE、STAFF | カルテ、オーダー | － | 提供済み |
| FR-055 | OTC 類似薬の費用の判断※ | UC-035 | OTC_SIMILAR_JUDGEMENT、OTC_SIMILAR_MEDICINE、OTC_EXEMPT_INDICATION、PATIENT_PREGNANCY_ANSWER | オーダー | － | 未提供 |
| FR-056 | 電子処方箋 | UC-036 | ELECTRONIC_PRESCRIPTION | オーダー | 電子処方箋管理サービス、HPKI 認証 | 提供済み |
| FR-057 | 注射オーダー | UC-037 | ORDER_RP | オーダー | － | 提供済み |
| FR-058 | 検体検査オーダー | UC-038 | LAB_TEST_ORDER_ITEM、LAB_TEST_GROUP、LAB_TEST_GROUP_MEMBER | オーダー | － | 提供済み |
| FR-059 | 生体検査オーダー | UC-039 | PHYSIOLOGICAL_ORDER_ITEM | オーダー | － | 提供済み |
| FR-060 | 日付未定オーダー | UC-039、UC-046、UC-047 | ORDER | オーダー | － | 提供済み |
| FR-061 | 照射オーダー | UC-040 | IMAGING_ORDER_DETAIL、IMAGING_DEVICE、IMAGING_OPTION | オーダー | － | 提供済み |
| FR-062 | リハビリオーダー | UC-041 | REHABILITATION_ORDER_DETAIL、REHABILITATION_ACUTE_PERIOD、ORDER_STATUS_HISTORY | オーダー | － | 提供済み |
| FR-063 | 食事オーダー | UC-042 | MEAL_ORDER_DETAIL、MEAL_ITEM | オーダー | － | 提供済み |
| FR-064 | 会計依頼（実施実績） | UC-043 | ACCOUNTING_REQUEST_ITEM、ACCOUNTING_REQUEST_CHOICE | オーダー | － | 提供済み |
| FR-065 | 輸血オーダー | UC-044 | TRANSFUSION_ORDER_DETAIL、FACILITY_MEDICINE | オーダー | － | 未提供 |
| FR-066 | オーダーセット | UC-012、UC-045 | ORDER_SET、ORDER_SET_ITEM、ORDER_SET_FOLDER | オーダー | － | 提供済み |
| FR-067 | 代行入力の承認 | UC-046 | ORDER_STATUS_HISTORY、CONFIRMATION_REQUEST | カルテ、オーダー | － | 提供済み |
| FR-068 | オーダーの受諾 | UC-046 | ORDER_STATUS_HISTORY | オーダー | － | 提供済み |
| FR-069 | 依頼一覧 | UC-046 | ORDER | オーダー | － | 提供済み |
| FR-070 | 中止、取消、スキップ | UC-047 | ORDER_STATUS_HISTORY、ORDER_RP | オーダー | － | 提供済み |
| FR-071 | ラベルとリストバンド | UC-048 | BARCODE_LABEL | オーダー | － | 限定提供 |
| FR-072 | 三点認証 | UC-049 | TASK、ADMINISTRATION_RECORD | オーダー | － | 限定提供 |
| FR-073 | スキャンできないときの実施 | UC-049 | ADMINISTRATION_RECORD | オーダー | － | 限定提供 |
| FR-074 | 投与の状況 | UC-049、UC-050 | TASK | オーダー | － | 限定提供 |
| FR-075 | 未実施の記録と実施の取消 | UC-050 | ADMINISTRATION_RECORD | オーダー | － | 限定提供 |
| FR-076 | 部門の受付 | UC-051 | DEPARTMENT_RECEPTION | オーダー | － | 限定提供 |
| FR-077 | リハビリの実施記録 | UC-052 | REHABILITATION_RECORD | オーダー | － | 提供済み |
| FR-131 | 患者のカレンダー | UC-075 | TASK、ADMINISTRATION_RECORD、ORDER_RP、MEASUREMENT_VALUE、CLINICAL_DOCUMENT | カルテ、オーダー | － | 提供済み |
| FR-132 | 検体検査の結果 | UC-076 | LAB_TEST_RESULT | オーダー | － | 提供済み |
| FR-078 | 様式9※ | UC-053 | WARD_STAFFING_REPORT、NURSING_SHIFT_RECORD | レセコン | － | 未提供 |
| FR-079 | 看護必要度の評価※ | UC-054 | NURSING_NEED_ASSESSMENT、NURSING_NEED_ITEM | レセコン | － | 未提供 |
| FR-080 | 看護必要度の集計※ | UC-054 | FACILITY_CRITERION_RESULT | レセコン | － | 未提供 |
| FR-081 | 施設基準の毎月の確認※ | UC-055 | FACILITY_CRITERION、FACILITY_CRITERION_RESULT | レセコン | － | 未提供 |
| FR-082 | 変更の届出と停止※ | UC-055 | FACILITY_TASK | レセコン | － | 未提供 |
| FR-083 | 期限と再届出の通知※ | UC-055 | FACILITY_TASK | レセコン | － | 未提供 |
| FR-084 | 届出台帳※ | UC-056 | FACILITY_STANDARD | レセコン | － | 未提供 |
| FR-085 | 保険外費用の同意※ | UC-057 | UNINSURED_CONSENT | レセコン | － | 未提供 |
| FR-086 | 診察終了後の自動計算 | UC-058 | SESSION_ACCOUNTING、COST_SYNC_REQUEST、COST_INVOCATION、ORDER_COST_RULE | レセコン | － | 提供済み |
| FR-087 | 未取込と変更済みの表示 | UC-058 | ACCOUNTING_PROBLEM_REPORT、COST_SYNC_CONFLICT | レセコン | － | 提供済み |
| FR-088 | 会計の手動修正 | UC-058 | CALCULATION_UNIT、CALCULATION_ITEM | レセコン | － | 提供済み |
| FR-089 | 自動加算と算定漏れ・誤算定の確認 | UC-058 | CALCULATION_RULE、ORDER_RP、DISEASE_MASTER、CALCULATION_ITEM、COMMENT_MASTER | カルテ、オーダー、レセコン | － | 提供済み |
| FR-090 | 確定と請求 | UC-059 | INVOICE | レセコン | － | 提供済み |
| FR-091 | 変更後の差額 | UC-059 | INVOICE、PAYMENT | レセコン | － | 提供済み |
| FR-092 | 負担額の書き換え | UC-059 | INVOICE | レセコン | － | 提供済み |
| FR-093 | 会計の変更履歴 | UC-059、UC-065 | ACCOUNTING_REVISION | レセコン | － | 提供済み |
| FR-094 | OTC 類似薬の特別の料金の計算※ | UC-060 | ORDER_RP_ITEM、PARTIAL_UNINSURED_CHARGE | オーダー、レセコン | － | 未提供 |
| FR-095 | 長期収載品の計算方法※ | UC-060 | LONG_LISTED_MEDICINE、PARTIAL_UNINSURED_CHARGE | レセコン | － | 未提供 |
| FR-096 | 領収 | UC-061、UC-067 | PAYMENT、PAYMENT_METHOD、INVOICE | レセコン | － | 提供済み |
| FR-097 | 帳票 | UC-061 | INVOICE、PAYMENT | レセコン | － | 提供済み |
| FR-098 | 自動精算機 | UC-061 | PAYMENT | レセコン | 自動精算機 | 提供済み |
| FR-099 | 一括精算 | UC-062 | BATCH_SETTLEMENT | レセコン | － | 提供済み |
| FR-100 | DPC 分類の決定※ | UC-063 | DPC_CLASSIFICATION、DPC_DEFINITION、DPC_CODING、DPC_HOSPITAL_COEFFICIENT | レセコン | － | 未提供 |
| FR-101 | 退院月の差額調整※ | UC-063 | DPC_MONTHLY_AMOUNT | レセコン | － | 未提供 |
| FR-102 | 病名の点検※ | UC-063 | CODING_CHECK_RULE | レセコン | － | 未提供 |
| FR-103 | 病名の役割の区別※ | UC-063 | PATIENT_DISEASE | カルテ | － | 未提供 |
| FR-104 | 毎日の自動取り込み | UC-064 | COST_SYNC_REQUEST、COST_SYNC_JOB_ENTRY、ORDER_COST_RULE、REHABILITATION_ACUTE_PERIOD | レセコン | － | 提供済み |
| FR-105 | 入院料の自動算定 | UC-064 | FACILITY_STANDARD、CALCULATION_RULE | レセコン | － | 提供済み |
| FR-106 | 室料差額 | UC-064 | ROOM、NON_INSURED_SERVICE | カルテ、オーダー | － | 提供済み |
| FR-107 | 食事と生活療養の費用※ | UC-064 | MEAL_FEE、MEAL_ORDER_DETAIL | オーダー、レセコン | － | 未提供 |
| FR-108 | 取り込みの競合 | UC-064 | COST_SYNC_CONFLICT | レセコン | － | 提供済み |
| FR-109 | 手動取り込み | UC-065 | COST_SYNC_REQUEST | レセコン | － | 提供済み |
| FR-110 | カレンダーの編集 | UC-065 | COST_CALENDAR、CALCULATION_DAILY_COUNT、CALCULATION_UNIT | レセコン | － | 提供済み |
| FR-111 | 包括の理由の表示 | UC-065 | CALCULATION_UNIT | レセコン | － | 提供済み |
| FR-112 | 問題の報告 | UC-065 | ACCOUNTING_PROBLEM_REPORT | レセコン | － | 提供済み |
| FR-113 | カレンダーのロック | UC-065 | COST_CALENDAR | レセコン | － | 提供済み |
| FR-114 | 入院請求の作成 | UC-066 | INVOICE_BATCH、INVOICE_BATCH_ITEM | レセコン | － | 限定提供 |
| FR-115 | 費用の概算 | UC-066 | MONTHLY_BURDEN_AMOUNT | レセコン | － | 提供済み |
| FR-116 | 請求の取消 | UC-066 | INVOICE | レセコン | － | 提供済み |
| FR-117 | 高額療養費の新しい上限※ | UC-066 | COPAYMENT_LIMIT | レセコン | － | 未提供 |
| FR-118 | 一括領収 | UC-067 | INVOICE_BATCH、PAYMENT | レセコン | － | 限定提供 |
| FR-119 | 未収と過入金の一覧 | UC-067 | INVOICE、PAYMENT | レセコン | － | 提供済み |
| FR-120 | レセプトの一覧とプレビュー | UC-068 | RECEIPT | レセコン | － | 提供済み |
| FR-121 | 摘要、症状詳記、特記事項 | UC-068 | RECEIPT_REMARKS_COLUMN、SYMPTOM_DESCRIPTION、RECEIPT_SPECIAL_NOTE | レセコン | － | 提供済み |
| FR-122 | 点検エラー | UC-069 | UKE_GENERATION_ERROR | レセコン | － | 提供済み |
| FR-123 | UKE の作成 | UC-069 | UKE_FILE、RECEIPT | レセコン | オンライン請求システム | 提供済み |
| FR-124 | 保留と月遅れ | UC-070 | RECEIPT | レセコン | － | 提供済み |
| FR-125 | 返戻 | UC-071 | RETURN_FILE、RETURN_REASON | レセコン | オンライン請求システム | 提供済み |
| FR-126 | 労災請求 | UC-072 | PATIENT_ACCIDENT_INSURANCE、ACCIDENT_INSURANCE_MONTH | カルテ、レセコン | オンライン請求システム | 提供済み |
| FR-127 | 審査支払機関の通知の取り込み※ | UC-073 | REVIEW_NOTICE、REVIEW_ADJUSTMENT | レセコン | オンライン請求システム | 未提供 |
| FR-128 | 再審査と取下げ※ | UC-073 | REASSESSMENT_REQUEST | レセコン | － | 未提供 |
| FR-129 | 減点の傾向※ | UC-073 | REVIEW_ADJUSTMENT | レセコン | － | 未提供 |
| FR-130 | アレルギーと感染症 | UC-074 | PATIENT_ALLERGY、PATIENT_ALLERGY_CONFIRMATION、PATIENT_INFECTION | カルテ | － | 提供済み |

## 3. ユースケースの対応

| ユースケース | 名称 | 手順 | 代替フロー | 業務ルール | 書き込むエンティティ数 | 先に必要なユースケース |
|---|---|---|---|---|---|---|
| UC-001 | 医療機関、病棟、病室を設定する | 6 | 2 | BR-001、BR-277、BR-541～544 | 5 | － |
| UC-002 | アカウントと権限を管理する | 6 | 2 | BR-002～006 | 2 | UC-001 |
| UC-003 | ログインする | 4 | 5 | BR-007～008、BR-274 | 0 | UC-002 |
| UC-004 | 国のマスターを取り込む | 4 | 2 | BR-009、BR-276 | 12 | － |
| UC-005 | 算定ルールを登録する※ | 6 | 4 | BR-010～011、BR-265、BR-495～503、BR-529～530、BR-533、BR-546 | 4 | UC-004 |
| UC-006 | 自己負担と特別の料金の基準を更新する※ | 6 | 2 | BR-012 | 5 | UC-004 |
| UC-007 | 公費制度を登録する※ | 6 | 3 | BR-013 | 2 | － |
| UC-008 | DPC マスターを更新する※ | 4 | 2 | BR-014 | 4 | UC-001 |
| UC-009 | 公式の計算例で版を確定する※ | 4 | 2 | BR-015～017 | 1 | UC-005～006、UC-008 |
| UC-010 | 院内マスターを管理する | 6 | 1 | BR-018、BR-252～254 | 11 | UC-001、UC-004 |
| UC-011 | 検査項目を管理する | 6 | 2 | BR-019～020、BR-240 | 3 | UC-004 |
| UC-012 | テンプレートとセットを管理する | 6 | 1 | BR-021、BR-278 | 4 | UC-004 |
| UC-013 | 定期処方の締切を設定する | 6 | 1 | BR-022～023 | 3 | UC-001～002 |
| UC-014 | 患者を登録する | 6 | 4 | BR-024～027、BR-233、BR-489～490 | 1 | UC-003 |
| UC-015 | 患者ファイルを保存する | 6 | 3 | BR-028～029、BR-234 | 1 | UC-010、UC-014 |
| UC-016 | 外来患者を受け付ける | 6 | 3 | BR-030～031、BR-491 | 1 | UC-010、UC-014 |
| UC-017 | 保険資格を確認する | 5 | 4 | BR-032～034、BR-272 | 3 | UC-014 |
| UC-018 | 資格情報がないまま受け付ける※ | 6 | 1 | BR-035～036、BR-255 | 3 | UC-014 |
| UC-019 | 医療保険を登録する | 6 | 4 | BR-037～039、BR-492 | 3 | UC-014 |
| UC-020 | 公費を登録する | 6 | 5 | BR-040～044 | 4 | UC-007、UC-019 |
| UC-021 | 限度額、減免、介護保険を登録する | 6 | 2 | BR-045～047 | 3 | UC-014 |
| UC-022 | 過去の入院を確認する※ | 6 | 3 | BR-048～049 | 2 | UC-014 |
| UC-023 | 入院を登録する | 6 | 3 | BR-050～052、BR-279～280 | 5 | UC-001、UC-014、UC-019 |
| UC-024 | 転棟、転室、転科を登録する | 6 | 1 | BR-053、BR-280 | 2 | UC-023 |
| UC-025 | 退院を登録する | 6 | 3 | BR-054、BR-280 | 2 | UC-023 |
| UC-026 | 他医療機関の受診を登録する※ | 4 | 2 | BR-055～056 | 2 | UC-023 |
| UC-027 | 外来診療録を書く | 8 | 6 | BR-057～060、BR-270、BR-493 | 6 | UC-012、UC-016 |
| UC-028 | 入院記録を書く | 6 | 4 | BR-061～062 | 3 | UC-012、UC-023 |
| UC-029 | 傷病名を登録する | 6 | 3 | BR-063～065 | 3 | UC-004、UC-014 |
| UC-030 | バイタルサインと評価を記録する | 6 | 6 | BR-066～071、BR-235～236、BR-251、BR-522 | 9 | UC-001、UC-014 |
| UC-031 | 看護計画を作成する | 6 | 2 | BR-072 | 1 | UC-010、UC-014 |
| UC-032 | 音声から記録を作成する | 8 | 2 | BR-073～075 | 4 | UC-014、UC-030 |
| UC-033 | サマリーを作成する | 6 | 1 | BR-076 | 2 | UC-027～028 |
| UC-034 | 処方を出す | 8 | 7 | BR-077～086 | 5 | UC-002、UC-010、UC-013、UC-016、UC-023 |
| UC-035 | OTC 類似薬の費用を判断する※ | 6 | 5 | BR-087～092、BR-256 | 2 | UC-006、UC-034 |
| UC-036 | 電子処方箋を発行する | 5 | 3 | BR-093～096、BR-494 | 2 | UC-034 |
| UC-037 | 注射をオーダーする | 6 | 2 | BR-097～098 | 7 | UC-010、UC-016、UC-023 |
| UC-038 | 検体検査をオーダーする | 6 | 1 | BR-099 | 3 | UC-011、UC-016、UC-023 |
| UC-039 | 生体検査をオーダーする | 6 | 1 | BR-100 | 3 | UC-004、UC-016、UC-023 |
| UC-040 | 照射をオーダーする | 6 | 1 | BR-101、BR-257～258 | 3 | UC-016、UC-023 |
| UC-041 | リハビリをオーダーする | 6 | 3 | BR-102～105、BR-237、BR-259～262 | 4 | UC-029 |
| UC-042 | 食事をオーダーする | 6 | 3 | BR-106～108、BR-263 | 3 | UC-023、UC-029 |
| UC-043 | 会計依頼を登録する | 6 | 3 | BR-109、BR-513、BR-527～528 | 4 | UC-004、UC-010、UC-016、UC-023 |
| UC-044 | 輸血をオーダーする | 4 | 2 | BR-110～111、BR-264 | 3 | UC-015、UC-038 |
| UC-045 | セットを使ってオーダーする | 6 | 2 | BR-112、BR-273 | 4 | UC-012 |
| UC-046 | オーダーを承認・受諾する | 6 | 4 | BR-113～116、BR-275 | 5 | UC-034、UC-037～044 |
| UC-047 | オーダーを変更・中止・取消する | 6 | 6 | BR-117～121、BR-271 | 4 | UC-034、UC-037～044 |
| UC-048 | ラベルとリストバンドを印刷する | 4 | 1 | BR-122 | 1 | UC-023、UC-037 |
| UC-049 | 注射を実施する | 8 | 4 | BR-123～128 | 3 | UC-037、UC-048 |
| UC-050 | 未実施を記録する、または実施を取り消す | 4 | 2 | BR-129、BR-238 | 2 | UC-037 |
| UC-051 | 部門の検査を受け付け、記録する | 6 | 3 | BR-130～131、BR-534 | 1 | UC-038～040 |
| UC-052 | リハビリの実施を記録する | 6 | 1 | BR-132～133 | 1 | UC-041 |
| UC-053 | 様式9 を作成する※ | 6 | 2 | BR-134～136 | 2 | UC-001～002、UC-023 |
| UC-054 | 看護必要度を評価する※ | 4 | 2 | BR-137～139 | 2 | UC-005、UC-023、UC-049 |
| UC-055 | 施設基準の実績を確認する※ | 5 | 3 | BR-140～141 | 3 | UC-005、UC-023、UC-053～054 |
| UC-056 | 施設基準の届出を登録する※ | 6 | 3 | BR-142～145 | 1 | UC-005、UC-055 |
| UC-057 | 保険外費用の同意を得る※ | 6 | 3 | BR-146～147 | 2 | UC-010、UC-023 |
| UC-058 | 外来会計を算定する | 6 | 2 | BR-148～157、BR-266～268、BR-282、BR-485～486、BR-504～512、BR-514、BR-516～517、BR-531、BR-536～537、BR-539～540 | 7 | UC-009、UC-019～021、UC-027、UC-056 |
| UC-059 | 外来会計を確定する | 4 | 5 | BR-158～159 | 6 | UC-058 |
| UC-060 | 薬の特別の料金を徴収する※ | 6 | 3 | BR-160～166 | 2 | UC-035、UC-058 |
| UC-061 | 外来費用を領収する | 6 | 6 | BR-167～170、BR-281 | 2 | UC-010、UC-059 |
| UC-062 | 複数回の外来を一括で精算する | 6 | 1 | BR-171～172、BR-487～488 | 2 | UC-059 |
| UC-063 | DPC 分類を決定する※ | 6 | 4 | BR-173～177、BR-523～526 | 3 | UC-008、UC-023、UC-029 |
| UC-064 | 入院費用を毎日取り込む | 5 | 3 | BR-178～183、BR-269、BR-518～521、BR-532、BR-535、BR-538、BR-545 | 9 | UC-001、UC-006、UC-009、UC-023、UC-030、UC-037、UC-042、UC-056 |
| UC-065 | コストカレンダーを編集する | 8 | 4 | BR-184～189 | 8 | UC-064 |
| UC-066 | 入院請求を作成する | 6 | 5 | BR-190～193 | 4 | UC-006、UC-020～021、UC-065 |
| UC-067 | 入院費用を領収する | 6 | 3 | BR-194～196、BR-281 | 4 | UC-010、UC-066 |
| UC-068 | レセプトを点検する | 7 | 1 | BR-197～201 | 4 | UC-029、UC-059、UC-065 |
| UC-069 | 請求ファイルを作成する | 6 | 3 | BR-202～205、BR-515 | 3 | UC-068 |
| UC-070 | 保留して翌月以降に請求する | 4 | 1 | BR-206 | 1 | UC-068 |
| UC-071 | 返戻を処理する | 8 | 3 | BR-207～210 | 2 | UC-069 |
| UC-072 | 労災を請求する | 5 | 4 | BR-211～216 | 3 | UC-019、UC-068 |
| UC-073 | 審査支払機関の通知を処理する※ | 6 | 4 | BR-217～219 | 3 | UC-069 |
| UC-074 | アレルギーと感染症を登録する | 7 | 4 | BR-220～224 | 3 | UC-010、UC-014 |
| UC-075 | 患者のカレンダーを見る | 6 | 7 | BR-225～232、BR-239、BR-250 | 0 | UC-023、UC-027～028、UC-030、UC-034、UC-037～044、UC-047、UC-049～052、UC-076 |
| UC-076 | 検体検査の結果を記録し、確認する | 8 | 4 | BR-241～245 | 1 | UC-011、UC-038 |
| UC-077 | 病棟の状況を見る | 6 | 3 | BR-246～249 | 1 | UC-001、UC-023～025 |

「先に必要なユースケース」は、参照するデータを先に書き込むユースケースである。その番号はすべて自分より小さい。

## 4. 状態の変化

「－」は、そのデータがまだないことを示す。

| エンティティ | 変更前 | 変更後 | 誰が何をするか | ユースケース |
|---|---|---|---|---|
| SCORE_TABLE_REVISION | － | 準備中 | マスター担当者が国のマスターを取り込む | UC-004 |
| SCORE_TABLE_REVISION | 準備中 | 確定 | マスター担当者が計算例と照合してから確定する | UC-009 |
| SESSION | － | 受付 | 医事課職員が受付を登録する | UC-016 |
| SESSION | 受付 | 診察中 | 医師が診療録を開く | UC-027 |
| SESSION | 診察中 | 会計待 | 医師が診察終了を選んで送信する | UC-027 |
| SESSION | 会計待 | 会計済 | 医事課職員が会計を確定する | UC-059 |
| SESSION | 会計済 | 会計待 | 医事課職員が請求を削除する | UC-059 |
| HOSPITALIZATION | － | 入院予定 | 病棟職員が入院を登録する | UC-023 |
| HOSPITALIZATION | 入院予定 | 入院中 | 患者の到着後に入院を完了する | UC-023 |
| HOSPITALIZATION | 入院中 | 退院予定 | 退院予定日を登録する | UC-025 |
| HOSPITALIZATION | 退院予定 | 退院済 | 退院当日に完了する | UC-025 |
| HOSPITALIZATION | 退院予定、退院済 | 入院中 | 退院を取り消す | UC-025 |
| CLINICAL_DOCUMENT | － | 未承認 | 職員が代行入力する | UC-027 |
| CLINICAL_DOCUMENT | －、未承認 | 承認済 | 医師が自分で書く、または代行入力を承認する | UC-027、UC-028、UC-046 |
| CLINICAL_DOCUMENT | 承認済 | 削除済 | 職員が記録を削除する | UC-028 |
| PATIENT_DISEASE | － | 未承認 | 職員が入力する | UC-029 |
| PATIENT_DISEASE | －、未承認 | 承認済 | 医師が入力する、または承認する | UC-029、UC-046 |
| CONFIRMATION_REQUEST | － | 未確認 | 職員が診療録または傷病名を変更する | UC-027、UC-029 |
| CONFIRMATION_REQUEST | 未確認 | 承認済、破棄済 | 医師が承認する、または変更を破棄する | UC-046 |
| AI_DRAFT | － | 下書き | システムが下書きを作る | UC-032、UC-033 |
| AI_DRAFT | 下書き | 確認済 | 担当者が確認して保存する | UC-032、UC-033 |
| AI_DRAFT | 下書き | 破棄済 | 担当者が下書きを破棄する | UC-032 |
| ORDER | － | 未承認 | 職員が入力する | UC-034、UC-037、UC-038、UC-039、UC-040、UC-041、UC-042、UC-043、UC-044 |
| ORDER | － | 未受諾 | 医師が入力する | UC-034、UC-037、UC-038、UC-039、UC-040、UC-041、UC-042、UC-043、UC-044 |
| ORDER | 未承認、未受諾 | 有効 | 医師が承認する、または職員が受諾する | UC-046 |
| ORDER | 未受諾 | 有効 | 医師が院外処方の処方箋を発行する | UC-036 |
| ORDER | 有効 | 未受諾 | 医師が処方箋の発行を取り消す（発行で有効になったものだけ） | UC-036 |
| ORDER | 未承認、未受諾 | 準備中 | 実施日がまだ決まっていない | UC-039、UC-046 |
| ORDER | 準備中 | 有効 | 医師が実施日を決める | UC-047 |
| ORDER | 有効 | 未承認、未受諾 | 内容を変更し、再び確認を待つ | UC-047 |
| ORDER | 有効 | 取消未承認 | 職員が取り消す | UC-047 |
| ORDER | 未承認、未受諾、準備中、有効、取消未承認 | 取消済 | 医師が取り消す、または取消を承認する | UC-046、UC-047 |
| ORDER | 取消済 | 取消確認済 | 実施する人が取消を確認する | UC-047 |
| ELECTRONIC_PRESCRIPTION | － | 登録済、失敗 | システムが管理サービスに登録する | UC-036 |
| ELECTRONIC_PRESCRIPTION | 登録済 | 取消済 | 医師が登録を取り消す | UC-036 |
| ELECTRONIC_PRESCRIPTION | 登録済 | 再登録により無効 | 処方が変更され、システムが登録し直す | UC-036 |
| TASK | － | 未投与 | システムがオーダーから展開する | UC-037 |
| TASK | 未投与 | 予定日超過 | 予定日を過ぎても処理されていない | UC-050 |
| TASK | 未投与、予定日超過 | 実施済 | 看護師が実施を記録する | UC-049 |
| TASK | 未投与、予定日超過 | スキップ | 看護師が理由を書いてスキップする | UC-050 |
| TASK | 実施済 | 未投与 | 看護師が実施記録を取り消す | UC-050 |
| DEPARTMENT_RECEPTION | － | 受付済 | 技師が受付を登録する | UC-051 |
| DEPARTMENT_RECEPTION | 受付済 | 実施済 | 技師が実施を記録する | UC-051 |
| DEPARTMENT_RECEPTION | 受付済 | 取消 | 技師は受付を取り消す | UC-051 |
| WARD_STAFFING_REPORT | － | 未確定 | システムが計算する | UC-053 |
| WARD_STAFFING_REPORT | 未確定 | 確定 | 看護部長が確定する | UC-053 |
| FACILITY_STANDARD | － | 準備中 | 職員が届け出る施設基準を選ぶ | UC-056 |
| FACILITY_STANDARD | 準備中 | 審査中 | 届出を提出する | UC-056 |
| FACILITY_STANDARD | 審査中 | 受理 | 受理番号を入力する | UC-056 |
| FACILITY_STANDARD | 審査中 | 準備中 | 補正、または不受理になった | UC-056 |
| FACILITY_STANDARD | 受理 | 停止中 | 基準を満たさなくなる | UC-055 |
| FACILITY_STANDARD | 受理、停止中 | 辞退 | 辞退届を提出する | UC-056 |
| SESSION_ACCOUNTING | － | 未確定 | システムが自動で算定する | UC-058 |
| SESSION_ACCOUNTING | 未確定、要再確定 | 確定 | 医事課職員が確定する | UC-059 |
| SESSION_ACCOUNTING | 確定 | 要再確定 | 確定後に再び変更する | UC-059 |
| SESSION_ACCOUNTING | 確定 | 未確定 | 医事課職員が請求を削除する | UC-059 |
| INVOICE | － | 作成済（未確定） | 入院請求の作成 | UC-066 |
| INVOICE | －、作成済（未確定） | 確定済 | 金額を確定する | UC-059、UC-066 |
| INVOICE | 確定済 | 請求後変更 | 作成後に費用、保険、または限度額が変わった | UC-066 |
| INVOICE | 確定済、請求後変更 | 取消済 | 職員が請求を取り消す | UC-066 |
| DPC_CODING | － | 暫定 | システムが候補を示し、医師が確認する | UC-063 |
| DPC_CODING | 暫定 | 確定 | 医師が退院時にもう一度確認する | UC-063 |
| COST_SYNC_JOB_ENTRY | － | 待機、処理中、完了、失敗 | システムが毎日未明に処理する | UC-064 |
| INVOICE_BATCH | － | 処理中 | 一括処理を始める | UC-066、UC-067 |
| INVOICE_BATCH | 処理中 | 完了、中断 | 処理が終わる、または職員が中断する | UC-066、UC-067 |
| RECEIPT | － | 通常 | システムがレセプトを作成する | UC-068 |
| RECEIPT | 通常 | 請求保留 | 職員が保留にする | UC-070 |
| RECEIPT | 請求保留 | システム保留 | 保留中に保険が変わった | UC-070 |
| RECEIPT | 請求保留、システム保留 | 保留解除 | 職員が解除し、請求月を選ぶ | UC-070 |
| REASSESSMENT_REQUEST | － | 作成中 | 職員が再審査を選ぶ | UC-073 |
| REASSESSMENT_REQUEST | 作成中 | 申出中 | システムが申出書を出力する | UC-073 |
| REASSESSMENT_REQUEST | 申出中 | 結果済 | 職員は結果を入力する | UC-073 |

## 5. シミュレーター

| 相手側システム | ユースケース | 要求 | シミュレーターに必要な機能 |
|---|---|---|---|
| カードリーダー | UC-017 | FR-019 | 患者がカードを置く動作の代わりをする。架空の患者を一人選び、カードの情報を送る。読み取れない場合も再現できる |
| オンライン資格確認システム | UC-017 | FR-019 | マイナンバーカードまたは保険証の番号に応じて、有効、変更あり、無効を返す。応答しない場合も再現できる。今の状態を読める |
| HPKI 認証 | UC-036 | FR-056 | 医師の電子証明書の代わりをする。認証の成功と失敗、1 日後の失効を再現する |
| 電子処方箋管理サービス | UC-036 | FR-056 | 処方の登録、取消、再登録を行い、引換番号を返す。応答せず、登録と取消に失敗する場合も再現できる。今の状態を読める |
| 自動精算機 | UC-061 | FR-098 | 患者と金額を受け取り、支払結果を返す。応答しない場合も再現できる。今の状態と、支払いを待っている依頼を読める |
| オンライン請求システム | UC-069、UC-071、UC-072、UC-073 | FR-123、FR-125、FR-126、FR-127 | UKE を受理して検査結果を返す。理由を決めて差し戻すこともできる。返戻ファイルと、増減点連絡書などの通知ファイルを提供する |

バーコードスキャナーはキーボードと同じように文字を入力するので、シミュレーターは使わない。スキャナーがないときは、UC-049 の手入力を使う。

## 6. 技術スタックの対応

| 技術スタック | 内容 | 使いどころ | 関連するユースケース | 対応する非機能要求 |
|---|---|---|---|---|
| フロントエンド | React、TypeScript、Next.js | すべての画面 | すべて | NFR-021、NFR-028～033 |
| エディター | Yjs、ProseMirror | 診療録と入院記録の本文、下書き | UC-027、UC-028 | NFR-021 |
| BFF | GraphQL、TypeScript。Next.js と同じ Node.js 上で動かす | 画面とバックエンドの間のインターフェース | すべて | NFR-005、NFR-032、NFR-043 |
| バックエンド | Kotlin、Ktor、Koin、Exposed。三つのモジュールからなるモノリス。ユースケースの操作を GraphQL の query と mutation で提供する（graphql-kotlin-ktor-server）。ファイルの送受信だけは通常の HTTP | すべての業務ルール、シミュレーター | すべて | NFR-006、NFR-008、NFR-011、NFR-014、NFR-016、NFR-018～019、NFR-023～025、NFR-027、NFR-031、NFR-034～041 |
| ログイン認証 | Cognito | ログイン、招待、実施者の認証 | UC-002、UC-003、UC-049 | NFR-014～016 |
| 算定漏れの確認 | バックエンドの一つのルール | 外来と入院の会計 | UC-058、UC-064 | NFR-038 |
| AI | ChatGPT API | 音声からの記録とサマリーの下書き | UC-032、UC-033 | NFR-017～018 |
| データベース | PostgreSQL。自分でインストールし、キューと検索にも使う。表の作成と変更は Flyway で行う | すべてのデータ。毎日の取り込みと一括処理。医薬品、病名、患者の検索 | UC-064、UC-066、UC-069 | NFR-007～009、NFR-011、NFR-019、NFR-025、NFR-034～037、NFR-039～040 |
| S3 | ファイル、WAL、操作ログ、リリース物の置き場所 ※ | 患者ファイル、UKE、審査支払機関のファイル | UC-015、UC-057、UC-069、UC-073 | NFR-002、NFR-004、NFR-019～020、NFR-045 |
| バックアップ | 独立した EBS に毎日 1 回フルバックアップを取り、3 日間残す。WAL は 5 分ごとに S3 へアーカイブし、3 日間残す | データベース | すべて | NFR-002～004 |
| アプリサーバー | EC2（t4g）：Node.js、JVM、PostgreSQL。systemd で起動し、Docker は使わない | アプリのすべて | すべて | NFR-001、NFR-009～010、NFR-026～027、NFR-046 |
| 監視サーバー | EC2（t4g）：OpenTelemetry、Tempo、Prometheus、Grafana | アプリサーバーの監視 | すべて | NFR-005～006、NFR-010、NFR-022、NFR-026、NFR-046 |
| 入口 | CloudFront、IPv6 | すべてのアクセス | すべて | NFR-012～013 |
| IaC | Terraform | EC2 2 台、S3、Cognito、CloudFront | すべて | NFR-003、NFR-020 |
| CI/CD | GitHub Actions → OIDC → SSM。EC2 のスクリプトが S3 から取得する | テストとリリース | すべて | NFR-001、NFR-023～024、NFR-033、NFR-042～045 |
