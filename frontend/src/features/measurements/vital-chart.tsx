import { formatDateTime, formatShortDate, toLocal } from "@/lib/format";
import { cn } from "@/lib/utils";
import type { Measurement, SheetItem } from "./measurement-sheet";

const WIDTH = 300;
const HEIGHT = 108;
const PAD = { left: 10, right: 52, top: 10, bottom: 8 };
/** これより点が多いときは、異常の点だけを出す */
const MANY = 24;
/** これより長い期間には、日の線を引かない */
const DAYS_WITH_LINES = 21;
const DAY = 24 * 60 * 60 * 1000;

const PAIRS = [
  { upper: "収縮期血圧", lower: "拡張期血圧", title: "血圧" },
  { upper: "上の血圧", lower: "下の血圧", title: "血圧" },
];

export type ChartGroup = { title: string; items: SheetItem[] };
type Named = { item: { id: number; name: string } };

/** 上と下の血圧は、一つの図にまとめる */
export function groupForCharts<Item extends Named>(items: Item[]): { title: string; items: Item[] }[] {
  const done = new Set<number>();
  return items.flatMap((sheetItem) => {
    const { id, name } = sheetItem.item;
    if (done.has(id)) return [];
    const pair = PAIRS.find(({ upper }) => name.endsWith(upper));
    const other = pair && items.find(({ item }) => item.name === name.replace(pair.upper, pair.lower));
    if (!pair || !other) return [{ title: name, items: [sheetItem] }];
    done.add(other.item.id);
    return [{ title: name.replace(pair.upper, pair.title), items: [sheetItem, other] }];
  });
}

/** 折れ線の図。横は時刻に比例させる。単位の違う項目は、軸を重ねずに別の図にする。白い帯は正常範囲 */
export function VitalChart({
  group: { title, items },
  measurements,
}: {
  group: ChartGroup;
  /** 古い順 */
  measurements: Measurement[];
}) {
  const lines = items.map(({ item, normalRange }) => ({
    item,
    lower: normalRange?.lowerLimit ? Number(normalRange.lowerLimit) : undefined,
    upper: normalRange?.upperLimit ? Number(normalRange.upperLimit) : undefined,
    points: measurements.flatMap(({ record, values }) => {
      const found = values.find(({ measurementItemId }) => measurementItemId === item.id);
      // 測定器の「Hi」「Lo」は線にしない。表には出る
      return found && !Number.isNaN(Number(found.value))
        ? [
            {
              id: record.id,
              at: toLocal(record.recordedAt),
              time: Date.parse(record.recordedAt),
              value: Number(found.value),
              flag: found.abnormalFlag,
            },
          ]
        : [];
    }),
  }));
  const all = lines.flatMap(({ points }) => points);
  if (all.length === 0) return null;

  const isPair = lines.length > 1;
  const values = all.map((p) => p.value);
  const limits = lines.flatMap(({ lower, upper }) => [lower, upper]).filter((limit) => limit !== undefined);
  const min = Math.min(...limits, ...values);
  const max = Math.max(...limits, ...values);
  const margin = (max - min) * 0.1 || 1;
  const start = Math.min(...all.map((p) => p.time));
  const end = Math.max(...all.map((p) => p.time));
  const innerWidth = WIDTH - PAD.left - PAD.right;
  const x = (time: number) => PAD.left + (end === start ? 0.5 : (time - start) / (end - start)) * innerWidth;
  const y = (value: number) =>
    PAD.top + (1 - (value - min + margin) / (max - min + margin * 2)) * (HEIGHT - PAD.top - PAD.bottom);
  const { unit } = items[0].item;
  const latest = lines.map(({ item, points }) => points.at(-1)?.value.toFixed(item.decimalPlaces ?? 0) ?? "―");
  const first = all.reduce((a, b) => (a.time <= b.time ? a : b));
  const final = all.reduce((a, b) => (a.time >= b.time ? a : b));

  return (
    <figure className="flex flex-col gap-1 rounded-lg bg-muted px-4 py-3">
      <figcaption className="flex items-baseline gap-2">
        <span className="font-bold">{title}</span>
        <span className="text-xs text-muted-foreground">{unit}</span>
        <span className="ml-auto text-lg font-bold tabular-nums">{latest.join(" / ")}</span>
      </figcaption>
      <svg
        viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
        role="img"
        aria-label={`${title}の推移。最新は ${latest.join(" と ")}${unit ?? ""}`}
      >
        {isPair ? (
          <PairBand upper={lines[0].points} lower={lines[1].points} x={x} y={y} />
        ) : (
          <NormalBand {...lines[0]} y={y} />
        )}
        {midnights(start, end).map((time) => (
          <line key={time} x1={x(time)} x2={x(time)} y1={0} y2={HEIGHT} className="stroke-border" strokeWidth={0.75} />
        ))}
        {lines.map(({ item, lower, upper, points }) => (
          <g key={item.id}>
            {[upper, isPair ? undefined : lower].map(
              (limit, index) =>
                limit !== undefined && (
                  <g key={index}>
                    {isPair && (
                      <line
                        x1={0}
                        x2={WIDTH - PAD.right + 6}
                        y1={y(limit)}
                        y2={y(limit)}
                        className="stroke-muted-foreground/50"
                        strokeWidth={0.75}
                        strokeDasharray="3 3"
                      />
                    )}
                    <text x={WIDTH - PAD.right + 11} y={y(limit) + 3.5} className="fill-muted-foreground text-[10px]">
                      {limit}
                    </text>
                  </g>
                ),
            )}
            <polyline
              points={points.map((p) => `${x(p.time)},${y(p.value)}`).join(" ")}
              className="fill-none stroke-primary"
              strokeWidth={1.75}
              strokeLinejoin="round"
              strokeLinecap="round"
            />
            {points.map((p) => (
              <g key={p.id}>
                {(points.length <= MANY || p.flag) && (
                  <circle
                    cx={x(p.time)}
                    cy={y(p.value)}
                    r={points.length <= MANY ? 3 : 2.4}
                    className={cn(p.flag ? "fill-problem" : "fill-primary")}
                  />
                )}
                {/* 点より大きい範囲で、値を出す */}
                <circle cx={x(p.time)} cy={y(p.value)} r={points.length <= MANY ? 12 : 5} className="fill-transparent">
                  <title>{`${formatDateTime(p.at)}　${item.name} ${p.value}${item.unit ?? ""}${p.flag ? `（${p.flag}）` : ""}`}</title>
                </circle>
              </g>
            ))}
          </g>
        ))}
      </svg>
      <p className="flex justify-between pr-[15%] text-xs text-muted-foreground">
        <span>{formatShortDate(first.at)}</span>
        {final.time > first.time && <span>{formatShortDate(final.at)}</span>}
      </p>
    </figure>
  );
}

/** 正常範囲。片方だけの範囲は、図の端まで帯にする */
function NormalBand({ lower, upper, y }: { lower?: number; upper?: number; y: (value: number) => number }) {
  if (lower === undefined && upper === undefined) return null;
  const top = upper === undefined ? 0 : y(upper);
  const bottom = lower === undefined ? HEIGHT : y(lower);
  return <rect x={0} width={WIDTH - PAD.right + 6} y={top} height={bottom - top} rx={4} className="fill-background" />;
}

type Point = { id: number; time: number; value: number };

/** 上と下の血圧のあいだを塗る */
function PairBand({
  upper,
  lower,
  x,
  y,
}: {
  upper: Point[];
  lower: Point[];
  x: (time: number) => number;
  y: (value: number) => number;
}) {
  const at = ({ time, value }: Point) => `${x(time)},${y(value)}`;
  return <polygon points={[...upper.map(at), ...lower.toReversed().map(at)].join(" ")} className="fill-primary/12" />;
}

/** 期間の中の、日本時間の 0 時 */
function midnights(start: number, end: number) {
  if (end - start > DAYS_WITH_LINES * DAY) return [];
  const offset = 9 * 60 * 60 * 1000;
  const first = Math.ceil((start + offset) / DAY) * DAY - offset;
  return Array.from({ length: Math.max(0, Math.ceil((end - first) / DAY)) }, (_, index) => first + index * DAY);
}
