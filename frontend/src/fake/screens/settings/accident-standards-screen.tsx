"use client";

import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Section } from "@/components/section";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  STANDARD_METHODS,
  STATEMENT_COLUMNS,
  type AccidentFeeItem,
  type ColumnException,
  type LiabilityStandard,
  type StatementColumn,
} from "@/features/accidents/types";
import { CALCULATION_EXAMPLES, SAMPLE_COLUMN_NAMES, standardOn, statementTotals } from "@/fake/accident-costs";
import { nextId, useFakeStore } from "@/fake/store";
import { addDays, formatShortDate } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { MasterSection } from "./master-section";
import type { Master } from "./master-types";
import { SettingsLayout } from "./settings-layout";
import { useCanEditMasters } from "./use-master";

const YES = "はい";
const REPLACED = [
  { value: "A000", label: "A000 初診料" },
  { value: "A001", label: "A001 再診料" },
  { value: "食事", label: "入院時食事療養費" },
];

const isForLiability = (v: FormValues) => !!v.appliesTo && v.appliesTo !== "労災";
const amountLabel = (v: FormValues) =>
  `${v.valueType === "金額" ? formatYen(Number(v.value)) : `${formatNumber(Number(v.value))}点`}${v.isUpperLimit ? "まで" : ""}`;

/** 労災と自賠責だけの項目（UC-078）。値を変えるときは、複製して新しい期間を作る */
const FEE_ITEM_MASTER: Master = {
  key: "労災と自賠責だけの項目",
  note: "健康保険の点数表にない金額と点数。金額には 1 点の単価を掛けません",
  fields: () => [
    { name: "name", label: "名称", required: true },
    { name: "valueType", label: "値の種類", type: "select", options: ["金額", "点数"], required: true, width: "third" },
    { name: "value", label: "値", type: "number", required: true, width: "third" },
    { name: "isUpperLimit", label: "この値を上限とする", type: "check", width: "third" },
    {
      name: "appliesTo",
      label: "使う制度",
      type: "select",
      options: ["両方", "労災", "自賠責"],
      required: true,
      width: "third",
    },
    { name: "code", label: "診療識別", required: true, width: "third" },
    { name: "maxDays", label: "日数の上限", type: "number", unit: "日", width: "third" },
    {
      name: "column",
      label: "自賠責の明細書の欄",
      type: "select",
      options: STATEMENT_COLUMNS,
      required: true,
      width: "half",
      when: isForLiability,
    },
    { name: "usesRate", label: "加算率を掛ける", type: "check", width: "half", when: isForLiability },
    { name: "replaces", label: "代わりに算定する、健康保険の項目", type: "select", options: REPLACED, width: "half" },
    { name: "basis", label: "根拠", required: true, width: "half" },
  ],
  nameOf: (v) => v.name,
  columns: [
    { header: "値", width: "w-32", align: "right", cell: amountLabel },
    { header: "使う制度", width: "w-20", cell: (v) => v.appliesTo },
    { header: "欄", width: "w-20", cell: (v) => v.column || "―" },
    { header: "加算率", width: "w-20", cell: (v) => (v.usesRate ? "掛ける" : "―") },
  ],
  load: (data) =>
    data.accidentFeeItems.map(({ id, ...item }) => ({
      id,
      values: Object.fromEntries(
        Object.entries(item).map(([key, value]) => [key, value === true ? YES : value ? String(value) : ""]),
      ),
    })),
  apply: (rows) => ({
    accidentFeeItems: rows.map(({ id, values: v }): AccidentFeeItem => ({
      id,
      name: v.name,
      appliesTo: v.appliesTo as AccidentFeeItem["appliesTo"],
      valueType: v.valueType as AccidentFeeItem["valueType"],
      value: Number(v.value),
      isUpperLimit: v.isUpperLimit === YES,
      column: (v.column || undefined) as StatementColumn | undefined,
      usesRate: v.usesRate === YES,
      code: v.code,
      replaces: v.replaces || undefined,
      maxDays: v.maxDays ? Number(v.maxDays) : undefined,
      basis: v.basis,
      startDate: v.startDate,
      endDate: v.endDate || undefined,
    })),
  }),
  validate: (v, others) => ({
    name: others.some(
      (o) =>
        o.name === v.name &&
        (!o.endDate || o.endDate >= v.startDate) &&
        (!v.endDate || o.startDate <= v.endDate) &&
        o.startDate >= v.startDate,
    )
      ? "同じ項目の、もっと新しい期間があります。"
      : undefined,
  }),
  supersedes: (next, current) => next.name === current.name,
  lockedFields: ["name", "valueType", "value"],
};

/** 明細書の欄の例外（UC-079 の手順 5） */
const EXCEPTION_MASTER: Master = {
  key: "明細書の欄の例外",
  note: "初期値は、薬が「薬剤等」、ほかの点数が「技術」。違う項目だけを登録します",
  hasNoPeriod: true,
  fields: () => [
    { name: "name", label: "診療行為", type: "select", options: SAMPLE_COLUMN_NAMES, required: true, width: "half" },
    { name: "column", label: "欄", type: "select", options: ["技術", "薬剤等"], required: true, width: "half" },
    { name: "note", label: "根拠となる取り決め" },
  ],
  nameOf: (v) => v.name,
  columns: [
    { header: "欄", width: "w-32", cell: (v) => v.column },
    { header: "根拠", width: "w-2/5", wrap: true, cell: (v) => v.note || "―" },
  ],
  load: (data) =>
    data.columnExceptions.map(({ id, name, column, note }) => ({ id, values: { name, column, note: note ?? "" } })),
  apply: (rows) => ({
    columnExceptions: rows.map(({ id, values: v }): ColumnException => ({
      id,
      name: v.name,
      column: v.column as StatementColumn,
      note: v.note,
    })),
  }),
  validate: (v, others) => ({
    name: others.some((o) => o.name === v.name) ? "この診療行為は、登録済みです。" : undefined,
  }),
};

const VIEWS = ["自院の計算基準", FEE_ITEM_MASTER.key, EXCEPTION_MASTER.key];

/** S43 労災と自賠責の基準（UC-078、UC-079） */
export function AccidentStandardsScreen() {
  const [view, setView] = useState(VIEWS[0]);
  return (
    <SettingsLayout current="労災と自賠責の基準">
      <div className="mb-5">
        <Chips label="設定の種類" options={VIEWS} value={view} onChange={setView} />
      </div>
      {view === FEE_ITEM_MASTER.key ? (
        <MasterSection key={view} master={FEE_ITEM_MASTER} />
      ) : view === EXCEPTION_MASTER.key ? (
        <MasterSection key={view} master={EXCEPTION_MASTER} />
      ) : (
        <StandardSection />
      )}
    </SettingsLayout>
  );
}

function StandardSection() {
  const { data, update } = useFakeStore();
  const canEdit = useCanEditMasters();
  const [isEditing, setIsEditing] = useState(false);
  const today = data.now.slice(0, 10);
  const current = standardOn(data, today);
  /** 非課税の医療機関では 11 円 50 銭（BR-307） */
  const publicPrice = data.institution.isTaxExempt ? 11.5 : 12;
  const documents = data.nonInsuredServices.filter((s) => s.category === "文書").map((s) => s.name);
  const feeOf = (name: string) => formatYen(data.nonInsuredServices.find((s) => s.name === name)?.amount ?? 0);

  function save(v: FormValues) {
    const isPublic = v.method === "自賠責の基準";
    update((d) => ({
      // 前の基準は、前日で終える（UC-079 の A3）
      liabilityStandards: [
        ...d.liabilityStandards.map((s) =>
          !s.endDate || s.endDate >= v.startDate ? { ...s, endDate: addDays(v.startDate, -1) } : s,
        ),
        {
          id: nextId(d.liabilityStandards),
          method: v.method as LiabilityStandard["method"],
          technicalPrice: isPublic ? publicPrice : Number(v.technicalPrice),
          medicinePrice: isPublic ? publicPrice : Number(v.medicinePrice),
          ratePercent: isPublic ? Number(v.ratePercent) : 0,
          certificateFee: v.certificateFee,
          statementFee: v.statementFee,
          disabilityFee: v.disabilityFee,
          startDate: v.startDate,
        },
      ],
    }));
    setIsEditing(false);
  }

  return (
    <div className="flex flex-col gap-7">
      <section aria-label="自院の計算基準">
        <ScreenTitle title="自院の計算基準" note="患者ごと、外来と入院ごとに使い分けることはできません">
          <Button disabled={!canEdit} onClick={() => setIsEditing(true)}>
            基準を変える
          </Button>
        </ScreenTitle>
        <DataTable
          rows={[...data.liabilityStandards].reverse()}
          title={(s) => s.method}
          titleHeader="計算の方法"
          columns={[
            {
              header: "1 点の単価",
              width: "w-48",
              cell: (s) =>
                s.technicalPrice === s.medicinePrice
                  ? `${s.technicalPrice}円`
                  : `技術 ${s.technicalPrice}円　薬剤等 ${s.medicinePrice}円`,
            },
            { header: "加算率", width: "w-20", align: "right", cell: (s) => `${s.ratePercent}%` },
            {
              header: "文書料",
              width: "w-52",
              wrap: true,
              cell: (s) => `診断書 ${feeOf(s.certificateFee)}　明細書 ${feeOf(s.statementFee)}`,
            },
            {
              header: "期間",
              width: "w-44",
              cell: (s) => (
                <span className="flex items-center gap-1.5">
                  {formatShortDate(s.startDate)}～{s.endDate && formatShortDate(s.endDate)}
                  {s.id === current.id && <Badge variant="done">今日</Badge>}
                </span>
              ),
            },
          ]}
        />
      </section>

      <Section title="計算例との照合" note="計算の式と端数の処理が合っているかを、例ごとの単価と加算率で確かめます">
        <DataTable
          rows={CALCULATION_EXAMPLES}
          title={(e) => e.name}
          titleHeader="例"
          columns={[
            {
              header: "A 技術",
              width: "w-26",
              align: "right",
              cell: (e) => milli(statementTotals(e.lines, e.rates).technical),
            },
            {
              header: "B 薬剤等",
              width: "w-26",
              align: "right",
              cell: (e) => milli(statementTotals(e.lines, e.rates).medicine),
            },
            {
              header: "C 診察",
              width: "w-26",
              align: "right",
              cell: (e) => milli(statementTotals(e.lines, e.rates).examination),
            },
            {
              header: "D その他",
              width: "w-26",
              align: "right",
              cell: (e) => milli(statementTotals(e.lines, e.rates).other),
            },
            {
              header: "合計",
              width: "w-26",
              align: "right",
              cell: (e) => <strong>{formatYen(statementTotals(e.lines, e.rates).total)}</strong>,
            },
            {
              header: "照合",
              width: "w-24",
              cell: (e) =>
                statementTotals(e.lines, e.rates).total === e.expected ? (
                  <Badge variant="done">一致</Badge>
                ) : (
                  <Badge variant="problem">不一致</Badge>
                ),
            },
          ]}
        />
      </Section>

      {isEditing && (
        <FormDialog
          open
          wide
          onOpenChange={setIsEditing}
          title="計算基準を変える"
          description="適用開始日から、すべての自賠責の会計に使います。送付済みの明細書は変わりません。"
          fields={[
            {
              name: "method",
              label: "計算の方法",
              type: "select",
              options: STANDARD_METHODS,
              required: true,
              width: "half",
            },
            { name: "startDate", label: "適用開始日", type: "date", required: true, width: "half" },
            {
              name: "ratePercent",
              label: "技術と診察の加算率",
              type: "number",
              unit: "%",
              required: true,
              width: "half",
              when: (v) => v.method === "自賠責の基準",
            },
            {
              name: "technicalPrice",
              label: "技術の 1 点の単価",
              type: "number",
              unit: "円",
              required: true,
              width: "half",
              when: (v) => v.method === "自院の単価",
            },
            {
              name: "medicinePrice",
              label: "薬剤等の 1 点の単価",
              type: "number",
              unit: "円",
              required: true,
              width: "half",
              when: (v) => v.method === "自院の単価",
            },
            {
              name: "certificateFee",
              label: "診断書料",
              type: "select",
              options: documents,
              required: true,
              width: "half",
            },
            {
              name: "statementFee",
              label: "明細書料",
              type: "select",
              options: documents,
              required: true,
              width: "half",
            },
            {
              name: "disabilityFee",
              label: "後遺障害診断書料",
              type: "select",
              options: documents,
              required: true,
              width: "half",
            },
          ]}
          initial={{
            method: current.method,
            startDate: `${addDays(`${today.slice(0, 7)}-28`, 7).slice(0, 7)}-01`,
            ratePercent: String(current.ratePercent),
            technicalPrice: String(current.technicalPrice),
            medicinePrice: String(current.medicinePrice),
            certificateFee: current.certificateFee,
            statementFee: current.statementFee,
            disabilityFee: current.disabilityFee,
          }}
          validate={(v) => ({
            ratePercent: v.method === "自賠責の基準" && Number(v.ratePercent) > 20 ? "上限は 20% です。" : undefined,
            startDate: data.liabilityStandards.some((s) => s.startDate >= v.startDate)
              ? "今の基準の適用開始日より後の日を選んでください。"
              : undefined,
          })}
          note={(v) =>
            v.method === "自賠責の基準" ? (
              <Notice tone="info">
                1 点の単価は {publicPrice} 円です（
                {data.institution.isTaxExempt ? "非課税の医療機関" : "課税の医療機関"}）。文書料には加算率を掛けません。
              </Notice>
            ) : (
              <Notice tone="pending">自由診療として請求します。加算率は使いません。</Notice>
            )
          }
          onSave={save}
        />
      )}
    </div>
  );
}

const milli = (value: number) => formatYen(Math.round(value / 1000));
