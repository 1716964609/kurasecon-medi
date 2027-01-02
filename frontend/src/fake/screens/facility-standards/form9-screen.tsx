"use client";

import { useRef, useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { OptionSelect } from "@/components/form";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { PrintDialog, PrintRows } from "@/components/print-dialog";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useFakeStore } from "@/fake/store";
import type { ShiftSummary, StaffingReport } from "@/fake/types";
import { formatMonth } from "@/lib/format";
import { useUrlFilters } from "@/lib/use-url-filters";
import { calculateStaffing, countsForNight, NIGHT_LIMIT, parseShifts, SAMPLE_CSV } from "./staffing";
import { StandardsMenu } from "./standards-menu";

/** S27 様式9（UC-053） */
export function Form9Screen() {
  const { data, update } = useFakeStore();
  const { params, setParam } = useUrlFilters();
  const input = useRef<HTMLInputElement>(null);
  const [error, setError] = useState<string | null>(null);
  const [isFinalizing, setIsFinalizing] = useState(false);
  const [isPrinting, setIsPrinting] = useState(false);

  const months = [...new Set(data.staffingReports.map((r) => r.month))].sort().reverse();
  const month = params.get("month") ?? months[0];
  const wards = data.wards.filter((w) => data.staffingReports.some((r) => r.wardId === w.id && r.month === month));
  const ward = wards.find((w) => w.id === params.get("ward")) ?? wards[0];
  const report = data.staffingReports.find((r) => r.wardId === ward.id && r.month === month)!;
  const result = calculateStaffing(report);
  const isFinal = report.status === "確定";
  const hasShifts = report.shifts.length > 0;
  const isShort = result.placed < result.required;
  const isOverNight = result.averageNight > NIGHT_LIMIT;

  function change(values: Partial<StaffingReport>) {
    update((d) => ({
      staffingReports: d.staffingReports.map((r) => (r.id === report.id ? { ...r, ...values } : r)),
    }));
  }

  function load(csv: string) {
    try {
      change({ shifts: parseShifts(csv) });
      setError(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : "ファイルを読めませんでした。");
    }
  }

  function changeShift(id: string, values: Partial<ShiftSummary>) {
    change({ shifts: report.shifts.map((s) => (s.id === id ? { ...s, ...values } : s)) });
  }

  /** 確定した夜勤時間を、施設基準の確認に渡す（UC-053 の手順 6） */
  function finalize() {
    change({ status: "確定" });
    if (ward.type !== "一般") return;
    update((d) => ({
      facilityStandards: d.facilityStandards.map((s) =>
        s.form === "様式9" && s.criterion
          ? {
              ...s,
              criterion: {
                ...s.criterion,
                value: result.averageNight,
                monthsOutside: isOverNight ? s.criterion.monthsOutside : 0,
              },
            }
          : s,
      ),
    }));
  }

  return (
    <ListLayout
      title="施設基準"
      menu={
        <>
          <StandardsMenu current="様式9" />
          {wards.map((w) => (
            <ListMenuItem
              key={w.id}
              label={w.name}
              count={data.staffingReports.find((r) => r.wardId === w.id && r.month === month)!.shifts.length}
              selected={w.id === ward.id}
              onSelect={() => setParam("ward", w.id)}
            />
          ))}
        </>
      }
      filters={
        <OptionSelect
          id="form9-month"
          label="対象の月"
          value={formatMonth(month)}
          options={months.map(formatMonth)}
          className="bg-background"
          onChange={(value) =>
            setParam(
              "month",
              months.find((m) => formatMonth(m) === value)!,
            )
          }
        />
      }
    >
      <ScreenTitle
        title={`様式9　${ward.name}　${formatMonth(month)}`}
        note={isFinal ? "確定済み" : "まだ確定していません"}
      >
        {!isFinal && (
          <>
            <Button variant="secondary" onClick={() => load(SAMPLE_CSV)}>
              見本を入れる
            </Button>
            <Button variant="secondary" onClick={() => input.current?.click()}>
              勤務表（CSV）を取り込む
            </Button>
          </>
        )}
        <input
          ref={input}
          type="file"
          accept=".csv"
          hidden
          aria-label="勤務表を選ぶ"
          onChange={async (event) => {
            const file = event.target.files?.[0];
            event.target.value = "";
            if (file) load(await file.text());
          }}
        />
        {isFinal ? (
          <Button onClick={() => setIsPrinting(true)}>様式9 を印刷</Button>
        ) : (
          <Button disabled={!hasShifts} onClick={() => setIsFinalizing(true)}>
            確定する
          </Button>
        )}
      </ScreenTitle>
      {error && (
        <Notice tone="problem" className="mb-4">
          {error}
        </Notice>
      )}

      {hasShifts ? (
        <>
          <dl className="mb-4 grid grid-cols-4 gap-3">
            <Figure
              label="1 日平均入院患者数"
              value={`${result.patients}人`}
              note={`${report.averagePatients}人を切り上げ`}
            />
            <Figure label="1 日に必要な人数" value={`${result.required}人`} note={`${report.ratio} 対 1`} />
            <Figure
              label="1 日看護配置数"
              value={`${result.placed}人`}
              note={isShort ? "足りません" : "足りています"}
              isProblem={isShort}
            />
            <Figure
              label="月平均夜勤時間"
              value={`${result.averageNight}時間`}
              note={`上限 ${NIGHT_LIMIT}時間　${result.nightStaff}人の平均`}
              isProblem={isOverNight}
            />
          </dl>
          {isOverNight && (
            <Notice
              tone="pending"
              className="mb-4"
              title={`${(result.averageNight - NIGHT_LIMIT).toFixed(1)} 時間、超えています`}
            >
              1 割以内で 3 か月までなら、一時的な変動として届出はいりません。
            </Notice>
          )}
          <DataTable
            rows={report.shifts}
            title={(s) => s.name}
            titleHeader="氏名"
            detail={(s) => s.jobType}
            columns={[
              { header: "日勤", width: "w-20", align: "right", cell: (s) => `${s.dayHours}` },
              { header: "夜勤", width: "w-20", align: "right", cell: (s) => `${s.nightHours}` },
              {
                header: "算入できない時間",
                width: "w-36",
                align: "right",
                cell: (s) =>
                  isFinal ? (
                    s.excludedHours
                  ) : (
                    <Input
                      type="number"
                      min={0}
                      aria-label={`${s.name}の算入できない時間`}
                      className="ml-auto h-8 w-20 text-right"
                      value={s.excludedHours}
                      onChange={(event) =>
                        changeShift(s.id, { excludedHours: Math.max(0, Number(event.target.value)) })
                      }
                    />
                  ),
              },
              { header: "理由", width: "w-28", cell: (s) => s.excludedReason ?? "―" },
              {
                header: "夜勤の人数",
                width: "w-40",
                cell: (s) =>
                  countsForNight(s) ? (
                    "数える"
                  ) : (
                    <Badge variant="outline">
                      {s.jobType === "看護補助者"
                        ? "対象外"
                        : s.isNightOnly
                          ? "除く（夜勤専従）"
                          : "除く（16時間未満）"}
                    </Badge>
                  ),
              },
            ]}
          />
        </>
      ) : (
        <p className="rounded-lg bg-muted px-4 py-14 text-center text-muted-foreground">
          勤務表の実績（CSV）を取り込むと、看護の配置と夜勤の時間を計算します。
        </p>
      )}

      <ConfirmDialog
        open={isFinalizing}
        onOpenChange={setIsFinalizing}
        title="様式9 を確定しますか"
        description="確定すると、時間を直せなくなります。結果は施設基準の一覧に反映します。"
        action="確定する"
        onConfirm={finalize}
      />
      <PrintDialog
        open={isPrinting}
        onOpenChange={setIsPrinting}
        title="様式9 のプレビュー"
        fileName={["様式9", ward.name, month]}
      >
        <p className="text-center text-xl font-bold">入院基本料の施設基準に係る届出書（様式9 の見本）</p>
        <p className="text-right text-sm">
          {data.institution.name}　{ward.name}
          <br />
          {formatMonth(month)}
        </p>
        <PrintRows
          rows={[
            ["1 日平均入院患者数", `${result.patients}人`],
            ["看護配置", `${report.ratio} 対 1`],
            ["1 日に必要な人数", `${result.required}人`],
            ["1 日看護配置数", `${result.placed}人`],
            ["月平均夜勤時間", `${result.averageNight}時間`],
          ]}
        />
        <PrintRows
          rows={report.shifts.map((s) => [
            `${s.name}（${s.jobType}）`,
            `日勤 ${s.dayHours}　夜勤 ${s.nightHours}　除く ${s.excludedHours}`,
          ])}
        />
      </PrintDialog>
    </ListLayout>
  );
}

function Figure({
  label,
  value,
  note,
  isProblem,
}: {
  label: string;
  value: string;
  note: string;
  isProblem?: boolean;
}) {
  return (
    <div className="rounded-lg bg-muted px-5 py-4">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className={isProblem ? "text-2xl font-bold text-problem" : "text-2xl font-bold"}>{value}</dd>
      <dd className="text-xs text-muted-foreground">{note}</dd>
    </div>
  );
}
