"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { nextId, useFakeStore } from "@/fake/store";
import type { Insurance, Patient } from "@/fake/types";
import { formatShortDate } from "@/lib/format";
import { normalizeForSearch } from "@/lib/search";

/** 保険を登録するまでは自費として計算する */
const SELF_PAY: Insurance = {
  insuranceSystem: "自費",
  insurerNumber: "",
  number: "",
  relationship: "本人",
  burdenRate: 10,
};

/** D01 患者の新規登録と、S11 の基本情報の変更（UC-014） */
export function PatientDialog({
  open,
  patient,
  initial,
  onOpenChange,
  onSaved,
}: {
  open: boolean;
  /** 渡すと、その患者を直す */
  patient?: Patient;
  /** 新しく登録するときの初期値。カードから読んだ内容など */
  initial?: Partial<Pick<Patient, "name" | "kana" | "birthDate" | "sex">>;
  onOpenChange: (open: boolean) => void;
  onSaved?: (patient: Patient) => void;
}) {
  const { data, update } = useFakeStore();

  const sameName = ({ name = "", kana = "" }: FormValues) =>
    data.patients.filter(
      (p) =>
        p.id !== patient?.id &&
        ((name && normalizeForSearch(p.name) === normalizeForSearch(name)) ||
          (kana && normalizeForSearch(p.kana) === normalizeForSearch(kana))),
    );

  function save(values: FormValues) {
    const fields = {
      patientNumber: values.patientNumber,
      name: values.name,
      kana: values.kana,
      birthDate: values.birthDate,
      sex: values.sex as Patient["sex"],
      address: values.address,
      phone: values.phone,
      note: values.note,
      isTest: values.isTest === YES,
      isBloodTypeConfirmed: values.isBloodTypeConfirmed === YES,
    };
    const id = patient?.id ?? nextId(data.patients);
    update((d) => ({
      patients: patient
        ? d.patients.map((p) => (p.id === id ? { ...p, ...fields } : p))
        : [
            ...d.patients,
            {
              ...fields,
              id,
              insurance: SELF_PAY,
            },
          ],
    }));
    onOpenChange(false);
    onSaved?.({ ...(patient ?? { insurance: SELF_PAY }), ...fields, id });
  }

  return (
    <FormDialog
      open={open}
      onOpenChange={onOpenChange}
      wide
      title={patient ? "基本情報を直す" : "患者を登録"}
      description="氏名は、保険証のとおりに書いてください。"
      fields={[
        { name: "patientNumber", label: "患者番号", required: true, width: "half" },
        { name: "sex", label: "性別", type: "select", options: ["男", "女", "不明"], required: true, width: "half" },
        { name: "name", label: "氏名", required: true, width: "half" },
        { name: "kana", label: "読み（カタカナ）", required: true, width: "half" },
        { name: "birthDate", label: "生年月日", type: "date", width: "half" },
        { name: "phone", label: "電話番号", width: "half" },
        { name: "address", label: "住所" },
        { name: "note", label: "備考" },
        { name: "isTest", label: "練習用の患者（請求から除く）", type: "check", width: "half" },
        { name: "isBloodTypeConfirmed", label: "血液型が確定している", type: "check", width: "half" },
      ]}
      initial={
        patient
          ? {
              patientNumber: patient.patientNumber,
              name: patient.name,
              kana: patient.kana,
              birthDate: patient.birthDate,
              sex: patient.sex,
              phone: patient.phone ?? "",
              address: patient.address ?? "",
              note: patient.note ?? "",
              isTest: patient.isTest ? YES : "",
              isBloodTypeConfirmed: patient.isBloodTypeConfirmed ? YES : "",
            }
          : {
              ...initial,
              patientNumber: String(Math.max(...data.patients.map((p) => Number(p.patientNumber))) + 1).padStart(
                8,
                "0",
              ),
            }
      }
      validate={({ patientNumber }) => ({
        patientNumber: data.patients.some((p) => p.id !== patient?.id && p.patientNumber === patientNumber)
          ? "この番号は、もう使われています。"
          : undefined,
      })}
      note={(values) => {
        const found = sameName(values);
        return (
          <div className="flex flex-col gap-2.5">
            {found.length > 0 && (
              <Notice tone="pending" title="同姓同名の患者がいます">
                {found.map((p) => (
                  <p key={p.id}>
                    {p.patientNumber}　{p.name}　{formatShortDate(p.birthDate)}生　{p.address}
                  </p>
                ))}
                生年月日と住所を照らし合わせてください。
              </Notice>
            )}
            {!values.birthDate && (
              <p className="text-xs text-muted-foreground">
                生年月日は空のままでも登録できます。入れるまで会計はできません。
              </p>
            )}
          </div>
        );
      }}
      action={patient ? "保存" : "登録する"}
      onSave={save}
    />
  );
}
