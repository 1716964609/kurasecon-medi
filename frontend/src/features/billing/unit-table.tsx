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
  const [opened, setOpened] = useState<string[]>([]);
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
  // 点数に入らない項目は、理由が同じものをまとめて、表の下に名前だけを並べる
  const folded = [...Map.groupBy(units.filter(exclusionOf), (unit) => exclusionOf(unit)!)].filter(
    ([reason, same]) => same.length > FOLDED_FROM && !opened.includes(reason),
  );
  const isFolded = new Set(folded.flatMap(([, same]) => same));
  const shown = units.filter((unit) => !isFolded.has(unit));
  return (
    <>
      <DataTable
        rows={shown.map((unit) => ({ ...unit, id: String(unit.unit.id) }))}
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
            <span className="flex flex-wrap items-center gap-x-3">
              <span className={cn(exclusionOf(row) && "text-pending")}>{notes.filter(Boolean).join("　")}</span>
              {combinations.length > 1 &&
                !isNonInsured(row) &&
                (onInsurance ? (
                  <Inner>
                    <OptionSelect
                      id={`insurance-${unit.id}`}
                      label={`${describeUnit(row)}の保険`}
                      className="-ml-2 w-auto max-w-60 data-[size=default]:h-6 gap-1 border-0 bg-transparent px-2 text-xs text-muted-foreground hover:bg-secondary"
                      value={String(unit.insuranceCombinationId)}
                      options={combinations.map(({ id, name }) => ({ value: String(id), label: name }))}
                      onChange={(value) => value && onInsurance(row, Number(value))}
                    />
                  </Inner>
                ) : (
                  <span>{insuranceName}</span>
                ))}
            </span>
          );
        }}
        empty={folded.length > 0 ? "点数に入る項目はありません。" : "算定する項目はまだありません。"}
        columns={columns}
      />
      {folded.map(([reason, same]) => (
        <p key={reason} className="-mt-2 flex items-start gap-3 rounded-sm bg-muted/70 px-3 py-2 text-xs">
          <span className="min-w-0 flex-1 leading-relaxed text-muted-foreground">
            <span className="mr-2 font-bold text-foreground">
              {reason}　{same.length} 項目
            </span>
            {same.map(describeUnit).join("、")}
          </span>
          <Button variant="ghost" size="xs" onClick={() => setOpened([...opened, reason])}>
            一つずつ見る
          </Button>
        </p>
      ))}
    </>
  );
}

/** 同じ理由の項目が、これより多いときにまとめる */
export const FOLDED_FROM = 2;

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
