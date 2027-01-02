"use client";

import { ChevronLeftIcon, ChevronRightIcon } from "lucide-react";
import { useState } from "react";
import { ChartPaper } from "@/components/chart-paper";
import { PageStack } from "@/components/layout/binder";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { OrderCard } from "@/features/orders/order-card";
import type { OrderView } from "@/features/orders/order-view";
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
  /** オーダーをつかんで、今日の頁に運べるようにする */
  holdable?: (view: OrderView) => object;
  /** 書きかけの文章を先に保存する */
  beforeQuote: () => Promise<unknown>;
};

/** 左の頁の「これまでの診察」。1 頁に 1 回分を出し、日付か矢印でめくる */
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
  const index = Math.max(
    0,
    records.findIndex(({ id }) => id === chosenId),
  );
  const current = records[index];
  /** めくっている間の、もう一方の頁。前の診察へ戻るときは今の頁が去り、次へ進むときは次の頁が上に来る */
  const [turning, setTurning] = useState<{ other: RecordDocumentFragment; isLeaving: boolean } | null>(null);
  const turnTo = (next: number) => {
    if (next === index) return;
    setTurning({ other: current, isLeaving: next > index });
    setChosenId(records[next].id);
  };
  const [under, over] = !turning
    ? [current, null]
    : turning.isLeaving
      ? [current, turning.other]
      : [turning.other, current];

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
    <div className="flex min-h-0 flex-1 flex-col">
      <nav aria-label="これまでの診察" className="mr-8 flex flex-none items-center gap-1 border-b border-rule py-2.5">
        <Button
          variant="ghost"
          size="icon-sm"
          aria-label="前の診察へめくる"
          title="前の診察へめくる"
          disabled={isSending || (index === records.length - 1 && !hasMore)}
          onClick={() => (index < records.length - 1 ? turnTo(index + 1) : submit(loadOlder))}
        >
          <ChevronLeftIcon />
        </Button>
        <div className="flex min-w-0 flex-1 gap-0.5 overflow-x-auto whitespace-nowrap [scrollbar-width:none]">
          {records.map((record, at) => (
            <button
              key={record.id}
              type="button"
              aria-current={at === index}
              className={cn(
                "rounded-md px-2 py-1 text-[0.8125rem] outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring",
                at === index && "bg-row-selected font-bold",
              )}
              onClick={() => turnTo(at)}
            >
              {formatShortDate(record.performedAt)}
            </button>
          ))}
          {hasMore && (
            <Button variant="ghost" size="sm" disabled={isSending} onClick={() => submit(loadOlder)}>
              もっと前
            </Button>
          )}
        </div>
        <Button
          variant="ghost"
          size="icon-sm"
          aria-label="次の診察へめくる"
          title="次の診察へめくる"
          disabled={index === 0}
          onClick={() => turnTo(index - 1)}
        >
          <ChevronRightIcon />
        </Button>
        <Refusal reasons={reasons} />
      </nav>
      <div className="relative min-h-0 flex-1 perspective-[1800px]">
        <div key={under.id} className="scroll-sheet h-full pr-8 pb-6 [--sheet-bottom:1.5rem]">
          <PastRecord record={under} copyTo={copyTo} />
        </div>
        {over && (
          <div
            key={over.id}
            inert
            className={cn(
              "page-turn paper absolute inset-y-0 right-0 -left-7 z-10 origin-right animate-[lift-page_250ms_ease-in_both] overflow-hidden pr-8 pb-6 pl-7 shadow-xl backface-hidden",
              "after:absolute after:inset-0 after:animate-[lift-page-shade_250ms_ease-in_both] after:bg-linear-to-l after:from-stone/45 after:to-stone/10 after:opacity-0",
              !turning?.isLeaving && "[animation-direction:reverse] after:[animation-direction:reverse]",
            )}
            onAnimationEnd={({ target, currentTarget }) => target === currentTarget && setTurning(null)}
          >
            <PastRecord record={over} copyTo={copyTo} />
          </div>
        )}
      </div>
      <PageStack pages={records.length - 1 - index + (hasMore ? 1 : 0)} />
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
      title={`${copyTo.day}の頁に写す`}
      disabled={isSending}
      onClick={() => submit(copy)}
    >
      写す
    </Button>
  );

  return (
    <article className="flex flex-col gap-2 py-5">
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
      <ChartPaper
        notes={
          <div className="pb-3">
            {text && <p className="ruled px-3 whitespace-pre-wrap">{text}</p>}
            <div className="px-3 pt-2 empty:hidden">
              <RecordImages patientId={record.patientId} fileIds={fileIds} />
            </div>
          </div>
        }
        orders={data?.orders.map((view) => (
          <div
            key={view.order.id}
            className={cn(copyTo.holdable && "cursor-grab select-none")}
            title={copyTo.holdable && `つかんで${copyTo.day}の頁に置くと、写せます`}
            {...copyTo.holdable?.(view)}
          >
            <OrderCard
              view={view}
              actions={copyButton(view.order.kind, (acceptsWarnings) =>
                act(COPY, {
                  orderId: view.order.id,
                  header: { sessionId: copyTo.sessionId, doctorId: copyTo.doctorId, acceptsWarnings },
                }),
              )}
            />
          </div>
        ))}
      />
    </article>
  );
}
