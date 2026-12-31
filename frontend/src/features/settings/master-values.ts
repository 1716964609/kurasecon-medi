import { YES } from "@/components/form-dialog";

// マスターの入力欄の値と、バックエンドに渡す値を行き来させる

export const flag = (value: boolean) => (value ? YES : "");
export const isYes = (value: string | undefined) => value === YES;
export const textOrNull = (value: string | undefined) => value || null;
export const numberOrNull = (value: string | undefined) => (value ? Number(value) : null);
/** 小数は文字で届く。余分な 0 を除いて欄に入れる */
export const decimalText = (value: string | null) => (value === null ? "" : String(Number(value)));
export const numberText = (value: number | null) => (value === null ? "" : String(value));
/** 一覧で、はいのときだけ印を付ける */
export const mark = (value: boolean) => (value ? "はい" : "―");
