"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { Barcode } from "@/components/barcode";
import { DataTable } from "@/components/data-table";
import { FilterSelect } from "@/components/filter-select";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { PrintDialog } from "@/components/print-dialog";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { orderAccounting } from "@/fake/calculate";
import type { FakeData } from "@/fake/data";
import { nextId, useFakeStore } from "@/fake/store";
import {
  ORDER_KINDS,
  type ClinicalDocument,
  type DepartmentReception,
  type Disease,
  type InpatientRecord,
  type Order,
} from "@/fake/types";
import { ChartImages } from "@/features/records/chart-images";
import { useDocuments } from "@/fake/screens/consultation/use-documents";
import { ResultImportDialog } from "@/fake/screens/lab-results/import-dialog";
import { LabResultDialog } from "@/fake/screens/lab-results/result-dialog";
import { OrderCard } from "@/fake/screens/orders/order-card";
import { orderPeriod, summarizeOrder } from "@/fake/screens/orders/order-forms";
import { useOrders } from "@/fake/screens/orders/use-orders";
import { CautionBadges } from "@/fake/screens/patient/cautions";
import { labelCode } from "@/fake/screens/wards/label";
import { bedLabel } from "@/fake/screens/wards/stay";
import { formatDate, formatDateTime, formatShortDate } from "@/lib/format";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";

/** 検査科と放射線科が受け付けるオーダー */
const DEPARTMENT_KINDS = ["検体検査", "生体検査", "照射"];

// 開いたときは「承認待ち」だけを見せる（BR-116）
const VIEWS = ["承認待ち", "受諾待ち", "日付未定", "検査と照射", "注射ラベル", "取消の確認"] as const;
type View = (typeof VIEWS)[number];

function viewsOf(order: Order): View[] {
  switch (order.status) {
    case "未承認":
    case "取消未承認":
      return ["承認待ち"];
    case "未受諾":
      return ["受諾待ち"];
    case "準備中":
      return ["日付未定"];
    case "取消済":
      return ["取消の確認"];
    case "有効":
      return DEPARTMENT_KINDS.includes(order.kind) ? ["検査と照射"] : order.kind === "注射" ? ["注射ラベル"] : [];
    default:
      return [];
  }
}

type Row = { id: string; patientId: string } & (
  | { type: "オーダー"; order: Order }
  | { type: "診療録"; record: InpatientRecord }
  | { type: "外来診療録"; document: ClinicalDocument; at: string }
  | { type: "傷病名"; disease: Disease }
);

const at = (row: Row) =>
  row.type === "オーダー"
    ? orderPeriod(row.order)
    : row.type === "傷病名"
      ? `${formatShortDate(row.disease.startDate)} から`
      : formatDateTime(row.type === "診療録" ? row.record.at : row.at);

function textOf(row: Row) {
  if (row.type === "オーダー") return summarizeOrder(row.order);
  if (row.type === "傷病名") return `${row.disease.displayName}　${row.disease.icd10}`;
  const { content } = row.type === "診療録" ? row.record : row.document;
  return content.replaceAll("\n", " ").slice(0, 40);
}

/** 元の画面 */
function sourceOf(row: Row) {
  if (row.type === "外来診療録") return `/sessions/${row.document.sessionId}`;
  const tab = { オーダー: "orders", 診療録: "records", 傷病名: "diseases" }[row.type];
  return `/patients/${row.patientId}/${tab}`;
}

/** S17 オーダー（UC-046、UC-047、UC-048、UC-051） */
/** 実施済みにする。会計がもうある照射は、会計で取り込みを決めてもらう（BR-266） */
function performOrder(d: FakeData, order: Order): Partial<FakeData> {
  const orders = d.orders.map((o) => (o.id === order.id ? { ...o, isPerformed: true } : o));
  if (order.kind !== "照射" || !order.sessionId) return { orders };
  const { units } = orderAccounting(
    orders.filter((o) => o.id === order.id),
    orders.filter((o) => o.patientId === order.patientId),
    d,
  );
  return {
    orders,
    accountings: d.accountings.map((a) =>
      a.sessionId === order.sessionId
        ? {
            ...a,
            problems: a.problems.filter((p) => !p.id.startsWith(`order-${order.id}-`)),
            conflicts: [
              ...a.conflicts,
              ...units.map((unit, index) => ({
                id: `${order.id}-${index + 1}`,
                reason: "取り込み後のオーダー変更" as const,
                content: `照射が実施済みになりました：${unit.name}（${unit.points}点）`,
                unit,
              })),
            ],
          }
        : a,
    ),
  };
}

export function RequestsScreen() {
  const { data, update } = useFakeStore();
  const { approve, setStatus, isDoctor } = useOrders();
  const { settle, settleDiseases } = useDocuments();
  const router = useRouter();
  const { params, setParam } = useUrlFilters();
  const [checked, setChecked] = useState<string[]>([]);
  const [printing, setPrinting] = useState<Order[]>([]);
  const [resultOrder, setResultOrder] = useState<Order | null>(null);
  const [isImporting, setIsImporting] = useState(false);

  const today = data.now.slice(0, 10);
  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const kind = params.get("kind") ?? ALL;
  const doctor = params.get("doctor") ?? ALL;
  const wardName = params.get("ward") ?? ALL;
  const canApprove = isDoctor(data.currentStaff);

  const patientOf = (id: string) => data.patients.find((p) => p.id === id)!;
  const stayOf = (order: Order) => data.hospitalizations.find((h) => h.id === order.hospitalizationId);
  const doctorOf = (order: Order) =>
    stayOf(order)?.doctor ?? data.sessions.find((s) => s.id === order.sessionId)?.doctor ?? order.enteredBy;
  const placeOf = (order: Order) => {
    const stay = stayOf(order);
    return stay ? bedLabel(data, stay.roomId, stay.bed) : "外来";
  };
  const receptionOf = (order: Order) => data.receptions.find((r) => r.orderId === order.id && r.status !== "取消");

  const hasResult = (order: Order) => data.labResults.some((r) => r.orderId === order.id);

  const candidates: Row[] = [
    ...data.orders
      .filter((o) => kind === ALL || o.kind === kind)
      .filter((o) => doctor === ALL || doctorOf(o) === doctor)
      .filter((o) => wardName === ALL || placeOf(o).startsWith(wardName))
      // 終わった日の検査は出さない
      .filter((o) => o.status !== "有効" || (o.startDate ?? "") >= today || (o.endDate ?? "") >= today)
      .map((order): Row => ({ id: `o${order.id}`, patientId: order.patientId, type: "オーダー", order })),
    // 職員が書いた診療録も、医師が確かめる（UC-046 の A1）
    ...(kind === ALL && doctor === ALL && wardName === ALL
      ? [
          ...data.records
            .filter((r) => r.status === "未承認")
            .map((record): Row => ({ id: `r${record.id}`, patientId: record.patientId, type: "診療録", record })),
          ...data.documents.flatMap((document): Row[] => {
            const session = document.proxyBy && data.sessions.find((s) => s.id === document.sessionId);
            if (!session) return [];
            const { id, patientId, scheduledAt } = session;
            return [{ id: `s${id}`, patientId, type: "外来診療録", document, at: scheduledAt }];
          }),
          ...data.diseases
            .filter((d) => d.proxyBy)
            .map((disease): Row => ({ id: `d${disease.id}`, patientId: disease.patientId, type: "傷病名", disease })),
        ]
      : []),
  ];
  const isIn = (row: Row, name: View) =>
    row.type === "オーダー" ? viewsOf(row.order).includes(name) : name === "承認待ち";
  const rows = candidates.filter((row) => isIn(row, view));
  const selected = rows.find((row) => row.id === params.get("selected"));
  const targets = rows.filter((row) => checked.includes(row.id));
  const canProcess = view === "承認待ち" ? canApprove : view === "受諾待ち";

  function process(items: Row[]) {
    approve(items.flatMap((row) => (row.type === "オーダー" ? [row.order] : [])));
    settle(
      items.flatMap((row) => (row.type === "外来診療録" ? [row.document.sessionId] : [])),
      true,
    );
    settleDiseases(
      items.flatMap((row) => (row.type === "傷病名" ? [row.disease.id] : [])),
      true,
    );
    const recordIds = items.flatMap((row) => (row.type === "診療録" ? [row.record.id] : []));
    update((d) => ({
      records: d.records.map((r) => (recordIds.includes(r.id) ? { ...r, status: "承認済" } : r)),
    }));
    setChecked([]);
  }

  /** 職員の変更を破棄し、直す前の内容に戻す */
  function discard(row: Row) {
    if (row.type === "外来診療録") return settle([row.document.sessionId], false);
    if (row.type === "傷病名") return settleDiseases([row.disease.id], false);
    if (row.type === "オーダー") return;
    const { record } = row;
    const before = record.revisions.at(-1);
    update((d) => ({
      records: before
        ? d.records.map((r) =>
            r.id === record.id
              ? { ...r, status: "承認済", content: before.content, revisions: r.revisions.slice(0, -1) }
              : r,
          )
        : d.records.map((r) => (r.id === record.id ? { ...r, status: "削除済" } : r)),
    }));
  }

  /** 先に受け付け、そのあとで実施を記録する（BR-130） */
  function setReception(order: Order, status: DepartmentReception["status"]) {
    const current = receptionOf(order);
    update((d) => ({
      receptions: current
        ? d.receptions.map((r) =>
            r.id === current.id
              ? { ...r, status, ...(status === "実施済" && { performedAt: d.now, performedBy: d.currentStaff }) }
              : r,
          )
        : [
            ...d.receptions,
            { id: nextId(d.receptions), orderId: order.id, status, receivedAt: d.now, receivedBy: d.currentStaff },
          ],
      ...(status === "実施済" && performOrder(d, order)),
    }));
  }

  return (
    <ListLayout
      title="オーダー"
      panelLabel="選んだもの"
      menu={VIEWS.map((label) => (
        <ListMenuItem
          key={label}
          label={label}
          count={candidates.filter((row) => isIn(row, label)).length}
          selected={view === label}
          onSelect={() => {
            setChecked([]);
            setParam("view", label);
          }}
        />
      ))}
      filters={
        <>
          <FilterSelect label="種類" value={kind} options={ORDER_KINDS} onChange={(value) => setParam("kind", value)} />
          <FilterSelect
            label="担当医"
            value={doctor}
            options={data.doctors}
            onChange={(value) => setParam("doctor", value)}
          />
          <FilterSelect
            label="場所"
            value={wardName}
            options={["外来", ...data.wards.map((w) => w.name)]}
            onChange={(value) => setParam("ward", value)}
          />
        </>
      }
      panel={
        selected ? (
          <>
            <div className="flex flex-col gap-1.5 px-1 pb-1.5">
              <h2 className="text-lg font-bold">{patientOf(selected.patientId).name}</h2>
              <p className="text-xs text-muted-foreground">
                {patientOf(selected.patientId).patientNumber}　{selected.type === "オーダー" && placeOf(selected.order)}
              </p>
              <span className="flex flex-wrap gap-1">
                <CautionBadges patientId={selected.patientId} />
              </span>
            </div>
            {selected.type === "外来診療録" ? (
              <>
                <p className="rounded-lg bg-paper px-3 py-2 whitespace-pre-wrap">{selected.document.content}</p>
                <ChartImages images={selected.document.images ?? []} />
                <p className="px-1 text-xs whitespace-pre-wrap text-muted-foreground">
                  {selected.document.proxyBy} さんが代わりに入力。変更前：
                  {selected.document.approved?.content || "なし"}
                </p>
              </>
            ) : selected.type === "傷病名" ? (
              <div className="rounded-lg bg-background px-3 py-2">
                <p className="font-bold">{selected.disease.displayName}</p>
                <p className="text-xs text-muted-foreground">
                  {selected.disease.icd10}　{selected.disease.scope}　{at(selected)}
                </p>
                <p className="mt-1 text-xs text-muted-foreground">{selected.disease.proxyBy} さんが入力</p>
              </div>
            ) : selected.type === "診療録" ? (
              <>
                <p className="rounded-lg bg-paper px-3 py-2 whitespace-pre-wrap">{selected.record.content}</p>
                {selected.record.revisions.length > 0 && (
                  <p className="px-1 text-xs whitespace-pre-wrap text-muted-foreground">
                    変更前：{selected.record.revisions.at(-1)!.content}
                  </p>
                )}
              </>
            ) : (
              <OrderPreview order={selected.order} />
            )}
            {view === "承認待ち" && !canApprove && (
              <Notice tone="info">承認できるのは医師だけです。見本では、左下の名前から医師に切り替えられます。</Notice>
            )}
            {(view === "承認待ち" || view === "受諾待ち") && (
              <Button size="lg" disabled={!canProcess} onClick={() => process([selected])}>
                {view === "受諾待ち"
                  ? "受諾する"
                  : selected.type === "オーダー" && selected.order.status === "取消未承認"
                    ? "取消を承認する"
                    : "承認する"}
              </Button>
            )}
            <ActionGroup>
              {selected.type !== "オーダー" ? (
                <ActionItem disabled={!canApprove} onClick={() => discard(selected)}>
                  変更を破棄する
                </ActionItem>
              ) : (
                <>
                  {view === "検査と照射" && (
                    <>
                      <ActionItem
                        disabled={receptionOf(selected.order) !== undefined}
                        onClick={() => setReception(selected.order, "受付済")}
                      >
                        受け付ける
                      </ActionItem>
                      <ActionItem
                        disabled={receptionOf(selected.order)?.status !== "受付済"}
                        onClick={() => setReception(selected.order, "実施済")}
                      >
                        実施を記録
                      </ActionItem>
                      <ActionItem
                        disabled={receptionOf(selected.order)?.status !== "受付済"}
                        onClick={() => setReception(selected.order, "取消")}
                      >
                        受付を取り消す
                      </ActionItem>
                      {selected.order.kind === "検体検査" && (
                        <ActionItem onClick={() => setResultOrder(selected.order)}>
                          {hasResult(selected.order) ? "結果を見る" : "結果を入力"}
                        </ActionItem>
                      )}
                    </>
                  )}
                  {view === "注射ラベル" && (
                    <ActionItem onClick={() => setPrinting([selected.order])}>ラベルを印刷</ActionItem>
                  )}
                  {view === "取消の確認" && (
                    <ActionItem onClick={() => setStatus([selected.order.id], "取消確認済")}>取消を確認</ActionItem>
                  )}
                </>
              )}
              <ActionItem onClick={() => router.push(sourceOf(selected))}>{selected.type}を開く</ActionItem>
            </ActionGroup>
          </>
        ) : (
          <EmptyPanel>一覧から選ぶと、ここに内容が出ます。</EmptyPanel>
        )
      }
    >
      <ScreenTitle title={view} note={`${rows.length}件`}>
        {(view === "承認待ち" || view === "受諾待ち") && (
          <Button disabled={targets.length === 0 || !canProcess} onClick={() => process(targets)}>
            まとめて{view === "承認待ち" ? "承認" : "受諾"}
          </Button>
        )}
        {view === "検査と照射" && (
          <Button variant="secondary" onClick={() => setIsImporting(true)}>
            結果のファイルを取り込む
          </Button>
        )}
        {view === "注射ラベル" && (
          <Button
            disabled={targets.length === 0}
            onClick={() => setPrinting(targets.flatMap((row) => (row.type === "オーダー" ? [row.order] : [])))}
          >
            ラベルを印刷
          </Button>
        )}
      </ScreenTitle>
      <DataTable
        rows={rows}
        title={(row) => patientOf(row.patientId).name}
        titleHeader="患者"
        detail={(row) => patientOf(row.patientId).patientNumber}
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
        checked={view === "日付未定" || view === "取消の確認" || view === "検査と照射" ? undefined : checked}
        onCheck={setChecked}
        empty="いま処理するものはありません。"
        columns={[
          {
            header: "種類",
            width: "w-22",
            cell: (row) => <strong>{row.type === "オーダー" ? row.order.kind : row.type}</strong>,
          },
          {
            header: "内容",
            width: "w-1/3",
            wrap: true,
            cell: textOf,
          },
          {
            header: "日付",
            width: "w-32",
            wrap: true,
            cell: at,
          },
          {
            header: "状態",
            width: "w-24",
            cell: (row) => {
              if (row.type !== "オーダー") return <Badge variant="pending">未承認</Badge>;
              if (view !== "検査と照射") return <Badge variant="secondary">{row.order.status}</Badge>;
              const reception = receptionOf(row.order);
              if (hasResult(row.order)) return <Badge variant="done">結果あり</Badge>;
              return (
                <Badge variant={reception?.status === "実施済" ? "done" : reception ? "accent" : "outline"}>
                  {reception?.status ?? "受付前"}
                </Badge>
              );
            },
          },
        ]}
      />
      <LabResultDialog
        order={resultOrder}
        patient={patientOf(resultOrder?.patientId ?? data.patients[0].id)}
        onClose={() => setResultOrder(null)}
      />
      <ResultImportDialog open={isImporting} onClose={() => setIsImporting(false)} />
      <PrintDialog
        open={printing.length > 0}
        onOpenChange={(open) => !open && setPrinting([])}
        title="注射ラベルのプレビュー"
        fileName={["注射ラベル"]}
        pages={printing.map((order) => (
          <div
            key={order.id}
            className="m-auto flex w-full flex-col items-center gap-3 border-2 border-black px-6 py-5"
          >
            <p className="self-start text-xl font-bold">{patientOf(order.patientId).name} 様</p>
            <p className="self-start text-sm">
              {patientOf(order.patientId).patientNumber}　{placeOf(order)}　{formatDate(today)}
            </p>
            <p className="self-start text-lg font-bold">{summarizeOrder(order)}</p>
            <Barcode value={labelCode(order)} />
          </div>
        ))}
      />
    </ListLayout>
  );
}

function OrderPreview({ order }: { order: Order }) {
  const last = order.history.at(-1);
  return (
    <>
      <div className="[&_section]:bg-background">
        <OrderCard order={order} on={order.startDate ?? ""} showsPeriod />
      </div>
      {order.previousContent && (
        <Notice tone="info" title="変更前">
          {summarizeOrder(order.previousContent)}
        </Notice>
      )}
      <p className="px-1 text-xs text-muted-foreground">
        {order.enteredBy}が入力
        {last?.reason && (
          <>
            <br />
            {last.by}：{last.reason}
          </>
        )}
      </p>
    </>
  );
}
