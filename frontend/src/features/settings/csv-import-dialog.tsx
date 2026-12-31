"use client";

import { useRef, useState } from "react";
import { FormDialog, type FormField } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { Button } from "@/components/ui/button";
import { readCsv } from "@/lib/csv";

type Rejection = { line: number; reasons: string[] };
export type CsvImportResult = { registered: number; rejected: Rejection[] };
export type CsvImport = {
  /** 必ず要る見出し */
  headers: string;
  /** 入れてもよい見出し */
  options?: string;
  onImport: (csv: string, isCheckOnly: boolean) => Promise<CsvImportResult>;
};

/** CSV でまとめて登録する。先に検査し、登録できない行を一覧にする（UC-010 の A1） */
export function CsvImportDialog({
  title,
  csv: { headers, options, onImport },
  onClose,
}: {
  title: string;
  csv: CsvImport;
  onClose: () => void;
}) {
  const [text, setText] = useState("");
  const [checked, setChecked] = useState<CsvImportResult | null>(null);
  const [result, setResult] = useState<CsvImportResult | null>(null);
  const shown = result ?? checked;

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title={`${title}を CSV で登録`}
      description="1 行目は見出しにします。登録できない行があっても、ほかの行は登録します。"
      fields={[
        csvField((csv) => {
          setText(csv);
          setChecked(null);
          setResult(null);
        }),
      ]}
      note={() => (
        <div className="flex flex-col gap-3">
          <p className="text-xs text-muted-foreground">
            必ず要る見出し：{headers}
            {options && (
              <>
                <br />
                入れてもよい見出し：{options}
              </>
            )}
          </p>
          {shown && (
            <Notice tone={shown.rejected.length === 0 ? "done" : "info"}>
              {result ? `${shown.registered} 件を登録しました。` : `${shown.registered} 件を登録できます。`}
            </Notice>
          )}
          {shown && <RejectedLines rejected={shown.rejected} />}
        </div>
      )}
      action={result ? "閉じる" : checked ? `${checked.registered} 件を登録する` : "検査する"}
      onSave={async () => {
        if (result) onClose();
        else if (!checked) setChecked(await onImport(text, true));
        else setResult(await onImport(text, false));
      }}
    />
  );
}

export function RejectedLines({ rejected }: { rejected: Rejection[] }) {
  if (rejected.length === 0) return null;
  return (
    <Notice tone="problem" title={`登録できない行が ${rejected.length} 件あります`}>
      <ul>
        {rejected.map(({ line, reasons }) => (
          <li key={line}>
            {line} 行目　{reasons.join("、")}
          </li>
        ))}
      </ul>
    </Notice>
  );
}

/** CSV ファイルを選ぶ欄。値はファイルの名前にし、中身は onRead に渡す */
export const csvField = (onRead: (csv: string) => void, field: Partial<FormField> = {}): FormField => ({
  name: "file",
  label: "CSV ファイル",
  type: "custom",
  required: true,
  ...field,
  render: ({ id, value, invalid, onChange }) => (
    <CsvFileInput
      id={id}
      label={field.label ?? "CSV"}
      fileName={value}
      invalid={invalid}
      onChoose={async (file) => {
        onRead(await readCsv(file));
        onChange(file.name);
      }}
    />
  ),
});

function CsvFileInput({
  id,
  label,
  fileName,
  invalid,
  onChoose,
}: {
  id: string;
  label: string;
  fileName: string;
  invalid: boolean;
  onChoose: (file: File) => void;
}) {
  const input = useRef<HTMLInputElement>(null);
  return (
    <div className="flex items-center gap-3">
      <Button id={id} variant="secondary" aria-invalid={invalid} onClick={() => input.current?.click()}>
        ファイルを選ぶ
      </Button>
      <span className="truncate text-muted-foreground">{fileName}</span>
      <input
        ref={input}
        type="file"
        accept=".csv"
        hidden
        aria-label={`${label}のファイルを選ぶ`}
        onChange={(event) => {
          const [file] = event.target.files ?? [];
          event.target.value = "";
          if (file) onChoose(file);
        }}
      />
    </div>
  );
}
