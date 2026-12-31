"use client";

import { useRef, useState } from "react";
import { DataTable } from "@/components/data-table";
import { Notice } from "@/components/notice";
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
import { useFakeStore } from "@/fake/store";
import { IMPORT_HEADER, judgeResult, readResultFile, saveResults, type ImportedRow } from "./results";

/** 見本のファイル。最後の行は、対応するオーダーがない */
const SAMPLE = [
  IMPORT_HEADER.join(","),
  "7,白血球,6100,",
  "7,ヘモグロビン,12.6,",
  "7,血小板,21.8,",
  "9999,CRP,0.1,",
].join("\n");

/** 検査会社から届いたファイルを読み、オーダーと対応させて登録する（UC-076 の A1、A2） */
export function ResultImportDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  return (
    <Dialog open={open} onOpenChange={(next) => !next && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>結果のファイルを取り込む</DialogTitle>
          <DialogDescription>1 行目は「{IMPORT_HEADER.join("、")}」です。</DialogDescription>
        </DialogHeader>
        <Import onClose={onClose} />
      </DialogContent>
    </Dialog>
  );
}

function Import({ onClose }: { onClose: () => void }) {
  const { data, update } = useFakeStore();
  const input = useRef<HTMLInputElement>(null);
  const [rows, setRows] = useState<ImportedRow[] | null>(null);
  const accepted = rows?.filter((row) => !row.reason) ?? [];
  const rejected = (rows?.length ?? 0) - accepted.length;

  const orderOf = (row: ImportedRow) => data.orders.find((o) => o.id === row.orderId);
  const patientOf = (row: ImportedRow) => data.patients.find((p) => p.id === orderOf(row)?.patientId);

  function flagOf(row: ImportedRow) {
    const patient = patientOf(row);
    const item = data.labTestItems.find((i) => i.name === row.item);
    return patient && item && judgeResult(item, row.value, patient);
  }

  function register() {
    update((d) => {
      let labResults = d.labResults;
      for (const id of new Set(accepted.map((row) => row.orderId))) {
        const order = d.orders.find((o) => o.id === id);
        const patient = d.patients.find((p) => p.id === order?.patientId);
        if (order?.kind !== "検体検査" || !patient) continue;
        const values = accepted.filter((row) => row.orderId === id);
        ({ labResults } = saveResults({ ...d, labResults }, order, patient, values, "取り込み"));
      }
      return { labResults };
    });
    onClose();
  }

  return (
    <>
      <div className="flex min-h-0 flex-col gap-4 overflow-y-auto">
        <div className="flex gap-2">
          <Button variant="secondary" onClick={() => input.current?.click()}>
            ファイルを選ぶ
          </Button>
          <Button variant="ghost" onClick={() => setRows(readResultFile(data, SAMPLE))}>
            見本のファイルを読む
          </Button>
          <input
            ref={input}
            type="file"
            hidden
            accept=".csv"
            aria-label="結果のファイルを選ぶ"
            onChange={async (event) => {
              const file = event.target.files?.[0];
              event.target.value = "";
              if (file) setRows(readResultFile(data, await file.text()));
            }}
          />
        </div>
        {rejected > 0 && (
          <Notice tone="problem" title={`${rejected} 行は登録できません`}>
            検査会社に確かめてください。ほかの行は登録できます。
          </Notice>
        )}
        {rows && (
          <DataTable
            rows={rows.map((row) => ({ ...row, id: String(row.line) }))}
            empty="結果の行がありません。"
            columns={[
              { header: "オーダー", width: "w-20", cell: (row) => row.orderId },
              { header: "患者", width: "w-28", cell: (row) => patientOf(row)?.name ?? "―" },
              { header: "項目", cell: (row) => row.item },
              {
                header: "値",
                width: "w-28",
                cell: (row) => (
                  <span className="flex items-center gap-1.5">
                    {row.value}
                    {flagOf(row) && <Badge variant="problem">{flagOf(row)}</Badge>}
                  </span>
                ),
              },
              {
                header: "登録",
                width: "w-60",
                wrap: true,
                cell: (row) => (row.reason ? <span className="text-problem">{row.reason}</span> : "できる"),
              },
            ]}
          />
        )}
      </div>
      <DialogFooter>
        <DialogClose render={<Button variant="secondary" />}>やめる</DialogClose>
        <Button disabled={accepted.length === 0} onClick={register}>
          {accepted.length > 0 ? `${accepted.length} 件を登録` : "登録"}
        </Button>
      </DialogFooter>
    </>
  );
}
