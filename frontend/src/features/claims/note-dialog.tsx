"use client";

import { FormDialog, YES, type FormValues } from "@/components/form-dialog";
import { commentField } from "@/features/settings/code-field";
import { graphql } from "@/gql";
import type { ReceiptRemarkInput } from "@/gql/graphql";
import { useAction, useData } from "@/lib/query";
import type { ReceiptRow } from "./receipts";

const SPECIAL_NOTE_CODES = graphql(`
  query SpecialNoteCodes {
    specialNoteCodes {
      label
    }
  }
`);

const REGISTER_REMARK = graphql(`
  mutation RegisterReceiptRemark($patientId: Long!, $input: ReceiptRemarkInput!) {
    registerReceiptRemark(patientId: $patientId, input: $input) {
      id
    }
  }
`);

const UPDATE_REMARK = graphql(`
  mutation UpdateReceiptRemark($id: Long!, $input: ReceiptRemarkInput!) {
    updateReceiptRemark(id: $id, input: $input) {
      id
    }
  }
`);

const REGISTER_DESCRIPTIONS = graphql(`
  mutation RegisterSymptomDescriptions($patientId: Long!, $input: SymptomDescriptionInput!) {
    registerSymptomDescriptions(patientId: $patientId, input: $input) {
      id
    }
  }
`);

const UPDATE_DESCRIPTIONS = graphql(`
  mutation UpdateSymptomDescriptions($id: Long!, $input: SymptomDescriptionInput!) {
    updateSymptomDescriptions(id: $id, input: $input) {
      id
    }
  }
`);

const REGISTER_SPECIAL_NOTE = graphql(`
  mutation RegisterSpecialNote($patientId: Long!, $input: SpecialNoteInput!) {
    registerSpecialNote(patientId: $patientId, input: $input) {
      id
    }
  }
`);

const UPDATE_SPECIAL_NOTE = graphql(`
  mutation UpdateSpecialNote($id: Long!, $input: SpecialNoteInput!) {
    updateSpecialNote(id: $id, input: $input) {
      id
    }
  }
`);

/** レセプトに書き足したもの。症状詳記は、四つの項目で一組にする */
export type Note = {
  kind: "摘要欄" | "症状詳記" | "特記事項";
  id: number;
  summary: string;
  /** ほかの記録から自動で作ったもの。ここでは直せない */
  isAutomatic?: boolean;
  /** 選択式のコメント。value は、文面の後ろに書き足した値 */
  comment?: { code: string; text: string; value: string };
  isThisInsuranceOnly?: boolean;
  /** 摘要欄と症状詳記は年月、特記事項は日付 */
  from: string;
  to: string | null;
  texts: string[];
};

const KINDS = ["摘要欄", "症状詳記", "特記事項"] as const;
const FREE = "自由に書く";
const CHOICE = "選択式のコメント";

const DESCRIPTIONS = [
  { name: "clinicalSymptoms", label: "01 主たる疾患の臨床症状" },
  { name: "findings", label: "02 主たる疾患の診察・検査所見" },
  { name: "necessity", label: "03 主な治療行為の必要性" },
  { name: "progress", label: "04 主な治療行為の経過" },
] as const;

/** 摘要欄のコメント、症状詳記、特記事項を書き足す（UC-068 の A1） */
export function NoteDialog({ row, note, onClose }: { row: ReceiptRow; note?: Note; onClose: () => void }) {
  const act = useAction();
  const codes = useData(SPECIAL_NOTE_CODES, {}).data?.specialNoteCodes ?? [];
  const { receipt, patient, insuranceName } = row;
  const isKind = (kind: Note["kind"]) => (values: FormValues) => values.kind === kind;
  const hasMonths = (values: FormValues) => values.kind !== "特記事項";

  async function save(values: FormValues) {
    const target = {
      scope: receipt.scope,
      insuranceCombinationId: values.isThisInsuranceOnly === YES ? receipt.insuranceCombinationId : null,
      monthFrom: values.monthFrom,
      monthTo: values.monthTo || null,
    };
    if (values.kind === "特記事項") {
      const input = { code: values.code, startDate: values.startDate, endDate: values.endDate || null };
      await (note
        ? act(UPDATE_SPECIAL_NOTE, { id: note.id, input })
        : act(REGISTER_SPECIAL_NOTE, { patientId: patient.id, input }));
    } else if (values.kind === "症状詳記") {
      const { clinicalSymptoms, findings, necessity, progress } = values;
      const input = { ...target, clinicalSymptoms, findings, necessity, progress };
      await (note
        ? act(UPDATE_DESCRIPTIONS, { id: note.id, input })
        : act(REGISTER_DESCRIPTIONS, { patientId: patient.id, input }));
    } else {
      const input: ReceiptRemarkInput = {
        ...target,
        ...(values.form === CHOICE
          ? { commentCode: values.commentCode, commentValue: values.commentValue || null }
          : { text: values.text }),
      };
      await (note
        ? act(UPDATE_REMARK, { id: note.id, input })
        : act(REGISTER_REMARK, { patientId: patient.id, input }));
    }
    onClose();
  }

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={note ? `${note.kind}を直す` : "レセプトに書き足す"}
      description="期間の中の月には、毎月自動で出ます。"
      fields={[
        {
          name: "kind",
          label: "種類",
          type: "select",
          options: KINDS,
          required: true,
          width: "half",
          disabled: note !== undefined,
        },
        {
          name: "form",
          label: "書き方",
          type: "select",
          options: [FREE, CHOICE],
          required: true,
          width: "half",
          when: isKind("摘要欄"),
        },
        {
          name: "text",
          label: "内容",
          type: "textarea",
          required: true,
          when: (values) => values.kind === "摘要欄" && values.form !== CHOICE,
        },
        commentField({
          name: "commentCode",
          label: "コメント",
          required: true,
          nameOfCode: (code) => (code === note?.comment?.code ? note.comment.text : undefined),
          when: (values) => values.kind === "摘要欄" && values.form === CHOICE,
        }),
        {
          name: "commentValue",
          label: "記入する値",
          width: "half",
          when: (values) => values.kind === "摘要欄" && values.form === CHOICE,
        },
        ...DESCRIPTIONS.map(({ name, label }) => ({
          name,
          label,
          type: "textarea" as const,
          required: true,
          when: isKind("症状詳記"),
        })),
        {
          name: "code",
          label: "特記事項",
          type: "select",
          options: codes.map(({ label }) => label),
          required: true,
          width: "half",
          when: isKind("特記事項"),
        },
        {
          name: "startDate",
          label: "開始日",
          type: "date",
          required: true,
          width: "half",
          when: isKind("特記事項"),
        },
        { name: "endDate", label: "終了日", type: "date", width: "half", when: isKind("特記事項") },
        { name: "monthFrom", label: "開始月", type: "month", required: true, width: "half", when: hasMonths },
        {
          name: "monthTo",
          label: "終了月（空なら、ずっと）",
          type: "month",
          width: "half",
          when: hasMonths,
        },
        {
          name: "isThisInsuranceOnly",
          label: `「${insuranceName}」のレセプトだけに載せる`,
          type: "check",
          when: hasMonths,
        },
      ]}
      initial={{
        kind: note?.kind ?? "摘要欄",
        form: note?.comment ? CHOICE : FREE,
        isThisInsuranceOnly: note?.isThisInsuranceOnly ? YES : "",
        ...(note?.kind === "特記事項"
          ? { code: note.texts[0], startDate: note.from, endDate: note.to ?? "" }
          : {
              monthFrom: note?.from ?? receipt.treatmentMonth,
              monthTo: note ? (note.to ?? "") : receipt.treatmentMonth,
              startDate: `${receipt.treatmentMonth}-01`,
            }),
        ...(note?.kind === "摘要欄" &&
          (note.comment
            ? { commentCode: note.comment.code, commentValue: note.comment.value }
            : { text: note.texts[0] })),
        ...(note?.kind === "症状詳記" &&
          Object.fromEntries(DESCRIPTIONS.map(({ name }, index) => [name, note.texts[index] ?? ""]))),
      }}
      onSave={save}
    />
  );
}
