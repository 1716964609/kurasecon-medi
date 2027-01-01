"use client";

import { FormDialog } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { PatientNameInput } from "@/gql/graphql";
import { useAction } from "@/lib/query";
import type { PatientLanguage } from "./language";

const SAVE_NAME = graphql(`
  mutation SavePatientName($id: Long, $patientId: Long!, $input: PatientNameInput!) {
    savePatientName(id: $id, patientId: $patientId, input: $input) {
      ...PatientLanguageFields
    }
  }
`);

const DELETE_NAME = graphql(`
  mutation DeletePatientName($id: Long!) {
    deletePatientName(id: $id) {
      ...PatientLanguageFields
    }
  }
`);

/** BR-454 */
const KINDS: PatientNameInput["kind"][] = ["ローマ字", "漢字", "読み", "通称", "以前の氏名"];
const SOURCES: PatientNameInput["source"][] = ["在留カード", "旅券", "保険の資格確認", "ほかの身分証", "本人の申し出"];

export type NameTarget = Partial<PatientNameInput> & { id?: number };

/** 氏名のほかの表記（UC-099 の手順 4） */
export function NameDialog({
  target,
  patientId,
  onClose,
}: {
  target: NameTarget;
  patientId: PatientLanguage["patientId"];
  onClose: () => void;
}) {
  const act = useAction();
  const { id } = target;
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={id ? "氏名の表記を直す" : "氏名の表記を足す"}
      description="探すときと、本人を確かめるときに使います。請求と処方箋には、保険の氏名を使います。"
      fields={[
        { name: "kind", label: "種類", type: "select", options: KINDS, required: true, width: "half" },
        { name: "source", label: "確かめたもの", type: "select", options: SOURCES, required: true, width: "half" },
        { name: "name", label: "表記", required: true, maxLength: 200, placeholder: "例：KAKUU HANAKO" },
      ]}
      initial={{ kind: target.kind ?? "ローマ字", source: target.source ?? "", name: target.name ?? "" }}
      validate={({ name }) => ({
        name: name?.includes("●")
          ? "「●」は表示できなかった字です。身分証を見て、正しい字を入れてください。"
          : undefined,
      })}
      onSave={async ({ kind, source, name }) => {
        await act(SAVE_NAME, {
          id: id ?? null,
          patientId,
          input: { kind: kind as PatientNameInput["kind"], source: source as PatientNameInput["source"], name },
        });
        onClose();
      }}
      onDelete={
        id
          ? async () => {
              await act(DELETE_NAME, { id });
              onClose();
            }
          : undefined
      }
    />
  );
}
