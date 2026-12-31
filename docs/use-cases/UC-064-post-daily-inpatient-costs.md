# UC-064：入院費用を毎日取り込む

## 概要

| 項目 | 内容 |
|---|---|
| ユースケース ID | UC-064 |
| 領域 | 入院会計 |
| 主アクター | 時間（毎日 3 時） |
| 協力者 | 医事課職員 |
| ゴール | 医事課が毎朝、前日の費用を点検できる |
| 状態 | Implemented |
| 対応する要求 | FR-104 毎日の自動取り込み、FR-105 入院料の自動算定、FR-106 室料差額、FR-107 食事と生活療養の費用※、FR-108 取り込みの競合 |
| 書き込むエンティティ | COST_SYNC_REQUEST、COST_INVOCATION、COST_SYNC_CONFLICT、CALCULATION_UNIT、CALCULATION_ITEM、ACCOUNTING_PROBLEM_REPORT、CALCULATION_HISTORY、COST_SYNC_JOB_ENTRY、CALCULATION_DAILY_COUNT |
| 読み取るエンティティ | ROOM、SCORE_TABLE_REVISION、MEDICAL_PROCEDURE_MASTER、CALCULATION_RULE、MEAL_FEE、NON_INSURED_SERVICE、PATIENT、INSURANCE_COMBINATION、HOSPITALIZATION_LOCATION、HOSPITALIZATION_INSURANCE、MEASUREMENT_VALUE、HOSPITALIZATION_MEDICAL_CATEGORY、ORDER、MEAL_ORDER_DETAIL、TASK、ADMINISTRATION_RECORD、DEPARTMENT_RECEPTION、REHABILITATION_RECORD、FACILITY_STANDARD、COST_CALENDAR、ORDER_COST_RULE、COMMENT_MASTER、IMAGING_ORDER_DETAIL、IMAGING_DEVICE、IMAGING_OPTION、TRANSFUSION_ORDER_DETAIL、FACILITY_MEDICINE、REHABILITATION_ORDER_DETAIL、REHABILITATION_ACUTE_PERIOD |

## 事前条件

- 患者が入院中である

## 主成功シナリオ

1. 時刻が 3 時になる。
2. システムは前日のオーダー、実施記録、評価、病棟の設定を読み取る。
3. システムは計上すべき費用を求め、コストカレンダーに書き込む。
4. システムは入院料、加算、食事の費用、室料差額を自動で算定する。
5. システムは問題の報告を作成する。

## 代替フロー

**A1：処理に失敗した**（手順 2）

1. システムは失敗を記録し、後で手動で取り込み直せるようにする ※
2. ユースケースを終了する

**A2：どの入院に計上するかを決められない**（手順 3）

1. システムは競合として一覧にし、医事課の処理を待つ
2. 手順 4 に戻る

**A3：カレンダーがロックされている**（手順 3）

1. システムはカレンダーを変更しない
2. ユースケースを終了する

## 事後条件

- 成功：前日の費用がカレンダーに表示される
- 失敗：カレンダーは変わらない

## 業務ルール

- **BR-178 取り込みの後**：取り込んだ後に変更されたオーダーは自動では反映されず、問題の報告にだけ表示される
- **BR-179 いつ取り込むか**：処方は開始日の翌日、注射は 1 日分ずつ毎日、検査・照射・食事・会計依頼は実施日の翌日に取り込む。照射と輸血の費用は、外来と同じ決まりで求める（BR-265～268）
- **BR-180 食事の延長と短縮**：取り込んだ後に期間を変更しても、自動では追加も削除もしない
- **BR-181 地域包括ケア**：入院後 60 日以内は自動で算定し、超えると警告を表示する
- **BR-182 90 日以上**：特定入院基本料に切り替える。期間の例外と理由は別に登録する
- **BR-183 食事の費用※**：食事（Ⅰ）と（Ⅱ）、特別食、食堂の条件で計算する。2026-06-01 から食事（Ⅰ）は 1 食 730 円、（Ⅱ）は 596 円である。患者は所得区分に応じた標準負担額を支払う
- **BR-269 リハビリの加算**：早期、初期、急性期、休日の加算は、実施の記録の日ごとに判断する（BR-104、BR-259～262）。疾患別リハビリテーション料と同じ算定単位に、その日の単位数と同じ数量で付ける。加算の診療行為は、疾患別の区分ごとに分かれている。加算の起算日の種別と、急性期の対象の状態に合う選択式コメントも付ける（[点数と計算の根拠](../score-references.md) の第 6 節）
- **事故の分※**：DPC の病院でも出来高で計算する（BR-329、[自賠責 補足文書](../kurasecon-medi-jibaiseki-v1.0.md)）
