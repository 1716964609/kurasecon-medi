"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import type { PatientBasicsFragment } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { normalizeForSearch } from "@/lib/search";
import { SimilarNameNotice } from "@/features/languages/similar-name-notice";
import { usePatientChoices } from "./patient-search";

graphql(`
  fragment PatientBasics on Patient {
    id
    patientNumber
    name
    kana
    formerName
    birthDate
    sex
    postalCode
    address
    phoneNumber
    note
    isTest
    diedAt
  }
`);

const REGISTER_PATIENT = graphql(`
  mutation RegisterPatient($input: PatientInput!) {
    registerPatient(input: $input) {
      patient {
        ...PatientBasics
      }
    }
  }
`);

const UPDATE_PATIENT = graphql(`
  mutation UpdatePatient($id: Long!, $input: PatientInput!) {
    updatePatient(id: $id, input: $input) {
      patient {
        ...PatientBasics
      }
    }
  }
`);

const NEXT_PATIENT_NUMBER = graphql(`
  query NextPatientNumber {
    nextPatientNumber
  }
`);

/** D01 患者の新規登録と、S11 の基本情報の変更（UC-014） */
export function PatientDialog({
  patient,
  initial,
  onClose,
  onSaved,
}: {
  /** 渡すと、その患者を直す */
  patient?: PatientBasicsFragment;
  /** 新しく登録するときの初期値。カードから読んだ内容など */
  initial?: { name: string; kana: string; birthDate: string; sex: string };
  onClose: () => void;
  onSaved?: (patient: PatientBasicsFragment) => unknown;
}) {
  const act = useAction();
  // 次の番号を入れておく。変えてもよく、飛ばしてもよい（UC-014 の手順 3）
  const number = useData(NEXT_PATIENT_NUMBER, {}, { enabled: !patient }).data?.nextPatientNumber;

  async function save(values: FormValues) {
    const input = {
      patientNumber: values.patientNumber,
      name: values.name,
      kana: values.kana,
      birthDate: values.birthDate || null,
      sex: values.sex as PatientBasicsFragment["sex"],
      postalCode: values.postalCode || null,
      address: values.address || null,
      phoneNumber: values.phoneNumber || null,
      note: values.note || null,
      isTest: values.isTest === YES,
      formerName: values.formerName || null,
      diedAt: patient?.diedAt ?? null,
    };
    const saved = patient
      ? (await act(UPDATE_PATIENT, { id: patient.id, input })).updatePatient
      : (await act(REGISTER_PATIENT, { input })).registerPatient;
    await onSaved?.(saved.patient);
    onClose();
  }

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      wide
      title={patient ? "基本情報を直す" : "患者を登録"}
      description="氏名は、保険証のとおりに書いてください。"
      fields={[
        { name: "patientNumber", label: "患者番号", required: true, width: "half" },
        { name: "sex", label: "性別", type: "select", options: ["男", "女", "不明"], required: true, width: "half" },
        { name: "name", label: "氏名", required: true, width: "half" },
        { name: "kana", label: "読み（カタカナ）", required: true, width: "half" },
        { name: "birthDate", label: "生年月日", type: "date", width: "half" },
        { name: "formerName", label: "旧氏名", width: "half" },
        { name: "postalCode", label: "郵便番号", width: "half", placeholder: "例：100-0001" },
        { name: "phoneNumber", label: "電話番号", width: "half" },
        { name: "address", label: "住所" },
        { name: "note", label: "備考" },
        { name: "isTest", label: "練習用の患者（請求から除く）", type: "check" },
      ]}
      initial={
        patient
          ? {
              ...Object.fromEntries(Object.entries(patient).map(([name, value]) => [name, String(value ?? "")])),
              isTest: patient.isTest ? YES : "",
            }
          : initial
      }
      suggested={number ? { patientNumber: number } : undefined}
      note={(values) => (
        <div className="flex flex-col gap-2.5">
          <SameNameNotice name={values.name ?? ""} kana={values.kana ?? ""} exceptId={patient?.id} />
          <SimilarNameNotice name={values.name ?? ""} birthDate={values.birthDate || null} exceptId={patient?.id} />
          {!values.birthDate && (
            <p className="text-xs text-muted-foreground">
              生年月日は空のままでも登録できます。入れるまで会計はできません。
            </p>
          )}
        </div>
      )}
      action={patient ? "保存" : "登録する"}
      onSave={save}
    />
  );
}

/** 保存する前に、同姓同名の患者を見せる（UC-014 の手順 4、A3） */
function SameNameNotice({ name, kana, exceptId }: { name: string; kana: string; exceptId?: number }) {
  const key = normalizeForSearch;
  const byName = usePatientChoices(name) ?? [];
  const byKana = usePatientChoices(kana) ?? [];
  const found = [
    ...byName.filter(({ patient }) => key(patient.name) === key(name)),
    ...byKana.filter(({ patient }) => key(patient.kana) === key(kana) && key(patient.name) !== key(name)),
  ].filter(({ patient }) => patient.id !== exceptId);

  if (found.length === 0) return null;
  return (
    <Notice tone="pending" title="同姓同名の患者がいます">
      {found.map(({ patient }) => (
        <p key={patient.id}>
          {patient.patientNumber}　{patient.name}
          {patient.birthDate && `　${formatShortDate(patient.birthDate)}生`}　{patient.address}
        </p>
      ))}
      生年月日と住所を照らし合わせてください。
    </Notice>
  );
}
