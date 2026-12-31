"use client";

import { ChevronDownIcon, ChevronRightIcon } from "lucide-react";
import { Fragment, useState } from "react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import type { MeasurementItem, MeasurementRecord, OrderKind } from "@/fake/types";
import { judge, totalScore } from "@/fake/screens/measurements/judge";
import { formatShortDate, formatTime } from "@/lib/format";
import { cn } from "@/lib/utils";
import {
  isIn,
  latestBefore,
  place,
  toLines,
  type Bar,
  type Entry,
  type Placed,
  type ResultLine,
  type Scale,
  type Slot,
} from "./build";
import { MarkSymbol } from "./marks";
import { LAB_RESULTS } from "./print-values";
import { isSame, type Selection } from "./selection";
import { VitalLanes, VITAL_LANES } from "./vital-lanes";

const WEEKDAYS = ["日", "月", "火", "水", "木", "金", "土"];
const weekdayOf = (date: string) => WEEKDAYS[new Date(`${date}T00:00:00Z`).getUTCDay()];
const monthDay = (date: string) => `${Number(date.slice(5, 7))}/${Number(date.slice(8, 10))}`;

export type CalendarContent = {
  /** 数値と評価。分類ごと */
  measurements: { category: string; items: MeasurementItem[]; records: MeasurementRecord[] }[];
  results: ResultLine[];
  orders: { kind: OrderKind; bars: Bar[] }[];
  entries: { type: string; entries: Entry[] }[];
};

type Props = {
  content: CalendarContent;
  slots: Slot[];
  scale: Scale;
  now: string;
  isAdult: boolean;
  stayDayOf: (date: string) => number | undefined;
  selection: Selection;
  onSelect: (selection: Selection) => void;
  /** 期間の外にしかない種類の日付を押したとき */
  onMove: (date: string) => void;
  onInput: (category: string) => void;
  onPrint: (group: string) => void;
};

/** 日付を横、種類を縦に並べた表（UC-075） */
export function CalendarTable(props: Props) {
  const { content, slots, scale, now, stayDayOf, selection, onSelect } = props;
  const today = now.slice(0, 10);
  const isDaily = scale === "1日ごと";
  const days = [...new Set(slots.map((slot) => slot.from.slice(0, 10)))];
  const isCurrent = (slot: Slot) => (isDaily ? slot.from.startsWith(today) : isIn(now, slot));

  return (
    <div className="relative">
      {/* 日ごとの縦の線と、今日の列の地。横棒は列をまたぐので、表の後ろに敷く */}
      <div aria-hidden className="absolute inset-y-0 right-0 left-33 grid grid-cols-9">
        {slots.map((slot) => (
          <span
            key={slot.from}
            className={cn(
              "border-l border-dashed",
              slot.from.endsWith("T00:00") ? "border-input" : "border-border",
              isCurrent(slot) && "bg-row-selected",
            )}
          />
        ))}
      </div>
      <table className="relative w-full table-fixed border-separate border-spacing-0 text-xs">
        <colgroup>
          <col className="w-33" />
          {slots.map((slot) => (
            <col key={slot.from} />
          ))}
        </colgroup>
        <thead className="sticky -top-6 z-20 bg-background">
          <tr>
            <th scope="col" rowSpan={isDaily ? 1 : 2} className="bg-background">
              <span className="sr-only">種類</span>
            </th>
            {days.map((date) => {
              const stayDay = stayDayOf(date);
              return (
                <th key={date} scope="col" colSpan={isDaily ? 1 : 3} className="bg-background px-0.5 pt-2 font-normal">
                  <button
                    type="button"
                    aria-pressed={selection.kind === "日" && selection.date === date}
                    className={cn(
                      "w-full rounded-md py-1 leading-tight outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring",
                      date === today && "bg-primary text-primary-foreground hover:bg-primary",
                      selection.kind === "日" && selection.date === date && "ring-2 ring-primary ring-offset-1",
                    )}
                    onClick={() => onSelect({ kind: "日", date })}
                  >
                    <span className="text-sm font-bold">{monthDay(date)}</span>
                    <span className="ml-1">{weekdayOf(date)}</span>
                    <span className={cn("block h-4", date !== today && "text-muted-foreground")}>
                      {stayDay && `入院${stayDay}日目`}
                    </span>
                  </button>
                </th>
              );
            })}
          </tr>
          {!isDaily && (
            <tr>
              {slots.map((slot) => (
                <th key={slot.from} scope="col" className="bg-background py-1 font-normal text-muted-foreground">
                  {Number(slot.from.slice(11, 13))}時
                </th>
              ))}
            </tr>
          )}
        </thead>
        {content.measurements.map((group) => (
          <Group
            key={group.category}
            title={group.category}
            columns={slots.length}
            note={
              !group.records.some((record) => slots.some((slot) => isIn(record.at, slot))) && (
                <EarlierLink dates={group.records.map((record) => record.at)} {...props} />
              )
            }
            action={
              <>
                <PrintButton name={group.category} onPrint={props.onPrint} />
                <Button
                  variant="ghost"
                  size="xs"
                  className="text-info hover:text-info"
                  onClick={() => props.onInput(group.category)}
                >
                  入力
                </Button>
              </>
            }
          >
            <VitalRow {...props} {...group} />
            <MeasurementRows {...props} {...group} />
          </Group>
        ))}
        {content.results.length > 0 && (
          <Group
            title={LAB_RESULTS}
            columns={slots.length}
            action={<PrintButton name={LAB_RESULTS} onPrint={props.onPrint} />}
            note={
              !content.results.some((line) => line.cells.some((cell) => slots.some((slot) => isIn(cell.at, slot)))) && (
                <EarlierLink dates={content.results.flatMap((line) => line.cells.map((cell) => cell.at))} {...props} />
              )
            }
          >
            <ResultRows {...props} />
          </Group>
        )}
        {content.orders.length > 0 && (
          <Group title="オーダー" columns={slots.length}>
            {content.orders.map((group) => (
              <OrderRows key={group.kind} {...props} {...group} />
            ))}
          </Group>
        )}
        {content.entries.length > 0 && (
          <Group title="記録" columns={slots.length}>
            {content.entries.map((group) => (
              <EntryRow key={group.type} {...props} {...group} />
            ))}
          </Group>
        )}
      </table>
    </div>
  );
}

/** 一つの分類だけを印刷する（UC-075 の A7） */
function PrintButton({ name, onPrint }: { name: string; onPrint: Props["onPrint"] }) {
  return (
    <Button
      variant="ghost"
      size="xs"
      className="text-muted-foreground"
      aria-label={`${name}を印刷`}
      onClick={() => onPrint(name)}
    >
      印刷
    </Button>
  );
}

/** 開け閉めできるまとまり */
function Group({
  title,
  columns,
  note,
  action,
  children,
}: {
  title: string;
  columns: number;
  note?: React.ReactNode;
  action?: React.ReactNode;
  children: React.ReactNode;
}) {
  const [isOpen, setIsOpen] = useState(true);
  const Icon = isOpen ? ChevronDownIcon : ChevronRightIcon;
  return (
    <tbody>
      <tr>
        <th scope="rowgroup" colSpan={columns + 1} className="pt-5 pb-1.5 text-left">
          <span className="flex items-center border-b bg-background pb-1">
            <button
              type="button"
              aria-expanded={isOpen}
              className="flex items-center gap-1 rounded-sm text-[0.9375rem] font-bold outline-none focus-visible:ring-2 focus-visible:ring-ring"
              onClick={() => setIsOpen(!isOpen)}
            >
              <Icon className="size-4 text-muted-foreground" aria-hidden />
              {title}
            </button>
            <span className="ml-3 font-normal">{note}</span>
            <span className="ml-auto">{action}</span>
          </span>
        </th>
      </tr>
      {isOpen && children}
    </tbody>
  );
}

const labelClass = "py-1.5 pr-2 pl-5 text-left align-top font-medium";
const cellButton =
  "min-h-7 w-full rounded-md outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring";

/** 期間の中に何もないとき、その前の日付へ移れるようにする（A4） */
function EarlierLink({ dates, slots, onMove }: Pick<Props, "slots" | "onMove"> & { dates: string[] }) {
  const latest = latestBefore(dates, slots);
  if (!latest) return <span className="text-muted-foreground">この期間にはありません</span>;
  return (
    <Button
      variant="ghost"
      size="xs"
      className="bg-background text-info hover:text-info"
      onClick={() => onMove(latest)}
    >
      ← {formatShortDate(latest)} にあり
    </Button>
  );
}

function EmptyRow({ label, ...props }: Pick<Props, "slots" | "onMove"> & { label: string; dates: string[] }) {
  return (
    <tr>
      <th scope="row" className={labelClass}>
        {label}
      </th>
      <td colSpan={props.slots.length} className="px-0.5">
        <EarlierLink {...props} />
      </td>
    </tr>
  );
}

function MeasurementRows({
  category,
  items,
  records,
  slots,
  isAdult,
  selection,
  onSelect,
}: Props & CalendarContent["measurements"][number]) {
  const bySlot = slots.map((slot) => records.filter((record) => isIn(record.at, slot)));
  if (bySlot.every((found) => found.length === 0)) return null;

  return items.map((item) => (
    <tr key={item.id}>
      <th scope="row" className={cn(labelClass, "align-middle whitespace-nowrap")}>
        {item.name}
        <span className="ml-1.5 font-normal text-muted-foreground">{item.unit}</span>
      </th>
      {bySlot.map((found, index) => {
        const slot = slots[index];
        const target: Selection = { kind: "数値", category, slot };
        // 合計は、選んだものの点数を足す
        const values =
          item.inputType === "合計"
            ? found.map((record) => `${totalScore(items, record.values)}点`)
            : found.flatMap((record) => record.values[item.id] || []);
        // 一つでも外れていれば、最後の値が正常でも印を付ける（BR-230）
        const judgement = values.map((value) => judge(item, value, isAdult)).findLast((j) => j !== null);
        return (
          <td key={slot.from} className="p-0.5 text-center">
            {values.length > 0 && (
              <button
                type="button"
                aria-pressed={isSame(selection, target)}
                className={cn(cellButton, isSame(selection, target) && "ring-2 ring-primary")}
                onClick={() => onSelect(target)}
              >
                <span className={cn("text-[0.8125rem]", judgement && "font-bold")}>{values.at(-1)}</span>
                {judgement && (
                  <Badge variant="problem" className="ml-1 h-4.5 px-1.5">
                    {judgement}
                  </Badge>
                )}
                {values.length > 1 && <span className="ml-1 text-muted-foreground">{values.length}回</span>}
              </button>
            )}
          </td>
        );
      })}
    </tr>
  ));
}

/** 体温、血圧、脈拍の動き。表と同じ日付の並びで示す（BR-239） */
function VitalRow({
  items,
  records,
  slots,
  isAdult,
  onSelect,
  category,
}: Props & CalendarContent["measurements"][number]) {
  const shown = records.filter((record) => slots.some((slot) => isIn(record.at, slot)));
  const lanes = VITAL_LANES.filter((lane) => lane.ids.every((id) => items.some((item) => item.id === id)));
  if (shown.length === 0 || lanes.length === 0) return null;
  return (
    <tr>
      <th scope="row" className="pl-5 text-left font-medium">
        {lanes.map((lane) => (
          <span key={lane.label} className="flex h-13 items-center">
            {lane.label}
          </span>
        ))}
      </th>
      <td colSpan={slots.length}>
        <VitalLanes
          lanes={lanes}
          items={items}
          records={shown}
          slots={slots}
          isAdult={isAdult}
          onSelect={(record) =>
            onSelect({ kind: "数値", category, slot: slots.find((slot) => isIn(record.at, slot))! })
          }
        />
      </td>
    </tr>
  );
}

function ResultRows({ content, slots, selection, onSelect }: Props) {
  return content.results
    .filter((line) => line.cells.some((cell) => slots.some((slot) => isIn(cell.at, slot))))
    .map(({ item, cells }) => (
      <tr key={item.name}>
        <th scope="row" className={cn(labelClass, "align-middle")}>
          {item.name}
          <span className="ml-1.5 font-normal text-muted-foreground">{item.unit}</span>
        </th>
        {slots.map((slot) => {
          const cell = cells.findLast((c) => isIn(c.at, slot));
          const target: Selection | undefined = cell && { kind: "結果", orderId: cell.order.id };
          return (
            <td key={slot.from} className="p-0.5 text-center">
              {cell && target && (
                <button
                  type="button"
                  aria-pressed={isSame(selection, target)}
                  className={cn(cellButton, isSame(selection, target) && "ring-2 ring-primary")}
                  onClick={() => onSelect(target)}
                >
                  <span className={cn("text-[0.8125rem]", cell.result.flag && "font-bold")}>{cell.result.value}</span>
                  {cell.result.flag && (
                    <Badge variant="problem" className="ml-1 h-4.5 px-1.5">
                      {cell.result.flag}
                    </Badge>
                  )}
                </button>
              )}
            </td>
          );
        })}
      </tr>
    ));
}

function OrderRows(props: Props & CalendarContent["orders"][number]) {
  const { kind, bars, slots, onMove } = props;
  const lines = toLines(
    kind,
    bars.flatMap((bar) => place(bar, slots) ?? []),
  );
  if (lines.length === 0)
    return <EmptyRow label={kind} dates={bars.map((bar) => bar.from)} slots={slots} onMove={onMove} />;

  return lines.map((line, index) => {
    // 別のオーダーになるところに余白を入れる（BR-226）
    const isNewOrder = index > 0 && lines[index - 1][0].bar.order.id !== line[0].bar.order.id;
    return (
      <tr key={line[0].bar.id}>
        {index === 0 && (
          <th scope="rowgroup" rowSpan={lines.length} className={labelClass}>
            {kind}
          </th>
        )}
        {line.map((placed, i) => {
          const before = i === 0 ? 0 : line[i - 1].start + line[i - 1].length;
          return (
            <Fragment key={placed.bar.id}>
              {range(before, placed.start).map((column) => (
                <td key={column} />
              ))}
              <td colSpan={placed.length} className={cn("px-0.5 pb-1 align-top", isNewOrder ? "pt-2.5" : "pt-0.5")}>
                <BarCell {...props} placed={placed} />
              </td>
            </Fragment>
          );
        })}
        {range(line.at(-1)!.start + line.at(-1)!.length, slots.length).map((column) => (
          <td key={column} />
        ))}
      </tr>
    );
  });
}

const range = (from: number, to: number) => Array.from({ length: Math.max(0, to - from) }, (_, index) => from + index);

function BarCell({ placed, slots, selection, onSelect }: Props & { placed: Placed }) {
  const { bar, start, length, isCutBefore, isCutAfter } = placed;
  const target: Selection = { kind: "オーダー", orderId: bar.order.id };
  const isPending = bar.order.status !== "有効";
  const covered = slots.slice(start, start + length);
  const marks = bar.marks.filter((mark) => covered.some((slot) => isIn(mark.at, slot)));

  return (
    <div
      className={cn(
        "overflow-hidden rounded-lg bg-accent",
        isPending && "bg-pending-soft",
        isCutBefore && "rounded-l-none",
        isCutAfter && "rounded-r-none",
        isSame(selection, target) && "ring-2 ring-primary",
      )}
    >
      <button
        type="button"
        aria-pressed={isSame(selection, target)}
        title={[bar.title, bar.text].filter(Boolean).join("\n")}
        className="w-full px-2 py-1 text-left leading-snug outline-none hover:bg-foreground/5 focus-visible:ring-2 focus-visible:ring-ring focus-visible:ring-inset"
        onClick={() => onSelect(target)}
      >
        <span className={cn("line-clamp-2 whitespace-pre-line", length === 1 && "line-clamp-4")}>
          {bar.title && <strong className="mr-2">{bar.title}</strong>}
          {bar.text}
        </span>
        {isPending && <span className="font-bold text-pending">{bar.order.status}</span>}
      </button>
      {marks.length > 0 && (
        <div
          className="grid border-t border-background"
          style={{ gridTemplateColumns: `repeat(${length}, minmax(0, 1fr))` }}
        >
          {covered.map((slot) => (
            <span key={slot.from} className="flex min-h-6 items-center justify-evenly">
              {marks
                .filter((mark) => isIn(mark.at, slot))
                .map((mark) => {
                  const { task } = mark;
                  if (!task)
                    return (
                      <span key={mark.id}>
                        <MarkSymbol status={mark.status} />
                        <span className="sr-only">{mark.status}</span>
                      </span>
                    );
                  const markTarget: Selection = { kind: "投与", taskId: task.id };
                  const label = [`${formatTime(mark.at)} ${mark.status}`, task.by, task.note]
                    .filter(Boolean)
                    .join("　");
                  return (
                    <button
                      key={mark.id}
                      type="button"
                      aria-label={`${monthDay(mark.at)} ${label}`}
                      aria-pressed={isSame(selection, markTarget)}
                      title={label}
                      className={cn(
                        "flex size-6 items-center justify-center rounded-full outline-none hover:bg-background focus-visible:ring-2 focus-visible:ring-ring",
                        isSame(selection, markTarget) && "bg-background ring-2 ring-primary ring-inset",
                      )}
                      onClick={() => onSelect(markTarget)}
                    >
                      <MarkSymbol status={mark.status} />
                    </button>
                  );
                })}
            </span>
          ))}
        </div>
      )}
    </div>
  );
}

function EntryRow({ type, entries, slots, selection, onSelect, onMove }: Props & CalendarContent["entries"][number]) {
  const bySlot = slots.map((slot) => entries.filter((entry) => isIn(entry.at, slot)));
  if (bySlot.every((found) => found.length === 0))
    return <EmptyRow label={type} dates={entries.map((entry) => entry.at)} slots={slots} onMove={onMove} />;
  return (
    <tr>
      <th scope="row" className={labelClass}>
        {type}
      </th>
      {bySlot.map((found, index) => {
        const target: Selection = { kind: "記録", type, slot: slots[index] };
        return (
          <td key={slots[index].from} className="p-0.5 text-center">
            {found.length > 0 && (
              <button
                type="button"
                aria-pressed={isSame(selection, target)}
                className={cn(cellButton, "bg-paper", isSame(selection, target) && "ring-2 ring-primary")}
                onClick={() => onSelect(target)}
              >
                {found.length}件
              </button>
            )}
          </td>
        );
      })}
    </tr>
  );
}
