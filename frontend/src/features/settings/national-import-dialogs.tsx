"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import type { DpcFilesInput, NationalMasterFilesInput, PreviewNationalMastersQuery } from "@/gql/graphql";
import { useAction } from "@/lib/query";
import { csvField } from "./csv-import-dialog";
import { DPC_FILES, NATIONAL_FILES, readRows, type FileKind } from "./national-files";

const PREVIEW = graphql(`
  query PreviewNationalMasters($files: NationalMasterFilesInput!) {
    previewNationalMasters(files: $files) {
      problems
      differences {
        master
        code
        change
        before
        after
      }
    }
  }
`);

const IMPORT = graphql(`
  mutation ImportNationalMasters($files: NationalMasterFilesInput!) {
    importNationalMasters(files: $files) {
      id
    }
  }
`);

const IMPORT_DPC = graphql(`
  mutation ImportDpcMasters($files: DpcFilesInput!) {
    importDpcMasters(files: $files) {
      classifications
      definitions
      codingChecks
    }
  }
`);

/** 読めなかった行と違いは、多いと何万件にもなるので、初めの分だけを見せる */
const MAX_SHOWN = 50;

type Files = Record<string, ReturnType<typeof readRows>>;

/** 種類ごとのファイルの欄。読んだ中身は、files に入れる */
function useFiles(kinds: FileKind[], onRead: () => void) {
  const [files, setFiles] = useState<Files>({});
  return {
    rows: Object.fromEntries(Object.entries(files).map(([key, { rows }]) => [key, rows])),
    problems: kinds.flatMap(({ key, label }) => (files[key]?.problems ?? []).map((problem) => `${label}　${problem}`)),
    count: Object.keys(files).length,
    fields: kinds.map(({ key, label, columns }) =>
      csvField(
        (csv) => {
          setFiles((all) => ({ ...all, [key]: readRows(csv, columns) }));
          onRead();
        },
        { name: key, label, required: false, width: "half" },
      ),
    ),
  };
}

/** 見出しの説明。ファイルを作るときに見る */
function Headers({ kinds }: { kinds: FileKind[] }) {
  return (
    <details className="text-xs text-muted-foreground">
      <summary className="cursor-pointer">ファイルの見出し（＊は必ず要るもの）</summary>
      <dl className="mt-2 flex flex-col gap-1.5">
        {kinds.map(({ key, label, columns }) => (
          <div key={key}>
            <dt className="font-bold">{label}</dt>
            <dd>{columns.map(({ header, required }) => `${header}${required ? "＊" : ""}`).join("、")}</dd>
          </div>
        ))}
      </dl>
    </details>
  );
}

function Problems({ title, problems }: { title: string; problems: string[] }) {
  if (problems.length === 0) return null;
  return (
    <Notice tone="problem" title={`${title}（${problems.length} 件）`}>
      <ul className="max-h-40 overflow-y-auto">
        {problems.slice(0, MAX_SHOWN).map((problem) => (
          <li key={problem}>{problem}</li>
        ))}
        {problems.length > MAX_SHOWN && <li>ほか {problems.length - MAX_SHOWN} 件</li>}
      </ul>
    </Notice>
  );
}

/** 国のファイルを検査し、前の版との違いを見てから、一つの版として登録する（UC-004） */
export function NationalImportDialog({
  onImported,
  onClose,
}: {
  onImported: (revisionId: number) => void;
  onClose: () => void;
}) {
  const act = useAction();
  const [preview, setPreview] = useState<PreviewNationalMastersQuery["previewNationalMasters"] | null>(null);
  const files = useFiles(NATIONAL_FILES, () => setPreview(null));
  const canImport = preview !== null && preview.problems.length === 0;
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title="国のファイルを取り込む"
      description="選んだ種類は、全件を入れます。選ばなかった種類は、前の版のまま続けます。同じ名称と適用開始日で取り込むと、訂正になります。"
      fields={[
        { name: "name", label: "版の名称", placeholder: "例：令和 10 年 6 月の改定", required: true, width: "half" },
        { name: "effectiveFrom", label: "適用開始日", type: "date", required: true, width: "half" },
        ...files.fields,
        { name: "abolishedCodes", label: "この版で廃止するコード（1 行に一つ）", type: "textarea" },
      ]}
      onValuesChange={(values) => {
        setPreview(null);
        return values;
      }}
      note={() => (
        <div className="flex flex-col gap-3">
          <Headers kinds={NATIONAL_FILES} />
          <Problems title="読めない行があります" problems={files.problems} />
          {preview && <Problems title="このままでは登録できません" problems={preview.problems} />}
          {preview && <Differences differences={preview.differences} />}
        </div>
      )}
      validate={() => ({
        name: files.count === 0 ? "ファイルを一つ以上選んでください。" : undefined,
        abolishedCodes: files.problems.length > 0 ? "読めない行を直してください。" : undefined,
      })}
      action={canImport ? "「準備中」の版として登録する" : "検査する"}
      onSave={async ({ name, effectiveFrom, abolishedCodes }) => {
        const input = {
          ...files.rows,
          name,
          effectiveFrom,
          abolishedCodes: abolishedCodes.split(/\s+/).filter(Boolean),
        } as NationalMasterFilesInput;
        if (!canImport) return setPreview((await act(PREVIEW, { files: input }, [])).previewNationalMasters);
        onImported((await act(IMPORT, { files: input })).importNationalMasters.id);
        onClose();
      }}
    />
  );
}

function Differences({ differences }: Pick<PreviewNationalMastersQuery["previewNationalMasters"], "differences">) {
  if (differences.length === 0) return <Notice tone="info">前の版と違いはありません。</Notice>;
  return (
    <section aria-label="前の版との違い" className="rounded-lg bg-muted px-4 py-3">
      <h3 className="mb-1.5 font-bold">前の版との違い（{differences.length} 件）</h3>
      <ul className="max-h-60 divide-y overflow-y-auto">
        {differences.slice(0, MAX_SHOWN).map(({ master, code, change, before, after }) => (
          <li key={`${master}${code}`} className="py-1.5">
            <span className="mr-2 text-muted-foreground">
              {change}　{master} {code}
            </span>
            {[before, after].filter(Boolean).join(" → ")}
          </li>
        ))}
        {differences.length > MAX_SHOWN && <li className="py-1.5">ほか {differences.length - MAX_SHOWN} 件</li>}
      </ul>
    </section>
  );
}

/** DPC の分類、定義表、コーディングの点検を取り込む（UC-008） */
export function DpcImportDialog({
  onImported,
  onClose,
}: {
  onImported: (message: string) => void;
  onClose: () => void;
}) {
  const act = useAction();
  const files = useFiles(DPC_FILES, () => undefined);
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title="DPC のファイルを取り込む"
      description="いまの分類は、適用開始日の前日で終わります。"
      fields={[
        { name: "effectiveFrom", label: "適用開始日", type: "date", required: true, width: "half" },
        ...files.fields.map((field) => ({ ...field, required: field.name !== "codingChecks" })),
      ]}
      validate={() => ({ effectiveFrom: files.problems.length > 0 ? "読めない行を直してください。" : undefined })}
      note={() => (
        <div className="flex flex-col gap-3">
          <Headers kinds={DPC_FILES} />
          <Problems title="読めない行があります" problems={files.problems} />
        </div>
      )}
      action="取り込む"
      onSave={async ({ effectiveFrom }) => {
        const { importDpcMasters: result } = await act(IMPORT_DPC, {
          files: { ...files.rows, effectiveFrom } as DpcFilesInput,
        });
        onImported(
          `DPC の分類 ${result.classifications} 件、定義 ${result.definitions} 件、点検 ${result.codingChecks} 件を取り込みました。`,
        );
        onClose();
      }}
    />
  );
}
