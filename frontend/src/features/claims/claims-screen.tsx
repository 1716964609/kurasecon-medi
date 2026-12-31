"use client";

import { useRouter } from "next/navigation";
import { useEffect, useEffectEvent, useState } from "react";
import { DataTable } from "@/components/data-table";
import { FilterSelect } from "@/components/filter-select";
import { FormDialog, YES } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { ReceiptsQuery } from "@/gql/graphql";
import { addMonths, formatMonth, formatShortDate } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { matchesSearch } from "@/lib/search";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { ALL, useUrlFilters } from "@/lib/use-url-filters";
import { AccidentDialog } from "./accident-dialog";
import { ClaimsMenu } from "./claims-menu";
import { ReceiptPreview } from "./receipt-preview";
import { ReceiptProblems } from "./receipt-problems";
import { HOLD, isHeld, PAYERS, type ReceiptRow } from "./receipts";
import { WithdrawDialog } from "./withdrawals";

const RECEIPTS = graphql(`
  query Receipts($claimMonth: String!) {
    receipts(claimMonth: $claimMonth) {
      receipts {
        ...ReceiptFields
      }
      otherProblems {
        patient {
          id
          name
        }
        problem {
          ...ReceiptProblemFields
        }
      }
    }
    heldReceipts {
      ...ReceiptFields
    }
  }
`);

/** 会計の最新の内容で、レセプトを作り直す */
const OPEN = graphql(`
  mutation OpenReceipts($claimMonth: String!) {
    openReceipts(claimMonth: $claimMonth) {
      claimMonth
    }
  }
`);

const RELEASE = graphql(`
  mutation ReleaseReceipt($id: Long!, $claimMonth: String!, $insuranceConfirmed: Boolean) {
    releaseReceipt(id: $id, claimMonth: $claimMonth, insuranceConfirmed: $insuranceConfirmed) {
      claimMonth
    }
  }
`);

const VIEWS = ["すべて", "点検が必要", "保留中"] as const;

/** S22 レセプト一覧（UC-068、UC-070、UC-072） */
export function ClaimsScreen() {
  const now = useNow();
  return now && <Claims thisMonth={now.slice(0, 7)} />;
}

function Claims({ thisMonth }: { thisMonth: string }) {
  const router = useRouter();
  const act = useAction();
  const opening = useSubmit();
  const { isSending, reasons, submit, clear } = useSubmit();
  const { params, setParam } = useUrlFilters();
  const [keyword, setKeyword] = useState("");
  const [dialog, setDialog] = useState<"プレビュー" | "労災" | "解除" | "取下げ" | null>(null);

  const month = params.get("month") ?? thisMonth;
  const view = VIEWS.find((v) => v === params.get("view")) ?? VIEWS[0];
  const payer = params.get("payer") ?? ALL;
  const scope = params.get("scope") ?? ALL;
  const query = useData(RECEIPTS, { claimMonth: month });

  // 開くたびに、会計と傷病名の最新の内容から作り直す（UC-068 の手順 1）
  const reopen = useEffectEvent(() => opening.submit(() => act(OPEN, { claimMonth: month })));
  useEffect(() => {
    reopen();
  }, [month]);

  const isShown = ({ patient, receipt, payer: to }: ReceiptRow) =>
    (payer === ALL || to === payer) &&
    (scope === ALL || receipt.scope === scope) &&
    matchesSearch(keyword, patient.patientNumber, patient.name, patient.kana);
  const inMonth = (query.data?.receipts.receipts ?? []).filter(isShown);
  // 保留したものは、診療月にかかわらず、すべて出す（UC-070）
  const candidates = {
    すべて: inMonth,
    点検が必要: inMonth.filter((row) => row.problems.length > 0 && !isHeld(row)),
    保留中: (query.data?.heldReceipts ?? []).filter(isShown),
  };
  const rows = candidates[view].map((row) => ({ ...row, id: String(row.receipt.id) }));
  const selected = rows.find((row) => row.id === params.get("selected"));

  function show(name: string, value: string | null) {
    clear();
    setParam(name, value);
  }

  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだレセプト"
      menu={
        <>
          <ClaimsMenu current="レセプト一覧" />
          {VIEWS.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={query.data && candidates[label].length}
              selected={view === label}
              onSelect={() => show("view", label)}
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
          <Input
            type="month"
            aria-label="請求年月"
            className="bg-background"
            value={month}
            onChange={(event) => event.target.value && show("month", event.target.value)}
          />
          <FilterSelect label="提出先" value={payer} options={PAYERS} onChange={(value) => show("payer", value)} />
          <FilterSelect
            label="入外"
            value={scope}
            options={["外来", "入院"]}
            onChange={(value) => show("scope", value)}
          />
        </>
      }
      panel={
        selected ? (
          <SelectedReceipt
            row={selected}
            isSending={isSending}
            reasons={reasons}
            onOpen={setDialog}
            onHold={() => submit(() => act(HOLD, { id: selected.receipt.id }))}
            onGo={(tab) => router.push(`/patients/${selected.patient.id}/${tab}`)}
          />
        ) : (
          <p className="px-1 text-muted-foreground">一覧からレセプトを選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle
        title={view === "保留中" ? "保留中のレセプト" : `${formatMonth(month)}の請求`}
        note={
          query.data &&
          `${rows.length}件${view === "保留中" ? "" : `　締切は ${formatShortDate(`${month}-10`)}。週末でも延びません`}`
        }
      >
        {view !== "保留中" && (
          <Button
            variant="secondary"
            disabled={opening.isSending}
            onClick={() => opening.submit(() => act(OPEN, { claimMonth: month }))}
          >
            {opening.isSending ? "作り直しています" : "最新の会計で作り直す"}
          </Button>
        )}
      </ScreenTitle>
      <div className="mb-4 flex flex-col gap-2.5 empty:hidden">
        <Refusal reasons={opening.reasons} />
        {view !== "保留中" && <OtherProblems problems={query.data?.receipts.otherProblems ?? []} />}
      </div>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={({ patient }) => patient.name}
            titleHeader="患者"
            detail={({ patient }) => patient.patientNumber}
            selectedId={selected?.id}
            onSelect={(id) => show("selected", id)}
            empty={opening.isSending ? "作り直しています。" : "この条件に合うレセプトはありません。"}
            columns={[
              {
                header: "診療月",
                width: "w-26",
                cell: ({ receipt }) => formatMonth(receipt.treatmentMonth),
              },
              { header: "入外", width: "w-14", cell: ({ receipt }) => receipt.scope },
              { header: "保険", width: "w-32", cell: (row) => row.insuranceName },
              { header: "日数", width: "w-14", align: "right", cell: ({ receipt }) => receipt.actualDays },
              {
                header: "点数",
                width: "w-20",
                align: "right",
                cell: ({ receipt }) => formatNumber(receipt.totalPoints),
              },
              { header: "状態", width: "w-40", cell: (row) => <ReceiptState row={row} /> },
            ]}
          />
        )}
      </Loaded>
      {selected && dialog === "プレビュー" && <ReceiptPreview row={selected} onClose={() => setDialog(null)} />}
      {selected && dialog === "労災" && <AccidentDialog row={selected} onClose={() => setDialog(null)} />}
      {selected && dialog === "取下げ" && (
        <WithdrawDialog
          row={selected}
          onDone={() => router.push("/claims/notices?view=取下げ")}
          onClose={() => setDialog(null)}
        />
      )}
      {selected && dialog === "解除" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="保留を解除"
          description="どの月の請求に入れるかを選びます。"
          fields={[
            { name: "claimMonth", label: "請求年月", type: "month", required: true },
            {
              name: "isConfirmed",
              label: "変わった保険を確認した",
              type: "check",
              when: () => selected.receipt.status === "システム保留",
            },
          ]}
          initial={{ claimMonth: thisMonth }}
          action="解除する"
          onSave={async ({ claimMonth, isConfirmed }) => {
            await act(RELEASE, { id: selected.receipt.id, claimMonth, insuranceConfirmed: isConfirmed === YES });
            setDialog(null);
          }}
        />
      )}
    </ListLayout>
  );
}

function ReceiptState({ row }: { row: ReceiptRow }) {
  const { problems, receipt } = row;
  if (isHeld(row)) return <Badge variant="outline">{receipt.status}</Badge>;
  if (problems.length === 0) return <Badge variant="done">問題なし</Badge>;
  return (
    <Badge variant={problems.some(({ blocksClaim }) => blocksClaim) ? "problem" : "pending"}>
      {problems[0].kind}
      {problems.length > 1 && ` ほか ${problems.length - 1}`}
    </Badge>
  );
}

type OtherProblem = ReceiptsQuery["receipts"]["otherProblems"][number];

/** まだレセプトになっていない受診と入院。種類ごとに、患者をまとめる */
function OtherProblems({ problems }: { problems: OtherProblem[] }) {
  const kinds = [...new Set(problems.map(({ problem }) => problem.kind))];
  return kinds.map((kind) => {
    const found = problems.filter(({ problem }) => problem.kind === kind);
    return (
      <Notice key={kind} tone="pending" title={`まだ一覧にない患者がいます：${kind}`}>
        {[...new Set(found.map(({ patient }) => patient.name))].join("、")}
      </Notice>
    );
  });
}

function SelectedReceipt({
  row,
  isSending,
  reasons,
  onOpen,
  onHold,
  onGo,
}: {
  row: ReceiptRow;
  isSending: boolean;
  reasons: string[];
  onOpen: (dialog: "プレビュー" | "労災" | "解除" | "取下げ") => void;
  onHold: () => void;
  onGo: (tab: "diseases" | "billing" | "profile") => void;
}) {
  const { patient, receipt, insuranceName, claimMonth, specialNotes, problems, payer } = row;
  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{patient.name}</h2>
        <p className="text-xs text-muted-foreground">
          {patient.patientNumber}
          <br />
          {formatMonth(receipt.treatmentMonth)}診療　{receipt.scope}　{insuranceName}
          {claimMonth !== addMonths(`${receipt.treatmentMonth}-01`, 1).slice(0, 7) && (
            <>
              <br />
              月遅れで {formatMonth(claimMonth)} に請求
            </>
          )}
          {specialNotes.length > 0 && (
            <>
              <br />
              特記事項　{specialNotes.join("、")}
            </>
          )}
        </p>
      </div>
      {receipt.status === "システム保留" && (
        <Notice tone="problem" title="保険が変わりました">
          保険を確かめてから、保留を解除してください。
        </Notice>
      )}
      <ReceiptProblems problems={problems} />
      <Refusal reasons={reasons} />
      <ActionGroup>
        <ActionItem onClick={() => onOpen("プレビュー")}>プレビュー</ActionItem>
        {payer === "労災" && <ActionItem onClick={() => onOpen("労災")}>労災の当月の情報</ActionItem>}
        {isHeld(row) ? (
          <ActionItem onClick={() => onOpen("解除")}>保留を解除</ActionItem>
        ) : (
          <ActionItem disabled={isSending} onClick={onHold}>
            保留にする
          </ActionItem>
        )}
        {payer !== "労災" && <ActionItem onClick={() => onOpen("取下げ")}>受理された請求を取り下げる</ActionItem>}
      </ActionGroup>
      <ActionGroup>
        <ActionItem onClick={() => onGo("diseases")}>傷病名を直す</ActionItem>
        <ActionItem onClick={() => onGo("billing")}>会計を直す</ActionItem>
        <ActionItem onClick={() => onGo("profile")}>保険を直す</ActionItem>
      </ActionGroup>
    </>
  );
}
