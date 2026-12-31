"use client";

import { useState } from "react";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { useFakeStore } from "@/fake/store";
import type { LabTestItem, Order, Patient } from "@/fake/types";
import { formatDate, formatDateTime, formatShortDate } from "@/lib/format";
import { cn } from "@/lib/utils";
import {
  groupByCategory,
  judgeResult,
  labOrdersOf,
  rangeLabel,
  resultItemsOf,
  saveResults,
  type LabTestOrderRecord,
} from "./results";

/** 検体検査 1 件の結果。まだなければ入力から始める（UC-076） */
export function LabResultDialog({
  order,
  patient,
  onClose,
}: {
  order: Order | null;
  patient: Patient;
  onClose: () => void;
}) {
  return (
    <Dialog open={order !== null} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        {order?.kind === "検体検査" && <Results key={order.id} order={order} patient={patient} onClose={onClose} />}
      </DialogContent>
    </Dialog>
  );
}

function Results({ order, patient, onClose }: { order: LabTestOrderRecord; patient: Patient; onClose: () => void }) {
  const { data, update } = useFakeStore();
  const results = data.labResults.filter((r) => r.orderId === order.id);
  const [isEditing, setIsEditing] = useState(results.length === 0);
  const [values, setValues] = useState(() =>
    Object.fromEntries(results.map((r) => [r.item, { value: r.value, comment: r.comment ?? "" }])),
  );
  const canEnter = order.status === "有効";
  const groups = groupByCategory(data, resultItemsOf(data, order));

  /** 同じ項目の、この検査より前の結果 */
  function previousOf(item: LabTestItem) {
    const before = labOrdersOf(data, patient, data.now.slice(0, 10)).filter((o) => o.startDate! < order.startDate!);
    for (const { id, startDate } of before) {
      const found = data.labResults.find((r) => r.orderId === id && r.item === item.name);
      if (found) return `${found.value}（${formatShortDate(startDate!).slice(3)}）`;
    }
    return "―";
  }

  function change(name: string, part: Partial<{ value: string; comment: string }>) {
    setValues({ ...values, [name]: { ...(values[name] ?? { value: "", comment: "" }), ...part } });
  }

  function save(event: React.FormEvent) {
    event.preventDefault();
    const entered = Object.entries(values)
      .map(([item, v]) => ({ item, value: v.value.trim(), comment: v.comment.trim() }))
      .filter((v) => v.value !== "");
    if (entered.length === 0) return;
    update((d) => saveResults(d, order, patient, entered, "入力"));
    setIsEditing(false);
  }

  return (
    <form onSubmit={save} className="flex min-h-0 flex-col gap-4">
      <DialogHeader>
        <DialogTitle>{isEditing ? "結果を入力" : "検体検査の結果"}</DialogTitle>
        <DialogDescription>
          <span className="mr-3 font-bold text-foreground">{patient.name}</span>
          {patient.patientNumber}　{formatDate(order.startDate!)} の検査
          {!canEnter && `　オーダーは「${order.status}」です。`}
        </DialogDescription>
      </DialogHeader>
      <div className="min-h-0 overflow-y-auto">
        <table className="w-full table-fixed">
          <thead className="text-left text-xs text-muted-foreground">
            <tr className="[&>th]:pb-2 [&>th]:font-normal">
              <th scope="col">項目</th>
              <th scope="col" className="w-40">
                値
              </th>
              <th scope="col" className="w-28">
                基準値
              </th>
              <th scope="col" className="w-32">
                前回
              </th>
              <th scope="col" className="w-48">
                コメント
              </th>
            </tr>
          </thead>
          {groups.map(({ category, items }) => (
            <tbody key={category}>
              <tr>
                <th scope="rowgroup" colSpan={5} className="border-b pt-3 pb-1 text-left text-[0.8125rem] font-bold">
                  {category}
                </th>
              </tr>
              {items.map((item) => {
                const result = results.find((r) => r.item === item.name);
                const entered = values[item.name];
                const flag = isEditing ? judgeResult(item, entered?.value ?? "", patient) : result?.flag;
                return (
                  <tr key={item.name} className="[&>td]:border-b [&>td]:py-1.5 [&>td]:align-top">
                    <td className="pr-3">
                      <span className="font-medium">{item.name}</span>
                      {result && result.revisions.length > 0 && !isEditing && (
                        <span className="block text-xs text-muted-foreground">
                          {result.revisions.map((r) => (
                            <span key={r.at} className="block">
                              直す前 {r.value}　{r.by} {formatDateTime(r.at)}
                            </span>
                          ))}
                        </span>
                      )}
                    </td>
                    <td>
                      <span className="flex items-center gap-1.5">
                        {isEditing ? (
                          <Input
                            aria-label={`${item.name}の値`}
                            inputMode="decimal"
                            className="h-8 w-20 text-right"
                            value={entered?.value ?? ""}
                            onChange={(event) => change(item.name, { value: event.target.value })}
                          />
                        ) : result ? (
                          <span className={cn(flag && "font-bold")}>{result.value}</span>
                        ) : (
                          <span className="text-muted-foreground">結果待ち</span>
                        )}
                        {(isEditing || result) && <span className="text-xs text-muted-foreground">{item.unit}</span>}
                        {flag && <Badge variant="problem">{flag}</Badge>}
                      </span>
                    </td>
                    <td className="text-muted-foreground">{rangeLabel(item, patient)}</td>
                    <td className="text-muted-foreground">{previousOf(item)}</td>
                    <td>
                      {isEditing ? (
                        <Input
                          aria-label={`${item.name}のコメント`}
                          className="h-8"
                          maxLength={500}
                          value={entered?.comment ?? ""}
                          onChange={(event) => change(item.name, { comment: event.target.value })}
                        />
                      ) : (
                        result?.comment
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          ))}
        </table>
      </div>
      <p className="text-xs text-muted-foreground">
        {isEditing
          ? "まだ出ていない項目は、空のまま保存できます。基準値は見本です。"
          : results.length > 0 &&
            `${results[0].source}：${results[0].by}　${formatDateTime(results[0].at)}　結果があるので、オーダーは変えられません。`}
      </p>
      <DialogFooter>
        {isEditing ? (
          <>
            <Button variant="secondary" onClick={results.length > 0 ? () => setIsEditing(false) : onClose}>
              やめる
            </Button>
            <Button type="submit" disabled={!canEnter}>
              結果を保存
            </Button>
          </>
        ) : (
          <>
            <Button variant="secondary" onClick={() => setIsEditing(true)}>
              結果を直す
            </Button>
            <Button onClick={onClose}>閉じる</Button>
          </>
        )}
      </DialogFooter>
    </form>
  );
}
