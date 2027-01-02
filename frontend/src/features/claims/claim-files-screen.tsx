"use client";

import Link from "next/link";
import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable } from "@/components/data-table";
import { FormDialog } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { ClaimFilesQuery, StartClaimFileMutationVariables } from "@/gql/graphql";
import { fileUrl } from "@/lib/api";
import { downloadFrom } from "@/lib/download";
import { formatDateTime, formatMonth, formatShortDate, toLocal } from "@/lib/format";
import { formatNumber } from "@/lib/money";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useSubmit } from "@/lib/use-submit";
import { useUrlFilters } from "@/lib/use-url-filters";
import { ClaimsMenu } from "./claims-menu";
import { HOLD, isHeld, PAYERS, PURPOSES } from "./receipts";

graphql(`
  fragment ClaimFileFields on ClaimFileView {
    deadline
    file {
      id
      payer
      purpose
      scope
      status
      fileName
      storageKey
      laborOffice
      receiptCount
      totalPoints
      generatedAt
      submittedAt
      resultMessage
      returnFileId
    }
    problems {
      isExcluded
      patient {
        id
        patientNumber
        name
      }
      error {
        id
        kind
        message
      }
    }
  }
`);

const FILES = graphql(`
  query ClaimFiles($claimMonth: String!) {
    claimFiles(claimMonth: $claimMonth) {
      ...ClaimFileFields
    }
  }
`);

/** 問題のある患者のレセプトを開くか、保留にするために、番号を引く */
const MONTH_RECEIPTS = graphql(`
  query MonthReceipts($claimMonth: String!) {
    receipts(claimMonth: $claimMonth) {
      receipts {
        patient {
          id
        }
        receipt {
          id
          status
        }
      }
    }
  }
`);

const START = graphql(`
  mutation StartClaimFile(
    $claimMonth: String!
    $payer: UkeFilePayer!
    $purpose: UkeFilePurpose!
    $scope: UkeFileScope
  ) {
    startClaimFile(claimMonth: $claimMonth, payer: $payer, purpose: $purpose, scope: $scope) {
      file {
        id
      }
    }
  }
`);

const START_ACCIDENT = graphql(`
  mutation StartAccidentClaimFiles($claimMonth: String!, $scope: UkeFileScope) {
    startAccidentClaimFiles(claimMonth: $claimMonth, scope: $scope) {
      file {
        id
      }
    }
  }
`);

const SUBMIT = graphql(`
  mutation SubmitClaimFile($id: Long!) {
    submitClaimFile(id: $id) {
      deadline
    }
  }
`);

const CONFIRM = graphql(`
  mutation ConfirmClaimFile($id: Long!) {
    confirmClaimFile(id: $id) {
      deadline
    }
  }
`);

const SCOPES = ["入外両方", "外来のみ", "入院のみ"] as const;
const ACCIDENT = "労災";
type Payer = StartClaimFileMutationVariables["payer"];
type Purpose = StartClaimFileMutationVariables["purpose"];
type Scope = (typeof SCOPES)[number];
type ClaimFile = ClaimFilesQuery["claimFiles"][number];

const STATUS_VARIANT = {
  作成中: "pending",
  作成済: "secondary",
  失敗: "problem",
  提出済: "info",
  受理: "done",
  差戻し: "problem",
} as const;

/** S23 請求ファイル（UC-069、UC-072） */
export function ClaimFilesScreen() {
  const now = useNow();
  return now && <ClaimFiles thisMonth={now.slice(0, 7)} />;
}

function ClaimFiles({ thisMonth }: { thisMonth: string }) {
  const act = useAction();
  const { params, setParam } = useUrlFilters();
  const { isSending, reasons, submit, clear } = useSubmit();
  const [isCreating, setIsCreating] = useState(false);
  const month = params.get("month") ?? thisMonth;
  // 作り始めると、裏側で進む
  const query = useData(FILES, { claimMonth: month }, { pollSeconds: 3 });
  const all = (query.data?.claimFiles ?? []).map((view) => ({ ...view, id: String(view.file.id) }));
  const payer = PAYERS.find((p) => p === params.get("payer")) ?? PAYERS[0];
  const files = all.filter(({ file }) => file.payer === payer);
  const selected = files.find(({ id }) => id === params.get("selected"));
  const deadline = all[0]?.deadline ?? `${month}-10`;

  function show(name: string, value: string | null) {
    clear();
    setParam(name, value);
  }

  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだファイル"
      menu={
        <>
          <ClaimsMenu current="請求ファイル" />
          {PAYERS.map((label) => (
            <ListMenuItem
              key={label}
              label={label}
              count={query.data && all.filter(({ file }) => file.payer === label).length}
              selected={payer === label}
              onSelect={() => show("payer", label)}
            />
          ))}
        </>
      }
      filters={
        <Input
          type="month"
          aria-label="請求年月"
          className="bg-background"
          value={month}
          onChange={(event) => event.target.value && show("month", event.target.value)}
        />
      }
      panel={
        selected ? (
          <SelectedFile
            view={selected}
            isSending={isSending}
            reasons={reasons}
            onSubmit={() => submit(() => act(SUBMIT, { id: selected.file.id }))}
            onConfirm={() => submit(() => act(CONFIRM, { id: selected.file.id }))}
          />
        ) : (
          <EmptyPanel>一覧からファイルを選ぶと、ここに操作が出ます。</EmptyPanel>
        )
      }
    >
      <ScreenTitle
        title={`${formatMonth(month)}の請求ファイル`}
        note={`${payer}　締切は ${formatShortDate(deadline)}。週末でも延びません`}
      >
        <Button className="font-bold" onClick={() => setIsCreating(true)}>
          ファイルを作る
        </Button>
      </ScreenTitle>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={files}
            title={({ file }) => file.fileName}
            titleHeader="ファイル"
            detail={({ file }) =>
              [file.scope, file.laborOffice, file.returnFileId && "再請求"].filter(Boolean).join("　")
            }
            selectedId={selected?.id}
            onSelect={(id) => show("selected", id)}
            empty="作ったファイルはまだありません。"
            columns={[
              { header: "用途", width: "w-20", cell: ({ file }) => file.purpose },
              { header: "件数", width: "w-16", align: "right", cell: ({ file }) => file.receiptCount },
              {
                header: "合計点数",
                width: "w-24",
                align: "right",
                cell: ({ file }) => formatNumber(Number(file.totalPoints)),
              },
              {
                header: "作成日時",
                width: "w-40",
                cell: ({ file }) => formatDateTime(toLocal(file.generatedAt)),
              },
              {
                header: "状態",
                width: "w-36",
                cell: ({ file, problems }) => (
                  <span className="flex gap-1">
                    <Badge variant={STATUS_VARIANT[file.status]}>{file.status}</Badge>
                    {problems.length > 0 && <Badge variant="problem">問題 {problems.length}</Badge>}
                  </span>
                ),
              },
            ]}
          />
        )}
      </Loaded>
      {selected && selected.problems.length > 0 && <Problems view={selected} month={month} />}

      {isCreating && (
        <FormDialog
          open
          onOpenChange={setIsCreating}
          title="請求ファイルを作る"
          description="確定していない会計、取り込んでいないオーダー、保険を検査してから作ります。問題のあるレセプトは、入れずに一覧にします。"
          fields={[
            { name: "payer", label: "提出先", type: "select", options: PAYERS, required: true },
            { name: "scope", label: "範囲", type: "select", options: SCOPES, required: true, width: "half" },
            {
              name: "purpose",
              label: "用途",
              type: "select",
              options: PURPOSES,
              required: true,
              width: "half",
              when: (values) => values.payer !== ACCIDENT,
            },
          ]}
          initial={{ payer, purpose: "請求用", scope: "入外両方" }}
          note={(values) =>
            values.payer === ACCIDENT && <Notice tone="info">労働基準監督署ごとに、ファイルを分けて作ります。</Notice>
          }
          action="検査して作る"
          onSave={async (values) => {
            const scope = values.scope as Scope;
            const ids =
              values.payer === ACCIDENT
                ? (await act(START_ACCIDENT, { claimMonth: month, scope })).startAccidentClaimFiles
                : [
                    (
                      await act(START, {
                        claimMonth: month,
                        payer: values.payer as Payer,
                        purpose: values.purpose as Purpose,
                        scope,
                      })
                    ).startClaimFile,
                  ];
            setParam("payer", values.payer);
            show("selected", ids[0] ? String(ids[0].file.id) : null);
            setIsCreating(false);
          }}
        />
      )}
    </ListLayout>
  );
}

function SelectedFile({
  view: { file },
  isSending,
  reasons,
  onSubmit,
  onConfirm,
}: {
  view: ClaimFile;
  isSending: boolean;
  reasons: string[];
  onSubmit: () => void;
  onConfirm: () => void;
}) {
  const { status, storageKey } = file;
  return (
    <>
      <div className="px-1 pb-1.5">
        <h2 className="font-bold break-all">{file.fileName}</h2>
        <p className="text-xs text-muted-foreground">
          {file.purpose}　{file.scope}　{file.receiptCount}件
          {file.laborOffice && (
            <>
              <br />
              {file.laborOffice}
            </>
          )}
          {file.submittedAt && (
            <>
              <br />
              {formatDateTime(toLocal(file.submittedAt))} に提出
            </>
          )}
        </p>
      </div>
      {status === "失敗" && (
        <Notice tone="problem" title="作れませんでした">
          {file.resultMessage}
        </Notice>
      )}
      {status === "差戻し" && (
        <Notice tone="problem" title="受付でエラーになりました">
          {file.resultMessage}
          <p>内容を直して、作り直してください。</p>
        </Notice>
      )}
      {status === "受理" && <Notice tone="done">受理されました。{file.resultMessage}</Notice>}
      <Refusal reasons={reasons} />
      <ActionGroup>
        <ActionItem
          disabled={!storageKey}
          onClick={() => storageKey && downloadFrom(fileUrl(storageKey), file.fileName)}
        >
          ダウンロード
        </ActionItem>
        <ActionItem
          disabled={isSending || status !== "作成済" || file.purpose === "点検用"}
          title={file.purpose === "点検用" ? "点検用は提出できません" : undefined}
          onClick={onSubmit}
        >
          オンラインで提出
        </ActionItem>
        <ActionItem disabled={isSending || status !== "提出済"} onClick={onConfirm}>
          提出の結果を確認
        </ActionItem>
      </ActionGroup>
    </>
  );
}

/** ファイルを作るときに見つかった問題。直すか、保留にしてから作り直す（UC-069 の A2） */
function Problems({ view: { problems }, month }: { view: ClaimFile; month: string }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const receipts = useData(MONTH_RECEIPTS, { claimMonth: month }).data?.receipts.receipts ?? [];
  // 同じ患者の同じ種類の問題は、日ごとに何件もあるので、一つの行にまとめる
  const rows = new Map<string, ClaimFile["problems"]>();
  for (const problem of problems) {
    const key = `${problem.patient?.id}-${problem.error.kind}`;
    rows.set(key, [...(rows.get(key) ?? []), problem]);
  }

  return (
    <section aria-label="検査の結果" className="mt-6 flex flex-col gap-3">
      <Notice tone="problem" title="問題が見つかりました">
        直すか、保留にしてから、もう一度作ってください。
      </Notice>
      <Refusal reasons={reasons} />
      <DataTable
        rows={[...rows].map(([id, found]) => ({ ...found[0], id, messages: found.map(({ error }) => error.message) }))}
        title={({ patient }) => patient?.name ?? "ファイル全体"}
        titleHeader="患者"
        detail={({ patient }) => patient?.patientNumber}
        columns={[
          {
            header: "種類",
            width: "w-44",
            cell: ({ error, isExcluded }) => (
              <span className="flex gap-1">
                <Badge variant="problem">{error.kind}</Badge>
                {isExcluded && <Badge variant="outline">除外</Badge>}
              </span>
            ),
          },
          {
            header: "内容",
            width: "w-2/5",
            wrap: true,
            cell: ({ messages }) =>
              messages.length === 1 ? messages[0] : `${messages[0]}　ほか ${messages.length - 1} 件`,
          },
          {
            header: "操作",
            width: "w-40",
            cell: ({ patient }) => {
              const own = receipts.filter((receipt) => receipt.patient.id === patient?.id);
              if (!patient) return null;
              return (
                <span className="flex gap-1.5">
                  <Link
                    href={
                      own.length > 0
                        ? `/claims?month=${month}&selected=${own[0].receipt.id}`
                        : `/patients/${patient.id}/billing`
                    }
                    className={buttonVariants({ variant: "secondary", size: "xs" })}
                  >
                    直す
                  </Link>
                  {own.some((row) => !isHeld(row)) && (
                    <Button
                      variant="ghost"
                      size="xs"
                      disabled={isSending}
                      onClick={() =>
                        submit(async () => {
                          for (const row of own) if (!isHeld(row)) await act(HOLD, { id: row.receipt.id });
                        })
                      }
                    >
                      保留にする
                    </Button>
                  )}
                </span>
              );
            },
          },
        ]}
      />
    </section>
  );
}
