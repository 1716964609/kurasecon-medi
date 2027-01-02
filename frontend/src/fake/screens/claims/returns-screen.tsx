"use client";

import { UploadIcon } from "lucide-react";
import { useRouter } from "next/navigation";
import { useRef, useState } from "react";
import { EmptyPanel } from "@/components/layout/empty-panel";
import { DataTable } from "@/components/data-table";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ListLayout, ListMenuItem } from "@/components/layout/list-layout";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { nextId, useFakeStore } from "@/fake/store";
import type { ReturnFile } from "@/fake/types";
import { downloadText } from "@/lib/download";
import { formatDateTime, formatMonth } from "@/lib/format";
import { useUrlFilters } from "@/lib/use-url-filters";
import { ClaimsMenu } from "./claims-menu";

/** S24 返戻（UC-071） */
export function ReturnsScreen() {
  const { data, update } = useFakeStore();
  const router = useRouter();
  const { params, setParam } = useUrlFilters();
  const input = useRef<HTMLInputElement>(null);
  const [error, setError] = useState<string | null>(null);

  const files = [...data.returnFiles].sort((a, b) => b.uploadedAt.localeCompare(a.uploadedAt));
  const file = files.find((f) => f.id === params.get("file")) ?? files[0];
  const selected = file?.reasons.find((r) => r.id === params.get("selected"));
  const patientOf = (id: string) => data.patients.find((p) => p.id === id)!;
  const fixed = file?.reasons.filter((r) => r.isFixed && !r.isDropped) ?? [];

  function changeFile(values: Partial<ReturnFile>) {
    update((d) => ({ returnFiles: d.returnFiles.map((f) => (f.id === file.id ? { ...f, ...values } : f)) }));
  }

  function changeReason(id: string, values: Partial<ReturnFile["reasons"][number]>) {
    changeFile({ reasons: file.reasons.map((r) => (r.id === id ? { ...r, ...values } : r)) });
  }

  /** 見本では中身を読まず、決まった 1 件の返戻にする。形式と重複だけを検査する */
  function upload(uploaded: File | undefined) {
    if (!uploaded) return;
    const extension = uploaded.name.split(".").at(-1)?.toUpperCase();
    if (extension !== "HEN" && extension !== "SAH") return setError("返戻ファイルは、HEN か SAH です。");
    if (files.some((f) => f.fileName === uploaded.name))
      return setError(`${uploaded.name} は、もうアップロードされています。`);
    setError(null);
    const id = nextId(data.returnFiles);
    update((d) => ({
      returnFiles: [
        ...d.returnFiles,
        {
          id,
          type: extension === "HEN" ? "原審査（HEN）" : "再審査（SAH）",
          month: "2027-01",
          payer: "社会保険",
          fileName: uploaded.name,
          uploadedAt: d.now,
          reasons: [
            {
              id: "1",
              patientId: "6",
              scope: "外来",
              reason: "傷病名と、行った検査が対応していません。",
              isFixed: false,
            },
          ],
        },
      ],
    }));
    setParam("file", id);
  }

  return (
    <ListLayout
      title="レセプト"
      panelLabel="選んだ返戻"
      menu={
        <>
          <ClaimsMenu current="返戻" />
          {files.map((f) => (
            <ListMenuItem
              key={f.id}
              label={`${formatMonth(f.month)} ${f.payer}`}
              count={f.reasons.filter((r) => !r.isFixed && !r.isDropped).length}
              selected={f.id === file?.id}
              onSelect={() => setParam("file", f.id)}
            />
          ))}
        </>
      }
      panel={
        selected ? (
          <>
            <div className="px-1 pb-1.5">
              <h2 className="text-lg font-bold">{patientOf(selected.patientId).name}</h2>
              <p className="text-xs text-muted-foreground">
                {patientOf(selected.patientId).patientNumber}　{selected.scope}
              </p>
            </div>
            <Notice tone="problem">{selected.reason}</Notice>
            <ActionGroup>
              <ActionItem onClick={() => router.push(`/patients/${selected.patientId}/profile`)}>保険を直す</ActionItem>
              <ActionItem onClick={() => router.push(`/patients/${selected.patientId}/diseases`)}>
                傷病名を直す
              </ActionItem>
              <ActionItem onClick={() => router.push(`/patients/${selected.patientId}/billing`)}>会計を直す</ActionItem>
            </ActionGroup>
            <ActionGroup>
              <ActionItem
                disabled={file.resubmittedAt !== undefined || selected.isDropped}
                onClick={() => changeReason(selected.id, { isFixed: !selected.isFixed })}
              >
                {selected.isFixed ? "未修正に戻す" : "修正済みにする"}
              </ActionItem>
              <ActionItem
                disabled={file.resubmittedAt !== undefined}
                onClick={() => changeReason(selected.id, { isDropped: !selected.isDropped, isFixed: false })}
              >
                {selected.isDropped ? "再請求の対象に戻す" : "再請求しない"}
              </ActionItem>
            </ActionGroup>
            <p className="px-1 text-xs text-muted-foreground">
              提出先が変わったときや、資格を失っていたときは、再請求せずに月遅れで新しく請求します。
            </p>
          </>
        ) : (
          <EmptyPanel>一覧から患者を選ぶと、ここに操作が出ます。</EmptyPanel>
        )
      }
    >
      <ScreenTitle title="返戻" note={file && `${file.type}　${formatDateTime(file.uploadedAt)} にアップロード`}>
        <Button variant="secondary" onClick={() => input.current?.click()}>
          <UploadIcon data-icon="inline-start" aria-hidden />
          返戻ファイルを入れる
        </Button>
        <input
          ref={input}
          type="file"
          hidden
          accept=".hen,.sah,.HEN,.SAH"
          aria-label="返戻ファイルを選ぶ"
          onChange={(event) => {
            upload(event.target.files?.[0]);
            event.target.value = "";
          }}
        />
        {file &&
          (file.exportedAt && !file.resubmittedAt ? (
            <Button onClick={() => changeFile({ resubmittedAt: data.now })}>提出済みにする</Button>
          ) : (
            <Button
              disabled={fixed.length === 0 || file.resubmittedAt !== undefined}
              onClick={() => {
                downloadText(
                  file.fileName.replace(/\.[^.]+$/, "-resubmit.UKE"),
                  `見本のファイルです。請求には使えません。\r\n${file.month},${file.payer},${fixed.length}\r\n`,
                );
                changeFile({ exportedAt: data.now });
              }}
            >
              再請求ファイルを出力
            </Button>
          ))}
      </ScreenTitle>
      {error && (
        <Notice tone="problem" className="mb-4">
          {error}
        </Notice>
      )}
      {file?.resubmittedAt && (
        <Notice tone="done" className="mb-4">
          {formatDateTime(file.resubmittedAt)} に提出済みです。
        </Notice>
      )}
      {file && fixed.length > 0 && fixed.length < file.reasons.length && !file.resubmittedAt && (
        <Notice tone="info" className="mb-4">
          修正済みの {fixed.length} 件だけを出力します。残りは未修正のままにします。
        </Notice>
      )}
      <DataTable
        rows={file?.reasons ?? []}
        title={(r) => patientOf(r.patientId).name}
        titleHeader="患者"
        detail={(r) => `${patientOf(r.patientId).patientNumber}　${r.scope}`}
        selectedId={selected?.id}
        onSelect={(id) => setParam("selected", id)}
        empty="返戻はありません。"
        columns={[
          { header: "理由", width: "w-1/2", wrap: true, cell: (r) => r.reason },
          {
            header: "状態",
            width: "w-32",
            cell: (r) =>
              r.isDropped ? (
                <Badge variant="outline">再請求しない</Badge>
              ) : (
                <Badge variant={r.isFixed ? "done" : "problem"}>{r.isFixed ? "修正済み" : "未修正"}</Badge>
              ),
          },
        ]}
      />
    </ListLayout>
  );
}
