import type { Slot } from "./build";

/** 右側に出すもの */
export type Selection =
  | { kind: "日"; date: string }
  | { kind: "オーダー"; orderId: string }
  | { kind: "投与"; taskId: string }
  | { kind: "数値"; category: string; slot: Slot }
  | { kind: "結果"; orderId: string }
  | { kind: "記録"; type: string; slot: Slot };

export const isSame = (a: Selection, b: Selection) => JSON.stringify(a) === JSON.stringify(b);
