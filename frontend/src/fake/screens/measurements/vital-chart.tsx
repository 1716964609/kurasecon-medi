import type { MeasurementItem, MeasurementRecord } from "@/fake/types";
import { formatDateTime, formatShortDate } from "@/lib/format";
import { judge } from "./judge";

const WIDTH = 300;
const HEIGHT = 96;
const PAD = { left: 8, right: 44, top: 12, bottom: 12 };

/** 1 項目の折れ線。単位の違う項目は、軸を重ねずに別の図にする。帯は正常範囲 */
export function VitalChart({
  item,
  records,
  isAdult,
}: {
  item: MeasurementItem;
  /** 古い順 */
  records: MeasurementRecord[];
  isAdult: boolean;
}) {
  const points = records.flatMap((record) => {
    const value = record.values[item.id];
    // 測定器の「Hi」「Lo」は線にしない。表には出る
    return value && !Number.isNaN(Number(value)) ? [{ record, value: Number(value) }] : [];
  });
  if (points.length === 0) return null;

  const values = points.map((p) => p.value);
  const [low, high] = item.normalRange ?? [Math.min(...values), Math.max(...values)];
  const min = Math.min(low, ...values);
  const max = Math.max(high, ...values);
  const margin = (max - min) * 0.1 || 1;
  const x = (index: number) =>
    PAD.left + (points.length === 1 ? 0.5 : index / (points.length - 1)) * (WIDTH - PAD.left - PAD.right);
  const y = (value: number) =>
    PAD.top + (1 - (value - min + margin) / (max - min + margin * 2)) * (HEIGHT - PAD.top - PAD.bottom);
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
        aria-label={`${item.name}の推移。最新は ${last.value}${item.unit}`}
      >
        {item.normalRange && isAdult && (
          <rect
            x={0}
            width={WIDTH - PAD.right + 6}
            y={y(high)}
            height={y(low) - y(high)}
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
        {points.map((p, index) => {
          const judgement = judge(item, String(p.value), isAdult);
          return (
            <g key={p.record.id}>
              <circle
                cx={x(index)}
                cy={y(p.value)}
                r={4}
                strokeWidth={2}
                className={judgement ? "fill-problem stroke-muted" : "fill-primary stroke-muted"}
              />
              {/* 点より大きい範囲で、値を出す */}
              <circle cx={x(index)} cy={y(p.value)} r={14} className="fill-transparent">
                <title>{`${formatDateTime(p.record.at)}　${p.value}${item.unit}${judgement ? `（${judgement}）` : ""}`}</title>
              </circle>
            </g>
          );
        })}
        <text x={x(points.length - 1) + 10} y={y(last.value) + 5} className="fill-foreground text-[15px] font-bold">
          {last.value.toFixed(item.digits)}
        </text>
      </svg>
      <p className="flex justify-between text-xs text-muted-foreground">
        <span>{formatShortDate(points[0].record.at)}</span>
        {points.length > 1 && <span className="mr-11">{formatShortDate(last.record.at)}</span>}
      </p>
    </figure>
  );
}
