"use client";

import { FormDialog, type FormValues } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { useFakeStore } from "@/fake/store";
import type { OrderSet } from "@/fake/types";
import { summarizeOrder } from "./order-forms";

const labelOf = (set: OrderSet) => `${set.folder}／${set.name}`;

/** D08 のうち、セットからの展開（UC-045） */
export function SetDialog({
  open,
  uses,
  today,
  onOpenChange,
  onExpand,
}: {
  open: boolean;
  /** この場面で使えるセットの用途 */
  uses: OrderSet["use"][];
  today: string;
  onOpenChange: (open: boolean) => void;
  onExpand: (set: OrderSet, startDate: string) => void;
}) {
  const { data } = useFakeStore();
  const sets = data.orderSets.filter(
    (set) => uses.includes(set.use) && set.startDate <= today && (!set.endDate || set.endDate >= today),
  );
  const setOf = (values: FormValues) => sets.find((set) => labelOf(set) === values.set);

  return (
    <FormDialog
      open={open}
      onOpenChange={onOpenChange}
      title="セットから入れる"
      description="展開したあとで、一つずつ直せます。"
      fields={[
        { name: "set", label: "セット", type: "select", options: sets.map(labelOf), required: true },
        { name: "startDate", label: "開始日", type: "date", required: true, when: () => !uses.includes("会計") },
      ]}
      initial={{ startDate: today }}
      note={(values) => {
        const set = setOf(values);
        if (!set) return null;
        return (
          <div className="flex flex-col gap-2.5">
            <ul className="divide-y rounded-lg bg-muted px-4 py-1">
              {set.record && <li className="py-2">記録のひな型</li>}
              {set.diseases.map((name) => (
                <li key={name} className="py-2">
                  傷病名　{name}
                </li>
              ))}
              {set.orders.map((order, index) => (
                <li key={index} className="py-2">
                  {order.kind}　{summarizeOrder(order)}
                </li>
              ))}
              {set.procedures?.map(({ name, count }) => (
                <li key={name} className="flex justify-between py-2">
                  {name}
                  <span>{count}回</span>
                </li>
              ))}
            </ul>
            {set.retiredItems.length > 0 && (
              <Notice tone="problem" title="使えない項目があります">
                {set.retiredItems.join("、")}は廃止されたので、展開しません。新しい項目に替えてください。
              </Notice>
            )}
          </div>
        );
      }}
      action="展開する"
      onSave={(values) => onExpand(setOf(values)!, values.startDate ?? today)}
    />
  );
}
