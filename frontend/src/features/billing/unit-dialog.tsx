"use client";

import { FormDialog, YES, type FormField, type FormValues } from "@/components/form-dialog";
import { Input } from "@/components/ui/input";
import type { CalculationUnitChangeInput, CalendarItemChangeInput } from "@/gql/graphql";
import { plain } from "@/features/orders/order-summary";
import { OptionSelect, type Choice } from "@/components/form";
import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import { useAction } from "@/lib/query";
import { usesAccidentFees } from "./accident-charge";
import { describeUnit, isNonInsured, type Combination, type Item, type UnitLike } from "./accounting";
import { CATEGORY_CHOICES } from "./category";

const CLAIM_TYPES = ["自動", "常に出来高", "入院料に包括", "算定しない"];
const SITES = ["四肢", "手"];
const CHANGE_COLUMN = graphql(`
  mutation ChangeStatementColumn($itemId: Long!, $column: StatementColumn) {
    changeStatementColumn(calculationItemId: $itemId, column: $column)
  }
`);

/** 自賠責の明細書の欄。点数の項目と金額の項目では、選べる欄が違う（BR-308） */
type StatementColumn = NonNullable<Item["item"]["statementColumn"]>;
const POINT_COLUMNS: StatementColumn[] = ["技術", "薬剤等"];
const FEE_COLUMNS: StatementColumn[] = ["診察", "その他", "食事"];
/** 選び直した欄を、初めの値に戻す */
const DEFAULT_COLUMN = "初期値";

/** 労災の倍率を掛けられる、処置、手術、リハビリ（BR-214） */
const SITE_CATEGORIES = ["40", "50", "80"];

export type UnitChange = {
  unit: Omit<CalculationUnitChangeInput, "times">;
  departmentId?: number;
  /** 変えたものだけ */
  items: CalendarItemChangeInput[];
};

type ItemDraft = { quantity: string; comment: string; column: string; isRemoved: boolean; removesRate: boolean };

const draftOf = ({ item }: Item): ItemDraft => ({
  quantity: plain(item.quantity),
  comment: item.commentValue ?? "",
  column: item.statementColumn ?? "",
  isRemoved: false,
  removesRate: false,
});

/** 一つの算定単位の、保険、診療識別、包括の有無と、中の項目を直す（UC-058 の手順 5、UC-065 の手順 5） */
export function UnitDialog({
  unit: target,
  description,
  combinations,
  departments,
  onSave,
  onClose,
}: {
  unit: UnitLike;
  description?: string;
  combinations: Combination[];
  /** コストカレンダーだけで選ぶ */
  departments?: Choice[];
  onSave: (change: UnitChange) => Promise<unknown>;
  onClose: () => void;
}) {
  const act = useAction();
  const { unit, items } = target;
  const isInsured = !isNonInsured(target);
  const isAccident = ({ insurance }: FormValues) =>
    combinations.some((combination) => String(combination.id) === insurance && usesAccidentFees(combination));
  const fields: FormField[] = [
    ...(isInsured
      ? [
          {
            name: "insurance",
            label: "保険",
            type: "select" as const,
            options: combinations.map(({ id, name }) => ({ value: String(id), label: name })),
            required: true,
            width: "half" as const,
          },
          {
            name: "category",
            label: "診療識別",
            type: "select" as const,
            options: CATEGORY_CHOICES,
            required: true,
            width: "half" as const,
          },
        ]
      : []),
    { name: "claimType", label: "包括の有無", type: "select", options: CLAIM_TYPES, required: true, width: "half" },
    ...(departments
      ? [
          {
            name: "department",
            label: "診療科",
            type: "select" as const,
            options: departments,
            required: unit.departmentId !== null,
            width: "half" as const,
          },
        ]
      : []),
    {
      name: "site",
      label: "労災の倍率を掛ける部位",
      type: "select",
      options: SITES,
      width: "half",
      when: (values) => isAccident(values) && SITE_CATEGORIES.includes(values.category),
    },
    {
      name: "items",
      label: "中の項目",
      type: "custom",
      render: ({ value, onChange }) => (
        <ItemEditor items={items} drafts={JSON.parse(value)} onChange={(drafts) => onChange(JSON.stringify(drafts))} />
      ),
    },
  ];

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={describeUnit(target)}
      description={description}
      fields={fields}
      initial={{
        insurance: String(unit.insuranceCombinationId),
        category: unit.categoryCode,
        claimType: unit.claimType,
        department: String(unit.departmentId ?? ""),
        site: unit.accidentSite ?? "",
        items: JSON.stringify(Object.fromEntries(items.map((item) => [item.item.id, draftOf(item)]))),
      }}
      // 欄を変えると計算し直され、算定単位の番号が変わることがある。ほかの変更とは、続けて送れない
      validate={(values) => ({
        items:
          changedColumns(items, values).length > 0 && hasChange(toChange(target, values, isInsured))
            ? "明細書の欄は、ほかの内容と分けて保存してください。"
            : undefined,
      })}
      note={(values) =>
        departments &&
        changedColumns(items, values).length > 0 && (
          <Notice tone="info">明細書の欄は、この項目を付けたすべての日で変わります。</Notice>
        )
      }
      onSave={async (values) => {
        const columns = changedColumns(items, values);
        for (const change of columns) await act(CHANGE_COLUMN, change);
        if (columns.length === 0) await onSave(toChange(target, values, isInsured));
        onClose();
      }}
    />
  );
}

/** 明細書の欄を選び直した項目 */
function changedColumns(items: Item[], values: FormValues) {
  const drafts = JSON.parse(values.items) as Record<number, ItemDraft>;
  return items.flatMap(({ item }) => {
    const { column } = drafts[item.id];
    if (column === (item.statementColumn ?? "")) return [];
    return [{ itemId: item.id, column: column === DEFAULT_COLUMN ? null : (column as StatementColumn) }];
  });
}

const hasChange = ({ unit, departmentId, items }: UnitChange) =>
  items.length > 0 ||
  departmentId !== undefined ||
  Object.values(unit).some((value) => value !== undefined && value !== false);

/** 変えたところだけを送る */
function toChange({ unit, items }: UnitLike, values: FormValues, isInsured: boolean): UnitChange {
  const changed = <Value,>(next: Value, before: unknown) => (next === before ? undefined : next);
  const drafts = JSON.parse(values.items) as Record<number, ItemDraft>;
  const site = (values.site || null) as typeof unit.accidentSite;
  return {
    unit: {
      claimType: changed(values.claimType as typeof unit.claimType, unit.claimType),
      ...(isInsured && {
        insuranceCombinationId: changed(Number(values.insurance), unit.insuranceCombinationId),
        categoryCode: changed(values.category, unit.categoryCode),
        accidentSite: changed(site, unit.accidentSite) || undefined,
        clearsAccidentSite: unit.accidentSite !== null && site === null,
      }),
    },
    departmentId: changed(Number(values.department) || undefined, unit.departmentId ?? undefined),
    items: items.flatMap((view) => {
      const { quantity, comment, isRemoved, removesRate } = drafts[view.item.id];
      const before = draftOf(view);
      if (quantity === before.quantity && comment === before.comment && !isRemoved && !removesRate) return [];
      return [
        {
          calculationItemId: view.item.id,
          isRemoved,
          removesRate,
          quantity: changed(quantity, before.quantity),
          commentValue: changed(comment, before.comment),
        },
      ];
    }),
  };
}

function ItemEditor({
  items,
  drafts,
  onChange,
}: {
  items: Item[];
  drafts: Record<number, ItemDraft>;
  onChange: (drafts: Record<number, ItemDraft>) => void;
}) {
  const edit = (id: number, values: Partial<ItemDraft>) => onChange({ ...drafts, [id]: { ...drafts[id], ...values } });
  return (
    <ul className="divide-y rounded-lg bg-muted px-3.5">
      {items.map(({ item, name, code }) => {
        const draft = drafts[item.id];
        return (
          <li key={item.id} className="flex flex-wrap items-center gap-x-3 gap-y-1.5 py-2">
            <span className="min-w-0 flex-1">
              <span className="font-medium">{name}</span>
              <span className="ml-2 text-xs text-muted-foreground">{code}</span>
            </span>
            {item.commentMasterId !== null ? (
              <Input
                aria-label={`${name}に記入する値`}
                className="w-44 bg-background"
                disabled={draft.isRemoved}
                value={draft.comment}
                onChange={(event) => edit(item.id, { comment: event.target.value })}
              />
            ) : (
              <Input
                type="number"
                min={0}
                step="any"
                aria-label={`${name}の数量`}
                className="w-22 bg-background text-right"
                disabled={draft.isRemoved}
                value={draft.quantity}
                onChange={(event) => edit(item.id, { quantity: event.target.value })}
              />
            )}
            {item.statementColumn !== null && (
              <OptionSelect
                id={`column-${item.id}`}
                label={`${name}の明細書の欄`}
                className="w-26 bg-background"
                value={draft.column}
                options={[
                  ...(POINT_COLUMNS.includes(item.statementColumn) ? POINT_COLUMNS : FEE_COLUMNS),
                  ...(item.isColumnManual ? [DEFAULT_COLUMN] : []),
                ]}
                onChange={(column) => column && edit(item.id, { column })}
              />
            )}
            {item.ratePercent !== null && (
              <CheckLabel
                label={`点数に掛ける ${item.ratePercent}% を外す`}
                checked={draft.removesRate}
                onChange={(removesRate) => edit(item.id, { removesRate })}
              />
            )}
            <CheckLabel label="消す" checked={draft.isRemoved} onChange={(isRemoved) => edit(item.id, { isRemoved })} />
          </li>
        );
      })}
    </ul>
  );
}

function CheckLabel({
  label,
  checked,
  onChange,
}: {
  label: string;
  checked: boolean;
  onChange: (checked: boolean) => void;
}) {
  return (
    <label className="flex items-center gap-1.5 text-xs">
      <input
        type="checkbox"
        className="size-4 accent-primary"
        checked={checked}
        value={YES}
        onChange={(event) => onChange(event.target.checked)}
      />
      {label}
    </label>
  );
}
