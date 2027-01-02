"use client";

import { XIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

/** 探して選んだ項目。フォームの値は、この配列の JSON */
export type PickedItem = {
  key: string;
  name: string;
  unit?: string;
  quantity?: string;
  note?: string;
  /** 区分だけを決めたとき、項目を選ぶための値（BR-527） */
  values?: Record<string, string>;
  /** 実施した時間（分）。麻酔などの、時間で増える加算に使う（BR-528） */
  minutes?: string;
};

export const parsePicked = (value: string | undefined): PickedItem[] => (value ? JSON.parse(value) : []);

/** 「medicine:12」から、種類が合うときだけ番号を取り出す */
export function idIn(key: string, kind: "procedure" | "medicine" | "equipment" | "service" | "section"): string | null {
  const [found, id] = [key.slice(0, key.indexOf(":")), key.slice(key.indexOf(":") + 1)];
  return found === kind ? id : null;
}

/** 時間で点数が増える項目。いまの点数表では、麻酔だけである（BR-528） */
const takesTime = ({ name, minutes }: PickedItem) => minutes !== undefined || /麻酔|神経ブロック併施/.test(name);

/** 項目を探して足し、数量や補足を入れる */
export function PickedItems({
  value,
  quantityLabel,
  noteLabel,
  search,
  more,
  onChange,
}: {
  value: string;
  /** 省くと、数量を入れない */
  quantityLabel?: string;
  noteLabel?: string;
  search: (add: (item: PickedItem) => void) => React.ReactNode;
  /** 項目の下に足す入力 */
  more?: (item: PickedItem, edit: (values: Partial<PickedItem>) => void) => React.ReactNode;
  onChange: (value: string) => void;
}) {
  const items = parsePicked(value);
  const change = (next: PickedItem[]) => onChange(next.length > 0 ? JSON.stringify(next) : "");
  const edit = (index: number, values: Partial<PickedItem>) =>
    change(items.map((item, i) => (i === index ? { ...item, ...values } : item)));

  return (
    <div className="flex flex-col gap-2">
      {items.length > 0 && (
        <ul className="divide-y divide-rule rounded-sm border border-rule px-3">
          {items.map((item, index) => (
            <li key={`${item.key}-${index}`} className="flex flex-wrap items-center gap-2.5 py-2">
              <span className="min-w-32 flex-1 font-medium">{item.name}</span>
              {quantityLabel && (
                <Input
                  type="number"
                  min={0}
                  step="any"
                  aria-label={`${item.name}の${quantityLabel}`}
                  className="w-20 text-right"
                  value={item.quantity ?? ""}
                  onChange={(event) => edit(index, { quantity: event.target.value })}
                />
              )}
              {item.unit && <span className="whitespace-nowrap">{item.unit}</span>}
              <Button
                variant="ghost"
                size="icon-sm"
                aria-label={`${item.name}を消す`}
                onClick={() => change(items.filter((_, i) => i !== index))}
              >
                <XIcon aria-hidden />
              </Button>
              {takesTime(item) && (
                <label className="flex basis-full items-center gap-2">
                  <span className="text-xs text-muted-foreground">実施時間</span>
                  <Input
                    type="number"
                    min={1}
                    aria-label={`${item.name}の実施時間`}
                    className="w-20 text-right"
                    value={item.minutes ?? ""}
                    onChange={(event) => edit(index, { minutes: event.target.value })}
                  />
                  分
                </label>
              )}
              {more?.(item, (values) => edit(index, values))}
              {noteLabel && (
                <Input
                  aria-label={`${item.name}の${noteLabel}`}
                  placeholder={noteLabel}
                  className="h-8 basis-full"
                  maxLength={200}
                  value={item.note ?? ""}
                  onChange={(event) => edit(index, { note: event.target.value })}
                />
              )}
            </li>
          ))}
        </ul>
      )}
      {search((item) => change([...items, item]))}
    </div>
  );
}
