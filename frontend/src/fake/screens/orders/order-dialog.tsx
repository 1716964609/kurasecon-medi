"use client";

import { FormDialog } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { useFakeStore } from "@/fake/store";
import type { AllergyKind, Order, OrderContent, OrderKind, Patient } from "@/fake/types";
import { AllergyNote } from "@/fake/screens/patient/cautions";
import { formatShortDate } from "@/lib/format";
import { ORDER_FORMS, additionSummary, bagsOf, standardLimit, toOrder, toValues, type OrderScope } from "./order-forms";
import { copyPrescription } from "./prescription";
import { PrescriptionDialog } from "./prescription-dialog";

/** order は直す元、copyOf は写す元 */
export type OrderTarget = { kind: OrderKind; order?: Order; copyOf?: Order };

/** 入力のときに見せるアレルギーの種類（BR-224） */
const ALLERGY_OF: Partial<Record<OrderKind, AllergyKind>> = { 処方: "薬剤", 注射: "薬剤", 食事: "食品" };

const NOT_COPIED = { additionTarget: "", additionFromKind: "", additionFrom: "", acutePeriods: "" };

/** D08 オーダーの入力。target がないときは閉じている */
export function OrderDialog({
  target,
  patient,
  scope,
  today,
  onClose,
  onSave,
}: {
  target: OrderTarget | null;
  /** セットを作るときは渡さない */
  patient?: Patient;
  scope: OrderScope;
  today: string;
  onClose: () => void;
  onSave: (input: { content: OrderContent; startDate?: string; endDate?: string }) => void;
}) {
  const { data } = useFakeStore();
  const allergyKind = target && ALLERGY_OF[target.kind];
  const allergyNote = allergyKind && patient && <AllergyNote patientId={patient.id} kind={allergyKind} />;

  const stay = data.hospitalizations.find((h) => h.patientId === patient?.id && h.status !== "退院済");

  if (!target || target.kind === "処方") {
    const writer = data.staffMembers.find((s) => s.name === data.currentStaff);
    const wardId = data.rooms.find((r) => r.id === stay?.roomId)?.wardId;
    const schedule = data.prescriptionSchedules.find((s) => wardId && s.wardIds.includes(wardId));
    const source = target?.order ?? target?.copyOf;
    const situation = {
      patient,
      on: today,
      isInpatient: scope === "入院",
      canPrescribeNarcotic: writer?.role === "医師" && !!writer.narcoticLicense,
      regular: schedule && {
        cycle: schedule.cycle,
        dates: schedule.dates.filter((d) => d.deadline > data.now).map((d) => d.on),
      },
      usesRefill: scope === "外来" && data.institution.usesRefill,
    };
    return (
      <PrescriptionDialog
        open={target !== null}
        onOpenChange={(open) => !open && onClose()}
        title={target?.order ? "処方を直す" : target?.copyOf ? "処方を複製" : "処方を追加"}
        prescription={
          source?.kind !== "処方" ? undefined : target?.order ? source : copyPrescription(source, situation)
        }
        startDate={target?.order?.startDate}
        situation={situation}
        medicines={data.medicines}
        usages={data.usages}
        note={allergyNote}
        onSave={(content, startDate) => onSave({ content, startDate })}
      />
    );
  }

  const { kind, order, copyOf } = target;
  const form = ORDER_FORMS[kind];
  const context = { data, scope };

  return (
    <FormDialog
      key={`${kind}-${order?.id}-${copyOf?.id}`}
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={`${kind}を${order ? "直す" : copyOf ? "複製" : "追加"}`}
      description={form.description}
      fields={form.fields(context)}
      initial={
        order
          ? toValues(order)
          : {
              quantity: "1",
              dose: "1",
              // 期間、実施、加算は、写さずに入れ直す
              ...(copyOf && { ...toValues(copyOf), endDate: "", isDone: "", ...NOT_COPIED }),
              startDate: today,
              performedAt: data.now,
              earlyFrom: stay?.admittedOn ?? today,
              unverifiedReason: "病棟の配置薬を先に使ったため",
            }
      }
      validate={(values) => form.validate?.(values, context) ?? {}}
      onValuesChange={form.onValuesChange}
      note={(values) => (
        <div className="flex flex-col gap-2.5">
          {allergyNote}
          {kind === "リハビリ" && scope === "入院" && additionSummary(values) && (
            <Notice tone="info" title="加算の期限">
              {additionSummary(values)}。
            </Notice>
          )}
          {kind === "リハビリ" && standardLimit(values) && (
            <Notice tone="info">
              標準的算定日数は {standardLimit(values)!.days} 日で、{formatShortDate(standardLimit(values)!.lastDate)}{" "}
              までです。
            </Notice>
          )}
          {kind === "検体検査" && patient && (
            <DuplicateTests patientId={patient.id} values={values} orderId={order?.id} />
          )}
          {kind === "輸血" && bagsOf(values, data) && (
            <Notice tone="info">
              {bagsOf(values, data)!.bags} 袋、およそ {bagsOf(values, data)!.volume} mL です。
            </Notice>
          )}
          {kind === "輸血" && patient && !patient.isBloodTypeConfirmed && (
            <Notice tone="problem" title="血液型がまだ確定していません">
              先に、検体検査で血液型を調べてください。
            </Notice>
          )}
          {kind === "輸血" &&
            patient &&
            !data.patientFiles.some((f) => f.patientId === patient.id && f.folder === "同意書") && (
              <Notice tone="pending">輸血の同意書が、患者のファイルにありません。</Notice>
            )}
        </div>
      )}
      onSave={(values) => onSave(toOrder(kind, values))}
    />
  );
}

/** 同じ日に、同じ項目がもう出ていることを知らせる。続けて保存はできる（UC-038 の A1） */
function DuplicateTests({
  patientId,
  values,
  orderId,
}: {
  patientId: string;
  values: Record<string, string>;
  orderId?: string;
}) {
  const { data } = useFakeStore();
  const existing = data.orders.flatMap((o) =>
    o.kind === "検体検査" && o.patientId === patientId && o.id !== orderId && o.startDate === values.startDate
      ? o.tests
      : [],
  );
  const duplicated = (values.tests ?? "").split("、").filter((test) => existing.includes(test));
  if (duplicated.length === 0) return null;
  return <Notice tone="pending">{duplicated.join("、")}は、同じ日にもうオーダーがあります。</Notice>;
}
