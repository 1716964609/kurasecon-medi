"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { FilterSelect } from "@/components/filter-select";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { STATEMENT_VARIANT } from "@/features/accidents/labels";
import type { InsurerPayment, Statement } from "@/features/accidents/types";
import type { FakeData } from "@/fake/data";
import { useFakeStore } from "@/fake/store";
import { ClaimsMenu } from "@/fake/screens/claims/claims-menu";
import { formatMonth, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { matchesSearch } from "@/lib/search";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { insurerNameOf } from "./combination";
import { ContactDialog } from "./dialogs";
import { PaymentDialog, ShortfallDialog } from "./payment-dialogs";
import { StatementDialog } from "./statement-dialog";
import {
  buildStatement,
  isLive,
  isWaiting,
  delayTone,
  overdueDays,
  paidOf,
  pendingDrafts,
  revisedDraft,
  type StatementDraft,
} from "./statements";
import { useAccidents } from "./use-accidents";

const VIEWS = ["送る前", "入金待ち", "入金の遅れ", "差額あり", "入金済", ALL] as const;
type View = (typeof VIEWS)[number];
/** 「すべて」は URL から消える値なので、別の言葉で入れる */
const EVERY = "全部";

type Row = {
  id: string;
  patientId: string;
  accidentId: string;
  accidentInsurerId?: string;
  month: string;
  scope: string;
  amount: number;
  draft?: StatementDraft;
  statement?: Statement;
  overdue: number;
  paid: number;
  isRevised: boolean;
};

/** 保険会社に請求するもの。患者に渡すだけのものは入れない */
function rowsOf(data: FakeData): Row[] {
  return [
    ...data.accidents.flatMap((accident) =>
      pendingDrafts(data, accident)
        .filter((draft) => !draft.isOngoing)
        .filter(({ route }) => route.method === "一括対応" || route.copaymentPayer === "保険会社")
        .map((draft): Row => ({
          id: draft.key,
          patientId: accident.patientId,
          accidentId: accident.id,
          accidentInsurerId: draft.route.accidentInsurerId,
          month: draft.month,
          scope: draft.scope,
          amount: buildStatement(data, draft).billedAmount,
          draft,
          overdue: 0,
          paid: 0,
          isRevised: false,
        })),
    ),
    ...data.statements
      .filter((s) => isLive(s) && s.accidentInsurerId)
      .map((statement): Row => ({
        id: `s${statement.id}`,
        patientId: data.accidents.find((a) => a.id === statement.accidentId)!.patientId,
        accidentId: statement.accidentId,
        accidentInsurerId: statement.accidentInsurerId,
        month: statement.periodStart.slice(0, 7),
        scope: statement.scope,
        amount: statement.billedAmount,
        statement,
        overdue: overdueDays(data, statement),
        paid: paidOf(data, statement.id),
        isRevised: revisedDraft(data, statement) !== undefined,
      })),
  ].sort((a, b) => b.overdue - a.overdue || a.month.localeCompare(b.month));
}

function isIn(row: Row, view: View) {
  const status = row.statement?.status;
  switch (view) {
    case "送る前":
      return !status || status === "確定";
    case "入金待ち":
      return !!row.statement && isWaiting(row.statement);
    case "入金の遅れ":
      return row.overdue > 0;
    case "差額あり":
      return status === "一部入金" || (row.paid > row.amount && !row.statement?.shortfallHandling);
    case "入金済":
      return status === "入金済";
    default:
      return true;
  }
}

/** S42 保険会社への請求（UC-084、UC-085、UC-087） */
export function InsurerClaimsScreen() {
  const { data } = useFakeStore();
  const router = useRouter();
  const { confirmStatements, cancelPayment, isShortfallPaid } = useAccidents();
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");
  const [checked, setChecked] = useState<string[]>([]);
  const [dialog, setDialog] = useState<"入金" | "差額" | "連絡" | "まとめて" | null>(null);
  /** 開いた明細書。確定すると一覧の行が変わるので、選んだ行とは別に持つ */
  const [sheet, setSheet] = useState<Pick<Row, "draft" | "statement"> | null>(null);
  const [canceling, setCanceling] = useState<InsurerPayment | null>(null);

  const view = params.get("view") === EVERY ? ALL : (VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0]);
  const insurerId = params.get("insurer") ?? ALL;
  const month = params.get("month") ?? ALL;
  const all = rowsOf(data);
  const patientOf = (row: Row) => data.patients.find((p) => p.id === row.patientId)!;
  const insurerIdOf = (row: Row) => data.accidentInsurers.find((i) => i.id === row.accidentInsurerId)?.insurerId;

  const candidates = all
    .filter((row) => insurerId === ALL || insurerIdOf(row) === insurerId)
    .filter((row) => month === ALL || row.month === month)
    .filter((row) => matchesSearch(keyword, patientOf(row).patientNumber, patientOf(row).name, patientOf(row).kana));
  const rows = candidates.filter((row) => isIn(row, view));
  const selected = candidates.find((row) => row.id === params.get("selected"));
  const ready = rows.filter((row) => checked.includes(row.id) && row.draft?.missing.length === 0);
  const payments = selected?.statement
    ? data.insurerPayments.filter((p) => p.allocations.some((a) => a.statementId === selected.statement!.id))
    : [];

  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだ請求"
      menu={
        <>
          <ClaimsMenu current="保険会社への請求" />
          {VIEWS.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={candidates.filter((row) => isIn(row, label)).length}
              selected={view === label}
              onSelect={() => {
                setParam("view", label === VIEWS[0] ? null : label === ALL ? EVERY : label);
                setChecked([]);
              }}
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
            label="診療月"
            value={month}
            options={[...new Set(all.map((row) => row.month))]
              .sort()
              .reverse()
              .map((value) => ({ value, label: formatMonth(value) }))}
            onChange={(value) => setParam("month", value)}
          />
          <FilterSelect
            label="保険会社"
            value={insurerId}
            options={data.autoInsurers.map((i) => ({ value: i.id, label: i.name }))}
            onChange={(value) => setParam("insurer", value)}
          />
        </>
      }
      panel={
        selected ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{patientOf(selected).name}</h2>
              <p className="text-xs text-muted-foreground">
                {patientOf(selected).patientNumber}
                <br />
                {formatMonth(selected.month)}分　{selected.scope}
                <br />
                {insurerNameOf(data, selected.accidentInsurerId)}
              </p>
            </div>
            {selected.draft?.missing.map((item) => (
              <Notice key={item} tone="pending" title={item}>
                {item === "会計が未確定"
                  ? "患者の会計で確定してください。"
                  : item === "同意書がない"
                    ? "患者の交通事故の画面で、同意書を登録してください。"
                    : "医師に診断書を頼んでください。"}
              </Notice>
            ))}
            {selected.isRevised && (
              <Notice tone="problem" title="請求後変更">
                確定した後に会計が変わりました。明細書を開いて、新しい版を作ってください。
              </Notice>
            )}
            {selected.overdue > 0 && (
              <Notice tone={delayTone(selected.overdue)} title={`${selected.overdue} 日遅れ`}>
                保険会社に問い合わせて、内容を記録してください。
              </Notice>
            )}
            {selected.statement && selected.paid > 0 && (
              <dl className="flex flex-col gap-1 rounded-lg bg-background px-3.5 py-3">
                <Amount label="請求額" value={selected.amount} />
                <Amount label="入金額" value={selected.paid} />
                {selected.amount !== selected.paid && (
                  <Amount
                    label={selected.amount > selected.paid ? "差額" : "過入"}
                    value={Math.abs(selected.amount - selected.paid)}
                    strong
                  />
                )}
              </dl>
            )}
            {selected.statement?.shortfallHandling && (
              <Notice
                tone="info"
                title={`${selected.amount < selected.paid ? "過入" : "差額"}：${selected.statement.shortfallHandling}`}
              >
                {selected.statement.shortfallReason}
              </Notice>
            )}
            <ActionGroup>
              <ActionItem className="font-bold" onClick={() => setSheet(selected)}>
                {selected.draft ? "明細書を作る" : "明細書を開く"}
              </ActionItem>
              {selected.statement && isWaiting(selected.statement) && (
                <ActionItem onClick={() => setDialog("入金")}>入金を登録</ActionItem>
              )}
              {needsShortfallHandling(selected) && (
                <ActionItem onClick={() => setDialog("差額")}>
                  {selected.amount < selected.paid ? "多く入った分の扱いを決める" : "差額の扱いを決める"}
                </ActionItem>
              )}
              <ActionItem onClick={() => setDialog("連絡")}>連絡を記録</ActionItem>
            </ActionGroup>
            <ActionGroup>
              <ActionItem
                onClick={() => router.push(`/patients/${selected.patientId}/accidents?accident=${selected.accidentId}`)}
              >
                患者の交通事故を開く
              </ActionItem>
              <ActionItem onClick={() => router.push(`/patients/${selected.patientId}/billing`)}>会計を開く</ActionItem>
            </ActionGroup>
            {payments.length > 0 && (
              <section aria-label="入金の記録" className="rounded-lg bg-background px-3.5 py-2">
                <h3 className="font-bold">入金の記録</h3>
                <ul className="divide-y">
                  {payments.map((payment) => (
                    <li key={payment.id} className="py-1.5">
                      <span className="flex justify-between">
                        {formatShortDate(payment.paidOn)}
                        <span className={payment.isCanceled ? "text-muted-foreground line-through" : undefined}>
                          {formatYen(payment.allocations.find((a) => a.statementId === selected.statement!.id)!.amount)}
                        </span>
                      </span>
                      {payment.isCanceled ? (
                        <span className="text-xs text-muted-foreground">取り消し済み</span>
                      ) : (
                        <Button
                          variant="ghost"
                          size="xs"
                          className="-ml-2 text-muted-foreground"
                          disabled={isShortfallPaid(payment)}
                          title={
                            isShortfallPaid(payment)
                              ? "患者が差額を払っています。先に、会計でその領収を取り消してください"
                              : undefined
                          }
                          onClick={() => setCanceling(payment)}
                        >
                          取り消す
                        </Button>
                      )}
                    </li>
                  ))}
                </ul>
              </section>
            )}
          </>
        ) : (
          <p className="px-1 text-muted-foreground">一覧から請求を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle
        title={view === ALL ? "保険会社への請求" : view}
        note={`${rows.length}件　診療月の翌月末までに送ります。UKE は作りません`}
      >
        {view === "送る前" && (
          <Button variant="secondary" disabled={ready.length === 0} onClick={() => setDialog("まとめて")}>
            まとめて作る{ready.length > 0 && `（${ready.length}件）`}
          </Button>
        )}
        <Button
          onClick={() => {
            setParam("selected", null);
            setDialog("入金");
          }}
        >
          入金を登録
        </Button>
      </ScreenTitle>
      <DataTable
        rows={rows}
        title={(row) => patientOf(row).name}
        titleHeader="患者"
        detail={(row) => patientOf(row).patientNumber}
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
        checked={view === "送る前" ? checked : undefined}
        onCheck={setChecked}
        empty="この条件に合う請求はありません。"
        columns={[
          { header: "診療月", width: "w-24", cell: (row) => formatMonth(row.month) },
          { header: "入外", width: "w-14", cell: (row) => row.scope },
          { header: "保険会社", width: "w-33", cell: (row) => insurerNameOf(data, row.accidentInsurerId) },
          { header: "請求額", width: "w-24", align: "right", cell: (row) => formatYen(row.amount) },
          // 送る前は、予定日がまだない
          ...(view === "送る前"
            ? []
            : [
                {
                  header: "予定日",
                  width: "w-22",
                  cell: (row: Row) => (row.statement?.dueOn ? formatShortDate(row.statement.dueOn) : "―"),
                },
              ]),
          { header: "状態", width: "w-32", wrap: true, cell: (row) => <State row={row} /> },
        ]}
      />

      {sheet && (
        <StatementDialog
          draft={sheet.draft}
          statementId={sheet.statement?.id}
          onConfirm={(id) => setParam("selected", `s${id}`)}
          onClose={() => setSheet(null)}
        />
      )}
      {dialog === "入金" && <PaymentDialog statement={selected?.statement} onClose={() => setDialog(null)} />}
      {selected?.statement && dialog === "差額" && (
        <ShortfallDialog statement={selected.statement} onClose={() => setDialog(null)} />
      )}
      {selected && dialog === "連絡" && (
        <ContactDialog accidentId={selected.accidentId} onClose={() => setDialog(null)} />
      )}
      <ConfirmDialog
        open={dialog === "まとめて"}
        onOpenChange={(open) => !open && setDialog(null)}
        title={`明細書を ${ready.length} 件作りますか`}
        description={
          checked.length > ready.length
            ? `選んだうち ${checked.length - ready.length} 件は、書類がそろっていないので作りません。`
            : "確定した明細書は変えられません。会計が変わったら、新しい版を作ります。"
        }
        action="作る"
        onConfirm={() => {
          confirmStatements(ready.map((row) => row.draft!));
          setChecked([]);
        }}
      />
      <ConfirmDialog
        open={canceling !== null}
        onOpenChange={(open) => !open && setCanceling(null)}
        title="入金を取り消しますか"
        description={
          canceling &&
          `${formatShortDate(canceling.paidOn)} の ${formatYen(canceling.amount)} を取り消します。記録は残り、明細書の状態は元に戻ります。`
        }
        action="取り消す"
        onConfirm={() => canceling && cancelPayment(canceling)}
      />
    </ListLayout>
  );
}

/** 「応じる」と「患者に請求する」は、一度決めたら終わり。「再請求する」は、後で変えられる（BR-341） */
const needsShortfallHandling = ({ paid, amount, statement }: Row) =>
  paid > 0 && paid !== amount && (!statement?.shortfallHandling || statement.shortfallHandling === "再請求する");

function State({ row }: { row: Row }) {
  if (row.draft) {
    return row.draft.missing.length > 0 ? (
      <span className="flex flex-wrap gap-1">
        {row.draft.missing.map((item) => (
          <Badge key={item} variant="pending">
            {item}
          </Badge>
        ))}
      </span>
    ) : (
      <Badge variant="accent">作れます</Badge>
    );
  }
  if (row.isRevised) return <Badge variant="problem">請求後変更</Badge>;
  if (row.overdue > 0) return <Badge variant={delayTone(row.overdue)}>{row.overdue} 日遅れ</Badge>;
  return <Badge variant={STATEMENT_VARIANT[row.statement!.status]}>{row.statement!.status}</Badge>;
}

function Amount({ label, value, strong }: { label: string; value: number; strong?: boolean }) {
  return (
    <div className="flex justify-between">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className={strong ? "font-bold text-problem" : "font-medium"}>{formatYen(value)}</dd>
    </div>
  );
}
