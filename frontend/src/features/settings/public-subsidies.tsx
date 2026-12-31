"use client";

import type { FormField, FormValues } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { AllPublicSubsidiesQuery, BurdenRuleInput, PublicSubsidyInput } from "@/gql/graphql";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { MasterSection } from "./master-section";
import { decimalText, flag, isYes, numberOrNull, numberText, textOrNull } from "./master-values";

const SUBSIDIES = graphql(`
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
`);

const REGISTER = graphql(`
  mutation RegisterPublicSubsidy($input: PublicSubsidyInput!) {
    registerPublicSubsidy(input: $input) {
      subsidy {
        id
      }
    }
  }
`);

const REVISE = graphql(`
  mutation RevisePublicSubsidy($id: Long!, $input: PublicSubsidyInput!) {
    revisePublicSubsidy(publicSubsidyId: $id, input: $input) {
      subsidy {
        id
      }
    }
  }
`);

type SubsidyView = AllPublicSubsidiesQuery["publicSubsidies"][number];
type Rule = SubsidyView["burdenRules"][number];

const CALCULATION_TYPES: Rule["calculationType"][] = [
  "負担なし",
  "月上限",
  "日上限",
  "初診時のみ",
  "月初回のみ",
  "定率と上限",
  "医療費の分数",
];
const ROUNDINGS = ["10円未満四捨五入", "1円未満四捨五入", "なし"];
const when =
  (...types: Rule["calculationType"][]) =>
  (v: FormValues) =>
    types.includes(v.calculationType as Rule["calculationType"]);
const yenField = (name: string, label: string, options: Partial<FormField> = {}): FormField => ({
  name,
  label,
  type: "number",
  unit: "円",
  width: "third",
  ...options,
});

/** 自己負担のルールの 1 行。計算方法で、必要な数が変わる */
const RULE_COLUMNS: FormField[] = [
  {
    name: "scope",
    label: "入外",
    type: "select",
    options: ["外来", "入院", "入外通算"],
    required: true,
    width: "third",
  },
  { name: "incomeCategory", label: "所得区分（空なら全区分）", width: "third" },
  {
    name: "timeCondition",
    label: "適用する時間",
    type: "select",
    options: ["常に", "時間内のみ", "時間外のみ"],
    required: true,
    width: "third",
  },
  {
    name: "calculationType",
    label: "計算方法",
    type: "select",
    options: CALCULATION_TYPES,
    required: true,
    width: "third",
  },
  {
    name: "burdenRate",
    label: "負担割合",
    type: "number",
    unit: "割",
    required: true,
    width: "third",
    when: when("定率と上限"),
  },
  yenField("dailyLimit", "1 日の上限", { required: true, when: when("日上限", "初診時のみ", "月初回のみ") }),
  yenField("monthlyLimit", "1 か月の上限", { required: true, when: when("月上限") }),
  yenField("monthlyLimit", "1 か月の上限", { when: when("日上限", "定率と上限", "医療費の分数") }),
  {
    name: "monthlyDaysLimit",
    label: "1 か月に徴収する日数",
    type: "number",
    unit: "日",
    width: "third",
    when: when("日上限"),
  },
  {
    name: "burdenNumerator",
    label: "分子（三分の一なら 1）",
    type: "number",
    required: true,
    width: "third",
    when: when("医療費の分数"),
  },
  {
    name: "burdenDenominator",
    label: "分母（三分の一なら 3）",
    type: "number",
    required: true,
    width: "third",
    when: when("医療費の分数"),
  },
  yenField("benefitLimit", "現物給付の上限"),
  {
    name: "counterRounding",
    label: "窓口での端数処理",
    type: "select",
    options: ROUNDINGS,
    required: true,
    width: "third",
  },
  {
    name: "claimRounding",
    label: "請求での端数処理",
    type: "select",
    options: ROUNDINGS,
    required: true,
    width: "third",
  },
];

/** S32 のうち、公費制度と自己負担ルール（UC-007） */
export function PublicSubsidySection() {
  const query = useData(SUBSIDIES, {});
  const act = useAction();
  return (
    <MasterSection
      title="公費制度"
      note="直すと、適用日から新しい制度になり、古い制度は前日で終わります"
      query={query}
      rows={(query.data?.publicSubsidies ?? []).map(({ subsidy, burdenRules }) => ({ ...subsidy, burdenRules }))}
      needsStart
      nameHeader="制度"
      nameOf={(row) => [row.lawNumber, row.name].filter(Boolean).join(" ")}
      searchOf={(row) => [row.issuer, row.regionCode]}
      columns={[
        {
          header: "運営者",
          width: "w-28",
          wrap: true,
          cell: (row) => [row.issuer, row.regionCode].filter(Boolean).join(" "),
        },
        {
          header: "対象",
          width: "w-24",
          cell: (row) =>
            [row.appliesToOutpatient && "外来", row.appliesToInpatient && "入院"].filter(Boolean).join("と"),
        },
        {
          header: "負担",
          width: "w-1/3",
          wrap: true,
          cell: (row) => (
            <ul>
              {row.burdenRules.map((rule, index) => (
                <li key={index}>{describe(rule)}</li>
              ))}
            </ul>
          ),
        },
      ]}
      fields={[
        { name: "lawNumber", label: "法別番号（2 桁。なければ空）", maxLength: 2, width: "third" },
        { name: "name", label: "制度名", required: true, width: "third" },
        { name: "issuer", label: "運営者", placeholder: "国、都道府県、市区町村", required: true, width: "third" },
        { name: "regionCode", label: "地域のコード（国なら空）", maxLength: 5, width: "third" },
        {
          name: "mealSubsidy",
          label: "食事費の助成",
          type: "select",
          options: ["有", "無", "半額"],
          required: true,
          width: "third",
        },
        { name: "appliesToOutpatient", label: "外来に使う", type: "check", width: "third" },
        { name: "appliesToInpatient", label: "入院に使う", type: "check", width: "third" },
        { name: "isCeilingManaged", label: "上限額管理票を使う", type: "check", width: "third" },
        { name: "isRefundLater", label: "償還払い", type: "check", width: "third" },
        { name: "showsOnReceipt", label: "レセプトに載せる", type: "check", width: "third" },
        { name: "burdenRules", label: "自己負担ルール", type: "rows", columns: RULE_COLUMNS, required: true },
      ]}
      initial={{ mealSubsidy: "無", showsOnReceipt: "はい", appliesToOutpatient: "はい" }}
      toValues={(row) => ({
        lawNumber: row.lawNumber ?? "",
        name: row.name,
        issuer: row.issuer,
        regionCode: row.regionCode ?? "",
        mealSubsidy: row.mealSubsidy,
        appliesToOutpatient: flag(row.appliesToOutpatient),
        appliesToInpatient: flag(row.appliesToInpatient),
        isCeilingManaged: flag(row.isCeilingManaged),
        isRefundLater: flag(row.isRefundLater),
        showsOnReceipt: flag(row.showsOnReceipt),
        burdenRules: JSON.stringify(row.burdenRules.map(toRuleValues)),
      })}
      onRegister={(values, { validFrom, validTo }) =>
        act(REGISTER, { input: { ...toInput(values), validFrom: validFrom!, validTo } })
      }
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(REVISE, { id, input: { ...toInput(values), validFrom: effectiveFrom, validTo } })
      }
    />
  );
}

function describe(rule: Rule) {
  const limit = (label: string, value: string | null) => value !== null && `${label} ${formatYen(Number(value))}`;
  return [
    rule.scope,
    rule.incomeCategory,
    rule.timeCondition !== "常に" && rule.timeCondition,
    rule.calculationType,
    rule.burdenRate !== null && `${rule.burdenRate}割`,
    rule.burdenNumerator !== null && `${rule.burdenDenominator}分の${rule.burdenNumerator}`,
    limit("1 日", rule.dailyLimit),
    limit("月", rule.monthlyLimit),
  ]
    .filter(Boolean)
    .join(" ");
}

const toRuleValues = (rule: Rule): FormValues => ({
  scope: rule.scope,
  incomeCategory: rule.incomeCategory ?? "",
  timeCondition: rule.timeCondition,
  calculationType: rule.calculationType,
  burdenRate: numberText(rule.burdenRate),
  dailyLimit: decimalText(rule.dailyLimit),
  monthlyLimit: decimalText(rule.monthlyLimit),
  monthlyDaysLimit: numberText(rule.monthlyDaysLimit),
  burdenNumerator: numberText(rule.burdenNumerator),
  burdenDenominator: numberText(rule.burdenDenominator),
  benefitLimit: decimalText(rule.benefitLimit),
  counterRounding: rule.counterRounding,
  claimRounding: rule.claimRounding,
});

function toRule(v: FormValues): BurdenRuleInput {
  // 計算方法を変えたあとに残った、使わない数は送らない
  const used = (name: string) =>
    RULE_COLUMNS.some((column) => column.name === name && (!column.when || column.when(v))) ? v[name] : "";
  return {
    scope: v.scope as BurdenRuleInput["scope"],
    incomeCategory: textOrNull(v.incomeCategory),
    timeCondition: v.timeCondition as BurdenRuleInput["timeCondition"],
    calculationType: v.calculationType as BurdenRuleInput["calculationType"],
    burdenRate: numberOrNull(used("burdenRate")),
    dailyLimit: textOrNull(used("dailyLimit")),
    monthlyLimit: textOrNull(used("monthlyLimit")),
    monthlyDaysLimit: numberOrNull(used("monthlyDaysLimit")),
    burdenNumerator: numberOrNull(used("burdenNumerator")),
    burdenDenominator: numberOrNull(used("burdenDenominator")),
    benefitLimit: textOrNull(v.benefitLimit),
    counterRounding: v.counterRounding as BurdenRuleInput["counterRounding"],
    claimRounding: v.claimRounding as BurdenRuleInput["claimRounding"],
  };
}

const toInput = (v: FormValues): Omit<PublicSubsidyInput, "validFrom"> => ({
  lawNumber: textOrNull(v.lawNumber),
  name: v.name,
  issuer: v.issuer,
  regionCode: textOrNull(v.regionCode),
  mealSubsidy: v.mealSubsidy as PublicSubsidyInput["mealSubsidy"],
  appliesToOutpatient: isYes(v.appliesToOutpatient),
  appliesToInpatient: isYes(v.appliesToInpatient),
  isCeilingManaged: isYes(v.isCeilingManaged),
  isRefundLater: isYes(v.isRefundLater),
  showsOnReceipt: isYes(v.showsOnReceipt),
  burdenRules: (JSON.parse(v.burdenRules) as FormValues[]).map(toRule),
});
