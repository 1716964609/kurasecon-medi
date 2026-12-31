"use client";

import { Input } from "@/components/ui/input";
import { addMonths } from "@/lib/format";
import { useUrlFilters } from "@/lib/use-url-filters";

const DEFAULT_MONTHS = 6;

/** 一覧に出す年月の範囲。初めは、今月までの 6 か月 */
export function useMonthRange(thisMonth: string) {
  const { params, setParam } = useUrlFilters();
  const from = params.get("from") ?? addMonths(`${thisMonth}-01`, 1 - DEFAULT_MONTHS).slice(0, 7);
  const to = params.get("to") ?? thisMonth;
  return { from, to, setParam };
}

export function MonthRange({ from, to, setParam }: ReturnType<typeof useMonthRange>) {
  return (
    <>
      {(
        [
          ["from", "この年月から", from],
          ["to", "この年月まで", to],
        ] as const
      ).map(([name, label, value]) => (
        <Input
          key={name}
          type="month"
          aria-label={label}
          className="bg-background"
          value={value}
          onChange={(event) => event.target.value && setParam(name, event.target.value)}
        />
      ))}
    </>
  );
}
