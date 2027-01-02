import { graphql } from "@/gql";
import type { UnitFieldsFragment } from "@/gql/graphql";
import { plain } from "@/features/orders/order-summary";
import { toHalfWidth } from "@/lib/format";
import { useData } from "@/lib/query";
import { NON_INSURED } from "./category";

// 外来会計とコストカレンダーで共通に使う、算定単位と請求の形

graphql(`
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
`);

graphql(`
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
`);

graphql(`
  fragment ProblemFields on AccountingProblemReport {
    id
    severity
    message
    isDismissed
    serviceDate
    hintKey
  }
`);

graphql(`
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
`);

graphql(`
  fragment RevisionFields on AccountingRevisionView {
    staffName
    revision {
      id
      editedAt
      trigger
      pointDifference
    }
  }
`);

const COMBINATIONS = graphql(`
  query BillingCombinations($patientId: Long!, $on: Date) {
    insuranceCombinations(patientId: $patientId, on: $on) {
      id
      name
      patientHealthInsuranceId
      patientAccidentInsuranceId
      patientTrafficAccidentId
    }
  }
`);

/** その日の会計で選べる保険の組合せ */
export function useCombinations(patientId: number, on: string) {
  const { data } = useData(COMBINATIONS, { patientId, on });
  return data?.insuranceCombinations ?? [];
}

export type Combination = ReturnType<typeof useCombinations>[number];
export type Unit = UnitFieldsFragment;
export type Item = Unit["items"][number];
/** 1 か月分をまとめたカレンダーの行にも使う */
export type UnitLike = Pick<Unit, "unit" | "items" | "insuranceName">;

/** 例：架空の降圧錠 × 3、架空の胃薬カプセル */
/** 告示の名前を短くする。例：診療録管理体制加算（入院初日）（診療録管理体制加算２） → 診療録管理体制加算2（入院初日） */
export function shortenName(name: string, isWanted: (group: string) => boolean = () => true) {
  const [base, ...groups] = splitGroups(toHalfWidth(name));
  const repeated = groups.findIndex((group) => group.startsWith(`（${base}`));
  return groups
    .filter((_, index) => index !== repeated)
    .reduce(
      // 「…加算する。」のような、決まりの文は省く
      (short, group) => (group.endsWith("。）") || !isWanted(group) ? short : short + group),
      repeated < 0 ? base : groups[repeated].slice(1, -1),
    );
}

/** 「名前（一つ目（中））（二つ目）」 → 名前、（一つ目（中））、（二つ目）。かっこのあとに続きがあれば、分けない */
function splitGroups(name: string): string[] {
  const parts = [""];
  let depth = 0;
  for (const letter of name) {
    if (letter === "（" && depth++ === 0) parts.push("");
    else if (depth === 0 && parts.length > 1) return [name];
    parts[parts.length - 1] += letter;
    if (letter === "）") depth--;
  }
  return parts;
}

export const describeUnit = ({ items }: Pick<Unit, "items">) =>
  items
    .map(({ name, item }) => shortenName(name) + (Number(item.quantity) === 1 ? "" : ` × ${plain(item.quantity)}`))
    .join("、");

/** 包括のほかの、点数に入れない理由（BR-497、BR-498） */
const EXCLUSIONS: Record<string, string> = { まとめ: "まとめの点数に含む", 回数の上限: "回数の上限を超えた分" };
export const describeBundling = (by: string) => EXCLUSIONS[by] ?? `${by}に包括`;

/** 点数に入れない理由。包括されたものと、算定しないもの（BR-184） */
export function exclusionOf({ unit, items }: UnitLike): string | undefined {
  if (unit.claimType === "算定しない" || unit.claimType === "入院料に包括") return unit.claimType;
  const excluded = items.filter(({ isExcluded, item }) => isExcluded && item.commentMasterId === null);
  if (excluded.length === 0) return undefined;
  const by = [...new Set(excluded.map(({ item }) => item.bundledBy).filter((value) => value && value !== "なし"))];
  return by.length > 0 ? by.map((name) => describeBundling(name!)).join("、") : "点数に入れない";
}

export const isNonInsured = ({ unit }: UnitLike) => unit.categoryCode === NON_INSURED;

/** 労災と自賠責だけの項目で、点数がなく、金額だけのもの（BR-301） */
export const hasOnlyFee = ({ unit }: UnitLike) => unit.points === 0 && Number(unit.feeAmount) > 0;
