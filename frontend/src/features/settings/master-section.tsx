"use client";

import { PlusIcon } from "lucide-react";
import { useDeferredValue, useRef, useState } from "react";
import { ConfirmDialog } from "@/components/confirm-dialog";
import { DataTable, type Column } from "@/components/data-table";
import { FormDialog, type FormField, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Notice } from "@/components/notice";
import { Pager } from "@/components/pager";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import type { ApiError } from "@/lib/api";
import { formatPeriod, isActiveOn } from "@/lib/format";
import { matchesSearch } from "@/lib/search";
import { useNow } from "@/lib/use-now";
import { CsvImportDialog, type CsvImport } from "./csv-import-dialog";
import { useCan } from "./permissions";

type MasterRow = { id: number; validFrom?: string | null; validTo?: string | null };

type Props<Row extends MasterRow> = {
  title: string;
  note?: string;
  query: { data: unknown; error: ApiError | null; refetch: () => unknown };
  rows: Row[];
  nameHeader?: string;
  nameOf: (row: Row) => string;
  detailOf?: (row: Row) => React.ReactNode;
  /** 名前のほかに、探すときに使う文字 */
  searchOf?: (row: Row) => (string | null | undefined)[];
  columns: Column<Row>[];
  fields: FormField[];
  /** 追加するときだけ入れる項目。登録したあとは変えられない */
  newFields?: FormField[];
  /** 行ごとに足す操作 */
  rowActions?: (row: Row) => React.ReactNode;
  toValues: (row: Row) => FormValues;
  /** 追加するときの初めの値 */
  initial?: FormValues;
  /** 項目をまたぐ検査。直すときは、もとの行も渡る */
  validate?: (values: FormValues, row: Row | undefined) => Record<string, string | undefined>;
  /** 入力欄の下に出す説明や知らせ */
  formNote?: (values: FormValues, row: Row | undefined) => React.ReactNode;
  /** 登録したあとは変えられない項目 */
  lockedFields?: string[] | ((row: Row) => string[]);
  onRegister: (values: FormValues, period: Period) => Promise<unknown>;
  /** 適用日から変える。過去の記録は、当時の内容のまま残る（BR-018） */
  onChange?: (row: Row, values: FormValues, effectiveFrom: string) => Promise<unknown>;
  /** その場で直す。有効期間を持たないマスターで使う */
  onUpdate?: (row: Row, values: FormValues) => Promise<unknown>;
  onEnd?: (row: Row, lastDay: string) => Promise<unknown>;
  onRemove?: (row: Row) => Promise<unknown>;
  /** 消せない行 */
  isKept?: (row: Row) => boolean;
  /** 「消す」のほかの言い方をするとき。例：廃止 */
  removal?: { label: string; title: string; description: (row: Row) => string };
  /** 直すことも消すこともできない行。理由を返す */
  protect?: (row: Row) => string | undefined;
  /** いまは変えられない理由。渡すと、見るだけになる */
  readOnly?: string;
  /** 開始日を必ず入れるマスター */
  needsStart?: boolean;
  /** 権限がなくても変えられるマスター */
  isOpenToAll?: boolean;
  csv?: CsvImport;
  /** 見出しの横に足すボタン */
  actions?: React.ReactNode;
  /** 探すのとページ送りを、バックエンドに任せるとき。rows には、開いているページの分だけを渡す */
  paged?: Paged;
};

type Paged = {
  /** 探した後の、全体の件数 */
  total: number;
  /** 0 から数える */
  page: number;
  keyword: string;
  onTurn: (next: { page: number; keyword: string }) => void;
};

type Period = { validFrom: string | null; validTo: string | null };
type Dialog<Row> =
  { kind: "追加"; initial: FormValues } | { kind: "直す" | "終える" | "消す"; row: Row } | { kind: "CSV" };

const periodFields = (needsStart: boolean): FormField[] => [
  {
    name: "validFrom",
    label: needsStart ? "開始日" : "開始日（空なら、初めから）",
    type: "date",
    required: needsStart,
    width: "half",
  },
  { name: "validTo", label: "終了日", type: "date", width: "half" },
];

/** 1 ページの行 */
export const PAGE_SIZE = 50;

/** マスターの一覧と入力。追加、変更、期間の終わり、CSV の登録を、どのマスターでも同じように扱う */
export function MasterSection<Row extends MasterRow>(props: Props<Row>) {
  const { title, note, query, rows, nameHeader, nameOf, detailOf, searchOf, columns, actions, csv, protect, paged } =
    props;
  const { onChange, onUpdate, onEnd, onRemove, rowActions } = props;
  const {
    removal = { label: "消す", title: "登録を消しますか", description: (row) => `「${nameOf(row)}」を消します。` },
  } = props;
  const today = useNow()?.slice(0, 10) ?? "";
  const hasPermission = useCan("マスター編集");
  const canEdit = !props.readOnly && (props.isOpenToAll || hasPermission);
  const [keyword, setKeyword] = useState("");
  const [dialog, setDialog] = useState<Dialog<Row> | null>(null);
  const close = () => setDialog(null);
  const hasPeriod = onEnd !== undefined || props.needsStart === true;
  // 項目が少ないものは、複製しても手間が減らない
  const canCopy = props.fields.length + (props.newFields?.length ?? 0) > 2;
  const settled = useDeferredValue(keyword);
  const found = settled.trim()
    ? rows.filter((row) =>
        matchesSearch(settled, nameOf(row), ...(searchOf?.(row) ?? []).filter((text) => typeof text === "string")),
      )
    : rows;
  const top = useRef<HTMLElement>(null);
  const [turnedTo, setTurnedTo] = useState(0);
  // 行が減って、開いていたページがなくなったら、最後のページを出す
  const page = paged?.page ?? Math.min(turnedTo, Math.max(Math.ceil(found.length / PAGE_SIZE) - 1, 0));
  const total = paged?.total ?? found.length;
  const shown = paged ? rows : found.slice(page * PAGE_SIZE, (page + 1) * PAGE_SIZE);
  const turn = (next: { page: number; keyword: string }) => {
    if (paged) return paged.onTurn(next);
    setKeyword(next.keyword);
    setTurnedTo(next.page);
  };

  return (
    <section ref={top} aria-label={title}>
      <ScreenTitle title={title} note={note ?? `${total.toLocaleString()}件`}>
        <Input
          type="search"
          aria-label={`${title}を探す`}
          placeholder="探す"
          className="w-44"
          value={paged?.keyword ?? keyword}
          onChange={(event) => turn({ page: 0, keyword: event.target.value })}
        />
        {actions}
        {csv && (
          <Button variant="secondary" disabled={!canEdit} onClick={() => setDialog({ kind: "CSV" })}>
            CSV で登録
          </Button>
        )}
        <Button
          className="font-bold"
          disabled={!canEdit}
          onClick={() => setDialog({ kind: "追加", initial: props.initial ?? {} })}
        >
          <PlusIcon data-icon="inline-start" aria-hidden />
          追加
        </Button>
      </ScreenTitle>
      {!canEdit && (
        <Notice tone="info" className="mb-4">
          {props.readOnly ?? "見るだけです。変えるには「マスター編集」の権限が要ります。"}
        </Notice>
      )}
      <Loaded query={query}>
        {() => (
          <>
            <DataTable
              rows={shown.map((row) => ({ id: String(row.id), row }))}
              title={({ row }) => nameOf(row)}
              titleHeader={nameHeader}
              detail={detailOf && (({ row }) => detailOf(row))}
              empty="登録はまだありません。"
              columns={[
                ...columns.map((column) => ({ ...column, cell: ({ row }: { row: Row }) => column.cell(row) })),
                ...(hasPeriod
                  ? [
                      {
                        header: "期間",
                        width: "w-40",
                        cell: ({ row }: { row: Row }) => <PeriodCell {...row} />,
                      },
                    ]
                  : []),
                {
                  header: "操作",
                  width: hasPeriod ? "w-44" : "w-36",
                  cell: ({ row }: { row: Row }) => {
                    const reason =
                      protect?.(row) ?? (row.validTo && row.validTo < today ? "使い終わっています" : undefined);
                    const isDisabled = !canEdit || reason !== undefined;
                    const button = (label: string, onClick: () => void, className?: string) => (
                      <Button
                        variant="ghost"
                        size="xs"
                        className={className}
                        aria-label={`${nameOf(row)}を${label}`}
                        disabled={isDisabled}
                        title={reason}
                        onClick={onClick}
                      >
                        {label}
                      </Button>
                    );
                    return (
                      <span className="flex gap-0.5">
                        {(onChange || onUpdate) &&
                          button("直す", () => setDialog({ kind: "直す", row }), "text-info hover:text-info")}
                        {rowActions?.(row)}
                        {canCopy && (
                          <Button
                            variant="ghost"
                            size="xs"
                            aria-label={`${nameOf(row)}を複製`}
                            disabled={!canEdit}
                            onClick={() => setDialog({ kind: "追加", initial: props.toValues(row) })}
                          >
                            複製
                          </Button>
                        )}
                        {onEnd && button("終える", () => setDialog({ kind: "終える", row }), "text-muted-foreground")}
                        {onRemove &&
                          button(removal.label, () => setDialog({ kind: "消す", row }), "text-muted-foreground")}
                      </span>
                    );
                  },
                },
              ]}
            />
            <Pager
              page={page}
              size={PAGE_SIZE}
              total={total}
              onChange={(next) => {
                turn({ page: next, keyword: paged?.keyword ?? keyword });
                top.current?.scrollIntoView({ block: "start" });
              }}
            />
          </>
        )}
      </Loaded>

      {(dialog?.kind === "追加" || dialog?.kind === "直す") && (
        <EditDialog {...props} dialog={dialog} today={today} hasPeriod={hasPeriod} onClose={close} />
      )}
      {dialog?.kind === "終える" && (
        <FormDialog
          open
          onOpenChange={close}
          title="使うのを終える"
          description={`「${nameOf(dialog.row)}」は、終了日までは使えます。過去の記録は変わりません。`}
          fields={[{ name: "lastDay", label: "終了日", type: "date", required: true }]}
          initial={{ lastDay: today }}
          action="終える"
          onSave={async ({ lastDay }) => {
            await onEnd!(dialog.row, lastDay);
            close();
          }}
        />
      )}
      <ConfirmDialog
        open={dialog?.kind === "消す"}
        onOpenChange={close}
        title={removal.title}
        description={dialog?.kind === "消す" && removal.description(dialog.row)}
        action={removal.label}
        onConfirm={() => dialog?.kind === "消す" && onRemove!(dialog.row)}
      />
      {dialog?.kind === "CSV" && csv && <CsvImportDialog title={title} csv={csv} onClose={close} />}
    </section>
  );
}

/** 使える期間。今日が外れていれば、印を付ける */
export function PeriodCell({ validFrom = null, validTo = null }: Pick<MasterRow, "validFrom" | "validTo">) {
  const today = useNow()?.slice(0, 10) ?? "";
  return (
    <span className="flex items-center gap-1.5">
      {validFrom || validTo ? formatPeriod(validFrom, validTo) : "―"}
      {!isActiveOn(today, validFrom, validTo) && <Badge variant="outline">期間外</Badge>}
    </span>
  );
}

function EditDialog<Row extends MasterRow>({
  title,
  dialog,
  today,
  hasPeriod,
  fields,
  newFields = [],
  lockedFields,
  needsStart = false,
  toValues,
  validate,
  formNote,
  onRegister,
  onChange,
  onUpdate,
  onClose,
}: Props<Row> & {
  dialog: { kind: "追加"; initial: FormValues } | { kind: "直す" | "終える" | "消す"; row: Row };
  today: string;
  hasPeriod: boolean;
  onClose: () => void;
}) {
  const row = dialog.kind === "追加" ? undefined : dialog.row;
  const locked = !row || !lockedFields ? [] : typeof lockedFields === "function" ? lockedFields(row) : lockedFields;
  const usesEffectiveDate = row !== undefined && onChange !== undefined;
  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={`${title}を${row ? "直す" : "追加"}`}
      description={
        usesEffectiveDate
          ? "適用日から、新しい内容になります。過去の記録は、当時の内容のまま残ります。"
          : locked.length > 0
            ? "登録したあとに変えられない項目があります。変えるときは、複製して新しく作ってください。"
            : undefined
      }
      fields={[
        ...(row ? [] : newFields),
        ...fields.map((field) => (locked.includes(field.name) ? { ...field, disabled: true } : field)),
        ...(usesEffectiveDate
          ? [{ name: "effectiveFrom", label: "適用日", type: "date" as const, required: true, width: "half" as const }]
          : !row && hasPeriod
            ? periodFields(needsStart)
            : []),
      ]}
      initial={row ? { ...toValues(row), effectiveFrom: today } : dialog.kind === "追加" ? dialog.initial : undefined}
      validate={validate && ((values) => validate(values, row))}
      note={formNote && ((values) => formNote(values, row))}
      onSave={async ({ effectiveFrom, validFrom, validTo, ...values }) => {
        if (!row) await onRegister(values, { validFrom: validFrom || null, validTo: validTo || null });
        else if (onChange) await onChange(row, values, effectiveFrom);
        else await onUpdate!(row, values);
        onClose();
      }}
    />
  );
}
