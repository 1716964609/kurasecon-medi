"use client";

import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { PrintDialog } from "@/components/print-dialog";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { usePatientFiles } from "@/features/files/patient-files";
import { graphql } from "@/gql";
import type { UninsuredConsentsQuery } from "@/gql/graphql";
import { formatDateTime, formatShortDate, toLocal } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { ConsentDialog } from "./consent-dialog";

const CONSENTS = graphql(`
  query UninsuredConsents($patientId: Long!) {
    uninsuredConsents(patientId: $patientId) {
      serviceName
      roomName
      explainedByName
      state
      consent {
        id
        amount
        explainedAt
        consentedOn
        revokedOn
        notCollectedReason
      }
    }
  }
`);

const FORM = graphql(`
  query UninsuredConsentForm($ids: [Long!]!) {
    uninsuredConsentForm(ids: $ids)
  }
`);

const RECORD = graphql(`
  mutation RecordUninsuredConsent($ids: [Long!]!, $fileId: Long!, $consentedOn: Date) {
    recordUninsuredConsent(ids: $ids, patientFileId: $fileId, consentedOn: $consentedOn) {
      state
    }
  }
`);

const DECLINE = graphql(`
  mutation DeclineUninsuredConsent($ids: [Long!]!, $reason: String!) {
    declineUninsuredConsent(ids: $ids, reason: $reason) {
      state
    }
  }
`);

const REVOKE = graphql(`
  mutation RevokeUninsuredConsent($id: Long!, $revokedOn: Date) {
    revokeUninsuredConsent(id: $id, revokedOn: $revokedOn) {
      state
    }
  }
`);

type Consent = UninsuredConsentsQuery["uninsuredConsents"][number];

const STATE_VARIANT = { 説明済: "pending", 同意済: "done", 同意しない: "outline", 無効: "outline" } as const;

type Dialog = { kind: "説明" } | { kind: "印刷" | "同意" | "同意しない" | "取り消し"; targets: Consent[] };

/** 保険外費用の説明と同意（UC-057） */
export function ConsentsSection({
  patient: { id: patientId, patientNumber },
  today,
}: {
  patient: { id: number; patientNumber: string };
  today: string;
}) {
  const act = useAction();
  const query = useData(CONSENTS, { patientId });
  const files = usePatientFiles(patientId).data?.patientFiles ?? [];
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const close = () => setDialog(null);
  const consents = query.data?.uninsuredConsents ?? [];
  const targets = dialog && dialog.kind !== "説明" ? dialog.targets : [];
  const ids = targets.map(({ consent }) => consent.id);
  const names = targets.map(({ serviceName }) => serviceName).join("、");

  /** 一度に説明した費用は、一枚の同意書にまとめる（BR-147）。記録した時刻はわずかに違うので、分までで比べる */
  const togetherWith = ({ consent }: Consent) =>
    consents.filter(
      (other) =>
        other.state === "説明済" && other.consent.explainedAt.slice(0, 16) === consent.explainedAt.slice(0, 16),
    );

  const button = (label: string, onClick: () => void) => (
    <Button variant="secondary" size="xs" onClick={onClick}>
      {label}
    </Button>
  );

  return (
    <Section
      title="保険外費用の同意"
      note="同意書のある費用だけを、同意日から会計に入れます"
      actions={
        <Button variant="secondary" size="sm" onClick={() => setDialog({ kind: "説明" })}>
          費用を説明する
        </Button>
      }
    >
      <Loaded query={query}>
        {({ uninsuredConsents }) => (
          <DataTable
            rows={uninsuredConsents.map((row) => ({ ...row, id: String(row.consent.id) }))}
            title={(row) => row.serviceName}
            titleHeader="費用"
            detail={(row) => row.roomName ?? row.consent.notCollectedReason}
            columns={[
              {
                header: "金額（税込）",
                width: "w-28",
                align: "right",
                cell: ({ consent }) => formatYen(Number(consent.amount)),
              },
              {
                header: "説明",
                width: "w-52",
                cell: ({ consent, explainedByName }) =>
                  `${formatDateTime(toLocal(consent.explainedAt))}　${explainedByName}`,
              },
              {
                header: "同意日",
                width: "w-24",
                cell: ({ consent }) => (consent.consentedOn ? formatShortDate(consent.consentedOn) : "―"),
              },
              {
                header: "状態",
                width: "w-24",
                cell: ({ state }) => <Badge variant={STATE_VARIANT[state]}>{state}</Badge>,
              },
              {
                header: "操作",
                width: "w-72",
                cell: (row) => (
                  <span className="flex gap-1.5">
                    {row.state === "説明済" && (
                      <>
                        {button("同意書を印刷", () => setDialog({ kind: "印刷", targets: togetherWith(row) }))}
                        {button("同意を登録", () => setDialog({ kind: "同意", targets: togetherWith(row) }))}
                        {button("同意しない", () => setDialog({ kind: "同意しない", targets: [row] }))}
                      </>
                    )}
                    {row.state === "同意済" &&
                      button("取り消す", () => setDialog({ kind: "取り消し", targets: [row] }))}
                  </span>
                ),
              },
            ]}
            empty="同意の記録はまだありません。"
          />
        )}
      </Loaded>

      {dialog?.kind === "説明" && <ConsentDialog patientId={patientId} today={today} onClose={close} />}
      {dialog?.kind === "印刷" && <ConsentForm ids={ids} patientNumber={patientNumber} onClose={close} />}
      {dialog?.kind === "同意" && (
        <FormDialog
          open
          onOpenChange={close}
          title="同意を登録"
          description={`${names} の同意書を受け取ったら登録します。`}
          fields={[
            {
              name: "file",
              label: "署名した同意書（先に「ファイル」に入れます）",
              type: "select",
              options: files
                .toSorted((a, b) => b.uploadedAt.localeCompare(a.uploadedAt))
                .map(({ id, title }) => ({ value: String(id), label: title })),
              required: true,
            },
            { name: "consentedOn", label: "同意日", type: "date", required: true },
          ]}
          initial={{ consentedOn: today }}
          action="登録"
          onSave={async ({ file, consentedOn }) => {
            await act(RECORD, { ids, fileId: Number(file), consentedOn });
            close();
          }}
        />
      )}
      {dialog?.kind === "同意しない" && (
        <FormDialog
          open
          onOpenChange={close}
          title="同意しなかったことを記録"
          description={`${names} は、会計に入れません。`}
          fields={[{ name: "reason", label: "理由", required: true }]}
          action="記録"
          onSave={async ({ reason }) => {
            await act(DECLINE, { ids, reason });
            close();
          }}
        />
      )}
      {dialog?.kind === "取り消し" && (
        <FormDialog
          open
          onOpenChange={close}
          title="同意を取り消す"
          description={`${names} は、取り消した日から会計に入れません。`}
          fields={[{ name: "revokedOn", label: "取り消す日", type: "date", required: true }]}
          initial={{ revokedOn: today }}
          action="取り消す"
          onSave={async ({ revokedOn }) => {
            await act(REVOKE, { id: ids[0], revokedOn });
            close();
          }}
        />
      )}
    </Section>
  );
}

function ConsentForm({ ids, patientNumber, onClose }: { ids: number[]; patientNumber: string; onClose: () => void }) {
  const { data } = useData(FORM, { ids });
  return (
    <PrintDialog
      open={data !== undefined}
      onOpenChange={onClose}
      title="同意書のプレビュー"
      fileName={["保険外費用の同意書", patientNumber]}
    >
      <p className="leading-loose whitespace-pre-wrap">{data?.uninsuredConsentForm}</p>
    </PrintDialog>
  );
}
