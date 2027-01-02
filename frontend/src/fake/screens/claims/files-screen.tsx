"use client";

import Link from "next/link";
import { useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable } from "@/components/data-table";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { nextId, useFakeStore } from "@/fake/store";
import { PAYERS, type Claim, type Payer, type UkeFile } from "@/fake/types";
import { downloadText } from "@/lib/download";
import { formatDateTime, formatMonth, formatShortDate } from "@/lib/format";
import { useUrlFilters } from "@/lib/use-url-filters";
import { checkClaim, isHeld } from "./check-claim";
import { ClaimsMenu } from "./claims-menu";

const RANGES: UkeFile["range"][] = ["入外両方", "外来のみ", "入院のみ"];
const FILE_PART: Record<Payer, string> = { 社会保険: "shaho", 国民健康保険: "kokuho", 労災: "rosai" };

type Failure = { claim: Claim; type: string; message: string };

/** S23 請求ファイル（UC-069、UC-072） */
export function ClaimFilesScreen() {
  const { data, update } = useFakeStore();
  const { params, setParam } = useUrlFilters();
  const [isCreating, setIsCreating] = useState(false);
  const [failures, setFailures] = useState<{ values: FormValues; items: Failure[] } | null>(null);

  const payer = PAYERS.find((p) => p === params.get("payer")) ?? PAYERS[0];
  const files = data.ukeFiles
    .filter((f) => f.payer === payer)
    .sort((a, b) => b.createdAt.localeCompare(a.createdAt) || Number(b.id) - Number(a.id));
  const selected = files.find((f) => f.id === params.get("selected"));
  const patientOf = (claim: Claim) => data.patients.find((p) => p.id === claim.patientId)!;

  /** 検査して、問題がなければ作る。労災は監督署ごとに分ける（BR-215） */
  function create(values: FormValues) {
    const claims = data.claims.filter(
      (c) =>
        c.billingMonth === values.billingMonth &&
        c.payer === values.payer &&
        !isHeld(c) &&
        // 練習用の患者は入れない（BR-205）
        !patientOf(c).isTest &&
        (values.range === "入外両方" || values.range.startsWith(c.scope)),
    );
    const items = claims.flatMap((claim) =>
      checkClaim(data, claim)
        .filter((problem) => problem.isBlocking)
        .map(({ type, message }) => ({ claim, type, message })),
    );
    setIsCreating(false);
    setParam("payer", values.payer);
    // 点検用は、問題が残っていても作れる
    if (values.purpose === "請求用" && (items.length > 0 || claims.length === 0)) {
      setFailures({ values, items });
      return;
    }
    setFailures(null);
    const offices = values.payer === "労災" ? [...new Set(claims.map((c) => c.office!))] : [undefined];
    update((d) => ({
      ukeFiles: [
        ...d.ukeFiles,
        ...offices.map((office, index): UkeFile => ({
          id: String(Number(nextId(d.ukeFiles)) + index),
          billingMonth: values.billingMonth,
          payer: values.payer as Payer,
          purpose: values.purpose as UkeFile["purpose"],
          range: values.range as UkeFile["range"],
          office,
          fileName: `sample-${values.billingMonth}-${FILE_PART[values.payer as Payer]}${index > 0 ? `-${index + 1}` : ""}.UKE`,
          createdAt: d.now,
          claimIds: claims.filter((c) => !office || c.office === office).map((c) => c.id),
        })),
      ],
    }));
  }

  function hold(claim: Claim) {
    update((d) => ({ claims: d.claims.map((c) => (c.id === claim.id ? { ...c, status: "請求保留" } : c)) }));
    setFailures((f) => f && { ...f, items: f.items.filter((item) => item.claim.id !== claim.id) });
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
              count={data.ukeFiles.filter((f) => f.payer === label).length}
              selected={payer === label}
              onSelect={() => setParam("payer", label)}
            />
          ))}
        </>
      }
      panel={
        selected ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="font-bold break-all">{selected.fileName}</h2>
              <p className="text-xs text-muted-foreground">
                {selected.purpose}　{selected.range}　{selected.claimIds.length}件
                {selected.office && (
                  <>
                    <br />
                    {selected.office}
                  </>
                )}
              </p>
            </div>
            {selected.result === "受付でエラー" && (
              <Notice tone="problem" title="受付でエラーになりました">
                内容を直して、作り直してください。
              </Notice>
            )}
            <ActionGroup>
              <ActionItem
                onClick={() =>
                  downloadText(
                    selected.fileName,
                    `見本のファイルです。請求には使えません。\r\n${selected.billingMonth},${selected.payer},${selected.claimIds.length}\r\n`,
                  )
                }
              >
                ダウンロード
              </ActionItem>
              <ActionItem
                disabled={selected.purpose === "点検用" || selected.result !== undefined}
                title={selected.purpose === "点検用" ? "点検用は提出できません" : undefined}
                onClick={() =>
                  // 応答は S38 で選ぶ
                  update((d) => ({
                    ukeFiles: d.ukeFiles.map((f) =>
                      f.id === selected.id
                        ? { ...f, result: d.simulators.オンライン請求 === "成功" ? "受理" : "受付でエラー" }
                        : f,
                    ),
                  }))
                }
              >
                提出の結果を確認
              </ActionItem>
            </ActionGroup>
          </>
        ) : (
          <EmptyPanel>一覧からファイルを選ぶと、ここに操作が出ます。</EmptyPanel>
        )
      }
    >
      <ScreenTitle title={`${payer}の請求ファイル`} note={`締切は ${formatShortDate(`${data.now.slice(0, 7)}-10`)}`}>
        <Button className="font-bold" onClick={() => setIsCreating(true)}>
          ファイルを作る
        </Button>
      </ScreenTitle>

      {failures && (
        <section aria-label="検査の結果" className="mb-5 flex flex-col gap-3">
          <Notice tone={failures.items.length > 0 ? "problem" : "info"} title="ファイルを作れませんでした">
            {failures.items.length > 0
              ? "直すか、保留にしてから、もう一度作ってください。"
              : "問題はなくなりました。もう一度「ファイルを作る」を押してください。対象が 0 件のときは作れません。"}
          </Notice>
          {failures.items.length > 0 && (
            <DataTable
              rows={failures.items.map((item) => ({ ...item, id: `${item.claim.id}-${item.type}` }))}
              title={(item) => patientOf(item.claim).name}
              titleHeader="患者"
              detail={(item) => `${patientOf(item.claim).patientNumber}　${item.claim.scope}`}
              columns={[
                { header: "種類", width: "w-32", cell: (item) => <Badge variant="problem">{item.type}</Badge> },
                { header: "内容", width: "w-2/5", wrap: true, cell: (item) => item.message },
                {
                  header: "操作",
                  width: "w-40",
                  cell: (item) => (
                    <span className="flex gap-1.5">
                      <Link
                        href={`/claims?month=${item.claim.billingMonth}&selected=${item.claim.id}`}
                        className={buttonVariants({ variant: "secondary", size: "xs" })}
                      >
                        直す
                      </Link>
                      <Button variant="ghost" size="xs" onClick={() => hold(item.claim)}>
                        保留にする
                      </Button>
                    </span>
                  ),
                },
              ]}
            />
          )}
        </section>
      )}

      <DataTable
        rows={files}
        title={(f) => f.fileName}
        titleHeader="ファイル"
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
        empty="作ったファイルはまだありません。"
        columns={[
          { header: "請求年月", width: "w-28", cell: (f) => formatMonth(f.billingMonth) },
          { header: "用途", width: "w-20", cell: (f) => f.purpose },
          { header: "件数", width: "w-16", align: "right", cell: (f) => f.claimIds.length },
          { header: "作成日時", width: "w-40", cell: (f) => formatDateTime(f.createdAt) },
          {
            header: "提出",
            width: "w-32",
            cell: (f) =>
              f.result ? (
                <Badge variant={f.result === "受理" ? "done" : "problem"}>{f.result}</Badge>
              ) : f.purpose === "点検用" ? (
                "―"
              ) : (
                "まだ"
              ),
          },
        ]}
      />

      <FormDialog
        key={payer}
        open={isCreating}
        onOpenChange={setIsCreating}
        title="請求ファイルを作る"
        description="確定していない会計、取り込んでいないオーダー、保険を検査してから作ります。"
        fields={[
          { name: "billingMonth", label: "請求年月", type: "month", required: true, width: "half" },
          { name: "payer", label: "提出先", type: "select", options: PAYERS, required: true, width: "half" },
          {
            name: "purpose",
            label: "用途",
            type: "select",
            options: ["請求用", "点検用"],
            required: true,
            width: "half",
          },
          { name: "range", label: "範囲", type: "select", options: RANGES, required: true, width: "half" },
        ]}
        initial={{ billingMonth: data.now.slice(0, 7), payer, purpose: "請求用", range: "入外両方" }}
        action="検査して作る"
        onSave={create}
      />
    </ListLayout>
  );
}
