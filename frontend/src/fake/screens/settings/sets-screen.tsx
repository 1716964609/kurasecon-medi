"use client";

import { PlusIcon } from "lucide-react";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { FormDialog, SEPARATOR, type FormValues } from "@/components/form-dialog";
import { ActionGroup, ActionItem } from "@/components/layout/actions";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Notice } from "@/components/notice";
import { SearchList } from "@/components/search-list";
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
import { SAMPLE_PROCEDURES } from "@/fake/calculate";
import { nextId, useFakeStore } from "@/fake/store";
import { ORDER_KINDS, type OrderSet } from "@/fake/types";
import { OrderDialog, type OrderTarget } from "@/fake/screens/orders/order-dialog";
import { summarizeOrder } from "@/fake/screens/orders/order-forms";
import { addDays, formatShortDate } from "@/lib/format";
import { cn } from "@/lib/utils";
import { MasterSection } from "./master-section";
import { TEMPLATE_MASTER } from "./masters";
import { SettingsLayout } from "./settings-layout";
import { useCanEditMasters } from "./use-master";

const TABS = ["セット", "記録のテンプレート"] as const;
const VIEWS = ["すべて", "廃止されたコードを含む"] as const;
const USES = ["外来診療録", "入院オーダー", "会計", "会計依頼"];

/** S35 セットとテンプレート（UC-012、UC-045） */
export function SetsScreen() {
  const [tab, setTab] = useState<(typeof TABS)[number]>("セット");
  return (
    <SettingsLayout current="セットとテンプレート">
      <div className="mb-5">
        <Chips label="種類" options={TABS} value={tab} onChange={setTab} />
      </div>
      {tab === "セット" ? <Sets /> : <MasterSection master={TEMPLATE_MASTER} />}
    </SettingsLayout>
  );
}

function Sets() {
  const { data, update } = useFakeStore();
  const canEdit = useCanEditMasters();
  const [view, setView] = useState<(typeof VIEWS)[number]>("すべて");
  const [editingId, setEditingId] = useState<string | null>(null);
  const [isAdding, setIsAdding] = useState(false);

  const today = data.now.slice(0, 10);
  const rows = data.orderSets
    .filter((s) => view === "すべて" || s.retiredItems.length > 0)
    .sort((a, b) => a.folder.localeCompare(b.folder) || a.name.localeCompare(b.name));
  const editing = data.orderSets.find((s) => s.id === editingId);

  /** 使っているセットは直さず、複製して、古いほうを今日で終わらせる（BR-021） */
  function duplicate(set: OrderSet) {
    const id = nextId(data.orderSets);
    const startDate = addDays(today, 1);
    update((d) => ({
      orderSets: [
        ...d.orderSets.map((s) => (s.id === set.id ? { ...s, endDate: today } : s)),
        { ...set, id, startDate, endDate: undefined },
      ],
    }));
    setEditingId(id);
  }

  function add(values: FormValues) {
    const id = nextId(data.orderSets);
    update((d) => ({
      orderSets: [
        ...d.orderSets,
        {
          id,
          folder: values.folder,
          name: values.name,
          use: values.use as OrderSet["use"],
          startDate: values.startDate,
          diseases: [],
          orders: [],
          retiredItems: [],
        },
      ],
    }));
    setIsAdding(false);
    setEditingId(id);
  }

  return (
    <>
      <ScreenTitle title="セット" note={`${rows.length}件`}>
        <Chips label="絞り込み" options={VIEWS} value={view} onChange={setView} />
        <Button className="font-bold" disabled={!canEdit} onClick={() => setIsAdding(true)}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          追加
        </Button>
      </ScreenTitle>
      <DataTable
        rows={rows}
        title={(s) => s.name}
        titleHeader="セット"
        detail={(s) => s.folder}
        empty="当てはまるセットはありません。"
        columns={[
          { header: "用途", width: "w-28", cell: (s) => s.use },
          {
            header: "内容",
            width: "w-1/3",
            wrap: true,
            cell: (s) => (
              <>
                {[
                  s.record && "記録",
                  ...s.diseases,
                  ...s.orders.map((o) => o.kind),
                  ...(s.procedures ?? []).map((p) => p.name),
                ]
                  .filter(Boolean)
                  .join("、")}
                {s.retiredItems.length > 0 && (
                  <Badge variant="problem" className="ml-2">
                    廃止 {s.retiredItems.length}
                  </Badge>
                )}
              </>
            ),
          },
          {
            header: "期間",
            width: "w-40",
            cell: (s) => (
              <span className="flex items-center gap-1.5">
                {formatShortDate(s.startDate)}～{s.endDate && formatShortDate(s.endDate)}
                {s.endDate && s.endDate < today && <Badge variant="outline">期間外</Badge>}
              </span>
            ),
          },
          {
            header: "操作",
            width: "w-32",
            cell: (s) =>
              s.startDate > today ? (
                <Button variant="ghost" size="xs" disabled={!canEdit} onClick={() => setEditingId(s.id)}>
                  直す
                </Button>
              ) : (
                <Button variant="ghost" size="xs" disabled={!canEdit || !!s.endDate} onClick={() => duplicate(s)}>
                  複製して直す
                </Button>
              ),
          },
        ]}
      />
      <FormDialog
        open={isAdding}
        onOpenChange={setIsAdding}
        title="セットを追加"
        fields={[
          { name: "folder", label: "フォルダ", required: true, width: "half" },
          { name: "name", label: "名称", required: true, width: "half" },
          { name: "use", label: "用途", type: "select", options: USES, required: true, width: "half" },
          { name: "startDate", label: "開始日", type: "date", required: true, width: "half" },
        ]}
        initial={{ startDate: addDays(today, 1) }}
        action="中身を作る"
        onSave={add}
      />
      {editing && <SetEditor key={editing.id} set={editing} onClose={() => setEditingId(null)} />}
    </>
  );
}

/** 会計のセットに入れる診療行為と回数 */
function Procedures({
  set: { procedures = [] },
  onChange,
}: {
  set: OrderSet;
  onChange: (procedures: NonNullable<OrderSet["procedures"]>) => void;
}) {
  return (
    <section aria-label="診療行為" className="flex flex-col gap-3">
      <ul className="divide-y border-y">
        {procedures.map(({ name, count }) => (
          <li key={name} className="flex items-center gap-3 py-2">
            <span className="flex-1 font-medium">{name}</span>
            <Input
              type="number"
              min={1}
              aria-label={`${name}の回数`}
              className="h-7.5 w-18 text-right"
              value={count}
              onChange={(event) =>
                onChange(
                  procedures.map((p) =>
                    p.name === name ? { ...p, count: Math.max(1, Number(event.target.value)) } : p,
                  ),
                )
              }
            />
            <Button
              variant="ghost"
              size="xs"
              className="text-muted-foreground"
              onClick={() => onChange(procedures.filter((p) => p.name !== name))}
            >
              消す
            </Button>
          </li>
        ))}
        {procedures.length === 0 && <li className="py-3 text-muted-foreground">まだありません。</li>}
      </ul>
      <SearchList
        label="診療行為を足す"
        items={SAMPLE_PROCEDURES.filter(({ name }) => !procedures.some((p) => p.name === name))}
        fields={(procedure) => [procedure.name, procedure.code]}
        itemKey={(procedure) => procedure.name}
        placeholder="診療行為の名前で探す"
        onSelect={({ name }) => onChange([...procedures, { name, count: 1 }])}
      >
        {(procedure) => (
          <>
            <span className="w-8 text-xs text-muted-foreground">{procedure.code}</span>
            <span className="font-bold">{procedure.name}</span>
          </>
        )}
      </SearchList>
    </section>
  );
}

/** セットの中身。オーダーは、診察や病棟と同じ入力で作る */
function SetEditor({ set, onClose }: { set: OrderSet; onClose: () => void }) {
  const { data, update } = useFakeStore();
  const [target, setTarget] = useState<OrderTarget | null>(null);
  const [isEditingText, setIsEditingText] = useState(false);
  // 会計のセットには、オーダーではなく診療行為を入れる
  const isAccounting = set.use === "会計";

  // 入院のセットには、リハビリと食事を入れない（BR-112）
  const kinds = ORDER_KINDS.filter(
    (kind) => set.use !== "入院オーダー" || (kind !== "リハビリ" && kind !== "食事"),
  ).filter((kind) => set.use !== "会計依頼" || kind === "会計依頼");

  function change(values: Partial<OrderSet>) {
    update((d) => ({ orderSets: d.orderSets.map((s) => (s.id === set.id ? { ...s, ...values } : s)) }));
  }

  return (
    <Dialog open onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="flex max-h-[calc(100dvh-4rem)] flex-col sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>{set.name}</DialogTitle>
          <DialogDescription>
            {set.folder}　{set.use}　{formatShortDate(set.startDate)} から
          </DialogDescription>
        </DialogHeader>
        <div className="grid min-h-0 grid-cols-[1fr_12rem] gap-5 overflow-y-auto">
          <div className={cn("flex flex-col gap-4", isAccounting && "col-span-2")}>
            {set.retiredItems.map((name) => (
              <Notice
                key={name}
                tone="problem"
                title={`${name}は廃止されました`}
                action="このセットから外す"
                onAction={() => change({ retiredItems: set.retiredItems.filter((item) => item !== name) })}
              >
                新しい項目に替えるときは、右から足してください。
              </Notice>
            ))}
            {isAccounting && <Procedures set={set} onChange={(procedures) => change({ procedures })} />}
            <section aria-label="記録と傷病名" hidden={isAccounting} className="rounded-lg bg-muted px-4 py-3">
              <div className="flex items-center justify-between">
                <h3 className="font-bold">記録と傷病名</h3>
                <Button variant="ghost" size="xs" onClick={() => setIsEditingText(true)}>
                  直す
                </Button>
              </div>
              <p className="whitespace-pre-wrap">{set.record || "記録のひな型はありません。"}</p>
              <p className="mt-1 text-muted-foreground">{set.diseases.join("、") || "傷病名はありません。"}</p>
            </section>
            <section aria-label="オーダー" hidden={isAccounting}>
              <h3 className="mb-1 font-bold">オーダー</h3>
              <ul className="divide-y border-y">
                {set.orders.map((order, index) => (
                  <li key={index} className="flex items-center gap-3 py-2">
                    <strong className="w-20">{order.kind}</strong>
                    <span className="flex-1">{summarizeOrder(order)}</span>
                    <Button
                      variant="ghost"
                      size="xs"
                      className="text-muted-foreground"
                      onClick={() => change({ orders: set.orders.filter((_, i) => i !== index) })}
                    >
                      消す
                    </Button>
                  </li>
                ))}
                {set.orders.length === 0 && <li className="py-3 text-muted-foreground">まだありません。</li>}
              </ul>
            </section>
          </div>
          <ActionGroup hidden={isAccounting}>
            {kinds.map((kind) => (
              <ActionItem key={kind} onClick={() => setTarget({ kind })}>
                {kind}を足す
              </ActionItem>
            ))}
          </ActionGroup>
        </div>
        <DialogFooter>
          <Button onClick={onClose}>閉じる</Button>
        </DialogFooter>
        <OrderDialog
          target={target}
          scope={set.use === "入院オーダー" ? "入院" : "外来"}
          today={data.now.slice(0, 10)}
          onClose={() => setTarget(null)}
          onSave={({ content }) => {
            change({ orders: [...set.orders, content] });
            setTarget(null);
          }}
        />
        <FormDialog
          open={isEditingText}
          onOpenChange={setIsEditingText}
          title="記録と傷病名"
          fields={[
            { name: "record", label: "記録のひな型", type: "textarea" },
            { name: "diseases", label: "傷病名", type: "multi", options: data.diseaseMasters.map((m) => m.name) },
          ]}
          initial={{ record: set.record ?? "", diseases: set.diseases.join(SEPARATOR) }}
          onSave={({ record, diseases }) => {
            change({ record: record || undefined, diseases: diseases ? diseases.split(SEPARATOR) : [] });
            setIsEditingText(false);
          }}
        />
      </DialogContent>
    </Dialog>
  );
}
