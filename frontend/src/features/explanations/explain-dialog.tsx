"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogFooter, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import type { Encounter } from "@/features/orders/order-actions";
import { graphql } from "@/gql";
import { formatDateTime, toLocal } from "@/lib/format";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";
import { AnswerDialog } from "./answer-dialog";
import { useExplanationRecords, type ExplanationRecord } from "./explanation";
import { StartExplanationDialog } from "./explanation-dialog";
import { RecordSheet } from "./record-sheet";

const CONFIRM = graphql(`
  mutation ConfirmExplanation($id: Long!) {
    confirmExplanation(id: $id) {
      ...ExplanationRecordFields
    }
  }
`);

const CORRECT = graphql(`
  mutation CorrectExplanation($id: Long!, $reason: String!) {
    correctExplanation(id: $id, reason: $reason) {
      ...ExplanationRecordFields
    }
  }
`);

/** D42 説明する（UC-101）。書きかけがあれば続きから、なければ新しく始める */
export function ExplainDialog({
  patientId,
  patientName,
  encounter,
  recordId: initialId = null,
  onClose,
}: {
  patientId: number;
  patientName: string;
  /** 新しく始めるときの、受付か入院 */
  encounter?: Encounter;
  /** 続きを書く記録 */
  recordId?: number | null;
  onClose: () => void;
}) {
  const { data } = useExplanationRecords(patientId);
  const [recordId, setRecordId] = useState(initialId);
  const [isStarting, setIsStarting] = useState(false);
  const [isReviewing, setIsReviewing] = useState(false);
  if (!data) return null;

  const view = data.explanationRecords.find(({ record }) => record.id === recordId);
  if (view) {
    return isReviewing ? (
      <ReviewDialog view={view} patientName={patientName} onBack={() => setIsReviewing(false)} onClose={onClose} />
    ) : (
      <AnswerDialog key={view.record.id} view={view} onSaved={() => setIsReviewing(true)} onClose={onClose} />
    );
  }

  const drafts = data.explanationRecords.filter(
    ({ record }) =>
      record.status === "下書き" &&
      record.sessionId === (encounter?.sessionId ?? null) &&
      record.hospitalizationId === (encounter?.hospitalizationId ?? null),
  );
  if (drafts.length > 0 && !isStarting) {
    return (
      <Dialog open onOpenChange={(open) => !open && onClose()}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>書きかけの説明があります</DialogTitle>
          </DialogHeader>
          <ul className="flex flex-col gap-2">
            {drafts.map(({ record, formName }) => (
              <li key={record.id}>
                <Button
                  variant="secondary"
                  className="h-auto w-full justify-between py-3"
                  onClick={() => setRecordId(record.id)}
                >
                  <span>{formName}</span>
                  <span className="text-xs font-normal">{formatDateTime(toLocal(record.startedAt))} から</span>
                </Button>
              </li>
            ))}
          </ul>
          <DialogFooter>
            <Button onClick={() => setIsStarting(true)}>新しく始める</Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    );
  }
  return (
    encounter && (
      <StartExplanationDialog
        patientId={patientId}
        encounter={encounter}
        onStarted={(id) => {
          setRecordId(id);
          setIsStarting(false);
        }}
        onClose={onClose}
      />
    )
  );
}

/** 内容を確かめて確定する（手順 9）。確定した後は、だれも書き換えられない */
function ReviewDialog({
  view,
  patientName,
  onBack,
  onClose,
}: {
  view: ExplanationRecord;
  patientName: string;
  onBack: () => void;
  onClose: () => void;
}) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-3rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>内容を確かめて、確定する</DialogTitle>
        </DialogHeader>
        <Notice tone="info">
          確定すると、だれも書き換えられません。直すときは、理由を付けて新しい記録を作り、前の記録も残します。
        </Notice>
        {view.missing.length > 0 && (
          <Notice tone="pending" title="空のままの項目">
            {view.missing.join("、")}。空であることも、記録に残ります。
          </Notice>
        )}
        <div className="flex min-h-0 flex-1 flex-col gap-5 overflow-y-auto rounded-lg bg-white p-8 text-black ring-1 ring-border">
          <RecordSheet view={view} patientName={patientName} />
        </div>
        <Refusal reasons={reasons} />
        <DialogFooter>
          <Button variant="secondary" onClick={onBack}>
            直す
          </Button>
          <Button
            disabled={isSending}
            onClick={() =>
              submit(async () => {
                await act(CONFIRM, { id: view.record.id });
                onClose();
              })
            }
          >
            確定する
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}

/** 確定した記録を見て、印刷する。直した記録では、前の記録も続けて出す（A6） */
export function ExplanationPrintDialog({
  view,
  records,
  patient,
  onClose,
}: {
  view: ExplanationRecord;
  records: ExplanationRecord[];
  patient: { name: string; patientNumber: string };
  onClose: () => void;
}) {
  const previous = records.find(({ record }) => record.id === view.record.previousRecordId);
  return (
    <PrintDialog
      open
      onOpenChange={onClose}
      title={view.formName}
      fileName={[view.formName, patient.patientNumber]}
      pages={[view, previous]
        .filter((item) => item !== undefined)
        .map((item) => (
          <RecordSheet key={item.record.id} view={item} patientName={patient.name} />
        ))}
    />
  );
}

/** 確定した記録の間違いに気づいたとき（A6） */
export function CorrectDialog({
  view,
  onCorrected,
  onClose,
}: {
  view: ExplanationRecord;
  onCorrected: (recordId: number) => void;
  onClose: () => void;
}) {
  const act = useAction();
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="新しい記録を作って直す"
      description="前の記録は消えません。新しい記録を確定すると、前の記録は「訂正済」になります。"
      fields={[{ name: "reason", label: "直す理由", type: "textarea", required: true, maxLength: 500 }]}
      action="次へ"
      onSave={async ({ reason }) => {
        const { correctExplanation } = await act(CORRECT, { id: view.record.id, reason });
        onCorrected(correctExplanation.record.id);
      }}
    />
  );
}
