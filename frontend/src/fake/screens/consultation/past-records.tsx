"use client";

import { useState } from "react";
import { Button } from "@/components/ui/button";
import type { ClinicalDocument, Order, Session } from "@/fake/types";
import { formatDateTime, formatShortDate } from "@/lib/format";
import { cn } from "@/lib/utils";
import { OrderCard } from "@/fake/screens/orders/order-card";
import { ChartImages } from "@/features/records/chart-images";

/** 左の「これまでの診察」。日付を押すと、その日の記録まで動く。 */
export function PastRecords({
  sessions,
  documents,
  orders,
  onCopyText,
  onCopyOrder,
}: {
  /** 新しい順 */
  sessions: Session[];
  documents: ClinicalDocument[];
  orders: Order[];
  /** 渡さないときは写せない（送信したあとなど） */
  onCopyText?: (text: string) => void;
  onCopyOrder?: (order: Order) => void;
}) {
  const [currentId, setCurrentId] = useState(sessions[0]?.id);

  if (sessions.length === 0) {
    return (
      <p className="mt-6 mr-7 rounded-lg bg-muted px-4 py-8 text-center text-muted-foreground">
        これまでの診察はありません。
      </p>
    );
  }

  return (
    <div className="flex min-h-0 flex-1 gap-7">
      <nav aria-label="これまでの診察" className="flex w-37 flex-none flex-col gap-0.5 overflow-y-auto py-5">
        <p className="px-3 pb-1 text-xs text-muted-foreground">これまでの診察</p>
        {sessions.map((session) => (
          <button
            key={session.id}
            type="button"
            aria-current={session.id === currentId}
            className={cn(
              "rounded-lg px-3 py-1.5 text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring",
              session.id === currentId && "bg-row-selected font-medium",
            )}
            onClick={() => {
              setCurrentId(session.id);
              document.getElementById(`record-${session.id}`)?.scrollIntoView({ block: "start" });
            }}
          >
            {formatShortDate(session.scheduledAt)} {session.visitPurpose}
          </button>
        ))}
      </nav>
      <div className="min-w-0 flex-1 divide-y overflow-y-auto pr-7 pb-7">
        {sessions.map((session) => {
          const { content, images = [] } = documents.find((d) => d.sessionId === session.id) ?? {};
          return (
            <article key={session.id} id={`record-${session.id}`} className="flex flex-col gap-2 py-6 first:pt-5">
              <header>
                <div className="flex items-baseline gap-2.5">
                  <h3 className="text-[1.0625rem] font-bold">外来診療録</h3>
                  <span className="font-medium">{formatDateTime(session.scheduledAt)}</span>
                </div>
                <div className="flex items-center text-xs text-muted-foreground">
                  {session.visitPurpose}　医師 {session.doctor}
                  {content && onCopyText && (
                    <span className="ml-auto pr-3.5">
                      <CopyButton label="本文を今日に写す" onClick={() => onCopyText(content)} />
                    </span>
                  )}
                </div>
              </header>
              {content && (
                <p className="rounded-lg bg-paper px-3.5 py-2.5 leading-relaxed whitespace-pre-wrap">{content}</p>
              )}
              <ChartImages images={images} />
              {orders
                .filter((order) => order.sessionId === session.id)
                .map((order) => (
                  <OrderCard
                    key={order.id}
                    order={order}
                    on={session.scheduledAt.slice(0, 10)}
                    actions={
                      onCopyOrder && (
                        <CopyButton label={`${order.kind}を今日に写す`} onClick={() => onCopyOrder(order)} />
                      )
                    }
                  />
                ))}
            </article>
          );
        })}
      </div>
    </div>
  );
}

function CopyButton({ label, onClick }: { label: string; onClick: () => void }) {
  return (
    <Button variant="ghost" size="xs" className="text-info hover:text-info" aria-label={label} onClick={onClick}>
      今日に写す
    </Button>
  );
}
