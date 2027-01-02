"use client";

import { useState } from "react";
import { FormDialog, type FormField, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { FilterSelect } from "@/components/filter-select";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { RecordRequirementSection } from "@/features/hints/record-requirements";
import { graphql } from "@/gql";
import type { CalculationRuleInput, CalculationRulePageQuery, CopyCalculationRulesMutation } from "@/gql/graphql";
import { useAction, useData, useDataList } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { ALL } from "@/lib/use-url-filters";
import { procedureField } from "./code-field";
import { MasterSection, PAGE_SIZE } from "./master-section";
import { MasterTabs } from "./master-tabs";
import { flag, isYes, numberOrNull, numberText, textOrNull } from "./master-values";
import { useCan } from "./permissions";
import { FacilityCriterionSection, NursingNeedItemSection } from "./requirement-sections";
import { OrderCostRuleSection } from "./order-cost-rules";
import { readOnlyReason, RevisionPicker } from "./revision-picker";
import type { Revision } from "./revisions";

const RULES = graphql(`
  query CalculationRulePage(
    $revisionId: Long!
    $page: Int!
    $size: Int!
    $keyword: String
    $ruleType: CalculationRuleRuleType
  ) {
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
`);

const RULE_FIELDS = graphql(`
  query RuleFields($ruleType: CalculationRuleRuleType!) {
    ruleFields(ruleType: $ruleType) {
      name
      isRequired
      meaning
    }
  }
`);

const REGISTER = graphql(`
  mutation RegisterCalculationRule($input: CalculationRuleInput!) {
    registerCalculationRule(input: $input) {
      id
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdateCalculationRule($id: Long!, $input: CalculationRuleInput!) {
    updateCalculationRule(ruleId: $id, input: $input) {
      id
    }
  }
`);

const DELETE = graphql(`
  mutation DeleteCalculationRule($id: Long!) {
    deleteCalculationRule(ruleId: $id)
  }
`);

const COPY = graphql(`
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
`);

const TABS = {
  算定ルール: () => (
    <RevisionPicker>
      {(revision, others) => <RuleSection key={revision.id} revision={revision} others={others} />}
    </RevisionPicker>
  ),
  必要な記載: () => (
    <RevisionPicker>{(revision) => <RecordRequirementSection key={revision.id} revision={revision} />}</RevisionPicker>
  ),
  オーダーとの対応: () => (
    <RevisionPicker>{(revision) => <OrderCostRuleSection key={revision.id} revision={revision} />}</RevisionPicker>
  ),
  施設基準の条件: FacilityCriterionSection,
  看護必要度の項目: NursingNeedItemSection,
};

/** S31 算定ルール（UC-005、UC-093） */
export function CalculationRulesScreen() {
  return <MasterTabs current="算定ルール" label="ルールの種類" tabs={TABS} />;
}

type RuleRow = CalculationRulePageQuery["calculationRulePage"]["rows"][number];
type Rule = RuleRow["rule"] & Omit<RuleRow, "rule">;
type RuleType = Rule["ruleType"];

const RULE_TYPES: RuleType[] = [
  "加算",
  "包括",
  "背反",
  "算定回数",
  "施設基準",
  "病名",
  "年齢",
  "読み替え",
  "準用",
  "割合",
  "時間帯",
  "主たるもの",
  "建物の人数",
  "範囲の包括",
  "条件",
  "時間の加算",
];

/** 種類によって使う項目の、入れ方。どの種類で使うかと、必須かどうかは、バックエンドが決める（ruleFields） */
const INPUTS: Record<string, Partial<FormField> & { short: string }> = {
  requirement: { short: "条件", type: "textarea", placeholder: "名前=値 を 1 行に一つ。例：診察=初診" },
  relatedProcedureCode: { short: "相手の行為" },
  unit: { short: "単位", type: "select", options: ["日", "週", "月", "入院中", "一連"] },
  maxCount: { short: "上限", type: "number", unit: "回" },
  countScope: {
    short: "範囲",
    type: "select",
    options: ["外来のみ", "入院のみ", "入外通算", "診療科ごと", "紹介先ごと"],
  },
  startPoint: {
    short: "起算",
    type: "select",
    options: ["入院日", "転棟日", "初回算定日", "発症日", "手術日", "計画作成日", "診療開始日"],
  },
  maxDays: { short: "最大日数", type: "number", unit: "日" },
  ratePercent: { short: "割合", type: "number", unit: "%" },
  ageFrom: { short: "年齢の下限", type: "number", unit: "歳", width: "half" },
  ageTo: { short: "年齢の上限", type: "number", unit: "歳", width: "half" },
  timeCondition: { short: "時間帯", type: "select", options: ["時間外", "休日", "深夜", "夜間・早朝"] },
};

function RuleSection({
  revision,
  others,
}: {
  revision: Revision;
  /** 複製する元にできる、ほかの版 */
  others: { value: string; label: string }[];
}) {
  const [opened, setOpened] = useState({ page: 0, keyword: "" });
  const [ruleType, setRuleType] = useState(ALL);
  // 2 万件を超えるので、探すのとページ送りは、バックエンドで行う
  const query = useData(RULES, {
    revisionId: revision.id,
    page: opened.page,
    size: PAGE_SIZE,
    keyword: textOrNull(useDebounced(opened.keyword.trim())),
    ruleType: ruleType === ALL ? null : (ruleType as RuleType),
  });
  const act = useAction();
  const rows = (query.data?.calculationRulePage.rows ?? []).map(({ rule, ...names }): Rule => ({ ...rule, ...names }));
  const nameOfCode = (code: string) =>
    rows.flatMap((rule) => [rule.procedure, rule.relatedProcedure]).find((procedure) => procedure?.code === code)?.name;
  const canEdit = useCan("マスター編集") && revision.status === "準備中";
  const [isCopying, setIsCopying] = useState(false);
  const [copied, setCopied] = useState<CopyCalculationRulesMutation["copyCalculationRules"] | null>(null);
  const fieldsByType = useDataList(
    RULE_FIELDS,
    RULE_TYPES.map((ruleType) => ({ ruleType })),
  ).data;

  const typeFields = RULE_TYPES.flatMap((ruleType, index) =>
    (fieldsByType?.[index].ruleFields ?? []).map(({ name, isRequired, meaning }): FormField => {
      const { short, ...input } = INPUTS[name] ?? { short: name };
      const field = { name, label: `${short}：${meaning}`, required: isRequired };
      const when = (v: FormValues) => v.ruleType === ruleType;
      return name === "relatedProcedureCode"
        ? { ...procedureField({ ...field, on: revision.effectiveFrom, nameOfCode }), when }
        : { ...field, ...input, when };
    }),
  );
  const toInput = (v: FormValues): CalculationRuleInput => ({
    scoreTableRevisionId: revision.id,
    ruleType: v.ruleType as RuleType,
    procedureCode: v.procedureCode,
    relatedProcedureCode: textOrNull(v.relatedProcedureCode),
    requirement: textOrNull(v.requirement),
    unit: textOrNull(v.unit) as CalculationRuleInput["unit"],
    maxCount: numberOrNull(v.maxCount),
    countScope: textOrNull(v.countScope) as CalculationRuleInput["countScope"],
    startPoint: textOrNull(v.startPoint) as CalculationRuleInput["startPoint"],
    maxDays: numberOrNull(v.maxDays),
    ratePercent: numberOrNull(v.ratePercent),
    ageFrom: numberOrNull(v.ageFrom),
    ageTo: numberOrNull(v.ageTo),
    timeCondition: textOrNull(v.timeCondition) as CalculationRuleInput["timeCondition"],
    referenceDate: v.referenceDate as CalculationRuleInput["referenceDate"],
    needsRecord: isYes(v.needsRecord),
    needsDocument: isYes(v.needsDocument),
    note: textOrNull(v.note),
    source: v.source,
  });

  return (
    <>
      {copied && (
        <Notice tone="done" className="mb-4">
          算定ルール {copied.copied} 件と、オーダーとの対応 {copied.copiedOrderCosts} 件を複製しました。
          {copied.abolished.length + copied.abolishedOrderCosts.length > 0 &&
            `廃止されたコードを使う ${copied.abolished.length + copied.abolishedOrderCosts.length} 件は、複製していません（根拠：${[
              ...copied.abolished,
              ...copied.abolishedOrderCosts,
            ]
              .map(({ source }) => source ?? "なし")
              .join("、")}）。`}
        </Notice>
      )}
      <MasterSection
        title="算定ルール"
        query={query}
        rows={rows}
        readOnly={readOnlyReason(revision)}
        nameHeader="対象の行為"
        nameOf={(rule) => rule.procedure.name}
        paged={{ ...opened, total: query.data?.calculationRulePage.total ?? 0, onTurn: setOpened }}
        actions={
          <>
            <div className="w-36">
              <FilterSelect
                label="種類"
                value={ruleType}
                options={RULE_TYPES}
                onChange={(value) => {
                  setRuleType(value ?? ALL);
                  setOpened({ ...opened, page: 0 });
                }}
              />
            </div>
            {canEdit && (
              <Button variant="secondary" disabled={others.length === 0} onClick={() => setIsCopying(true)}>
                ほかの版から複製
              </Button>
            )}
          </>
        }
        columns={[
          { header: "種類", width: "w-24", cell: (rule) => <Badge variant="secondary">{rule.ruleType}</Badge> },
          { header: "条件", width: "w-1/3", wrap: true, cell: summaryOf },
          { header: "基準の日", width: "w-20", cell: (rule) => rule.referenceDate },
          { header: "根拠", width: "w-32", wrap: true, cell: (rule) => rule.source ?? "―" },
        ]}
        fields={[
          { name: "ruleType", label: "種類", type: "select", options: RULE_TYPES, required: true },
          procedureField({
            name: "procedureCode",
            label: "対象の行為",
            required: true,
            on: revision.effectiveFrom,
            nameOfCode,
          }),
          ...typeFields,
          { name: "note", label: "データで表せない条件" },
          {
            name: "referenceDate",
            label: "どの日で新旧を決めるか",
            type: "select",
            options: ["診療日", "入院日", "開始日", "手術日"],
            required: true,
            width: "half",
          },
          { name: "source", label: "根拠（告示、通知の番号）", required: true, width: "half" },
          { name: "needsRecord", label: "診療録への記載が必要", type: "check", width: "half" },
          { name: "needsDocument", label: "計画書か同意書が必要", type: "check", width: "half" },
        ]}
        initial={{ referenceDate: "診療日" }}
        toValues={(rule) => ({
          ...toValues(rule),
          procedureCode: rule.procedure.code,
          relatedProcedureCode: rule.relatedProcedure?.code ?? "",
        })}
        onRegister={(values) => act(REGISTER, { input: toInput(values) })}
        onUpdate={({ id }, values) => act(UPDATE, { id, input: toInput(values) })}
        onRemove={({ id }) => act(DELETE, { id })}
      />
      {isCopying && (
        <FormDialog
          open
          onOpenChange={setIsCopying}
          title="ほかの版から複製"
          description="算定ルールと、オーダーとの対応を、まとめて複製します。同じ内容のものは重ねません。"
          fields={[{ name: "from", label: "複製する元の版", type: "select", options: others, required: true }]}
          action="複製する"
          onSave={async ({ from }) => {
            setCopied((await act(COPY, { from: Number(from), to: revision.id })).copyCalculationRules);
            setIsCopying(false);
          }}
        />
      )}
    </>
  );
}

function summaryOf(rule: Rule) {
  const age = [rule.ageFrom !== null && `${rule.ageFrom}歳以上`, rule.ageTo !== null && `${rule.ageTo}歳以下`].filter(
    Boolean,
  );
  return [
    rule.relatedProcedure && `相手：${rule.relatedProcedure.name}`,
    rule.requirement?.replaceAll("\n", "、"),
    rule.maxCount !== null && `${rule.unit}に ${rule.maxCount} 回まで`,
    rule.maxCount === null && rule.unit && `${rule.unit}のあいだ`,
    rule.countScope,
    rule.startPoint && `${rule.startPoint}から数える`,
    rule.maxDays !== null && `${rule.maxDays} 日まで`,
    rule.ratePercent !== null && `${rule.ratePercent}%`,
    ...age,
    rule.timeCondition,
    rule.note,
  ]
    .filter(Boolean)
    .join("　");
}

const toValues = (rule: Rule): FormValues => ({
  ruleType: rule.ruleType,
  requirement: rule.requirement ?? "",
  unit: rule.unit ?? "",
  maxCount: numberText(rule.maxCount),
  countScope: rule.countScope ?? "",
  startPoint: rule.startPoint ?? "",
  maxDays: numberText(rule.maxDays),
  ratePercent: numberText(rule.ratePercent),
  ageFrom: numberText(rule.ageFrom),
  ageTo: numberText(rule.ageTo),
  timeCondition: rule.timeCondition ?? "",
  referenceDate: rule.referenceDate,
  needsRecord: flag(rule.needsRecord),
  needsDocument: flag(rule.needsDocument),
  note: rule.note ?? "",
  source: rule.source ?? "",
});
