import type { Accident, AccidentCertificate, PaymentMethod, Statement } from "./types";

// 色の使い分けは ui-guidelines.md の 2.2。まだ決まっていないものだけを琥珀にする。

export const METHOD_VARIANT: Record<PaymentMethod, "pending" | "accent" | "secondary"> = {
  確認中: "pending",
  一括対応: "accent",
  窓口で全額: "secondary",
  健康保険: "secondary",
  労災: "secondary",
};

export const ACCIDENT_VARIANT: Record<Accident["status"], "default" | "done"> = {
  治療中: "default",
  治癒: "done",
  症状固定: "done",
  転医: "done",
  中止: "done",
  死亡: "done",
};

export const CERTIFICATE_VARIANT: Record<AccidentCertificate["status"], "pending" | "done" | "outline"> = {
  下書き: "pending",
  確定: "done",
  差し替え済: "outline",
};

export const STATEMENT_VARIANT: Record<
  Statement["status"] | "作成中",
  "accent" | "secondary" | "pending" | "done" | "outline"
> = {
  作成中: "pending",
  確定: "accent",
  送付済: "secondary",
  交付済: "done",
  一部入金: "pending",
  入金済: "done",
  取消済: "outline",
};

/** 入金の遅れ。2 か月を超えると赤にする（BR-343） */
export const DELAY_TONE = { 黄: "pending", 赤: "problem" } as const;
