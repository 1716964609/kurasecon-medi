"use client";

import { useState } from "react";
import { describeUnit, exclusionOf, hasOnlyFee, isNonInsured } from "@/features/billing/accounting";
import { categoryLabel, MEAL } from "@/features/billing/category";
import { isBlocking } from "@/features/billing/problem-list";
import { formatNumber, formatYen } from "@/lib/money";
import { cn } from "@/lib/utils";
import { daysOf, type CalendarRow, type CalendarView } from "./calendar";

const WEEKDAYS = ["日", "月", "火", "水", "木", "金", "土"];

/** 病棟、診療科のように、日ごとに何が使われるかを見せる帯 */
export type Band = { label: string; valueOn: (date: string) => string };

/** 日ごとの回数の表。マス目には数字だけを打ち込む */
export function CalendarTable({
  view,
  bands,
  today,
  isInStay,
  canEdit,
  onCount,
  onOpenDay,
  onOpenRow,
}: {
  view: CalendarView;
  bands: Band[];
  today: string;
  /** 入院している日か。していない日には入れられない */
  isInStay: (date: string) => boolean;
  canEdit: boolean;
  onCount: (row: CalendarRow, date: string, count: number) => void;
  onOpenDay: (date: string) => void;
  onOpenRow: (row: CalendarRow) => void;
}) {
  const dates = daysOf(view.calendar.yearMonth);
  const problems = view.problems.filter(({ isDismissed }) => !isDismissed);
  const hasProblem = (date: string) => problems.some(({ serviceDate }) => serviceDate === date);
  const isBlocked = (date: string) =>
    view.missingDates.includes(date) || problems.some((p) => p.serviceDate === date && isBlocking(p));
  const columnClass = (date: string) =>
    date === today
      ? "bg-row-selected"
      : isBlocked(date)
        ? "bg-problem-soft"
        : hasProblem(date)
          ? "bg-pending-soft"
          : undefined;

  return (
    <div className="flex-none overflow-x-auto">
      <table className="w-full table-fixed border-separate border-spacing-0 text-[0.8125rem]">
        <colgroup>
          <col className="w-52 2xl:w-64" />
          {dates.map((date) => (
            <col key={date} />
          ))}
          <col className="w-10" />
          <col className="w-20" />
        </colgroup>
        <thead>
          <tr className="text-xs text-muted-foreground">
            <th scope="col" className="sticky left-0 z-10 bg-background pb-1.5 text-left font-normal">
              項目
            </th>
            {dates.map((date) => (
              <th key={date} scope="col" className={cn("rounded-t-md p-0 font-normal", columnClass(date))}>
                <button
                  type="button"
                  disabled={!isInStay(date)}
                  aria-label={`${Number(date.slice(8))}日の会計を開く`}
                  className="w-full rounded-md py-1 leading-tight outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring disabled:pointer-events-none disabled:opacity-40"
                  onClick={() => onOpenDay(date)}
                >
                  <span className="block text-sm font-bold text-foreground">{Number(date.slice(8))}</span>
                  {WEEKDAYS[new Date(`${date}T00:00:00Z`).getUTCDay()]}
                </button>
              </th>
            ))}
            <th scope="col" className="pb-1.5 text-right font-normal">
              回数
            </th>
            <th scope="col" className="pb-1.5 text-right font-normal">
              計
            </th>
          </tr>
          {bands.map((band) => (
            <tr key={band.label}>
              <th
                scope="row"
                className="sticky left-0 z-10 bg-background py-0.5 text-left text-xs font-normal text-muted-foreground"
              >
                {band.label}
              </th>
              {toRuns(dates, band.valueOn).map((run) => (
                <td key={run.start} colSpan={run.length} className="px-px py-0.5">
                  {run.value && (
                    <span className="block truncate rounded-md bg-secondary px-2 text-xs text-secondary-foreground">
                      {run.value}
                    </span>
                  )}
                </td>
              ))}
              <td colSpan={2} />
            </tr>
          ))}
        </thead>
        <tbody>
          {view.rows.map((row) => {
            const { unit, days, insuranceName, departmentName } = row;
            const name = describeUnit(row);
            const exclusion = exclusionOf(row);
            const total = days.reduce((sum, { count }) => sum + count, 0);
            return (
              <tr key={unit.id}>
                <th scope="row" className="sticky left-0 z-10 border-t bg-background py-1 pr-2 text-left font-normal">
                  <button
                    type="button"
                    className="flex w-full items-center gap-2 rounded-md text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
                    title={[categoryLabel(unit.categoryCode), name, insuranceName, departmentName, exclusion]
                      .filter(Boolean)
                      .join("　")}
                    onClick={() => onOpenRow(row)}
                  >
                    <span className="w-7 flex-none rounded-md bg-muted text-center text-xs leading-5">
                      {unit.categoryCode}
                    </span>
                    <span className={cn("min-w-0 truncate font-medium", exclusion && "text-muted-foreground")}>
                      {unit.isAutoCalculated && "★"}
                      {name}
                    </span>
                    {exclusion && (
                      <span className="ml-auto flex-none text-xs text-muted-foreground">
                        {exclusion.replace("点数に入れない", "対象外")}
                      </span>
                    )}
                  </button>
                </th>
                {dates.map((date) => {
                  const count = days.find((day) => day.date === date)?.count ?? 0;
                  return (
                    <td key={date} className={cn("border-t p-0", columnClass(date))}>
                      <CountCell
                        key={count}
                        label={`${name}の${Number(date.slice(8))}日の回数`}
                        count={count}
                        disabled={!canEdit || !isInStay(date)}
                        onCommit={(next) => onCount(row, date, next)}
                      />
                    </td>
                  );
                })}
                <td className="border-t text-right">{total}</td>
                <td className={cn("border-t text-right font-medium", exclusion && "text-muted-foreground")}>
                  {exclusion || isNonInsured(row) || unit.categoryCode === MEAL
                    ? "―"
                    : hasOnlyFee(row)
                      ? formatYen(Number(unit.feeAmount) * total)
                      : formatNumber(row.totalPoints)}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

/** 打ち終わってから送る。0 か空にすると、その日の分が消える */
function CountCell({
  label,
  count,
  disabled,
  onCommit,
}: {
  label: string;
  count: number;
  disabled: boolean;
  onCommit: (count: number) => void;
}) {
  const [text, setText] = useState(count === 0 ? "" : String(count));
  return (
    <input
      inputMode="numeric"
      aria-label={label}
      className="h-7.5 w-full bg-transparent text-center outline-none hover:bg-secondary focus:bg-background focus:ring-2 focus:ring-ring disabled:text-foreground"
      disabled={disabled}
      value={text}
      onChange={(event) => setText(event.target.value.replace(/\D/g, ""))}
      onBlur={() => Number(text) !== count && onCommit(Number(text))}
      onKeyDown={(event) => event.key === "Enter" && event.currentTarget.blur()}
    />
  );
}

/** 同じ値が続く日を、一つの帯にまとめる */
function toRuns(dates: string[], valueOf: (date: string) => string) {
  const runs: { start: string; length: number; value: string }[] = [];
  for (const date of dates) {
    const value = valueOf(date);
    const last = runs.at(-1);
    if (last && last.value === value) last.length += 1;
    else runs.push({ start: date, length: 1, value });
  }
  return runs;
}
