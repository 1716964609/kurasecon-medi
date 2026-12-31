"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { PatientPrecautionsQuery } from "@/gql/graphql";
import { useAction } from "@/lib/query";

type Precautions = PatientPrecautionsQuery["patientPrecautions"];
export type Allergy = Precautions["allergies"][number];
export type Infection = Precautions["infections"][number];
export type CautionTarget =
  { type: "アレルギー"; record?: Allergy; category?: Allergy["category"] } | { type: "感染症"; record?: Infection };

export const ALLERGY_CATEGORIES = ["薬剤", "食品", "その他"] as const;

const REGISTER_ALLERGY = graphql(`
  mutation RegisterAllergy($patientId: Long!, $input: AllergyInput!) {
    registerPatientAllergy(patientId: $patientId, input: $input) {
      allergies {
        id
      }
    }
  }
`);
const UPDATE_ALLERGY = graphql(`
  mutation UpdateAllergy($id: Long!, $input: AllergyInput!) {
    updatePatientAllergy(id: $id, input: $input) {
      allergies {
        id
      }
    }
  }
`);
const DELETE_ALLERGY = graphql(`
  mutation DeleteAllergy($id: Long!) {
    deletePatientAllergy(id: $id) {
      allergies {
        id
      }
    }
  }
`);
const REGISTER_INFECTION = graphql(`
  mutation RegisterInfection($patientId: Long!, $input: InfectionInput!) {
    registerPatientInfection(patientId: $patientId, input: $input) {
      infections {
        id
      }
    }
  }
`);
const UPDATE_INFECTION = graphql(`
  mutation UpdateInfection($id: Long!, $input: InfectionInput!) {
    updatePatientInfection(id: $id, input: $input) {
      infections {
        id
      }
    }
  }
`);
const DELETE_INFECTION = graphql(`
  mutation DeleteInfection($id: Long!) {
    deletePatientInfection(id: $id) {
      infections {
        id
      }
    }
  }
`);

const PERIOD = [
  { name: "startedOn", label: "開始日", type: "date", required: true, width: "half" },
  { name: "endedOn", label: "終了日", type: "date", width: "half" },
] as const;

/** D19 アレルギーと感染症（UC-074） */
export function CautionDialog({
  target,
  patientId,
  today,
  onClose,
}: {
  target: CautionTarget;
  patientId: number;
  today: string;
  onClose: () => void;
}) {
  const act = useAction();
  const { type, record } = target;

  async function save(values: FormValues) {
    const period = { startedOn: values.startedOn, endedOn: values.endedOn || null };
    if (type === "アレルギー") {
      const input = {
        category: values.category as Allergy["category"],
        name: values.name,
        medicineCode: target.record?.name === values.name ? target.record.medicineCode : null,
        ...period,
      };
      await (record ? act(UPDATE_ALLERGY, { id: record.id, input }) : act(REGISTER_ALLERGY, { patientId, input }));
    } else {
      const input = {
        name: values.name,
        isSuspected: values.isSuspected === YES,
        isDisclosed: values.isDisclosed === YES,
        ...period,
      };
      await (record ? act(UPDATE_INFECTION, { id: record.id, input }) : act(REGISTER_INFECTION, { patientId, input }));
    }
    onClose();
  }

  async function remove(id: number) {
    await (type === "アレルギー" ? act(DELETE_ALLERGY, { id }) : act(DELETE_INFECTION, { id }));
    onClose();
  }

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={`${type}を${record ? "直す" : "登録"}`}
      description={record ? "終わったときは終了日を入れます。間違えて登録したものは、削除します。" : undefined}
      fields={
        type === "アレルギー"
          ? [
              { name: "category", label: "種類", type: "select", options: ALLERGY_CATEGORIES, required: true },
              { name: "name", label: "原因の物質", placeholder: "例：ペニシリン系、えび", required: true },
              ...PERIOD,
            ]
          : [
              { name: "name", label: "感染症名", required: true },
              { name: "isSuspected", label: "疑い", type: "check", width: "half" },
              { name: "isDisclosed", label: "患者に告知済み", type: "check", width: "half" },
              ...PERIOD,
            ]
      }
      initial={{
        category: type === "アレルギー" ? (target.record?.category ?? target.category ?? "薬剤") : "",
        name: record?.name ?? "",
        isSuspected: type === "感染症" && target.record?.isSuspected ? YES : "",
        isDisclosed: type === "感染症" && target.record?.isDisclosed ? YES : "",
        startedOn: record?.startedOn ?? today,
        endedOn: record?.endedOn ?? "",
      }}
      onSave={save}
      onDelete={record && (() => remove(record.id))}
    />
  );
}
