"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable } from "@/components/data-table";
import { FilterSelect } from "@/components/filter-select";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { ClaimsMenu } from "@/features/claims/claims-menu";
import { graphql } from "@/gql";
import { formatMonth, formatShortDate } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { matchesSearch } from "@/lib/search";
import { useNow } from "@/lib/use-now";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { ContactDialog } from "./accident-dialogs";
import { insurerOptions, usePatientAccidents } from "./accidents";
import { DELAY_TONE, STATEMENT_VARIANT } from "./labels";
import { MailingPrint } from "./mailing-print";
import { isWaiting, PaymentDialog, ShortfallDialog, type Claim } from "./payment-dialogs";
import { RECORD_SENT, StatementDialog } from "./statement-dialog";
import { monthKey, statementInput } from "./statements";

const CLAIMS = graphql(`
  query InsurerClaims {
    insurerClaims {
      isLate
      claimNumber
      patient {
        id
        patientNumber
        name
        kana
      }
      accident {
        id
      }
      insurer {
        id
        name
      }
      month {
        ...AccidentMonthFields
      }
    }
  }
`);

const CONFIRM_ALL = graphql(`
  mutation ConfirmAccidentStatements($inputs: [AccidentStatementInput!]!) {
    confirmAccidentStatements(inputs: $inputs) {
      paymentRouteId
      scope
      periodStart
      reasons
    }
  }
`);

const CANCEL_PAYMENT = graphql(`
  mutation CancelInsurerPayment($id: Long!) {
    cancelInsurerPayment(id: $id) {
      payment {
        id
      }
    }
  }
`);

const VIEWS = ["送る前", "入金待ち", "入金の遅れ", "差額あり", "入金済", ALL] as const;
type View = (typeof VIEWS)[number];
/** 「すべて」は URL から消える値なので、別の言葉で入れる */
const EVERY = "全部";

type Row = Claim & { id: string };
type Collection = NonNullable<Claim["month"]["collection"]>;
type Payment = Collection["payments"][number];
type Dialog =
  | { kind: "入金"; claim?: Claim }
  | { kind: "明細書" | "差額" | "連絡"; claim: Claim }
  | { kind: "まとめて" | "印刷" | "送付" }
  | { kind: "入金を取り消す"; payment: Payment };

const amountsOf = ({ month }: Claim) => {
  const billed = Number(month.billedAmount);
  const paid = Number(month.collection?.paidAmount ?? 0);
  return { billed, paid, rest: billed - paid };
};

function isIn(row: Claim, view: View) {
  const { statement, collection } = row.month;
  switch (view) {
    case "送る前":
      return !statement || statement.status === "確定";
    case "入金待ち":
      return isWaiting(row);
    case "入金の遅れ":
      return !!collection?.delay;
    case "差額あり":
      return (
        !!collection?.needsHandling ||
        (statement?.shortfallHandling === "再請求する" && Number(collection?.remainingAmount) > 0)
      );
    case "入金済":
      return !!statement?.sentOn && Number(collection?.remainingAmount) === 0;
    default:
      return true;
  }
}

/** S42 保険会社への請求（UC-084、UC-085、UC-087） */
export function InsurerClaimsScreen() {
  const act = useAction();
  const query = useData(CLAIMS, {});
  const today = useNow()?.slice(0, 10) ?? "";
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");
  const [checked, setChecked] = useState<string[]>([]);
  const [dialog, setDialog] = useState<Dialog | null>(null);
  /** まとめて作ったときに、作れなかったもの */
  const [failures, setFailures] = useState<{ name: string; reasons: string[] }[]>([]);
  const close = () => setDialog(null);

  const view = params.get("view") === EVERY ? ALL : (VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0]);
  const insurerId = params.get("insurer") ?? ALL;
  const month = params.get("month") ?? ALL;
  // 診療中の月は、まだ請求できない
  const all: Row[] = (query.data?.insurerClaims ?? [])
    .filter((claim) => claim.month.statement || !claim.month.isOngoing)
    .map((claim) => ({ ...claim, id: monthKey(claim.month) }))
    .toSorted((a, b) => (b.month.collection?.lateDays ?? 0) - (a.month.collection?.lateDays ?? 0));
  const candidates = all
    .filter(({ insurer }) => insurerId === ALL || String(insurer.id) === insurerId)
    .filter((row) => month === ALL || row.month.treatmentMonth === month)
    .filter(({ patient }) => matchesSearch(keyword, patient.patientNumber, patient.name, patient.kana ?? ""));
  const rows = candidates.filter((row) => isIn(row, view));
  const selected = candidates.find((row) => row.id === params.get("selected"));
  const chosen = view === "送る前" ? rows.filter((row) => checked.includes(row.id)) : [];
  const ready = chosen.filter((row) => !row.month.statement && row.month.missing.length === 0);
  const toSend = chosen.flatMap(({ month: { statement } }) => (statement ? [statement.id] : []));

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
            options={[...new Set(all.map((row) => row.month.treatmentMonth))]
              .toSorted()
              .toReversed()
              .map((value) => ({ value, label: formatMonth(value) }))}
            onChange={(value) => setParam("month", value)}
          />
          <FilterSelect
            label="保険会社"
            value={insurerId}
            options={[...new Map(all.map(({ insurer }) => [insurer.id, insurer.name]))].map(([id, name]) => ({
              value: String(id),
              label: name,
            }))}
            onChange={(value) => setParam("insurer", value)}
          />
        </>
      }
      panel={
        selected ? (
          <ClaimPanel claim={selected} onOpen={setDialog} />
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
          <>
            {toSend.length > 0 && (
              <>
                <Button variant="secondary" onClick={() => setDialog({ kind: "印刷" })}>
                  送付状と印刷（{toSend.length}件）
                </Button>
                <Button variant="secondary" onClick={() => setDialog({ kind: "送付" })}>
                  送付日を登録
                </Button>
              </>
            )}
            <Button variant="secondary" disabled={ready.length === 0} onClick={() => setDialog({ kind: "まとめて" })}>
              まとめて作る{ready.length > 0 && `（${ready.length}件）`}
            </Button>
          </>
        )}
        <Button disabled={!all.some(isWaiting)} onClick={() => setDialog({ kind: "入金" })}>
          入金を登録
        </Button>
      </ScreenTitle>
      {failures.length > 0 && (
        <Notice
          tone="problem"
          title={`${failures.length} 件は作れませんでした`}
          action="閉じる"
          onAction={() => setFailures([])}
          className="mb-4"
        >
          {failures.map(({ name, reasons }) => (
            <p key={name}>
              {name}：{reasons.join("。")}。
            </p>
          ))}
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
            checked={view === "送る前" ? checked : undefined}
            onCheck={setChecked}
            empty="この条件に合う請求はありません。"
            columns={[
              { header: "診療月", width: "w-24", cell: (row) => formatMonth(row.month.treatmentMonth) },
              { header: "入外", width: "w-14", cell: (row) => row.month.scope },
              { header: "保険会社", width: "w-33", cell: ({ insurer }) => insurer.name },
              {
                header: "請求額",
                width: "w-24",
                align: "right",
                cell: (row) => formatYen(Number(row.month.billedAmount)),
              },
              // 送る前は、予定日がまだない
              ...(view === "送る前"
                ? []
                : [
                    {
                      header: "予定日",
                      width: "w-22",
                      cell: ({ month: { statement } }: Row) =>
                        statement?.dueOn ? formatShortDate(statement.dueOn) : "―",
                    },
                  ]),
              { header: "状態", width: "w-32", wrap: true, cell: (row) => <State claim={row} /> },
            ]}
          />
        )}
      </Loaded>

      {dialog?.kind === "明細書" && (
        <StatementDialog
          month={dialog.claim.month}
          patientId={dialog.claim.patient.id}
          today={today}
          onConfirm={(id) => setParam("selected", `s${id}`)}
          onClose={close}
        />
      )}
      {dialog?.kind === "入金" && <PaymentDialog claims={all} claim={dialog.claim} today={today} onClose={close} />}
      {dialog?.kind === "差額" && <ShortfallDialog claim={dialog.claim} onClose={close} />}
      {dialog?.kind === "連絡" && <ClaimContactDialog claim={dialog.claim} onClose={close} />}
      {dialog?.kind === "印刷" && <MailingPrint statementIds={toSend} onClose={close} />}
      {dialog?.kind === "送付" && (
        <FormDialog
          open
          onOpenChange={close}
          title={`${toSend.length} 件を保険会社に送った日`}
          description="入金予定日は、送付日の翌月末日になります。"
          fields={[{ name: "on", label: "日付", type: "date", required: true }]}
          initial={{ on: today }}
          onSave={async ({ on }) => {
            for (const id of toSend) await act(RECORD_SENT, { id, on }, []);
            await query.refetch();
            setChecked([]);
            close();
          }}
        />
      )}
      <ConfirmDialog
        open={dialog?.kind === "まとめて"}
        onOpenChange={close}
        title={`明細書を ${ready.length} 件作りますか`}
        description={
          chosen.length > ready.length + toSend.length
            ? `選んだうち ${chosen.length - ready.length - toSend.length} 件は、書類がそろっていないので作りません。`
            : "確定した明細書は変えられません。会計が変わったら、新しい版を作ります。"
        }
        action="作る"
        onConfirm={async () => {
          const { confirmAccidentStatements: results } = await act(CONFIRM_ALL, {
            inputs: ready.map((row) => statementInput(row.month)),
          });
          setFailures(
            results.flatMap(({ reasons }, index) =>
              reasons.length > 0
                ? [{ name: `${ready[index].patient.name} ${formatMonth(ready[index].month.treatmentMonth)}`, reasons }]
                : [],
            ),
          );
          setChecked([]);
        }}
      />
      <ConfirmDialog
        open={dialog?.kind === "入金を取り消す"}
        onOpenChange={close}
        title="入金を取り消しますか"
        description={
          dialog?.kind === "入金を取り消す" &&
          `${formatShortDate(dialog.payment.payment.paidOn)} の入金を取り消します。同じ振込で割り当てた、ほかの明細書の分も一緒に取り消します。記録は残り、明細書の状態は元に戻ります。`
        }
        action="取り消す"
        onConfirm={() => dialog?.kind === "入金を取り消す" && act(CANCEL_PAYMENT, { id: dialog.payment.payment.id })}
      />
    </ListLayout>
  );
}

function ClaimPanel({ claim, onOpen }: { claim: Claim; onOpen: (dialog: Dialog) => void }) {
  const router = useRouter();
  const { patient, accident, insurer, month, isLate } = claim;
  const { statement, collection, missing } = month;
  const { billed, paid, rest } = amountsOf(claim);
  const difference = rest < 0 ? "過入" : "差額";
  const payments = (collection?.payments ?? []).filter(({ amount }) => Number(amount) > 0);
  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{patient.name}</h2>
        <p className="text-xs text-muted-foreground">
          {patient.patientNumber}
          <br />
          {formatMonth(month.treatmentMonth)}分　{month.scope}
          <br />
          {insurer.name}
          {claim.claimNumber && `　${claim.claimNumber}`}
        </p>
      </div>
      {missing.map(({ kind, message, assignee }) => (
        <Notice key={kind} tone="pending" title={kind}>
          {message}。担当は{assignee}です。
        </Notice>
      ))}
      {isLate && (
        <Notice tone="pending" title="送る期限を過ぎています">
          診療月の翌月末までに送ることになっています。
        </Notice>
      )}
      {statement?.needsRevision && (
        <Notice tone="problem" title="請求後変更">
          確定した後に会計が変わりました。明細書を開いて、新しい版を作ってください。
        </Notice>
      )}
      {collection?.delay && (
        <Notice tone={DELAY_TONE[collection.delay]} title={`${collection.lateDays} 日遅れ`}>
          保険会社に問い合わせて、内容を記録してください。
        </Notice>
      )}
      {paid > 0 && (
        <dl className="flex flex-col gap-1 rounded-lg bg-background px-3.5 py-3">
          <Amount label="請求額" value={billed} />
          <Amount label="入金額" value={paid} />
          {rest !== 0 && <Amount label={difference} value={Math.abs(rest)} strong />}
        </dl>
      )}
      {statement?.shortfallHandling && (
        <Notice tone="info" title={`${difference}：${statement.shortfallHandling}`}>
          {statement.shortfallReason}
        </Notice>
      )}
      <ActionGroup>
        <ActionItem className="font-bold" onClick={() => onOpen({ kind: "明細書", claim })}>
          {statement ? "明細書を開く" : "明細書を作る"}
        </ActionItem>
        {isWaiting(claim) && <ActionItem onClick={() => onOpen({ kind: "入金", claim })}>入金を登録</ActionItem>}
        {paid > 0 && rest !== 0 && (
          <ActionItem onClick={() => onOpen({ kind: "差額", claim })}>
            {rest < 0 ? "多く入った分の扱い" : "差額の扱い"}を{statement?.shortfallHandling ? "直す" : "決める"}
          </ActionItem>
        )}
        <ActionItem onClick={() => onOpen({ kind: "連絡", claim })}>連絡を記録</ActionItem>
      </ActionGroup>
      <ActionGroup>
        <ActionItem onClick={() => router.push(`/patients/${patient.id}/accidents?accident=${accident.id}`)}>
          患者の交通事故を開く
        </ActionItem>
        <ActionItem onClick={() => router.push(`/patients/${patient.id}/billing`)}>会計を開く</ActionItem>
      </ActionGroup>
      {payments.length > 0 && (
        <section aria-label="入金の記録" className="rounded-lg bg-background px-3.5 py-2">
          <h3 className="font-bold">入金の記録</h3>
          <ul className="divide-y">
            {payments.map((payment) => (
              <li key={payment.payment.id} className="py-1.5">
                <span className="flex justify-between">
                  {formatShortDate(payment.payment.paidOn)}
                  <span className={payment.isCanceled ? "text-muted-foreground line-through" : undefined}>
                    {formatYen(Number(payment.amount))}
                  </span>
                </span>
                {payment.isCanceled ? (
                  <span className="text-xs text-muted-foreground">取り消し済み</span>
                ) : (
                  <Button
                    variant="ghost"
                    size="xs"
                    className="-ml-2 text-muted-foreground"
                    onClick={() => onOpen({ kind: "入金を取り消す", payment })}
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
  );
}

function ClaimContactDialog({ claim: { patient, accident }, onClose }: { claim: Claim; onClose: () => void }) {
  const now = useNow();
  const view = usePatientAccidents(patient.id).data?.patientTrafficAccidents.find((v) => v.accident.id === accident.id);
  return (
    now &&
    view && <ContactDialog accidentId={accident.id} insurers={insurerOptions(view)} now={now} onClose={onClose} />
  );
}

function State({ claim: { month, isLate } }: { claim: Claim }) {
  const { statement, collection, missing } = month;
  if (!statement) {
    return (
      <span className="flex flex-wrap gap-1">
        {missing.map(({ kind }) => (
          <Badge key={kind} variant="pending">
            {kind}
          </Badge>
        ))}
        {missing.length === 0 && <Badge variant="accent">作れます</Badge>}
        {isLate && <Badge variant="pending">期限を過ぎた</Badge>}
      </span>
    );
  }
  if (statement.needsRevision) return <Badge variant="problem">請求後変更</Badge>;
  if (collection?.delay) return <Badge variant={DELAY_TONE[collection.delay]}>{collection.lateDays} 日遅れ</Badge>;
  return <Badge variant={STATEMENT_VARIANT[statement.status]}>{statement.status}</Badge>;
}

function Amount({ label, value, strong }: { label: string; value: number; strong?: boolean }) {
  return (
    <div className="flex justify-between">
      <dt className="text-muted-foreground">{label}</dt>
      <dd className={strong ? "font-bold text-problem" : "font-medium"}>{formatYen(value)}</dd>
    </div>
  );
}
