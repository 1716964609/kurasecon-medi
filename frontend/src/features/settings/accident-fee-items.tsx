"use client";

import type { FormField, FormValues } from "@/components/form-dialog";
import { STATEMENT_COLUMNS } from "@/features/accidents/types";
import { graphql } from "@/gql";
import type { AccidentFeeItemInput, AccidentFeeItemsQuery } from "@/gql/graphql";
import { formatNumber, formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { MasterSection } from "./master-section";
import { decimalText, flag, isYes, numberOrNull, numberText, textOrNull } from "./master-values";

const ITEMS = graphql(`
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
`);

const REGISTER = graphql(`
  mutation RegisterAccidentFeeItem($input: AccidentFeeItemInput!) {
    registerAccidentFeeItem(input: $input) {
      id
    }
  }
`);

const CHANGE = graphql(`
  mutation ChangeAccidentFeeItem($id: Long!, $effectiveFrom: Date!, $input: AccidentFeeItemInput!) {
    changeAccidentFeeItem(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END = graphql(`
  mutation EndAccidentFeeItem($id: Long!, $lastDay: Date!) {
    endAccidentFeeItem(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

type Item = AccidentFeeItemsQuery["accidentFeeItems"][number];

const isForLiability = (v: FormValues) => !!v.appliesTo && v.appliesTo !== "労災";

const FIELDS: FormField[] = [
  { name: "code", label: "項目の番号", required: true, width: "third" },
  { name: "name", label: "名称", required: true, width: "third" },
  { name: "categoryCode", label: "診療識別（2 桁）", required: true, width: "third" },
  { name: "valueType", label: "値の種類", type: "select", options: ["金額", "点数"], required: true, width: "third" },
  { name: "value", label: "値", type: "number", required: true, width: "third" },
  { name: "isUpperLimit", label: "この値を上限とする", type: "check", width: "third" },
  {
    name: "appliesTo",
    label: "使う制度",
    type: "select",
    options: ["両方", "労災", "自賠責"],
    required: true,
    width: "third",
  },
  { name: "maxDays", label: "日数の上限", type: "number", unit: "日", width: "third" },
  { name: "maxTimes", label: "回数の上限", type: "number", unit: "回", width: "third" },
  {
    name: "statementColumn",
    label: "自賠責の明細書の欄",
    type: "select",
    options: STATEMENT_COLUMNS,
    required: true,
    width: "half",
    when: isForLiability,
  },
  { name: "usesTechnicalRate", label: "加算率を掛ける", type: "check", width: "half", when: isForLiability },
  {
    name: "replacesSectionCode",
    label: "代わりに算定する、健康保険の区分番号",
    placeholder: "例：A000、食事（Ⅰ）",
    width: "half",
  },
  { name: "basis", label: "根拠", required: true, width: "half" },
];

const amountLabel = ({ valueType, value, isUpperLimit }: Item) =>
  `${valueType === "金額" ? formatYen(Number(value)) : `${formatNumber(Number(value))}点`}${isUpperLimit ? "まで" : ""}`;

const toValues = (item: Item): FormValues => ({
  code: item.code,
  name: item.name,
  categoryCode: item.categoryCode,
  valueType: item.valueType,
  value: decimalText(item.value),
  isUpperLimit: flag(item.isUpperLimit),
  appliesTo: item.appliesTo,
  maxDays: numberText(item.maxDays),
  maxTimes: numberText(item.maxTimes),
  statementColumn: item.statementColumn ?? "",
  usesTechnicalRate: flag(item.usesTechnicalRate),
  replacesSectionCode: item.replacesSectionCode ?? "",
  basis: item.basis,
});

const toInput = (v: FormValues): AccidentFeeItemInput => ({
  code: v.code,
  name: v.name,
  categoryCode: v.categoryCode,
  valueType: v.valueType as Item["valueType"],
  value: v.value,
  isUpperLimit: isYes(v.isUpperLimit),
  appliesTo: v.appliesTo as Item["appliesTo"],
  maxDays: numberOrNull(v.maxDays),
  maxTimes: numberOrNull(v.maxTimes),
  statementColumn: isForLiability(v) ? (v.statementColumn as Item["statementColumn"]) : null,
  usesTechnicalRate: isForLiability(v) && isYes(v.usesTechnicalRate),
  replacesSectionCode: textOrNull(v.replacesSectionCode),
  basis: v.basis,
});

/** 労災と自賠責だけの項目（UC-078） */
export function AccidentFeeItemSection() {
  const act = useAction();
  const query = useData(ITEMS, {});
  return (
    <MasterSection
      title="労災と自賠責だけの項目"
      note="健康保険の点数表にない金額と点数。金額には 1 点の単価を掛けません"
      query={query}
      rows={query.data?.accidentFeeItems ?? []}
      nameOf={(item) => item.name}
      detailOf={(item) => item.basis}
      searchOf={(item) => [item.code, item.basis]}
      columns={[
        { header: "値", width: "w-28", align: "right", cell: amountLabel },
        { header: "使う制度", width: "w-18", cell: (item) => item.appliesTo },
        { header: "欄", width: "w-16", cell: (item) => item.statementColumn ?? "―" },
        { header: "加算率", width: "w-16", cell: (item) => (item.usesTechnicalRate ? "掛ける" : "―") },
      ]}
      fields={FIELDS}
      lockedFields={["code"]}
      toValues={toValues}
      initial={{ appliesTo: "両方", valueType: "金額" }}
      needsStart
      onRegister={(values, period) => act(REGISTER, { input: { ...toInput(values), ...period } })}
      onChange={({ id }, values, effectiveFrom) => act(CHANGE, { id, effectiveFrom, input: toInput(values) })}
      onEnd={({ id }, lastDay) => act(END, { id, lastDay })}
    />
  );
}
