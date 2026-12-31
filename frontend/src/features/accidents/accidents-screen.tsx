"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FilterSelect } from "@/components/filter-select";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Input } from "@/components/ui/input";
import { BillingMenu } from "@/features/billing/billing-menu";
import { graphql } from "@/gql";
import type { TrafficAccidentListQuery } from "@/gql/graphql";
import { formatDate, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useData } from "@/lib/query";
import { matchesSearch } from "@/lib/search";
import { useNow } from "@/lib/use-now";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { ContactDialog } from "./accident-dialogs";
import { currentRoute, insurerOptions, usePatientAccidents } from "./accidents";
import { METHOD_VARIANT } from "./labels";
import { canChangeRoute, RouteDialog } from "./route-dialog";
import { PAYMENT_METHODS } from "./types";

const LIST = graphql(`
  query TrafficAccidentList {
    trafficAccidentList(limit: 500) {
      hasMore
      accidents {
        patient {
          id
          patientNumber
          name
          kana
        }
        accident {
          id
          accidentDate
          status
        }
        route {
          insurerName
          route {
            method
          }
        }
        tasks {
          kind
          message
          days
        }
      }
    }
  }
`);

type Accident = TrafficAccidentListQuery["trafficAccidentList"]["accidents"][number];
type Task = Accident["tasks"][number];

const VIEWS = ["確かめること", "治療中", "治療が終わった", ALL] as const;
type View = (typeof VIEWS)[number];
/** 「すべて」は URL から消える値なので、別の言葉で入れる */
const EVERY = "全部";

const isIn = ({ tasks, accident }: Accident, view: View) =>
  view === ALL || (view === "確かめること" ? tasks.length > 0 : (view === "治療中") === (accident.status === "治療中"));

/** 請求の期限は 7 日前から、同意書はいつでも赤にする */
const toneOf = ({ kind, days }: Task) =>
  kind === "同意書がない" || (kind === "請求の期限が近い" && (days ?? 0) <= 7) ? "problem" : "pending";
const labelOf = ({ kind, days }: Task) => (kind === "請求の期限が近い" && days !== null ? `期限まで ${days} 日` : kind);

/** S40 交通事故の一覧（UC-080、UC-081、UC-086、UC-087） */
export function AccidentsScreen() {
  const query = useData(LIST, {});
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");

  const view: View = params.get("view") === EVERY ? ALL : (VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0]);
  const method = params.get("method") ?? ALL;
  const candidates = (query.data?.trafficAccidentList.accidents ?? [])
    .filter(({ route }) => method === ALL || route.route.method === method)
    .filter(({ patient }) => matchesSearch(keyword, patient.patientNumber, patient.name, patient.kana ?? ""))
    .map((row) => ({ ...row, id: String(row.accident.id) }));
  const rows = candidates.filter((row) => isIn(row, view));
  const selected = candidates.find((row) => row.id === params.get("selected"));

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
            options={PAYMENT_METHODS}
            onChange={(value) => setParam("method", value)}
          />
        </>
      }
      panel={
        selected ? (
          <AccidentPanel key={selected.id} row={selected} />
        ) : (
          <p className="px-1 text-muted-foreground">一覧から事故を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle title={view === ALL ? "交通事故" : `交通事故　${view}`} note={`${rows.length}件`} />
      {query.data?.trafficAccidentList.hasMore && (
        <Notice tone="info" className="mb-4">
          新しい 500 件だけを出しています。古い事故は、患者の画面から開いてください。
        </Notice>
      )}
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={({ patient }) => patient.name}
            titleHeader="患者"
            detail={({ patient }) => patient.patientNumber}
            selectedId={selected?.id}
            onSelect={(id) => setParam("selected", id)}
            empty="この条件に合う事故はありません。"
            columns={[
              { header: "事故日", width: "w-22", cell: ({ accident }) => formatShortDate(accident.accidentDate) },
              { header: "状態", width: "w-20", cell: ({ accident }) => accident.status },
              {
                header: "支払方法",
                width: "w-28",
                cell: ({ route: { route } }) => <Badge variant={METHOD_VARIANT[route.method]}>{route.method}</Badge>,
              },
              { header: "支払う会社", width: "w-36", cell: ({ route }) => route.insurerName ?? "―" },
              {
                header: "確かめること",
                width: "w-40",
                wrap: true,
                cell: ({ tasks }) => (
                  <span className="flex flex-wrap gap-1">
                    {tasks.map((task) => (
                      <Badge key={task.message} variant={toneOf(task)}>
                        {labelOf(task)}
                      </Badge>
                    ))}
                  </span>
                ),
              },
            ]}
          />
        )}
      </Loaded>
    </ListLayout>
  );
}

function AccidentPanel({ row: { patient, accident, tasks } }: { row: Accident }) {
  const router = useRouter();
  const now = useNow();
  const [dialog, setDialog] = useState<"支払方法" | "連絡" | null>(null);
  const view = usePatientAccidents(patient.id).data?.patientTrafficAccidents.find((v) => v.accident.id === accident.id);
  const today = now?.slice(0, 10) ?? "";
  const current = view && currentRoute(view, today);
  const close = () => setDialog(null);
  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{patient.name}</h2>
        <p className="text-xs text-muted-foreground">
          {patient.patientNumber}
          <br />
          {formatDate(accident.accidentDate)} の事故
        </p>
      </div>
      {tasks.map((task) => (
        <Notice key={task.message} tone={toneOf(task)} title={labelOf(task)}>
          {task.message}
        </Notice>
      ))}
      <dl className="rounded-lg bg-background px-3.5 py-3">
        <dt className="text-xs text-muted-foreground">自院が計算した診療費の合計</dt>
        <dd className="text-lg font-bold">{view ? formatYen(Number(view.calculatedTotal ?? 0)) : "―"}</dd>
      </dl>
      <ActionGroup>
        <ActionItem
          className="font-bold"
          onClick={() => router.push(`/patients/${patient.id}/accidents?accident=${accident.id}`)}
        >
          患者の交通事故を開く
        </ActionItem>
        {view && canChangeRoute(view, current) && (
          <ActionItem onClick={() => setDialog("支払方法")}>
            {current?.route.method === "確認中" ? "支払方法を決める" : "支払方法を切り替える"}
          </ActionItem>
        )}
        <ActionItem disabled={!view} onClick={() => setDialog("連絡")}>
          連絡を記録
        </ActionItem>
      </ActionGroup>
      <ActionGroup>
        <ActionItem onClick={() => router.push(`/patients/${patient.id}/billing`)}>会計を開く</ActionItem>
      </ActionGroup>
      {view && current && dialog === "支払方法" && (
        <RouteDialog accident={view} current={current} today={today} onClose={close} />
      )}
      {view && now && dialog === "連絡" && (
        <ContactDialog accidentId={accident.id} insurers={insurerOptions(view)} now={now} onClose={close} />
      )}
    </>
  );
}
