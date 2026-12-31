"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { useHintsStarted } from "@/features/hints/hint";
import { NewHintRuleDialog } from "@/features/hints/hint-rule-dialog";
import { graphql } from "@/gql";
import type { ReturnFilesQuery } from "@/gql/graphql";
import { formatDateTime, formatMonth, formatShortDate, toLocal } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { useUrlFilters } from "@/lib/use-url-filters";
import { ClaimsMenu } from "./claims-menu";
import { MonthRange, useMonthRange } from "./month-range";
import { OnlineFilesDialog } from "./online-files-dialog";

const RETURN_FILES = graphql(`
  query ReturnFiles($from: String!, $to: String!) {
    returnFiles(from: $from, to: $to) {
      notice
      file {
        id
        kind
        payer
        processedMonth
        uploadedAt
        submittedAt
      }
      receipts {
        receiptNumber
        patientName
        scope
        state
        treatmentMonth
        patient {
          id
          patientNumber
        }
        receipt {
          id
          status
        }
        reasons {
          id
          code
          reason
          isFixed
        }
      }
    }
  }
`);

const AVAILABLE = graphql(`
  query AvailableReturnFiles {
    availableReturnFiles {
      id
      fileName
      kind
      payer
      processedOn
      downloadableUntil
    }
  }
`);

const DOWNLOAD = graphql(`
  mutation DownloadReturnFile($id: Long!) {
    downloadReturnFile(id: $id) {
      storageKey
    }
  }
`);

const IMPORT = graphql(`
  mutation ImportReturnFile($storageKey: String!) {
    importReturnFile(storageKey: $storageKey) {
      file {
        id
      }
    }
  }
`);

const MARK = graphql(`
  mutation MarkReturnReason($id: Long!, $isFixed: Boolean!) {
    markReturnReason(id: $id, isFixed: $isFixed) {
      notice
    }
  }
`);

const RECLAIM = graphql(`
  mutation CreateReclaimFile($id: Long!, $claimMonth: String!) {
    createReclaimFile(returnFileId: $id, claimMonth: $claimMonth) {
      file {
        id
        payer
      }
    }
  }
`);

const STATE_VARIANT = { 未修正: "problem", 修正済: "done", 再請求済: "secondary", 月遅れ請求: "outline" } as const;

type Returned = ReturnFilesQuery["returnFiles"][number]["receipts"][number];

/** S24 返戻（UC-071） */
export function ReturnsScreen() {
  const now = useNow();
  return now && <Returns today={now.slice(0, 10)} />;
}

function Returns({ today }: { today: string }) {
  const router = useRouter();
  const act = useAction();
  const { params, setParam } = useUrlFilters();
  const { isSending, reasons, submit, clear } = useSubmit();
  const range = useMonthRange(today.slice(0, 7));
  const query = useData(RETURN_FILES, { from: range.from, to: range.to });
  const usesHints = useHintsStarted(today);
  const [dialog, setDialog] = useState<"取り込む" | "再請求" | null>(null);
  /** 手がかりのもとにする、返戻の理由 */
  const [makingRuleOf, setMakingRuleOf] = useState<number | null>(null);

  const files = query.data?.returnFiles ?? [];
  const current = files.find(({ file }) => String(file.id) === params.get("file")) ?? files[0];
  const rows = (current?.receipts ?? []).map((row) => ({ ...row, id: String(row.receiptNumber) }));
  const selected = rows.find(({ id }) => id === params.get("selected"));
  const fixed = rows.filter(({ state }) => state === "修正済").length;
  const unfixed = rows.filter(({ state }) => state === "未修正").length;

  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだ返戻"
      menu={
        <>
          <ClaimsMenu current="返戻" />
          {files.map(({ file, receipts }) => (
            <ListMenuItem
              key={file.id}
              label={`${formatMonth(file.processedMonth)} ${file.payer}`}
              count={receipts.filter(({ state }) => state === "未修正").length}
              selected={file.id === current?.file.id}
              onSelect={() => {
                clear();
                setParam("selected", null);
                setParam("file", String(file.id));
              }}
            />
          ))}
        </>
      }
      filters={<MonthRange {...range} />}
      panel={
        selected ? (
          <SelectedReturn
            row={selected}
            isSending={isSending}
            reasons={reasons}
            onMark={(id, isFixed) => submit(() => act(MARK, { id, isFixed }))}
            onGo={(href) => router.push(href)}
            onMakeRule={usesHints ? setMakingRuleOf : undefined}
          />
        ) : (
          <p className="px-1 text-muted-foreground">一覧から患者を選ぶと、ここに操作が出ます。</p>
        )
      }
    >
      <ScreenTitle
        title="返戻"
        note={current && `${current.file.kind}　${formatDateTime(toLocal(current.file.uploadedAt))} に取り込み`}
      >
        <Button variant="secondary" onClick={() => setDialog("取り込む")}>
          返戻ファイルを取り込む
        </Button>
        {current && (
          <Button disabled={fixed === 0} onClick={() => setDialog("再請求")}>
            再請求ファイルを作る
          </Button>
        )}
      </ScreenTitle>
      {current && (
        <div className="mb-4 flex flex-col gap-2.5">
          {current.file.submittedAt && (
            <Notice tone="done">{formatDateTime(toLocal(current.file.submittedAt))} に再請求を提出しました。</Notice>
          )}
          {fixed > 0 && unfixed > 0 && (
            <Notice tone="info">修正済の {fixed} 件だけを再請求します。残りは未修正のままにします。</Notice>
          )}
          <p className="text-xs text-muted-foreground">{current.notice}</p>
        </div>
      )}
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows}
            title={({ patientName }) => patientName}
            titleHeader="患者"
            detail={({ patient, scope, treatmentMonth }) =>
              `${patient?.patientNumber ?? ""}　${formatMonth(treatmentMonth)}診療　${scope}`
            }
            selectedId={selected?.id}
            onSelect={(id) => {
              clear();
              setParam("selected", id);
            }}
            empty="返戻はありません。"
            columns={[
              {
                header: "理由",
                width: "w-1/2",
                wrap: true,
                cell: ({ reasons: found }) =>
                  found.map(({ id, code, reason }) => (
                    <span key={id} className="block">
                      {code} {reason}
                    </span>
                  )),
              },
              {
                header: "状態",
                width: "w-28",
                cell: ({ state }) => <Badge variant={STATE_VARIANT[state]}>{state}</Badge>,
              },
            ]}
          />
        )}
      </Loaded>

      {makingRuleOf !== null && (
        <NewHintRuleDialog origin={{ returnReasonId: makingRuleOf }} onClose={() => setMakingRuleOf(null)} />
      )}
      {dialog === "取り込む" && (
        <ImportDialog onImported={(id) => setParam("file", String(id))} onClose={() => setDialog(null)} />
      )}
      {dialog === "再請求" && current && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setDialog(null)}
          title="再請求ファイルを作る"
          description={`すべての理由が修正済の ${fixed} 件を入れます。作った後、請求ファイルの画面で提出します。`}
          fields={[{ name: "claimMonth", label: "請求年月", type: "month", required: true }]}
          initial={{ claimMonth: today.slice(0, 7) }}
          action="作る"
          onSave={async ({ claimMonth }) => {
            const { createReclaimFile } = await act(RECLAIM, { id: current.file.id, claimMonth });
            const { id, payer } = createReclaimFile.file;
            router.push(`/claims/files?month=${claimMonth}&payer=${payer}&selected=${id}`);
          }}
        />
      )}
    </ListLayout>
  );
}

function SelectedReturn({
  row,
  isSending,
  reasons,
  onMark,
  onGo,
  onMakeRule,
}: {
  row: Returned;
  isSending: boolean;
  reasons: string[];
  onMark: (id: number, isFixed: boolean) => void;
  onGo: (href: string) => void;
  /** 返戻の理由から、自院の手がかりを作る（UC-094） */
  onMakeRule?: (reasonId: number) => void;
}) {
  const { patient, receipt, state } = row;
  const canMark = state === "未修正" || state === "修正済";
  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="text-lg font-bold">{row.patientName}</h2>
        <p className="text-xs text-muted-foreground">
          {patient?.patientNumber}　{formatMonth(row.treatmentMonth)}診療　{row.scope}
        </p>
      </div>
      {!receipt && (
        <Notice tone="problem" title="元のレセプトが見つかりません">
          再請求ファイルには入れられません。
        </Notice>
      )}
      {row.reasons.map((reason) => (
        <Notice
          key={reason.id}
          tone={reason.isFixed ? "done" : "problem"}
          title={reason.code ?? undefined}
          action={canMark ? (reason.isFixed ? "未修正に戻す" : "修正済にする") : undefined}
          onAction={() => !isSending && onMark(reason.id, !reason.isFixed)}
        >
          {reason.reason}
          {onMakeRule && (
            <Button
              variant="ghost"
              size="xs"
              className="mt-1 -ml-2 flex hover:bg-background/60 hover:text-current"
              onClick={() => onMakeRule(reason.id)}
            >
              次から知らせる
            </Button>
          )}
        </Notice>
      ))}
      <Refusal reasons={reasons} />
      {patient && (
        <ActionGroup>
          <ActionItem onClick={() => onGo(`/patients/${patient.id}/profile`)}>保険を直す</ActionItem>
          <ActionItem onClick={() => onGo(`/patients/${patient.id}/diseases`)}>傷病名を直す</ActionItem>
          <ActionItem onClick={() => onGo(`/patients/${patient.id}/billing`)}>会計を直す</ActionItem>
        </ActionGroup>
      )}
      {receipt?.status === "請求保留" && canMark && (
        <>
          <ActionGroup>
            <ActionItem onClick={() => onGo(`/claims?view=${encodeURIComponent("保留中")}&selected=${receipt.id}`)}>
              月遅れで新しく請求する
            </ActionItem>
          </ActionGroup>
          <p className="px-1 text-xs text-muted-foreground">
            提出先が変わったときや、資格を失っていたときは、再請求せずに、保留を解除して新しく請求します。
          </p>
        </>
      )}
    </>
  );
}

function ImportDialog({ onImported, onClose }: { onImported: (id: number) => void; onClose: () => void }) {
  const act = useAction();
  const query = useData(AVAILABLE, {});
  return (
    <OnlineFilesDialog
      title="返戻ファイルを取り込む"
      description="ダウンロードできるのは、返戻から 3 か月以内です。元のレセプトは「請求保留」になります。"
      query={query}
      offers={query.data?.availableReturnFiles ?? []}
      columns={[
        { header: "種類", width: "w-32", cell: ({ kind }) => kind },
        { header: "提出先", width: "w-28", cell: ({ payer }) => payer },
        { header: "返戻の日", width: "w-24", cell: ({ processedOn }) => formatShortDate(processedOn) },
        { header: "期限", width: "w-24", cell: ({ downloadableUntil }) => formatShortDate(downloadableUntil) },
      ]}
      accept=".hen,.sah,.HEN,.SAH"
      onDownload={async (id) => (await act(DOWNLOAD, { id }, [])).downloadReturnFile.storageKey}
      onImport={async (storageKey) => onImported((await act(IMPORT, { storageKey })).importReturnFile.file.id)}
      onClose={onClose}
    />
  );
}
