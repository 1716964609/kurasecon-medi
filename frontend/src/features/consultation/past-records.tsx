"use client";

import { useState } from "react";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { OrderCard } from "@/features/orders/order-card";
import { useSessionOrders } from "@/features/orders/session-orders";
import { graphql } from "@/gql";
import type { RecordDocumentFragment } from "@/gql/graphql";
import { execute } from "@/lib/api";
import { formatDateTime, formatShortDate, toLocal } from "@/lib/format";
import { useAction } from "@/lib/query";
import { useStaffName } from "@/lib/use-me";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";
import { parseRecord } from "@/features/records/record-content";
import { RecordImages } from "@/features/records/record-images";

const OLDER = graphql(`
  query OlderRecords($sessionId: Long!, $before: DateTime!) {
    pastOutpatientRecords(sessionId: $sessionId, before: $before) {
      ...RecordDocument
    }
  }
`);

const QUOTE = graphql(`
  mutation QuoteRecord($sessionId: Long!, $documentId: Long!) {
    quoteRecord(sessionId: $sessionId, clinicalDocumentId: $documentId) {
      id
    }
  }
`);

const COPY = graphql(`
  mutation CopyOrder($orderId: Long!, $header: OrderHeaderInput!) {
    copyOrder(orderId: $orderId, header: $header) {
      doctorName
    }
  }
`);

/** 一度に届く件数。これより少なければ、もっと前はない */
const PAGE_SIZE = 20;

/** 今日の分に写すときに要るもの */
export type CopyTarget = {
  sessionId: number;
  /** 写す先の呼び方。過去の受付を開いているときは「この日」 */
  day: string;
  /** 職員が代わりに入力するときの担当医 */
  doctorId: number | null;
  /** 診療録を編集しているか。オーダーは、編集していなくても写せる（BR-057） */
  canQuote: boolean;
  /** 書きかけの文章を先に保存する */
  beforeQuote: () => Promise<unknown>;
};

/** 左の「これまでの診察」。日付を押すと、その日の記録まで動く。 */
export function PastRecords({
  sessionId,
  recent,
  copyTo,
}: {
  sessionId: number;
  /** 新しい順 */
  recent: RecordDocumentFragment[];
  copyTo: CopyTarget;
}) {
  const [older, setOlder] = useState<RecordDocumentFragment[]>([]);
  const [hasMore, setHasMore] = useState(recent.length === PAGE_SIZE);
  const [chosenId, setChosenId] = useState<number | null>(null);
  const { isSending, reasons, submit } = useSubmit();
  const records = [...recent, ...older];
  const currentId = chosenId ?? records[0]?.id;

  async function loadOlder() {
    const { pastOutpatientRecords: found } = await execute(OLDER, { sessionId, before: records.at(-1)!.performedAt });
    setOlder([...older, ...found]);
    setHasMore(found.length === PAGE_SIZE);
  }

  if (records.length === 0) {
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
        {records.map((record) => (
          <button
            key={record.id}
            type="button"
            aria-current={record.id === currentId}
            className={cn(
              "rounded-lg px-3 py-1.5 text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring",
              record.id === currentId && "bg-row-selected font-medium",
            )}
            onClick={() => {
              setChosenId(record.id);
              document.getElementById(`record-${record.id}`)?.scrollIntoView({ block: "start" });
            }}
          >
            {formatShortDate(record.performedAt)}
          </button>
        ))}
        {hasMore && (
          <Button variant="ghost" size="sm" disabled={isSending} onClick={() => submit(loadOlder)}>
            もっと前
          </Button>
        )}
        <Refusal reasons={reasons} />
      </nav>
      <div className="min-w-0 flex-1 divide-y overflow-y-auto pr-7 pb-7">
        {records.map((record) => (
          <PastRecord key={record.id} record={record} copyTo={copyTo} />
        ))}
      </div>
    </div>
  );
}

function PastRecord({ record, copyTo }: { record: RecordDocumentFragment; copyTo: CopyTarget }) {
  const act = useAction();
  const staffName = useStaffName();
  const { data } = useSessionOrders(record.sessionId);
  const { isSending, reasons, needsConfirmation, submit } = useSubmit();
  const { text, fileIds } = parseRecord(record.content);

  const copyButton = (label: string, copy: (acceptsWarnings: boolean) => Promise<unknown>) => (
    <Button
      variant="ghost"
      size="xs"
      className="text-info hover:text-info"
      aria-label={`${label}を${copyTo.day}に写す`}
      disabled={isSending}
      onClick={() => submit(copy)}
    >
      {copyTo.day}に写す
    </Button>
  );

  return (
    <article id={`record-${record.id}`} className="flex flex-col gap-2 py-6 first:pt-5">
      <header>
        <div className="flex items-baseline gap-2.5">
          <h3 className="text-[1.0625rem] font-bold">外来診療録</h3>
          <span className="font-medium">{formatDateTime(toLocal(record.performedAt))}</span>
        </div>
        <div className="flex items-center text-xs text-muted-foreground">
          記入 {staffName(record.authorId)}
          <span className="ml-auto pr-3.5">
            {copyTo.canQuote &&
              copyButton("本文", async () => {
                await copyTo.beforeQuote();
                await act(QUOTE, { sessionId: copyTo.sessionId, documentId: record.id });
              })}
          </span>
        </div>
      </header>
      <Refusal
        reasons={needsConfirmation ? [...reasons, "続けるときは、もう一度押してください"] : reasons}
        needsConfirmation={needsConfirmation}
      />
      {text && <p className="rounded-lg bg-paper px-3.5 py-2.5 leading-relaxed whitespace-pre-wrap">{text}</p>}
      <RecordImages patientId={record.patientId} fileIds={fileIds} />
      {data?.orders.map((view) => (
        <OrderCard
          key={view.order.id}
          view={view}
          actions={copyButton(view.order.kind, (acceptsWarnings) =>
            act(COPY, {
              orderId: view.order.id,
              header: { sessionId: copyTo.sessionId, doctorId: copyTo.doctorId, acceptsWarnings },
            }),
          )}
        />
      ))}
    </article>
  );
}
