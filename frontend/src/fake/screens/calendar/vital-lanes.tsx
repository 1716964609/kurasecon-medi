import type { MeasurementItem, MeasurementRecord } from "@/fake/types";
import { judge } from "@/fake/screens/measurements/judge";
import { formatDateTime } from "@/lib/format";
import type { Slot } from "./build";

/** 上から順に並べる帯。単位の違うものは重ねない。血圧は最低と最高を棒で結ぶ */
export const VITAL_LANES = [
  { label: "体温", ids: ["temperature"], min: 35, max: 40 },
  { label: "血圧", ids: ["diastolic", "systolic"], min: 40, max: 180 },
  { label: "脈拍", ids: ["pulse"], min: 40, max: 120 },
] as const;

const LANE_HEIGHT = 52;
const PAD = 8;
const minutes = (at: string) => Date.parse(`${at.slice(0, 16)}:00Z`) / 60_000;

/** 体温、血圧、脈拍のグラフ。横の位置は表の列に合わせる（BR-239） */
export function VitalLanes({
  lanes,
  items,
  records,
  slots,
  isAdult,
  onSelect,
}: {
  lanes: (typeof VITAL_LANES)[number][];
  items: MeasurementItem[];
  /** 古い順 */
  records: MeasurementRecord[];
  slots: Slot[];
  isAdult: boolean;
  onSelect: (record: MeasurementRecord) => void;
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
        const laneItems = lane.ids.map((id) => items.find((item) => item.id === id)!);
        const [item] = laneItems;
        const points = records.flatMap((record) => {
          const values = lane.ids.map((id) => record.values[id]);
          return values.every(Boolean) ? [{ record, values }] : [];
        });
        const isBar = laneItems.length === 2;
        return (
          <g key={lane.label}>
            <line x1="0" x2="100%" y1={top} y2={top} className="stroke-border" />
            {!isBar && item.normalRange && isAdult && (
              <rect
                x="0"
                width="100%"
                y={y(item.normalRange[1])}
                height={y(item.normalRange[0]) - y(item.normalRange[1])}
                className="fill-done-soft"
                opacity={0.7}
              />
            )}
            {!isBar &&
              points
                .slice(1)
                .map((point, i) => (
                  <line
                    key={point.record.id}
                    x1={x(points[i].record.at)}
                    y1={y(Number(points[i].values[0]))}
                    x2={x(point.record.at)}
                    y2={y(Number(point.values[0]))}
                    className="stroke-primary"
                    strokeWidth={2}
                  />
                ))}
            {points.map(({ record, values }) => {
              const isAbnormal = laneItems.some((laneItem, i) => judge(laneItem, values[i], isAdult));
              const color = isAbnormal ? "problem" : "primary";
              const label = `${formatDateTime(record.at)}　${lane.label} ${values.toReversed().join("/")}${item.unit}`;
              return (
                <g key={record.id} className="cursor-pointer" onClick={() => onSelect(record)}>
                  <title>{label}</title>
                  {isBar ? (
                    <line
                      x1={x(record.at)}
                      x2={x(record.at)}
                      y1={y(Number(values[0]))}
                      y2={y(Number(values[1]))}
                      strokeWidth={7}
                      strokeLinecap="round"
                      className={color === "problem" ? "stroke-problem" : "stroke-primary"}
                    />
                  ) : (
                    <circle
                      cx={x(record.at)}
                      cy={y(Number(values[0]))}
                      r={4.5}
                      strokeWidth={2}
                      className={
                        color === "problem" ? "fill-problem stroke-background" : "fill-primary stroke-background"
                      }
                    />
                  )}
                  {/* 点より大きい範囲で押せるようにする */}
                  <line
                    x1={x(record.at)}
                    x2={x(record.at)}
                    y1={top + 2}
                    y2={top + LANE_HEIGHT - 2}
                    strokeWidth={22}
                    className="stroke-transparent"
                  />
                </g>
              );
            })}
          </g>
        );
      })}
    </svg>
  );
}
