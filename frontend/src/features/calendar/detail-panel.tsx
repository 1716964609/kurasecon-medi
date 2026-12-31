"use client";

import Link from "next/link";
import { useState } from "react";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { scheduledTimeOf, TASK_STATUS_VARIANT } from "@/features/administration/administration";
import type { AdministeredPatient } from "@/features/administration/administration-dialog";
import { AdministrationPanel } from "@/features/administration/administration-panel";
import { LabResultDialog } from "@/features/lab-results/result-dialog";
import { formatValue, OUT_OF_RANGE } from "@/features/measurements/measurement-value";
import {
  describeMedicines,
  describeRp,
  orderDetails,
  orderPeriod,
  summarizeOrder,
} from "@/features/orders/order-summary";
import { parseRecord } from "@/features/records/record-content";
import { RecordImages } from "@/features/records/record-images";
import { formatDate, formatTime, toLocal } from "@/lib/format";
import { cn } from "@/lib/utils";
import { barsOf, contentOf, daySlot, isIn, place, recordsOf, type Bar, type MeasuredRecord } from "./build";
import { MarkSymbol } from "./marks";
import type { PatientCalendar } from "./patient-calendar";
import type { Selection } from "./selection";

type Props = {
  patient: AdministeredPatient;
  calendar: PatientCalendar;
  selection: Selection;
  onSelect: (selection: Selection) => void;
  onEdit: (record: MeasuredRecord) => void;
};

/** カレンダーで選んだものの内容（UC-075 の手順 6、A5、A6） */
export function DetailPanel(props: Props) {
  const { patient, calendar, selection, onEdit } = props;
  switch (selection.kind) {
    case "日":
      return <DayDetail {...props} date={selection.date} />;
    case "数値":
      return (
        <>
          <Heading title={selection.category} note={formatDate(selection.slot.from)} />
          {recordsOf(calendar.measurements, selection.slot)
            .filter(({ category }) => category === selection.category)
            .map((record) => (
              <Card key={record.id} title={formatTime(record.at)} note={record.by}>
                <Values record={record} />
                <Button
                  variant="ghost"
                  size="xs"
                  className="-ml-1.5 self-start text-info hover:text-info"
                  onClick={() => onEdit(record)}
                >
                  直す・履歴
                </Button>
              </Card>
            ))}
        </>
      );
    case "結果":
      return <ResultDetail key={selection.orderId} {...props} orderId={selection.orderId} />;
    case "記録":
      return (
        <>
          <Heading title={selection.type} note={formatDate(selection.slot.from)} />
          {calendar.documents
            .filter(
              ({ typeName, document }) =>
                typeName === selection.type && isIn(toLocal(document.performedAt), selection.slot),
            )
            .map((item) => (
              <DocumentCard key={item.document.id} item={item} patientId={patient.id} />
            ))}
          <OpenLink href={`/patients/${patient.id}/records`}>記録で開く</OpenLink>
        </>
      );
    case "投与":
      return <DoseDetail {...props} taskId={selection.taskId} />;
    case "オーダー":
      return <OrderDetail {...props} orderId={selection.orderId} />;
  }
}

function DoseDetail({ patient, calendar, taskId }: Props & { taskId: number }) {
  const row = calendar.rows.find(({ doses }) => doses.some(({ task }) => task.id === taskId));
  const dose = row?.doses.find(({ task }) => task.id === taskId);
  // オーダーを取り消すか、直すと、投与は予定ごと消える
  if (!row?.rp || !dose) return <p className="px-1 text-muted-foreground">この投与の予定は、なくなりました。</p>;
  return (
    <>
      <AdministrationPanel
        key={taskId}
        dose={dose}
        rp={row.rp}
        patient={patient}
        heading={
          <>
            <h2 className="text-lg font-bold">{scheduledTimeOf(dose.task)} の投与</h2>
            <p className="mt-0.5 flex items-center gap-2 text-xs text-muted-foreground">
              {formatDate(dose.task.scheduledDate)}
              <Badge variant={TASK_STATUS_VARIANT[dose.status]}>{dose.status}</Badge>
            </p>
          </>
        }
      />
      <OpenLink href={`/patients/${patient.id}/orders`}>オーダーで開く</OpenLink>
    </>
  );
}

function OrderDetail({ patient, calendar, orderId }: Props & { orderId: number }) {
  const rows = calendar.rows.filter(({ order }) => order.id === orderId);
  if (rows.length === 0) return <p className="px-1 text-muted-foreground">このオーダーは、この期間にありません。</p>;
  const [{ order, doctorName }] = rows;
  const content = contentOf(rows);
  const doses = rows.flatMap((row) => row.doses);
  const counts = (["実施済", "スキップ", "予定日超過", "未投与"] as const)
    .map((status) => ({ status, count: doses.filter((dose) => dose.status === status).length }))
    .filter(({ count }) => count > 0);
  return (
    <>
      <Heading
        title={order.kind}
        note={orderPeriod({ order })}
        badge={order.status !== "有効" && <Badge variant="pending">{order.status}</Badge>}
      />
      {rows.map(({ rp }) =>
        rp ? (
          <Card key={rp.rp.id}>
            <p>{describeMedicines(rp)}</p>
            <p className="text-xs text-muted-foreground">{describeRp(rp)}</p>
          </Card>
        ) : (
          <Card key={order.id}>
            <p>{summarizeOrder({ content })}</p>
            <p className="text-xs text-muted-foreground">{orderDetails({ content, order }).join("　")}</p>
          </Card>
        ),
      )}
      {counts.length > 0 && (
        <Card title="この期間の投与">
          {counts.map(({ status, count }) => (
            <p key={status} className="flex items-center gap-1.5">
              <MarkSymbol status={status} />
              {status}
              <span className="ml-auto">{count}回</span>
            </p>
          ))}
        </Card>
      )}
      <p className="px-1 text-xs text-muted-foreground">担当医 {doctorName}</p>
      <OpenLink href={`/patients/${patient.id}/orders`}>オーダーで開く</OpenLink>
    </>
  );
}

/** 検体検査 1 件の結果 */
function ResultDetail({ patient, calendar, orderId }: Props & { orderId: number }) {
  const [isOpen, setIsOpen] = useState(false);
  const found = calendar.labTestResults
    .flatMap(({ rows }) => rows)
    .flatMap(({ labTest, cells }) => {
      const cell = cells.find((c) => c.orderId === orderId);
      return cell?.result ? [{ labTest, testedOn: cell.testedOn, result: cell.result }] : [];
    });
  if (found.length === 0) return null;
  const [{ testedOn }] = found;
  return (
    <>
      <Heading title="検体検査の結果" note={formatDate(testedOn)} />
      <Card>
        <dl className="flex flex-col gap-1">
          {found.map(({ labTest, result }) => (
            <Value
              key={labTest.id}
              name={labTest.name}
              value={result.value}
              unit={labTest.unit}
              flag={result.abnormalFlag}
            />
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
      {isOpen && (
        <LabResultDialog
          order={{ id: orderId, patientId: patient.id, startDate: testedOn }}
          onClose={() => setIsOpen(false)}
        />
      )}
    </>
  );
}

const KINDS_BY_IMPORTANCE = [
  "注射",
  "処方",
  "検体検査",
  "生体検査",
  "照射",
  "リハビリ",
  "食事",
  "会計依頼",
  "輸血",
] as const;

/** ある日のことを、種類ごとにまとめる（A5） */
function DayDetail({ patient, calendar, date, onSelect }: Props & { date: string }) {
  const day = daySlot(date);
  const bars = barsOf(calendar).filter((bar) => place(bar, [day]));
  const records = recordsOf(calendar.measurements, day);
  const documents = calendar.documents.filter(({ document }) => isIn(toLocal(document.performedAt), day));
  const dayNumber = calendar.days.find((d) => d.date === date)?.dayNumber;

  return (
    <>
      <Heading title={formatDate(date).slice(5)} note={dayNumber && `入院${dayNumber}日目`} />
      {bars.length + records.length + documents.length === 0 && (
        <p className="px-1 text-muted-foreground">この日のオーダーと記録はありません。</p>
      )}
      {KINDS_BY_IMPORTANCE.map((kind) => {
        const found = bars.filter(({ row }) => row.order.kind === kind);
        return (
          found.length > 0 && (
            <Card key={kind} title={kind}>
              {found.map((bar) => (
                <DayOrder key={bar.id} bar={bar} date={date} onSelect={onSelect} />
              ))}
            </Card>
          )
        );
      })}
      {[...new Set(records.map(({ category }) => category))].map((category) => {
        const own = records.filter((record) => record.category === category);
        const last = own[own.length - 1];
        return (
          <Card
            key={category}
            title={category}
            note={own.length > 1 ? `${formatTime(last.at)}、ほか${own.length - 1}回` : formatTime(last.at)}
          >
            <Values record={last} />
          </Card>
        );
      })}
      {documents.map((item) => (
        <DocumentCard key={item.document.id} item={item} patientId={patient.id} showsType />
      ))}
    </>
  );
}

function DayOrder({ bar, date, onSelect }: { bar: Bar; date: string; onSelect: Props["onSelect"] }) {
  const { order } = bar.row;
  return (
    <div className="flex flex-col gap-0.5">
      <PanelButton onClick={() => onSelect({ kind: "オーダー", orderId: order.id })}>
        <span className="whitespace-pre-line">{bar.text}</span>
        {bar.title && <span className="block text-xs text-muted-foreground">{bar.title}</span>}
        {order.status !== "有効" && <span className="block text-xs font-bold text-pending">{order.status}</span>}
      </PanelButton>
      {bar.marks
        .filter((mark) => isIn(mark.at, daySlot(date)))
        .map(({ id, status, dose }) => {
          const label = (
            <span className="flex items-center gap-1.5">
              <MarkSymbol status={status} />
              {dose && scheduledTimeOf(dose.task)}
              <span className="text-xs text-muted-foreground">{status}</span>
            </span>
          );
          return dose ? (
            <PanelButton key={id} onClick={() => onSelect({ kind: "投与", taskId: dose.task.id })}>
              {label}
            </PanelButton>
          ) : (
            <span key={id}>{label}</span>
          );
        })}
    </div>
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
        <h3 className="flex flex-wrap items-baseline justify-between gap-x-2 font-bold">
          {title}
          {note && <span className="text-xs font-normal text-muted-foreground">{note}</span>}
        </h3>
      )}
      {children}
    </section>
  );
}

function DocumentCard({
  item: { typeName, authorName, document },
  patientId,
  showsType,
}: {
  item: PatientCalendar["documents"][number];
  patientId: number;
  showsType?: boolean;
}) {
  const { text, fileIds } = parseRecord(document.content);
  return (
    <Card
      title={showsType ? typeName : authorName}
      note={formatTime(toLocal(document.performedAt))}
      className="bg-paper"
    >
      {showsType && <p className="text-xs text-muted-foreground">{authorName}</p>}
      <p className="whitespace-pre-line">{text}</p>
      <RecordImages patientId={patientId} fileIds={fileIds} />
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

function Values({ record }: { record: MeasuredRecord }) {
  return (
    <dl className="flex flex-col gap-1">
      {record.values.map(({ item, value }) => (
        <Value
          key={item.id}
          name={item.name}
          value={formatValue(item, value.value)}
          unit={value.value in OUT_OF_RANGE ? null : item.unit}
          flag={value.abnormalFlag}
          memo={value.memo}
        />
      ))}
    </dl>
  );
}

function Value({
  name,
  value,
  unit,
  flag,
  memo,
}: {
  name: string;
  value: string;
  unit: string | null;
  flag: "H" | "L" | null;
  memo?: string | null;
}) {
  return (
    <div className="flex flex-wrap items-center gap-x-1.5">
      <dt className="text-xs text-muted-foreground">{name}</dt>
      <dd className={cn("ml-auto flex items-center gap-1.5", flag && "font-bold")}>
        <span>
          {value}
          <span className="ml-0.5 text-xs font-normal text-muted-foreground">{unit}</span>
        </span>
        {flag && <Badge variant="problem">{flag}</Badge>}
      </dd>
      {memo && <dd className="basis-full text-xs text-pending">{memo}</dd>}
    </div>
  );
}
