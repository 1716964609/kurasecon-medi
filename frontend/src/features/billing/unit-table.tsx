"use client";

import { useState } from "react";
import { DataTable, type Column } from "@/components/data-table";
import { OptionSelect } from "@/components/form";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { formatNumber, formatYen } from "@/lib/money";
import { cn } from "@/lib/utils";
import { type Combination, describeUnit, exclusionOf, hasOnlyFee, isNonInsured, type Unit } from "./accounting";
import { categoryLabel } from "./category";

/** 算定する項目の表。外来会計と日別会計で同じものを使う（NFR-032） */
export function UnitTable({
  units,
  combinations,
  countLabel = "回数",
  onTimes,
  onInsurance,
  onOpen,
  onRemove,
}: {
  units: Unit[];
  /** 選べる保険の組合せ */
  combinations: Combination[];
  countLabel?: string;
  /** 渡さないときは見るだけにする */
  onTimes?: (unit: Unit, times: number) => void;
  onInsurance?: (unit: Unit, insuranceCombinationId: number) => void;
  /** 数量や包括の有無を直す */
  onOpen?: (unit: Unit) => void;
  onRemove?: (unit: Unit) => void;
}) {
  const columns: Column<Unit & { id: string }>[] = [
    {
      header: countLabel,
      width: "w-18",
      align: "right",
      cell: (row) =>
        onTimes ? (
          <Inner>
            <CountInput
              key={row.unit.times}
              label={`${describeUnit(row)}の${countLabel}`}
              value={row.unit.times}
              onCommit={(times) => onTimes(row, times)}
            />
          </Inner>
        ) : (
          row.unit.times
        ),
    },
    {
      header: "計",
      width: "w-20",
      align: "right",
      cell: (row) =>
        isNonInsured(row) || exclusionOf(row)
          ? "―"
          : hasOnlyFee(row)
            ? formatYen(Number(row.unit.feeAmount) * row.unit.times)
            : formatNumber(row.totalPoints),
    },
  ];
  if (onRemove) {
    columns.push({
      header: <span className="sr-only">操作</span>,
      key: "remove",
      width: "w-14",
      cell: (row) => (
        <Inner>
          <Button
            variant="ghost"
            size="xs"
            className="text-muted-foreground"
            aria-label={`${describeUnit(row)}を消す`}
            onClick={() => onRemove(row)}
          >
            消す
          </Button>
        </Inner>
      ),
    });
  }
  return (
    <DataTable
      rows={units.map((unit) => ({ ...unit, id: String(unit.unit.id) }))}
      title={describeUnit}
      titleHeader={onOpen ? "項目（選ぶと直せます）" : "項目"}
      onSelect={onOpen && ((id) => onOpen(units.find(({ unit }) => String(unit.id) === id)!))}
      detail={(row) => {
        const { unit, insuranceName } = row;
        const notes = [
          categoryLabel(unit.categoryCode),
          !isNonInsured(row) && !hasOnlyFee(row) && `${formatNumber(unit.points)}点`,
          Number(unit.feeAmount) > 0 && formatYen(Number(unit.feeAmount)),
          columnsOf(row),
          unit.isAutoCalculated && "★自動",
          exclusionOf(row),
          unit.accidentSite && `労災の倍率：${unit.accidentSite}`,
        ];
        return (
          <>
            <span className={cn("block", exclusionOf(row) && "text-pending")}>{notes.filter(Boolean).join("　")}</span>
            {combinations.length > 1 &&
              !isNonInsured(row) &&
              (onInsurance ? (
                <Inner>
                  <OptionSelect
                    id={`insurance-${unit.id}`}
                    label={`${describeUnit(row)}の保険`}
                    className="mt-1 h-7 w-full max-w-60 text-xs"
                    value={String(unit.insuranceCombinationId)}
                    options={combinations.map(({ id, name }) => ({ value: String(id), label: name }))}
                    onChange={(value) => value && onInsurance(row, Number(value))}
                  />
                </Inner>
              ) : (
                <span className="block">{insuranceName}</span>
              ))}
          </>
        );
      }}
      empty="算定する項目はまだありません。"
      columns={columns}
    />
  );
}

/** 自賠責の明細書の欄。職員が選び直したものには印を付ける */
function columnsOf({ items }: Unit) {
  const columns = [
    ...new Set(
      items.flatMap(({ item }) =>
        item.statementColumn ? [`${item.statementColumn}${item.isColumnManual ? "（変更）" : ""}`] : [],
      ),
    ),
  ];
  return columns.length > 0 && `欄：${columns.join("、")}`;
}

/** 行の中の入力欄とボタン。押しても、行を選んだことにしない */
function Inner({ children }: { children: React.ReactNode }) {
  return (
    <span className="block" onClick={(event) => event.stopPropagation()}>
      {children}
    </span>
  );
}

/** 打ち終わってから送る。1 より小さい数は入れない */
function CountInput({ label, value, onCommit }: { label: string; value: number; onCommit: (value: number) => void }) {
  const [text, setText] = useState(String(value));
  function commit() {
    const next = Math.floor(Number(text));
    if (next < 1) setText(String(value));
    else if (next !== value) onCommit(next);
  }
  return (
    <Input
      type="number"
      min={1}
      aria-label={label}
      className="ml-auto h-7.5 w-14 text-right"
      value={text}
      onChange={(event) => setText(event.target.value)}
      onBlur={commit}
      onKeyDown={(event) => event.key === "Enter" && commit()}
    />
  );
}
