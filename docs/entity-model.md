# Henry エンティティモデル（Entity Model）v1.0

> 形式：AI Unified Process（AIUP）の Entity Model。関係図には関係だけを描き、属性は下の表に書く。型は Long、String、Integer、Decimal、Boolean、Date、DateTime だけを使う。

**読み方**

- 領域と順番は、要求カタログとユースケースと同じである。
- 印のないエンティティと属性は、Henry の記事、講演資料、またはヘルプセンターの画面説明に出てくる。※ が付いたものは補足であり、標準仕様 1.0 版の別添資料、または現行の点数表、告示、通知に基づく。
- 英語の属性名、データ型、長さ、主キーと外部キー、関係の描き方、一部の英語のエンティティ名はすべて ※ であり、行ごとには印を付けない。Henry はデータベースの定義を公開していない。
- 「ドメイン図の XXX」と書かれたエンティティの名前は、Henry が公開した講演資料にある[エンティティ関係図](https://speakerdeck.com/agatan/cognitive-load-busters)から取った。
- 「所管」は、カルテ、オーダー、レセコンの三つのモジュールのうち、どれがその表を管理するかを示す ※。原則として最初に使うモジュールに置き、後ろのモジュールは読み取れる。外部キーは後ろのモジュールから前のモジュールへだけ向ける（C-002）。
- 業務用語と状態の名前は、画面と照らし合わせやすいように Henry の表記に合わせる。
- 「（自賠責）」と書いた属性は、交通事故の診療費のために足した。指しているエンティティは[自賠責 補足文書](kurasecon-medi-jibaiseki-v1.0.md)にある ※。

## Modules

| 領域 | エンティティ数 | 内容 |
|---|---|---|
| 医療機関・アカウント | 5 | 医療機関、病棟、病室、職員、権限 |
| 国のマスター・算定ルール | 27 | 点数・医薬品・病名などのマスター、算定ルール、一緒に取れない項目などの表、上限額、特別の料金がかかる薬、公費制度、DPC |
| 院内マスター | 20 | 診療科、来院目的、採用薬、検査項目、食事の項目、撮影の装置、オーダーセット、定期処方 |
| 患者・受付 | 6 | 患者、ファイル、受付、アレルギーと感染症 |
| 保険・資格 | 12 | 資格確認、医療保険、労災、公費、限度額、減免、保険組合せ |
| 入退院 | 6 | 過去の入院、入院、移動、他院受診 |
| 電子カルテ | 19 | 記録、傷病名、数値と評価、看護計画、AI の下書き |
| オーダー | 16 | 処方、注射、検査、照射、リハビリ、食事、会計依頼、輸血 |
| 実施・部門 | 6 | タスク、ラベル、投与の実施、部門の受付、検体検査の結果、リハビリの実施 |
| 施設基準 | 6 | 勤務、看護配置、看護必要度、毎月の実績、届出 |
| 外来会計 | 14 | 同意書、自動取り込み、算定単位、請求、特別の料金、領収 |
| 入院会計 | 8 | DPC の分類、コストカレンダー、毎月の自己負担、一括請求 |
| レセプト・請求 | 12 | レセプト、UKE、返戻、労災、審査支払機関の通知 |
| 合計 | 157 | － |

自賠責の 17 のエンティティは、この表に含めず、[自賠責 補足文書](kurasecon-medi-jibaiseki-v1.0.md)の 6 章にまとめた ※。

算定ナビの 5 つのエンティティは、この表に含めず、[算定ナビ 補足文書](kurasecon-medi-santei-navi-v1.0.md)の 6 章にまとめた ※。

外国人患者の受入れの 10 のエンティティと、PATIENT に足した三つの属性は、この表に含めず、[外国人患者の受入れ 補足文書](kurasecon-medi-gaikokujin-v1.0.md)の 6 章にまとめた ※。

## エンティティ関係図

全体図が 1 枚と、領域ごとの図が 1 枚ずつある。片方の端が 2 本の縦線で、もう片方が鳥の足の形なら 1 対多である。鳥の足が縦線に変わっていれば 1 対 1 である。左の端に丸があるものは、なくてもよい。領域ごとの図では MEDICAL_INSTITUTION と STAFF への線を省略した。関係は属性の表を正とする。

### 全体図：診療から請求までの主な流れ

```mermaid
erDiagram
    direction LR
    PATIENT ||--o{ INSURANCE_COMBINATION : "patient_id"
    PATIENT ||--o{ SESSION : "patient_id"
    PATIENT ||--o{ HOSPITALIZATION : "patient_id"
    PATIENT ||--o{ CLINICAL_DOCUMENT : "patient_id"
    SESSION |o--o{ CLINICAL_DOCUMENT : "session_id"
    HOSPITALIZATION |o--o{ CLINICAL_DOCUMENT : "hospitalization_id"
    PATIENT ||--o{ PATIENT_DISEASE : "patient_id"
    INSURANCE_COMBINATION |o--o{ PATIENT_DISEASE : "insurance_combination_id"
    PATIENT ||--o{ ORDER : "patient_id"
    SESSION |o--o{ ORDER : "session_id"
    HOSPITALIZATION |o--o{ ORDER : "hospitalization_id"
    INSURANCE_COMBINATION |o--o{ ORDER : "insurance_combination_id"
    ORDER |o--o{ ORDER : "previous_order_id"
    ORDER ||--o{ TASK : "order_id"
    TASK ||--o{ ADMINISTRATION_RECORD : "task_id"
    SESSION ||--o| SESSION_ACCOUNTING : "session_id"
    HOSPITALIZATION ||--o{ COST_CALENDAR : "hospitalization_id"
    SESSION_ACCOUNTING |o--o{ CALCULATION_UNIT : "session_accounting_id"
    COST_CALENDAR |o--o{ CALCULATION_UNIT : "cost_calendar_id"
    INSURANCE_COMBINATION ||--o{ CALCULATION_UNIT : "insurance_combination_id"
    COST_INVOCATION |o--o{ CALCULATION_UNIT : "cost_invocation_id"
    CALCULATION_UNIT ||--o{ CALCULATION_ITEM : "calculation_unit_id"
    PATIENT ||--o{ INVOICE : "patient_id"
    SESSION_ACCOUNTING |o--o{ INVOICE : "session_accounting_id"
    COST_CALENDAR |o--o{ INVOICE : "cost_calendar_id"
    INVOICE ||--o{ PAYMENT : "invoice_id"
    PATIENT ||--o{ RECEIPT : "patient_id"
    INSURANCE_COMBINATION ||--o{ RECEIPT : "insurance_combination_id"
```

### 医療機関・アカウント

```mermaid
erDiagram
    direction LR
    MEDICAL_INSTITUTION ||--o{ WARD : "medical_institution_id"
    WARD ||--o{ ROOM : "ward_id"
    WARD ||--o| WARD_PLAN : "ward_id"
    WARD_PLAN ||--o{ WARD_PLAN_ITEM : "ward_plan_id"
    ROOM |o--o{ WARD_PLAN_ITEM : "room_id"
    STAFF ||--o{ WARD_PLAN : "saved_by"
    MEDICAL_INSTITUTION ||--o{ STAFF : "medical_institution_id"
    DEPARTMENT |o--o{ STAFF : "department_id"
    STAFF ||--o{ STAFF_PERMISSION : "staff_id"
```

### 国のマスター・算定ルール

```mermaid
erDiagram
    direction LR
    SCORE_TABLE_REVISION ||--o{ CALCULATION_RULE : "score_table_revision_id"
    MEDICAL_PROCEDURE_MASTER ||--o{ CALCULATION_RULE : "medical_procedure_master_id"
    SCORE_TABLE_REVISION ||--o{ PROCEDURE_EXCLUSION : "score_table_revision_id"
    SCORE_TABLE_REVISION ||--o{ PROCEDURE_BUNDLE : "score_table_revision_id"
    SCORE_TABLE_REVISION ||--o{ PROCEDURE_BUNDLE_MEMBER : "score_table_revision_id"
    SCORE_TABLE_REVISION ||--o{ PROCEDURE_COUNT_LIMIT : "score_table_revision_id"
    SCORE_TABLE_REVISION ||--o{ PROCEDURE_WARD_FEE : "score_table_revision_id"
    SCORE_TABLE_REVISION ||--o{ PROCEDURE_WARD_ADDITION : "score_table_revision_id"
    SCORE_TABLE_REVISION ||--o{ ORDER_COST_RULE : "score_table_revision_id"
    MEDICAL_PROCEDURE_MASTER ||--o{ ORDER_COST_RULE : "medical_procedure_master_id"
    MEDICAL_PROCEDURE_MASTER |o--o{ NURSING_NEED_ITEM : "medical_procedure_master_id"
    MEDICINE_MASTER |o--o{ NURSING_NEED_ITEM : "medicine_master_id"
    MEDICINE_MASTER ||--o{ OTC_SIMILAR_MEDICINE : "medicine_master_id"
    OTC_SIMILAR_MEDICINE ||--o{ OTC_EXEMPT_INDICATION : "otc_similar_medicine_id"
    DISEASE_MASTER |o--o{ OTC_EXEMPT_INDICATION : "disease_master_id"
    MEDICINE_MASTER ||--o{ LONG_LISTED_MEDICINE : "medicine_master_id"
    PUBLIC_SUBSIDY ||--o{ PUBLIC_SUBSIDY_BURDEN_RULE : "public_subsidy_id"
    DPC_CLASSIFICATION |o--o{ DPC_DEFINITION : "dpc_classification_id"
```

図に描いていないもの（省略した線しかない、または独立したマスター）：EQUIPMENT_MASTER、COMMENT_MASTER、FACILITY_CRITERION、COPAYMENT_LIMIT、MEAL_FEE、DPC_HOSPITAL_COEFFICIENT、CODING_CHECK_RULE。

### 院内マスター

```mermaid
erDiagram
    direction LR
    MEDICINE_MASTER ||--o{ FACILITY_MEDICINE : "medicine_master_id"
    LAB_TEST_MASTER |o--o{ LAB_TEST_MASTER : "parent_test_id"
    MEDICAL_PROCEDURE_MASTER |o--o{ LAB_TEST_MASTER : "medical_procedure_master_id"
    LAB_TEST_GROUP ||--o{ LAB_TEST_GROUP_MEMBER : "lab_test_group_id"
    LAB_TEST_MASTER ||--o{ LAB_TEST_GROUP_MEMBER : "lab_test_master_id"
    ORDER_SET_FOLDER |o--o{ ORDER_SET_FOLDER : "parent_folder_id"
    PATIENT |o--o{ ORDER_SET : "patient_id"
    ORDER_SET_FOLDER |o--o{ ORDER_SET : "order_set_folder_id"
    ORDER_SET ||--o{ ORDER_SET_ITEM : "order_set_id"
    REGULAR_PRESCRIPTION_SCHEDULE ||--o{ REGULAR_PRESCRIPTION_SCHEDULE_WARD : "regular_prescription_schedule_id"
    WARD ||--o{ REGULAR_PRESCRIPTION_SCHEDULE_WARD : "ward_id"
    REGULAR_PRESCRIPTION_SCHEDULE ||--o{ REGULAR_PRESCRIPTION_DATE : "regular_prescription_schedule_id"
```

図に描いていないもの（省略した線しかない、または独立したマスター）：DEPARTMENT、VISIT_PURPOSE、PAYMENT_METHOD、NON_INSURED_SERVICE、NURSING_PROBLEM、PATIENT_FILE_FOLDER、DOSAGE_USAGE、MEAL_ITEM、IMAGING_DEVICE、IMAGING_OPTION。

### 患者・受付

```mermaid
erDiagram
    direction LR
    PATIENT ||--o{ PATIENT_FILE : "patient_id"
    PATIENT_FILE_FOLDER |o--o{ PATIENT_FILE : "patient_file_folder_id"
    PATIENT ||--o{ SESSION : "patient_id"
    VISIT_PURPOSE ||--o{ SESSION : "visit_purpose_id"
    PATIENT ||--o{ PATIENT_ALLERGY : "patient_id"
    PATIENT ||--o{ PATIENT_ALLERGY_CONFIRMATION : "patient_id"
    PATIENT ||--o{ PATIENT_INFECTION : "patient_id"
```

### 保険・資格

```mermaid
erDiagram
    direction LR
    PATIENT |o--o{ QUALIFICATION_CHECK : "patient_id"
    PATIENT ||--o{ INSURANCE_CONFIRMATION : "patient_id"
    PATIENT ||--o{ QUALIFICATION_DECLARATION : "patient_id"
    PATIENT_HEALTH_INSURANCE |o--o{ QUALIFICATION_DECLARATION : "claim_insurance_id"
    PATIENT ||--o{ PATIENT_HEALTH_INSURANCE : "patient_id"
    PATIENT ||--o{ PATIENT_ACCIDENT_INSURANCE : "patient_id"
    PATIENT ||--o{ PATIENT_PUBLIC_SUBSIDY : "patient_id"
    PUBLIC_SUBSIDY ||--o{ PATIENT_PUBLIC_SUBSIDY : "public_subsidy_id"
    PATIENT_PUBLIC_SUBSIDY ||--o{ OTHER_INSTITUTION_PAYMENT : "patient_public_subsidy_id"
    PATIENT ||--o{ INSURANCE_COMBINATION : "patient_id"
    PATIENT_HEALTH_INSURANCE |o--o{ INSURANCE_COMBINATION : "patient_health_insurance_id"
    PATIENT_ACCIDENT_INSURANCE |o--o{ INSURANCE_COMBINATION : "patient_accident_insurance_id"
    INSURANCE_COMBINATION ||--o{ INSURANCE_COMBINATION_SUBSIDY : "insurance_combination_id"
    PATIENT_PUBLIC_SUBSIDY ||--o{ INSURANCE_COMBINATION_SUBSIDY : "patient_public_subsidy_id"
    PATIENT ||--o{ PATIENT_CEILING_AMOUNT_APPLICATION : "patient_id"
    PATIENT ||--o{ PATIENT_BURDEN_EXEMPTION : "patient_id"
    PATIENT ||--o{ PATIENT_CARE_INSURANCE : "patient_id"
```

### 入退院

```mermaid
erDiagram
    direction LR
    PATIENT ||--o{ PRIOR_HOSPITALIZATION : "patient_id"
    PATIENT ||--o{ HOSPITALIZATION : "patient_id"
    HOSPITALIZATION ||--o{ HOSPITALIZATION_LOCATION : "hospitalization_id"
    WARD ||--o{ HOSPITALIZATION_LOCATION : "ward_id"
    ROOM |o--o{ HOSPITALIZATION_LOCATION : "room_id"
    HOSPITALIZATION ||--o{ HOSPITALIZATION_DEPARTMENT : "hospitalization_id"
    DEPARTMENT ||--o{ HOSPITALIZATION_DEPARTMENT : "department_id"
    HOSPITALIZATION ||--o{ HOSPITALIZATION_INSURANCE : "hospitalization_id"
    INSURANCE_COMBINATION ||--o{ HOSPITALIZATION_INSURANCE : "insurance_combination_id"
    HOSPITALIZATION ||--o{ OUTSIDE_VISIT : "hospitalization_id"
```

### 電子カルテ

```mermaid
erDiagram
    direction LR
    CLINICAL_DOCUMENT_TYPE ||--o{ RECORD_TEMPLATE : "clinical_document_type_id"
    PATIENT ||--o{ CLINICAL_DOCUMENT : "patient_id"
    CLINICAL_DOCUMENT_TYPE ||--o{ CLINICAL_DOCUMENT : "clinical_document_type_id"
    SESSION |o--o{ CLINICAL_DOCUMENT : "session_id"
    HOSPITALIZATION |o--o{ CLINICAL_DOCUMENT : "hospitalization_id"
    CLINICAL_DOCUMENT ||--o{ CLINICAL_DOCUMENT_REVISION : "clinical_document_id"
    PATIENT ||--o{ PATIENT_DISEASE : "patient_id"
    DISEASE_MASTER ||--o{ PATIENT_DISEASE : "disease_master_id"
    INSURANCE_COMBINATION |o--o{ PATIENT_DISEASE : "insurance_combination_id"
    PATIENT_DISEASE ||--o{ PATIENT_DISEASE_MODIFIER : "patient_disease_id"
    PATIENT ||--o{ CONFIRMATION_REQUEST : "patient_id"
    CLINICAL_DOCUMENT |o--o{ CONFIRMATION_REQUEST : "clinical_document_id"
    PATIENT_DISEASE |o--o{ CONFIRMATION_REQUEST : "patient_disease_id"
    MEASUREMENT_CATEGORY ||--o{ MEASUREMENT_ITEM : "measurement_category_id"
    MEASUREMENT_ITEM ||--o{ MEASUREMENT_ITEM_OPTION : "measurement_item_id"
    MEASUREMENT_ITEM ||--o{ NORMAL_RANGE : "measurement_item_id"
    PATIENT ||--o{ PATIENT_MEASUREMENT_ITEM_VISIBILITY : "patient_id"
    MEASUREMENT_ITEM ||--o{ PATIENT_MEASUREMENT_ITEM_VISIBILITY : "measurement_item_id"
    PATIENT ||--o{ MEASUREMENT_RECORD : "patient_id"
    MEASUREMENT_CATEGORY ||--o{ MEASUREMENT_RECORD : "measurement_category_id"
    MEASUREMENT_RECORD ||--o{ MEASUREMENT_VALUE : "measurement_record_id"
    MEASUREMENT_RECORD ||--o{ MEASUREMENT_RECORD_REVISION : "measurement_record_id"
    MEASUREMENT_ITEM ||--o{ MEASUREMENT_VALUE : "measurement_item_id"
    HOSPITALIZATION ||--o{ HOSPITALIZATION_MEDICAL_CATEGORY : "hospitalization_id"
    PATIENT ||--o{ NURSING_PLAN : "patient_id"
    NURSING_PROBLEM ||--o{ NURSING_PLAN : "nursing_problem_id"
    PATIENT ||--o{ AI_DRAFT : "patient_id"
    CLINICAL_DOCUMENT |o--o{ AI_DRAFT : "clinical_document_id"
```

図に描いていないもの（省略した線しかない、または独立したマスター）：EDIT_LOCK。

### オーダー

```mermaid
erDiagram
    direction LR
    PATIENT ||--o{ ORDER : "patient_id"
    SESSION |o--o{ ORDER : "session_id"
    HOSPITALIZATION |o--o{ ORDER : "hospitalization_id"
    INSURANCE_COMBINATION |o--o{ ORDER : "insurance_combination_id"
    ORDER |o--o{ ORDER : "previous_order_id"
    ORDER ||--o{ ORDER_STATUS_HISTORY : "order_id"
    ORDER ||--o{ ORDER_RP : "order_id"
    DOSAGE_USAGE |o--o{ ORDER_RP : "dosage_usage_id"
    ORDER_RP ||--o{ ORDER_RP_TIMING : "order_rp_id"
    ORDER_RP ||--o{ ORDER_RP_ITEM : "order_rp_id"
    FACILITY_MEDICINE |o--o{ ORDER_RP_ITEM : "facility_medicine_id"
    EQUIPMENT_MASTER |o--o{ ORDER_RP_ITEM : "equipment_master_id"
    ORDER_RP_ITEM ||--o{ OTC_SIMILAR_JUDGEMENT : "order_rp_item_id"
    PATIENT ||--o{ PATIENT_PREGNANCY_ANSWER : "patient_id"
    ORDER ||--o{ ELECTRONIC_PRESCRIPTION : "order_id"
    ORDER ||--o{ LAB_TEST_ORDER_ITEM : "order_id"
    LAB_TEST_MASTER ||--o{ LAB_TEST_ORDER_ITEM : "lab_test_master_id"
    ORDER ||--o{ PHYSIOLOGICAL_ORDER_ITEM : "order_id"
    MEDICAL_PROCEDURE_MASTER ||--o{ PHYSIOLOGICAL_ORDER_ITEM : "medical_procedure_master_id"
    ORDER ||--o| IMAGING_ORDER_DETAIL : "order_id"
    IMAGING_DEVICE |o--o{ IMAGING_ORDER_DETAIL : "imaging_device_id"
    IMAGING_OPTION |o--o{ IMAGING_ORDER_DETAIL : "body_part_option_id"
    FACILITY_MEDICINE |o--o{ IMAGING_ORDER_DETAIL : "contrast_medicine_id"
    ORDER ||--o| REHABILITATION_ORDER_DETAIL : "order_id"
    ORDER ||--o{ REHABILITATION_ACUTE_PERIOD : "order_id"
    PATIENT_DISEASE ||--o{ REHABILITATION_ORDER_DETAIL : "patient_disease_id"
    ORDER ||--o| MEAL_ORDER_DETAIL : "order_id"
    MEAL_ITEM |o--o{ MEAL_ORDER_DETAIL : "diet_item_id"
    ORDER ||--o{ ACCOUNTING_REQUEST_ITEM : "order_id"
    ORDER ||--o{ ACCOUNTING_REQUEST_CHOICE : "order_id"
    MEDICAL_PROCEDURE_MASTER |o--o{ ACCOUNTING_REQUEST_ITEM : "medical_procedure_master_id"
    FACILITY_MEDICINE |o--o{ ACCOUNTING_REQUEST_ITEM : "facility_medicine_id"
    EQUIPMENT_MASTER |o--o{ ACCOUNTING_REQUEST_ITEM : "equipment_master_id"
    NON_INSURED_SERVICE |o--o{ ACCOUNTING_REQUEST_ITEM : "non_insured_service_id"
    ORDER ||--o| TRANSFUSION_ORDER_DETAIL : "order_id"
    FACILITY_MEDICINE |o--o{ TRANSFUSION_ORDER_DETAIL : "facility_medicine_id"
    PATIENT_FILE |o--o{ TRANSFUSION_ORDER_DETAIL : "consent_file_id"
```

### 実施・部門

```mermaid
erDiagram
    direction LR
    ORDER ||--o{ TASK : "order_id"
    ORDER_RP |o--o{ TASK : "order_rp_id"
    PATIENT ||--o{ BARCODE_LABEL : "patient_id"
    TASK |o--o{ BARCODE_LABEL : "task_id"
    TASK ||--o{ ADMINISTRATION_RECORD : "task_id"
    ORDER ||--o{ DEPARTMENT_RECEPTION : "order_id"
    LAB_TEST_ORDER_ITEM ||--o{ LAB_TEST_RESULT : "lab_test_order_item_id"
    LAB_TEST_MASTER ||--o{ LAB_TEST_RESULT : "lab_test_master_id"
    ORDER |o--o{ REHABILITATION_RECORD : "order_id"
    PATIENT ||--o{ REHABILITATION_RECORD : "patient_id"
    MEDICAL_PROCEDURE_MASTER |o--o{ REHABILITATION_RECORD : "medical_procedure_master_id"
```

### 施設基準

```mermaid
erDiagram
    direction LR
    WARD ||--o{ NURSING_SHIFT_RECORD : "ward_id"
    WARD ||--o{ WARD_STAFFING_REPORT : "ward_id"
    HOSPITALIZATION ||--o{ NURSING_NEED_ASSESSMENT : "hospitalization_id"
    FACILITY_CRITERION ||--o{ FACILITY_CRITERION_RESULT : "facility_criterion_id"
    WARD |o--o{ FACILITY_CRITERION_RESULT : "ward_id"
    WARD |o--o{ FACILITY_STANDARD : "ward_id"
    FACILITY_STANDARD |o--o{ FACILITY_TASK : "facility_standard_id"
```

### 外来会計

```mermaid
erDiagram
    direction LR
    PATIENT ||--o{ UNINSURED_CONSENT : "patient_id"
    NON_INSURED_SERVICE ||--o{ UNINSURED_CONSENT : "non_insured_service_id"
    HOSPITALIZATION |o--o{ UNINSURED_CONSENT : "hospitalization_id"
    PATIENT_FILE |o--o{ UNINSURED_CONSENT : "consent_file_id"
    PATIENT ||--o{ COST_SYNC_REQUEST : "patient_id"
    COST_SYNC_REQUEST ||--o{ COST_INVOCATION : "cost_sync_request_id"
    COST_INVOCATION ||--o{ COST_SYNC_CONFLICT : "cost_invocation_id"
    SESSION ||--o| SESSION_ACCOUNTING : "session_id"
    SESSION_ACCOUNTING |o--o{ CALCULATION_UNIT : "session_accounting_id"
    COST_CALENDAR |o--o{ CALCULATION_UNIT : "cost_calendar_id"
    INSURANCE_COMBINATION ||--o{ CALCULATION_UNIT : "insurance_combination_id"
    DEPARTMENT |o--o{ CALCULATION_UNIT : "department_id"
    COST_INVOCATION |o--o{ CALCULATION_UNIT : "cost_invocation_id"
    CALCULATION_UNIT ||--o{ CALCULATION_ITEM : "calculation_unit_id"
    MEDICAL_PROCEDURE_MASTER |o--o{ CALCULATION_ITEM : "medical_procedure_master_id"
    MEDICINE_MASTER |o--o{ CALCULATION_ITEM : "medicine_master_id"
    EQUIPMENT_MASTER |o--o{ CALCULATION_ITEM : "equipment_master_id"
    COMMENT_MASTER |o--o{ CALCULATION_ITEM : "comment_master_id"
    NON_INSURED_SERVICE |o--o{ CALCULATION_ITEM : "non_insured_service_id"
    MEAL_FEE |o--o{ CALCULATION_ITEM : "meal_fee_id"
    SESSION_ACCOUNTING |o--o{ ACCOUNTING_PROBLEM_REPORT : "session_accounting_id"
    COST_CALENDAR |o--o{ ACCOUNTING_PROBLEM_REPORT : "cost_calendar_id"
    SESSION_ACCOUNTING |o--o{ ACCOUNTING_REVISION : "session_accounting_id"
    COST_CALENDAR |o--o{ ACCOUNTING_REVISION : "cost_calendar_id"
    PATIENT ||--o{ CALCULATION_HISTORY : "patient_id"
    MEDICAL_PROCEDURE_MASTER ||--o{ CALCULATION_HISTORY : "medical_procedure_master_id"
    PATIENT ||--o{ INVOICE : "patient_id"
    SESSION_ACCOUNTING |o--o{ INVOICE : "session_accounting_id"
    COST_CALENDAR |o--o{ INVOICE : "cost_calendar_id"
    INVOICE ||--o{ PARTIAL_UNINSURED_CHARGE : "invoice_id"
    PATIENT ||--o{ BATCH_SETTLEMENT : "patient_id"
    INVOICE ||--o{ PAYMENT : "invoice_id"
    PAYMENT_METHOD |o--o{ PAYMENT : "payment_method_id"
    BATCH_SETTLEMENT |o--o{ PAYMENT : "batch_settlement_id"
```

### 入院会計

```mermaid
erDiagram
    direction LR
    HOSPITALIZATION ||--o{ DPC_CODING : "hospitalization_id"
    DPC_CLASSIFICATION |o--o{ DPC_CODING : "dpc_classification_id"
    DPC_CODING ||--o{ DPC_MONTHLY_AMOUNT : "dpc_coding_id"
    HOSPITALIZATION ||--o{ COST_CALENDAR : "hospitalization_id"
    COST_SYNC_REQUEST ||--o{ COST_SYNC_JOB_ENTRY : "cost_sync_request_id"
    CALCULATION_UNIT ||--o{ CALCULATION_DAILY_COUNT : "calculation_unit_id"
    COST_CALENDAR ||--o{ MONTHLY_BURDEN_AMOUNT : "cost_calendar_id"
    INSURANCE_COMBINATION ||--o{ MONTHLY_BURDEN_AMOUNT : "insurance_combination_id"
    PAYMENT_METHOD |o--o{ INVOICE_BATCH : "payment_method_id"
    INVOICE_BATCH ||--o{ INVOICE_BATCH_ITEM : "invoice_batch_id"
    COST_CALENDAR ||--o{ INVOICE_BATCH_ITEM : "cost_calendar_id"
```

### レセプト・請求

```mermaid
erDiagram
    direction LR
    PATIENT ||--o{ RECEIPT : "patient_id"
    INSURANCE_COMBINATION ||--o{ RECEIPT : "insurance_combination_id"
    PATIENT ||--o{ RECEIPT_REMARKS_COLUMN : "patient_id"
    COMMENT_MASTER |o--o{ RECEIPT_REMARKS_COLUMN : "comment_master_id"
    INSURANCE_COMBINATION |o--o{ RECEIPT_REMARKS_COLUMN : "insurance_combination_id"
    PATIENT ||--o{ SYMPTOM_DESCRIPTION : "patient_id"
    INSURANCE_COMBINATION |o--o{ SYMPTOM_DESCRIPTION : "insurance_combination_id"
    PATIENT ||--o{ RECEIPT_SPECIAL_NOTE : "patient_id"
    UKE_FILE |o--o{ RECEIPT : "uke_file_id"
    UKE_FILE ||--o{ UKE_GENERATION_ERROR : "uke_file_id"
    PATIENT |o--o{ UKE_GENERATION_ERROR : "patient_id"
    RETURN_FILE ||--o{ RETURN_REASON : "return_file_id"
    RECEIPT |o--o{ RETURN_REASON : "receipt_id"
    PATIENT_ACCIDENT_INSURANCE ||--o{ ACCIDENT_INSURANCE_MONTH : "patient_accident_insurance_id"
    REVIEW_NOTICE ||--o{ REVIEW_ADJUSTMENT : "review_notice_id"
    RECEIPT |o--o{ REVIEW_ADJUSTMENT : "receipt_id"
    MEDICAL_PROCEDURE_MASTER |o--o{ REVIEW_ADJUSTMENT : "medical_procedure_master_id"
    RECEIPT ||--o{ REASSESSMENT_REQUEST : "receipt_id"
```

## エンティティ：医療機関・アカウント

### MEDICAL_INSTITUTION

医療機関そのもの。テナントの単位でもある（医療機関、施設ID）。

所管：カルテ。書き込み：UC-001。読み取り：UC-002、UC-008、UC-010、UC-014、UC-049、UC-072。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| institution_code | 医療機関番号 | String | 10 | Not Null, Unique |
| name | 医療機関名 | String | 200 | Not Null |
| address | 住所 | String | 300 | Not Null |
| phone_number | 電話番号 | String | 20 | Not Null, Format: Phone |
| accident_insurance_code | 労災保険指定機関番号 | String | 20 | Optional |
| is_tax_exempt | 非課税の医療機関かどうか（労災の単価が異なる） | Boolean | 1 | Not Null |
| tax_exempt_from | 非課税の適用開始日 | Date | - | Optional |
| administrator_name | 医療機関の責任者 | String | 100 | Optional |
| is_refill_enabled | リフィル処方を使うか ※ | Boolean | 1 | Not Null |
| overdue_after_minutes | 予定時刻から何分過ぎたら、予定超過の印を付けるか（BR-126） ※ | Integer | 10 | Optional, Min: 0, Max: 1440 |
| annual_ambulance_count | 直近 1 年間の救急搬送の受入件数。入院しなかった場合を含む。看護必要度の指数に使う（BR-139） ※ | Integer | 10 | Optional, Min: 0, Max: 999999 |
| outpatient_documents | 外来の会計で最初に印刷する帳票。読点で区切る（UC-061） ※ | String | 200 | Not Null |
| skips_zero_invoice | 0 円の入院の請求書を印刷しないか（BR-191） ※ | Boolean | 1 | Not Null |

### WARD

病棟。

所管：カルテ。書き込み：UC-001。読み取り：UC-001、UC-013、UC-014、UC-023、UC-024、UC-026、UC-030、UC-053、UC-054、UC-077。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 病棟名 | String | 100 | Not Null |
| is_community_care | 地域包括ケアの対象かどうか | Boolean | 1 | Not Null |
| ward_type | 病棟の種別 | String | 50 | Not Null, Values: 一般, 療養, 地域包括ケア, 回復期リハ, 障害者施設等, 緩和ケア, 精神, その他 |
| is_dpc | DPC の対象病棟かどうか ※ | Boolean | 1 | Not Null |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |
| first_version_id | 最初の版の番号。最初の版では空。同じ病棟の版をまとめる（BR-277） ※ | Long | 19 | Optional, Foreign Key (WARD.id) |

### ROOM

病室。

所管：カルテ。書き込み：UC-001、UC-077。読み取り：UC-014、UC-023、UC-024、UC-057、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| ward_id | 病棟 | Long | 19 | Not Null, Foreign Key (WARD.id) |
| name | 病室名 | String | 50 | Not Null |
| bed_count | 病床数 | Integer | 10 | Not Null, Min: 1, Max: 99 |
| area_per_bed | 一人あたりの面積（㎡）。差額ベッドにできるかの判定に使う（BR-146） ※ | Decimal | 5,2 | Optional, Min: 0, Max: 999 |
| room_charge | 室料差額（税抜） | Decimal | 10,2 | Optional, Min: 0, Max: 99999999 |
| memo | 病室の備考 | String | 500 | Optional |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |
| first_version_id | 最初の版の番号。最初の版では空。同じ病室の版をまとめる（BR-277） ※ | Long | 19 | Optional, Foreign Key (ROOM.id) |

### WARD_PLAN ※

病棟の配置図。見やすさのためのもので、入院や病床の計算には使わない（BR-541）。

所管：カルテ。書き込み：UC-001。読み取り：UC-001。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| ward_id | 病棟の最初の版（BR-277） | Long | 19 | Not Null, Unique, Foreign Key (WARD.id) |
| column_count | 横の升目の数 | Integer | 10 | Not Null, Min: 4, Max: 40 |
| row_count | 縦の升目の数 | Integer | 10 | Not Null, Min: 4, Max: 40 |
| is_used | 使っているか。自動の並びに戻すと false になる | Boolean | 1 | Not Null |
| version | 版の番号。保存と、自動の並びに戻すたびに 1 増える（BR-543） | Integer | 10 | Not Null, Min: 1 |
| saved_at | 保存した日時 | DateTime | - | Not Null |
| saved_by | 保存した職員 | Long | 19 | Not Null, Foreign Key (STAFF.id) |

### WARD_PLAN_ITEM ※

配置図に置いたもの。左上の升目を 0, 0 とする。

所管：カルテ。書き込み：UC-001。読み取り：UC-001。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| ward_plan_id | 配置図 | Long | 19 | Not Null, Foreign Key (WARD_PLAN.id) |
| kind | 種類 | String | 20 | Not Null, Values: 病室, ナースステーション, その他 |
| room_id | 病室の最初の版（BR-277）。「病室」のときだけ入る | Long | 19 | Optional, Foreign Key (ROOM.id) |
| label | 名前。「その他」では必要 | String | 20 | Optional |
| x | 左の端の升目 | Integer | 10 | Not Null, Min: 0, Max: 39 |
| y | 上の端の升目 | Integer | 10 | Not Null, Min: 0, Max: 39 |
| width | 横の升目の数 | Integer | 10 | Not Null, Min: 1, Max: 40 |
| height | 縦の升目の数 | Integer | 10 | Not Null, Min: 1, Max: 40 |

### STAFF

このシステムを使う職員（ユーザー）。

所管：カルテ。書き込み：UC-002、UC-036、UC-049。読み取り：UC-003、UC-014、UC-016、UC-034、UC-046、UC-049、UC-050、UC-053、UC-073、UC-074、UC-075、UC-076、UC-077。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| department_id | 医師が所属する診療科 | Long | 19 | Optional, Foreign Key (DEPARTMENT.id) |
| name | 氏名 | String | 100 | Not Null |
| kana | 読み | String | 100 | Optional |
| email | ログイン用のメールアドレス | String | 254 | Not Null, Format: Email |
| role | ロール | String | 20 | Not Null, Values: 医師, 職員 |
| occupation | 職種（29 種類、BR-005） | String | 50 | Optional, Values: 医師, 歯科医師, 看護師, 准看護師, 助産師, 保健師, 看護助手, 薬剤師, 理学療法士, 作業療法士, 言語聴覚士, 視能訓練士, 診療放射線技師, 臨床検査技師, 臨床工学技士, 救急救命士, 管理栄養士, 栄養士, 公認心理師・臨床心理士, 精神保健福祉士, 社会福祉士, 介護福祉士, 歯科衛生士, 医療事務, 医師事務作業補助者, 診療情報管理士, 一般事務, システム管理者, その他 |
| narcotic_license_number | 麻薬施用者免許番号 | String | 20 | Optional |
| hpki_verified_at | 直近の HPKI 認証の日時。1 日有効 ※ | DateTime | - | Optional |
| performer_verified_at | 直近に、実施者としてパスワードを確かめた日時。5 分有効（NFR-016） ※ | DateTime | - | Optional |
| joined_on | 入職日 | Date | - | Optional |
| retired_on | 退職日 | Date | - | Optional |

#### Constraints

- 入職日の前と退職日の後はログインできない
- 医師・歯科医師とその他の職種の間では変更できない
- パスワードと第二の要素は認証サービスが保存し、ここには保存しない ※
- 同じ医療機関の中でメールアドレスは重複せず、変更もできない。同じ人が複数の医療機関で働くときは、医療機関ごとに 1 件とする

### STAFF_PERMISSION

個人ごとに付与する権限。

所管：カルテ。書き込み：UC-002。読み取り：UC-003、UC-013。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| staff_id | 職員 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| permission | 権限 | String | 50 | Not Null, Values: 職員の招待, 定期処方締切の設定, マスター編集 |
| granted_by | 権限を付与した人 | Long | 19 | Not Null, Foreign Key (STAFF.id) |

#### Constraints

- 同じ職員の同じ権限は 1 件だけとする

## エンティティ：国のマスター・算定ルール

### SCORE_TABLE_REVISION

点数表の一つの版。2 年に 1 度の改定、または年の途中の改正。

所管：レセコン。書き込み：UC-004、UC-009。読み取り：UC-005、UC-012、UC-058、UC-064、UC-065。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| name | 名称（例：「令和8年6月改定」） | String | 100 | Not Null |
| effective_from | 施行日 | Date | - | Not Null |
| status | 状態 ※ | String | 10 | Not Null, Values: 準備中, 確定 |
| confirmed_at | 確定した日時 ※ | DateTime | - | Optional |
| has_relations | 一緒に取れない項目、含まれる項目、回数、入院料の加算の表を持つか（BR-505、BR-512） ※ | Boolean | 1 | Not Null |

#### Constraints

- 「確定」の版だけを計算に使う ※
- PROCEDURE_EXCLUSION など六つの表を持たない版は、それより前の版の表を使う ※
- 同じ施行日に複数の版があるときは、最後に確定したものを使う ※

### MEDICAL_PROCEDURE_MASTER

診療行為マスター（厚生労働省、支払基金）。

所管：オーダー。書き込み：UC-004。読み取り：UC-005、UC-009、UC-011、UC-012、UC-039、UC-043、UC-058、UC-059、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| code | 診療行為コード | String | 9 | Not Null |
| name | 名称 | String | 300 | Not Null |
| points | 点数、金額、または割合 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| point_type | 点数の意味。「手入力」は、購入した価格などから求めるので、職員が数量に点数を入れる（BR-511） | String | 20 | Not Null, Values: 点数, 金額, 割合加算, 割合減算, 減点, 手入力 |
| category_code | 診療識別 | String | 3 | Not Null |
| valid_from | 開始日 | Date | - | Not Null |
| valid_to | 廃止日 | Date | - | Optional |
| section_code | 点数表の区分番号（K○○○ など）。DPC の定義表と照らし合わせる ※ | String | 20 | Optional |
| is_dpc_bundled | DPC の点数に含まれるか（国のマスターの DPC 適用区分。0 は含まれ、1 は出来高）。空なら、診療識別で見分ける ※ | Boolean | 1 | Optional |
| item_number | 区分番号の中の項目の番号（「K046 1」の 1）。手術の種類を、DPC の定義表と照らし合わせる（国のマスターの項番 94） ※ | String | 20 | Optional |
| choice_condition | 同じ区分の中で、この項目を選ぶ条件（BR-527）。「面積>=100; 面積<=499.99」「部位=上腕\|前腕」のように書く ※ | String | 500 | Optional |
| rate_sections | 割合の加算と減算を掛ける相手。「,」で並べる。「E200」は区分、「K000～K617-6」は区分の続き、「K633/4」は区分の中の番号、「-E201」は除くもの、「-注」は注の加算を除くこと。空なら、その項目と同じ区分に掛ける（BR-529） ※ | String | 1000 | Optional |
| step_from | きざみ値の下限値。数量で点数が変わる行為だけに入る（国のマスターの項番 31） ※ | Integer | 10 | Optional, Min: 0, Max: 99999999 |
| step_to | きざみ値の上限値（項番 32） ※ | Integer | 10 | Optional, Min: 0, Max: 99999999 |
| step_size | きざみ値（項番 33） ※ | Integer | 10 | Optional, Min: 1, Max: 99999999 |
| step_points | きざみ点数（項番 34） ※ | Decimal | 10,2 | Optional, Min: 0, Max: 99999999 |
| kana | 名称の読み。名前の読みで探すため ※ | String | 500 | Optional |
| item_kind | 項目の種類。「まとめ」は、検査の数でまとめて算定する項目。元になる項目のない加算を見つけるため（BR-510） ※ | String | 10 | Optional, Values: 基本, 加算, 通則加算, まとめ |
| setting | 入院か外来の一方でだけ算定できるとき、そのほう（BR-509） ※ | String | 2 | Optional, Values: 入院, 外来 |
| facility_kind | 病院か診療所の一方でだけ算定できるとき、そのほう（BR-509） ※ | String | 3 | Optional, Values: 病院, 診療所 |
| age_from | 年齢の下限（この年齢から）。「6歳」「生後28日」「6歳の翌月」「就学」のように書く（BR-509） ※ | String | 10 | Optional |
| age_to | 年齢の上限（この年齢になる前の日まで）。書き方は下限と同じ ※ | String | 10 | Optional |
| blocks_outpatient_management | 行うと、外来管理加算を算定できないか。算定ルールの「外来管理加算」に使う ※ | Boolean | 1 | Optional |
| judgment_group | 検体検査判断料の種類。算定ルールの「判断料」に使う ※ | String | 30 | Optional |
| test_group | 項目の数でまとめて算定する検査のグループ。「まとめ」の項目は、同じグループの検査を含む（BR-497） ※ | String | 20 | Optional |
| needs_notification | 施設基準の届出が要るか（BR-509） ※ | Boolean | 1 | Optional |
| search_text | 探すための文字。名前と読みを、全角と半角などを区別しない形にしたもの。データベースが作る（BR-513） ※ | String | - | Optional |
| facility_criterion | 要る施設基準の略称。「\|」で区切ったどれか一つ（BR-509） ※ | String | 100 | Optional |

#### Constraints

- 同じコードの有効期間は重ならない
- 同じコード・同じ変更日のデータは重複しない
- きざみの四つの値は、すべて入っているか、すべて空かのどちらかとする。計算の方法は `docs/score-references.md` の第 2 節とする ※
- kana から後の列は、分からなければ空にする。空の条件は調べない ※

### MEDICINE_MASTER

医薬品マスター（薬価基準）。

所管：オーダー。書き込み：UC-004。読み取り：UC-005、UC-006、UC-009、UC-010、UC-012、UC-034、UC-058。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| code | 医薬品コード | String | 9 | Not Null |
| name | 名称 | String | 300 | Not Null |
| unit | 単位 | String | 20 | Not Null |
| price | 薬価 | Decimal | 12,2 | Not Null, Min: 0, Max: 9999999999 |
| dosage_form | 剤形 | String | 10 | Not Null, Values: 内用, 外用, 注射, 歯科 |
| is_narcotic | 麻薬かどうか | Boolean | 1 | Not Null |
| is_original_with_generic | 後発品のある先発品かどうか | Boolean | 1 | Not Null |
| max_days | 投薬日数の上限（14、30、90 日）。上限がなければ空 ※ | Integer | 10 | Optional, Values: 14, 30, 90 |
| is_refillable | リフィルが可能か ※ | Boolean | 1 | Not Null |
| is_self_injectable | 在宅自己注射の対象かどうか ※ | Boolean | 1 | Not Null |
| is_biosimilar | バイオ後続品かどうか ※ | Boolean | 1 | Not Null |
| valid_from | 開始日 | Date | - | Not Null |
| valid_to | 廃止日 | Date | - | Optional |
| list_code | 薬価基準収載医薬品コード。規格ごとに一つ。分からなければ空 ※ | String | 12 | Optional |
| ingredient | 成分名。DPC の定義表の薬と照らし合わせる ※ | String | 300 | Optional |

### EQUIPMENT_MASTER

特定器材マスター。

所管：オーダー。書き込み：UC-004。読み取り：UC-010、UC-043、UC-058。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| code | コード | String | 9 | Not Null |
| name | 名称 | String | 300 | Not Null |
| unit | 単位 | String | 20 | Optional |
| price | 単価 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| valid_from | 開始日 | Date | - | Not Null |
| valid_to | 廃止日 | Date | - | Optional |
| price_type | 価格の意味。空なら金額。購入価格は、買った価格（円）を数量に入れる。割合加算は、同じ算定単位の器材の価格に足す割合（%）。乗算割合は、掛ける数を数量に入れる（BR-517） ※ | String | 10 | Optional, Values: 金額, 購入価格, 割合加算, 乗算割合 |

### COMMENT_MASTER

レセプトのコメントマスター。

所管：レセコン。書き込み：UC-004。読み取り：UC-005、UC-058、UC-064、UC-068。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| code | コード | String | 9 | Not Null, Unique |
| text | 文面 | String | 500 | Not Null |
| needs_value | 日付や数字などの記入が必要か | Boolean | 1 | Not Null |

### DISEASE_MASTER

病名マスター。

所管：カルテ。書き込み：UC-004。読み取り：UC-006、UC-029、UC-045、UC-046、UC-058、UC-063。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| code | 傷病名コード | String | 7 | Not Null, Unique |
| name | 名称 | String | 300 | Not Null |
| icd10_code | ICD-10 | String | 10 | Optional |
| is_specific_disease | 特定疾患療養管理料の対象かどうか | Boolean | 1 | Not Null |

### CALCULATION_RULE

算定ルール。加算の条件、包括、背反、回数など。

所管：レセコン。書き込み：UC-005。読み取り：UC-009、UC-058、UC-064、UC-065。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| score_table_revision_id | 改定の版 | Long | 19 | Not Null, Foreign Key (SCORE_TABLE_REVISION.id) |
| medical_procedure_master_id | 対象の行為 | Long | 19 | Not Null, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| rule_type | 種類。最初の 7 種類は Henry が書いたもので、残りは点数表に基づいて補足した ※ | String | 20 | Not Null, Values: 加算, 包括, 背反, 算定回数, 施設基準, 病名, 年齢, 読み替え, 準用, 割合, 時間帯, 主たるもの, 建物の人数, 範囲の包括, 条件, 時間の加算 |
| related_procedure_id | 前提となる行為（例：乳幼児加算に対する初診料）、または相手側の行為 | Long | 19 | Optional, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| requirement | 満たすべき条件。満たせば自動で算定し、満たさないのに算定していれば警告する | String | 1000 | Optional |
| unit | 回数の単位 | String | 20 | Optional, Values: 日, 週, 月, 入院中, 一連 |
| max_count | 回数の上限 | Integer | 10 | Optional, Min: 1, Max: 999 |
| count_scope | 回数を合計する範囲 ※ | String | 20 | Optional, Values: 外来のみ, 入院のみ, 入外通算, 診療科ごと, 紹介先ごと |
| start_point | どの日から数えるか ※ | String | 30 | Optional, Values: 入院日, 転棟日, 初回算定日, 発症日, 手術日, 計画作成日, 診療開始日 |
| max_days | 最大日数 ※ | Integer | 10 | Optional, Min: 1, Max: 999 |
| reference_date | 新旧どちらのルールを適用するかを決める日。明記がなければ診療日 ※ | String | 20 | Not Null, Values: 診療日, 入院日, 開始日, 手術日 |
| rate_percent | 割合で加減するときの割合（95 は 100 分の 95） ※ | Integer | 10 | Optional, Min: 1, Max: 1000 |
| age_from | 年齢の下限 ※ | Integer | 10 | Optional, Min: 0, Max: 130 |
| age_to | 年齢の上限 ※ | Integer | 10 | Optional, Min: 0, Max: 130 |
| time_condition | 時間帯の条件 ※ | String | 20 | Optional, Values: 時間外, 休日, 深夜, 夜間・早朝 |
| needs_record | 診療録への記載が必要か ※ | Boolean | 1 | Not Null |
| needs_document | 計画書、説明書、または同意書が必要か ※ | Boolean | 1 | Not Null |
| note | データで表せない条件 | String | 1000 | Optional |
| source | 根拠（区分番号、通知の項目、疑義解釈の問番号） ※ | String | 500 | Optional |
| search_text | 探すための文字。条件と根拠を、全角と半角などを区別しない形にしたもの。データベースが作る（BR-546） ※ | String | - | Optional |

`requirement` に使う名前 ※。「名前=値」「名前!=値」「名前>=数」「名前<=数」を 1 行に一つ書く。値を「|」で区切ると、どれか一つに当てはまればよい。

| 名前 | 意味 | 使う項目の例 |
|---|---|---|
| 診察 | その日の基本診療料が初診か再診か | A000、A001 |
| 入外 | 外来か入院か。一方だけの項目は、MEDICAL_PROCEDURE_MASTER の列に書く（BR-509） | － |
| 病名、病名コード | 承認された傷病名。主病が特定疾患なら「特定疾患」も入る | F400 の注 4 |
| 主病 | 主病の傷病名 | B001-3、B001-3-3 |
| 施設基準 | 届け出ている施設基準の略称。数字の全角と半角は区別しない（BR-533） | A000 の注 16、O001 |
| 実施 | 一緒に行った行為のコード、オーダーの種類、院内処方と院外処方 | F400 |
| 実施区分 | 一緒に行った行為の区分番号。「D」は部の全体、「D005」は一つの区分、「D215～D217」は枝番も含む範囲、「K594/4イ」は区分の中の番号、「K524/2～K526/3」は番号から番号までの範囲。自分の区分番号は入らない | D400 |
| 外来管理加算 | 一緒に行った行為に、外来管理加算を算定できなくなるものがあれば「算定できない」。MEDICAL_PROCEDURE_MASTER の列から求める | A001 の注 8 |
| 判断料 | 一緒に行った検査の、検体検査判断料の種類。MEDICAL_PROCEDURE_MASTER の列から求める | D026 |
| 記録 | その日の記録の種類。外来の診療録は「診療録」 | B001-3-3 |
| 院内処方の薬、投薬の日の薬 | その日に出した薬、その日に使う薬（入院）に、麻薬があれば「麻薬」。向精神薬、覚醒剤原料、毒薬は、医薬品マスターで分からない | F000 の注、F100 の注 2 |
| 投薬の日 | 入院中に、院内で出した薬を使う日なら「対象」、ほかは「対象外」（BR-538） | F000 の 2、F500 の 1 |
| 同じ日の別の診療科の受診 | 同じ日に、別の診療科の診察だけが先に終わっていれば「対象」、ほかは「対象外」（BR-485、BR-539） | A000 の注 5、A001 の注 3、A002 の注 5 |
| 病名の分類 | 診療日に続いている病名の、ICD-10 の初めの 1 文字（章）と初めの 3 文字（分類）。疑いの病名も入れる。ICD-10 のない病名は入らない（BR-539） | A209、A210 の 1、A220、A220-2 |
| 今月の訪問診療の回数 | 今日、在宅患者訪問診療料（Ⅰ）の 1 か（Ⅱ）があるときの、今月の初めから今日までの回数。今日なければ 0。（Ⅰ）の 2 と加算は数えない（BR-540） | C002、C002-2 |
| 内服薬の種類数 | 頓用と 14 日以内の臨時の薬を除いた数。1 日分の薬価が 205 円以下の剤は 1 種類とする（BR-155） | F200、F400 |
| 処方日数 | 頓用を除く内服薬の、いちばん長い日数 | F400 の注 4 |
| 時間帯 | 受付の時刻から、標準の時間で見分ける。「時間外」「休日」「深夜」のどれか一つと「夜間・早朝」、どれでもなければ「時間内」（BR-501） | A000 の注 7、注 9、A001 の注 5、注 7 |
| 院内処方の剤形 | 院内で出した薬の剤形。内用、外用 | F000 |
| 注射の方法 | 実施した注射の手技から見分ける。皮内・皮下・筋肉内、静脈内、点滴、中心静脈（BR-502） | G001、G004 |
| 点滴の量 | 実施した点滴の 1 日の量（mL）。単位が mL でない薬があって分からなければ「不明」（BR-502） | G004 |
| 皮内・皮下・筋肉内注射の回数、静脈内注射の回数 | その日に実施した回数 | G000、G001 |
| 疾患別リハビリの単位数 | その日の H000、H001、H001-2、H002、H003 の、区分の本体の単位数の合計。早期や休日などの加算の数は入れない（BR-503） | H002 |
| 届出の区分 | その日に有効な、病院とその病棟の届出の名前。全体、かっこの前、かっこの中（「、」で分けたもの）のそれぞれが値になる。全角の英数字は半角にそろえる（BR-520） | A100、A207-2、A218 |
| 病棟の種別 | その日の終わりにいた病棟の種類 | A101 |
| 入院日数 | 入院の何日目か。入院の起算日から数える | A100 の注 3 |
| 病棟での日数 | 同じ種類の病棟に入って何日目か（BR-521） | A308-3 |
| 生活療養 | 生活療養を受ける患者なら「対象」、ほかは「対象外」（BR-183） | A101、A308 |
| 医療区分、ADL 区分 | その日までの、いちばん新しい評価（BR-068） | A101 |
| 医療区分（疾患・状態）、医療区分（処置等） | 療養病棟の入院料で見る二つの区分（BR-522） | A101 |
| 退院の日 | 退院した日か、退院を予定している日なら「対象」、ほかは「対象外」 | A246 |
| 室料差額の病室 | 室料差額を取る病室なら「対象」、ほかは「対象外」。同意がなく徴収しない日も「対象」にする | A219 |
| 入院の経路 | 入院の登録にある入院元を、自宅、他の医療機関、介護施設に分けたもの。別の種類の病棟から移った日は「院内の転棟」、書いていないか見分けられなければ「不明」。病棟に入った日だけにある（BR-545） | A101 の注 6、A308-3 の注 6 |
| 在宅の管理か紹介の記録 | 入院の月か前の月に、在宅の管理料か往診料を算定しているか、ほかの医療機関から入院していれば「あり」、ほかは「なし」。入院した日だけにある（BR-545） | A206 |
| 超重症児の判定項目の記録 | 超重症児（者）の判定基準の項目が、医療区分、算定した行為、記録のどれかにあれば「あり」、ほかは「なし」。病棟に入った日だけにある（BR-545） | A212 |
| 90 日ルール | 90 日を超え、例外でなければ「対象」、ほかは「対象外」（BR-182） | － |
| 含む項目の種類数 | その行為に包括される項目のうち、一緒に行ったものの数（BR-497） | D007 の注 |
| 許可病床数 | 有効な病棟の病床数の合計（BR-433） | B000、B001-3 |
| 一般病床数 | そのうち、療養病床と精神病床を除いた数 | A001 |
| 医療機関の種別 | 病床数が 20 以上なら「病院」、少なければ「診療所」（医療法 第 1 条の 5）。一方だけの項目は、MEDICAL_PROCEDURE_MASTER の列に書く（BR-509） | － |
| 初診からの日数 | 最後に初診料を算定した日からの日数 | － |
| 退院からの月数 | 最後に退院した日からの、満の月数。入院したことがなければ空 | B000 の注 3 |
| 診療年月 | 会計の日の年と月を、6 桁の数で表したもの（202706）。途中の月から点数が変わる項目に使う | O001 の注 5、注 7 |
| 当月の回数 | この会計を含む、今月の回数 | D208、D215 |
| 確認 | 記録から判断できないので、職員が確かめること。文で書く（BR-496） | B000、B001-3、F400、A000 の注 7、D012 |
| グループ | 「主たるもの」のグループの名前。「時間の加算」では、時間を合わせて数える行為のまとまりの名前 | D007、L008 |
| 基本の時間、きざみの時間 | 「時間の加算」で使う。元の点数に含まれる時間と、加算が 1 回増える時間（分）（BR-528） | L002、L004、L007、L008 |
| 数える期間 | 「算定回数」で使う。回数を数える期間。「7日」「3月」のように書く（BR-530） | B001-4 |
| 上限を超えた分 | 「算定回数」で使う。「算定しない」と書くと、超えた分を点数に入れない（BR-498） | D005 の 9 |
| 含む区分、含む項目、除く区分、除く項目 | 「範囲の包括」で使う（BR-497） | B001-3、B001-3-3 |
| 診療科、診療の方法、建物の人数 | 受付、入院と、評価の記録から求める | － |

### PROCEDURE_EXCLUSION ※

一緒に取れない二つの項目（BR-505）。告示と通知の文から作る。数が多いので、CALCULATION_RULE とは別に持ち、会計にある項目のコードだけで引く。条件の付くものや、自動の算定に使うものは、CALCULATION_RULE に置く。

所管：レセコン。書き込み：UC-004。読み取り：UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| score_table_revision_id | 改定の版 | Long | 19 | Not Null, Foreign Key (SCORE_TABLE_REVISION.id) |
| procedure_code | 項目のコード。版が変わっても同じなので、番号ではなくコードで持つ | String | 9 | Not Null |
| other_code | 相手の項目のコード | String | 9 | Not Null |
| period | 見比べる期間。「同時」は同じ会計の中だけ | String | 4 | Not Null, Values: 日, 月, 同時, 週 |
| kept | どちらを算定するか | String | 5 | Not Null, Values: この項目, 相手, どちらか |
| has_exception | 条件によっては両方を算定できるか（BR-506） | Boolean | 1 | Not Null |
| source | 根拠（区分番号と注の番号、通知の項目） | String | 200 | Optional |

### PROCEDURE_BUNDLE ※

ほかの項目を含む項目（BR-505）。含まれる項目は、グループで指す。同じグループを、いくつもの項目が指せる。

所管：レセコン。書き込み：UC-004。読み取り：UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| score_table_revision_id | 改定の版 | Long | 19 | Not Null, Foreign Key (SCORE_TABLE_REVISION.id) |
| procedure_code | 含むほうの項目のコード | String | 9 | Not Null |
| period | 見比べる期間 | String | 4 | Not Null, Values: 日, 月, 同時, 週 |
| group_code | 含まれる項目のグループ | String | 20 | Not Null |
| source | 根拠（区分番号と注の番号、通知の項目） | String | 200 | Optional |

### PROCEDURE_BUNDLE_MEMBER ※

グループに入る項目。

所管：レセコン。書き込み：UC-004。読み取り：UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| score_table_revision_id | 改定の版 | Long | 19 | Not Null, Foreign Key (SCORE_TABLE_REVISION.id) |
| group_code | グループ | String | 20 | Not Null |
| procedure_code | 含まれる項目のコード | String | 9 | Not Null |
| has_exception | 条件によっては別に算定できるか（BR-506） | Boolean | 1 | Not Null |

### PROCEDURE_COUNT_LIMIT ※

回数の上限（BR-508）。

所管：レセコン。書き込み：UC-004。読み取り：UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| score_table_revision_id | 改定の版 | Long | 19 | Not Null, Foreign Key (SCORE_TABLE_REVISION.id) |
| procedure_code | 項目のコード | String | 9 | Not Null |
| unit | 回数を数える期間。日、週、月の前に数を付けられる（例：「3月」は、その月を入れた 3 か月）。「患者」は一生、「入院中」と「一連」は調べない | String | 20 | Not Null |
| max_count | 回数の上限 | Integer | 10 | Not Null, Min: 1, Max: 999 |
| has_exception | 条件によっては超えて算定できるか（BR-506） | Boolean | 1 | Not Null |
| source | 根拠（区分番号と注の番号、通知の項目） | String | 200 | Optional |

### PROCEDURE_WARD_FEE ※

入院料と、一緒に算定できる加算のグループ（BR-512）。

所管：レセコン。書き込み：UC-004。読み取り：UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| score_table_revision_id | 改定の版 | Long | 19 | Not Null, Foreign Key (SCORE_TABLE_REVISION.id) |
| procedure_code | 入院料のコード | String | 9 | Not Null |
| group_code | 加算のグループ | String | 20 | Not Null |

### PROCEDURE_WARD_ADDITION ※

グループに入る、入院料の加算。

所管：レセコン。書き込み：UC-004。読み取り：UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| score_table_revision_id | 改定の版 | Long | 19 | Not Null, Foreign Key (SCORE_TABLE_REVISION.id) |
| group_code | グループ | String | 20 | Not Null |
| procedure_code | 加算のコード | String | 9 | Not Null |
| choice | 同じ値の加算どうしは、一つだけを算定する | String | 10 | Optional |

### ORDER_COST_RULE ※

オーダーの内容と診療行為の対応。診療行為のコードを持たない照射と輸血の費用と、リハビリの加算と選択式コメントを、データで決める。

所管：レセコン。書き込み：UC-005。読み取り：UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| score_table_revision_id | 改定の版 | Long | 19 | Not Null, Foreign Key (SCORE_TABLE_REVISION.id) |
| order_kind | オーダーの種類 | String | 20 | Not Null, Values: 照射, 輸血, リハビリ |
| requirement | 当てはまる条件。「名前=値」を 1 行に一つ書き、すべてを満たすときに当てはまる | String | 1000 | Not Null |
| medical_procedure_master_id | 算定する行為。コメントを付ける役割では空 | Long | 19 | Optional, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| comment_master_id | 付ける選択式コメント。行為を算定する役割では空 ※ | Long | 19 | Optional, Foreign Key (COMMENT_MASTER.id) |
| role | 費用の中での役割。割合を掛ける相手と、月 1 回の相手を見分ける | String | 30 | Not Null, Values: 透視診断, 写真診断, 撮影, 造影剤注入手技, 造影剤使用加算, 年齢の加算, 電子画像管理加算, コンピューター断層診断, 輸血料, リハビリの加算, 起算日のコメント, 状態のコメント |
| quantity_basis | 数量の求め方 | String | 20 | Not Null, Values: 1回, 枚数, 輸血量の最初の200mL, 輸血量の残り, 単位数 |
| source | 根拠（区分番号、通知の項目） | String | 500 | Not Null |

#### Constraints

- 診療行為とコメントの、どちらか一つだけを持つ
- 条件に使える名前は `docs/score-references.md` の第 2 節にあるものだけとする
- 確定した版の対応は変えられない（BR-017）

### FACILITY_CRITERION ※

施設基準ごとに満たすべき条件と計算方法。

所管：レセコン。書き込み：UC-005。読み取り：UC-054、UC-055、UC-056。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| notation | 略称 | String | 50 | Not Null |
| name | 条件（例：「直近３月の平均在院日数」） | String | 300 | Not Null |
| formula | 分子と分母の定義 | String | 2000 | Not Null |
| exclusion | 計算から除く患者または日 | String | 2000 | Optional |
| period_type | どの期間の実績を使うか | String | 30 | Not Null, Values: 直近１月, 直近３月, 直近４月, 直近６月, 直近１年, 前年１～１２月, 前年度 |
| threshold | 基準値 | Decimal | 10,3 | Not Null, Min: 0, Max: 999999 |
| comparison | 比較の方法 | String | 10 | Not Null, Values: 以上, 以下, 未満 |
| tolerance_months | 一時的な変動が認められる月数。この規定がなければ空 | Integer | 10 | Optional, Min: 1, Max: 3 |
| form_number | 届け出るときに使う様式 ※ | String | 20 | Optional |
| rounding | 端数処理 | String | 20 | Not Null, Values: 切上げ, 切捨て, 四捨五入, なし |
| effective_from | 適用開始日 | Date | - | Not Null |
| effective_to | 適用終了日 | Date | - | Optional |

#### Constraints

- 同じ条件でも経過措置の前後で 2 件持てる。期間は重ならない

### NURSING_NEED_ITEM ※

看護必要度の A・C 項目とレセプト電算コードの対応。

所管：レセコン。書き込み：UC-005。読み取り：UC-054。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| item_code | 項目（例：A2、C15） | String | 10 | Not Null |
| medical_procedure_master_id | 診療行為 | Long | 19 | Optional, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| medicine_master_id | 医薬品 | Long | 19 | Optional, Foreign Key (MEDICINE_MASTER.id) |
| points | 点数 | Integer | 10 | Not Null, Min: 0, Max: 3 |
| max_days | 実施日から何日数えるか | Integer | 10 | Optional, Min: 1, Max: 14 |
| effective_from | 適用開始日 | Date | - | Not Null |

### COPAYMENT_LIMIT ※

高額療養費の上限額。診療月と所得区分ごとに持つ。

所管：レセコン。書き込み：UC-006。読み取り：UC-009、UC-058、UC-066。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| age_group | 年齢 | String | 20 | Not Null, Values: 70歳未満, 70歳以上 |
| income_category | 所得区分 | String | 50 | Not Null |
| base_amount | 定額の部分 | Decimal | 10,2 | Not Null, Min: 0, Max: 999999 |
| base_medical_cost | 医療費がいくらを超えると 1% を加えるか。なければ空 | Decimal | 10,2 | Optional, Min: 0, Max: 99999999 |
| multiple_amount | 多数回該当の額 | Decimal | 10,2 | Optional, Min: 0, Max: 999999 |
| outpatient_amount | 70 歳以上の外来（個人）の月の上限 | Decimal | 10,2 | Optional, Min: 0, Max: 999999 |
| outpatient_annual_amount | 同じく年間上限 | Decimal | 10,2 | Optional, Min: 0, Max: 9999999 |
| annual_amount | 8 月から翌年 7 月までの年間上限 | Decimal | 10,2 | Optional, Min: 0, Max: 9999999 |
| effective_from | 適用開始日 | Date | - | Not Null |
| effective_to | 適用終了日 | Date | - | Optional |

#### Constraints

- 2026-08-01 から、70 歳未満の区分ウは 85,800 円 +（医療費 − 286,000）× 1%、年間 530,000 円
- 年間上限の超過分は保険者が払い戻し、窓口での徴収は止めない

### MEAL_FEE ※

食事と生活療養の費用と標準負担額。

所管：レセコン。書き込み：UC-006。読み取り：UC-009、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| kind | 種類 | String | 30 | Not Null, Values: 食事（Ⅰ）, 食事（Ⅰ）流動食のみ, 食事（Ⅱ）, 食事（Ⅱ）流動食のみ, 特別食, 食堂, 温度・照明・給水, 生活療養（Ⅰ）, 生活療養（Ⅰ）流動食のみ, 生活療養（Ⅱ） |
| income_category | 負担区分。費用そのものの行は空 | String | 50 | Optional |
| amount | 金額 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999 |
| effective_from | 適用開始日 | Date | - | Not Null |
| effective_to | 適用終了日 | Date | - | Optional |

### OTC_SIMILAR_MEDICINE ※

一部保険外療養の対象薬（国が毎年 4 月 1 日に更新）。

所管：オーダー。書き込み：UC-006。読み取り：UC-009、UC-035、UC-060。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medicine_master_id | 医薬品 | Long | 19 | Not Null, Foreign Key (MEDICINE_MASTER.id) |
| quarter_price | 薬価の四分の一 | Decimal | 10,2 | Not Null, Min: 0, Max: 999999 |
| insured_price | 保険の計算に使う価格 | Decimal | 10,2 | Not Null, Min: 0, Max: 999999 |
| is_exempt_for_pregnancy | 妊婦を除外するか | Boolean | 1 | Not Null |
| is_exempt_for_lactation | 授乳婦を除外するか | Boolean | 1 | Not Null |
| long_term_condition | 長期使用のときに除外する条件 | String | 500 | Optional |
| effective_from | 適用開始日 | Date | - | Not Null |
| effective_to | 適用終了日 | Date | - | Optional |

#### Constraints

- 薬価の四分の一は 0.01 円単位に四捨五入する。規格単位が 1 でない薬は 0.1 円単位とする
- 保険の計算に使う価格 = 薬価 − 四分の一の価格

### OTC_EXEMPT_INDICATION ※

OTC 薬にない効能。これらの疾病に使うときは特別の料金を徴収しない。

所管：オーダー。書き込み：UC-006。読み取り：UC-035。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| otc_similar_medicine_id | 対象薬 | Long | 19 | Not Null, Foreign Key (OTC_SIMILAR_MEDICINE.id) |
| indication | 効能 | String | 500 | Not Null |
| disease_master_id | 該当する病名（参考） | Long | 19 | Optional, Foreign Key (DISEASE_MASTER.id) |

### LONG_LISTED_MEDICINE ※

長期収載品の特別の料金（国の一覧）。

所管：レセコン。書き込み：UC-006。読み取り：UC-009、UC-060。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medicine_master_id | 先発品 | Long | 19 | Not Null, Foreign Key (MEDICINE_MASTER.id) |
| highest_generic_price | 後発品の最高価 | Decimal | 10,2 | Not Null, Min: 0, Max: 999999 |
| half_difference | 差額の二分の一 | Decimal | 10,2 | Not Null, Min: 0, Max: 999999 |
| insured_price | 保険の計算に使う価格 | Decimal | 10,2 | Not Null, Min: 0, Max: 999999 |
| effective_from | 適用開始日 | Date | - | Not Null |
| effective_to | 適用終了日 | Date | - | Optional |

### PUBLIC_SUBSIDY

公費制度そのもの（国、都道府県、市区町村）。ドメイン図の PublicSubsidy。

所管：カルテ。書き込み：UC-007。読み取り：UC-020。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| law_number | 法別番号。ない制度もある | String | 2 | Optional |
| name | 制度名 | String | 200 | Not Null |
| issuer | 運営者 | String | 100 | Not Null |
| region_code | 都道府県または市区町村のコード。国の制度は空 | String | 5 | Optional |
| applies_to_outpatient | 外来に適用するか | Boolean | 1 | Not Null |
| applies_to_inpatient | 入院に適用するか | Boolean | 1 | Not Null |
| meal_subsidy | 食事費の助成 | String | 10 | Not Null, Values: 有, 無, 半額 |
| is_ceiling_managed | 上限額管理票を使うか | Boolean | 1 | Not Null |
| is_refund_later | 償還払いか（自動償還） | Boolean | 1 | Not Null |
| shows_on_receipt | レセプトに記載するか | Boolean | 1 | Not Null |
| valid_from | 開始日 | Date | - | Not Null |
| valid_to | 終了日 | Date | - | Optional |

#### Constraints

- 地方の制度は患者の住所で適用し、医療機関の所在地とは関係がない

### PUBLIC_SUBSIDY_BURDEN_RULE

公費制度の自己負担ルール。所得区分と入外ごとに分ける。

所管：カルテ。書き込み：UC-007。読み取り：UC-020。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| public_subsidy_id | 制度 | Long | 19 | Not Null, Foreign Key (PUBLIC_SUBSIDY.id) |
| scope | 入外 | String | 10 | Not Null, Values: 外来, 入院, 入外通算 |
| income_category | 所得区分 | String | 50 | Optional |
| calculation_type | 計算方法 | String | 30 | Not Null, Values: 負担なし, 月上限, 日上限, 初診時のみ, 月初回のみ, 定率と上限, 医療費の分数 |
| burden_rate | 負担割合（割） | Integer | 10 | Optional, Values: 1, 2, 3 |
| burden_numerator | 医療費の何分のいくつかを負担するときの分子（三分の一なら 1） | Integer | 10 | Optional, Min: 1, Max: 99 |
| burden_denominator | 同じく分母（三分の一なら 3） | Integer | 10 | Optional, Min: 1, Max: 99 |
| time_condition | 適用する時間。時間外の受診のときだけルールが変わる市がある | String | 10 | Not Null, Values: 常に, 時間内のみ, 時間外のみ |
| counter_rounding | 窓口で徴収するときの端数処理 | String | 20 | Not Null, Values: 10円未満四捨五入, 1円未満四捨五入, なし |
| claim_rounding | 請求時の端数処理。制度によって異なるため、窓口とは分ける | String | 20 | Not Null, Values: 10円未満四捨五入, 1円未満四捨五入, なし |
| daily_limit | 1 日の上限 | Decimal | 10,2 | Optional, Min: 0, Max: 99999999 |
| monthly_limit | 1 か月の上限 | Decimal | 10,2 | Optional, Min: 0, Max: 99999999 |
| monthly_days_limit | 1 か月に徴収する日数の上限 | Integer | 10 | Optional, Min: 1, Max: 31 |
| benefit_limit | 現物給付の上限 | Decimal | 10,2 | Optional, Min: 0, Max: 99999999 |

#### Constraints

- 同じ日の複数回の受診は、合計してから 1 日の上限と比べる
- 1 日の上限に達していない日も 1 日と数える
- 分子と分母は必ず一緒に登録し、「医療費の分数」だけに使う
- 同じ制度に複数件を持て、時間内と時間外で 1 件ずつとする

### DPC_CLASSIFICATION ※

診断群分類（14 桁）と 1 日あたりの点数。

所管：レセコン。書き込み：UC-008。読み取り：UC-009、UC-063。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| code | 分類番号 | String | 14 | Not Null |
| disease_name | 傷病名 | String | 300 | Not Null |
| day_1 | 入院日Ⅰ | Integer | 10 | Not Null, Min: 0, Max: 999 |
| day_2 | 入院日Ⅱ | Integer | 10 | Not Null, Min: 0, Max: 999 |
| day_3 | 入院日Ⅲ | Integer | 10 | Not Null, Min: 0, Max: 999 |
| points_1 | 入院日Ⅰまでの点数 | Integer | 10 | Not Null, Min: 0, Max: 999999 |
| points_2 | 入院日Ⅱまでの点数 | Integer | 10 | Not Null, Min: 0, Max: 999999 |
| points_3 | 入院日Ⅲまでの点数 | Integer | 10 | Not Null, Min: 0, Max: 999999 |
| effective_from | 適用開始日 | Date | - | Not Null |
| effective_to | 適用終了日 | Date | - | Optional |
| treatment_values | 手術・処置等１の桁にまとめた値。「013」は、0、1、3 のどれでもこの分類になる。空なら、桁のとおり ※ | String | 10 | Optional |
| is_fee_for_service | 医科点数表で算定する分類か。入院日と点数は 0 にする（BR-525） ※ | Boolean | 1 | Not Null |

### DPC_DEFINITION ※

定義表。どの ICD、手術、処置、副傷病がどの分岐に入るか。

所管：レセコン。書き込み：UC-008。読み取り：UC-063。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| dpc_classification_id | 分類 | Long | 19 | Optional, Foreign Key (DPC_CLASSIFICATION.id) |
| major_code | 先頭の 6 桁（MDC と疾病） | String | 6 | Not Null |
| kind | 種類 | String | 20 | Not Null, Values: ICD, 病態等, 年齢等, 手術, 手術・処置等１, 手術・処置等２, 定義副傷病, 重症度等, 出来高 |
| code | コード。年齢の条件は「1:000-015」（0 歳以上 15 歳未満）、手術の組み合わせは「K901+K902」の形で書く。ICD-10 の「$」は、その前が同じもののすべて、「M!!!!」は、ほかの行にない M のすべて | String | 100 | Not Null |
| name | 名称 | String | 300 | Not Null |
| branch_flag | 分岐の値。「出来高」の行では、切り替える理由の番号 | String | 5 | Not Null |
| effective_from | 適用開始日 | Date | - | Not Null |
| priority | 国が決めた優先の順（BR-523） ※ | Integer | 10 | Optional |
| rule | 薬や療法の見分け方（BR-526）。「\|」はどれか、「&」はすべて、「!」は行っていないこと。M は薬価基準収載医薬品コードの先頭、P は区分番号 ※ | String | - | Optional |
| note | 記録から確かめられない条件。医師が判断する（BR-524） ※ | String | - | Optional |

### DPC_HOSPITAL_COEFFICIENT ※

自院の係数。

所管：レセコン。書き込み：UC-008。読み取り：UC-009、UC-063。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| basic | 基礎係数 | Decimal | 6,4 | Not Null, Min: 0, Max: 9 |
| function_1 | 機能評価係数Ⅰの合計 | Decimal | 6,4 | Not Null, Min: 0, Max: 9 |
| function_2 | 機能評価係数Ⅱ | Decimal | 6,4 | Not Null, Min: 0, Max: 9 |
| emergency | 救急補正係数 | Decimal | 6,4 | Not Null, Min: 0, Max: 9 |
| transition | 激変緩和係数 | Decimal | 6,4 | Not Null, Min: -9, Max: 9 |
| effective_from | 適用開始日 | Date | - | Not Null |
| effective_to | 適用終了日 | Date | - | Optional |

### CODING_CHECK_RULE ※

病名コーディングの点検ルール。

所管：レセコン。書き込み：UC-008。読み取り：UC-063。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| kind | 種類 | String | 30 | Not Null, Values: 原則使用不可, 詳細不明, 疑いの確認, 手術との不一致, 処置との不一致, 根拠の値が必要 |
| icd_pattern | 対象の ICD-10 | String | 50 | Not Null |
| message | メッセージ | String | 500 | Not Null |
| severity | 重要度 | String | 10 | Not Null, Values: 不可, 警告 |
| effective_from | 適用開始日 | Date | - | Not Null |

## エンティティ：院内マスター

### DEPARTMENT

診療科。

所管：カルテ。書き込み：UC-010。読み取り：UC-023、UC-024、UC-077。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 診療科名 | String | 100 | Not Null |
| valid_from | 開始日 ※ | Date | - | Optional |
| valid_to | 終了日 ※ | Date | - | Optional |

### VISIT_PURPOSE

来院目的。多くは診療科に対応する。

所管：カルテ。書き込み：UC-010。読み取り：UC-016、UC-027、UC-059。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 名称 | String | 100 | Not Null |
| sort_order | 順序 | Integer | 10 | Not Null, Min: 1, Max: 999 |
| valid_from | 開始日 ※ | Date | - | Optional |
| valid_to | 終了日 ※ | Date | - | Optional |

### PAYMENT_METHOD

支払方法（現金、クレジットカード、振込など）。

所管：レセコン。書き込み：UC-010。読み取り：UC-061、UC-067。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 名称 | String | 50 | Not Null |
| sort_order | 順序 | Integer | 10 | Not Null, Min: 1, Max: 99 |
| is_default_outpatient | 外来の初期値かどうか | Boolean | 1 | Not Null |
| is_default_inpatient | 入院の初期値かどうか | Boolean | 1 | Not Null |
| valid_from | 開始日 ※ | Date | - | Optional |
| valid_to | 終了日 ※ | Date | - | Optional |

### NON_INSURED_SERVICE

保険外診療マスター（文書料、ワクチン、差額など）。

所管：オーダー。書き込み：UC-010。読み取り：UC-043、UC-057、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 名称 | String | 200 | Not Null |
| category | 分類 | String | 100 | Optional |
| selective_kind | 保険外併用療養費の種類。一般の自費は空 ※ | String | 30 | Optional, Values: 評価療養, 患者申出療養, 選定療養, 一部保険外療養 |
| needs_consent | 文書による同意が必要か ※ | Boolean | 1 | Not Null |
| is_posted | 院内とウェブサイトに掲示済みか ※ | Boolean | 1 | Not Null |
| price_with_tax | 税込金額。1 円単位に四捨五入する | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| tax_rate | 税率（%） | Integer | 10 | Not Null, Values: 0, 8, 10 |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |

### NURSING_PROBLEM

看護問題のマスター。大・中・小の三層。

所管：カルテ。書き込み：UC-010。読み取り：UC-031。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| large_item | 大項目 | String | 200 | Not Null |
| middle_item | 中項目 | String | 200 | Optional |
| small_item | 小項目 | String | 200 | Optional |
| template | 計画のひな型の文章 | String | 2000 | Optional |

#### Constraints

- 患者の計画に使用済みのときは、改名も削除もできない

### PATIENT_FILE_FOLDER

患者ファイルのフォルダ。全患者で共通とし、階層は分けない。

所管：カルテ。書き込み：UC-010。読み取り：UC-015。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 名称 | String | 100 | Not Null |

### FACILITY_MEDICINE

自院で使う薬。施設薬剤と採用薬。

所管：オーダー。書き込み：UC-010。読み取り：UC-034、UC-037、UC-040、UC-043、UC-044、UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| medicine_master_id | 国のマスター | Long | 19 | Not Null, Foreign Key (MEDICINE_MASTER.id) |
| name | 院内での名称。国のマスター 1 件に複数を対応させられる | String | 300 | Not Null |
| kana | 検索用の読み | String | 300 | Optional |
| search_keyword | 検索キーワード | String | 300 | Optional |
| dosage_forms | 選択できる剤形 | String | 50 | Not Null |
| unit | 院内の単位 | String | 20 | Not Null |
| blood_kind | 血液製剤の種類。血液製剤のときだけ入る（BR-254） ※ | String | 20 | Optional, Values: 赤血球・全血, 血小板, 血漿 |
| blood_units_per_bag | 1 袋の単位数 ※ | Integer | 10 | Optional, Min: 1, Max: 99 |
| blood_volume_ml | 1 袋の容量（mL） ※ | Integer | 10 | Optional, Min: 1, Max: 9999 |
| blood_source_volume_ml | 1 袋の原材料になった血液の量（mL） ※ | Integer | 10 | Optional, Min: 1, Max: 99999 |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |

#### Constraints

- 血液製剤の種類を入れたときは、単位数、容量、原材料の量も必要である ※

### DOSAGE_USAGE

用法マスター。

所管：オーダー。書き込み：UC-010。読み取り：UC-034、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Optional, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 用法（例：「1 日 3 回毎食後」） | String | 200 | Not Null |
| is_as_needed | 頓用かどうか | Boolean | 1 | Not Null |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |

### MEAL_ITEM ※

食事の項目。オーダーの画面で選ぶ治療食、主食、副食、経管食、飲料。

所管：オーダー。書き込み：UC-010。読み取り：UC-042、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| category | 区分 | String | 10 | Not Null, Values: 治療食, 主食, 副食, 経管食, 飲料 |
| name | 名称 | String | 100 | Not Null |
| is_none | 「なし」を表す項目か。BR-106 では選んだことにしない | Boolean | 1 | Not Null |
| is_special_diet | 特別食加算の対象になる治療食か（BR-263） | Boolean | 1 | Not Null |
| display_order | 表示の順番 | Integer | 10 | Not Null, Min: 0, Max: 9999 |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |

#### Constraints

- 特別食加算の対象にできるのは、区分が治療食の項目だけとする
- 名称を変えると、過去の食事オーダーの表示も変わる（BR-018、BR-252）

### IMAGING_DEVICE ※

撮影の装置。性能によって点数が変わるので、装置ごとに登録する。

所管：オーダー。書き込み：UC-010。読み取り：UC-040、UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 画面に出す名称 | String | 50 | Not Null |
| method | 撮影の方法 | String | 20 | Not Null, Values: 単純撮影, 特殊撮影, 造影剤使用撮影, 乳房撮影, 透視, CT, MRI |
| performance | 性能（例：「16 列以上 64 列未満」） | String | 50 | Optional |
| is_digital | デジタル撮影で、画像を電子媒体に保存するか | Boolean | 1 | Not Null |
| facility_notation | その性能の点数に必要な届出の略称 | String | 50 | Optional |
| display_order | 表示の順番 | Integer | 10 | Not Null, Min: 0, Max: 9999 |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |

#### Constraints

- CT と MRI には性能が必要である。使える値は `docs/score-references.md` の第 4 節とする

### IMAGING_OPTION ※

照射オーダーで選ぶ部位、方向、条件。

所管：オーダー。書き込み：UC-010。読み取り：UC-040、UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| kind | 種類 | String | 10 | Not Null, Values: 部位, 方向, 条件 |
| method | どの撮影の方法で使うか。空ならすべて | String | 20 | Optional, Values: 単純撮影, 特殊撮影, 造影剤使用撮影, 乳房撮影, 透視, CT, MRI |
| name | 名称 | String | 100 | Not Null |
| diagnosis_class | 写真診断の区分。部位だけに入る | String | 30 | Optional, Values: 頭部・胸部・腹部・脊椎, その他 |
| part_group | 同一の部位とみなすまとまりの名前。空なら、その部位だけ | String | 50 | Optional |
| has_laterality | 左右があるか | Boolean | 1 | Not Null |
| display_order | 表示の順番 | Integer | 10 | Not Null, Min: 0, Max: 9999 |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |

#### Constraints

- 部位には、写真診断の区分が必要である

### LAB_TEST_MASTER

検体検査項目マスター。

所管：オーダー。書き込み：UC-011。読み取り：UC-038、UC-075、UC-076。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 検査の名称 | String | 200 | Not Null |
| kana | 読み | String | 200 | Optional |
| formal_name | 正式名称 | String | 300 | Optional |
| jlac10_code | JLAC10 | String | 17 | Optional |
| test_code | 検査システムと対応するコード | String | 50 | Optional |
| parent_test_id | 親項目。親項目の費用だけを計算する | Long | 19 | Optional, Foreign Key (LAB_TEST_MASTER.id) |
| is_orderable | オーダーできるか | Boolean | 1 | Not Null |
| medical_procedure_master_id | 診療行為 | Long | 19 | Optional, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| is_external | 院外検査かどうか | Boolean | 1 | Not Null |
| laboratory_name | 検査機関。登録後は変更できない | String | 200 | Optional |
| result_category | 結果の分類 | String | 100 | Optional |
| sort_order | 結果の表示順 | Integer | 10 | Optional, Min: 1, Max: 9999 |
| unit | 結果の単位 | String | 20 | Optional |
| decimal_places | 結果の小数点以下の桁数 | Integer | 10 | Optional, Min: 0, Max: 5 |
| male_lower_limit | 男性の基準値の下限 ※ | Decimal | 12,4 | Optional |
| male_upper_limit | 男性の基準値の上限 ※ | Decimal | 12,4 | Optional |
| female_lower_limit | 女性の基準値の下限 ※ | Decimal | 12,4 | Optional |
| female_upper_limit | 女性の基準値の上限 ※ | Decimal | 12,4 | Optional |
| is_claimable | 請求するか | Boolean | 1 | Not Null |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |

#### Constraints

- 改名のときは古い名称に終了日を設定し、複製して新しいものを作る。過去の結果は変わらない

### LAB_TEST_GROUP

検査項目のグループ。

所管：オーダー。書き込み：UC-011。読み取り：UC-038。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | グループ名 | String | 100 | Not Null |

### LAB_TEST_GROUP_MEMBER

グループと項目の対応。

所管：オーダー。書き込み：UC-011。読み取り：UC-038。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| lab_test_group_id | グループ | Long | 19 | Not Null, Foreign Key (LAB_TEST_GROUP.id) |
| lab_test_master_id | 項目 | Long | 19 | Not Null, Foreign Key (LAB_TEST_MASTER.id) |

### ORDER_SET_FOLDER

セットのフォルダ。階層を分けられる。

所管：オーダー。書き込み：UC-012。読み取り：UC-045。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| parent_folder_id | 一つ上のフォルダ | Long | 19 | Optional, Foreign Key (ORDER_SET_FOLDER.id) |
| name | 名称 | String | 200 | Not Null |

### ORDER_SET

よく使うオーダーの組合せ（セット）。

所管：オーダー。書き込み：UC-012。読み取り：UC-043、UC-045。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| patient_id | 特定の患者だけに使う | Long | 19 | Optional, Foreign Key (PATIENT.id) |
| order_set_folder_id | フォルダ | Long | 19 | Optional, Foreign Key (ORDER_SET_FOLDER.id) |
| name | 名称 | String | 200 | Not Null |
| kind | 用途 | String | 20 | Not Null, Values: 外来診療録, 入院オーダー, 会計, 会計依頼 |
| accounting_scope | 会計セットの使用範囲 | String | 10 | Optional, Values: 外来のみ, 入院のみ, 入外共通 |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |

### ORDER_SET_ITEM

セットの中の 1 項目。

所管：オーダー。書き込み：UC-012。読み取り：UC-045。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_set_id | セット | Long | 19 | Not Null, Foreign Key (ORDER_SET.id) |
| item_kind | 種類 | String | 20 | Not Null, Values: 記録, オーダー, 算定項目, 傷病名 |
| content | 内容 | String | - | Not Null |
| sort_order | 順序 | Integer | 10 | Not Null, Min: 1, Max: 999 |

### REGULAR_PRESCRIPTION_SCHEDULE

定期処方の締切ルール。複数の病棟で共用できる。

所管：オーダー。書き込み：UC-013。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | ルール名 | String | 100 | Not Null |
| cycle_days | 処方の周期（日） | Integer | 10 | Not Null, Values: 7, 14 |
| prescription_weekday | 定期処方の曜日 | String | 10 | Not Null, Values: 月, 火, 水, 木, 金, 土, 日 |
| deadline_days_before | 締切日が何日前か | Integer | 10 | Not Null, Min: 1, Max: 7 |
| deadline_time | 締切時刻 | String | 5 | Not Null |
| applied_from | 適用開始日 | Date | - | Not Null |

### REGULAR_PRESCRIPTION_SCHEDULE_WARD

締切ルールを適用する病棟。

所管：オーダー。書き込み：UC-013。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| regular_prescription_schedule_id | ルール | Long | 19 | Not Null, Foreign Key (REGULAR_PRESCRIPTION_SCHEDULE.id) |
| ward_id | 病棟 | Long | 19 | Not Null, Foreign Key (WARD.id) |

#### Constraints

- 一つの病棟に同時に適用できるのは 1 件だけとする

### REGULAR_PRESCRIPTION_DATE

カレンダーに展開した処方日。日ごとに変更、追加、削除できる。

所管：オーダー。書き込み：UC-013。読み取り：UC-034。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| regular_prescription_schedule_id | ルール | Long | 19 | Not Null, Foreign Key (REGULAR_PRESCRIPTION_SCHEDULE.id) |
| prescription_date | 処方日 | Date | - | Not Null |
| deadline_at | 締切日時 | DateTime | - | Not Null |
| is_modified | 手動で変更したか | Boolean | 1 | Not Null |

#### Constraints

- 祝日に当たっても自動では調整しない

## エンティティ：患者・受付

### PATIENT

診療を受ける人。ドメイン図の Patient。

所管：カルテ。書き込み：UC-014。読み取り：UC-015、UC-016、UC-017、UC-018、UC-019、UC-020、UC-021、UC-022、UC-023、UC-025、UC-026、UC-027、UC-028、UC-029、UC-030、UC-031、UC-032、UC-033、UC-034、UC-035、UC-037、UC-038、UC-039、UC-040、UC-041、UC-042、UC-043、UC-044、UC-045、UC-046、UC-047、UC-048、UC-052、UC-057、UC-058、UC-059、UC-061、UC-062、UC-063、UC-064、UC-065、UC-066、UC-067、UC-068、UC-069、UC-070、UC-074、UC-075、UC-076、UC-077。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| patient_number | 患者番号 | String | 20 | Not Null |
| name | 氏名（保険証のとおりに書く） | String | 100 | Not Null |
| kana | 読み | String | 100 | Not Null |
| birth_date | 生年月日。登録時はなくてもよいが、会計の前に必要 | Date | - | Optional |
| sex | 性別 | String | 10 | Not Null, Values: 男, 女, 不明 |
| postal_code | 郵便番号 | String | 8 | Optional |
| address | 住所 | String | 300 | Optional |
| phone_number | 電話番号 | String | 20 | Optional, Format: Phone |
| note | 備考 | String | 2000 | Optional |
| is_test | テスト患者かどうか | Boolean | 1 | Not Null |
| former_name | 旧氏名（標準仕様 別紙4） ※ | String | 100 | Optional |
| died_at | 死亡日時（標準仕様 別紙4） ※ | DateTime | - | Optional |

#### Constraints

- 同じ医療機関の中で患者番号は重複しない
- 同姓同名を全件読まずに探すため、データベースは `name_key` と `kana_key`（空白を除いた氏名と読み）を自動で作る。登録する項目ではない（BR-024、NFR-005）※

### PATIENT_FILE

患者のファイル（スキャンした文書、写真、動画、文書）。

所管：カルテ。書き込み：UC-015、UC-057。読み取り：UC-027、UC-044。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| patient_file_folder_id | フォルダ | Long | 19 | Optional, Foreign Key (PATIENT_FILE_FOLDER.id) |
| title | タイトル | String | 200 | Not Null |
| memo | 備考 | String | 500 | Optional |
| mime_type | 種類（MIME タイプ）。Word と Excel は 50 字を超える ※ | String | 100 | Not Null |
| storage_key | S3 でのファイルの場所 ※ | String | 500 | Not Null |
| uploaded_at | アップロード日時 | DateTime | - | Not Null |

### SESSION

1 回の外来受診。受付から会計まで一貫して使う。ドメイン図の Session。

所管：カルテ。書き込み：UC-016、UC-027、UC-059。読み取り：UC-014、UC-034、UC-037、UC-038、UC-039、UC-040、UC-041、UC-043、UC-044、UC-045、UC-058、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| visit_purpose_id | 来院目的 | Long | 19 | Not Null, Foreign Key (VISIT_PURPOSE.id) |
| doctor_id | 担当医 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| scheduled_at | 診療日時 | DateTime | - | Not Null |
| status | 状態 | String | 20 | Not Null, Values: 受付, 診察中, 会計待, 会計済 |
| patient_memo | 当日の患者備考 | String | 500 | Optional |
| counts_as_visit_day | 実日数に数えるか | Boolean | 1 | Not Null |

#### Constraints

- 同じ日に複数件を持て、診療科ごとに 1 件とする

### PATIENT_ALLERGY

患者のアレルギーの原因になる物質。

所管：カルテ。書き込み：UC-074。読み取り：UC-034、UC-037、UC-042。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| category | 種類 | String | 10 | Not Null, Values: 薬剤, 食品, その他 |
| name | 原因の物質。候補から選ぶか、自由に書く | String | 300 | Not Null |
| medicine_code | 施設薬剤から選んだときの医薬品コード ※ | String | 9 | Optional |
| started_on | 開始日 | Date | - | Not Null |
| ended_on | 終了日 | Date | - | Optional |

#### Constraints

- 同じ患者、同じ種類、同じ物質で、期間が重なるものは登録できない
- 医薬品コードは「薬剤」だけが持つ。カルテからオーダーの表は参照できないので、外部キーにはしない（C-002） ※

### PATIENT_ALLERGY_CONFIRMATION

アレルギーの種類ごとの、確認と変更の記録。最後の 1 件で「なし」「未確認」などの表示が決まる（BR-220）。

所管：カルテ。書き込み：UC-074。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| category | 種類 | String | 10 | Not Null, Values: 薬剤, 食品, その他 |
| kind | 記録の種類 | String | 10 | Not Null, Values: 確認, 変更 |
| recorded_by | 確認または変更をした職員 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| recorded_at | 日時 | DateTime | - | Not Null |
| cancelled_at | 確認を取り消した日時 | DateTime | - | Optional |

#### Constraints

- 取り消せるのは「確認」だけで、記録した本人だけが取り消せる

### PATIENT_INFECTION

患者の感染症。

所管：カルテ。書き込み：UC-074。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| name | 感染症名。候補から選ぶか、自由に書く | String | 300 | Not Null |
| is_suspected | 疑いかどうか | Boolean | 1 | Not Null |
| is_disclosed | 患者に告知済みかどうか | Boolean | 1 | Not Null |
| started_on | 開始日 | Date | - | Not Null |
| ended_on | 終了日 | Date | - | Optional |

#### Constraints

- 同じ患者、同じ感染症で、期間が重なるものは登録できない

## エンティティ：保険・資格

### QUALIFICATION_CHECK

オンライン資格確認の 1 回の結果。

所管：カルテ。書き込み：UC-017、UC-018。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 確認した医療機関。該当する患者がまだ見つからない結果も保存できるようにする ※ | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| patient_id | 確認後に対応する患者 | Long | 19 | Optional, Foreign Key (PATIENT.id) |
| checked_at | 確認日時 | DateTime | - | Not Null |
| method | 方法 | String | 30 | Not Null, Values: マイナンバーカード, 保険証番号 |
| result | 結果 | String | 20 | Not Null, Values: 一致, 変更あり, 無効 |
| expires_on | 資格の終了日 | Date | - | Optional |
| applied_at | 患者情報に反映した日時 | DateTime | - | Optional |
| content | 取得した資格情報。職員が確認してから反映するために残す ※ | String | - | Optional |

### INSURANCE_CONFIRMATION

保険、公費、限度額などを確認した記録。

所管：カルテ。書き込み：UC-017。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| target_kind | 対象 | String | 30 | Not Null, Values: 保険証, 公費, 限度額, 特定疾病, 減免・猶予, 介護保険 |
| confirmed_at | 確認日時 | DateTime | - | Not Null |
| confirmed_by | 確認者 | Long | 19 | Optional, Foreign Key (STAFF.id) |
| method | 方法 | String | 30 | Not Null, Values: 手動, マイナンバーカード, 保険証番号, データ移行 |

### QUALIFICATION_DECLARATION ※

被保険者資格申立書。

所管：カルテ。書き込み：UC-018。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| declared_on | 日付 | Date | - | Not Null |
| insurance_kind | 保険の種類 ※ | String | 20 | Optional, Values: 社保, 国保, 後期, その他, わからない |
| insurer_name | 保険者の名称 | String | 200 | Optional |
| employer_name | 事業所名 ※ | String | 200 | Optional |
| address | 住所。複数あるときは 1 行に一つ書く ※ | String | 1000 | Optional |
| phone | 連絡先 ※ | String | 50 | Optional |
| contacted_on | 患者に連絡した日 ※ | Date | - | Optional |
| claim_insurance_id | 請求のために登録した、仮の保険（BR-255） ※ | Long | 19 | Optional, Foreign Key (PATIENT_HEALTH_INSURANCE.id) |
| content | 記入された内容 | String | 1000 | Not Null |
| is_oral | 口頭で確認したか | Boolean | 1 | Not Null |
| resolved_at | 資格を確認できた日時 | DateTime | - | Optional |

### PATIENT_HEALTH_INSURANCE

患者の医療保険。ドメイン図の PatientHealthInsurance。

所管：カルテ。書き込み：UC-017、UC-018、UC-019。読み取り：UC-020、UC-069、UC-070。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| insurance_system | 保険制度 | String | 50 | Not Null, Values: 協会, 組合, 共済, 国保, 後期高齢者, 国保（特別療養費）, 後期高齢者（特別療養費）, 公害, 自費 |
| insurer_number | 保険者番号 | String | 8 | Not Null |
| symbol | 記号 | String | 50 | Optional |
| number | 番号 | String | 50 | Not Null |
| relationship | 本人か家族か | String | 10 | Not Null, Values: 本人, 家族 |
| burden_rate | 負担割合（割） | Integer | 10 | Not Null, Values: 0, 1, 2, 3, 10 |
| valid_from | 開始日 | Date | - | Not Null |
| valid_to | 終了日 | Date | - | Optional |

#### Constraints

- 同じ患者の保険の期間は重ならない
- 終了日は開始日より前にできない

### PATIENT_ACCIDENT_INSURANCE

労災保険。

所管：カルテ。書き込み：UC-019。読み取り：UC-072。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| kind | 種類 | String | 20 | Not Null, Values: 短期給付, その他（UKE を出力しない） |
| labor_insurance_number | 労働保険番号 | String | 14 | Optional |
| business_name | 事業の名称 | String | 200 | Optional |
| business_address | 事業場の所在地 | String | 300 | Optional |
| accident_type | 区分 | String | 10 | Optional, Values: 業務災害, 通勤災害 |
| injured_on | 負傷または発病の日 | Date | - | Optional |
| labor_office | 初回の請求を提出した労働基準監督署 | String | 100 | Optional |
| memo | 備考。請求には記載しない | String | 500 | Optional |

#### Constraints

- 番号類は必須ではない。まだ届いていないときも先に登録し、後で補える

### PATIENT_PUBLIC_SUBSIDY

患者が持つ公費の資格。ドメイン図の PatientPublicSubsidy。

所管：カルテ。書き込み：UC-020。読み取り：UC-035、UC-066。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| public_subsidy_id | 制度 | Long | 19 | Not Null, Foreign Key (PUBLIC_SUBSIDY.id) |
| payer_number | 負担者番号 | String | 8 | Not Null |
| recipient_number | 受給者番号。地方公費ではさらに長いことがある | String | 20 | Optional |
| income_category | 所得区分 | String | 50 | Optional |
| ceiling_amount | 自己負担の上限額。上限額管理票を使う制度だけ登録する | Decimal | 10,2 | Optional, Min: 0, Max: 99999999 |
| valid_from | 開始日 | Date | - | Not Null |
| valid_to | 終了日 | Date | - | Optional |

### OTHER_INSTITUTION_PAYMENT

他の医療機関で支払済みの公費の自己負担額（他一部負担）。

所管：カルテ。書き込み：UC-020。読み取り：UC-066。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_public_subsidy_id | 公費の資格 | Long | 19 | Not Null, Foreign Key (PATIENT_PUBLIC_SUBSIDY.id) |
| paid_on | 日付 | Date | - | Not Null |
| amount | 金額 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |

### INSURANCE_COMBINATION

1 回の会計で使う保険と公費の組合せ。ドメイン図の InsuranceCombination。

所管：カルテ。書き込み：UC-019、UC-020。読み取り：UC-023、UC-029、UC-058、UC-059、UC-064、UC-065、UC-066、UC-068、UC-069、UC-070。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| patient_health_insurance_id | 主保険 | Long | 19 | Optional, Foreign Key (PATIENT_HEALTH_INSURANCE.id) |
| patient_accident_insurance_id | 労災 | Long | 19 | Optional, Foreign Key (PATIENT_ACCIDENT_INSURANCE.id) |
| name | 表示名（例：「協会 + マル障」） | String | 200 | Not Null |
| patient_traffic_accident_id | 事故。事故だけなら自賠責の基準、医療保険もあれば第三者行為、労災もあれば労災で計算する（自賠責） ※ | Long | 19 | Optional, Foreign Key (PATIENT_TRAFFIC_ACCIDENT.id) |

#### Constraints

- 保険も事故も含まないときは自費とする
- 事故だけを含むときは自賠責とする ※

### INSURANCE_COMBINATION_SUBSIDY

組合せに含まれる公費と適用の順序。

所管：カルテ。書き込み：UC-020。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| insurance_combination_id | セット | Long | 19 | Not Null, Foreign Key (INSURANCE_COMBINATION.id) |
| patient_public_subsidy_id | 公費の資格 | Long | 19 | Not Null, Foreign Key (PATIENT_PUBLIC_SUBSIDY.id) |
| priority | 適用の順序 | Integer | 10 | Not Null, Min: 1, Max: 4 |

### PATIENT_CEILING_AMOUNT_APPLICATION

限度額適用認定。ドメイン図の PatientCeilingAmountApplication。

所管：カルテ。書き込み：UC-021。読み取り：UC-058、UC-066。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| income_category | 所得区分 | String | 50 | Not Null, Values: 区分ア, 区分イ, 区分ウ, 区分エ, 区分オ, 区分オ（境）, 現役並みⅠ, 現役並みⅡ, 現役並みⅢ, 一般Ⅰ, 一般Ⅱ, 住民税非課税Ⅰ, 住民税非課税Ⅰ（境）, 住民税非課税Ⅰ（老福）, 住民税非課税Ⅱ |
| is_multiple_applicable | 多数回該当 | Boolean | 1 | Not Null |
| is_long_term | 長期入院該当 | Boolean | 1 | Not Null |
| high_cost_count | 直近 12 か月に上限に達した回数 ※ | Integer | 10 | Optional, Min: 0, Max: 12 |
| valid_from | 開始日 | Date | - | Not Null |
| valid_to | 終了日 | Date | - | Optional |

#### Constraints

- 同じ患者の期間は重ならない
- 2026-08-01 から、70 歳以上の低所得Ⅱにも多数回該当がある ※
- 保険者が変わった後は、多数回該当の回数を最初から数える ※

### PATIENT_BURDEN_EXEMPTION

自己負担の減免・徴収猶予の証明。

所管：カルテ。書き込み：UC-021。読み取り：UC-066。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| kind | 区分。減額は自動では計算しない | String | 10 | Not Null, Values: 減額, 免除, 支払猶予 |
| valid_from | 開始日 | Date | - | Not Null |
| valid_to | 終了日 | Date | - | Optional |

### PATIENT_CARE_INSURANCE

介護保険の認定。登録だけを行い、請求はしない。

所管：カルテ。書き込み：UC-021。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| care_level | 要介護度 | String | 20 | Not Null |
| certification_status | 認定の有無。40 歳以上で登録がないときは不明とする | String | 10 | Not Null, Values: 有, 無, 不明 |
| valid_from | 開始日 | Date | - | Optional |
| valid_to | 終了日 | Date | - | Optional |

## エンティティ：入退院

### PRIOR_HOSPITALIZATION ※

過去 3 か月の他の医療機関での入院。

所管：カルテ。書き込み：UC-022。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| institution_name | 医療機関名 | String | 200 | Not Null |
| institution_code | 医療機関コード | String | 10 | Optional |
| admitted_on | 入院日 | Date | - | Not Null |
| discharged_on | 退院日 | Date | - | Optional |
| disease_name | 傷病名 | String | 300 | Optional |
| fee_kind | 入院料の種類 | String | 100 | Optional |
| selective_days | 選定療養の計算に使う日数 | Integer | 10 | Optional, Min: 0, Max: 9999 |
| is_special_relation | 自院と特別の関係にあるか | Boolean | 1 | Not Null |
| source | 根拠 | String | 20 | Not Null, Values: 退院証明書, 本人・家族, 電話で照会 |

### HOSPITALIZATION

1 回の入院。ドメイン図の Hospitalization。

所管：カルテ。書き込み：UC-022、UC-023、UC-025。読み取り：UC-014、UC-024、UC-026、UC-028、UC-030、UC-034、UC-037、UC-038、UC-039、UC-040、UC-041、UC-042、UC-043、UC-044、UC-045、UC-048、UC-054、UC-055、UC-057、UC-063、UC-065、UC-075、UC-077。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| status | 状態 | String | 20 | Not Null, Values: 入院予定, 入院中, 退院予定, 退院済 |
| admitted_on | 入院日。予定の段階ではなくてもよい | Date | - | Optional |
| discharged_on | 退院日 | Date | - | Optional |
| fee_start_date | 入院起算日。初期値は入院日と同じ | Date | - | Optional |
| start_date_reason | 起算日の理由 ※ | String | 30 | Optional, Values: 新規, 通算, 治癒後の再発, ３月以上の経過, 難病等で１月以上の経過 |
| prior_days | 以前の入院から通算した日数 ※ | Integer | 10 | Optional, Min: 0, Max: 9999 |
| is_community_care_target | 地域包括ケアの算定対象かどうか | Boolean | 1 | Not Null |
| is_over_90_days_exempt | 90 日ルールの例外かどうか | Boolean | 1 | Not Null |
| over_90_days_reason | 例外の理由 | String | 500 | Optional |
| admission_source | 入院元 | String | 50 | Optional |
| admission_source_name | 入院元の名称 | String | 200 | Optional |
| is_emergency | 緊急入院かどうか | Boolean | 1 | Not Null |
| discharge_destination | 退院先 | String | 50 | Optional |
| discharged_at | 退院した日時、または退院予定の日時。時刻が分からなければ空 ※ | DateTime | - | Optional |

#### Constraints

- 入院起算日は入院日より後にできない
- 同じ患者の入院の期間は重ならない
- 退院の日時の日付は、退院日と同じである
- 二人の患者の、同じ病床を使う期間は重ならない（BR-280）

### HOSPITALIZATION_LOCATION

どの病棟・病室にいたかを示す移動歴。

所管：カルテ。書き込み：UC-023、UC-024。読み取り：UC-014、UC-053、UC-064、UC-077。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| hospitalization_id | 入院 | Long | 19 | Not Null, Foreign Key (HOSPITALIZATION.id) |
| ward_id | 病棟 | Long | 19 | Not Null, Foreign Key (WARD.id) |
| room_id | 病室。予定の段階ではなくてもよい | Long | 19 | Optional, Foreign Key (ROOM.id) |
| bed_position | 室内の位置 | Integer | 10 | Optional, Min: 1, Max: 99 |
| moved_at | 移動日時。入院日が未定の予定ではなくてもよい ※ | DateTime | - | Optional |
| is_completed | 完了したか | Boolean | 1 | Not Null |
| room_charge | 変更後の室料差額 | Decimal | 10,2 | Optional, Min: 0, Max: 99999999 |

#### Constraints

- 入院中と退院後は、病棟と病室に必ず値が必要
- 完了した移動には、移動日時と病室が必要 ※

### HOSPITALIZATION_DEPARTMENT

入院中の診療科。ドメイン図の HospitalizationDepartment。

所管：カルテ。書き込み：UC-023、UC-024。読み取り：UC-014、UC-077。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| hospitalization_id | 入院 | Long | 19 | Not Null, Foreign Key (HOSPITALIZATION.id) |
| department_id | 診療科 | Long | 19 | Not Null, Foreign Key (DEPARTMENT.id) |
| doctor_id | 担当医 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| start_date | 開始日（転科日）。入院日が未定の予定ではなくてもよい ※ | Date | - | Optional |
| is_completed | 完了したか。予定の間は、診療科を変えない ※ | Boolean | 1 | Not Null |

### HOSPITALIZATION_INSURANCE

入院の保険組合せ。

所管：カルテ。書き込み：UC-023。読み取り：UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| hospitalization_id | 入院 | Long | 19 | Not Null, Foreign Key (HOSPITALIZATION.id) |
| insurance_combination_id | 保険組合せ | Long | 19 | Not Null, Foreign Key (INSURANCE_COMBINATION.id) |
| start_date | 開始日 | Date | - | Not Null |

#### Constraints

- 設定がないときは自費として計算する
- 入院の登録時は、当日有効な主保険 1 件だけを自動で作成する。後で保険が変わっても自動では変わらない

### OUTSIDE_VISIT ※

入院中の他医療機関受診。

所管：カルテ。書き込み：UC-026。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| hospitalization_id | 入院 | Long | 19 | Not Null, Foreign Key (HOSPITALIZATION.id) |
| visited_on | 受診日 | Date | - | Not Null |
| institution_name | 医療機関名 | String | 200 | Not Null |
| institution_code | 医療機関コード | String | 10 | Optional |
| department_name | 診療科 | String | 100 | Not Null |
| reason | 理由 | String | 500 | Not Null |
| deduction_percent | 入院料の減算の割合 | Integer | 10 | Not Null, Values: 0, 5, 10, 15, 20, 35, 40 |
| settlement | 費用の請求方法 | String | 20 | Not Null, Values: 他院が請求, 当院が請求し合議 |
| includes_bundled_services | 入院料に包括された内容を、相手が算定したか | Boolean | 1 | Optional |
| includes_expensive_scan | PET などの高額な検査をしたか | Boolean | 1 | Optional |
| is_settled_by_agreement | 相手が自分では請求せず、合議で精算するか | Boolean | 1 | Optional |

#### Constraints

相手が算定した内容の 3 つは、すべて値があるか、すべて空である。

## エンティティ：電子カルテ

### CLINICAL_DOCUMENT_TYPE

記録の分類（記録タブ）。入院、看護、リハビリ、手術は固定で、それ以外は独自に作る。

所管：カルテ。書き込み：UC-028。読み取り：UC-012、UC-027、UC-032、UC-033、UC-045、UC-046、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 名称 | String | 100 | Not Null |
| is_fixed | 固定かどうか | Boolean | 1 | Not Null |
| sort_order | 順序 | Integer | 10 | Not Null, Min: 1, Max: 999 |

### RECORD_TEMPLATE

記録用のテンプレート。

所管：カルテ。書き込み：UC-012。読み取り：UC-027、UC-028。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| clinical_document_type_id | 分類 | Long | 19 | Not Null, Foreign Key (CLINICAL_DOCUMENT_TYPE.id) |
| name | 名称 | String | 200 | Not Null |
| content | 内容 | String | - | Not Null |

### CLINICAL_DOCUMENT

1 件の診療記録（文書記録物）。

所管：カルテ。書き込み：UC-027、UC-028、UC-032、UC-033、UC-045、UC-046。読み取り：UC-033、UC-058、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| clinical_document_type_id | 分類。外来診療録には分類がない ※ | Long | 19 | Optional, Foreign Key (CLINICAL_DOCUMENT_TYPE.id) |
| session_id | 外来受診 | Long | 19 | Optional, Foreign Key (SESSION.id) |
| hospitalization_id | 入院 | Long | 19 | Optional, Foreign Key (HOSPITALIZATION.id) |
| author_id | 作成者 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| content | 本文（書式付きの文書） | String | - | Not Null |
| performed_at | 実施日時 | DateTime | - | Not Null |
| status | 状態 | String | 20 | Not Null, Values: 未承認, 承認済, 削除済 |
| format | 書き方の形式（標準仕様 別紙4） ※ | String | 10 | Optional, Values: フリー, SOAP, フォーカス |
| approved_by | 承認した医師 | Long | 19 | Optional, Foreign Key (STAFF.id) |

#### Constraints

- 職員が代行入力した外来診療録は「未承認」とし、医師が承認する

### CLINICAL_DOCUMENT_REVISION

記録の変更履歴。

所管：カルテ。書き込み：UC-027、UC-028。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| clinical_document_id | 記録 | Long | 19 | Not Null, Foreign Key (CLINICAL_DOCUMENT.id) |
| edited_by | 編集者 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| edited_at | 編集日時 | DateTime | - | Not Null |
| content | 当時の本文 | String | - | Not Null |

### EDIT_LOCK ※

編集中のロック。互いの上書きを防ぐ。

所管：カルテ。書き込み：UC-027。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| target_kind | 対象 | String | 20 | Not Null, Values: 診療記録, オーダー |
| target_id | 対象の ID | Long | 19 | Not Null |
| staff_id | 編集者 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| locked_at | 取得した日時、または最後に延ばした日時（BR-493） | DateTime | - | Not Null |

#### Constraints

- 同じ対象に同時に持てるロックは一つだけとする

### PATIENT_DISEASE

患者の傷病名。ドメイン図の PatientReceiptDisease。

所管：カルテ。書き込み：UC-029、UC-045、UC-046、UC-063、UC-089。読み取り：UC-035、UC-041、UC-042、UC-058、UC-068。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| disease_master_id | 病名 | Long | 19 | Not Null, Foreign Key (DISEASE_MASTER.id) |
| display_name | 修飾語を付けた後の名称 | String | 300 | Not Null |
| is_main | 主病かどうか | Boolean | 1 | Not Null |
| is_suspected | 疑いかどうか | Boolean | 1 | Not Null |
| scope | 入外区分 | String | 10 | Not Null, Values: 外来, 入院, 入院・外来 |
| dpc_role | DPC での役割 ※ | String | 30 | Optional, Values: 主傷病, 入院の契機, 医療資源を最も投入, 医療資源を２番目に投入, 入院時併存症, 入院後発症疾患 |
| management_fee | 管理料の対象 | String | 50 | Optional |
| start_date | 開始日 | Date | - | Not Null |
| end_date | 転帰日 | Date | - | Optional |
| outcome | 転帰 | String | 10 | Optional, Values: 治癒, 軽快, 中止, 死亡, 転医 |
| shows_on_receipt | レセプトに載せるか | Boolean | 1 | Not Null |
| is_for_statistics | 統計用の病名かどうか（標準仕様 別紙4） ※ | Boolean | 1 | Optional |
| is_work_related | 職務上の傷病かどうか（標準仕様 別紙4） ※ | String | 10 | Optional, Values: 不明, 職務上, 職務外 |
| insurance_combination_id | 特定の保険のレセプトだけに載せる | Long | 19 | Optional, Foreign Key (INSURANCE_COMBINATION.id) |
| status | 状態 | String | 20 | Not Null, Values: 未承認, 承認済 |
| patient_traffic_accident_id | 原因となった事故（自賠責、BR-367） ※ | Long | 19 | Optional, Foreign Key (PATIENT_TRAFFIC_ACCIDENT.id) |
| is_ended_with_accident | 転帰を、事故の治療の終わりと一緒に付けたか（自賠責、UC-089 A6） ※ | Boolean | 1 | Not Null |

#### Constraints

- 労災保険を選んでいない病名は、労災のレセプトに載らない

### PATIENT_DISEASE_MODIFIER

傷病名の修飾語（例：「急性」「右側」）。

所管：カルテ。書き込み：UC-029。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_disease_id | 傷病名 | Long | 19 | Not Null, Foreign Key (PATIENT_DISEASE.id) |
| modifier_code | 修飾語のコード | String | 10 | Not Null |
| name | 修飾語 | String | 100 | Not Null |
| position | 病名の前に付けるか後に付けるか | String | 10 | Not Null, Values: 接頭語, 接尾語 |
| sort_order | 順序 | Integer | 10 | Not Null, Min: 1, Max: 20 |

### CONFIRMATION_REQUEST

職員が診療録または傷病名を変更した後、担当医に送る確認の依頼。

所管：カルテ。書き込み：UC-027、UC-029、UC-046。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| clinical_document_id | 対象の記録 | Long | 19 | Optional, Foreign Key (CLINICAL_DOCUMENT.id) |
| patient_disease_id | 対象の傷病名 | Long | 19 | Optional, Foreign Key (PATIENT_DISEASE.id) |
| requested_by | 変更した職員 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| doctor_id | 担当医 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| status | 状態 | String | 20 | Not Null, Values: 未確認, 承認済, 破棄済 |
| decided_at | 処理日時 | DateTime | - | Optional |
| previous_content | 変更前の内容。破棄したときに戻す。新しく作ったものなら空 ※ | String | - | Optional |
| edited_at | 職員が最後に変更した日時 ※ | DateTime | - | Optional |

#### Constraints

- 担当医が退職した後は、別の医師が処理する

### MEASUREMENT_CATEGORY

数値と評価の分類（標準分類と独自の分類）。

所管：カルテ。書き込み：UC-030。読み取り：UC-032、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| name | 名称（例：「バイタルサイン」「GLIM基準」） | String | 200 | Not Null |
| is_standard | 標準分類かどうか | Boolean | 1 | Not Null |
| sort_order | 順序 | Integer | 10 | Not Null, Min: 1, Max: 999 |

### MEASUREMENT_ITEM

分類の中の 1 項目。

所管：カルテ。書き込み：UC-030。読み取り：UC-032、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| measurement_category_id | 分類 | Long | 19 | Not Null, Foreign Key (MEASUREMENT_CATEGORY.id) |
| section | セクション | String | 200 | Optional |
| name | 項目名 | String | 200 | Not Null |
| input_type | 入力形式 | String | 20 | Not Null, Values: 文字, 数字, 日付, 日時, 時刻, 単一選択, 複数選択, ファイル, 合計 |
| unit | 単位 | String | 20 | Optional |
| description | 入力時の説明 | String | 500 | Optional |
| decimal_places | 小数点以下の桁数 | Integer | 10 | Optional, Min: 0, Max: 3 |
| accepts_out_of_range | 測定器の「Hi」と「Lo」を受け付けるか。血糖だけに使う（BR-251） ※ | Boolean | 1 | Not Null |
| aggregate_method | 合計の方法 | String | 10 | Optional, Values: 合計, 平均, 最大, 最小 |
| is_visible_by_default | 初期状態で表示するか | Boolean | 1 | Not Null |
| is_required | 必須かどうか | Boolean | 1 | Not Null |
| abolished_on | 廃止日。以後は入力できず、過去の値も変更できない | Date | - | Optional |

#### Constraints

- 入力形式と選択肢は後から変更できず、廃止して作り直す

### MEASUREMENT_ITEM_OPTION

単一選択と複数選択の選択肢。

所管：カルテ。書き込み：UC-030。読み取り：UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| measurement_item_id | 項目 | Long | 19 | Not Null, Foreign Key (MEASUREMENT_ITEM.id) |
| label | 表示 | String | 200 | Not Null |
| score | 点数 | Integer | 10 | Optional, Min: -999, Max: 999 |

### NORMAL_RANGE

年齢区分ごとの正常範囲。変わっても上書きせず、実施した日の範囲で異常を判定する（BR-071）※。

所管：カルテ。書き込み：UC-030。読み取り：UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| measurement_item_id | 項目 | Long | 19 | Not Null, Foreign Key (MEASUREMENT_ITEM.id) |
| age_group | 区分 | String | 10 | Not Null, Values: 成人, 学童, 幼児, 乳児 |
| lower_limit | 下限 | Decimal | 10,2 | Optional |
| upper_limit | 上限 | Decimal | 10,2 | Optional |
| valid_from | 使い始める日 ※ | Date | - | Not Null |
| valid_to | 使い終わる日 ※ | Date | - | Optional |

### PATIENT_MEASUREMENT_ITEM_VISIBILITY

患者ごとに、どの項目を表示するかを決める。

所管：カルテ。書き込み：UC-030。読み取り：UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| measurement_item_id | 項目 | Long | 19 | Not Null, Foreign Key (MEASUREMENT_ITEM.id) |
| is_visible | 表示するか | Boolean | 1 | Not Null |

### MEASUREMENT_RECORD

1 回の入力（数値記録物）。

所管：カルテ。書き込み：UC-030、UC-032。読み取り：UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| measurement_category_id | 分類 | Long | 19 | Not Null, Foreign Key (MEASUREMENT_CATEGORY.id) |
| recorded_at | 記録日時 | DateTime | - | Not Null |
| recorded_by | 入力者 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| updated_by | 最後に編集した職員 | Long | 19 | Optional, Foreign Key (STAFF.id) |
| updated_at | 最後に編集した日時 | DateTime | - | Optional |
| is_deleted | 削除したか | Boolean | 1 | Not Null |

### MEASUREMENT_RECORD_REVISION

数値記録物の変更履歴。直す前の内容を 1 件ずつ残す（BR-235）。

所管：カルテ。書き込み：UC-030。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| measurement_record_id | 記録 | Long | 19 | Not Null, Foreign Key (MEASUREMENT_RECORD.id) |
| edited_by | 編集者 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| edited_at | 編集日時 | DateTime | - | Not Null |
| content | 直す前の記録日時、値、備考 | String | - | Not Null |

### MEASUREMENT_VALUE

1 回の入力に含まれる各項目の値。

所管：カルテ。書き込み：UC-030、UC-032。読み取り：UC-064、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| measurement_record_id | 入力 | Long | 19 | Not Null, Foreign Key (MEASUREMENT_RECORD.id) |
| measurement_item_id | 項目 | Long | 19 | Not Null, Foreign Key (MEASUREMENT_ITEM.id) |
| value | 値 | String | 1000 | Not Null |
| abnormal_flag | 異常の印 | String | 1 | Optional, Values: H, L |
| memo | 備考 | String | 500 | Optional |

### HOSPITALIZATION_MEDICAL_CATEGORY

障害者施設等入院料などに使う医療区分。期間ごとに持つ。

所管：カルテ。書き込み：UC-030。読み取り：UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| hospitalization_id | 入院 | Long | 19 | Not Null, Foreign Key (HOSPITALIZATION.id) |
| target_category | 対象区分 | String | 50 | Not Null |
| medical_category | 医療区分 | Integer | 10 | Not Null, Min: 1, Max: 3 |
| start_date | 開始日 | Date | - | Not Null |
| end_date | 終了日 | Date | - | Optional |

### NURSING_PLAN

患者の看護計画。

所管：カルテ。書き込み：UC-031。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| nursing_problem_id | 看護問題 | Long | 19 | Not Null, Foreign Key (NURSING_PROBLEM.id) |
| plan | 計画の内容 | String | 2000 | Not Null |
| started_at | 開始日時 | DateTime | - | Not Null |
| ended_at | 終了日時 | DateTime | - | Optional |
| end_reason | 終了の理由 | String | 500 | Optional |

#### Constraints

- 再開するとき、終了日時と理由を消す

### AI_DRAFT

AI が音声または記録から作った下書き。

所管：カルテ。書き込み：UC-032、UC-033。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| clinical_document_id | 採用後に作られた記録 | Long | 19 | Optional, Foreign Key (CLINICAL_DOCUMENT.id) |
| kind | 種類 | String | 30 | Not Null, Values: 診察SOAP, 看護記録, リハビリ記録, IC, 退院サマリー, 看護サマリー, リハビリサマリー |
| transcript | 文字起こし | String | - | Optional |
| draft | 下書き | String | - | Not Null |
| status | 状態 ※ | String | 20 | Not Null, Values: 下書き, 確認済, 破棄済 |
| confirmed_by | 確認者 | Long | 19 | Optional, Foreign Key (STAFF.id) |
| confirmed_at | 確認日時 | DateTime | - | Optional |
| vitals | 聞き取ったバイタルサイン。1 行に一つ、「体温=36.5」の形 ※ | String | - | Optional |
| recording_keys | 録音の保存場所。区切りごとに 1 行 ※ | String | - | Optional |
| made_by | 下書きを作ったもの。サマリーは、いつも「見本」※ | String | 20 | Not Null, Values: 本物, 見本, 上限で見本, 応答なしで見本 |

#### Constraints

- 確認者のいない下書きは、正式な記録にできない

## エンティティ：オーダー

### ORDER

医師の指示。ドメイン図の Order。各種オーダーに共通する部分。

所管：オーダー。書き込み：UC-025、UC-034、UC-036、UC-037、UC-038、UC-039、UC-040、UC-041、UC-042、UC-043、UC-044、UC-045、UC-046、UC-047。読み取り：UC-027、UC-049、UC-050、UC-051、UC-052、UC-054、UC-058、UC-063、UC-064、UC-075、UC-076。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| kind | 種類 | String | 20 | Not Null, Values: 処方, 注射, 検体検査, 生体検査, 照射, リハビリ, 食事, 会計依頼, 輸血 |
| scope | 入外区分 | String | 10 | Not Null, Values: 外来, 入院 |
| session_id | 外来受診 | Long | 19 | Optional, Foreign Key (SESSION.id) |
| hospitalization_id | 入院 | Long | 19 | Optional, Foreign Key (HOSPITALIZATION.id) |
| doctor_id | 担当医 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| created_by | 入力者 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| insurance_combination_id | 主保険 | Long | 19 | Optional, Foreign Key (INSURANCE_COMBINATION.id) |
| status | 状態 | String | 20 | Not Null, Values: 未承認, 未受諾, 準備中, 有効, 取消未承認, 取消済, 取消確認済 |
| start_date | 開始日。未定のときは空とし、会計に入れない | Date | - | Optional |
| end_date | 終了日 | Date | - | Optional |
| note | 備考 | String | 1000 | Optional |
| previous_order_id | 変更前のオーダー | Long | 19 | Optional, Foreign Key (ORDER.id) |
| refill_count | 処方箋をリフィルで使える回数 ※ | Integer | 10 | Optional, Min: 1, Max: 3 |

#### Constraints

- 職員が入力したものは「未承認」、医師が入力したものは「未受諾」とする
- 実施記録が 1 件でもあれば編集できない

### ORDER_STATUS_HISTORY

承認、受諾、変更、取消の履歴。

所管：オーダー。書き込み：UC-034、UC-036、UC-037、UC-038、UC-039、UC-040、UC-041、UC-042、UC-043、UC-044、UC-045、UC-046、UC-047。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Foreign Key (ORDER.id) |
| status | 変更後の状態 | String | 20 | Not Null |
| changed_by | 操作者 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| changed_at | 日時 | DateTime | - | Not Null |
| reason | 理由 | String | 500 | Optional |
| changes | 編集したときの、前後の差分 ※ | String | - | Optional |

### ORDER_RP

処方と注射の一つの Rp。剤形、用法、日数が同じものの組。

所管：オーダー。書き込み：UC-034、UC-037、UC-047。読み取り：UC-036、UC-048、UC-058、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Foreign Key (ORDER.id) |
| rp_number | Rp 番号 | Integer | 10 | Not Null, Min: 1, Max: 99 |
| prescription_type | 区分 | String | 10 | Optional, Values: 定期, 臨時, 退院時, 外来 |
| dispensing | 院内か院外か | String | 10 | Optional, Values: 院内, 院外 |
| dosage_form | 剤形 | String | 10 | Not Null, Values: 内用, 外用, 注射 |
| is_as_needed | 頓用かどうか | Boolean | 1 | Not Null |
| dosage_usage_id | 用法 | Long | 19 | Optional, Foreign Key (DOSAGE_USAGE.id) |
| usage_note | 用法の補足、または自由記載の投与方法 | String | 500 | Optional |
| is_excluded_from_polypharmacy | 多剤投与に数えないか（14 日以内の臨時の投薬） | Boolean | 1 | Not Null |
| days | 日数（頓用でない内用薬） | Integer | 10 | Optional, Min: 1, Max: 999 |
| interval_days | 隔日投与のとき、間に空ける日数（標準仕様 別紙4） ※ | Integer | 10 | Optional, Min: 0, Max: 99 |
| dispensing_instruction | 調剤の指示（標準仕様 別紙4） ※ | String | 20 | Optional, Values: 粉砕, 混合, 溶解, 別包 |
| body_site | 外用薬の部位（標準仕様 別紙4） ※ | String | 200 | Optional |
| is_one_dose_package | 一包化するか（Henry では現在、自由コメントに書く） ※ | Boolean | 1 | Optional |
| repeat_count | 回数（頓用の内用薬） | Integer | 10 | Optional, Min: 1, Max: 999 |
| injection_technique | 注射の手技 | String | 50 | Optional |
| infusion_rate | 速度 | String | 50 | Optional |
| is_sliding_scale | スケールによる指示かどうか | Boolean | 1 | Not Null |
| discontinued_from | この日から中止 | Date | - | Optional |
| excess_reason | 貼付剤の枚数または日数が、上限を超える理由 ※ | String | 500 | Optional |

#### Constraints

- 一つの Rp に異なる剤形を混ぜられない
- 内用薬には日数または回数、注射には手技が必要
- 中止日は最後の実施日より後でなければならない
- 内用薬と外用薬には、用法または自由記載の投与方法が必要
- 薬品が 1 種類以上必要で、器材だけにはできない

### ORDER_RP_TIMING ※

一つの Rp の 1 日の中での各回の投与。標準仕様 別紙4 では、内服は最大 10 回、注射は最大 3 回。

所管：オーダー。書き込み：UC-034、UC-037。読み取り：UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_rp_id | Rp | Long | 19 | Not Null, Foreign Key (ORDER_RP.id) |
| timing_number | 何回目か | Integer | 10 | Not Null, Min: 1, Max: 12 |
| scheduled_time | 時刻 | String | 5 | Optional |
| timing | 時点 | String | 10 | Optional, Values: 起床時, 朝, 昼, 夕, 眠前 |

### ORDER_RP_ITEM

Rp の中の薬品または器材。

所管：オーダー。書き込み：UC-034、UC-037。読み取り：UC-035、UC-049、UC-060、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_rp_id | Rp | Long | 19 | Not Null, Foreign Key (ORDER_RP.id) |
| facility_medicine_id | 医薬品 | Long | 19 | Optional, Foreign Key (FACILITY_MEDICINE.id) |
| equipment_master_id | 特定器材 | Long | 19 | Optional, Foreign Key (EQUIPMENT_MASTER.id) |
| dose | 用量 | Decimal | 10,5 | Not Null, Min: 0, Max: 99999 |
| unit | 単位 | String | 20 | Not Null |
| billing_quantity | 医事計算用の数量（標準仕様 別紙4） ※ | Decimal | 10,5 | Optional, Min: 0, Max: 99999 |
| is_brought_in | 持参薬かどうか | Boolean | 1 | Not Null |
| is_ward_stock | 病棟の配置薬かどうか | Boolean | 1 | Not Null |
| generic_substitution | 後発品の指定 | String | 20 | Optional, Values: 変更不可, 患者希望 |
| no_substitution_reason | 後発品に変更できない理由（標準仕様 別紙4） ※ | String | 20 | Optional, Values: 効能効果, 副作用・相互作用, ガイドライン, 剤形, 在庫状況等 |
| selected_treatment_reason | 医療上必要な理由 | String | 500 | Optional |
| comment | 自由コメント。一包化などを書く ※ | String | 500 | Optional |
| is_comment_printed | 自由コメントを処方箋の備考欄に印字するか ※ | Boolean | 1 | Not Null |

#### Constraints

- 「変更不可」と「患者希望」はどちらか一方だけを選べる
- OTC 類似薬の判断は OTC_SIMILAR_JUDGEMENT だけに保存し、ここには重複して持たない ※

### OTC_SIMILAR_JUDGEMENT ※

処方の対象薬について、特別の料金を支払うかどうかの判断。

所管：オーダー。書き込み：UC-035。読み取り：UC-060。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_rp_item_id | 医薬品 | Long | 19 | Not Null, Foreign Key (ORDER_RP_ITEM.id) |
| result | 判断 | String | 5 | Not Null, Values: ○, ― |
| exempt_reason | 支払わない理由 | String | 30 | Optional, Values: 18歳年度末まで, がん, 指定難病・小児慢性, 国の公費, 入院時, 検査・処置・手術, 長期使用, OTCにない効能, 妊婦・授乳婦 |
| evidence | 確認に使ったもの（受給者証、お薬手帳など） | String | 500 | Optional |
| use_started_on | 長期使用のとき、確認できた最も古い使用日 | Date | - | Optional |
| judged_by | 判断した医師 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| judged_at | 日時 | DateTime | - | Not Null |

#### Constraints

- 「―」には理由が必要

### PATIENT_PREGNANCY_ANSWER ※

妊娠と授乳についての回答。確かめるたびに 1 件ずつ足す。

所管：オーダー。書き込み：UC-035。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| answered_on | 回答した日 | Date | - | Not Null |
| pregnancy | 妊娠 | String | 20 | Not Null, Values: していない, 妊娠中, 可能性がある |
| is_lactating | 授乳中か | Boolean | 1 | Not Null |
| method | 確かめた方法 | String | 20 | Not Null, Values: 問診票, 口頭, 母子健康手帳, 診療録 |
| recorded_by | 入力した職員 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| recorded_at | 日時 | DateTime | - | Not Null |

#### Constraints

- 女性の患者だけに登録できる
- 登録した回答は変えられない。間違いは、新しい回答を足して直す

### ELECTRONIC_PRESCRIPTION

電子処方箋管理サービスに登録する処方情報。

所管：オーダー。書き込み：UC-036。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | 処方オーダー | Long | 19 | Not Null, Foreign Key (ORDER.id) |
| issue_type | 発行形態 | String | 20 | Not Null, Values: 電子, 紙（引換番号あり）, 紙（引換番号なし） |
| exchange_number | 引換番号 | String | 20 | Optional |
| signed_by | HPKI 認証をした医師 | Long | 19 | Optional, Foreign Key (STAFF.id) |
| registered_at | 登録日時 | DateTime | - | Optional |
| status | 状態 | String | 20 | Not Null, Values: 登録済, 失敗, 取消済, 再登録により無効 |

### LAB_TEST_ORDER_ITEM

検体検査オーダーの中の 1 項目。

所管：オーダー。書き込み：UC-038。読み取り：UC-075、UC-076。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Foreign Key (ORDER.id) |
| lab_test_master_id | 検査項目 | Long | 19 | Not Null, Foreign Key (LAB_TEST_MASTER.id) |
| is_urgent | 至急かどうか | Boolean | 1 | Not Null |

### PHYSIOLOGICAL_ORDER_ITEM ※

生体検査オーダーの項目。

所管：オーダー。書き込み：UC-039。読み取り：UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Foreign Key (ORDER.id) |
| medical_procedure_master_id | 診療行為 | Long | 19 | Not Null, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| comment | 備考 | String | 500 | Optional |

### IMAGING_ORDER_DETAIL

照射オーダーの内容。

所管：オーダー。書き込み：UC-040。読み取り：UC-058、UC-064、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Unique, Foreign Key (ORDER.id) |
| imaging_device_id | 選んだ装置。古いオーダーは空 ※ | Long | 19 | Optional, Foreign Key (IMAGING_DEVICE.id) |
| modality | 装置。選んだときの名称を残す | String | 50 | Not Null |
| body_part_option_id | 選んだ部位。古いオーダーは空 ※ | Long | 19 | Optional, Foreign Key (IMAGING_OPTION.id) |
| body_part | 部位。選んだときの名称を残す | String | 100 | Not Null |
| laterality | 左右 | String | 10 | Optional, Values: 右, 左, 両側 |
| directions | 方向。複数のときは「、」でつなぐ ※ | String | 200 | Optional |
| image_count | 枚数。エックス線だけに入る（BR-257） ※ | Integer | 10 | Optional, Min: 1, Max: 99 |
| condition | 撮影条件 | String | 200 | Optional |
| contrast_method | 造影の方法（BR-258） ※ | String | 20 | Optional, Values: 点滴注射, 動脈注射, 注腸, その他の注入, 嚥下造影, 手技なし |
| contrast_medicine_id | 造影剤。CT と MRI では、入っていれば造影ありとみなす ※ | Long | 19 | Optional, Foreign Key (FACILITY_MEDICINE.id) |
| contrast_quantity | 造影剤の量（院内の単位） ※ | Decimal | 10,3 | Optional, Min: 0, Max: 999999 |
| supplement | 補足 | String | 500 | Optional |

### REHABILITATION_ORDER_DETAIL

リハビリオーダーの内容。

所管：オーダー。書き込み：UC-041。読み取り：UC-052、UC-064、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Unique, Foreign Key (ORDER.id) |
| disease_category | 疾患別の区分 | String | 20 | Not Null, Values: 心大血管, 脳血管, 廃用症候群, 運動器, 呼吸器 |
| patient_disease_id | 診断名 | Long | 19 | Not Null, Foreign Key (PATIENT_DISEASE.id) |
| start_reason | 起算日の種別 | String | 20 | Not Null, Values: 発症日, 手術日, 急性増悪日, 治療開始日 |
| start_date_for_limit | 起算日 | Date | - | Not Null |
| has_pt | 理学療法 | Boolean | 1 | Not Null |
| has_ot | 作業療法 | Boolean | 1 | Not Null |
| has_st | 言語聴覚療法 | Boolean | 1 | Not Null |
| pt_content | 理学療法の内容と備考 | String | 500 | Optional |
| ot_content | 作業療法の内容と備考 | String | 500 | Optional |
| st_content | 言語聴覚療法の内容と備考 | String | 500 | Optional |
| complication | 合併症 | String | 500 | Optional |
| contraindication | 禁忌・注意事項 | String | 500 | Optional |
| goal | 治療方針・ゴール | String | 1000 | Optional |
| location | 実施場所 | String | 100 | Optional |
| plan_evaluated_on | 計画評価の実施日 | Date | - | Optional |
| addition_target | 早期、初期、急性期、休日の加算の対象か。外来では空。四つは同時に付くので、一つだけを選ぶ形にしない ※ | String | 50 | Optional, Values: 対象, 対象外 |
| addition_start_reason | 加算の起算日の種別 ※ | String | 20 | Optional, Values: 発症日, 手術日, 急性増悪日 |
| acute_state | 前に文字で入力した急性期の状態のうち、記号に分けられなかったもの。新しいオーダーでは空 ※ | String | 100 | Optional |
| addition_start_date | 加算の起算日（心大血管と呼吸器では、7 日目を数えるもとの日。BR-259） | Date | - | Optional |
| early_addition_admission_date | 早期加算に使う入院日。加算の起算日が 2026-06-01 以降のときは必須 | Date | - | Optional |
| previous_admission_date | 転院前の入院日 | Date | - | Optional |
| is_transferred_in | 転院前のリハビリを引き継ぐか | Boolean | 1 | Not Null |

#### Constraints

- 実施記録があるときは取り消せない
- 加算の対象のときは、加算の起算日と種別が必要である ※
- 診断名を変えた後、会計に取り込み済みのコメントは自動では更新されない

### REHABILITATION_ACUTE_PERIOD ※

急性期リハビリテーション加算の対象の状態と、その期間。一つのオーダーにいくつでも登録できる。

所管：オーダー。書き込み：UC-041。読み取り：UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | リハビリオーダー | Long | 19 | Not Null, Foreign Key (ORDER.id) |
| state | 状態の記号（BR-261） | String | 5 | Not Null, Values: ア, イ, ウ, エ |
| is_suspected | 感染症の疑いか。状態がエのときだけ使い、開始日だけを対象にする | Boolean | 1 | Not Null |
| started_on | 開始日 | Date | - | Not Null |
| ended_on | 終了日 | Date | - | Optional |

#### Constraints

- 終了日は開始日より前にできない
- 同じオーダーの同じ状態は、期間が重ならない

### MEAL_ORDER_DETAIL

食事オーダーの内容。

所管：オーダー。書き込み：UC-042。読み取り：UC-025、UC-064、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Unique, Foreign Key (ORDER.id) |
| start_timing | どの食事から始めるか | String | 5 | Not Null, Values: 朝, 昼, 夕 |
| end_timing | どの食事まで続けるか | String | 5 | Optional, Values: 朝, 昼, 夕 |
| diet_item_id | 治療食。名称は項目のマスターから表示する ※ | Long | 19 | Optional, Foreign Key (MEAL_ITEM.id) |
| special_diet_kind | 特別食加算の種類 | String | 30 | Optional, Values: 治療食, 要嚥下調整食 |
| special_diet_disease | 特別食の根拠となる疾病 ※ | String | 100 | Optional |
| is_only_tube_product | 市販の流動食だけを使うか（1 食の金額が異なる） ※ | Boolean | 1 | Not Null |
| staple_item_id | 主食。名称は項目のマスターから表示する ※ | Long | 19 | Optional, Foreign Key (MEAL_ITEM.id) |
| side_item_id | 副食。名称は項目のマスターから表示する ※ | Long | 19 | Optional, Foreign Key (MEAL_ITEM.id) |
| tube_item_id | 経管食。名称は項目のマスターから表示する ※ | Long | 19 | Optional, Foreign Key (MEAL_ITEM.id) |
| drink_item_id | 飲料。名称は項目のマスターから表示する ※ | Long | 19 | Optional, Foreign Key (MEAL_ITEM.id) |
| caution | 注意事項 | String | 500 | Optional |
| is_ended_by_discharge | 退院によって終了日を入れたか。退院を取り消すと、終了日を空に戻す ※ | Boolean | 1 | Not Null |

#### Constraints

- 主食、副食、経管食、飲料から一つ以上が必要。「なし」の項目は数えない

### ACCOUNTING_REQUEST_ITEM

会計依頼の中の実施済みの項目。

所管：オーダー。書き込み：UC-043。読み取り：UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Foreign Key (ORDER.id) |
| medical_procedure_master_id | 診療行為 | Long | 19 | Optional, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| facility_medicine_id | 医薬品 | Long | 19 | Optional, Foreign Key (FACILITY_MEDICINE.id) |
| equipment_master_id | 特定器材 | Long | 19 | Optional, Foreign Key (EQUIPMENT_MASTER.id) |
| non_insured_service_id | 保険外診療 | Long | 19 | Optional, Foreign Key (NON_INSURED_SERVICE.id) |
| quantity | 数量 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999 |
| minutes | 実施した時間（分）。麻酔など、時間で増える加算に使う（BR-528） ※ | Integer | 10 | Optional, Min: 1, Max: 2880 |
| note | 補足 | String | 500 | Optional |

#### Constraints

- 未来の日付は登録できない
- 実施した時間は、診療行為の項目にだけ入れられる ※

### ACCOUNTING_REQUEST_CHOICE ※

会計依頼の中で、値が足りず、診療行為が一つに決まらなかったもの（BR-527）。点数には入らない。

所管：オーダー。書き込み：UC-043。読み取り：UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Foreign Key (ORDER.id) |
| section_code | 区分番号 | String | 20 | Not Null |
| name | 区分の名前 | String | 300 | Not Null |
| choice_values | 書いた値。「名前=値」を 1 行に一つ | String | 1000 | Optional |
| quantity | 数量 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999 |
| note | 補足 | String | 500 | Optional |

### TRANSFUSION_ORDER_DETAIL ※

輸血オーダーの内容（Henry では試作のみ）。

所管：オーダー。書き込み：UC-044。読み取り：UC-015、UC-058、UC-064、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Unique, Foreign Key (ORDER.id) |
| facility_medicine_id | 選んだ血液製剤。古いオーダーは空 ※ | Long | 19 | Optional, Foreign Key (FACILITY_MEDICINE.id) |
| product | 血液製剤。選んだときの名称を残す | String | 100 | Not Null |
| units | 単位数 | Integer | 10 | Not Null, Min: 1, Max: 99 |
| blood_type_confirmed | 血液型が確定しているか | Boolean | 1 | Not Null |
| is_emergency | 緊急かどうか | Boolean | 1 | Not Null |
| consent_file_id | 同意書 | Long | 19 | Optional, Foreign Key (PATIENT_FILE.id) |
| scheduled_time | 予定時刻 ※ | String | 5 | Optional |
| emergency_reason | 緊急の理由 ※ | String | 500 | Optional |

## エンティティ：実施・部門

### TASK

オーダーから展開した、ある時刻に行うべき一つの作業。ドメイン図の Task。

所管：オーダー。書き込み：UC-037、UC-047、UC-049、UC-050。読み取り：UC-048、UC-064、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | オーダー | Long | 19 | Not Null, Foreign Key (ORDER.id) |
| order_rp_id | Rp | Long | 19 | Optional, Foreign Key (ORDER_RP.id) |
| scheduled_date | 予定日 | Date | - | Not Null |
| scheduled_time | 予定時刻 | String | 5 | Optional |
| timing | 時点（朝、夕など） | String | 20 | Optional |
| status | 状態 | String | 20 | Not Null, Values: 未投与, 予定日超過, 実施済, スキップ |

#### Constraints

- タスクはオーダーと分けて保存し、状態は独立して変わる

### BARCODE_LABEL

注射ラベル、リストバンド、ベッドネーム。

所管：オーダー。書き込み：UC-048。読み取り：UC-049。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| kind | 種類 | String | 20 | Not Null, Values: 注射ラベル, リストバンド, ベッドネーム |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| task_id | 対応する投与 | Long | 19 | Optional, Foreign Key (TASK.id) |
| code | バーコードの内容 | String | 50 | Not Null |
| printed_at | 印刷日時 | DateTime | - | Not Null |
| invalidated_at | 無効にした日時 ※ | DateTime | - | Optional |

#### Constraints

- オーダーの変更後、古いラベルは無効になる

### ADMINISTRATION_RECORD

1 回の実施またはスキップの記録。

所管：オーダー。書き込み：UC-037、UC-049、UC-050。読み取り：UC-047、UC-054、UC-064、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| task_id | タスク | Long | 19 | Not Null, Foreign Key (TASK.id) |
| result | 結果 | String | 10 | Not Null, Values: 実施, スキップ |
| performer_id | 実施者 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| performed_at | 実施日時 | DateTime | - | Not Null |
| verified_by_barcode | 三点認証を経たか | Boolean | 1 | Not Null |
| comment | 備考。スキップのときと認証していないときは必須 | String | 1000 | Optional |
| canceled_at | 取消日時 | DateTime | - | Optional |
| cancel_reason | 取消の理由 | String | 500 | Optional |
| canceled_by | 取り消した職員 ※ | Long | 19 | Optional, Foreign Key (STAFF.id) |

#### Constraints

- 実施記録は費用の根拠である。記録漏れは算定漏れになる

### DEPARTMENT_RECEPTION

患者が放射線や検査などの部門に来たときの受付。

所管：オーダー。書き込み：UC-051。読み取り：UC-058、UC-064、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | 照射または検査のオーダー | Long | 19 | Not Null, Foreign Key (ORDER.id) |
| department | 部門 | String | 20 | Not Null, Values: 放射, 検査 |
| received_at | 受付日時 | DateTime | - | Not Null |
| received_by | 受け付けた技師 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| performed_at | 実施日時 | DateTime | - | Optional |
| performed_by | 実施した技師 | Long | 19 | Optional, Foreign Key (STAFF.id) |
| status | 状態 | String | 20 | Not Null, Values: 受付済, 実施済, 取消 |

#### Constraints

- 受付がなければ実施を記録できない ※

### LAB_TEST_RESULT

検体検査の 1 項目の結果。直したときは新しい行を足し、前の行に置き換えた日時を入れる（BR-245）。

所管：オーダー。書き込み：UC-076。読み取り：UC-047、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| lab_test_order_item_id | オーダーの項目 | Long | 19 | Not Null, Foreign Key (LAB_TEST_ORDER_ITEM.id) |
| lab_test_master_id | 結果の項目。親項目をオーダーしたときは子項目 | Long | 19 | Not Null, Foreign Key (LAB_TEST_MASTER.id) |
| value | 値 | String | 100 | Not Null |
| abnormal_flag | 異常の印。検査した日の基準値で判定する | String | 1 | Optional, Values: H, L |
| comment | コメント | String | 500 | Optional |
| source | 入力のしかた ※ | String | 10 | Not Null, Values: 入力, 取り込み |
| entered_by | 入力または取り込みをした職員 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| entered_at | 入力日時 | DateTime | - | Not Null |
| replaced_at | 新しい結果に置き換えた日時 ※ | DateTime | - | Optional |

#### Constraints

- 同じオーダーの項目と結果の項目に、置き換えていない行は一つだけとする
- 親項目には結果を入れない

### REHABILITATION_RECORD

リハビリの実施記録。

所管：オーダー。書き込み：UC-052。読み取り：UC-041、UC-064、UC-075。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| order_id | リハビリオーダー | Long | 19 | Optional, Foreign Key (ORDER.id) |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| therapist_id | 療法士 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| started_at | 開始日時 | DateTime | - | Not Null |
| ended_at | 終了日時 | DateTime | - | Not Null |
| units | 単位数 | Integer | 10 | Not Null, Min: 0, Max: 24 |
| content | 内容 | String | - | Not Null |
| medical_procedure_master_id | 入院のときに選ぶ費用 | Long | 19 | Optional, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| is_deleted | 削除済みかどうか | Boolean | 1 | Not Null |

#### Constraints

- 実施日時はオーダーの期間内でなければならない。終了は開始より前にできない
- 記録のあるオーダーは取り消せず、先に記録を削除する

## エンティティ：施設基準

### NURSING_SHIFT_RECORD ※

看護要員の 1 回の勤務の実績。

所管：レセコン。書き込み：UC-053。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| staff_id | 職員 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| ward_id | 病棟 | Long | 19 | Not Null, Foreign Key (WARD.id) |
| starts_at | 開始 | DateTime | - | Not Null |
| ends_at | 終了 | DateTime | - | Not Null |
| night_minutes | 夜勤帯の分数 | Integer | 10 | Not Null, Min: 0, Max: 960 |
| excluded_minutes | 算入できない分数（病棟以外の勤務など） | Integer | 10 | Not Null, Min: 0, Max: 1440 |
| is_night_only | 夜勤専従かどうか | Boolean | 1 | Not Null |

### WARD_STAFFING_REPORT ※

様式9。病棟ごと、月ごとの看護配置。

所管：レセコン。書き込み：UC-053。読み取り：UC-055。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| ward_id | 病棟 | Long | 19 | Not Null, Foreign Key (WARD.id) |
| year_month | 対象月 | String | 7 | Not Null |
| average_patients | 1 日平均入院患者数 | Integer | 10 | Not Null, Min: 0, Max: 999 |
| nurses_per_day | 1 日看護配置数 | Decimal | 5,1 | Not Null, Min: 0, Max: 999 |
| required_nurses | 必要人数 | Integer | 10 | Not Null, Min: 0, Max: 999 |
| average_night_hours | 月平均夜勤時間 | Decimal | 5,1 | Not Null, Min: 0, Max: 200 |
| status | 状態 | String | 10 | Not Null, Values: 未確定, 確定 |

### NURSING_NEED_ASSESSMENT ※

患者一人・1 日ごとの看護必要度。

所管：レセコン。書き込み：UC-054。読み取り：UC-055。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| hospitalization_id | 入院 | Long | 19 | Not Null, Foreign Key (HOSPITALIZATION.id) |
| date | 日付 | Date | - | Not Null |
| b_detail | B の各項目に入力した状態と介助 | String | 1000 | Optional |
| a_points | A 得点 | Integer | 10 | Not Null, Min: 0, Max: 20 |
| b_points | B 得点。今日評価しなくてよいときは前回を引き継ぐ | Integer | 10 | Not Null, Min: 0, Max: 20 |
| c_points | C 得点 | Integer | 10 | Not Null, Min: 0, Max: 20 |
| meets_standard | 基準に該当するか | Boolean | 1 | Not Null |
| excluded_reason | 対象外の理由 | String | 30 | Optional, Values: 15歳未満, 産科, 短期滞在手術, その他 |
| assessed_by | 評価者 | Long | 19 | Optional, Foreign Key (STAFF.id) |

#### Constraints

- 同じ患者の同じ日は 1 件だけとする

### FACILITY_CRITERION_RESULT ※

自院の 1 か月分の計算結果。

所管：レセコン。書き込み：UC-054、UC-055。読み取り：UC-056。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| facility_criterion_id | 条件 | Long | 19 | Not Null, Foreign Key (FACILITY_CRITERION.id) |
| ward_id | 対象の病棟 | Long | 19 | Optional, Foreign Key (WARD.id) |
| year_month | 対象月 | String | 7 | Not Null |
| numerator | 分子 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| denominator | 分母 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| value | 結果 | Decimal | 10,3 | Not Null, Min: 0, Max: 999999 |
| judgement | 判断 | String | 20 | Not Null, Values: 適合, 一時的変動, 不適合 |
| decision | 対応 | String | 20 | Optional, Values: 経過観察, 改善, 変更届 |

### FACILITY_STANDARD

医療機関が地方厚生局に届け出る施設基準。特定の加算を算定できるかどうかを決める。

所管：レセコン。書き込み：UC-055、UC-056。読み取り：UC-053、UC-058、UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| ward_id | 適用する病棟 | Long | 19 | Optional, Foreign Key (WARD.id) |
| name | 施設基準の名称 | String | 200 | Not Null |
| notation | 略称（例：「療養１」「感染対策１」） ※ | String | 50 | Optional |
| nursing_ratio | 看護配置の区分。患者何人に看護職員 1 人か（7 対 1 なら 7） ※ | Integer | 10 | Optional, Min: 1, Max: 30 |
| nursing_need_type | 看護必要度の評価票の種類。切り替えは 4 月と 10 月だけにできる（BR-138） ※ | String | 1 | Optional, Values: Ⅰ, Ⅱ |
| covered_notations | この届出で算定できる、同じグループのほかの区分の略称。改行で区切る（BR-143） ※ | String | 500 | Optional |
| previous_standard_id | 変更の届出で置き換えた、前の施設基準 ※ | Long | 19 | Optional, Foreign Key (FACILITY_STANDARD.id) |
| submitted_on | 提出日 ※ | Date | - | Optional |
| returned_reason | 補正または不受理の理由 ※ | String | 500 | Optional |
| copy_storage_key | 届出書と添付資料の写しの場所（BR-145） ※ | String | 500 | Optional |
| acceptance_number | 受理番号 ※ | String | 20 | Optional |
| accepted_on | 受理日 ※ | Date | - | Optional |
| status | 届出の状態 ※ | String | 20 | Optional, Values: 準備中, 審査中, 受理, 停止中, 辞退 |
| transitional_until | 経過措置の期限 ※ | Date | - | Optional |
| suspended_from | 算定を止める最初の月（データの提出遅れなど） ※ | String | 7 | Optional |
| suspended_to | 算定を止める最後の月 ※ | String | 7 | Optional |
| valid_from | 開始日 | Date | - | Not Null |
| valid_to | 終了日 | Date | - | Optional |

#### Constraints

- 受理番号を得た後でなければ、関連する加算を自動で算定できない ※
- 開始日は受理日で決まる。月末までの受理は翌月 1 日、当月の最初の開庁日の受理は当月 1 日とする ※

### FACILITY_TASK ※

届出に関する用件と期限（再届出、定例報告、変更の届出、実績報告）。

所管：レセコン。書き込み：UC-055。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| facility_standard_id | 施設基準 | Long | 19 | Optional, Foreign Key (FACILITY_STANDARD.id) |
| kind | 種類 | String | 30 | Not Null, Values: 経過措置の再届出, ８月の定例報告, 変更届, 実績報告 |
| form_number | 様式の番号 | String | 20 | Optional |
| due_on | 提出期限 | Date | - | Not Null |
| grace_until | 猶予される提出日 | Date | - | Optional |
| completed_on | 完了日 | Date | - | Optional |
| staff_id | 担当者 | Long | 19 | Optional, Foreign Key (STAFF.id) |

## エンティティ：外来会計

### UNINSURED_CONSENT ※

保険外費用の説明と同意。

所管：レセコン。書き込み：UC-057。読み取り：UC-015。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| non_insured_service_id | 費用 | Long | 19 | Not Null, Foreign Key (NON_INSURED_SERVICE.id) |
| hospitalization_id | 入院 | Long | 19 | Optional, Foreign Key (HOSPITALIZATION.id) |
| room_id | 差額ベッドの病室 ※ | Long | 19 | Optional, Foreign Key (ROOM.id) |
| amount | 説明した金額（税込）。変わると、同意は無効になる ※ | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| explained_at | 説明した日時 | DateTime | - | Not Null |
| explained_by | 説明した人 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| consented_on | 同意日 | Date | - | Optional |
| consent_file_id | 同意書 | Long | 19 | Optional, Foreign Key (PATIENT_FILE.id) |
| not_collected_reason | 徴収しない理由 | String | 500 | Optional |
| revoked_on | 取消日 | Date | - | Optional |

#### Constraints

- 同意日がなければ請求できない

### COST_SYNC_REQUEST

臨床の記録を費用に変える 1 回の依頼。ドメイン図の CostSyncRequest。

所管：レセコン。書き込み：UC-027、UC-058、UC-064、UC-065。読み取り：UC-049。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| target_from | 対象の開始日 | Date | - | Not Null |
| target_to | 対象の終了日 | Date | - | Not Null |
| trigger | きっかけ | String | 20 | Not Null, Values: 毎日未明, 手動, 診察終了 |
| requested_at | 日時 | DateTime | - | Not Null |

### COST_INVOCATION

オーダーや記録から求めた「計上すべき費用」の中間データ。ドメイン図の CostInvocation。

所管：レセコン。書き込み：UC-027、UC-049、UC-058、UC-064。読み取り：UC-059、UC-065。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| cost_sync_request_id | 請求 | Long | 19 | Not Null, Foreign Key (COST_SYNC_REQUEST.id) |
| source_kind | 根拠 | String | 20 | Not Null, Values: オーダー, 実施記録, 文書記録物, 数値記録物, 病棟の設定 |
| source_id | 元データの ID | Long | 19 | Not Null |
| service_date | 実施日 | Date | - | Not Null |
| declined_session_id | 他の診療科のオーダーを、会計に取り込まないと決めた受付（UC-027 A5）。取り込んだときは空 ※ | Long | 19 | Optional, Foreign Key (SESSION.id) |

### COST_SYNC_CONFLICT

自動で決められない競合。ドメイン図の CostSyncConflict。

所管：レセコン。書き込み：UC-058、UC-059、UC-064、UC-065。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| cost_invocation_id | 中間データ | Long | 19 | Not Null, Foreign Key (COST_INVOCATION.id) |
| reason | 理由 | String | 200 | Not Null, Values: 入院の重複, 手動入力との重複, 取り込み後のオーダー変更 |
| resolution | 対応の方法 | String | 30 | Optional, Values: 会計に取り込む, 初期化して取り込み直す, 取り込まない, 変更を確認済み |
| is_resolved | 解決したか | Boolean | 1 | Not Null |

### SESSION_ACCOUNTING

1 回の外来受診の会計。

所管：レセコン。書き込み：UC-058、UC-059。読み取り：UC-009、UC-068、UC-069。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| session_id | 受診 | Long | 19 | Not Null, Unique, Foreign Key (SESSION.id) |
| status | 状態 | String | 20 | Not Null, Values: 未確定, 確定, 要再確定 |
| confirmed_at | 確定日時 | DateTime | - | Optional |
| visit_kind | 診察の区分。基本診療料の自動算定に使う ※ | String | 10 | Not Null, Values: 初診, 再診, なし |
| is_visit_kind_chosen | 職員が診察の区分を自分で選んだか（BR-486） ※ | Boolean | 1 | Not Null, Default: false |

### CALCULATION_UNIT

算定単位。一緒に計算し、一緒にレセプトに載せる組。

所管：レセコン。書き込み：UC-058、UC-064、UC-065。読み取り：UC-059、UC-060、UC-066、UC-068、UC-069。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| session_accounting_id | 外来会計 | Long | 19 | Optional, Foreign Key (SESSION_ACCOUNTING.id) |
| cost_calendar_id | コストカレンダー | Long | 19 | Optional, Foreign Key (COST_CALENDAR.id) |
| insurance_combination_id | 適用する保険 | Long | 19 | Not Null, Foreign Key (INSURANCE_COMBINATION.id) |
| department_id | 診療科 | Long | 19 | Optional, Foreign Key (DEPARTMENT.id) |
| category_code | 診療識別（11 初診～92 特定入院料） | String | 3 | Not Null |
| claim_type | 包括の有無 | String | 30 | Not Null, Values: 自動, 常に出来高, 入院料に包括, 算定しない |
| is_auto_calculated | 自動で算定したか（★） | Boolean | 1 | Not Null |
| cost_invocation_id | 根拠 | Long | 19 | Optional, Foreign Key (COST_INVOCATION.id) |
| times | 回数。内服薬では日数 ※ | Integer | 10 | Not Null, Min: 1, Max: 999 |
| points | 1 回の点数。減算ではマイナスになる ※ | Integer | 10 | Not Null |
| accident_site | 労災の処置、手術、リハビリに倍率を掛ける部位（BR-214）。対象でなければ空 ※ | String | 10 | Optional, Values: 四肢, 手 |
| fee_amount | 労災と自賠責の、金額の項目の 1 回の額。食事は含まない（BR-301、自賠責） ※ | Decimal | 12,2 | Not Null, Min: 0 |
| medicine_points | 自賠責の、薬剤等の欄に入る 1 回の点数。points に含む（BR-322） ※ | Integer | 10 | Not Null, Min: 0 |

#### Constraints

- 必ず外来会計とコストカレンダーのどちらか一方に属する
- コメントだけの算定単位は摘要欄にだけ送り、実日数には数えない

### CALCULATION_ITEM

算定単位の中の 1 項目。

所管：レセコン。書き込み：UC-058、UC-064、UC-065。読み取り：UC-069。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| calculation_unit_id | 算定単位 | Long | 19 | Not Null, Foreign Key (CALCULATION_UNIT.id) |
| medical_procedure_master_id | 診療行為 | Long | 19 | Optional, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| medicine_master_id | 医薬品 | Long | 19 | Optional, Foreign Key (MEDICINE_MASTER.id) |
| equipment_master_id | 特定器材 | Long | 19 | Optional, Foreign Key (EQUIPMENT_MASTER.id) |
| comment_master_id | コメント | Long | 19 | Optional, Foreign Key (COMMENT_MASTER.id) |
| non_insured_service_id | 保険外診療 | Long | 19 | Optional, Foreign Key (NON_INSURED_SERVICE.id) |
| meal_fee_id | 食事と生活療養の費用 ※ | Long | 19 | Optional, Foreign Key (MEAL_FEE.id) |
| unit_price | 取り込んだときの単価（税込）。室料差額、食事、労災と自賠責の金額の項目に使い、後で単価が変わっても変えない（BR-187） ※ | Decimal | 10,2 | Optional, Min: 0, Max: 9999999 |
| quantity | 数量 | Decimal | 10,5 | Not Null, Min: 0, Max: 99999 |
| comment_value | コメントに記入した値 | String | 500 | Optional |
| bundled_by | 何に包括されているか ※ | String | 20 | Optional, Values: 入院料, DPC, 管理料, 手術, なし, まとめ, 回数の上限 |
| is_brought_in | 持参薬かどうか ※ | Boolean | 1 | Not Null |
| origin | どのように入ったか。取り込み直しても「手動」は残る ※ | String | 10 | Not Null, Values: 取り込み, 自動, 手動 |
| special_charge | 特別の料金の種類。あれば、保険の点数は残りの価格で計算する ※ | String | 20 | Optional, Values: 一部保険外療養, 長期収載品 |
| rate_percent | 点数に掛ける割合（80 は 100 分の 80）。同じ部位の 2 種類目の写真診断などに入り、職員が外せる（BR-266、BR-267） ※ | Integer | 10 | Optional, Min: 1, Max: 100 |
| accident_fee_item_id | 労災と自賠責だけの項目（自賠責） ※ | Long | 19 | Optional, Foreign Key (ACCIDENT_FEE_ITEM.id) |
| statement_column | 自賠責の明細書の欄。自賠責の分だけが持つ（自賠責） ※ | String | 10 | Optional, Values: 技術, 薬剤等, 診察, その他, 食事 |
| is_column_manual | 職員が欄を選び直したか。選び直した欄は、計算し直しても変えない（自賠責） ※ | Boolean | 1 | Optional |

#### Constraints

- 診療行為、医薬品、特定器材、コメント、保険外診療、食事、労災と自賠責だけの項目のうち、どれか一つを参照する。労災と自賠責だけの項目に置き換えたとき（BR-302）は、元の診療行為または食事への参照も残す ※

### ACCOUNTING_PROBLEM_REPORT

会計の問題の報告。ドメイン図の CostCalendarProblemReport。

所管：レセコン。書き込み：UC-058、UC-064、UC-065。読み取り：UC-059。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| session_accounting_id | 外来会計 | Long | 19 | Optional, Foreign Key (SESSION_ACCOUNTING.id) |
| cost_calendar_id | コストカレンダー | Long | 19 | Optional, Foreign Key (COST_CALENDAR.id) |
| severity | 重要度 | String | 20 | Not Null, Values: 赤（確定できない）, 黄（請求に問題のおそれ）, 青（要確認） |
| message | 内容 | String | 500 | Not Null |
| service_date | 日付 | Date | - | Optional |
| is_dismissed | 解決済みの印があるか | Boolean | 1 | Not Null |

### ACCOUNTING_REVISION

会計の変更履歴。

所管：レセコン。書き込み：UC-059、UC-065。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| session_accounting_id | 外来会計 | Long | 19 | Optional, Foreign Key (SESSION_ACCOUNTING.id) |
| cost_calendar_id | コストカレンダー | Long | 19 | Optional, Foreign Key (COST_CALENDAR.id) |
| edited_by | 操作者 | Long | 19 | Optional, Foreign Key (STAFF.id) |
| edited_at | 日時 | DateTime | - | Not Null |
| trigger | きっかけ | String | 30 | Not Null, Values: 確定して請求, 自動取り込み, 編集, 自動算定, 手動取り込み, 初期化して取り込み直し |
| point_difference | 前回との点数の差 | Integer | 10 | Not Null |
| snapshot | 当時の内容 | String | - | Not Null |

### CALCULATION_HISTORY

過去にいつ何を算定したか。回数制限の判定に使う。ドメイン図の CalculationHistory。

所管：レセコン。書き込み：UC-059、UC-064。読み取り：UC-058。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| medical_procedure_master_id | 診療行為 | Long | 19 | Not Null, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| calculated_on | 算定日 | Date | - | Not Null |
| scope | 入外 | String | 10 | Not Null, Values: 外来, 入院 |
| is_dpc_bundled | DPC の点数に含まれた項目か。点数には入っていない。退院した月の外来で、月 1 回の点数を数えるために残す（BR-531） ※ | Boolean | 1 | Not Null |

### INVOICE

患者への請求。ドメイン図の SessionInvoice と HospitalizationInvoice に当たる。

所管：レセコン。書き込み：UC-059、UC-061、UC-066、UC-067。読み取り：UC-060、UC-062。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| session_accounting_id | 外来会計 | Long | 19 | Optional, Foreign Key (SESSION_ACCOUNTING.id) |
| cost_calendar_id | コストカレンダー | Long | 19 | Optional, Foreign Key (COST_CALENDAR.id) |
| issued_on | 請求日 | Date | - | Not Null |
| total_points | 合計点数 | Integer | 10 | Not Null, Min: 0, Max: 99999999 |
| insurance_amount | 保険診療の請求額 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| meal_amount | 食事と生活療養の標準負担額。外来では 0 ※ | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| private_amount | 保険外の請求額 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| discount_amount | 割引 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| overridden_amount | 手動で書き換えた負担額。レセプトには影響しない | Decimal | 10,2 | Optional, Min: 0, Max: 99999999 |
| overridden_meal_amount | 手動で書き換えた食事の標準負担額 | Decimal | 10,2 | Optional, Min: 0, Max: 99999999 |
| status | 状態 | String | 20 | Not Null, Values: 作成済（未確定）, 確定済, 請求後変更, 取消済 |
| excluded_from_collection | 以後の回収・返金をしないか | Boolean | 1 | Not Null |

#### Constraints

- 10 円単位に四捨五入する
- 自賠責の分は 1 円単位とする（BR-326） ※

### PARTIAL_UNINSURED_CHARGE ※

処方ごとの特別の料金。

所管：レセコン。書き込み：UC-060。読み取り：UC-061。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| invoice_id | 請求 | Long | 19 | Not Null, Foreign Key (INVOICE.id) |
| kind | 種類 | String | 20 | Not Null, Values: 一部保険外療養, 長期収載品 |
| raw_amount | 端数処理前の合計 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| amount | 端数処理後の金額 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| tax_amount | 消費税。一部保険外療養は 0 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |

#### Constraints

- 10 円未満は 10 円に切り上げる。10 円以上は一の位を四捨五入する（長期収載品も 2027-03-01 から同じ）
- 高額療養費の合計に含めない

### BATCH_SETTLEMENT

外来の一括精算。一人の患者の一定期間の未収をまとめる。

所管：レセコン。書き込み：UC-062。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| period_from | 開始日 | Date | - | Not Null |
| period_to | 終了日 | Date | - | Not Null |
| total_amount | 合計 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| settled_at | 精算日時 | DateTime | - | Not Null |
| canceled_at | 取消日時 | DateTime | - | Optional |

#### Constraints

- 全額未収の会計だけを含み、取り消すときは一括した分をすべて取り消す

### PAYMENT

領収。ドメイン図の HospitalizationPayment に当たる。

所管：レセコン。書き込み：UC-060、UC-061、UC-062、UC-067。読み取り：UC-059。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| invoice_id | 請求 | Long | 19 | Not Null, Foreign Key (INVOICE.id) |
| payment_method_id | 支払方法 | Long | 19 | Optional, Foreign Key (PAYMENT_METHOD.id) |
| batch_settlement_id | 一括精算 | Long | 19 | Optional, Foreign Key (BATCH_SETTLEMENT.id) |
| amount | 金額。取消のときはマイナス | Decimal | 10,2 | Not Null, Min: -99999999, Max: 99999999 |
| paid_at | 領収日時 | DateTime | - | Not Null |
| received_by | 登録者 | Long | 19 | Optional, Foreign Key (STAFF.id) |
| canceled_payment_id | 取り消した領収。取消のマイナスの領収だけが持つ ※ | Long | 19 | Optional, Unique, Foreign Key (PAYMENT.id) |

#### Constraints

- 領収の合計が請求より少なければ「未収」、多ければ「過入」とする
- 0 円の領収と自動精算機の領収には支払方法がない
- 削除後は元に戻せず、履歴も残らない

## エンティティ：入院会計

### DPC_CODING ※

1 回の入院の分類の決定。

所管：レセコン。書き込み：UC-063。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| hospitalization_id | 入院 | Long | 19 | Not Null, Foreign Key (HOSPITALIZATION.id) |
| dpc_classification_id | 分類 | Long | 19 | Optional, Foreign Key (DPC_CLASSIFICATION.id) |
| decided_by | 決定した医師 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| status | 状態 | String | 10 | Not Null, Values: 暫定, 確定 |
| period_start | 包括の計算の起算日 | Date | - | Not Null |
| is_same_series | 7 日以内の前回の入院と合わせて 1 回とみなすか | Boolean | 1 | Not Null |
| fee_for_service_reason | 出来高に切り替える理由のコード（01～11） | String | 2 | Optional |
| decided_at | 決定日時 | DateTime | - | Not Null |

#### Constraints

- 出来高の理由があるときは、医科点数表で計算する
- 病名が症状名（R コード）などの定められた場合に当たるときは確定できない

### DPC_MONTHLY_AMOUNT ※

1 か月分の包括部分と、退院月の調整。

所管：レセコン。書き込み：UC-063。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| dpc_coding_id | 分類の決定 | Long | 19 | Not Null, Foreign Key (DPC_CODING.id) |
| year_month | 診療月 | String | 7 | Not Null |
| days_1 | 入院期間Ⅰの日数 | Integer | 10 | Not Null, Min: 0, Max: 31 |
| days_2 | 入院期間Ⅱの日数 | Integer | 10 | Not Null, Min: 0, Max: 31 |
| days_3 | 入院期間Ⅲの日数 | Integer | 10 | Not Null, Min: 0, Max: 31 |
| points | 係数を掛けた後の点数 | Integer | 10 | Not Null, Min: 0, Max: 99999999 |
| adjustment_points | 分類が変わったときのこの月への調整 | Integer | 10 | Optional, Min: -99999999, Max: 99999999 |

#### Constraints

- 1 点未満を四捨五入する
- 調整の合計はすべて退院月に請求する

### COST_CALENDAR

入院 1 か月分の会計（コストカレンダー）。ドメイン図の CostCalendar。

所管：レセコン。書き込み：UC-023、UC-065。読み取り：UC-009、UC-025、UC-064、UC-066、UC-067、UC-069。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| hospitalization_id | 入院 | Long | 19 | Not Null, Foreign Key (HOSPITALIZATION.id) |
| year_month | 診療月 | String | 7 | Not Null |
| is_locked | ロックしているか | Boolean | 1 | Not Null |

#### Constraints

- 同じ入院の同じ月は 1 件だけとする

### COST_SYNC_JOB_ENTRY

処理の進み具合。ドメイン図の CostSyncJobEntry。

所管：レセコン。書き込み：UC-064。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| cost_sync_request_id | 請求 | Long | 19 | Not Null, Foreign Key (COST_SYNC_REQUEST.id) |
| status | 状態 | String | 20 | Not Null, Values: 待機, 処理中, 完了, 失敗 |
| finished_at | 完了日時 | DateTime | - | Optional |

### CALCULATION_DAILY_COUNT

カレンダーのある日の回数。

所管：レセコン。書き込み：UC-064、UC-065。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| calculation_unit_id | 算定単位 | Long | 19 | Not Null, Foreign Key (CALCULATION_UNIT.id) |
| service_date | 日付 | Date | - | Not Null |
| count | 回数 | Integer | 10 | Not Null, Min: 0, Max: 99 |

### MONTHLY_BURDEN_AMOUNT

入院 1 か月分の患者負担額。ドメイン図の MonthlyHospitalizationPatientBurdenAmount。

所管：レセコン。書き込み：UC-066。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| cost_calendar_id | コストカレンダー | Long | 19 | Not Null, Foreign Key (COST_CALENDAR.id) |
| insurance_combination_id | 保険組合せ | Long | 19 | Not Null, Foreign Key (INSURANCE_COMBINATION.id) |
| total_points | 合計点数 | Integer | 10 | Not Null, Min: 0, Max: 99999999 |
| insurance_burden | 保険診療の自己負担 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| meal_burden | 食事・生活療養の自己負担 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |
| private_burden | 自費の金額 | Decimal | 10,2 | Not Null, Min: 0, Max: 99999999 |

### INVOICE_BATCH

入院の請求、領収、印刷の一括処理。

所管：レセコン。書き込み：UC-066、UC-067。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| requested_by | 操作者 | Long | 19 | Not Null, Foreign Key (STAFF.id) |
| kind | 種類 | String | 10 | Not Null, Values: 請求, 領収, 印刷 |
| status | 状態 | String | 20 | Not Null, Values: 処理中, 完了, 中断 |
| started_at | 開始日時 | DateTime | - | Not Null |
| finished_at | 終了日時 | DateTime | - | Optional |
| payment_method_id | 一括領収の支払方法。0 円だけの領収ではなくてもよい ※ | Long | 19 | Optional, Foreign Key (PAYMENT_METHOD.id) |
| paid_at | 一括領収の領収日時 ※ | DateTime | - | Optional |

### INVOICE_BATCH_ITEM

一括処理の中の 1 件。

所管：レセコン。書き込み：UC-066、UC-067。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| invoice_batch_id | 一括処理 | Long | 19 | Not Null, Foreign Key (INVOICE_BATCH.id) |
| cost_calendar_id | コストカレンダー | Long | 19 | Not Null, Foreign Key (COST_CALENDAR.id) |
| result | 結果 | String | 10 | Not Null, Values: 成功, 失敗, 未処理 |
| error_message | 失敗の原因 | String | 500 | Optional |

#### Constraints

- 中断したとき、処理済みのものは残す

## エンティティ：レセプト・請求

### RECEIPT

患者一人・1 か月・保険 1 種類ごとの診療報酬明細書（レセプト）。

所管：レセコン。書き込み：UC-068、UC-069、UC-070。読み取り：UC-071、UC-072、UC-073。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| insurance_combination_id | 保険組合せ | Long | 19 | Not Null, Foreign Key (INSURANCE_COMBINATION.id) |
| treatment_month | 診療月 | String | 7 | Not Null |
| scope | 入外 | String | 10 | Not Null, Values: 外来, 入院 |
| status | 状態 | String | 20 | Not Null, Values: 通常, 請求保留, システム保留, 保留解除 |
| claim_month | 実際に請求する月 | String | 7 | Optional |
| actual_days | 実日数 | Integer | 10 | Not Null, Min: 0, Max: 31 |
| total_points | 合計点数 | Integer | 10 | Not Null, Min: 0, Max: 99999999 |
| period_start | このレセプトの最初の日。特記事項が月の途中で始まるときに分ける（BR-198） ※ | Date | - | Not Null |
| period_end | このレセプトの最後の日 ※ | Date | - | Not Null |
| uke_file_id | 最後に入れた請求用のファイル。まだ請求していなければ空 ※ | Long | 19 | Optional, Foreign Key (UKE_FILE.id) |

#### Constraints

- 保留中に保険を変更すると、自動で「システム保留」になる

### RECEIPT_REMARKS_COLUMN

摘要欄のコメント。ドメイン図の ReceiptRemarksColumn。

所管：レセコン。書き込み：UC-026、UC-068。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| comment_master_id | 選択式コメント | Long | 19 | Optional, Foreign Key (COMMENT_MASTER.id) |
| insurance_combination_id | 特定の保険のレセプトだけに載せる | Long | 19 | Optional, Foreign Key (INSURANCE_COMBINATION.id) |
| text | 内容 | String | 1000 | Not Null |
| scope | 入外 | String | 10 | Not Null, Values: 外来, 入院 |
| month_from | 開始月 | String | 7 | Not Null |
| month_to | 終了月 | String | 7 | Optional |
| hospitalization_id | 他医療機関受診（UC-026）から自動で作ったときの入院 ※ | Long | 19 | Optional, Foreign Key (HOSPITALIZATION.id) |
| order_id | 処方（UC-034 A4）から自動で作ったときのオーダー ※ | Long | 19 | Optional, Foreign Key (ORDER.id) |

### SYMPTOM_DESCRIPTION

症状詳記。ドメイン図の SymptomDescription。

所管：レセコン。書き込み：UC-068。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| insurance_combination_id | 特定の保険のレセプトだけに載せる | Long | 19 | Optional, Foreign Key (INSURANCE_COMBINATION.id) |
| category | 詳記の区分。四つの項目はすべて必須 | String | 50 | Not Null |
| text | 内容 | String | 2000 | Not Null |
| scope | 入外 | String | 10 | Not Null, Values: 外来, 入院 |
| month_from | 開始月 | String | 7 | Not Null |
| month_to | 終了月 | String | 7 | Optional |

### RECEIPT_SPECIAL_NOTE

特記事項。

所管：レセコン。書き込み：UC-068。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_id | 患者 | Long | 19 | Not Null, Foreign Key (PATIENT.id) |
| code | コード（例：「10 第三」「09 施」） | String | 5 | Not Null |
| start_date | 開始日 | Date | - | Not Null |
| end_date | 終了日 | Date | - | Optional |
| accident_payment_route_id | 支払方法から自動で作った特記事項のとき、その支払方法（自賠責） ※ | Long | 19 | Optional, Foreign Key (ACCIDENT_PAYMENT_ROUTE.id) |

#### Constraints

- 月の途中で始まるときは、同じ月のレセプトを 2 件に分ける
- 70 歳以上の一般所得では、システムが自動で付ける

### UKE_FILE

請求ファイル（UKE）。

所管：レセコン。書き込み：UC-069、UC-071、UC-072。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| claim_month | 請求月 | String | 7 | Not Null |
| payer | 提出先 | String | 20 | Not Null, Values: 社会保険, 国民健康保険, 労災 |
| purpose | 用途 | String | 10 | Not Null, Values: 請求用, 点検用 |
| scope | 範囲 | String | 20 | Not Null, Values: 入外両方, 入院のみ, 外来のみ |
| labor_office | 労災の提出先（労働基準監督署） | String | 100 | Optional |
| file_name | ファイル名（例：RECEIPTC.UKE） | String | 100 | Not Null |
| storage_key | S3 でのファイル（Shift_JIS）の場所。作成が終わるまで空 ※ | String | 500 | Optional |
| status | 状態。差戻しは、受理のときにエラーが見つかったもの ※ | String | 10 | Not Null, Values: 作成中, 作成済, 失敗, 提出済, 受理, 差戻し |
| receipt_count | 入れたレセプトの件数 ※ | Integer | 10 | Not Null, Min: 0 |
| total_points | 入れたレセプトの合計点数 ※ | Long | 19 | Not Null, Min: 0 |
| submitted_at | オンライン請求システムで提出した日時 ※ | DateTime | - | Optional |
| result_message | 作成に失敗した理由、または受理の検査の結果 ※ | String | 1000 | Optional |
| return_file_id | 再請求のもとになった返戻ファイル。最初の請求では空 ※ | Long | 19 | Optional, Foreign Key (RETURN_FILE.id) |
| generated_at | 作成日時 | DateTime | - | Not Null |

#### Constraints

- 点検用は院外処方を含み、請求には使えない

### UKE_GENERATION_ERROR

UKE の作成時に見つかった問題。

所管：レセコン。書き込み：UC-069、UC-072。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| uke_file_id | ファイル | Long | 19 | Not Null, Foreign Key (UKE_FILE.id) |
| patient_id | 患者 | Long | 19 | Optional, Foreign Key (PATIENT.id) |
| kind | 種類。「記録不可」は、ファイルに書けない内容があるもの ※ | String | 50 | Not Null, Values: 外来請求未確定, 入院請求未確定, 未取込オーダー, 入院保険組合せ未登録, 保険無効, 公費無効, 算定日なし, 必須コメントなし, 記録不可 |
| message | 内容 | String | 500 | Not Null |

### RETURN_FILE

審査支払機関からダウンロードした返戻ファイル。

所管：レセコン。書き込み：UC-071。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| kind | 種類 | String | 10 | Not Null, Values: 原審査（HEN）, 再審査（SAH） |
| treatment_month | 診療月。いくつもあるときは、最も古い月 ※ | String | 7 | Not Null |
| payer | 保険 | String | 20 | Not Null, Values: 社会保険, 国民健康保険 |
| processed_month | 審査支払機関が返戻した年月 ※ | String | 7 | Not Null |
| content_hash | 同じファイルを見分けるための、内容のハッシュ（SHA-256） ※ | String | 64 | Not Null, Unique（医療機関ごと） |
| storage_key | S3 での元のファイルの場所。再請求で、履歴をそのまま書き写す ※ | String | 500 | Not Null |
| uploaded_at | アップロード日時 | DateTime | - | Not Null |
| submitted_at | 再請求の提出日時 | DateTime | - | Optional |

#### Constraints

- 内容がまったく同じファイルは再度アップロードできず、削除もできない

### RETURN_REASON

差し戻されたレセプトの理由 1 件分。

所管：レセコン。書き込み：UC-071。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| return_file_id | 返戻ファイル | Long | 19 | Not Null, Foreign Key (RETURN_FILE.id) |
| receipt_id | 元のレセプト | Long | 19 | Optional, Foreign Key (RECEIPT.id) |
| scope | 入外 | String | 10 | Not Null, Values: 外来, 入院 |
| reason | 理由 | String | 1000 | Not Null |
| is_fixed | 修正済かどうか | Boolean | 1 | Not Null |
| receipt_number | 返戻ファイルの中のレセプト番号 ※ | Integer | 10 | Not Null, Min: 1 |
| treatment_month | レセプトの診療月 ※ | String | 7 | Not Null |
| patient_name | ファイルに書かれた氏名。元のレセプトが見つからないときに示す ※ | String | 100 | Not Null |
| code | 返戻事由コード ※ | String | 5 | Optional |
| uke_file_id | 最後に出力した再請求ファイル ※ | Long | 19 | Optional, Foreign Key (UKE_FILE.id) |

#### Constraints

- すべての理由が修正済の患者だけを再請求に出力する

### ACCIDENT_INSURANCE_MONTH

労災保険の診療月ごとの内容。

所管：レセコン。書き込み：UC-072。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| patient_accident_insurance_id | 労災保険 | Long | 19 | Not Null, Foreign Key (PATIENT_ACCIDENT_INSURANCE.id) |
| year_month | 診療月 | String | 7 | Not Null |
| scope | 区分 | String | 10 | Not Null, Values: 入外共通, 外来, 入院 |
| outcome | 転帰 | String | 20 | Not Null |
| period_start | 療養期間の初日 | Date | - | Not Null |
| period_end | 療養期間の末日 | Date | - | Not Null |
| actual_days | 診療実日数 | Integer | 10 | Optional, Min: 0, Max: 31 |
| new_or_continued | 新継再別 | String | 20 | Not Null |
| claim_count | 請求回数 | Integer | 10 | Not Null, Min: 1, Max: 999 |

#### Constraints

- 同じ労災保険・同じ月・同じ区分は 1 件だけとする
- 診療月は負傷した月より前にも、当月より後にもできない。保存後は削除できない
- 自動入力では、転帰と新継再別を前月から引き継ぎ、請求回数に 1 を足す

### REVIEW_NOTICE ※

審査支払機関から届く通知。

所管：レセコン。書き込み：UC-073。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| kind | 種類 | String | 30 | Not Null, Values: 受付処理結果, 増減点連絡書, 資格確認結果連絡書, 枝番特定結果, 支払通知 |
| claim_month | 請求月 | String | 7 | Not Null |
| payer | 提出先 | String | 20 | Not Null, Values: 社会保険, 国民健康保険 |
| storage_key | S3 でのダウンロードしたファイルの場所 ※ | String | 500 | Not Null |
| received_at | 取得日時 | DateTime | - | Not Null |
| content_hash | 同じファイルを二重に取り込まないための、内容のハッシュ ※ | String | 64 | Not Null, Unique |
| paid_amount | 支払通知に書かれた、支払が確定した額 ※ | Decimal | 12,2 | Optional |

### REVIEW_ADJUSTMENT ※

レセプトの変更箇所 1 件分。

所管：レセコン。書き込み：UC-073。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| review_notice_id | 通知 | Long | 19 | Not Null, Foreign Key (REVIEW_NOTICE.id) |
| receipt_id | レセプト | Long | 19 | Optional, Foreign Key (RECEIPT.id) |
| medical_procedure_master_id | 診療行為 | Long | 19 | Optional, Foreign Key (MEDICAL_PROCEDURE_MASTER.id) |
| point_difference | 増減した点数 | Integer | 10 | Not Null, Min: -99999999, Max: 99999999 |
| reason_code | 理由のコード | String | 5 | Optional |
| reason | 理由 | String | 500 | Optional |
| new_insurer_number | 変更先の保険者番号 | String | 8 | Optional |
| new_symbol | 変更先の記号 ※ | String | 50 | Optional |
| new_number | 変更先の番号 ※ | String | 50 | Optional |
| insurer_changed_on | 変更先の保険が始まる日 ※ | Date | - | Optional |
| is_insurance_confirmed | 変更先の保険を職員が確認し、患者の保険に反映したか（A2） ※ | Boolean | 1 | Not Null |
| patient_number | 通知に書かれた患者番号（カルテ番号） ※ | String | 20 | Optional |
| patient_name | 通知に書かれた氏名。元のレセプトが見つからないときに示す ※ | String | 100 | Not Null |
| treatment_month | レセプトの診療月 ※ | String | 7 | Not Null |
| scope | 入外 ※ | String | 10 | Not Null, Values: 外来, 入院 |
| item_name | 通知に書かれた項目の名前 ※ | String | 200 | Optional |
| doctor_id | 項目を算定した受診またはオーダーの担当医。減点の集計に使う ※ | Long | 19 | Optional, Foreign Key (STAFF.id) |
| decision | 対応 | String | 20 | Not Null, Values: 未処理, 受け入れ, 再審査, 修正して再請求 |

### REASSESSMENT_REQUEST ※

再審査の申出と請求の取下げ。

所管：レセコン。書き込み：UC-073。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| receipt_id | レセプト | Long | 19 | Not Null, Foreign Key (RECEIPT.id) |
| review_adjustment_id | 再審査を求める変更箇所。取下げでは空 ※ | Long | 19 | Optional, Foreign Key (REVIEW_ADJUSTMENT.id) |
| kind | 種類 | String | 10 | Not Null, Values: 再審査, 取下げ |
| reason | 理由 | String | 2000 | Not Null |
| status | 状態 | String | 10 | Not Null, Values: 作成中, 申出中, 結果済 |
| submitted_on | 申出日 | Date | - | Optional |
| result | 結果 | String | 20 | Optional, Values: 復活, 原審どおり, 取下げ済 |

## 共通部分 ※

業務のデータではなく、仕組みのための表。エンティティの数には含めない。

### JOB_QUEUE ※

逆方向の通知と裏側の処理に使うキュー（C-002）。患者の情報は入れず、番号だけを入れる。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関 | Long | 19 | Not Null, Foreign Key (MEDICAL_INSTITUTION.id) |
| topic | 仕事の種類 | String | 50 | Not Null |
| target_id | 対象の番号 | Long | 19 | Not Null |
| enqueued_at | 入れた日時 | DateTime | - | Not Null |
| finished_at | 終わった日時 | DateTime | - | Optional |
| attempts | 試した回数 | Integer | 10 | Not Null |
| last_error | 最後のエラーの種類 | String | 500 | Optional |

### OPERATION_LOG ※

アクセスと操作の記録（NFR-019）。追加だけができ、変更と削除はできない。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| medical_institution_id | 医療機関。ログイン前は空 | Long | 19 | Optional, Foreign Key (MEDICAL_INSTITUTION.id) |
| staff_id | 操作した職員。ログイン前は空 | Long | 19 | Optional, Foreign Key (STAFF.id) |
| operation | 操作の名前 | String | 200 | Not Null |
| is_succeeded | 成功したかどうか | Boolean | 1 | Not Null |
| occurred_at | 日時 | DateTime | - | Not Null |

### AI_USAGE ※

本物の AI を使った回数（インフラ計画 9.1）。サーバー全体で数えるので、医療機関に分けない。前の日の行は、次に数えるときに消す。

| 属性 | 説明 | データ型 | 長さ/精度 | 検証ルール |
|---|---|---|---|---|
| id | 識別用の番号 | Long | 19 | Primary Key, Sequence |
| counted_on | 数えた日。朝 5 時に次の日に変わる | Date | - | Not Null |
| ai_function | 機能 | String | 20 | Not Null, Values: 音声から記録, 薬の写真, 手引き |
| visitor | 使った人。ブラウザごとの UUID か、職員の番号 | String | 50 | Not Null |
| used_count | 回数 | Integer | 10 | Not Null |

#### Constraints

- 数えた日、機能、使った人の組は重ならない
