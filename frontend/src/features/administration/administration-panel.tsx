"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { describeMedicines, describeRp } from "@/features/orders/order-summary";
import type { RpView } from "@/features/orders/order-view";
import { graphql } from "@/gql";
import { formatDate, formatDateTime, toLocal } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { scheduledTimeOf, type Dose } from "./administration";
import { AdministrationDialog, type AdministeredPatient } from "./administration-dialog";

export const SKIP = graphql(`
  mutation SkipTask($taskId: Long!, $reason: String!) {
    skipTask(taskId: $taskId, reason: $reason) {
      status
    }
  }
`);

const CANCEL = graphql(`
  mutation CancelAdministration($taskId: Long!, $reason: String!) {
    cancelAdministration(taskId: $taskId, reason: $reason) {
      status
    }
  }
`);

const HISTORY = graphql(`
  query AdministrationHistory($orderId: Long!) {
    administrationHistory(orderId: $orderId) {
      event
      occurredAt
      staffName
      note
      verifiedByBarcode
      rpNumber
      task {
        ...TaskFields
      }
    }
  }
`);

/** 投与 1 回分の内容と、実施、スキップ、取消の操作（UC-049、UC-050）。S07 と S15 で同じものを使う */
export function AdministrationPanel({
  dose,
  rp,
  patient,
  heading,
}: {
  dose: Dose;
  rp: RpView;
  patient: AdministeredPatient;
  heading: React.ReactNode;
}) {
  const act = useAction();
  const [dialog, setDialog] = useState<"実施" | "スキップ" | "取消" | "履歴" | null>(null);
  const close = () => setDialog(null);
  const { task, status, record, performerName } = dose;
  const canPerform = status === "未投与" || status === "予定日超過";

  return (
    <>
      <div className="px-1 pb-1.5">
        {heading}
        <p className="mt-2">{describeMedicines(rp)}</p>
        <p className="text-xs text-muted-foreground">{describeRp(rp)}</p>
      </div>
      {record && (
        <p className="rounded-lg bg-background px-3.5 py-2.5 text-xs">
          {formatDateTime(toLocal(record.performedAt))}　{performerName}
          {status === "実施済" && !record.verifiedByBarcode && (
            <strong className="block text-pending">バーコードで確かめていません</strong>
          )}
          {record.comment && <span className="block text-muted-foreground">{record.comment}</span>}
        </p>
      )}
      <ActionGroup>
        <ActionItem disabled={!canPerform} onClick={() => setDialog("実施")}>
          実施する
        </ActionItem>
        <ActionItem disabled={!canPerform} onClick={() => setDialog("スキップ")}>
          スキップ
        </ActionItem>
        <ActionItem disabled={canPerform} onClick={() => setDialog("取消")}>
          記録を取り消す
        </ActionItem>
      </ActionGroup>
      <ActionGroup>
        <ActionItem onClick={() => setDialog("履歴")}>実施の履歴</ActionItem>
      </ActionGroup>

      {dialog === "実施" && <AdministrationDialog task={task} rp={rp} patient={patient} onClose={close} />}
      {(dialog === "スキップ" || dialog === "取消") && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title={dialog === "スキップ" ? "今回の投与をスキップ" : "実施の記録を取り消す"}
          description={`${patient.name}　${describeSchedule(task)}　${describeMedicines(rp)}`}
          fields={[{ name: "reason", label: "理由", required: true, maxLength: 200 }]}
          action={dialog === "スキップ" ? "スキップする" : "取り消す"}
          onSave={async ({ reason }) => {
            const variables = { taskId: task.id, reason };
            await (dialog === "スキップ" ? act(SKIP, variables) : act(CANCEL, variables));
            close();
          }}
        />
      )}
      {dialog === "履歴" && <HistoryDialog orderId={task.orderId} patientName={patient.name} onClose={close} />}
    </>
  );
}

const describeSchedule = (task: Dose["task"]) => `${formatDate(task.scheduledDate)} ${scheduledTimeOf(task)}`;

const EVENT_VARIANT = { 実施: "done", スキップ: "outline", 取消: "secondary" } as const;

/** そのオーダーの実施、スキップ、取消。取り消したものも残る（UC-050 の A2、BR-238） */
function HistoryDialog({
  orderId,
  patientName,
  onClose,
}: {
  orderId: number;
  patientName: string;
  onClose: () => void;
}) {
  const query = useData(HISTORY, { orderId });
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-xl">
        <DialogHeader>
          <DialogTitle>実施の履歴</DialogTitle>
          <DialogDescription>{patientName}</DialogDescription>
        </DialogHeader>
        <Loaded query={query}>
          {({ administrationHistory: entries }) =>
            entries.length === 0 ? (
              <p className="text-muted-foreground">まだ記録はありません。</p>
            ) : (
              <ul className="min-h-0 divide-y overflow-y-auto rounded-lg bg-muted px-4 py-1">
                {entries.map(({ event, occurredAt, staffName, note, verifiedByBarcode, rpNumber, task }) => (
                  <li key={`${task.id}-${event}-${occurredAt}`} className="flex flex-wrap items-center gap-x-3 py-2">
                    <Badge variant={EVENT_VARIANT[event]}>{event}</Badge>
                    <span className="font-medium">
                      {describeSchedule(task)} の分{rpNumber && `（Rp ${rpNumber}）`}
                    </span>
                    <span className="text-muted-foreground">
                      {staffName}　{formatDateTime(toLocal(occurredAt))}
                    </span>
                    {event === "実施" && !verifiedByBarcode && (
                      <span className="text-pending">バーコードで確かめていません</span>
                    )}
                    {note && <span className="basis-full text-muted-foreground">{note}</span>}
                  </li>
                ))}
              </ul>
            )
          }
        </Loaded>
      </DialogContent>
    </Dialog>
  );
}
