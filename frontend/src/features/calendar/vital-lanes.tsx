import { formatDateTime, toLocal } from "@/lib/format";
import type { Slot } from "./build";
import type { CalendarMeasurement } from "./patient-calendar";

/** 上から順に並べる帯。名前はバイタルサインの標準の項目。血圧は最低と最高を棒で結ぶ */
const VITAL_LANES = [
  { label: "体温", items: ["体温"], min: 35, max: 40 },
  { label: "血圧", items: ["拡張期血圧", "収縮期血圧"], min: 40, max: 180 },
  { label: "脈拍", items: ["脈拍"], min: 40, max: 120 },
];

export type VitalLane = (typeof VITAL_LANES)[number] & {
  unit: string;
  range: CalendarMeasurement["normalRange"];
  /** 古い順。血圧は、最低と最高の順に二つの値を持つ */
  points: { recordId: number; at: string; values: number[]; isAbnormal: boolean }[];
};

/** 値のある帯だけを返す。同じときに測った値を組にする */
export function lanesOf(measurements: CalendarMeasurement[]): VitalLane[] {
  return VITAL_LANES.flatMap((lane) => {
    const found = lane.items.flatMap((name) => measurements.find(({ item }) => item.name === name) ?? []);
    if (found.length < lane.items.length) return [];
    const [first] = found;
    const points = first.values.flatMap(({ measurementRecordId: recordId, recordedAt }) => {
      const pair = found.flatMap(({ values }) => values.find((v) => v.measurementRecordId === recordId) ?? []);
      const values = pair.map(({ value }) => Number(value));
      return values.length === found.length && values.every((value) => !Number.isNaN(value))
        ? [{ recordId, at: toLocal(recordedAt), values, isAbnormal: pair.some(({ abnormalFlag }) => abnormalFlag) }]
        : [];
    });
    const range = found.length === 1 ? first.normalRange : null;
    return points.length > 0 ? [{ ...lane, unit: first.item.unit ?? "", range, points }] : [];
  });
}

const LANE_HEIGHT = 52;
const PAD = 8;
const minutes = (at: string) => Date.parse(`${at.slice(0, 16)}:00Z`) / 60_000;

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
  const start = minutes(slots[0].from);
  const length = minutes(slots[slots.length - 1].to) - start;
  const x = (at: string) => `${((minutes(at) - start) / length) * 100}%`;

  return (
    <svg
      width="100%"
      height={LANE_HEIGHT * lanes.length}
      role="img"
      aria-label="体温、血圧、脈拍の推移。値は下の表と同じ"
      className="block"
    >
      {lanes.map((lane, index) => {
        const top = index * LANE_HEIGHT;
        const y = (value: number) => {
          const ratio = (Math.min(Math.max(value, lane.min), lane.max) - lane.min) / (lane.max - lane.min);
          return top + LANE_HEIGHT - PAD - ratio * (LANE_HEIGHT - PAD * 2);
        };
        const isBar = lane.items.length === 2;
        const upper = y(Number(lane.range?.upperLimit ?? lane.max));
        const lower = y(Number(lane.range?.lowerLimit ?? lane.min));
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
                    y1={y(lane.points[i].values[0])}
                    x2={x(point.at)}
                    y2={y(point.values[0])}
                    className="stroke-primary"
                    strokeWidth={2}
                  />
                ))}
            {lane.points.map(({ recordId, at, values, isAbnormal }) => (
              <g key={recordId} className="cursor-pointer" onClick={() => onSelect(at)}>
                <title>{`${formatDateTime(at)}　${lane.label} ${values.toReversed().join("/")}${lane.unit}`}</title>
                {isBar ? (
                  <line
                    x1={x(at)}
                    x2={x(at)}
                    y1={y(values[0])}
                    y2={y(values[1])}
                    strokeWidth={7}
                    strokeLinecap="round"
                    className={isAbnormal ? "stroke-problem" : "stroke-primary"}
                  />
                ) : (
                  <circle
                    cx={x(at)}
                    cy={y(values[0])}
                    r={4.5}
                    strokeWidth={2}
                    className={isAbnormal ? "fill-problem stroke-background" : "fill-primary stroke-background"}
                  />
                )}
                {/* 点より大きい範囲で押せるようにする */}
                <line
                  x1={x(at)}
                  x2={x(at)}
                  y1={top + 2}
                  y2={top + LANE_HEIGHT - 2}
                  strokeWidth={22}
                  className="stroke-transparent"
                />
              </g>
            ))}
          </g>
        );
      })}
    </svg>
  );
}
