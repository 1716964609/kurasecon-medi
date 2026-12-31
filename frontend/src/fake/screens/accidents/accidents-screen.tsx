"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FilterSelect } from "@/components/filter-select";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import { METHOD_VARIANT } from "@/features/accidents/labels";
import type { Accident } from "@/features/accidents/types";
import type { FakeData } from "@/fake/data";
import { useFakeStore } from "@/fake/store";
import { BillingMenu } from "@/fake/screens/billing/billing-menu";
import { daysBetween, formatDate, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { matchesSearch } from "@/lib/search";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { insurerNameOf, routesOf, waitingLabel } from "./combination";
import { ContactDialog } from "./dialogs";
import { RouteDialog } from "./route-dialog";
import { accumulatedCost, claimLimits, isLive, pendingDrafts } from "./statements";

const VIEWS = ["確かめること", "治療中", "治療が終わった", ALL] as const;
type View = (typeof VIEWS)[number];
/** 「すべて」は URL から消える値なので、別の言葉で入れる */
const EVERY = "全部";
/** 請求の期限を知らせ始める日数（NFR-050） */
const LIMIT_NOTICE = 30;

type Task = { label: string; tone: "pending" | "problem"; message: string };

/** 事故ごとの、まだ済んでいないこと */
function tasksOf(data: FakeData, accident: Accident): Task[] {
  const today = data.now.slice(0, 10);
  const current = routesOf(data, accident.id).at(-1)!;
  const tasks: Task[] = [];
  if (current.method === "確認中")
    tasks.push({
      label: "支払方法が未定",
      tone: "pending",
      message: `${waitingLabel(current.startDate, today)}決まるまで、会計は確定できません。`,
    });
  if (accident.workRelation === "不明")
    tasks.push({
      label: "仕事中か不明",
      tone: "pending",
      message: "仕事中か通勤中なら労災になり、健康保険は使えません。",
    });
  if (current.method === "健康保険" && current.illnessReport === "未提出")
    tasks.push({
      label: "傷病届が未提出",
      tone: "pending",
      message: "第三者行為による傷病届を、患者から保険者に出してもらってください。",
    });
  if (
    current.method === "一括対応" &&
    !data.disclosureConsents.some((c) => c.accidentInsurerId === current.accidentInsurerId && !c.revokedOn)
  )
    tasks.push({ label: "同意書がない", tone: "problem", message: "保険会社に文書を渡せません。" });

  // 患者が自分で請求するのは、窓口で全額を払ったときと、後遺障害だけ
  const routes = routesOf(data, accident.id);
  const isHanded = data.statements.some(
    (s) => s.accidentId === accident.id && isLive(s) && (s.status === "交付済" || s.purpose === "委任による請求"),
  );
  const limits = claimLimits(accident).filter(({ label }) =>
    label === "傷害" ? routes.some((r) => r.method === "窓口で全額") && !isHanded : true,
  );
  for (const { label, lastDay } of limits) {
    const rest = daysBetween(today, lastDay);
    if (rest >= 0 && rest <= LIMIT_NOTICE)
      tasks.push({
        label: `期限まで ${rest} 日`,
        tone: rest <= 7 ? "problem" : "pending",
        message: `患者が自賠責に${label}の請求をできるのは、${formatDate(lastDay)} までです。書類を渡したかを確かめてください。`,
      });
  }
  if (pendingDrafts(data, accident).some((d) => d.route.method === "窓口で全額" && !d.isOngoing))
    tasks.push({ label: "書類が未交付", tone: "pending", message: "診断書と明細書を、まだ患者に渡していません。" });
  return tasks;
}

/** S40 交通事故の一覧（UC-080、UC-081、UC-086、UC-087） */
export function AccidentsScreen() {
  const { data } = useFakeStore();
  const router = useRouter();
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");
  const [dialog, setDialog] = useState<"支払方法" | "連絡" | null>(null);

  const view: View = params.get("view") === EVERY ? ALL : (VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0]);
  const method = params.get("method") ?? ALL;
  const patientOf = (accident: Accident) => data.patients.find((p) => p.id === accident.patientId)!;

  const candidates = data.accidents
    .map((accident) => ({
      ...accident,
      route: routesOf(data, accident.id).at(-1)!,
      tasks: tasksOf(data, accident),
    }))
    .filter((a) => method === ALL || a.route.method === method)
    .filter((a) => matchesSearch(keyword, patientOf(a).patientNumber, patientOf(a).name, patientOf(a).kana))
    .sort((a, b) => b.accidentDate.localeCompare(a.accidentDate));
  type Row = (typeof candidates)[number];
  const isIn = (row: Row, name: View) =>
    name === ALL ||
    (name === "確かめること" ? row.tasks.length > 0 : (name === "治療中") === (row.status === "治療中"));
  const rows = candidates.filter((row) => isIn(row, view));
  const selected = candidates.find((row) => row.id === params.get("selected"));
  const accident = data.accidents.find((a) => a.id === selected?.id);

  return (
    <ListLayout
      title="会計"
      panelLabel="選んだ事故"
      menu={
        <>
          <BillingMenu current="交通事故" />
          {VIEWS.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={candidates.filter((row) => isIn(row, label)).length}
              selected={view === label}
              onSelect={() => setParam("view", label === VIEWS[0] ? null : label === ALL ? EVERY : label)}
            />
          ))}
        </>
      }
      filters={
        <>
          <Input
            type="search"
            aria-label="患者を探す"
            placeholder="患者番号、氏名"
            className="bg-background"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
          <FilterSelect
            label="支払方法"
            value={method}
            options={["確認中", "一括対応", "窓口で全額", "健康保険", "労災"]}
            onChange={(value) => setParam("method", value)}
          />
        </>
      }
      panel={
        selected && accident ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{patientOf(selected).name}</h2>
              <p className="text-xs text-muted-foreground">
                {patientOf(selected).patientNumber}
                <br />
                {formatDate(selected.accidentDate)} の事故
              </p>
            </div>
            {selected.tasks.map((task) => (
              <Notice key={task.label} tone={task.tone} title={task.label}>
                {task.message}
              </Notice>
            ))}
            <dl className="rounded-lg bg-background px-3.5 py-3">
              <dt className="text-xs text-muted-foreground">自院が計算した診療費の合計</dt>
              <dd className="text-lg font-bold">{formatYen(accumulatedCost(data, accident))}</dd>
            </dl>
            <ActionGroup>
              <ActionItem
                className="font-bold"
                onClick={() => router.push(`/patients/${selected.patientId}/accidents?accident=${selected.id}`)}
              >
                患者の交通事故を開く
              </ActionItem>
              {selected.status === "治療中" && selected.route.method !== "労災" && (
                <ActionItem onClick={() => setDialog("支払方法")}>
                  {selected.route.method === "確認中" ? "支払方法を決める" : "支払方法を切り替える"}
                </ActionItem>
              )}
              <ActionItem onClick={() => setDialog("連絡")}>連絡を記録</ActionItem>
            </ActionGroup>
            <ActionGroup>
              <ActionItem onClick={() => router.push(`/patients/${selected.patientId}/billing`)}>会計を開く</ActionItem>
            </ActionGroup>
          </>
        ) : (
          <p className="px-1 text-muted-foreground">一覧から事故を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle title={view === ALL ? "交通事故" : `交通事故　${view}`} note={`${rows.length}件`} />
      <DataTable
        rows={rows}
        title={(row) => patientOf(row).name}
        titleHeader="患者"
        detail={(row) => patientOf(row).patientNumber}
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
        empty="この条件に合う事故はありません。"
        columns={[
          { header: "事故日", width: "w-22", cell: (row) => formatShortDate(row.accidentDate) },
          { header: "状態", width: "w-20", cell: (row) => row.status },
          {
            header: "支払方法",
            width: "w-28",
            cell: (row) => <Badge variant={METHOD_VARIANT[row.route.method]}>{row.route.method}</Badge>,
          },
          {
            header: "支払う会社",
            width: "w-36",
            cell: (row) => insurerNameOf(data, row.route.accidentInsurerId) ?? "―",
          },
          {
            header: "確かめること",
            width: "w-40",
            wrap: true,
            cell: (row) => (
              <span className="flex flex-wrap gap-1">
                {row.tasks.map((task) => (
                  <Badge key={task.label} variant={task.tone}>
                    {task.label}
                  </Badge>
                ))}
              </span>
            ),
          },
        ]}
      />
      {accident && dialog === "支払方法" && <RouteDialog accident={accident} onClose={() => setDialog(null)} />}
      {accident && dialog === "連絡" && <ContactDialog accidentId={accident.id} onClose={() => setDialog(null)} />}
    </ListLayout>
  );
}
