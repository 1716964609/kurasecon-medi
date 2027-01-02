"use client";

import Link from "next/link";
import { plain } from "@/features/orders/order-summary";
import { parseRecord } from "@/features/records/record-content";
import { graphql } from "@/gql";
import type { RecordDocumentFragment, SinceLastQuery } from "@/gql/graphql";
import { addDays, formatShortDate, toLocal } from "@/lib/format";
import { useData } from "@/lib/query";
import { cn } from "@/lib/utils";

const SINCE_LAST = graphql(`
  query SinceLast($patientId: Long!, $from: Date!, $to: Date!) {
    labTestResults(patientId: $patientId, from: $from, to: $to) {
      name
      rows {
        labTest {
          id
          name
          unit
        }
        range {
          lowerLimit
          upperLimit
        }
        cells {
          testedOn
          result {
            value
            abnormalFlag
          }
        }
      }
    }
    measurementCategories {
      items {
        item {
          id
          name
          unit
        }
      }
    }
    measurements(patientId: $patientId, from: $from, to: $to) {
      record {
        recordedAt
      }
      values {
        measurementItemId
        value
        abnormalFlag
      }
    }
  }
`);

/** 一度に読めるのは 1 年分まで */
const DAYS = 364;
/** 線にするのに要る回数 */
const MIN_POINTS = 3;
/** 検査のほかに、いつも見る値。名前は標準の項目 */
const ALWAYS = [
  { name: "収縮期血圧", label: "上の血圧" },
  { name: "体重", label: "体重" },
];

type Point = { on: string; value: number; isAbnormal: boolean };
type Trend = {
  label: string;
  unit: string;
  points: Point[];
  lower: number | null;
  upper: number | null;
  view: "検査結果" | "グラフと表";
};

const useSinceLast = (patientId: number, on: string) =>
  useData(SINCE_LAST, { patientId, from: addDays(on, -DAYS), to: on }).data;

/**
 * この 1 年の動き。名前のすぐ下に、小さな線で出す（UC-027 の手順 2、UC-076）。
 * 検査は、基準を外れたことがあるものから、分類ごとに一つ選ぶ。今も外れているものと、大きく動いたものを先にする
 */
export function Trends({ patientId, on }: { patientId: number; on: string }) {
  const data = useSinceLast(patientId, on);
  const trends = data ? [...labTrends(data), ...measurementTrends(data)].slice(0, 4) : [];
  if (trends.length === 0) return null;
  return (
    <ul
      aria-label="この 1 年の動き"
      className="graph-paper mt-1 mr-8 grid w-fit max-w-[calc(100%-2rem)] flex-none auto-cols-[minmax(0,6.625rem)] grid-flow-col rounded-sm border border-rule/70 *:nth-4:hidden @[24rem]/past:*:nth-4:block"
    >
      {trends.map((trend) => (
        <TrendCell key={trend.label} trend={trend} patientId={patientId} />
      ))}
    </ul>
  );
}

function TrendCell({ trend, patientId }: { trend: Trend; patientId: number }) {
  const { label, unit, points, view } = trend;
  const first = points[0];
  const last = points[points.length - 1];
  const describe = ({ on, value }: Point) => `${value}${unit}（${formatShortDate(on)}）`;
  return (
    <li className="min-w-0">
      <Link
        href={`/patients/${patientId}/data?view=${encodeURIComponent(view)}`}
        title={`${label} ${describe(first)} → ${describe(last)}`}
        className="block px-2.5 pt-1.5 pb-1 outline-none hover:bg-secondary/70 focus-visible:ring-2 focus-visible:ring-ring"
      >
        <span className="block truncate text-xs text-muted-foreground">{label}</span>
        <span className="flex items-baseline gap-1 whitespace-nowrap">
          <span className="text-xs text-muted-foreground">{first.value} →</span>
          <span className={cn("text-lg leading-6 font-bold", last.isAbnormal && "text-problem")}>{last.value}</span>
        </span>
        <Sparkline {...trend} />
      </Link>
    </li>
  );
}

const WIDTH = 100;
const HEIGHT = 26;
const PAD = 4;

/** 正常の範囲に淡い緑を敷き、外れた点を赤にする（ui-guidelines.md の 6.1 と同じ） */
function Sparkline({ points, lower, upper }: Trend) {
  const values = points.map(({ value }) => value);
  const spread = Math.max(...values) - Math.min(...values) || 1;
  const min = Math.min(...values) - spread * 0.1;
  const max = Math.max(...values) + spread * 0.1;
  const start = Date.parse(points[0].on);
  const length = Date.parse(points[points.length - 1].on) - start || 1;
  const x = (on: string) => PAD + ((Date.parse(on) - start) / length) * (WIDTH - PAD * 2);
  const y = (value: number) => HEIGHT - PAD - ((value - min) / (max - min)) * (HEIGHT - PAD * 2);
  const top = upper === null ? 0 : Math.max(0, y(upper));
  const bottom = lower === null ? HEIGHT : Math.min(HEIGHT, y(lower));
  const last = points[points.length - 1];
  return (
    <svg viewBox={`0 0 ${WIDTH} ${HEIGHT}`} className="mt-0.5 h-6.5 w-full overflow-visible" aria-hidden>
      {(lower !== null || upper !== null) && bottom > top && (
        <rect x="0" width={WIDTH} y={top} height={bottom - top} className="fill-done-soft" />
      )}
      <polyline
        points={points.map(({ on, value }) => `${x(on)},${y(value)}`).join(" ")}
        className="fill-none stroke-primary stroke-[1.6] [stroke-linecap:round] [stroke-linejoin:round]"
        vectorEffect="non-scaling-stroke"
      />
      <circle
        cx={x(last.on)}
        cy={y(last.value)}
        r="2.6"
        className={last.isAbnormal ? "fill-problem-strong" : "fill-primary"}
      />
    </svg>
  );
}

const limit = (value: string | null | undefined) => (value ? Number(value) : null);

function labTrends({ labTestResults }: SinceLastQuery): Trend[] {
  return labTestResults.flatMap(({ rows }) => {
    const moved = rows
      .map(({ labTest, range, cells }) => ({
        label: shortName(labTest.name),
        unit: labTest.unit ?? "",
        lower: limit(range?.lowerLimit),
        upper: limit(range?.upperLimit),
        view: "検査結果" as const,
        points: toPoints(cells.flatMap(({ testedOn, result }) => (result ? [{ ...result, on: testedOn }] : []))),
      }))
      .filter(({ points }) => points.length >= MIN_POINTS && points.some(({ isAbnormal }) => isAbnormal))
      .sort((a, b) => Number(isStillOut(b)) - Number(isStillOut(a)) || changeOf(b) - changeOf(a));
    return moved.slice(0, 1);
  });
}

function measurementTrends({ measurementCategories, measurements }: SinceLastQuery): Trend[] {
  const items = measurementCategories.flatMap(({ items }) => items.map(({ item }) => item));
  return ALWAYS.flatMap(({ name, label }) => {
    const item = items.find((one) => one.name === name);
    const points = toPoints(
      measurements.flatMap(({ record, values }) =>
        values
          .filter(({ measurementItemId }) => measurementItemId === item?.id)
          .map((value) => ({ ...value, on: toLocal(record.recordedAt).slice(0, 10) })),
      ),
    );
    return item && points.length >= MIN_POINTS
      ? [{ label, unit: item.unit ?? "", lower: null, upper: null, view: "グラフと表", points }]
      : [];
  });
}

/** 古い順。同じ日に何度も測ったものは、最後の値にする。数字でない結果は除く */
function toPoints(results: { on: string; value: string; abnormalFlag: string | null }[]): Point[] {
  const byDay = new Map(
    results
      .filter(({ value }) => value !== "" && !Number.isNaN(Number(value)))
      .map(({ on, value, abnormalFlag }) => [
        on,
        { on, value: Number(plain(value)), isAbnormal: abnormalFlag !== null },
      ]),
  );
  return [...byDay.values()].sort((a, b) => a.on.localeCompare(b.on));
}

const isStillOut = ({ points }: Pick<Trend, "points">) => points[points.length - 1].isAbnormal;
/** 動いた大きさ。単位の違う検査を比べられるように、基準の幅の何倍かで表す */
const changeOf = ({ points, lower, upper }: Pick<Trend, "points" | "lower" | "upper">) =>
  Math.abs(points[points.length - 1].value - points[0].value) /
  ((upper ?? lower ?? 1) - (upper && lower ? lower : 0) || 1);
/** 例：HbA1c（NGSP）→ HbA1c、尿アルブミン／クレアチニン → 尿アルブミン */
const shortName = (name: string) => name.replace(/[（／].*$/, "");

/** 今日の頁の初めに挟む紙。前回立てた計画と、そのあとに出た結果（UC-027 の手順 2） */
export function LastPlan({ patientId, on, last }: { patientId: number; on: string; last?: RecordDocumentFragment }) {
  const data = useSinceLast(patientId, on);
  const lastDay = last && toLocal(last.performedAt).slice(0, 10);
  const plan = last && planOf(parseRecord(last.content).text);
  const results = data && newResults(data, lastDay);
  if (!plan && !results) return null;
  return (
    <section
      aria-label="前回から"
      className="relative rounded-sm bg-paper px-4 py-3 shadow-raised before:absolute before:-top-2 before:left-5 before:h-4 before:w-16 before:-rotate-2 before:bg-[#d9c8a0]/55"
    >
      <dl className="grid grid-cols-[max-content_1fr] gap-x-3.5 gap-y-1 leading-relaxed">
        {plan && lastDay && (
          <>
            <dt className="text-xs leading-6 text-muted-foreground">前回の計画</dt>
            <dd className="whitespace-pre-wrap">{plan}</dd>
          </>
        )}
        {results && (
          <>
            <dt className="text-xs leading-6 text-muted-foreground">新しい結果</dt>
            <dd>
              <Link
                href={`/patients/${patientId}/data?view=${encodeURIComponent("検査結果")}`}
                className="text-info underline-offset-2 outline-none hover:underline focus-visible:ring-2 focus-visible:ring-ring"
              >
                検体検査 {results.count} 項目
              </Link>
              {results.out.length === 0 ? (
                "　すべて基準の中"
              ) : (
                <>
                  　基準の外は <span className="font-bold">{results.out.join("、")}</span>
                </>
              )}
            </dd>
          </>
        )}
      </dl>
    </section>
  );
}

/** SOAP で書かれた記録の P。ほかの書き方なら出さない */
const planOf = (text: string) => /(?:^|\n)\s*P\s*[:：]\s*([\s\S]*?)(?=\n\s*[SOA]\s*[:：]|$)/.exec(text)?.[1].trim();

/** 前回の診察よりあとに検査して、結果の出たもの。初めての診察では出さない */
function newResults({ labTestResults }: SinceLastQuery, after: string | undefined) {
  const found = labTestResults.flatMap(({ rows }) =>
    rows.flatMap(({ labTest, cells }) => {
      const newest = cells
        .filter(({ testedOn, result }) => result && after !== undefined && testedOn > after)
        .sort((a, b) => b.testedOn.localeCompare(a.testedOn))[0]?.result;
      return newest ? [{ name: shortName(labTest.name), ...newest }] : [];
    }),
  );
  if (found.length === 0) return null;
  const out = found.filter(({ abnormalFlag }) => abnormalFlag !== null);
  return { count: found.length, out: out.map(({ name, value }) => `${name} ${plain(value)}`) };
}
