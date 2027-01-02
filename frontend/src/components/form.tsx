"use client";

import { Label } from "@/components/ui/label";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { cn } from "@/lib/utils";

/** 名前、入力欄、エラーの組 */
export function Field({
  id,
  label,
  error,
  className,
  children,
}: {
  id: string;
  label: string;
  error?: string;
  className?: string;
  children: React.ReactNode;
}) {
  return (
    <div className={cn("flex min-w-0 flex-col gap-2", className)}>
      <Label htmlFor={id}>{label}</Label>
      {children}
      <FieldError>{error}</FieldError>
    </div>
  );
}

/** 入力の誤り。なければ出さない */
export function FieldError({ children }: { children: string | undefined }) {
  if (!children) return null;
  return (
    <p role="alert" className="text-[0.8125rem] text-problem">
      {children}
    </p>
  );
}

/** 選択肢。値と表示が同じなら、文字だけを渡す */
export type Choice = { value: string; label: string };
export type Option = string | Choice;

export const toChoice = (option: Option): Choice =>
  typeof option === "string" ? { value: option, label: option } : option;

/** 一覧から一つを選ぶ */
export function OptionSelect({
  id,
  value,
  options,
  invalid,
  disabled,
  placeholder = "選んでください",
  label,
  className,
  onChange,
}: {
  id: string;
  value: string | null;
  options: readonly Option[];
  invalid?: boolean;
  disabled?: boolean;
  placeholder?: string;
  /** Field の外で使うときの名前 */
  label?: string;
  className?: string;
  onChange: (value: string | null) => void;
}) {
  const choices = options.map(toChoice);
  return (
    <Select items={choices} value={value} disabled={disabled} onValueChange={onChange}>
      <SelectTrigger id={id} aria-label={label} aria-invalid={invalid} className={cn("w-full", className)}>
        <SelectValue placeholder={placeholder} />
      </SelectTrigger>
      {/* 候補が欄より長いときは、切らずに広げる */}
      <SelectContent
        alignItemWithTrigger={false}
        className="w-max max-w-(--available-width) min-w-[max(var(--anchor-width),9rem)]"
      >
        {choices.map((choice) => (
          <SelectItem key={choice.value} value={choice.value}>
            {choice.label}
          </SelectItem>
        ))}
      </SelectContent>
    </Select>
  );
}
