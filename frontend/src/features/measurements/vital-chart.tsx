import { formatDateTime, formatShortDate, toLocal } from "@/lib/format";
import type { Measurement, SheetItem } from "./measurement-sheet";

const WIDTH = 300;
const HEIGHT = 96;
const PAD = { left: 8, right: 44, top: 12, bottom: 12 };

/** 1 項目の折れ線。単位の違う項目は、軸を重ねずに別の図にする。帯は正常範囲 */
export function VitalChart({
  sheetItem: { item, normalRange },
  measurements,
}: {
  sheetItem: SheetItem;
  /** 古い順 */
  measurements: Measurement[];
}) {
  const points = measurements.flatMap(({ record, values }) => {
    const found = values.find(({ measurementItemId }) => measurementItemId === item.id);
    // 測定器の「Hi」「Lo」は線にしない。表には出る
    return found && !Number.isNaN(Number(found.value))
      ? [{ id: record.id, at: toLocal(record.recordedAt), value: Number(found.value), flag: found.abnormalFlag }]
      : [];
  });
  if (points.length === 0) return null;

  const values = points.map((p) => p.value);
  const lower = normalRange?.lowerLimit ? Number(normalRange.lowerLimit) : undefined;
  const upper = normalRange?.upperLimit ? Number(normalRange.upperLimit) : undefined;
  const min = Math.min(lower ?? Infinity, ...values);
  const max = Math.max(upper ?? -Infinity, ...values);
  const margin = (max - min) * 0.1 || 1;
  const x = (index: number) =>
    PAD.left + (points.length === 1 ? 0.5 : index / (points.length - 1)) * (WIDTH - PAD.left - PAD.right);
  const y = (value: number) =>
    PAD.top + (1 - (value - min + margin) / (max - min + margin * 2)) * (HEIGHT - PAD.top - PAD.bottom);
  // 片方だけの範囲は、図の端まで帯にする
  const bandTop = upper === undefined ? 0 : y(upper);
  const bandBottom = lower === undefined ? HEIGHT : y(lower);
  const last = points.at(-1)!;

  return (
    <figure className="flex flex-col gap-1 rounded-lg bg-muted px-4 py-3">
      <figcaption className="flex items-baseline justify-between">
        <span className="font-bold">{item.name}</span>
        <span className="text-xs text-muted-foreground">{item.unit}</span>
      </figcaption>
      <svg
        viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
        role="img"
        aria-label={`${item.name}の推移。最新は ${last.value}${item.unit ?? ""}`}
      >
        {normalRange && (
          <rect
            x={0}
            width={WIDTH - PAD.right + 6}
            y={bandTop}
            height={bandBottom - bandTop}
            rx={4}
            className="fill-background"
          />
        )}
        <polyline
          points={points.map((p, index) => `${x(index)},${y(p.value)}`).join(" ")}
          className="fill-none stroke-primary"
          strokeWidth={2}
          strokeLinejoin="round"
          strokeLinecap="round"
        />
        {points.map((p, index) => (
          <g key={p.id}>
            <circle
              cx={x(index)}
              cy={y(p.value)}
              r={4}
              strokeWidth={2}
              className={p.flag ? "fill-problem stroke-muted" : "fill-primary stroke-muted"}
            />
            {/* 点より大きい範囲で、値を出す */}
            <circle cx={x(index)} cy={y(p.value)} r={14} className="fill-transparent">
              <title>{`${formatDateTime(p.at)}　${p.value}${item.unit ?? ""}${p.flag ? `（${p.flag}）` : ""}`}</title>
            </circle>
          </g>
        ))}
        <text x={x(points.length - 1) + 10} y={y(last.value) + 5} className="fill-foreground text-[15px] font-bold">
          {last.value.toFixed(item.decimalPlaces ?? 0)}
        </text>
      </svg>
      <p className="flex justify-between text-xs text-muted-foreground">
        <span>{formatShortDate(points[0].at)}</span>
        {points.length > 1 && <span className="mr-11">{formatShortDate(last.at)}</span>}
      </p>
    </figure>
  );
}
