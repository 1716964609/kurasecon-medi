"use client";

import Link from "next/link";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { AccidentChargeFieldsFragment, CalculationUnitInput } from "@/gql/graphql";
import { formatNumber, formatYen } from "@/lib/money";
import { useData } from "@/lib/query";
import type { Combination } from "./accounting";

// 交通事故と労災の分の、会計での見せ方と入れ方（UC-078、UC-082）

graphql(`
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
`);

const FEE_ITEMS = graphql(`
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
`);

/** 事故の診療費だけを、自賠責の基準で計算する組合せ */
export const isLiability = (combination: Combination | undefined) =>
  !!combination?.patientTrafficAccidentId &&
  combination.patientHealthInsuranceId === null &&
  combination.patientAccidentInsuranceId === null;
/** 労災と自賠責だけの項目を使える組合せ */
export const usesAccidentFees = (combination: Combination) =>
  combination.patientAccidentInsuranceId !== null || isLiability(combination);

const LABELS = { technical: "技術", medicine: "薬剤等", examination: "診察", other: "その他と食事" } as const;

/** 事故の分を、だれがいくら払うか（BR-325）。自賠責の基準なら、明細書の欄ごとの額も出す */
export function AccidentPayer({
  charge,
  patientId,
}: {
  charge: AccidentChargeFieldsFragment | null;
  patientId: number;
}) {
  if (!charge) return null;
  const { method, payer, amounts, copayment } = charge;
  return (
    <div className="flex flex-col gap-1 text-[0.8125rem]">
      {amounts && (
        <dl className="flex flex-col gap-0.5">
          {(Object.keys(LABELS) as (keyof typeof LABELS)[])
            .filter((key) => Number(amounts[key]) > 0)
            .map((key) => (
              <div key={key} className="flex justify-between">
                <dt className="text-muted-foreground">{LABELS[key]}</dt>
                <dd>{formatYen(Number(amounts[key]))}</dd>
              </div>
            ))}
          <div className="flex justify-between font-bold">
            <dt>事故の診療費</dt>
            <dd>{formatYen(Number(amounts.total))}</dd>
          </div>
        </dl>
      )}
      <p className={method === "確認中" || method === null ? "font-bold text-pending" : "text-muted-foreground"}>
        {method === null
          ? "この日は、事故の支払方法の期間に入っていません。"
          : method === "確認中"
            ? "だれが払うかは、まだ決まっていません。"
            : method === "窓口で全額"
              ? "患者が全額を払い、自分で自賠責に請求します。"
              : method === "健康保険"
                ? copayment !== null
                  ? `第三者行為として、健康保険で計算します。一部負担金の ${formatYen(Number(copayment))} は、${payer}が払います。`
                  : "第三者行為として、健康保険で計算します。"
                : `${payer}が払います。患者の負担は 0 円です。`}
      </p>
      {(method === "確認中" || method === null) && (
        <Link href={`/patients/${patientId}/accidents`} className="self-start underline underline-offset-2">
          患者の交通事故を開く
        </Link>
      )}
    </div>
  );
}

/** 労災と自賠責だけの項目を足す。上限のある項目は、実際の額を入れる（BR-303） */
export function AccidentFeeDialog({
  on,
  combinations,
  onAdd,
  onClose,
}: {
  on: string;
  combinations: Combination[];
  onAdd: (input: CalculationUnitInput) => Promise<unknown>;
  onClose: () => void;
}) {
  const { data } = useData(FEE_ITEMS, { on });
  if (!data) return null;
  const items = data.accidentFeeItems;
  const itemOf = ({ code }: FormValues) => items.find((item) => item.code === code);
  const usable = combinations.filter(usesAccidentFees);
  return (
    <FormDialog
      open
      onOpenChange={onClose}
      title="労災と自賠責の項目を足す"
      fields={[
        {
          name: "code",
          label: "項目",
          type: "select",
          options: items.map(({ code, name, valueType, value, isUpperLimit, appliesTo }) => ({
            value: code,
            label: `${name}　${valueType === "金額" ? formatYen(Number(value)) : `${formatNumber(Number(value))}点`}${isUpperLimit ? "まで" : ""}${appliesTo === "両方" ? "" : `（${appliesTo}だけ）`}`,
          })),
          required: true,
        },
        {
          name: "insurance",
          label: "保険",
          type: "select",
          options: usable.map(({ id, name }) => ({ value: String(id), label: name })),
          required: true,
        },
        {
          name: "unitPrice",
          label: "実際の 1 回の額",
          type: "number",
          unit: "円",
          required: true,
          width: "half",
          when: (v) => !!itemOf(v)?.isUpperLimit,
        },
        { name: "times", label: "回数", type: "number", required: true, width: "half" },
      ]}
      initial={{ insurance: String(usable[0]?.id ?? ""), times: "1" }}
      validate={(v) => {
        const item = itemOf(v);
        return {
          unitPrice:
            item?.isUpperLimit && Number(v.unitPrice) > Number(item.value)
              ? `上限は ${formatYen(Number(item.value))} です。`
              : undefined,
        };
      }}
      action="足す"
      onSave={async (v) => {
        await onAdd({
          items: [{ accidentFeeCode: v.code, quantity: "1", unitPrice: itemOf(v)?.isUpperLimit ? v.unitPrice : null }],
          times: Number(v.times),
          insuranceCombinationId: Number(v.insurance),
        });
        onClose();
      }}
    />
  );
}
