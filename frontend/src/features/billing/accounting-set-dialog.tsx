"use client";

import { FormDialog } from "@/components/form-dialog";
import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import type { CalculationUnitInput } from "@/gql/graphql";
import { execute } from "@/lib/api";
import { useData } from "@/lib/query";

const SETS = graphql(`
  query AccountingSets($patientId: Long!, $on: Date!) {
    orderSets(kind: "会計", patientId: $patientId, on: $on) {
      orderSet {
        id
        name
        accountingScope
      }
      items {
        displayName
      }
    }
  }
`);

const SET_ITEMS = graphql(`
  query AccountingItemsOfSet($id: Long!, $on: Date!) {
    accountingItemsOfSet(orderSetId: $id, on: $on) {
      procedureCode
      medicineCode
      equipmentCode
      nonInsuredServiceId
      quantity
    }
  }
`);

/** 会計のセットから、算定する項目を足す（UC-045） */
export function AccountingSetDialog({
  scope,
  patientId,
  on,
  onAdd,
  onClose,
}: {
  scope: "外来" | "入院";
  patientId: number;
  on: string;
  onAdd: (inputs: CalculationUnitInput[]) => Promise<unknown>;
  onClose: () => void;
}) {
  const { data } = useData(SETS, { patientId, on });
  const sets = (data?.orderSets ?? []).filter(
    ({ orderSet }) => orderSet.accountingScope !== (scope === "外来" ? "入院のみ" : "外来のみ"),
  );
  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="会計のセットから足す"
      description="足したあとで、一つずつ直せます。"
      fields={[
        {
          name: "set",
          label: "セット",
          type: "select",
          options: sets.map(({ orderSet: { id, name } }) => ({ value: String(id), label: name })),
          required: true,
        },
      ]}
      note={({ set }) => {
        const items = sets.find(({ orderSet }) => String(orderSet.id) === set)?.items;
        if (data && sets.length === 0) return <Notice tone="info">この会計で使えるセットは、まだありません。</Notice>;
        return (
          items && (
            <ul aria-label="セットの中身" className="divide-y rounded-lg bg-muted px-4 py-1">
              {items.map(({ displayName }, index) => (
                <li key={index} className="py-2">
                  {displayName}
                </li>
              ))}
            </ul>
          )
        );
      }}
      action="足す"
      onSave={async ({ set }) => {
        const { accountingItemsOfSet: items } = await execute(SET_ITEMS, { id: Number(set), on });
        await onAdd(items.map((item) => ({ items: [item] })));
        onClose();
      }}
    />
  );
}
