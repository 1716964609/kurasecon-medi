"use client";

import { useState } from "react";
import { FormDialog, type FormValues } from "@/components/form-dialog";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { graphql } from "@/gql";
import type { OrderSetChoicesQuery } from "@/gql/graphql";
import { execute } from "@/lib/api";
import { useAction, useData } from "@/lib/query";
import type { Encounter } from "./order-actions";

const SETS = graphql(`
  query OrderSetChoices($patientId: Long!, $on: Date!) {
    orderSets(patientId: $patientId, on: $on) {
      orderSet {
        id
        kind
        name
        orderSetFolderId
      }
      items {
        itemKind
      }
    }
    orderSetFolders {
      id
      name
    }
    clinicalDocumentTypes {
      id
      name
    }
  }
`);

const EXPAND = graphql(`
  query ExpandedSet($id: Long!, $patientId: Long!, $startDate: Date!) {
    expandOrderSet(orderSetId: $id, patientId: $patientId, startDate: $startDate) {
      items {
        itemKind
        content
        displayName
        unusableCodes
      }
    }
  }
`);

const APPLY = graphql(`
  mutation ApplyOrderSet($id: Long!, $header: OrderHeaderInput!, $items: [OrderSetItemInput!]!, $documentTypeId: Long) {
    applyOrderSet(orderSetId: $id, header: $header, items: $items, clinicalDocumentTypeId: $documentTypeId) {
      orders {
        doctorName
      }
    }
  }
`);

type SetKind = OrderSetChoicesQuery["orderSets"][number]["orderSet"]["kind"];

/** D08 のうち、セットからの展開（UC-045） */
export function SetDialog({
  kinds,
  patientId,
  encounter,
  doctorId,
  today,
  beforeApply,
  onClose,
}: {
  /** この場面で使えるセットの用途 */
  kinds: SetKind[];
  patientId: number;
  encounter: Encounter;
  /** 職員が代わりに入力するときの担当医 */
  doctorId: number | null;
  today: string;
  /** 書きかけの診療録を先に保存する */
  beforeApply?: () => Promise<unknown>;
  onClose: () => void;
}) {
  const act = useAction();
  const { data } = useData(SETS, { patientId, on: today });
  const [skipped, setSkipped] = useState<number[]>([]);

  const folderOf = (id: number | null) => data?.orderSetFolders.find((folder) => folder.id === id)?.name;
  const options = (data?.orderSets ?? [])
    .filter(({ orderSet }) => kinds.includes(orderSet.kind))
    .map(({ orderSet: { id, name, orderSetFolderId } }) => ({
      value: String(id),
      label: [folderOf(orderSetFolderId), name].filter(Boolean).join("／"),
    }));

  /** 入院の記録には、分類を選ぶ */
  const needsType = ({ set }: FormValues) =>
    encounter.hospitalizationId !== undefined &&
    !!data?.orderSets.some(
      ({ orderSet, items }) => String(orderSet.id) === set && items.some(({ itemKind }) => itemKind === "記録"),
    );

  async function apply({ set, startDate, documentType }: FormValues, acceptsWarnings: boolean) {
    const id = Number(set);
    await beforeApply?.();
    const { expandOrderSet } = await execute(EXPAND, { id, patientId, startDate });
    const items = expandOrderSet.items
      .filter((_, index) => !skipped.includes(index))
      .map(({ itemKind, content }) => ({ itemKind, content }));
    await act(APPLY, {
      id,
      header: { ...encounter, doctorId, startDate, acceptsWarnings },
      items,
      documentTypeId: documentType ? Number(documentType) : null,
    });
    onClose();
  }

  return (
    <FormDialog
      open
      onOpenChange={(open) => !open && onClose()}
      title="セットから入れる"
      description="いらない項目を外してから展開します。展開したあとで、一つずつ直せます。"
      fields={[
        { name: "set", label: "セット", type: "select", options, required: true },
        { name: "startDate", label: "開始日", type: "date", required: true },
        {
          name: "documentType",
          label: "記録の分類",
          type: "select",
          options: (data?.clinicalDocumentTypes ?? []).map(({ id, name }) => ({ value: String(id), label: name })),
          required: true,
          when: needsType,
        },
      ]}
      initial={{ startDate: today }}
      onValuesChange={(values, changed) => {
        if (changed === "set") setSkipped([]);
        return values;
      }}
      note={({ set, startDate }) =>
        set &&
        startDate && (
          <SetItems
            id={Number(set)}
            patientId={patientId}
            startDate={startDate}
            skipped={skipped}
            onChange={setSkipped}
          />
        )
      }
      action="展開する"
      onSave={apply}
    />
  );
}

/** セットの中身。使わない項目は外せる */
function SetItems({
  skipped,
  onChange,
  ...variables
}: {
  id: number;
  patientId: number;
  startDate: string;
  skipped: number[];
  onChange: (skipped: number[]) => void;
}) {
  const query = useData(EXPAND, variables);
  return (
    <Loaded query={query}>
      {({ expandOrderSet: { items } }) => (
        <ul aria-label="セットの中身" className="divide-y rounded-lg bg-muted px-4 py-1">
          {items.map((item, index) => (
            <li key={index} className="py-2">
              <label className="flex items-start gap-2.5">
                <input
                  type="checkbox"
                  className="mt-0.5 size-4.5 accent-primary"
                  checked={!skipped.includes(index)}
                  onChange={(event) =>
                    onChange(event.target.checked ? skipped.filter((i) => i !== index) : [...skipped, index])
                  }
                />
                <span className="font-medium whitespace-nowrap">{item.itemKind}</span>
                <span className="whitespace-pre-wrap">
                  {item.itemKind === "記録" ? item.content : item.displayName}
                </span>
                {item.unusableCodes.length > 0 && (
                  <Badge variant="problem" className="ml-auto">
                    使えない：{item.unusableCodes.join("、")}
                  </Badge>
                )}
              </label>
            </li>
          ))}
        </ul>
      )}
    </Loaded>
  );
}
