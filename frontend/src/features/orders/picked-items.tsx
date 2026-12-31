"use client";

import { XIcon } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";

/** 探して選んだ項目。フォームの値は、この配列の JSON */
export type PickedItem = { key: string; name: string; unit?: string; quantity?: string; note?: string };

export const parsePicked = (value: string | undefined): PickedItem[] => (value ? JSON.parse(value) : []);

/** 「medicine:12」から、種類が合うときだけ番号を取り出す */
export function idIn(key: string, kind: "procedure" | "medicine" | "equipment" | "service"): string | null {
  const [found, id] = [key.slice(0, key.indexOf(":")), key.slice(key.indexOf(":") + 1)];
  return found === kind ? id : null;
}

/** 項目を探して足し、数量や補足を入れる */
export function PickedItems({
  value,
  quantityLabel,
  noteLabel,
  search,
  onChange,
}: {
  value: string;
  /** 省くと、数量を入れない */
  quantityLabel?: string;
  noteLabel?: string;
  search: (add: (item: PickedItem) => void) => React.ReactNode;
  onChange: (value: string) => void;
}) {
  const items = parsePicked(value);
  const change = (next: PickedItem[]) => onChange(next.length > 0 ? JSON.stringify(next) : "");
  const edit = (index: number, values: Partial<PickedItem>) =>
    change(items.map((item, i) => (i === index ? { ...item, ...values } : item)));

  return (
    <div className="flex flex-col gap-2">
      {items.length > 0 && (
        <ul className="divide-y rounded-lg bg-muted px-3">
          {items.map((item, index) => (
            <li key={`${item.key}-${index}`} className="flex items-center gap-2.5 py-2">
              <span className="min-w-0 flex-1 font-medium">{item.name}</span>
              {noteLabel && (
                <Input
                  aria-label={`${item.name}の${noteLabel}`}
                  placeholder={noteLabel}
                  className="w-44 bg-background"
                  maxLength={200}
                  value={item.note ?? ""}
                  onChange={(event) => edit(index, { note: event.target.value })}
                />
              )}
              {quantityLabel && (
                <Input
                  type="number"
                  min={0}
                  step="any"
                  aria-label={`${item.name}の${quantityLabel}`}
                  className="w-20 bg-background text-right"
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
            </li>
          ))}
        </ul>
      )}
      {search((item) => change([...items, item]))}
    </div>
  );
}
