"use client";

import { FormDialog, SEPARATOR, type FormValues } from "@/components/form-dialog";
import type { OrderMastersQuery } from "@/gql/graphql";
import type { OrderEntry } from "@/features/orders/order-actions";
import { initialValues, ORDER_FORMS, type FormOrderKind } from "@/features/orders/order-forms";
import { useOrderMasters } from "@/features/orders/order-masters";
import { parsePicked } from "@/features/orders/picked-items";
import { PrescriptionDialog } from "@/features/orders/prescription-dialog";

/** セットに入れられるオーダー。リハビリ、食事、輸血は、傷病名や同意書を患者ごとに選ぶので入れない */
export const SET_ORDER_KINDS = ["処方", "注射", "検体検査", "生体検査", "照射"] as const;
type SetOrderKind = (typeof SET_ORDER_KINDS)[number];

/** 展開するときに決まるか、患者がいないと決まらない項目 */
const DECIDED_LATER = ["startDate", "undecided", "note", "isDone", "performedAt", "unverifiedReason"];

/** セットに入れるオーダーの入力。診察や病棟と同じ入力を使う（UC-012） */
export function SetOrderDialog({
  kind,
  isInpatient,
  today,
  onAdd,
  onClose,
}: {
  kind: SetOrderKind;
  isInpatient: boolean;
  today: string;
  /** content は、セットの中身の形。displayName は、保存するまで見せておく名前 */
  onAdd: (item: { content: string; displayName: string }) => void;
  onClose: () => void;
}) {
  const add = ({ input, summary }: Pick<OrderEntry, "input" | "summary">) => {
    // 空の項目は、書かない。バックエンドの初期値を使わせるため
    const content = JSON.stringify({ type: kind, input }, (_, value) => value ?? undefined);
    onAdd({ content, displayName: [kind, summary].filter(Boolean).join("　") });
    onClose();
  };
  if (kind === "処方") {
    return (
      <PrescriptionDialog
        isInpatient={isInpatient}
        today={today}
        isDoctor
        onSave={async (entry) => add(entry)}
        onClose={onClose}
      />
    );
  }
  return <SetOrderForm kind={kind} isInpatient={isInpatient} today={today} onSave={add} onClose={onClose} />;
}

function SetOrderForm({
  kind,
  isInpatient,
  today,
  onSave,
  onClose,
}: {
  kind: FormOrderKind & SetOrderKind;
  isInpatient: boolean;
  today: string;
  onSave: (entry: Pick<OrderEntry, "input" | "summary">) => void;
  onClose: () => void;
}) {
  const masters = useOrderMasters({ on: today, needsBlood: false });
  const form = ORDER_FORMS[kind];
  const context = { on: today, now: `${today}T00:00+09:00`, isInpatient, masters, isChange: false };
  if (!masters) return null;
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={`${kind}を足す`}
      description="開始日は、セットを使うときに決めます。"
      fields={form.fields(context).filter(({ name }) => !DECIDED_LATER.includes(name))}
      initial={initialValues(kind, context)}
      validate={(values) => form.validate?.(values, context) ?? {}}
      onValuesChange={form.onValuesChange}
      action="足す"
      onSave={(values) => onSave({ input: form.input(values, context), summary: summarize(kind, values, masters) })}
    />
  );
}

function summarize(kind: FormOrderKind, values: FormValues, masters: OrderMastersQuery) {
  if (kind === "検体検査") {
    const chosen = values.tests.split(SEPARATOR);
    return masters.labTests
      .filter(({ id }) => chosen.includes(String(id)))
      .map(({ name }) => name)
      .join(SEPARATOR);
  }
  if (kind === "照射") {
    const device = masters.imagingDevices.find(({ id }) => String(id) === values.device)?.name;
    const part = masters.imagingOptions.find(({ id }) => String(id) === values.part)?.name;
    return [device, part, values.side].filter(Boolean).join(" ");
  }
  return parsePicked(values.items)
    .map(({ name, quantity = "", unit = "" }) => `${name} ${quantity}${unit}`.trim())
    .join(SEPARATOR);
}
