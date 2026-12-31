"use client";

import { FormDialog } from "@/components/form-dialog";
import { graphql } from "@/gql";
import { useAction, useData } from "@/lib/query";

const TEMPLATES = graphql(`
  query RecordTemplates {
    recordTemplates {
      id
      name
      content
    }
  }
`);

const INSERT = graphql(`
  mutation InsertRecordTemplate($sessionId: Long!, $id: Long!) {
    insertRecordTemplate(sessionId: $sessionId, recordTemplateId: $id) {
      id
    }
  }
`);

/** テンプレートの文章を、今日の診療録の後ろに入れる（UC-027 の A3） */
export function TemplateDialog({
  sessionId,
  beforeInsert,
  onClose,
}: {
  sessionId: number;
  beforeInsert: () => Promise<unknown>;
  onClose: () => void;
}) {
  const act = useAction();
  const templates = useData(TEMPLATES, {}).data?.recordTemplates ?? [];
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="テンプレートから入れる"
      description="本文の後ろに入ります。"
      fields={[
        {
          name: "template",
          label: "テンプレート",
          type: "select",
          options: templates.map(({ id, name }) => ({ value: String(id), label: name })),
          required: true,
        },
      ]}
      note={({ template }) => {
        const content = templates.find(({ id }) => String(id) === template)?.content;
        return content && <p className="rounded-lg bg-paper px-3.5 py-2.5 whitespace-pre-wrap">{content}</p>;
      }}
      action="入れる"
      onSave={async ({ template }) => {
        await beforeInsert();
        await act(INSERT, { sessionId, id: Number(template) });
        onClose();
      }}
    />
  );
}
