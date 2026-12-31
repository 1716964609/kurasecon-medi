import type { Order } from "@/fake/types";

/** 注射ラベルの番号。オーダーを直すと番号が変わり、前のラベルは使えなくなる（BR-121、BR-122） */
export function labelCode(order: Order) {
  const version = order.history.filter((entry) => entry.reason === "内容の変更").length + 1;
  return `R${order.id}-${version}`;
}

export type LabelCheck = "一致" | "期限切れ" | "不一致";

export function checkLabel(order: Order, scanned: string): LabelCheck {
  if (scanned === labelCode(order)) return "一致";
  return scanned.startsWith(`R${order.id}-`) ? "期限切れ" : "不一致";
}
