"use client";

import { useRef, useState } from "react";
import { DataTable } from "@/components/data-table";
import { Notice } from "@/components/notice";
import { Refusal } from "@/components/refusal";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { graphql } from "@/gql";
import type { ImportLabResultsMutation } from "@/gql/graphql";
import { execute } from "@/lib/api";
import { useAction } from "@/lib/query";
import { useSubmit } from "@/lib/use-submit";

const IMPORT = graphql(`
  mutation ImportLabResults($csv: String!, $isCheckOnly: Boolean!) {
    importLabTestResults(csv: $csv, isCheckOnly: $isCheckOnly) {
      accepted {
        line
        orderId
        labTestName
        value
        abnormalFlag
      }
      rejected {
        line
        reasons
      }
    }
  }
`);

type Checked = { csv: string; result: ImportLabResultsMutation["importLabTestResults"] };

/** D21 検査会社から届いたファイルを確かめ、対応するオーダーに登録する（UC-076 の A1、A2） */
export function ResultImportDialog({ onClose }: { onClose: () => void }) {
  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>結果のファイルを取り込む</DialogTitle>
          <DialogDescription>1 行目は「オーダー番号、検査コード、値、コメント」です。</DialogDescription>
        </DialogHeader>
        <Import onClose={onClose} />
      </DialogContent>
    </Dialog>
  );
}

/** 検査会社のファイルには、文字コードが Shift_JIS のものもある */
async function readText(file: File) {
  const bytes = await file.arrayBuffer();
  try {
    return new TextDecoder("utf-8", { fatal: true }).decode(bytes);
  } catch {
    return new TextDecoder("shift_jis").decode(bytes);
  }
}

function Import({ onClose }: { onClose: () => void }) {
  const act = useAction();
  const { isSending, reasons, submit } = useSubmit();
  const input = useRef<HTMLInputElement>(null);
  const [checked, setChecked] = useState<Checked | null>(null);
  const accepted = checked?.result.accepted ?? [];
  const rejected = checked?.result.rejected ?? [];

  const check = (file: File) =>
    submit(async () => {
      setChecked(null);
      const csv = await readText(file);
      const { importLabTestResults: result } = await execute(IMPORT, { csv, isCheckOnly: true });
      setChecked({ csv, result });
    });

  const register = () =>
    submit(async () => {
      await act(IMPORT, { csv: checked!.csv, isCheckOnly: false });
      onClose();
    });

  return (
    <>
      <div className="flex min-h-0 flex-col gap-4 overflow-y-auto">
        <Button variant="secondary" className="self-start" disabled={isSending} onClick={() => input.current?.click()}>
          ファイルを選ぶ
        </Button>
        <input
          ref={input}
          type="file"
          hidden
          accept=".csv"
          aria-label="結果のファイルを選ぶ"
          onChange={(event) => {
            const file = event.target.files?.[0];
            event.target.value = "";
            if (file) check(file);
          }}
        />
        <Refusal reasons={reasons} />
        {rejected.length > 0 && (
          <Notice tone="problem" title={`${rejected.length} 行は登録できません`}>
            <ul>
              {rejected.map(({ line, reasons: texts }) => (
                <li key={line}>
                  {line} 行目：{texts.join("、")}
                </li>
              ))}
            </ul>
            検査会社に確かめてください。ほかの行は登録できます。
          </Notice>
        )}
        {checked && (
          <DataTable
            rows={accepted.map((row) => ({ ...row, id: String(row.line) }))}
            empty="登録できる行がありません。"
            columns={[
              { header: "行", width: "w-16", cell: (row) => row.line },
              { header: "オーダー", width: "w-24", cell: (row) => row.orderId },
              { header: "項目", cell: (row) => row.labTestName },
              {
                header: "値",
                width: "w-32",
                cell: (row) => (
                  <span className="flex items-center gap-1.5">
                    {row.value}
                    {row.abnormalFlag && <Badge variant="problem">{row.abnormalFlag}</Badge>}
                  </span>
                ),
              },
            ]}
          />
        )}
      </div>
      <DialogFooter>
        <DialogClose render={<Button variant="secondary" />}>やめる</DialogClose>
        <Button disabled={accepted.length === 0 || isSending} onClick={register}>
          {accepted.length > 0 ? `${accepted.length} 件を登録` : "登録"}
        </Button>
      </DialogFooter>
    </>
  );
}
