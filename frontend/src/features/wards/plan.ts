import { graphql } from "@/gql";
import type { WardPlanItemInput, WardPlanQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";
import type { WardRoom } from "./room-list";

const WARD_PLAN = graphql(`
  query WardPlan($wardId: Long!, $on: Date!) {
    wardPlan(wardId: $wardId, on: $on) {
      columns
      rows
      version
      items {
        kind
        roomId
        label
        x
        y
        width
        height
      }
    }
  }
`);

/** 病院が作った配置図。作っていない病棟では空になる */
export const useWardPlan = (wardId: number | null, on: string) =>
  useData(WARD_PLAN, { wardId: wardId ?? 0, on }, { enabled: wardId !== null });

export type WardPlan = NonNullable<WardPlanQuery["wardPlan"]>;
export type Plan = { columns: number; rows: number; items: PlanItem[] };
export type PlanItem = {
  /** 画面の中で見分けるための印 */
  key: string;
  kind: WardPlanItemInput["kind"];
  roomId: number | null;
  label: string | null;
  x: number;
  y: number;
  width: number;
  height: number;
};

export const MIN_SIDE = 4;
export const MAX_SIDE = 40;
export const MAX_LABEL = 20;

export const toPlan = ({ columns, rows, items }: WardPlan): Plan => ({
  columns,
  rows,
  items: items.map((item, index) => ({ ...item, key: item.roomId ? roomKey(item.roomId) : `saved-${index}` })),
});

export const roomKey = (roomId: number) => `room-${roomId}`;

/** 病床 1 つは横 2、縦 2 の升目。病室の名前に 1 段使う */
const bedRows = (bedCount: number) => (bedCount > 1 ? 2 : 1);
export const roomSize = (bedCount: number) => ({
  width: Math.ceil(bedCount / bedRows(bedCount)) * 2,
  height: bedRows(bedCount) * 2 + 1,
});

const CORRIDOR = 3;

/** 病院がまだ作っていないときの並び。番号の順に、廊下をはさんで二列に置く */
export function autoPlan(rooms: WardRoom[]): Plan {
  const sized = rooms.map(({ status: { room } }) => ({ room, ...roomSize(room.bedCount) }));
  const half = Math.ceil(sized.length / 2);
  const upper = sized.slice(0, half);
  const lower = sized.slice(half);
  const widthOf = (some: typeof sized) => some.reduce((sum, { width }) => sum + width, 0);
  const columns = Math.min(MAX_SIDE, Math.max(MIN_SIDE, widthOf(upper), widthOf(lower)));
  const upperHeight = Math.max(0, ...upper.map(({ height }) => height));
  const place = (some: typeof sized, yOf: (height: number) => number): PlanItem[] => {
    let x = 0;
    return some.map(({ room, width, height }) => {
      const item = { key: roomKey(room.id), kind: "病室" as const, roomId: room.id, label: null };
      x += width;
      return { ...item, x: x - width, y: yOf(height), width, height };
    });
  };
  const stationWidth = Math.min(4, columns);
  return {
    columns,
    rows: Math.min(MAX_SIDE, upperHeight + CORRIDOR + Math.max(0, ...lower.map(({ height }) => height))),
    items: [
      ...place(upper, (height) => upperHeight - height),
      {
        key: "station",
        kind: "ナースステーション",
        roomId: null,
        label: null,
        x: Math.floor((columns - stationWidth) / 2),
        y: upperHeight + 1,
        width: stationWidth,
        height: 1,
      },
      ...place(lower, () => upperHeight + CORRIDOR),
    ],
  };
}

const overlaps = (a: PlanItem, b: PlanItem) =>
  a.x < b.x + b.width && b.x < a.x + a.width && a.y < b.y + b.height && b.y < a.y + a.height;

/** 保存できない理由と、赤く示すもの */
export function problemsOf({ columns, rows, items }: Plan, nameOf: (item: PlanItem) => string) {
  const messages: string[] = [];
  const keys = new Set<string>();
  items.forEach((item, index) => {
    if (item.x < 0 || item.y < 0 || item.x + item.width > columns || item.y + item.height > rows) {
      messages.push(`${nameOf(item)} が、方眼からはみ出しています`);
      keys.add(item.key);
    }
    for (const other of items.slice(index + 1)) {
      if (!overlaps(item, other)) continue;
      messages.push(`${nameOf(item)} と ${nameOf(other)} が重なっています`);
      keys.add(item.key).add(other.key);
    }
    if (item.kind === "その他" && !item.label?.trim()) {
      messages.push("名前のない場所があります");
      keys.add(item.key);
    }
  });
  return { messages, keys };
}

/** 新しく置くものの場所。左上から、空いているところを探す。なければ左上に置く */
export function freeSpot({ columns, rows, items }: Plan, size: { width: number; height: number }) {
  for (let y = 0; y + size.height <= rows; y++) {
    for (let x = 0; x + size.width <= columns; x++) {
      const spot = { key: "", kind: "その他" as const, roomId: null, label: null, x, y, ...size };
      if (!items.some((item) => overlaps(item, spot))) return { x, y };
    }
  }
  return { x: 0, y: 0 };
}

/**
 * 廊下。何も置いていない升目のうち、左右か上下を、物か廊下にはさまれたところ。
 * 建物の外まで塗らないように、はさまれていない升目は除く。横に続くものは一つにまとめる
 */
export function corridorsOf({ columns, rows, items }: Plan) {
  const isFilled = (x: number, y: number) =>
    items.some((item) => x >= item.x && x < item.x + item.width && y >= item.y && y < item.y + item.height);
  const taken = Array.from({ length: rows }, (_, y) => Array.from({ length: columns }, (_, x) => isFilled(x, y)));
  // 見つけた廊下も物とみなして、増えなくなるまで探す
  const inside = taken.map((row) => [...row]);
  const isBetween = (x: number, y: number) =>
    (inside[y].slice(0, x).includes(true) && inside[y].slice(x + 1).includes(true)) ||
    (inside.slice(0, y).some((row) => row[x]) && inside.slice(y + 1).some((row) => row[x]));
  for (let isGrowing = true; isGrowing;) {
    isGrowing = false;
    inside.forEach((row, y) =>
      row.forEach((isIn, x) => {
        if (isIn || !isBetween(x, y)) return;
        row[x] = true;
        isGrowing = true;
      }),
    );
  }
  return inside.flatMap((row, y) => {
    const runs: { x: number; y: number; width: number }[] = [];
    row.forEach((isIn, x) => {
      if (!isIn || taken[y][x]) return;
      const last = runs[runs.length - 1];
      if (last && last.x + last.width === x) last.width++;
      else runs.push({ x, y, width: 1 });
    });
    return runs;
  });
}
