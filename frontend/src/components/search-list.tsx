"use client";

import { useState } from "react";
import { Input } from "@/components/ui/input";
import { matchesSearch } from "@/lib/search";
import { cn } from "@/lib/utils";

type Props<Item> = {
  id?: string;
  label: string;
  itemKey: (item: Item) => string;
  placeholder: string;
  autoFocus?: boolean;
  invalid?: boolean;
  className?: string;
  onSelect: (item: Item) => void;
  children: (item: Item) => React.ReactNode;
};

/** 手元の候補から、文字で探して一つ選ぶ。 */
export function SearchList<Item>({
  items,
  fields,
  minLength = 1,
  onSelect,
  ...props
}: Props<Item> & {
  items: Item[];
  /** 探す対象にする文字 */
  fields: (item: Item) => string[];
  minLength?: number;
}) {
  const [keyword, setKeyword] = useState("");
  const isSearching = keyword.trim().length >= minLength;
  return (
    <SearchResults
      {...props}
      keyword={keyword}
      onKeywordChange={setKeyword}
      found={isSearching ? items.filter((item) => matchesSearch(keyword, ...fields(item))).slice(0, 8) : undefined}
      onSelect={(item) => {
        setKeyword("");
        onSelect(item);
      }}
    />
  );
}

/** 探す文字の欄と、見つかった候補。候補が一つのときは Enter で選べる。 */
export function SearchResults<Item>({
  id,
  label,
  itemKey,
  placeholder,
  autoFocus,
  invalid,
  className,
  keyword,
  found,
  foundLabel,
  note,
  hint,
  onKeywordChange,
  onFocus,
  onSelect,
  children,
}: Props<Item> & {
  keyword: string;
  /** まだ探していないときは渡さない */
  found: Item[] | undefined;
  /** 候補の上に出す見出し */
  foundLabel?: string;
  /** 候補の下に出す説明 */
  note?: string | false;
  /** まだ探していないときに、欄の下に出す説明 */
  hint?: string | false;
  onKeywordChange: (keyword: string) => void;
  onFocus?: () => void;
}) {
  return (
    <div className="flex flex-col gap-2">
      <Input
        id={id}
        type="search"
        autoComplete="off"
        autoFocus={autoFocus}
        aria-label={label}
        aria-invalid={invalid}
        placeholder={placeholder}
        className={cn("bg-background ring-1 ring-border", className)}
        value={keyword}
        onFocus={onFocus}
        onChange={(event) => onKeywordChange(event.target.value)}
        onKeyDown={(event) => {
          // 変換を確定する Enter では動かさない
          if (event.key !== "Enter" || event.nativeEvent.isComposing) return;
          event.preventDefault();
          if (found?.length === 1) onSelect(found[0]);
        }}
      />
      {hint && <p className="px-1 text-xs text-muted-foreground">{hint}</p>}
      {found && (
        <ul
          aria-label={foundLabel}
          className="max-h-60 divide-y divide-border overflow-y-auto rounded-lg bg-background ring-1 ring-border"
        >
          {foundLabel && (
            <li aria-hidden className="bg-muted px-3.5 py-1 text-xs text-muted-foreground">
              {foundLabel}
            </li>
          )}
          {found.map((item) => (
            <li key={itemKey(item)}>
              <button
                type="button"
                className="flex w-full items-baseline gap-3 px-3.5 py-2 text-left max-sm:flex-wrap max-sm:gap-x-2.5 max-sm:gap-y-0.5 outline-none hover:bg-secondary focus-visible:bg-secondary"
                onClick={() => onSelect(item)}
              >
                {children(item)}
              </button>
            </li>
          ))}
          {found.length === 0 && <li className="px-3.5 py-2 text-muted-foreground">見つかりません。</li>}
          {note && <li className="px-3.5 py-2 text-xs text-muted-foreground">{note}</li>}
        </ul>
      )}
    </div>
  );
}
