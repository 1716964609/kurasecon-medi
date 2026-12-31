"use client";

import { useState } from "react";
import { FormDialog, YES } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { parseMaster } from "@/features/diseases/disease-dialog";
import { AccountingItemSearch } from "@/features/orders/item-search";
import { idIn, parsePicked, PickedItems } from "@/features/orders/picked-items";
import type { OrderSetItemInput } from "@/gql/graphql";
import { diseaseField } from "./code-field";
import { isYes } from "./master-values";
import { SET_ORDER_KINDS, SetOrderDialog } from "./set-order-dialog";

/** セットの中身の 1 項目。unusableCodes は、もう使えないコード */
export type SetItem = OrderSetItemInput & { displayName: string; unusableCodes?: string[] };

const TEXTS = ["記録", "傷病名", "会計項目"] as const;
type Adding = (typeof TEXTS)[number] | (typeof SET_ORDER_KINDS)[number];

/** セットの中身。使う場面によって、入れられるものが違う */
export function SetItems({
  items,
  scope,
  today,
  invalid,
  onChange,
}: {
  items: SetItem[];
  scope: "外来" | "入院" | "会計";
  today: string;
  invalid: boolean;
  onChange: (items: SetItem[]) => void;
}) {
  const [adding, setAdding] = useState<Adding | null>(null);
  const [editing, setEditing] = useState<number | null>(null);
  const choices: Adding[] = scope === "会計" ? ["会計項目"] : [...TEXTS, ...SET_ORDER_KINDS];
  const close = () => {
    setAdding(null);
    setEditing(null);
  };
  const add = (...next: SetItem[]) => {
    onChange([...items, ...next]);
    close();
  };
  const order = SET_ORDER_KINDS.find((kind) => kind === adding);

  return (
    <div className="flex flex-col gap-3">
      <ul aria-label="セットの中身" className="divide-y rounded-lg bg-muted px-4">
        {items.map((item, index) => (
          <li key={index} className="flex items-start gap-3 py-2">
            <Badge variant="secondary" className="shrink-0">
              {item.itemKind}
            </Badge>
            <span className="min-w-0 flex-1 whitespace-pre-wrap">
              {item.itemKind === "記録" ? item.content : item.displayName}
              {!!item.unusableCodes?.length && (
                <Badge variant="problem" className="ml-2">
                  使えない：{item.unusableCodes.join("、")}
                </Badge>
              )}
            </span>
            {item.itemKind === "記録" && (
              <Button variant="ghost" size="xs" onClick={() => setEditing(index)}>
                直す
              </Button>
            )}
            <Button
              variant="ghost"
              size="xs"
              className="text-muted-foreground"
              aria-label={`${item.displayName}を消す`}
              onClick={() => onChange(items.filter((_, i) => i !== index))}
            >
              消す
            </Button>
          </li>
        ))}
        {items.length === 0 && (
          <li className={invalid ? "py-3 text-problem" : "py-3 text-muted-foreground"}>まだありません。</li>
        )}
      </ul>
      <div className="flex flex-wrap gap-1.5">
        {choices.map((choice) => (
          <Button key={choice} variant="secondary" size="sm" onClick={() => setAdding(choice)}>
            {choice}を足す
          </Button>
        ))}
      </div>

      {(adding === "記録" || editing !== null) && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title="記録のひな型"
          fields={[{ name: "content", label: "記録に入れる文章", type: "textarea", required: true }]}
          initial={editing === null ? undefined : { content: items[editing].content }}
          action={editing === null ? "足す" : "直す"}
          onSave={({ content }) => {
            const item: SetItem = { itemKind: "記録", content, displayName: content };
            if (editing === null) return add(item);
            onChange(items.map((old, index) => (index === editing ? item : old)));
            close();
          }}
        />
      )}
      {adding === "傷病名" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title="傷病名を足す"
          fields={[
            diseaseField({ name: "disease", label: "傷病名", required: true }),
            { name: "isMain", label: "主病", type: "check", width: "half" },
            { name: "isSuspected", label: "疑い", type: "check", width: "half" },
          ]}
          action="足す"
          onSave={({ disease, isMain, isSuspected }) => {
            const { code, name } = parseMaster(disease)!;
            add({
              itemKind: "傷病名",
              content: JSON.stringify({ diseaseCode: code, isMain: isYes(isMain), isSuspected: isYes(isSuspected) }),
              displayName: `${name}${isSuspected === YES ? "の疑い" : ""}`,
            });
          }}
        />
      )}
      {adding === "会計項目" && (
        <FormDialog
          open
          onOpenChange={(open) => !open && close()}
          title="会計項目を足す"
          fields={[
            {
              name: "items",
              label: "項目",
              type: "custom",
              required: true,
              render: ({ id, value, invalid, onChange }) => (
                <PickedItems
                  value={value}
                  quantityLabel="数量"
                  search={(pick) => (
                    <AccountingItemSearch
                      id={id}
                      on={today}
                      invalid={invalid}
                      onSelect={({ key, name, unit, medicineCode }) =>
                        // 採用薬は改定で番号が変わるので、国のマスターのコードで持つ
                        pick({ key: medicineCode ? `code:${medicineCode}` : key, name, unit, quantity: "1" })
                      }
                    />
                  )}
                  onChange={onChange}
                />
              ),
            },
          ]}
          validate={({ items }) => ({
            items: parsePicked(items).some(({ quantity }) => !(Number(quantity) > 0))
              ? "数量を入れてください。"
              : undefined,
          })}
          action="足す"
          onSave={(values) =>
            add(
              ...parsePicked(values.items).map(({ key, name, unit = "", quantity }): SetItem => {
                const serviceId = idIn(key, "service");
                return {
                  itemKind: "算定項目",
                  content: JSON.stringify({
                    procedureCode: idIn(key, "procedure") ?? undefined,
                    equipmentCode: idIn(key, "equipment") ?? undefined,
                    medicineCode: key.startsWith("code:") ? key.slice(5) : undefined,
                    nonInsuredServiceId: serviceId ? Number(serviceId) : undefined,
                    quantity: Number(quantity),
                  }),
                  displayName: `${name} ${quantity}${unit}`,
                };
              }),
            )
          }
        />
      )}
      {order && (
        <SetOrderDialog
          kind={order}
          isInpatient={scope === "入院"}
          today={today}
          onAdd={(item) => add({ itemKind: "オーダー", ...item })}
          onClose={close}
        />
      )}
    </div>
  );
}
