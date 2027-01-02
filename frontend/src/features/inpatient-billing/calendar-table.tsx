"use client";

import { useState } from "react";
import { describeUnit, exclusionOf, hasOnlyFee, isNonInsured } from "@/features/billing/accounting";
import { categoryLabel, MEAL } from "@/features/billing/category";
import { isBlocking } from "@/features/billing/problem-list";
import { FOLDED_FROM } from "@/features/billing/unit-table";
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
  /** 一つずつに開いた行 */
  const [opened, setOpened] = useState<string[]>([]);
  const dates = daysOf(view.calendar.yearMonth);
  const problems = view.problems.filter(({ isDismissed }) => !isDismissed);
  // 青（確認するだけ）の日は塗らない。塗ると、直す日が見分けられない
  const hasProblem = (date: string) =>
    problems.some(({ serviceDate, severity }) => serviceDate === date && severity.startsWith("黄"));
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
          <col className="w-52 xl:w-72 2xl:w-96" />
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
          {foldExcluded(mergeRows(view.rows, opened), opened).map(({ key, same, names }) => {
            const [row] = same;
            if (names) {
              return (
                <tr key={key}>
                  <th scope="row" className="sticky left-0 z-10 border-t bg-background py-1 pr-2 text-left font-normal">
                    <button
                      type="button"
                      className="flex w-full items-center gap-2 rounded-md text-left text-xs outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
                      onClick={() => setOpened([...opened, key])}
                    >
                      <span className="w-7 flex-none rounded-md bg-muted text-center leading-5">
                        {row.unit.categoryCode}
                      </span>
                      <span className="leading-5 font-medium text-muted-foreground">
                        {key}　{names.length} 項目
                      </span>
                      <span className="ml-auto flex-none text-muted-foreground">開く</span>
                    </button>
                  </th>
                  <td colSpan={dates.length + 2} className="truncate border-t px-2 text-xs text-muted-foreground">
                    {names.join("、")}
                  </td>
                </tr>
              );
            }
            const { unit, insuranceName, departmentName } = row;
            const name = describeUnit(row);
            const exclusion = exclusionOf(row);
            const total = sum(same.flatMap(({ days }) => days.map(({ count }) => count)));
            return (
              <tr key={same.length > 1 ? key : unit.id}>
                <th scope="row" className="sticky left-0 z-10 border-t bg-background py-1 pr-2 text-left font-normal">
                  <button
                    type="button"
                    className="flex w-full items-center gap-2 rounded-md text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring"
                    title={[categoryLabel(unit.categoryCode), name, insuranceName, departmentName, exclusion]
                      .filter(Boolean)
                      .join("　")}
                    onClick={() => (same.length > 1 ? setOpened([...opened, key]) : onOpenRow(row))}
                  >
                    <span className="w-7 flex-none rounded-md bg-muted text-center text-xs leading-5">
                      {unit.categoryCode}
                    </span>
                    <span
                      className={cn(
                        "line-clamp-2 min-w-0 text-xs leading-snug font-medium",
                        exclusion && "text-muted-foreground",
                      )}
                    >
                      {unit.isAutoCalculated && "★"}
                      {/* 日ごとの表なので、「1 日につき」は省く。正しい名前は、行を開くと出る */}
                      {name.replaceAll(/（1日につき）|（入院初日）/g, "")}
                    </span>
                    {(same.length > 1 || exclusion) && (
                      <span className="ml-auto flex-none text-right text-xs leading-snug text-muted-foreground">
                        {same.length > 1 && <span className="block">{same.length} 行を開く</span>}
                        {exclusion && <span className="block">{exclusion.replace("点数に入れない", "対象外")}</span>}
                      </span>
                    )}
                  </button>
                </th>
                {dates.map((date) => {
                  const counted = same.filter(({ days }) => days.some((day) => day.date === date && day.count > 0));
                  const count = sum(counted.map(({ days }) => days.find((day) => day.date === date)!.count));
                  return (
                    <td key={date} className={cn("border-t p-0", columnClass(date))}>
                      <CountCell
                        key={count}
                        label={`${name}の${Number(date.slice(8))}日の回数`}
                        count={count}
                        // 同じ日に二つあるときは、どちらを直すか分からないので、行を開いて直す
                        disabled={!canEdit || !isInStay(date) || counted.length > 1}
                        onCommit={(next) => onCount(counted[0] ?? row, date, next)}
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
                      : formatNumber(sum(same.map(({ totalPoints }) => totalPoints)))}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

const sum = (values: number[]) => values.reduce((total, value) => total + value, 0);

/** 日ごとのオーダーから取り込んだ、中身の同じ行を、一つの行に重ねる */
function mergeRows(rows: CalendarRow[], opened: string[]) {
  const groups = Map.groupBy(rows, (row) =>
    [
      describeUnit(row),
      exclusionOf(row),
      row.unit.categoryCode,
      row.unit.claimType,
      row.unit.insuranceCombinationId,
      row.unit.departmentId,
      row.unit.accidentSite,
      row.unit.isAutoCalculated,
      row.unit.points,
      row.unit.feeAmount,
    ].join("|"),
  );
  return [...groups].flatMap(([key, same]): Line[] =>
    opened.includes(key) ? same.map((row) => ({ key, same: [row] })) : [{ key, same }],
  );
}

/** 表の 1 行。[names] があれば、たたんだ行 */
type Line = { key: string; same: CalendarRow[]; names?: string[] };

/** 点数に入らない行は、理由が同じものを 1 行にたたむ。初めの行があった場所に置く */
function foldExcluded(lines: Line[], opened: string[]) {
  const groups = Map.groupBy(lines, ({ same }) => exclusionOf(same[0]) ?? "");
  return lines.flatMap((line): Line[] => {
    const reason = exclusionOf(line.same[0]);
    const group = reason && groups.get(reason);
    if (!group || group.length <= FOLDED_FROM || opened.includes(reason)) return [line];
    return line === group[0]
      ? [{ key: reason, same: line.same, names: [...new Set(group.map(({ same }) => describeUnit(same[0])))] }]
      : [];
  });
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
