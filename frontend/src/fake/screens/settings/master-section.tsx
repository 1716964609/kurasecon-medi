"use client";

import { PlusIcon } from "lucide-react";
import { useRef, useState } from "react";
import { DataTable } from "@/components/data-table";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { FormDialog, type FormField, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { nextId, useFakeStore } from "@/fake/store";
import type { MasterRow } from "@/fake/types";
import { addDays, formatShortDate } from "@/lib/format";
import { matchesSearch } from "@/lib/search";
import { isActiveOn, type Master } from "./master-types";
import { parseCsv } from "./parse-csv";
import { useCanEditMasters, useMaster } from "./use-master";

const PERIOD: FormField[] = [
  { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
  { name: "endDate", label: "終了日", type: "date", width: "half" },
];

type Editing = { row?: MasterRow; initial: FormValues };

/** マスターの一覧と入力。追加、変更、複製、期間の終わりをどのマスターでも同じように扱う */
export function MasterSection({ master, actions }: { master: Master; actions?: React.ReactNode }) {
  const { data } = useFakeStore();
  const { rows, save } = useMaster(master);
  const canEdit = useCanEditMasters();
  const input = useRef<HTMLInputElement>(null);
  const [keyword, setKeyword] = useState("");
  const [editing, setEditing] = useState<Editing | null>(null);
  const [removing, setRemoving] = useState<MasterRow | null>(null);
  const [importErrors, setImportErrors] = useState<string[]>([]);

  const today = data.now.slice(0, 10);
  const fields = [...master.fields(data), ...(master.hasNoPeriod ? [] : PERIOD)];
  const shown = rows.filter((row) => matchesSearch(keyword, ...Object.values(row.values)));

  function check(values: FormValues, id?: string) {
    const others = rows.filter((r) => r.id !== id).map((r) => r.values);
    return {
      endDate: values.endDate && values.endDate < values.startDate ? "開始日より前にはできません。" : undefined,
      ...master.validate?.(values, others),
    };
  }

  function submit(values: FormValues) {
    const current = editing?.row;
    // 入力欄に出していない値は、元のまま残す
    const next = { ...current?.values, ...values };
    if (current) save(rows.map((r) => (r.id === current.id ? { ...r, values: next } : r)));
    else
      save([
        ...rows.map((r) =>
          master.supersedes?.(next, r.values) &&
          isActiveOn(r.values, next.startDate) &&
          r.values.startDate < next.startDate
            ? { ...r, values: { ...r.values, endDate: addDays(next.startDate, -1) } }
            : r,
        ),
        { id: nextId(rows), values: next },
      ]);
    setEditing(null);
  }

  async function importCsv(file: File) {
    const { records, errors } = parseCsv(await file.text(), fields);
    const accepted = records.flatMap((record) => {
      const reason = Object.values(check(record.values)).find(Boolean);
      if (reason) errors.push(`${record.line} 行目：${reason}`);
      return reason ? [] : [record.values];
    });
    setImportErrors(errors);
    if (accepted.length > 0) {
      const first = Number(nextId(rows));
      save([...rows, ...accepted.map((values, index) => ({ id: String(first + index), values }))]);
    }
  }

  return (
    <section aria-label={master.key}>
      <ScreenTitle title={master.key} note={master.note ?? `${shown.length}件`}>
        <Input
          type="search"
          aria-label={`${master.key}を探す`}
          placeholder="探す"
          className="w-44"
          value={keyword}
          onChange={(event) => setKeyword(event.target.value)}
        />
        {actions}
        {master.canImport && (
          <>
            <Button variant="secondary" disabled={!canEdit} onClick={() => input.current?.click()}>
              CSV で登録
            </Button>
            <input
              ref={input}
              type="file"
              accept=".csv"
              hidden
              aria-label="CSV を選ぶ"
              onChange={(event) => {
                const file = event.target.files?.[0];
                event.target.value = "";
                if (file) void importCsv(file);
              }}
            />
          </>
        )}
        <Button className="font-bold" disabled={!canEdit} onClick={() => setEditing({ initial: { startDate: today } })}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          追加
        </Button>
      </ScreenTitle>
      {!canEdit && (
        <Notice tone="info" className="mb-4">
          見るだけです。変えるには「マスター編集」の権限が要ります。
        </Notice>
      )}
      {importErrors.length > 0 && (
        <Notice tone="problem" className="mb-4" title="登録できなかった行があります">
          {importErrors.map((error) => (
            <p key={error}>{error}</p>
          ))}
        </Notice>
      )}
      <DataTable
        rows={shown}
        title={(row) => master.nameOf(row.values)}
        titleHeader={master.nameHeader}
        empty="登録はまだありません。"
        columns={[
          ...master.columns.map((column) => ({ ...column, cell: (row: MasterRow) => column.cell(row.values) })),
          ...(master.hasNoPeriod
            ? []
            : [
                {
                  header: "期間",
                  width: "w-40",
                  cell: ({ values }: MasterRow) => (
                    <span className="flex items-center gap-1.5">
                      {values.startDate && formatShortDate(values.startDate)}～
                      {values.endDate && formatShortDate(values.endDate)}
                      {!isActiveOn(values, today) && <Badge variant="outline">期間外</Badge>}
                    </span>
                  ),
                },
              ]),
          {
            header: "操作",
            width: "w-40",
            cell: (row: MasterRow) => {
              const reason = master.protect?.(row, data);
              return (
                <span className="flex gap-0.5">
                  <Button
                    variant="ghost"
                    size="xs"
                    className="text-info hover:text-info"
                    disabled={!canEdit || !!reason}
                    title={reason}
                    onClick={() => setEditing({ row, initial: row.values })}
                  >
                    直す
                  </Button>
                  <Button
                    variant="ghost"
                    size="xs"
                    disabled={!canEdit}
                    onClick={() => setEditing({ initial: { ...row.values, startDate: today, endDate: "" } })}
                  >
                    複製
                  </Button>
                  {master.hasNoPeriod && (
                    <Button
                      variant="ghost"
                      size="xs"
                      className="text-muted-foreground"
                      disabled={!canEdit || !!reason}
                      title={reason}
                      onClick={() => setRemoving(row)}
                    >
                      消す
                    </Button>
                  )}
                </span>
              );
            },
          },
        ]}
      />

      {editing && (
        <FormDialog
          open
          wide
          onOpenChange={(open) => !open && setEditing(null)}
          title={`${master.key}を${editing.row ? "直す" : "追加"}`}
          description={
            editing.row && master.lockedFields
              ? "作ったあとに変えられない項目があります。変えるときは、複製して新しく作ってください。"
              : undefined
          }
          fields={fields.map((field) =>
            editing.row && master.lockedFields?.includes(field.name) ? { ...field, disabled: true } : field,
          )}
          initial={editing.initial}
          validate={(values) => check(values, editing.row?.id)}
          onSave={submit}
        />
      )}
      <ConfirmDialog
        open={removing !== null}
        onOpenChange={(open) => !open && setRemoving(null)}
        title="登録を消しますか"
        description={removing && `「${master.nameOf(removing.values)}」を消します。過去の記録は変わりません。`}
        action="消す"
        onConfirm={() => save(rows.filter((r) => r.id !== removing?.id))}
      />
    </section>
  );
}
