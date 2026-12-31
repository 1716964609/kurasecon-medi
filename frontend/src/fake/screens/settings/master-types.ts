import type { FormField, FormValues } from "@/components/form-dialog";
import type { FakeData } from "@/fake/data";
import type { MasterRow } from "@/fake/types";

export type MasterColumn = {
  header: string;
  width: string;
  align?: "right";
  wrap?: boolean;
  cell: (values: FormValues) => React.ReactNode;
};

/** 一つのマスターの決まり。表と入力は、どのマスターでも同じ部品で作る */
export type Master = {
  /** 画面での名前。保存する場所の名前も兼ねる */
  key: string;
  note?: string;
  fields: (data: FakeData) => FormField[];
  nameHeader?: string;
  nameOf: (values: FormValues) => string;
  columns: MasterColumn[];
  /** 初めの内容。ほかの画面で使っているデータがあれば、そこから作る */
  load: (data: FakeData) => MasterRow[];
  /** 変えた内容を、ほかの画面で使うデータに移す */
  apply?: (rows: MasterRow[], data: FakeData) => Partial<FakeData>;
  validate?: (values: FormValues, others: FormValues[]) => Record<string, string | undefined>;
  /** 作ったあとは変えられない項目 */
  lockedFields?: string[];
  /** 直すことも消すこともできない行。理由を返す */
  protect?: (row: MasterRow, data: FakeData) => string | undefined;
  /** 有効期間を持たない */
  hasNoPeriod?: boolean;
  /** 同じものの新しい期間を登録したら、前のものを前日で終わらせる（UC-006 の手順 6） */
  supersedes?: (next: FormValues, current: FormValues) => boolean;
  /** CSV でまとめて登録できる */
  canImport?: boolean;
};

export const isActiveOn = (values: FormValues, today: string) =>
  (!values.startDate || values.startDate <= today) && (!values.endDate || values.endDate >= today);
