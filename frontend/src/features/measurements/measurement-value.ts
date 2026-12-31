import type { SheetItem } from "./measurement-sheet";

type Item = Pick<SheetItem["item"], "inputType" | "unit">;

/** 画面に出す値。複数選択は改行でつながって届く */
export const formatValue = ({ inputType, unit }: Item, value: string) =>
  inputType === "合計" && !unit ? `${value}点` : value.replaceAll("\n", "、");

export type Range = { lowerLimit: string | null; upperLimit: string | null } | null;

/** 測定器の表示の範囲を外れたときの文字（BR-251） */
export const OUT_OF_RANGE = { Hi: "H", Lo: "L" } as const;

/** 入力している間に見せる判定。保存するときは、バックエンドが決める（BR-066、BR-236） */
export function judge(value: string, range: Range): "H" | "L" | null {
  if (value in OUT_OF_RANGE) return OUT_OF_RANGE[value as keyof typeof OUT_OF_RANGE];
  if (!range || !value || Number.isNaN(Number(value))) return null;
  if (range.upperLimit !== null && Number(value) > Number(range.upperLimit)) return "H";
  if (range.lowerLimit !== null && Number(value) < Number(range.lowerLimit)) return "L";
  return null;
}

export function aggregate(method: NonNullable<SheetItem["item"]["aggregateMethod"]>, scores: number[]): number {
  const sum = scores.reduce((total, score) => total + score, 0);
  switch (method) {
    case "合計":
      return sum;
    case "平均":
      return sum / scores.length;
    case "最大":
      return Math.max(...scores);
    case "最小":
      return Math.min(...scores);
  }
}
