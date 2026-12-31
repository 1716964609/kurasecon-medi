import type { Slot } from "./build";

/** 右側に出すもの */
export type Selection =
  | { kind: "日"; date: string }
  | { kind: "オーダー"; orderId: number }
  | { kind: "投与"; taskId: number }
  | { kind: "数値"; category: string; slot: Slot }
  | { kind: "結果"; orderId: number }
  | { kind: "記録"; type: string; slot: Slot };

export const isSame = (a: Selection, b: Selection) => JSON.stringify(a) === JSON.stringify(b);
