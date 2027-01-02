"use client";

import { formatValue } from "@/features/measurements/measurement-value";
import { formatDateTime, toLocal } from "@/lib/format";
import { useWidth } from "@/lib/use-width";
import { cn } from "@/lib/utils";
import type { Slot } from "./build";
import type { CalendarMeasurement } from "./patient-calendar";

/**
 * 上から順に並べる帯。名前はバイタルサインの標準の項目。血圧は最低と最高を棒で結ぶ。
 * 縦の幅は、正常範囲と測った値に合わせる。動きが小さくても見えるように広げるが、span より狭い幅にはしない
 */
const VITAL_LANES = [
  { label: "体温", items: ["体温"], min: 35, max: 41, span: 1.5, height: 64 },
  { label: "血圧", items: ["拡張期血圧", "収縮期血圧"], min: 30, max: 220, span: 50, height: 80 },
  { label: "脈拍", items: ["脈拍"], min: 30, max: 160, span: 30, height: 64 },
];

type VitalPoint = {
  recordId: number;
  at: string;
  /** 血圧は、最低と最高の順に二つ */
  values: { value: number; text: string; isAbnormal: boolean }[];
};

export type VitalLane = (typeof VITAL_LANES)[number] & {
  unit: string;
  range: CalendarMeasurement["normalRange"];
  /** 古い順 */
  points: VitalPoint[];
};

/** 値のある帯だけを返す。同じときに測った値を組にする */
export function lanesOf(measurements: CalendarMeasurement[]): VitalLane[] {
  return VITAL_LANES.flatMap((lane) => {
    const found = lane.items.flatMap((name) => measurements.find(({ item }) => item.name === name) ?? []);
    if (found.length < lane.items.length) return [];
    const [first] = found;
    const points = first.values.flatMap(({ measurementRecordId: recordId, recordedAt }) => {
      const values = found.flatMap(({ item, values }) => {
        const measured = values.find((v) => v.measurementRecordId === recordId);
        const value = Number(measured?.value);
        return measured && !Number.isNaN(value)
          ? [{ value, text: formatValue(item, measured.value), isAbnormal: !!measured.abnormalFlag }]
          : [];
      });
      return values.length === found.length ? [{ recordId, at: toLocal(recordedAt), values }] : [];
    });
    const range = found.length === 1 ? first.normalRange : null;
    return points.length > 0 ? [{ ...lane, unit: first.item.unit ?? "", range, points }] : [];
  });
}

/** 値の文字と、点や棒の端が、帯からはみ出さないための余白 */
const PAD = { top: 22, bottom: 10 };
const BAR_PAD = { top: 12, bottom: 14 };
/** 値の文字が占める幅（px） */
const TEXT_WIDTH = 27;
const minutes = (at: string) => Date.parse(`${at.slice(0, 16)}:00Z`) / 60_000;
const hasAbnormal = ({ values }: VitalPoint) => values.some((value) => value.isAbnormal);

/** 帯の上の端と下の端の値 */
function limitsOf({ points, range, min, max, span }: VitalLane) {
  const values = points.flatMap((point) => point.values.map(({ value }) => value));
  if (range?.lowerLimit) values.push(Number(range.lowerLimit));
  if (range?.upperLimit) values.push(Number(range.upperLimit));
  const [low, high] = [Math.min(...values), Math.max(...values)];
  const margin = Math.max(span - (high - low), (high - low) * 0.2) / 2;
  return [Math.max(low - margin, min), Math.min(high + margin, max)];
}

/** side は、値を書く場所。0 は点の真上、1 は棒の右、-1 は棒の左 */
type Label = { point: VitalPoint; side: number; from: number; to: number };

/**
 * 値を書く点と場所。込み合うときは、異常の値、新しい値の順に残す。書かない値も、点を選べば出る。
 * 血圧は棒の右に書く。左に書くのは、右の端と、右が空いていない異常の値だけにする
 */
function labelsOf(points: VitalPoint[], isBar: boolean, positionOf: (at: string) => number, width: number): Label[] {
  const kept: Label[] = [];
  const positions = points.map(({ at }) => positionOf(at));
  const isFree = ({ from, to }: Label) => kept.every((other) => other.to <= from || other.from >= to);
  const isClear = ({ from, to }: Label) => !isBar || positions.every((other) => other <= from || other >= to);
  const ordered = points.toSorted(
    (a, b) => Number(hasAbnormal(b)) - Number(hasAbnormal(a)) || b.at.localeCompare(a.at),
  );
  for (const point of ordered) {
    const own = positionOf(point.at);
    const sides = !isBar ? [0] : own + TEXT_WIDTH > width ? [-1] : hasAbnormal(point) ? [1, -1] : [1];
    const places = sides
      .map((side) => ({
        point,
        side,
        from: own + ((side - 1) / 2) * TEXT_WIDTH,
        to: own + ((side + 1) / 2) * TEXT_WIDTH,
      }))
      .filter(isFree);
    const place = places.find(isClear) ?? (hasAbnormal(point) ? places.at(0) : undefined);
    if (place) kept.push(place);
  }
  return kept;
}

/** 体温、血圧、脈拍のグラフ。横の位置は表の列に合わせる（BR-239） */
export function VitalLanes({
  lanes,
  slots,
  onSelect,
}: {
  lanes: VitalLane[];
  slots: Slot[];
  onSelect: (at: string) => void;
}) {
  const [ref, width] = useWidth();
  const start = minutes(slots[0].from);
  const length = minutes(slots[slots.length - 1].to) - start;
  const ratio = (at: string) => (minutes(at) - start) / length;
  const x = (at: string) => `${ratio(at) * 100}%`;

  return (
    <svg
      ref={ref}
      width="100%"
      height={lanes.reduce((sum, { height }) => sum + height, 0)}
      role="img"
      aria-label="体温、血圧、脈拍の推移。値は下の表と同じ"
      className="block overflow-visible"
    >
      {lanes.map((lane, index) => {
        const top = lanes.slice(0, index).reduce((sum, { height }) => sum + height, 0);
        const isBar = lane.items.length === 2;
        const pad = isBar ? BAR_PAD : PAD;
        const [low, high] = limitsOf(lane);
        const y = (value: number) => {
          const position = (Math.min(Math.max(value, low), high) - low) / (high - low);
          return top + lane.height - pad.bottom - position * (lane.height - pad.top - pad.bottom);
        };
        const upper = y(Number(lane.range?.upperLimit ?? high));
        const lower = y(Number(lane.range?.lowerLimit ?? low));
        // 幅を測るまでは、重なるかどうかが分からないので書かない
        const labels = width > 0 ? labelsOf(lane.points, isBar, (at) => ratio(at) * width, width) : [];
        return (
          <g key={lane.label}>
            <line x1="0" x2="100%" y1={top} y2={top} className="stroke-border" />
            {lane.range && (
              <rect x="0" width="100%" y={upper} height={lower - upper} className="fill-done-soft" opacity={0.7} />
            )}
            {!isBar &&
              lane.points
                .slice(1)
                .map((point, i) => (
                  <line
                    key={point.recordId}
                    x1={x(lane.points[i].at)}
                    y1={y(lane.points[i].values[0].value)}
                    x2={x(point.at)}
                    y2={y(point.values[0].value)}
                    className="stroke-primary"
                    strokeWidth={2}
                  />
                ))}
            {lane.points.map((point) => {
              const { recordId, at, values } = point;
              const [first, second] = values;
              return (
                <g key={recordId} className="cursor-pointer" onClick={() => onSelect(at)}>
                  <title>
                    {`${formatDateTime(at)}　${lane.label} ${values
                      .map(({ text }) => text)
                      .toReversed()
                      .join("/")}${lane.unit}`}
                  </title>
                  {isBar ? (
                    <line
                      x1={x(at)}
                      x2={x(at)}
                      y1={y(first.value)}
                      y2={y(second.value)}
                      strokeWidth={5}
                      strokeLinecap="round"
                      className={hasAbnormal(point) ? "stroke-problem" : "stroke-primary"}
                    />
                  ) : (
                    <circle
                      cx={x(at)}
                      cy={y(first.value)}
                      r={4.5}
                      strokeWidth={2}
                      className={cn("stroke-background", hasAbnormal(point) ? "fill-problem" : "fill-primary")}
                    />
                  )}
                  {/* 点より大きい範囲で押せるようにする */}
                  <line
                    x1={x(at)}
                    x2={x(at)}
                    y1={top + 2}
                    y2={top + lane.height - 2}
                    strokeWidth={22}
                    className="stroke-transparent"
                  />
                </g>
              );
            })}
            {labels.flatMap(({ point: { recordId, at, values }, side }) =>
              values.map(({ value, text, isAbnormal }, i) => (
                <text
                  key={`${recordId}-${i}`}
                  x={x(at)}
                  y={y(value)}
                  dx={side * 5}
                  dy={isBar ? (i === 0 ? 9 : 1) : -9}
                  textAnchor={side === 0 ? "middle" : side > 0 ? "start" : "end"}
                  className={cn(
                    "pointer-events-none text-[0.6875rem] tabular-nums",
                    isAbnormal
                      ? "fill-problem stroke-background stroke-3 font-bold [paint-order:stroke]"
                      : "fill-foreground",
                  )}
                >
                  {text}
                </text>
              )),
            )}
          </g>
        );
      })}
    </svg>
  );
}
