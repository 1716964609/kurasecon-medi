import { DataTable } from "@/components/data-table";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { STATEMENT_COLUMNS, type StatementColumn } from "@/features/accidents/types";
import { accidentLine, hasSiteRate } from "@/fake/accident-costs";
import { useFakeStore } from "@/fake/store";
import type { CalculationUnit } from "@/fake/types";
import { OptionSelect } from "@/components/form";
import { formatNumber, formatYen } from "@/lib/money";

const NO_SITE = "倍率なし";
const SITES = [NO_SITE, "四肢", "手"] as const;

/** 算定する項目の表。外来会計と日別会計で同じものを使う（NFR-032） */
export function UnitTable({
  units,
  insurances,
  on,
  onChange,
}: {
  units: CalculationUnit[];
  /** 選べる保険の組合せ。先頭が、ふだん使うもの */
  insurances: string[];
  /** 診療日。自賠責の基準を選ぶのに使う */
  on: string;
  /** 渡さないときは見るだけにする */
  onChange?: (units: CalculationUnit[]) => void;
}) {
  const { data } = useFakeStore();
  const isLiability = (unit: CalculationUnit) => (unit.insurance ?? insurances[0]).startsWith("自賠責");
  /** 自賠責の分は、労災の基準に置き換えた値を出す */
  const lineOf = (unit: CalculationUnit) => (isLiability(unit) ? accidentLine(unit, data, on) : undefined);
  const priceOf = (unit: CalculationUnit, count = 1) => {
    const line = lineOf(unit);
    if (line?.amount !== undefined) return formatYen(line.amount * count);
    return formatNumber((line?.points ?? unit.points) * count);
  };
  const change = (unit: CalculationUnit, values: Partial<CalculationUnit>) =>
    onChange?.(units.map((u) => (u.id === unit.id ? { ...u, ...values } : u)));

  function setInsurance(unit: CalculationUnit, value: string | null) {
    const insurance = value === insurances[0] ? undefined : (value ?? undefined);
    change(unit, { insurance });
  }

  return (
    <DataTable
      rows={units}
      title={(unit) => unit.name}
      titleHeader="項目"
      detail={(unit) => (
        <>
          {/* 診療識別 */}
          {[unit.code, unit.note].filter(Boolean).join("　")}
          {/* 差額と食事（95 から先）は、保険の点数ではない */}
          {insurances.length > 1 &&
            (Number(unit.code) < 95 || isLiability(unit)) &&
            (onChange ? (
              <OptionSelect
                id={`insurance-${unit.id}`}
                label={`${unit.name}の保険`}
                className="mt-1 max-w-60 pl-2 text-xs data-[size=default]:h-7"
                value={unit.insurance ?? insurances[0]}
                options={insurances}
                onChange={(value) => setInsurance(unit, value)}
              />
            ) : (
              <span className="block">{unit.insurance ?? insurances[0]}</span>
            ))}
          {isLiability(unit) && (
            <span className="mt-1 flex flex-wrap items-center gap-1.5">
              {onChange ? (
                <OptionSelect
                  id={`column-${unit.id}`}
                  label={`${unit.name}の明細書の欄`}
                  className="w-20 pl-2 text-xs data-[size=default]:h-7"
                  value={lineOf(unit)!.column}
                  options={STATEMENT_COLUMNS}
                  onChange={(value) => change(unit, { column: value as StatementColumn })}
                />
              ) : (
                lineOf(unit)!.column
              )}
              {hasSiteRate(unit.code) &&
                (onChange ? (
                  <OptionSelect
                    id={`site-${unit.id}`}
                    label={`${unit.name}の部位の倍率`}
                    className="w-24 pl-2 text-xs data-[size=default]:h-7"
                    value={unit.site ?? NO_SITE}
                    options={SITES}
                    onChange={(value) =>
                      change(unit, { site: value === NO_SITE ? undefined : (value as CalculationUnit["site"]) })
                    }
                  />
                ) : (
                  unit.site
                ))}
            </span>
          )}
        </>
      )}
      empty="算定する項目はまだありません。"
      columns={[
        { header: "点数", width: "w-17", align: "right", cell: (unit) => priceOf(unit) },
        {
          header: "回数",
          width: "w-17",
          align: "right",
          cell: (unit) =>
            onChange ? (
              <Input
                type="number"
                min={1}
                aria-label={`${unit.name}の回数`}
                className="ml-auto h-7.5 w-12 px-2 text-right"
                value={unit.count}
                onChange={(event) =>
                  onChange(
                    units.map((u) =>
                      u.id === unit.id ? { ...u, count: Math.max(1, Number(event.target.value)), isAuto: false } : u,
                    ),
                  )
                }
              />
            ) : (
              unit.count
            ),
        },
        { header: "計", width: "w-17", align: "right", cell: (unit) => priceOf(unit, unit.count) },
        ...(onChange
          ? [
              {
                header: "操作",
                width: "w-15",
                cell: (unit: CalculationUnit) => (
                  <Button
                    variant="ghost"
                    size="xs"
                    className="text-muted-foreground"
                    aria-label={`${unit.name}を消す`}
                    onClick={() => onChange(units.filter((u) => u.id !== unit.id))}
                  >
                    消す
                  </Button>
                ),
              },
            ]
          : []),
      ]}
    />
  );
}
