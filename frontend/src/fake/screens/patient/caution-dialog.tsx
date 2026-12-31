"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { nextId, useFakeStore } from "@/fake/store";
import { ALLERGY_KINDS, type Allergy, type AllergyKind, type Infection } from "@/fake/types";

export type CautionTarget =
  { type: "アレルギー"; record?: Allergy; kind?: AllergyKind } | { type: "感染症"; record?: Infection };

type Period = { startDate: string; endDate?: string };
const overlaps = (a: Period, b: FormValues) =>
  (!b.endDate || a.startDate <= b.endDate) && (!a.endDate || a.endDate >= b.startDate);

/** D19 アレルギーと感染症（UC-074） */
export function CautionDialog({
  target,
  patientId,
  onClose,
}: {
  target: CautionTarget | null;
  patientId: string;
  onClose: () => void;
}) {
  const { data, update } = useFakeStore();
  if (!target) return null;

  const { type, record } = target;
  const today = data.now.slice(0, 10);

  function validate(values: FormValues): Record<string, string | undefined> {
    if (values.endDate && values.endDate < values.startDate) return { endDate: "開始日より前にはできません。" };
    // 同じものを、重なる期間で二つ登録できない（BR-222）
    const isDuplicated =
      type === "アレルギー"
        ? data.allergies.some(
            (a) =>
              a.patientId === patientId &&
              a.id !== record?.id &&
              a.substance === values.substance &&
              overlaps(a, values),
          )
        : data.infections.some(
            (i) => i.patientId === patientId && i.id !== record?.id && i.name === values.name && overlaps(i, values),
          );
    return isDuplicated ? { [type === "アレルギー" ? "substance" : "name"]: "もう登録されています。" } : {};
  }

  function save(values: FormValues) {
    const period = { startDate: values.startDate, endDate: values.endDate || undefined };
    if (type === "アレルギー") {
      const kind = values.kind as AllergyKind;
      update((d) => {
        const allergy = {
          id: record?.id ?? nextId(d.allergies),
          patientId,
          kind,
          substance: values.substance,
          ...period,
        };
        return {
          allergies: record ? d.allergies.map((a) => (a.id === record.id ? allergy : a)) : [...d.allergies, allergy],
          allergyConfirmations: [
            ...d.allergyConfirmations,
            { id: nextId(d.allergyConfirmations), patientId, kind, type: "変更", by: d.currentStaff, at: d.now },
          ],
        };
      });
    } else {
      update((d) => {
        const infection = {
          id: record?.id ?? nextId(d.infections),
          patientId,
          name: values.name,
          isSuspected: values.isSuspected === YES,
          isDisclosed: values.isDisclosed === YES,
          ...period,
        };
        return {
          infections: record
            ? d.infections.map((i) => (i.id === record.id ? infection : i))
            : [...d.infections, infection],
        };
      });
    }
    onClose();
  }

  return (
    <FormDialog
      key={`${type}-${record?.id}`}
      open
      onOpenChange={(open) => !open && onClose()}
      title={`${type}を${record ? "直す" : "登録"}`}
      fields={
        type === "アレルギー"
          ? [
              { name: "kind", label: "種類", type: "select", options: ALLERGY_KINDS, required: true },
              { name: "substance", label: "原因の物質", placeholder: "例：ペニシリン系、えび", required: true },
              { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
              { name: "endDate", label: "終了日", type: "date", width: "half" },
            ]
          : [
              { name: "name", label: "感染症名", required: true },
              { name: "isSuspected", label: "疑い", type: "check", width: "half" },
              { name: "isDisclosed", label: "患者に告知済み", type: "check", width: "half" },
              { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
              { name: "endDate", label: "終了日", type: "date", width: "half" },
            ]
      }
      initial={initialValues(target, today)}
      validate={validate}
      onSave={save}
    />
  );
}

function initialValues(target: CautionTarget, today: string): FormValues {
  if (target.type === "アレルギー") {
    const { record, kind } = target;
    return {
      kind: record?.kind ?? kind ?? "薬剤",
      substance: record?.substance ?? "",
      startDate: record?.startDate ?? today,
      endDate: record?.endDate ?? "",
    };
  }
  const { record } = target;
  return {
    name: record?.name ?? "",
    isSuspected: record?.isSuspected ? YES : "",
    isDisclosed: record?.isDisclosed ? YES : "",
    startDate: record?.startDate ?? today,
    endDate: record?.endDate ?? "",
  };
}
