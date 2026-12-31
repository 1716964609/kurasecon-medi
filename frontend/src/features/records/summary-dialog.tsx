"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { graphql } from "@/gql";
import type { DraftFieldsFragment } from "@/gql/graphql";
import { useAction } from "@/lib/query";
import { DraftForm } from "./draft-form";
import type { DraftKind } from "./recording-dialog";

const DRAFT = graphql(`
  mutation DraftSummary($patientId: Long!, $kind: AiDraftKind!, $from: Date!, $to: Date!) {
    draftSummary(patientId: $patientId, kind: $kind, from: $from, to: $to) {
      ...DraftFields
    }
  }
`);

const KINDS: DraftKind[] = ["退院サマリー", "看護サマリー", "リハビリサマリー"];

/** 期間の中の記録から、サマリーの下書きを作る（UC-033） */
export function SummaryDialog({
  patientId,
  hospitalizationId,
  from,
  to,
  onClose,
}: {
  patientId: number;
  hospitalizationId: number;
  /** 期間の初期値 */
  from: string;
  to: string;
  onClose: () => void;
}) {
  const act = useAction();
  const [draft, setDraft] = useState<DraftFieldsFragment | null>(null);

  if (draft) {
    return (
      <Dialog open onOpenChange={(open) => !open && onClose()}>
        <DialogContent className="sm:max-w-xl">
          <DialogHeader>
            <DialogTitle>サマリーの下書き</DialogTitle>
            <DialogDescription>確かめて保存すると、入院の記録になります。</DialogDescription>
          </DialogHeader>
          <DraftForm view={draft} target={{ hospitalizationId }} onClose={onClose} />
        </DialogContent>
      </Dialog>
    );
  }
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="サマリーを作る"
      description="期間の中の、承認済みの記録から下書きを作ります。"
      fields={[
        { name: "kind", label: "種類", type: "select", options: KINDS, required: true },
        { name: "from", label: "開始日", type: "date", required: true, width: "half" },
        { name: "to", label: "終了日", type: "date", required: true, width: "half" },
      ]}
      initial={{ kind: KINDS[0], from, to }}
      action="下書きを作る"
      onSave={async ({ kind, from, to }) =>
        setDraft((await act(DRAFT, { patientId, kind: kind as DraftKind, from, to }, [])).draftSummary)
      }
    />
  );
}
