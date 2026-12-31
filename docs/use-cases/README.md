# Henry ユースケース（Use Cases）v1.0

> 形式：AI Unified Process（AIUP）。まず PlantUML のユースケース図、次にユースケースごとの仕様を示す。仕様は、概要、事前条件、主成功シナリオ、代替フロー、事後条件、業務ルールからなる。

**読み方**

- ユースケースは順番に並べている。あるユースケースが使うデータは、すべてそれより番号の小さいユースケースが先に書き込んでいる。例外は、後から足した UC-074 と UC-076 である。UC-074 は UC-034 より先に、UC-076 は UC-075 より先に実装する。
- 印のない内容は、Henry のヘルプセンター、記事、講演資料に基づく。※ が付いた内容は補足である。タイトルに ※ が付いたユースケースは、現行の点数表、告示、通知に基づく。
- ユースケースの分け方と名称、番号、手順の順序、「ゴール」の欄はすべて ※ であり、行ごとには印を付けない。
- 手順の中の「職員」「担当者」は、そのユースケースの主アクターを指す。
- 「書き込むエンティティ」は追加または変更し、「読み取るエンティティ」は参照だけを行う。名称は[エンティティモデル](../entity-model.md)を参照。
- 「相手側システム」は、アプリ内のシミュレーターで代替する。
- 画面に出る用語（例：「未受諾」）は、Henry の表記に合わせる。

**状態**：本プロジェクトの進み具合を表し、開発者が更新する。Open は未着手、In Progress は作業中、Implemented は実装とテストの完了を表す。v1.0 の時点ではすべて Open である。

## ユースケース一覧

| 領域 | ユースケース | 主アクター | 対応する要求 |
|---|---|---|---|
| 医療機関・アカウント | [UC-001 医療機関、病棟、病室を設定する](UC-001-configure-hospital-wards-rooms.md) | システム管理者 | FR-001 |
| 医療機関・アカウント | [UC-002 アカウントと権限を管理する](UC-002-manage-accounts-permissions.md) | システム管理者 | FR-002 |
| 医療機関・アカウント | [UC-003 ログインする](UC-003-log-in.md) | 職員 | FR-003 |
| 国のマスター・算定ルール | [UC-004 国のマスターを取り込む](UC-004-import-national-master-data.md) | マスター担当者 | FR-004 |
| 国のマスター・算定ルール | [UC-005 算定ルールを登録する※](UC-005-register-calculation-rules.md) | マスター担当者 | FR-005、FR-006 |
| 国のマスター・算定ルール | [UC-006 自己負担と特別の料金の基準を更新する※](UC-006-update-copayment-special-fee-standards.md) | マスター担当者 | FR-007 |
| 国のマスター・算定ルール | [UC-007 公費制度を登録する※](UC-007-register-public-expense-programs.md) | マスター担当者 | FR-008 |
| 国のマスター・算定ルール | [UC-008 DPC マスターを更新する※](UC-008-update-dpc-master-data.md) | マスター担当者 | FR-009 |
| 国のマスター・算定ルール | [UC-009 公式の計算例で版を確定する※](UC-009-finalize-version-with-official-examples.md) | マスター担当者 | FR-010 |
| 院内マスター | [UC-010 院内マスターを管理する](UC-010-maintain-hospital-master-data.md) | システム管理者、薬剤師 | FR-011、FR-012 |
| 院内マスター | [UC-011 検査項目を管理する](UC-011-manage-lab-test-items.md) | 検査技師 | FR-013 |
| 院内マスター | [UC-012 テンプレートとセットを管理する](UC-012-manage-templates-order-sets.md) | 医師、システム管理者 | FR-014、FR-040、FR-066 |
| 院内マスター | [UC-013 定期処方の締切を設定する](UC-013-set-regular-prescription-deadlines.md) | 薬剤師、医師 | FR-015 |
| 患者・受付 | [UC-014 患者を登録する](UC-014-register-patient.md) | 医事課職員 | FR-016 |
| 患者・受付 | [UC-015 患者ファイルを保存する](UC-015-store-patient-files.md) | 職員 | FR-017 |
| 患者・受付 | [UC-016 外来患者を受け付ける](UC-016-receive-outpatient.md) | 医事課職員 | FR-018 |
| 患者・受付 | [UC-074 アレルギーと感染症を登録する](UC-074-register-allergies-infections.md) | 医師、看護師 | FR-130 |
| 保険・資格 | [UC-017 保険資格を確認する](UC-017-verify-insurance-eligibility.md) | 医事課職員 | FR-019、FR-020、FR-021 |
| 保険・資格 | [UC-018 資格情報がないまま受け付ける※](UC-018-receive-without-eligibility-info.md) | 医事課職員 | FR-022 |
| 保険・資格 | [UC-019 医療保険を登録する](UC-019-register-medical-insurance.md) | 医事課職員 | FR-023、FR-024、FR-025 |
| 保険・資格 | [UC-020 公費を登録する](UC-020-register-public-expense.md) | 医事課職員 | FR-026、FR-027、FR-028 |
| 保険・資格 | [UC-021 限度額、減免、介護保険を登録する](UC-021-register-limits-reductions-care-insurance.md) | 医事課職員 | FR-029、FR-030、FR-031 |
| 入退院 | [UC-022 過去の入院を確認する※](UC-022-check-past-hospitalizations.md) | 医事課職員 | FR-032 |
| 入退院 | [UC-023 入院を登録する](UC-023-register-admission.md) | 病棟職員 | FR-033 |
| 入退院 | [UC-024 転棟、転室、転科を登録する](UC-024-register-transfer.md) | 病棟職員 | FR-034、FR-035 |
| 入退院 | [UC-025 退院を登録する](UC-025-register-discharge.md) | 病棟職員 | FR-036 |
| 入退院 | [UC-026 他医療機関の受診を登録する※](UC-026-register-visit-to-other-hospital.md) | 病棟職員 | FR-037 |
| 入退院 | [UC-077 病棟の状況を見る](UC-077-view-ward-status.md) | 病棟職員 | FR-133 |
| 電子カルテ | [UC-027 外来診療録を書く](UC-027-write-outpatient-record.md) | 医師 | FR-038、FR-039、FR-040、FR-041、FR-042、FR-043 |
| 電子カルテ | [UC-028 入院記録を書く](UC-028-write-inpatient-record.md) | 医師、看護師、療法士 | FR-040、FR-044、FR-045 |
| 電子カルテ | [UC-029 傷病名を登録する](UC-029-register-diagnosis.md) | 医師 | FR-046 |
| 電子カルテ | [UC-030 バイタルサインと評価を記録する](UC-030-record-vitals-assessments.md) | 看護師 | FR-047、FR-048、FR-049、FR-050 |
| 電子カルテ | [UC-031 看護計画を作成する](UC-031-create-nursing-care-plan.md) | 看護師 | FR-051 |
| 電子カルテ | [UC-032 音声から記録を作成する](UC-032-generate-record-from-voice.md) | 医師、看護師、療法士 | FR-052 |
| 電子カルテ | [UC-033 サマリーを作成する](UC-033-generate-summary.md) | 医師、看護師、療法士 | FR-053 |
| オーダー | [UC-034 処方を出す](UC-034-order-prescription.md) | 医師 | FR-054 |
| オーダー | [UC-035 OTC 類似薬の費用を判断する※](UC-035-determine-otc-equivalent-drug-fee.md) | 医師 | FR-055 |
| オーダー | [UC-036 電子処方箋を発行する](UC-036-issue-electronic-prescription.md) | 医師 | FR-056 |
| オーダー | [UC-037 注射をオーダーする](UC-037-order-injection.md) | 医師 | FR-057 |
| オーダー | [UC-038 検体検査をオーダーする](UC-038-order-specimen-test.md) | 医師 | FR-058 |
| オーダー | [UC-039 生体検査をオーダーする](UC-039-order-physiological-test.md) | 医師 | FR-059、FR-060 |
| オーダー | [UC-040 照射をオーダーする](UC-040-order-imaging.md) | 医師 | FR-061 |
| オーダー | [UC-041 リハビリをオーダーする](UC-041-order-rehabilitation.md) | 医師 | FR-062 |
| オーダー | [UC-042 食事をオーダーする](UC-042-order-meals.md) | 医師 | FR-063 |
| オーダー | [UC-043 会計依頼を登録する](UC-043-register-billing-request.md) | 看護師 | FR-064 |
| オーダー | [UC-044 輸血をオーダーする](UC-044-order-transfusion.md) | 医師 | FR-065 |
| オーダー | [UC-045 セットを使ってオーダーする](UC-045-order-with-order-set.md) | 医師 | FR-066 |
| オーダー | [UC-046 オーダーを承認・受諾する](UC-046-approve-accept-orders.md) | 医師、各部門の職員 | FR-060、FR-067、FR-068、FR-069 |
| オーダー | [UC-047 オーダーを変更・中止・取消する](UC-047-change-stop-cancel-orders.md) | 医師 | FR-060、FR-070 |
| 実施・部門 | [UC-048 ラベルとリストバンドを印刷する](UC-048-print-labels-wristbands.md) | 薬剤師、看護師 | FR-071 |
| 実施・部門 | [UC-049 注射を実施する](UC-049-administer-injection.md) | 看護師 | FR-072、FR-073、FR-074 |
| 実施・部門 | [UC-050 未実施を記録する、または実施を取り消す](UC-050-record-not-done-or-cancel-administration.md) | 看護師 | FR-074、FR-075 |
| 実施・部門 | [UC-051 部門の検査を受け付け、記録する](UC-051-receive-record-department-tests.md) | 放射線技師、検査技師 | FR-076 |
| 実施・部門 | [UC-052 リハビリの実施を記録する](UC-052-record-rehabilitation.md) | 療法士 | FR-077 |
| 実施・部門 | [UC-075 患者のカレンダーを見る](UC-075-view-patient-calendar.md) | 看護師、医師 | FR-131 |
| 実施・部門 | [UC-076 検体検査の結果を記録し、確認する](UC-076-record-and-view-lab-results.md) | 検査技師 | FR-132 |
| 施設基準 | [UC-053 様式9 を作成する※](UC-053-prepare-form-9.md) | 看護部長 | FR-078 |
| 施設基準 | [UC-054 看護必要度を評価する※](UC-054-assess-nursing-necessity.md) | 看護師 | FR-079、FR-080 |
| 施設基準 | [UC-055 施設基準の実績を確認する※](UC-055-check-facility-criteria-results.md) | 時間（毎月 1 日） | FR-081、FR-082、FR-083 |
| 施設基準 | [UC-056 施設基準の届出を登録する※](UC-056-register-facility-criteria-notification.md) | 医事課職員 | FR-084 |
| 外来会計 | [UC-057 保険外費用の同意を得る※](UC-057-obtain-consent-for-uninsured-fees.md) | 医事課職員、病棟職員 | FR-085 |
| 外来会計 | [UC-058 外来会計を算定する](UC-058-calculate-outpatient-bill.md) | 医事課職員 | FR-086、FR-087、FR-088、FR-089 |
| 外来会計 | [UC-059 外来会計を確定する](UC-059-finalize-outpatient-bill.md) | 医事課職員 | FR-090、FR-091、FR-092、FR-093 |
| 外来会計 | [UC-060 薬の特別の料金を徴収する※](UC-060-collect-special-drug-fee.md) | 医事課職員 | FR-094、FR-095 |
| 外来会計 | [UC-061 外来費用を領収する](UC-061-receive-outpatient-payment.md) | 医事課職員 | FR-096、FR-097、FR-098 |
| 外来会計 | [UC-062 複数回の外来を一括で精算する](UC-062-settle-multiple-outpatient-visits.md) | 医事課職員 | FR-099 |
| 入院会計 | [UC-063 DPC 分類を決定する※](UC-063-decide-dpc-classification.md) | 医師 | FR-100、FR-101、FR-102、FR-103 |
| 入院会計 | [UC-064 入院費用を毎日取り込む](UC-064-post-daily-inpatient-costs.md) | 時間（毎日 3 時） | FR-104、FR-105、FR-106、FR-107、FR-108 |
| 入院会計 | [UC-065 コストカレンダーを編集する](UC-065-edit-cost-calendar.md) | 医事課職員 | FR-093、FR-109、FR-110、FR-111、FR-112、FR-113 |
| 入院会計 | [UC-066 入院請求を作成する](UC-066-create-inpatient-invoice.md) | 医事課職員 | FR-114、FR-115、FR-116、FR-117 |
| 入院会計 | [UC-067 入院費用を領収する](UC-067-receive-inpatient-payment.md) | 医事課職員 | FR-096、FR-118、FR-119 |
| レセプト・請求 | [UC-068 レセプトを点検する](UC-068-check-claims.md) | 医事課職員 | FR-120、FR-121 |
| レセプト・請求 | [UC-069 請求ファイルを作成する](UC-069-create-claim-file.md) | 医事課職員 | FR-122、FR-123 |
| レセプト・請求 | [UC-070 保留して翌月以降に請求する](UC-070-hold-and-claim-next-month.md) | 医事課職員 | FR-124 |
| レセプト・請求 | [UC-071 返戻を処理する](UC-071-handle-returned-claims.md) | 医事課職員 | FR-125 |
| レセプト・請求 | [UC-072 労災を請求する](UC-072-claim-workers-compensation.md) | 医事課職員 | FR-126 |
| レセプト・請求 | [UC-073 審査支払機関の通知を処理する※](UC-073-process-review-agency-notices.md) | 医事課職員 | FR-127、FR-128、FR-129 |

自賠責（交通事故の診療費）の UC-078～089 は、[自賠責 補足文書](../kurasecon-medi-jibaiseki-v1.0.md)の 4 章にまとめた ※。既存のユースケースに足した内容は、それぞれの「業務ルール」に、BR-364～368 とこの文書へのリンクで示す。

算定ナビ（診察と病棟に出す算定の手がかり）の UC-090～095 は、[算定ナビ 補足文書](../kurasecon-medi-santei-navi-v1.0.md)の 4 章にまとめた ※。既存のユースケースに足した内容は、同じ文書の 5 章（BR-431～433）にまとめた。

## ユースケース図

領域ごとに 1 枚ある。左が主アクター、右が協力者または相手側システムである。図の元データは `diagrams/` にある `.puml`（PlantUML）で、変更したら `.png` を作り直す。

### ユースケース図：医療機関・アカウント

![ユースケース図：医療機関・アカウント](diagrams/uc_01.png)

### ユースケース図：国のマスター・算定ルール

![ユースケース図：国のマスター・算定ルール](diagrams/uc_02.png)

### ユースケース図：院内マスター

![ユースケース図：院内マスター](diagrams/uc_03.png)

### ユースケース図：患者・受付

![ユースケース図：患者・受付](diagrams/uc_04.png)

### ユースケース図：保険・資格

![ユースケース図：保険・資格](diagrams/uc_05.png)

### ユースケース図：入退院

![ユースケース図：入退院](diagrams/uc_06.png)

### ユースケース図：電子カルテ

![ユースケース図：電子カルテ](diagrams/uc_07.png)

### ユースケース図：オーダー

![ユースケース図：オーダー](diagrams/uc_08.png)

### ユースケース図：実施・部門

![ユースケース図：実施・部門](diagrams/uc_09.png)

### ユースケース図：施設基準

![ユースケース図：施設基準](diagrams/uc_10.png)

### ユースケース図：外来会計

![ユースケース図：外来会計](diagrams/uc_11.png)

### ユースケース図：入院会計

![ユースケース図：入院会計](diagrams/uc_12.png)

### ユースケース図：レセプト・請求

![ユースケース図：レセプト・請求](diagrams/uc_13.png)
