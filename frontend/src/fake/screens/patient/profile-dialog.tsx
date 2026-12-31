"use client";

import { FormDialog, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { nextId, useFakeStore } from "@/fake/store";
import type { Insurance, Patient, ProfileEntry } from "@/fake/types";
import { addDays, addMonths, formatShortDate } from "@/lib/format";
import { PROFILE_FORMS, type ProfileKind } from "./profile-forms";

export type ProfileTarget = { kind: ProfileKind; entry?: ProfileEntry };

/** D04 保険と公費の登録、D05 過去の入院（UC-019～022） */
export function ProfileDialog({
  target,
  patient,
  onClose,
}: {
  target: ProfileTarget | null;
  patient: Patient;
  onClose: () => void;
}) {
  const { data, update } = useFakeStore();
  if (!target) return null;

  const { kind, entry } = target;
  const form = PROFILE_FORMS[kind];
  const today = data.now.slice(0, 10);
  const others = data.profileEntries.filter((e) => e.patientId === patient.id && e.kind === kind && e.id !== entry?.id);

  function validate({ startDate, endDate }: FormValues) {
    if (startDate && endDate && endDate < startDate) return { endDate: "開始日より前にはできません。" };
    const overlaps =
      form.isExclusive &&
      startDate &&
      others.some(
        ({ values: v }) => (!v.endDate || v.endDate >= startDate) && (!endDate || (v.startDate ?? "") <= endDate),
      );
    return overlaps ? { startDate: "登録済みのものと、期間が重なっています。" } : ({} as Record<string, undefined>);
  }

  function save(values: FormValues) {
    update((d) => ({
      profileEntries: entry
        ? d.profileEntries.map((e) => (e.id === entry.id ? { ...e, values } : e))
        : [...d.profileEntries, { id: nextId(d.profileEntries), patientId: patient.id, kind, values }],
      // 今日使える医療保険は、会計でも使う
      patients:
        kind === "医療保険" && values.startDate <= today && (!values.endDate || values.endDate >= today)
          ? d.patients.map((p) => (p.id === patient.id ? { ...p, insurance: toInsurance(values) } : p))
          : d.patients,
      // 保留中に保険が変わったレセプトは、確かめるまで出せないようにする（BR-206）
      claims:
        kind === "医療保険"
          ? d.claims.map((c) =>
              c.patientId === patient.id && c.status === "請求保留" ? { ...c, status: "システム保留" } : c,
            )
          : d.claims,
    }));
    onClose();
  }

  return (
    <FormDialog
      key={`${kind}-${entry?.id}`}
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={`${kind}を${entry ? "直す" : "登録"}`}
      description={form.description}
      fields={form.fields(data)}
      initial={entry?.values ?? { startDate: kind === "過去の入院" ? "" : today }}
      validate={validate}
      note={(values) => (
        <div className="flex flex-col gap-2.5">
          {kind === "過去の入院" && <CountingNote values={values} admittedOn={admissionDate(patient.id)} />}
          {form.warnings?.(values).map((warning) => (
            <Notice key={warning} tone="pending">
              {warning}
            </Notice>
          ))}
        </div>
      )}
      onSave={save}
    />
  );

  function admissionDate(patientId: string) {
    return data.hospitalizations.find((h) => h.patientId === patientId && h.status !== "退院済")?.admittedOn ?? today;
  }
}

/** 入院の日数を続けて数えるか、新しく数え始めるかを示す（BR-048） */
function CountingNote({ values, admittedOn }: { values: FormValues; admittedOn: string }) {
  const { startDate, endDate, isRelapse, isSpecialDisease } = values;
  if (!startDate || !endDate || endDate < startDate) return null;
  const months = isSpecialDisease ? 1 : 3;
  const isFarApart = addMonths(endDate, months) <= admittedOn;

  if (isRelapse || isFarApart) {
    return (
      <Notice tone="info" title="新しく数え始めます">
        {isRelapse ? "治癒したあとの、新しい発病のためです。" : `退院から ${months} か月以上たっているためです。`}
        起算日は、入院日の {formatShortDate(admittedOn)} です。
      </Notice>
    );
  }
  const days = Math.round((Date.parse(endDate) - Date.parse(startDate)) / 86_400_000) + 1;
  return (
    <Notice tone="info" title="続けて数えます">
      起算日は {formatShortDate(startDate)}、前の入院の日数は {days} 日です。
      {endDate > addDays(admittedOn, 0) && "退院日が、今回の入院日より後になっています。"}
    </Notice>
  );
}

function toInsurance(values: FormValues): Insurance {
  return {
    insuranceSystem: values.insuranceSystem,
    insurerNumber: values.insurerNumber,
    number: values.number,
    relationship: values.relationship as Insurance["relationship"],
    burdenRate: values.insuranceSystem.endsWith("（特別療養費）") ? 10 : Number(values.burdenRate),
  };
}
