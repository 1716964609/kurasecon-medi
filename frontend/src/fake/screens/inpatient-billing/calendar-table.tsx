import type { CostCalendar, CostRow } from "@/fake/types";
import { daysIn } from "@/fake/cost-calendar";
import { formatNumber } from "@/lib/money";
import { cn } from "@/lib/utils";
import { withCount } from "./day-dialog";
import { useFakeStore } from "@/fake/store";
import { countOf, isBundled, rowTotal } from "./totals";

const WEEKDAYS = ["日", "月", "火", "水", "木", "金", "土"];

/** 日ごとの回数の表。マス目には数字だけを打ち込む */
export function CalendarTable({
  calendar,
  bands,
  today,
  canEdit,
  onChange,
  onOpenDay,
  onOpenRow,
}: {
  calendar: CostCalendar;
  /** 病棟、保険、診療科。日ごとに何が使われるかを帯で見せる */
  bands: { label: string; valueOn: (date: string) => string }[];
  today: string;
  canEdit: boolean;
  onChange: (rows: CostRow[]) => void;
  onOpenDay: (day: number) => void;
  onOpenRow: (row: CostRow) => void;
}) {
  const { data } = useFakeStore();
  const days = Array.from({ length: daysIn(calendar.month) }, (_, index) => index + 1);
  const dateOf = (day: number) => `${calendar.month}-${String(day).padStart(2, "0")}`;
  const problemDays = calendar.problems.filter((p) => p.day && !p.isResolved);
  const columnClass = (day: number) =>
    dateOf(day) === today ? "bg-row-selected" : problemDays.some((p) => p.day === day) ? "bg-problem-soft" : undefined;

  function setCount(row: CostRow, day: number, value: string) {
    const count = Number(value.replace(/\D/g, ""));
    onChange(calendar.rows.map((r) => (r.id === row.id ? { ...r, counts: withCount(r.counts, day, count) } : r)));
  }

  return (
    <div className="overflow-x-auto">
      <table className="w-full table-fixed border-separate border-spacing-0 text-[0.8125rem]">
        <colgroup>
          <col className="w-52 2xl:w-64" />
          {days.map((day) => (
            <col key={day} />
          ))}
          <col className="w-10" />
          <col className="w-20" />
        </colgroup>
        <thead>
          <tr className="text-xs text-muted-foreground">
            <th scope="col" className="sticky left-0 z-10 bg-background pb-1.5 text-left font-normal">
              項目
            </th>
            {days.map((day) => {
              const weekday = new Date(`${dateOf(day)}T00:00:00Z`).getUTCDay();
              return (
                <th key={day} scope="col" className={cn("rounded-t-md p-0 font-normal", columnClass(day))}>
                  <button
                    type="button"
                    disabled={!canEdit}
                    aria-label={`${day}日の会計を開く`}
                    className="w-full rounded-md py-1 leading-tight outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring disabled:pointer-events-none"
                    onClick={() => onOpenDay(day)}
                  >
                    <span className="block text-sm font-bold text-foreground">{day}</span>
                    {WEEKDAYS[weekday]}
                  </button>
                </th>
              );
            })}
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
              {toRuns(days, (day) => band.valueOn(dateOf(day))).map((run) => (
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
          {calendar.rows.map((row) => {
            const bundled = isBundled(row);
            const total = rowTotal(data, calendar, row);
            return (
              <tr key={row.id} className="group">
                <th scope="row" className="sticky left-0 z-10 border-t bg-background py-1 pr-2 text-left font-normal">
                  <button
                    type="button"
                    disabled={!canEdit}
                    className="flex w-full items-center gap-2 rounded-md text-left outline-none hover:bg-secondary focus-visible:ring-2 focus-visible:ring-ring disabled:pointer-events-none"
                    onClick={() => onOpenRow(row)}
                  >
                    <span className="w-7 flex-none rounded-md bg-muted text-center text-xs leading-5">{row.code}</span>
                    <span className="min-w-0 truncate" title={row.name}>
                      <span className={cn("font-medium", bundled && "font-normal text-muted-foreground")}>
                        {row.name}
                      </span>
                    </span>
                    {(row.insurance || row.department) && (
                      <span className="flex-none text-xs text-info" title={row.insurance}>
                        {[shortInsurance(row.insurance), row.department].filter(Boolean).join("、")}
                      </span>
                    )}
                    {bundled && (
                      <span className="ml-auto flex-none text-xs text-muted-foreground">
                        {row.bundling === "自動" ? `${row.bundledInto}に包括` : row.bundling}
                      </span>
                    )}
                  </button>
                </th>
                {days.map((day) => (
                  <td key={day} className={cn("border-t p-0", columnClass(day))}>
                    <input
                      inputMode="numeric"
                      aria-label={`${row.name}の${day}日の回数`}
                      className="h-7.5 w-full bg-transparent text-center outline-none hover:bg-secondary focus:bg-background focus:ring-2 focus:ring-ring disabled:text-foreground"
                      disabled={!canEdit}
                      value={row.counts[day] ?? ""}
                      onChange={(event) => setCount(row, day, event.target.value)}
                    />
                  </td>
                ))}
                <td className="border-t text-right">{countOf(row)}</td>
                <td className={cn("border-t text-right font-medium", bundled && "font-normal text-muted-foreground")}>
                  {bundled ? "―" : `${formatNumber(total.value)}${total.isYen ? "円" : ""}`}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}

/** 事故の組合せは名前が長いので、行では種類だけを出す。事故日は、行を開くと見える */
const shortInsurance = (name?: string) =>
  name?.startsWith("自賠責") ? "自賠責" : name?.includes("第三者行為") ? "第三者行為" : name;

/** 同じ値が続く日を、一つの帯にまとめる */
function toRuns(days: number[], valueOf: (day: number) => string) {
  const runs: { start: number; length: number; value: string }[] = [];
  for (const day of days) {
    const last = runs.at(-1);
    if (last && last.value === valueOf(day)) last.length += 1;
    else runs.push({ start: day, length: 1, value: valueOf(day) });
  }
  return runs;
}
