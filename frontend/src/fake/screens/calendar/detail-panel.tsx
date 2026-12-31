"use client";

import Link from "next/link";
import { useState } from "react";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { useFakeStore } from "@/fake/store";
import { ORDER_KINDS, type MeasurementItem, type MeasurementRecord, type Patient } from "@/fake/types";
import { LabResultDialog } from "@/fake/screens/lab-results/result-dialog";
import { judge, measurementsOf, totalScore, visibleItems } from "@/fake/screens/measurements/judge";
import { OrderStatusBadge } from "@/fake/screens/orders/order-card";
import { orderDetails, orderPeriod, summarizeOrder } from "@/fake/screens/orders/order-forms";
import { amountOf } from "@/fake/screens/orders/prescription";
import { AdministrationPanel, TASK_STATUS_VARIANT } from "@/fake/screens/wards/administration-panel";
import { addDays, formatDate, formatDateTime, formatTime } from "@/lib/format";
import { cn } from "@/lib/utils";
import { barsOf, entriesOf, isIn, place, rpText, stayDayOf, type Entry, type Slot } from "./build";
import { MarkSymbol } from "./marks";
import type { Selection } from "./selection";

type Props = {
  patient: Patient;
  selection: Selection;
  isAdult: boolean;
  onSelect: (selection: Selection) => void;
  onEdit: (record: MeasurementRecord) => void;
};

/** カレンダーで選んだものの内容（UC-075 の手順 6、A5、A6） */
export function DetailPanel(props: Props) {
  const { patient, selection } = props;
  const { data } = useFakeStore();

  if (selection.kind === "日") return <DayDetail {...props} date={selection.date} />;
  if (selection.kind === "数値") {
    const items = visibleItems(data, patient, selection.category);
    const records = measurementsOf(data, patient).filter(
      (r) => r.category === selection.category && isIn(r.at, selection.slot),
    );
    return (
      <>
        <Heading title={selection.category} note={formatDate(selection.slot.from)} />
        {records.map((record) => (
          <Card key={record.id} title={formatTime(record.at)} note={record.by}>
            <Values items={items} record={record} isAdult={props.isAdult} />
            {record.note && <p className="text-xs text-muted-foreground">{record.note}</p>}
            {record.revisions?.length ? (
              <p className="text-xs text-muted-foreground">
                {record.revisions.at(-1)!.editedBy}が {formatDateTime(record.revisions.at(-1)!.editedAt)} に直した
              </p>
            ) : null}
            <Button
              variant="ghost"
              size="xs"
              className="-ml-1.5 self-start text-info hover:text-info"
              onClick={() => props.onEdit(record)}
            >
              直す・履歴
            </Button>
          </Card>
        ))}
      </>
    );
  }
  if (selection.kind === "結果") return <ResultDetail key={selection.orderId} {...props} orderId={selection.orderId} />;
  if (selection.kind === "記録") {
    const entries = entriesOf(data, patient).filter((e) => e.type === selection.type && isIn(e.at, selection.slot));
    return (
      <>
        <Heading title={`${selection.type}の記録`} note={formatDate(selection.slot.from)} />
        {entries.map((entry) => (
          <EntryCard key={entry.id} entry={entry} />
        ))}
        <OpenLink href={`/patients/${patient.id}/records`}>記録で開く</OpenLink>
      </>
    );
  }

  const task = selection.kind === "投与" ? data.tasks.find((t) => t.id === selection.taskId) : undefined;
  const orderId = selection.kind === "投与" ? task?.orderId : selection.orderId;
  const order = data.orders.find((o) => o.id === orderId);
  // 取り消したオーダーの投与は、予定ごと消える
  if (!order) return <p className="px-1 text-muted-foreground">この投与の予定は、なくなりました。</p>;
  if (task)
    return (
      <>
        <AdministrationPanel
          key={task.id}
          task={task}
          order={order}
          patient={patient}
          heading={
            <>
              <h2 className="text-lg font-bold">{formatTime(task.scheduledAt)} の投与</h2>
              <p className="mt-0.5 flex items-center gap-2 text-xs text-muted-foreground">
                {formatDate(task.scheduledAt)}
                <Badge variant={TASK_STATUS_VARIANT[task.status]}>{task.status}</Badge>
              </p>
            </>
          }
        />
        <OpenLink href={`/patients/${patient.id}/orders`}>オーダーで開く</OpenLink>
      </>
    );

  const tasks = data.tasks.filter((t) => t.orderId === order.id);
  const counts = (["実施済", "スキップ", "予定日超過", "未投与"] as const)
    .map((status) => ({ status, count: tasks.filter((t) => t.status === status).length }))
    .filter(({ count }) => count > 0);
  return (
    <>
      <Heading title={order.kind} note={orderPeriod(order)} badge={<OrderStatusBadge status={order.status} />} />
      {order.kind === "処方" ? (
        order.rps.map((rp, index) => (
          <Card key={index}>
            <p>{rpText(rp)}</p>
            <p className="text-xs text-muted-foreground">
              {[rp.usage?.name, rp.usageNote, amountOf(rp)].filter(Boolean).join("　")}
            </p>
          </Card>
        ))
      ) : (
        <Card>
          <p>{summarizeOrder(order)}</p>
          <p className="text-xs text-muted-foreground">{orderDetails(order).join("　")}</p>
        </Card>
      )}
      {counts.length > 0 && (
        <Card title="投与の状況">
          {counts.map(({ status, count }) => (
            <p key={status} className="flex items-center gap-1.5">
              <MarkSymbol status={status} />
              {status}
              <span className="ml-auto">{count}回</span>
            </p>
          ))}
        </Card>
      )}
      <p className="px-1 text-xs text-muted-foreground">{order.enteredBy}が入力</p>
      <OpenLink href={`/patients/${patient.id}/orders`}>オーダーで開く</OpenLink>
    </>
  );
}

/** 検体検査 1 件の結果 */
function ResultDetail({ patient, orderId }: Props & { orderId: string }) {
  const { data } = useFakeStore();
  const [isOpen, setIsOpen] = useState(false);
  const order = data.orders.find((o) => o.id === orderId)!;
  return (
    <>
      <Heading title="検体検査の結果" note={formatDate(order.startDate!)} />
      <Card>
        <dl className="flex flex-col gap-1">
          {data.labResults
            .filter((r) => r.orderId === orderId)
            .map((result) => (
              <div key={result.id} className="flex items-center gap-1.5">
                <dt className="text-xs text-muted-foreground">{result.item}</dt>
                <dd className={cn("ml-auto", result.flag && "font-bold")}>
                  {result.value}
                  <span className="ml-0.5 text-xs font-normal text-muted-foreground">
                    {data.labTestItems.find((item) => item.name === result.item)?.unit}
                  </span>
                </dd>
                {result.flag && <Badge variant="problem">{result.flag}</Badge>}
              </div>
            ))}
        </dl>
      </Card>
      <Button
        variant="ghost"
        size="sm"
        className="self-start text-info hover:text-info"
        onClick={() => setIsOpen(true)}
      >
        基準値と前回の値を見る
      </Button>
      <LabResultDialog order={isOpen ? order : null} patient={patient} onClose={() => setIsOpen(false)} />
    </>
  );
}

/** ある日のことを、種類ごとにまとめる（A5） */
function DayDetail({ patient, date, isAdult, onSelect }: Props & { date: string }) {
  const { data } = useFakeStore();
  const day: Slot = { from: `${date}T00:00`, to: `${addDays(date, 1)}T00:00` };
  const bars = barsOf(data, patient).filter((bar) => place(bar, [day]));
  const entries = entriesOf(data, patient).filter((entry) => isIn(entry.at, day));
  const measurements = measurementsOf(data, patient).filter((record) => isIn(record.at, day));
  const stayDay = stayDayOf(data, patient, date);

  return (
    <>
      <Heading title={formatDate(date).slice(5)} note={stayDay && `入院${stayDay}日目`} />
      {bars.length + entries.length + measurements.length === 0 && (
        <p className="px-1 text-muted-foreground">この日のオーダーと記録はありません。</p>
      )}
      {/* 注射を先に、残りはオーダーの種類の順 */}
      {["注射" as const, ...ORDER_KINDS.filter((kind) => kind !== "注射")].map((kind) => {
        const found = bars.filter((bar) => bar.order.kind === kind);
        if (found.length === 0) return null;
        return (
          <Card key={kind} title={kind}>
            {found.map((bar) => (
              <div key={bar.id} className="flex flex-col gap-0.5">
                <PanelButton onClick={() => onSelect({ kind: "オーダー", orderId: bar.order.id })}>
                  {kind === "注射" ? summarizeOrder(bar.order) : bar.text}
                  {bar.title && <span className="block text-xs text-muted-foreground">{bar.title}</span>}
                  {bar.order.status !== "有効" && (
                    <span className="block text-xs font-bold text-pending">{bar.order.status}</span>
                  )}
                </PanelButton>
                {bar.marks
                  .filter((mark) => isIn(mark.at, day))
                  .map((mark) => {
                    const { task } = mark;
                    const label = (
                      <span className="flex items-center gap-1.5">
                        <MarkSymbol status={mark.status} />
                        {task && formatTime(mark.at)}
                        <span className="text-xs text-muted-foreground">{mark.status}</span>
                      </span>
                    );
                    return task ? (
                      <PanelButton key={mark.id} onClick={() => onSelect({ kind: "投与", taskId: task.id })}>
                        {label}
                      </PanelButton>
                    ) : (
                      <span key={mark.id}>{label}</span>
                    );
                  })}
              </div>
            ))}
          </Card>
        );
      })}
      {[...new Set(measurements.map((record) => record.category))].map((category) => {
        const records = measurements.filter((record) => record.category === category);
        const last = records[records.length - 1];
        return (
          <Card
            key={category}
            title={category}
            note={records.length > 1 ? `${formatTime(last.at)}、ほか${records.length - 1}回` : formatTime(last.at)}
          >
            <Values
              items={data.measurementItems.filter((item) => item.category === category)}
              record={last}
              isAdult={isAdult}
            />
          </Card>
        );
      })}
      {entries.map((entry) => (
        <EntryCard key={entry.id} entry={entry} showsType />
      ))}
    </>
  );
}

function Heading({ title, note, badge }: { title: string; note?: React.ReactNode; badge?: React.ReactNode }) {
  return (
    <div className="px-1 pb-1">
      <h2 className="flex items-center gap-2 text-lg font-bold">
        {title}
        {badge}
      </h2>
      {note && <p className="text-xs text-muted-foreground">{note}</p>}
    </div>
  );
}

function Card({
  title,
  note,
  className,
  children,
}: {
  title?: string;
  note?: string;
  className?: string;
  children: React.ReactNode;
}) {
  return (
    <section
      aria-label={title}
      className={cn("flex flex-col gap-1.5 rounded-lg bg-background px-3.5 py-2.5", className)}
    >
      {title && (
        <h3 className="flex items-baseline justify-between gap-2 font-bold">
          {title}
          {note && <span className="text-xs font-normal text-muted-foreground">{note}</span>}
        </h3>
      )}
      {children}
    </section>
  );
}

function EntryCard({ entry, showsType }: { entry: Entry; showsType?: boolean }) {
  return (
    <Card title={showsType ? `${entry.type}の記録` : entry.by} note={formatTime(entry.at)} className="bg-paper">
      {showsType && <p className="text-xs text-muted-foreground">{entry.by}</p>}
      <p className="whitespace-pre-line">{entry.content}</p>
    </Card>
  );
}

function PanelButton({ onClick, children }: { onClick: () => void; children: React.ReactNode }) {
  return (
    <button
      type="button"
      className="-mx-1.5 rounded-md px-1.5 py-0.5 text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
      onClick={onClick}
    >
      {children}
    </button>
  );
}

function OpenLink({ href, children }: { href: string; children: React.ReactNode }) {
  return (
    <Link href={href} className={cn(buttonVariants({ variant: "ghost", size: "sm" }), "self-start text-info")}>
      {children}
    </Link>
  );
}

function Values({ items, record, isAdult }: { items: MeasurementItem[]; record: MeasurementRecord; isAdult: boolean }) {
  return (
    <dl className="flex flex-col gap-1">
      {items.map((item) => {
        const value = item.inputType === "合計" ? `${totalScore(items, record.values)}点` : record.values[item.id];
        if (!value) return null;
        const judgement = judge(item, value, isAdult);
        return (
          <div key={item.id} className="flex flex-wrap items-center gap-x-1.5">
            <dt className="text-xs text-muted-foreground">{item.name}</dt>
            <dd className={cn("ml-auto", judgement && "font-bold")}>
              {value}
              <span className="ml-0.5 text-xs font-normal text-muted-foreground">{item.unit}</span>
            </dd>
            {judgement && <Badge variant="problem">{judgement}</Badge>}
            {record.memos?.[item.id] && <dd className="basis-full text-xs text-pending">{record.memos[item.id]}</dd>}
          </div>
        );
      })}
    </dl>
  );
}
