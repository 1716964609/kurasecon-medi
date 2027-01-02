"use client";

import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable } from "@/components/data-table";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import { formatDateTime, formatMonth, toLocal } from "@/lib/format";
import { formatNumber, formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useHintsStarted } from "@/features/hints/hint";
import { useNow } from "@/lib/use-now";
import { useUrlFilters } from "@/lib/use-url-filters";
import { AdjustmentPanel } from "./adjustment-panel";
import { toRows, type AdjustmentRow } from "./adjustments";
import { ClaimsMenu } from "./claims-menu";
import { MonthRange, useMonthRange } from "./month-range";
import { OnlineFilesDialog } from "./online-files-dialog";
import { ReviewSummary } from "./review-summary";
import { WithdrawalPanel, WithdrawalTable, WITHDRAWALS } from "./withdrawals";

graphql(`
  fragment AdjustmentFields on ReviewAdjustmentView {
    doctorName
    adjustment {
      id
      decision
      itemName
      pointDifference
      reason
      reasonCode
      receiptId
    }
    insurer {
      currentInsurerNumber
      insurerNumber
      symbol
      number
      validFrom
      isConfirmed
    }
    request {
      ...RequestFields
    }
  }
`);

graphql(`
  fragment NoticeFields on ReviewNoticeView {
    isProcessed
    notice {
      id
      kind
      claimMonth
      payer
      receivedAt
      paidAmount
    }
    receipts {
      patientName
      patientNumber
      treatmentMonth
      scope
      claimedPoints
      receivablePoints
      receivableAmount
      patient {
        id
      }
      receipt {
        id
      }
      adjustments {
        ...AdjustmentFields
      }
    }
  }
`);

const NOTICES = graphql(`
  query ReviewNotices($from: String!, $to: String!) {
    reviewNotices(from: $from, to: $to) {
      ...NoticeFields
    }
  }
`);

const AVAILABLE = graphql(`
  query AvailableReviewNotices {
    availableReviewNotices {
      id
      fileName
      kind
      payer
      claimMonth
    }
  }
`);

const DOWNLOAD = graphql(`
  mutation DownloadReviewNotice($id: Long!) {
    downloadReviewNotice(id: $id) {
      storageKey
    }
  }
`);

const IMPORT = graphql(`
  mutation ImportReviewNotice($storageKey: String!) {
    importReviewNotice(storageKey: $storageKey) {
      isProcessed
    }
  }
`);

const DECISIONS = ["未処理", "受け入れ", "再審査", "修正して再請求"] as const;
const DECISION_VARIANT = {
  未処理: "pending",
  受け入れ: "secondary",
  再審査: "info",
  修正して再請求: "accent",
} as const;
const FILES = "取り込んだ通知";
const SUMMARY = "減点の集計";
const WITHDRAWN = "取下げ";
/** 取下げのうち、結果が出たものは、診療月を選んで見る */
const WAITING = "結果を待っているもの";

/** S25 審査支払機関の通知（UC-073） */
export function NoticesScreen() {
  const now = useNow();
  return now && <Notices today={now.slice(0, 10)} />;
}

function Notices({ today }: { today: string }) {
  const { params, setParam } = useUrlFilters();
  const range = useMonthRange(today.slice(0, 7));
  const usesHints = useHintsStarted(today);
  const query = useData(NOTICES, { from: range.from, to: range.to });
  const [isImporting, setIsImporting] = useState(false);

  const notices = query.data?.reviewNotices ?? [];
  const all = toRows(notices);
  const view = params.get("view") ?? DECISIONS[0];
  const rows = all.filter((row) => row.adjustment.decision === view);
  const selected = all.find((row) => row.id === params.get("selected"));
  const month = params.get("month") ?? "";
  const withdrawals = useData(WITHDRAWALS, month ? { statuses: ["結果済"], month } : {});
  const waiting = useData(WITHDRAWALS, {}).data?.claimWithdrawals;
  const withdrawal = withdrawals.data?.claimWithdrawals.find(
    ({ request }) => String(request.id) === params.get("selected"),
  );

  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだ通知"
      menu={
        <>
          <ClaimsMenu current="審査の通知" />
          {DECISIONS.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={query.data && all.filter((row) => row.adjustment.decision === label).length}
              selected={view === label}
              onSelect={() => setParam("view", label)}
            />
          ))}
          <ListMenuItem
            label={FILES}
            count={query.data && notices.length}
            selected={view === FILES}
            onSelect={() => setParam("view", FILES)}
          />
          <ListMenuItem
            label={WITHDRAWN}
            count={waiting?.length}
            selected={view === WITHDRAWN}
            onSelect={() => setParam("view", WITHDRAWN)}
          />
          <ListMenuItem label={SUMMARY} selected={view === SUMMARY} onSelect={() => setParam("view", SUMMARY)} />
        </>
      }
      filters={view !== WITHDRAWN && <MonthRange {...range} />}
      panel={
        view === FILES || view === SUMMARY ? undefined : view === WITHDRAWN ? (
          withdrawal ? (
            <WithdrawalPanel key={withdrawal.request.id} row={withdrawal} />
          ) : (
            <EmptyPanel>一覧から取下げを選ぶと、ここに操作が出ます。</EmptyPanel>
          )
        ) : selected ? (
          <AdjustmentPanel key={selected.id} row={selected} usesHints={usesHints} />
        ) : (
          <EmptyPanel>一覧から通知を選ぶと、ここに操作が出ます。</EmptyPanel>
        )
      }
    >
      {view === SUMMARY ? (
        <ReviewSummary from={range.from} to={range.to} />
      ) : view === WITHDRAWN ? (
        <>
          <ScreenTitle
            title="請求の取下げ"
            note={month ? `${formatMonth(month)}診療分で、結果が出たもの` : `${WAITING}　${waiting?.length ?? 0}件`}
          >
            <label className="flex items-center gap-2 text-muted-foreground">
              結果が出たものを見る
              <Input
                type="month"
                aria-label="診療月"
                className="w-38"
                value={month}
                onChange={(event) => setParam("month", event.target.value || null)}
              />
            </label>
          </ScreenTitle>
          <Loaded query={withdrawals}>
            {({ claimWithdrawals }) => (
              <WithdrawalTable
                rows={claimWithdrawals}
                selectedId={withdrawal && String(withdrawal.request.id)}
                onSelect={(id) => setParam("selected", id)}
              />
            )}
          </Loaded>
        </>
      ) : (
        <>
          <ScreenTitle
            title="審査支払機関の通知"
            note={query.data && `${view}　${view === FILES ? notices.length : rows.length}件`}
          >
            <Button variant="secondary" onClick={() => setIsImporting(true)}>
              通知を取り込む
            </Button>
          </ScreenTitle>
          <Loaded query={query}>
            {() =>
              view === FILES ? (
                <DataTable
                  rows={notices.map((notice) => ({ ...notice, id: String(notice.notice.id) }))}
                  title={({ notice }) => notice.kind}
                  titleHeader="通知"
                  detail={({ notice }) => `${formatMonth(notice.claimMonth)}請求　${notice.payer}`}
                  empty="取り込んだ通知はありません。"
                  columns={[
                    { header: "取得", width: "w-40", cell: ({ notice }) => formatDateTime(toLocal(notice.receivedAt)) },
                    {
                      header: "支払の額",
                      width: "w-32",
                      align: "right",
                      cell: ({ notice }) => (notice.paidAmount === null ? "―" : formatYen(Number(notice.paidAmount))),
                    },
                    {
                      header: "対応",
                      width: "w-28",
                      cell: ({ isProcessed }) => (
                        <Badge variant={isProcessed ? "done" : "pending"}>{isProcessed ? "済み" : "残りあり"}</Badge>
                      ),
                    },
                  ]}
                />
              ) : (
                <Adjustments
                  rows={rows}
                  view={view}
                  selectedId={selected?.id}
                  onSelect={(id) => setParam("selected", id)}
                />
              )
            }
          </Loaded>
        </>
      )}
      {isImporting && <ImportDialog onClose={() => setIsImporting(false)} />}
    </ListLayout>
  );
}

function Adjustments({
  rows,
  view,
  selectedId,
  onSelect,
}: {
  rows: AdjustmentRow[];
  view: string;
  selectedId?: string;
  onSelect: (id: string) => void;
}) {
  return (
    <DataTable
      rows={rows}
      number={({ receipt }) => receipt.patientNumber}
      title={({ receipt }) => receipt.patientName}
      titleHeader="患者"
      detail={({ receipt, notice }) => `${formatMonth(receipt.treatmentMonth)}診療　${receipt.scope}　${notice.kind}`}
      selectedId={selectedId}
      onSelect={onSelect}
      empty={`${view}の通知はありません。`}
      columns={[
        {
          header: "項目",
          width: "w-32",
          wrap: true,
          cell: ({ adjustment, insurer }) => adjustment.itemName ?? (insurer ? "保険の変更" : "―"),
        },
        {
          header: "点数",
          width: "w-16",
          align: "right",
          cell: ({ adjustment: { pointDifference } }) =>
            pointDifference === 0 ? (
              "―"
            ) : (
              <strong className={pointDifference < 0 ? "text-problem" : undefined}>
                {formatNumber(pointDifference)}
              </strong>
            ),
        },
        {
          header: "理由",
          width: "w-44",
          wrap: true,
          cell: ({ adjustment }) => [adjustment.reasonCode, adjustment.reason].filter(Boolean).join("　"),
        },
        {
          header: "対応",
          width: "w-32",
          cell: ({ adjustment, receipt }) =>
            receipt.receipt ? (
              <Badge variant={DECISION_VARIANT[adjustment.decision]}>{adjustment.decision}</Badge>
            ) : (
              <Badge variant="problem">未対応</Badge>
            ),
        },
      ]}
    />
  );
}

function ImportDialog({ onClose }: { onClose: () => void }) {
  const act = useAction();
  const query = useData(AVAILABLE, {});
  return (
    <OnlineFilesDialog
      title="通知を取り込む"
      description="元のレセプトと対応させて、患者ごとの変更箇所を一覧にします。"
      query={query}
      offers={query.data?.availableReviewNotices ?? []}
      columns={[
        { header: "種類", width: "w-40", cell: ({ kind }) => kind },
        { header: "提出先", width: "w-28", cell: ({ payer }) => payer },
        { header: "請求月", width: "w-26", cell: ({ claimMonth }) => formatMonth(claimMonth) },
      ]}
      accept=".csv,.txt,.uke,.UKE,text/plain"
      onDownload={async (id) => (await act(DOWNLOAD, { id }, [])).downloadReviewNotice.storageKey}
      onImport={(storageKey) => act(IMPORT, { storageKey })}
      onClose={onClose}
    />
  );
}
