"use client";

import { FormDialog } from "@/components/form-dialog";
import { graphql } from "@/gql";
import type { InpatientRecordsQuery } from "@/gql/graphql";
import { toLocal, toOffset } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { composeRecord, parseRecord } from "./record-content";

const CHOICES = graphql(`
  query RecordChoices {
    clinicalDocumentTypes {
      id
      name
    }
    recordTemplates {
      id
      name
      content
      clinicalDocumentTypeId
    }
  }
`);

const ADD = graphql(`
  mutation AddInpatientRecord($hospitalizationId: Long!, $input: InpatientRecordInput!) {
    addInpatientRecord(hospitalizationId: $hospitalizationId, input: $input) {
      record {
        id
      }
    }
  }
`);

const UPDATE = graphql(`
  mutation UpdateInpatientRecord($id: Long!, $input: InpatientRecordInput!) {
    updateInpatientRecord(id: $id, input: $input) {
      record {
        id
      }
    }
  }
`);

export type InpatientRecord = InpatientRecordsQuery["inpatientRecords"][number];

/** 入院記録を書く、直す（UC-028） */
export function InpatientRecordDialog({
  hospitalizationId,
  view,
  now,
  onClose,
}: {
  hospitalizationId: number;
  /** 直す元 */
  view?: InpatientRecord;
  now: string;
  onClose: () => void;
}) {
  const act = useAction();
  const { data } = useData(CHOICES, {});
  if (!data) return null;
  const { clinicalDocumentTypes: types, recordTemplates: templates } = data;
  const templatesOf = (type: string) => templates.filter((t) => String(t.clinicalDocumentTypeId) === type);
  const { text, fileIds } = parseRecord(view?.record.content ?? "");

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={view ? "記録を直す" : "記録を書く"}
      description={view && "直す前の内容は、履歴に残ります。"}
      fields={[
        {
          name: "type",
          label: "分類",
          type: "select",
          options: types.map(({ id, name }) => ({ value: String(id), label: name })),
          required: true,
          width: "half",
        },
        { name: "at", label: "実施日時", type: "datetime-local", required: true, width: "half" },
        ...types.map(({ id }) => ({
          name: "template",
          label: "テンプレート",
          type: "select" as const,
          options: templatesOf(String(id)).map((t) => ({ value: String(t.id), label: t.name })),
          when: (values: Record<string, string>) => values.type === String(id) && templatesOf(String(id)).length > 0,
        })),
        { name: "content", label: "本文", type: "textarea", required: true },
      ]}
      initial={{
        type: String(view?.type.id ?? types[0]?.id ?? ""),
        at: view ? toLocal(view.record.performedAt) : now,
        content: text,
      }}
      onValuesChange={(values, changed) => {
        const template = changed === "template" && templates.find(({ id }) => String(id) === values.template);
        return template
          ? { ...values, content: [values.content, template.content].filter(Boolean).join("\n") }
          : values;
      }}
      onSave={async ({ type, at, content }) => {
        const input = {
          clinicalDocumentTypeId: Number(type),
          // 時刻を変えなければ、秒まで元のまま残す
          performedAt: view && toLocal(view.record.performedAt) === at ? view.record.performedAt : toOffset(at),
          content: composeRecord(content, fileIds),
          format: view?.record.format,
        };
        await (view ? act(UPDATE, { id: view.record.id, input }) : act(ADD, { hospitalizationId, input }));
        onClose();
      }}
    />
  );
}
