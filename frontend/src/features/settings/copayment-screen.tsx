"use client";

import { useState } from "react";
import { DataTable, type Column } from "@/components/data-table";
import { FormDialog, type FormField, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { SelfPaySection } from "@/features/estimates/self-pay-section";
import { graphql } from "@/gql";
import type { ChargeStandardsQuery, CopaymentLimitInput, MealFeeInput } from "@/gql/graphql";
import { formatPeriod } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useAsOf } from "./as-of-date";
import { LongListedSection, OtcSimilarSection } from "./charged-medicines";
import { MasterTabs } from "./master-tabs";
import { decimalText, textOrNull } from "./master-values";
import { AGE_GROUPS, MEAL_KINDS } from "./official-example";
import { useCan } from "./permissions";
import { PublicSubsidySection } from "./public-subsidies";

const STANDARDS = graphql(`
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
`);

const UPDATE_LIMITS = graphql(`
  mutation UpdateCopaymentLimits($effectiveFrom: Date!, $rows: [CopaymentLimitInput!]!, $abolished: [String!]!) {
    updateCopaymentLimits(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCategories: $abolished) {
      id
    }
  }
`);

const UPDATE_MEAL_FEES = graphql(`
  mutation UpdateMealFees($effectiveFrom: Date!, $rows: [MealFeeInput!]!, $abolished: [String!]!) {
    updateMealFees(effectiveFrom: $effectiveFrom, rows: $rows, abolishedCategories: $abolished) {
      id
    }
  }
`);

const TABS = {
  限度額: LimitSection,
  食事: MealFeeSection,
  "OTC 類似薬": OtcSimilarSection,
  長期収載品: LongListedSection,
  公費制度: PublicSubsidySection,
  保険のない患者: SelfPaySection,
};

/** S32 自己負担と公費（UC-006、UC-007） */
export function CopaymentScreen() {
  return <MasterTabs current="自己負担と公費" tabs={TABS} />;
}

type Standards = ChargeStandardsQuery["chargeStandards"];
type Dated = { id: number; effectiveFrom: string; effectiveTo: string | null };

const yen = (value: string | null) => (value === null ? "―" : formatYen(Number(value)));

/** 適用開始日から、まるごと入れ替える一覧（UC-006）。過去の診療には、古い内容を使う */
function ReplacedList<Row extends Dated>({
  title,
  note,
  rowsOf,
  nameHeader,
  nameOf,
  columns,
  inputs,
  toValues,
  keyOf,
  onReplace,
}: {
  title: string;
  note?: string;
  rowsOf: (standards: Standards) => Row[];
  nameHeader: string;
  nameOf: (row: Row) => string;
  columns: Column<Row>[];
  /** 入力の表の列 */
  inputs: FormField[];
  toValues: (row: Row) => FormValues;
  /** 同じものとみなす単位 */
  keyOf: (values: FormValues) => string;
  onReplace: (effectiveFrom: string, rows: FormValues[], abolished: string[]) => Promise<unknown>;
}) {
  const { on, input } = useAsOf(title);
  const query = useData(STANDARDS, { on }, { enabled: on !== "" });
  const canEdit = useCan("マスター編集");
  const [isEditing, setIsEditing] = useState(false);
  const rows = query.data ? rowsOf(query.data.chargeStandards) : [];
  const current = rows.map(toValues);
  const parse = (value: string): FormValues[] => (value ? JSON.parse(value) : []);
  const removedFrom = (value: string) => {
    const kept = parse(value).map(keyOf);
    return current.filter((values) => !kept.includes(keyOf(values)));
  };

  return (
    <section aria-label={title}>
      <ScreenTitle title={title} note={note}>
        {input}
        <Button className="font-bold" disabled={!canEdit || !query.data} onClick={() => setIsEditing(true)}>
          新しい額に入れ替える
        </Button>
      </ScreenTitle>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows.map((row) => ({ id: String(row.id), row }))}
            title={({ row }) => nameOf(row)}
            titleHeader={nameHeader}
            empty="この日に使えるものは、まだありません。"
            columns={[
              ...columns.map((column) => ({ ...column, cell: ({ row }: { row: Row }) => column.cell(row) })),
              { header: "期間", width: "w-36", cell: ({ row }) => formatPeriod(row.effectiveFrom, row.effectiveTo) },
            ]}
          />
        )}
      </Loaded>
      {isEditing && (
        <FormDialog
          open
          wide
          onOpenChange={setIsEditing}
          title={`${title}を入れ替える`}
          description="適用開始日から使う内容を、すべて入れます。いまの内容は、その前日で終わります。"
          fields={[
            { name: "effectiveFrom", label: "適用開始日", type: "date", required: true, width: "half" },
            { name: "rows", label: "内容", type: "rows", columns: inputs, required: true },
          ]}
          initial={{ rows: current.length > 0 ? JSON.stringify(current) : "" }}
          note={(values) => {
            const removed = removedFrom(values.rows);
            return (
              removed.length > 0 && (
                <Notice tone="info">適用開始日の前日で、使うのを終えます：{removed.map(keyOf).join("、")}</Notice>
              )
            );
          }}
          onSave={async (values) => {
            const abolished = removedFrom(values.rows).map(({ incomeCategory }) => incomeCategory);
            await onReplace(values.effectiveFrom, parse(values.rows), [...new Set(abolished)]);
            setIsEditing(false);
          }}
        />
      )}
    </section>
  );
}

const amount = (name: string, label: string, required = false): FormField => ({
  name,
  label,
  type: "number",
  unit: "円",
  required,
  width: "third",
});

function LimitSection() {
  const act = useAction();
  return (
    <ReplacedList
      title="限度額"
      note="高額療養費の、ひと月の上限です"
      rowsOf={(standards) => standards.copaymentLimits}
      nameHeader="所得区分"
      nameOf={(limit) => limit.incomeCategory}
      columns={[
        { header: "年齢", width: "w-24", cell: (limit) => limit.ageGroup },
        {
          header: "上限",
          width: "w-1/4",
          wrap: true,
          cell: (limit) =>
            `${yen(limit.baseAmount)}${limit.baseMedicalCost ? ` ＋（医療費 − ${yen(limit.baseMedicalCost)}）× 1%` : ""}`,
        },
        { header: "多数回該当", width: "w-24", align: "right", cell: (limit) => yen(limit.multipleAmount) },
        { header: "外来", width: "w-24", align: "right", cell: (limit) => yen(limit.outpatientAmount) },
        { header: "年間", width: "w-24", align: "right", cell: (limit) => yen(limit.annualAmount) },
      ]}
      inputs={[
        { name: "ageGroup", label: "年齢", type: "select", options: AGE_GROUPS, required: true, width: "third" },
        { name: "incomeCategory", label: "所得区分", required: true, width: "third" },
        amount("baseAmount", "定額の部分", true),
        amount("baseMedicalCost", "1% を足し始める医療費"),
        amount("multipleAmount", "多数回該当の額"),
        amount("annualAmount", "年間の上限"),
        amount("outpatientAmount", "外来の月の上限"),
        amount("outpatientAnnualAmount", "外来の年間の上限"),
      ]}
      toValues={(limit) => ({
        ageGroup: limit.ageGroup,
        incomeCategory: limit.incomeCategory,
        baseAmount: decimalText(limit.baseAmount),
        baseMedicalCost: decimalText(limit.baseMedicalCost),
        multipleAmount: decimalText(limit.multipleAmount),
        annualAmount: decimalText(limit.annualAmount),
        outpatientAmount: decimalText(limit.outpatientAmount),
        outpatientAnnualAmount: decimalText(limit.outpatientAnnualAmount),
      })}
      keyOf={(values) => `${values.ageGroup} ${values.incomeCategory}`}
      onReplace={(effectiveFrom, rows, abolished) =>
        act(UPDATE_LIMITS, {
          effectiveFrom,
          abolished,
          rows: rows.map((v): CopaymentLimitInput => ({
            ageGroup: v.ageGroup as CopaymentLimitInput["ageGroup"],
            incomeCategory: v.incomeCategory,
            baseAmount: v.baseAmount,
            baseMedicalCost: textOrNull(v.baseMedicalCost),
            multipleAmount: textOrNull(v.multipleAmount),
            annualAmount: textOrNull(v.annualAmount),
            outpatientAmount: textOrNull(v.outpatientAmount),
            outpatientAnnualAmount: textOrNull(v.outpatientAnnualAmount),
          })),
        })
      }
    />
  );
}

function MealFeeSection() {
  const act = useAction();
  return (
    <ReplacedList
      title="食事"
      note="負担区分のない行は費用そのもの、ある行は患者が払う額です"
      rowsOf={(standards) => standards.mealFees}
      nameHeader="種類"
      nameOf={(fee) => fee.kind}
      columns={[
        { header: "負担区分", width: "w-40", cell: (fee) => fee.incomeCategory ?? "費用" },
        { header: "金額", width: "w-28", align: "right", cell: (fee) => yen(fee.amount) },
      ]}
      inputs={[
        { name: "kind", label: "種類", type: "select", options: MEAL_KINDS, required: true, width: "third" },
        { name: "incomeCategory", label: "負担区分（費用なら空）", width: "third" },
        amount("amount", "金額", true),
      ]}
      toValues={(fee) => ({
        kind: fee.kind,
        incomeCategory: fee.incomeCategory ?? "",
        amount: decimalText(fee.amount),
      })}
      keyOf={(values) => `${values.kind} ${values.incomeCategory || "費用"}`}
      onReplace={(effectiveFrom, rows, abolished) =>
        act(UPDATE_MEAL_FEES, {
          effectiveFrom,
          abolished: abolished.filter(Boolean),
          rows: rows.map((v): MealFeeInput => ({
            kind: v.kind as MealFeeInput["kind"],
            incomeCategory: textOrNull(v.incomeCategory),
            amount: v.amount,
          })),
        })
      }
    />
  );
}
