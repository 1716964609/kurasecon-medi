"use client";

import { useId, useState } from "react";
import { Field, FieldError, OptionSelect, toChoice, type Option } from "@/components/form";
import { CONTINUE, Refusal } from "@/components/refusal";
import { SearchList } from "@/components/search-list";
import { Slip, SlipPart } from "@/components/slip";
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
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { useSubmit } from "@/lib/use-submit";
import { cn } from "@/lib/utils";

export type FormValues = Record<string, string>;

export type FormField = {
  name: string;
  label: string;
  /** check の値は「はい」か空。multi の値は「、」でつなぐ。search は候補を文字で探して選ぶ。rows の値は、行の配列の JSON。custom は render で描く */
  type?:
    | "text"
    | "search"
    | "multi"
    | "number"
    | "date"
    | "month"
    | "time"
    | "datetime-local"
    | "email"
    | "select"
    | "textarea"
    | "check"
    | "rows"
    | "custom";
  render?: (props: {
    id: string;
    value: string;
    invalid: boolean;
    onChange: (value: string) => void;
  }) => React.ReactNode;
  options?: readonly Option[];
  /** multi の候補を、見出しを付けて分ける。options はこの並びにする */
  groups?: readonly { label: string; options: readonly Option[] }[];
  /** rows の 1 行の項目 */
  columns?: readonly FormField[];
  required?: boolean;
  unit?: string;
  placeholder?: string;
  /** 伝票の形にするときの区切り。例：何を、いつ。SlipForm の並びで出す */
  part?: string;
  /** 1 行に占める幅。省くと 1 行全体 */
  width?: "half" | "third";
  maxLength?: number;
  /** この条件のときだけ出す */
  when?: (values: FormValues) => boolean;
  disabled?: boolean;
};

export const YES = "はい";
export const CLOSE = "閉じる";
export const SEPARATOR = "、";
/** 選ばないことを表す候補。値も名前も、候補にある「なし」（例：主食なし）と重ならないものにする */
const NOT_SELECTED = "-";
const notSelected = (options: readonly Option[] = []) => ({
  value: NOT_SELECTED,
  label: options.some((option) => toChoice(option).label === "なし") ? "選ばない" : "なし",
});

type Props = {
  fields: FormField[];
  initial?: FormValues;
  /** まだ触っていない欄に入れておく値。後から届いてもよい */
  suggested?: FormValues;
  /** 項目をまたぐ検査。項目の名前ごとに理由を返す */
  validate?: (values: FormValues) => Record<string, string | undefined>;
  /** 入力に合わせて変わる説明や知らせ */
  note?: (values: FormValues) => React.ReactNode;
  /** 一つを変えたときに、ほかの項目も埋める。例：ひな型を選ぶと本文が入る。suggested の値は入っていない */
  onValuesChange?: (values: FormValues, changed: string) => FormValues;
  action?: string;
  /**
   * 待つものを返すと、終わるまで二重に押せない。断られたら、理由を出して開いたままにする。
   * 注意を確かめて続けるときは、acceptsWarnings が true になる
   */
  onSave: (values: FormValues, acceptsWarnings: boolean) => unknown;
  /** 渡すと、左下に「削除」を出す */
  onDelete?: () => unknown;
  /** 渡すと、伝票の形で出す。parts は区切りの並び */
  slip?: { name: string; head: React.ReactNode; parts: readonly string[] };
};

/** 入力の重ねる表示。エラーは保存を押したときにまとめて出す（NFR-031）。 */
export function FormDialog({
  open,
  onOpenChange,
  title,
  description,
  wide,
  ...props
}: Props & {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  title: string;
  description?: React.ReactNode;
  wide?: boolean;
}) {
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className={cn("flex max-h-[calc(100dvh-4rem)] flex-col", wide && "sm:max-w-2xl")}>
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          {description && <DialogDescription>{description}</DialogDescription>}
        </DialogHeader>
        <FormBody {...props} onSave={props.onSave} />
      </DialogContent>
    </Dialog>
  );
}

function FormBody({
  fields,
  initial,
  suggested,
  validate,
  note,
  onValuesChange,
  action = "保存",
  onSave,
  onDelete,
  slip,
}: Props) {
  const id = useId();
  const [entered, setEntered] = useState<FormValues>(initial ?? {});
  const values = { ...suggested, ...entered };
  const [errors, setErrors] = useState<Record<string, string | undefined>>({});
  const visible = fields.filter((field) => !field.when || field.when(values));
  const { isSending, reasons, needsConfirmation, submit, clear } = useSubmit();

  function save(event: React.FormEvent) {
    event.preventDefault();
    event.stopPropagation(); // 入力の中から開いたとき、元のフォームには伝えない
    const found: Record<string, string | undefined> = { ...validate?.(values) };
    for (const field of visible) {
      if (field.required && !values[field.name]?.trim())
        found[field.name] =
          `${field.label}を${["select", "search", "multi", "custom"].includes(field.type ?? "") ? "選んで" : "入れて"}ください。`;
    }
    for (const { name, type, columns = [] } of visible) {
      if (type !== "rows" || !values[name] || found[name]) continue;
      const missing = (JSON.parse(values[name]) as FormValues[])
        .flatMap((row) => columns.filter((c) => c.required && (!c.when || c.when(row)) && !row[c.name]?.trim()))
        .at(0);
      if (missing) found[name] = `${missing.label}を入れてください。`;
    }
    setErrors(found);
    if (Object.values(found).some(Boolean)) return;
    submit((acceptsWarnings) =>
      onSave(
        Object.fromEntries(visible.map((field) => [field.name, values[field.name]?.trim() ?? ""])),
        acceptsWarnings,
      ),
    );
  }

  const item = (field: FormField) => (
    <FormItem
      key={field.name}
      id={`${id}-${field.name}`}
      field={field}
      value={values[field.name] ?? ""}
      error={errors[field.name]}
      onChange={(value) => {
        const next = { ...entered, [field.name]: value };
        setEntered(onValuesChange ? onValuesChange(next, field.name) : next);
        setErrors({ ...errors, [field.name]: undefined });
        clear();
      }}
    />
  );

  return (
    <form onSubmit={save} noValidate className="flex min-h-0 flex-col gap-4">
      {slip ? (
        <div className="scroll-sheet -mx-1 flex min-h-0 flex-col gap-4 px-1 pb-3">
          {note && <div className="empty:hidden">{note(values)}</div>}
          <Slip name={slip.name} head={slip.head}>
            {slip.parts
              .map((part) => ({ part, own: visible.filter((field) => field.part === part) }))
              .filter(({ own }) => own.length > 0)
              .map(({ part, own }) => (
                <SlipPart key={part} label={part}>
                  <div className="grid grid-cols-6 gap-3">{own.map(item)}</div>
                </SlipPart>
              ))}
          </Slip>
        </div>
      ) : (
        <div className="-mx-1 grid min-h-0 grid-cols-6 gap-4 overflow-y-auto px-1 pb-1">
          {visible.map(item)}
          {note && <div className="col-span-6 empty:hidden">{note(values)}</div>}
        </div>
      )}
      <Refusal reasons={reasons} needsConfirmation={needsConfirmation} />
      <DialogFooter>
        {onDelete && (
          <Button
            variant="ghost"
            className="mr-auto text-problem hover:text-problem"
            disabled={isSending}
            onClick={() => submit(onDelete)}
          >
            削除
          </Button>
        )}
        {/* 見るだけのときは「閉じる」だけにする */}
        {action !== CLOSE && <DialogClose render={<Button variant="secondary" />}>やめる</DialogClose>}
        <Button type="submit" disabled={isSending}>
          {needsConfirmation ? CONTINUE : action}
        </Button>
      </DialogFooter>
    </form>
  );
}

function FormItem({
  id,
  field,
  value,
  error,
  onChange,
}: {
  id: string;
  field: FormField;
  value: string;
  error?: string;
  onChange: (value: string) => void;
}) {
  // スマートフォンでは、半分の幅に日時が入らない
  const span =
    field.width === "half"
      ? "col-span-6 sm:col-span-3"
      : field.width === "third"
        ? "col-span-3 sm:col-span-2"
        : "col-span-6";

  if (field.type === "check") {
    return (
      <div className={cn("self-end", span)}>
        <label className="flex items-center gap-2 py-2">
          <input
            type="checkbox"
            className="size-4.5 accent-primary"
            checked={value === YES}
            disabled={field.disabled}
            onChange={(event) => onChange(event.target.checked ? YES : "")}
          />
          {field.label}
        </label>
        <FieldError>{error}</FieldError>
      </div>
    );
  }
  if (field.type === "rows") {
    const rows: FormValues[] = value ? JSON.parse(value) : [];
    const change = (next: FormValues[]) => onChange(next.length > 0 ? JSON.stringify(next) : "");
    return (
      <fieldset className={cn("flex flex-col gap-3", span)}>
        <legend className="mb-2 font-medium">{field.label}</legend>
        {rows.map((row, index) => (
          <div key={index} className="grid grid-cols-6 items-end gap-3 border-b pb-3">
            {field.columns
              ?.filter((column) => !column.when || column.when(row))
              .map((column) => (
                <FormItem
                  key={column.name}
                  id={`${id}-${index}-${column.name}`}
                  field={column}
                  value={row[column.name] ?? ""}
                  onChange={(next) => change(rows.map((r, i) => (i === index ? { ...r, [column.name]: next } : r)))}
                />
              ))}
            <Button
              variant="ghost"
              size="xs"
              className="col-span-6 justify-self-end text-muted-foreground"
              onClick={() => change(rows.filter((_, i) => i !== index))}
            >
              この行を消す
            </Button>
          </div>
        ))}
        <Button variant="secondary" size="sm" className="self-start" onClick={() => change([...rows, {}])}>
          {field.label}を足す
        </Button>
        <FieldError>{error}</FieldError>
      </fieldset>
    );
  }
  if (field.type === "multi") {
    const selected = value ? value.split(SEPARATOR) : [];
    return (
      <fieldset className={cn("flex flex-col gap-2", span)}>
        <legend className="mb-2 font-medium">{field.label}</legend>
        {(field.groups ?? [{ label: "", options: field.options ?? [] }]).map((group) => (
          <div
            key={group.label}
            className={cn(
              field.groups
                ? "grid grid-cols-[repeat(auto-fill,minmax(8.5rem,1fr))] gap-x-3 border-t border-rule pt-1.5"
                : "flex flex-wrap items-center gap-2",
            )}
          >
            {group.label && <span className="col-span-full text-xs text-muted-foreground">{group.label}</span>}
            {group.options.map(toChoice).map((option) => (
              <label
                key={option.value}
                className={cn(
                  "flex items-center gap-1.5 has-checked:font-bold",
                  field.groups
                    ? "min-h-8 rounded-sm px-1 has-checked:bg-accent"
                    : "h-8.5 rounded-lg bg-muted px-3.5 has-checked:bg-accent has-checked:text-accent-foreground",
                )}
              >
                <input
                  type="checkbox"
                  className="size-4 accent-primary"
                  checked={selected.includes(option.value)}
                  onChange={(event) =>
                    onChange(
                      // 並び順は、いつも候補の順にする
                      field
                        .options!.map((o) => toChoice(o).value)
                        .filter((value) => (value === option.value ? event.target.checked : selected.includes(value)))
                        .join(SEPARATOR),
                    )
                  }
                />
                {option.label}
              </label>
            ))}
          </div>
        ))}
        <FieldError>{error}</FieldError>
      </fieldset>
    );
  }
  return (
    <Field id={id} label={field.label} error={error} className={span}>
      {field.type === "custom" ? (
        field.render?.({ id, value, invalid: !!error, onChange })
      ) : field.type === "search" ? (
        value ? (
          <div className="flex h-9.5 items-center justify-between rounded-lg bg-muted pr-1.5 pl-3 font-medium">
            {(field.options ?? []).map(toChoice).find((option) => option.value === value)?.label ?? value}
            <Button type="button" variant="ghost" size="xs" onClick={() => onChange("")}>
              選び直す
            </Button>
          </div>
        ) : (
          <SearchList
            id={id}
            label={field.label}
            items={(field.options ?? []).map(toChoice)}
            fields={(option) => [option.label]}
            itemKey={(option) => option.value}
            placeholder={field.placeholder ?? "名前で探す"}
            invalid={!!error}
            onSelect={(option) => onChange(option.value)}
          >
            {(option) => <span>{option.label}</span>}
          </SearchList>
        )
      ) : field.type === "select" ? (
        <OptionSelect
          id={id}
          value={value || null}
          // 必須でないときは、選んだあとで空に戻せるようにする
          options={field.required ? (field.options ?? []) : [notSelected(field.options), ...(field.options ?? [])]}
          placeholder={field.required ? undefined : notSelected(field.options).label}
          invalid={!!error}
          disabled={field.disabled}
          onChange={(next) => onChange(next === NOT_SELECTED ? "" : (next ?? ""))}
        />
      ) : field.type === "textarea" ? (
        <Textarea
          id={id}
          className="min-h-24 bg-paper"
          maxLength={field.maxLength}
          placeholder={field.placeholder}
          value={value}
          aria-invalid={!!error}
          disabled={field.disabled}
          onChange={(event) => onChange(event.target.value)}
        />
      ) : (
        <div className="flex items-center gap-2">
          <Input
            id={id}
            type={field.type ?? "text"}
            min={field.type === "number" ? 0 : undefined}
            step={field.type === "number" ? "any" : undefined}
            maxLength={field.maxLength}
            placeholder={field.placeholder}
            value={value}
            aria-invalid={!!error}
            disabled={field.disabled}
            onChange={(event) => onChange(event.target.value)}
          />
          {field.unit && <span className="whitespace-nowrap">{field.unit}</span>}
        </div>
      )}
    </Field>
  );
}
