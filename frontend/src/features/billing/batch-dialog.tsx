"use client";

import { useEffect } from "react";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { graphql } from "@/gql";
import { useAction, useData, useRefresh } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

const BATCH = graphql(`
  query InvoiceBatch($id: Long!) {
    invoiceBatch(id: $id) {
      succeeded
      failed
      remaining
      batch {
        id
        kind
        status
      }
      lines {
        item {
          id
          result
          errorMessage
        }
        patient {
          name
        }
        yearMonth
      }
    }
  }
`);

const STOP = graphql(`
  mutation StopInvoiceBatch($id: Long!) {
    stopInvoiceBatch(id: $id) {
      remaining
    }
  }
`);

const RESULT_VARIANT = { 成功: "done", 失敗: "problem", 未処理: "outline" } as const;

/**
 * 一括の請求と領収の進み具合。1 件ずつ進み、失敗しても続く。
 * 画面を閉じても、処理はバックエンドで続く（UC-066 の A2、A3、BR-190）
 */
export function BatchDialog({ batchId, title, onClose }: { batchId: number; title: string; onClose: () => void }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const { data } = useData(BATCH, { id: batchId }, { pollSeconds: 1 });
  const view = data?.invoiceBatch;
  const total = view?.lines.length ?? 0;
  const processed = total - (view?.remaining ?? 0);
  const isRunning = view?.batch.status === "処理中";
  const isFinished = view !== undefined && !isRunning;
  // 後ろの一覧に、作った請求や領収を映す
  const refresh = useRefresh();
  useEffect(() => {
    if (isFinished) refresh();
  }, [isFinished, refresh]);

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>
            {!view
              ? "始めています。"
              : isRunning
                ? `${processed} / ${total} 件。閉じても、処理は続きます。`
                : [
                    `${view.succeeded} 件を終えました。`,
                    view.failed > 0 && `${view.failed} 件はできませんでした。`,
                    view.remaining > 0 && `${view.remaining} 件は、中断したので残っています。`,
                  ]
                    .filter(Boolean)
                    .join("")}
          </DialogDescription>
        </DialogHeader>
        <div
          role="progressbar"
          aria-label="進み具合"
          aria-valuenow={processed}
          aria-valuemax={total}
          className="h-2 overflow-hidden rounded-full bg-muted"
        >
          <div
            className="h-full rounded-full bg-primary transition-[width]"
            style={{ width: `${total === 0 ? 0 : (processed / total) * 100}%` }}
          />
        </div>
        <ul className="max-h-72 divide-y overflow-y-auto rounded-lg bg-muted px-4 py-1">
          {view?.lines.map(({ item, patient }) => (
            <li key={item.id} className="flex items-center justify-between gap-3 py-2">
              <span className="font-bold whitespace-nowrap">{patient.name}</span>
              {item.errorMessage ? (
                <span className="text-problem">{item.errorMessage}</span>
              ) : (
                <Badge variant={RESULT_VARIANT[item.result]}>{item.result}</Badge>
              )}
            </li>
          ))}
        </ul>
        <Refusal reasons={reasons} />
        <DialogFooter>
          {isRunning && (
            <Button
              variant="secondary"
              disabled={isSending}
              onClick={() => submit(() => act(STOP, { id: batchId }, [BATCH]))}
            >
              中断する
            </Button>
          )}
          <Button onClick={onClose}>閉じる</Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  );
}
