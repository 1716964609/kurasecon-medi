"use client";

import { PlusIcon } from "lucide-react";
import { useState } from "react";
import { Chips } from "@/components/chips";
import { DataTable } from "@/components/data-table";
import { FormDialog, type FormField, type FormValues } from "@/components/form-dialog";
import { ScreenTitle } from "@/components/layout/screen-title";
import { Loaded } from "@/components/loaded";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { graphql } from "@/gql";
import type { AllOrderSetsQuery, OrderSetInput } from "@/gql/graphql";
import { addDays, isActiveOn } from "@/lib/format";
import { matchesSearch } from "@/lib/search";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { useAsOf } from "./as-of-date";
import { MasterSection, PeriodCell } from "./master-section";
import { MasterTabs } from "./master-tabs";
import { numberOrNull, numberText, textOrNull } from "./master-values";
import { SetItems, type SetItem } from "./set-items";

const SETS = graphql(`
  query AllOrderSets($on: Date!) {
    orderSets(on: $on, includesAll: true) {
      orderSet {
        id
        name
        kind
        accountingScope
        orderSetFolderId
        validFrom
        validTo
      }
      items {
        itemKind
        displayName
        content
      }
    }
    facilityMedicines(on: $on, includesAll: true) {
      facilityMedicine {
        id
      }
      medicine {
        code
      }
    }
    orderSetsWithAbolishedCodes(on: $on) {
      orderSet {
        id
      }
      codes
    }
    orderSetFolders {
      id
      name
    }
  }
`);

const SET_CONTENT = graphql(`
  query OrderSetContent($id: Long!, $on: Date!) {
    expandOrderSet(orderSetId: $id, startDate: $on) {
      items {
        itemKind
        content
        displayName
        unusableCodes
      }
    }
  }
`);

const REGISTER_SET = graphql(`
  mutation RegisterOrderSet($input: OrderSetInput!) {
    registerOrderSet(input: $input) {
      orderSet {
        id
      }
    }
  }
`);

const CHANGE_SET = graphql(`
  mutation ChangeOrderSet($id: Long!, $effectiveFrom: Date!, $input: OrderSetInput!) {
    changeOrderSet(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      orderSet {
        id
      }
    }
  }
`);

const UPDATE_SET = graphql(`
  mutation UpdateOrderSet($id: Long!, $input: OrderSetInput!) {
    updateOrderSet(id: $id, input: $input) {
      orderSet {
        id
      }
    }
  }
`);

const END_SET = graphql(`
  mutation EndOrderSet($id: Long!, $lastDay: Date!) {
    endOrderSet(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const REGISTER_FOLDER = graphql(`
  mutation RegisterOrderSetFolder($name: String!) {
    registerOrderSetFolder(name: $name) {
      id
    }
  }
`);

type SetRow = AllOrderSetsQuery["orderSets"][number];

/** 探している言葉かコードを含む項目。コードは、中身の JSON にあるものと、採用薬の番号から引いたものを見る */
function findItems({ items }: SetRow, words: string[], codeOf: Map<number, string>) {
  if (words.length === 0) return [];
  return items.filter(({ displayName, content }) => {
    const codes = [...content.matchAll(/"\w*[cC]ode":"([^"]+)"/g)].map(([, code]) => code);
    const medicines = [...content.matchAll(/"facilityMedicineId":(\d+)/g)].map(([, id]) => codeOf.get(Number(id)));
    return words.some((word) => displayName.includes(word) || codes.includes(word) || medicines.includes(word));
  });
}

/** S35 セットとテンプレート（UC-012） */
export function SetsScreen() {
  return (
    <MasterTabs
      current="セットとテンプレート"
      label="種類"
      tabs={{ セット: SetSection, 記録のテンプレート: TemplateSection }}
    />
  );
}

// ---- セット

type OrderSet = AllOrderSetsQuery["orderSets"][number]["orderSet"];
type Dialog = { kind: "追加" | "フォルダ" } | { kind: "直す" | "複製" | "終える"; set: OrderSet };

const VIEWS = ["すべて", "使えないコードを含む"] as const;
const SET_KINDS: OrderSet["kind"][] = ["外来診療録", "入院オーダー", "会計", "会計依頼"];

function SetSection() {
  const { on, input: asOfInput } = useAsOf("セット");
  const query = useData(SETS, { on }, { enabled: on !== "" });
  const act = useAction();
  const today = useNow()?.slice(0, 10) ?? "";
  const [view, setView] = useState<(typeof VIEWS)[number]>("すべて");
  const [keyword, setKeyword] = useState("");
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const close = () => setDialog(null);
  const { orderSets = [], orderSetFolders = [], orderSetsWithAbolishedCodes = [] } = query.data ?? {};
  const abolished = new Map(orderSetsWithAbolishedCodes.map(({ orderSet, codes }) => [orderSet.id, codes]));
  const folderOf = (id: number | null) => orderSetFolders.find((folder) => folder.id === id)?.name ?? "";
  const words = keyword.split(/\s+/).filter(Boolean);
  const codeOf = new Map(
    query.data?.facilityMedicines.map(({ facilityMedicine, medicine }) => [facilityMedicine.id, medicine.code]),
  );
  const rows = orderSets
    .map((row) => ({ ...row, found: findItems(row, words, codeOf) }))
    .filter(({ orderSet }) => view === "すべて" || abolished.has(orderSet.id))
    .filter(({ orderSet, found }) => words.length === 0 || found.length > 0 || matchesSearch(keyword, orderSet.name))
    .toSorted(
      (a, b) =>
        folderOf(a.orderSet.orderSetFolderId).localeCompare(folderOf(b.orderSet.orderSetFolderId)) ||
        a.orderSet.name.localeCompare(b.orderSet.name),
    );

  return (
    <>
      <ScreenTitle title="セット" note={`${rows.length}件`}>
        <Input
          type="search"
          aria-label="セットを探す"
          placeholder="名前、薬、コード"
          title="空白で区切ると、どれか一つを含むセットを出します"
          className="w-52 bg-background"
          value={keyword}
          onChange={(event) => setKeyword(event.target.value)}
        />
        <Chips label="絞り込み" options={VIEWS} value={view} onChange={setView} />
        {view !== "すべて" && asOfInput}
        <Button variant="secondary" onClick={() => setDialog({ kind: "フォルダ" })}>
          フォルダを作る
        </Button>
        <Button className="font-bold" onClick={() => setDialog({ kind: "追加" })}>
          <PlusIcon data-icon="inline-start" aria-hidden />
          追加
        </Button>
      </ScreenTitle>
      <Loaded query={query}>
        {() => (
          <DataTable
            rows={rows.map((row) => ({ ...row, id: String(row.orderSet.id) }))}
            title={({ orderSet }) => orderSet.name}
            titleHeader="セット"
            detail={({ orderSet }) => folderOf(orderSet.orderSetFolderId)}
            empty="当てはまるセットはありません。"
            columns={[
              {
                header: "用途",
                width: "w-28",
                cell: ({ orderSet }) => [orderSet.kind, orderSet.accountingScope].filter(Boolean).join(" "),
              },
              {
                header: "内容",
                width: "w-1/3",
                wrap: true,
                cell: ({ orderSet, items, found }) => (
                  <>
                    {items.map((item, index) => (
                      <span key={index}>
                        {index > 0 && "、"}
                        {found.includes(item) ? (
                          <mark className="rounded-sm bg-accent px-1 font-bold text-accent-foreground">
                            {item.displayName}
                          </mark>
                        ) : (
                          item.displayName
                        )}
                      </span>
                    ))}
                    {abolished.has(orderSet.id) && (
                      <Badge variant="problem" className="ml-2">
                        使えない：{abolished.get(orderSet.id)?.join("、")}
                      </Badge>
                    )}
                  </>
                ),
              },
              {
                header: "期間",
                width: "w-40",
                cell: ({ orderSet }) => <PeriodCell {...orderSet} />,
              },
              {
                header: "操作",
                width: "w-40",
                cell: ({ orderSet }) => (
                  <span className="flex gap-0.5">
                    {(["直す", "複製", "終える"] as const).map((kind) => (
                      <Button
                        key={kind}
                        variant="ghost"
                        size="xs"
                        className={kind === "直す" ? "text-info hover:text-info" : "text-muted-foreground"}
                        aria-label={`${orderSet.name}を${kind}`}
                        disabled={kind !== "複製" && orderSet.validTo !== null && orderSet.validTo < today}
                        title={orderSet.validTo && orderSet.validTo < today ? "使い終わっています" : undefined}
                        onClick={() => setDialog({ kind, set: orderSet })}
                      >
                        {kind}
                      </Button>
                    ))}
                  </span>
                ),
              },
            ]}
          />
        )}
      </Loaded>

      {(dialog?.kind === "追加" || dialog?.kind === "直す" || dialog?.kind === "複製") && (
        <SetDialog
          source={"set" in dialog ? dialog.set : undefined}
          isNew={dialog.kind !== "直す"}
          today={today}
          folders={orderSetFolders}
          onClose={close}
        />
      )}
      {dialog?.kind === "フォルダ" && (
        <FormDialog
          open
          onOpenChange={close}
          title="フォルダを作る"
          fields={[{ name: "name", label: "名称", required: true }]}
          onSave={async ({ name }) => {
            await act(REGISTER_FOLDER, { name });
            close();
          }}
        />
      )}
      {dialog?.kind === "終える" && (
        <FormDialog
          open
          onOpenChange={close}
          title="使うのを終える"
          description={`「${dialog.set.name}」は、終了日までは使えます。`}
          fields={[{ name: "lastDay", label: "終了日", type: "date", required: true }]}
          initial={{ lastDay: today }}
          action="終える"
          onSave={async ({ lastDay }) => {
            await act(END_SET, { id: dialog.set.id, lastDay });
            close();
          }}
        />
      )}
    </>
  );
}

/** 用途ごとの、入れられる中身の範囲 */
const SCOPES = { 外来診療録: "外来", 入院オーダー: "入院", 会計: "会計", 会計依頼: "会計" } as const;

/** 使っているセットは上書きせず、適用日から新しい内容に替える（BR-021） */
function SetDialog({
  source,
  isNew,
  today,
  folders,
  onClose,
}: {
  /** 直す元か、複製する元 */
  source: OrderSet | undefined;
  isNew: boolean;
  today: string;
  folders: { id: number; name: string }[];
  onClose: () => void;
}) {
  const act = useAction();
  // 期間の外のセットは、使える日の中身を読む
  const isOut = source && !isActiveOn(today, source.validFrom, source.validTo);
  const on = (isOut && (source.validFrom ?? source.validTo)) || today;
  const content = useData(SET_CONTENT, { id: source?.id ?? 0, on }, { enabled: source !== undefined });
  if (source && content.isFetching) return null;
  const isInUse = !isNew && (!source!.validFrom || source!.validFrom <= today);
  const items: SetItem[] = source ? (content.data?.expandOrderSet.items ?? []) : [];

  const itemFields = (Object.keys(SCOPES) as OrderSet["kind"][]).map((kind): FormField => ({
    name: "items",
    label: "中身",
    type: "custom",
    required: true,
    render: ({ value, invalid, onChange }) => (
      <SetItems
        items={parseItems(value)}
        scope={SCOPES[kind]}
        today={today}
        invalid={invalid}
        onChange={(next) => onChange(next.length > 0 ? JSON.stringify(next) : "")}
      />
    ),
    when: (v) => v.kind === kind,
  }));

  async function save(values: FormValues) {
    const input: OrderSetInput = {
      name: values.name,
      kind: values.kind as OrderSet["kind"],
      orderSetFolderId: numberOrNull(values.folder),
      accountingScope: textOrNull(values.accountingScope) as OrderSetInput["accountingScope"],
      validTo: textOrNull(values.validTo),
      items: parseItems(values.items).map(({ itemKind, content }) => ({ itemKind, content })),
    };
    if (isInUse) await act(CHANGE_SET, { id: source!.id, effectiveFrom: values.from, input });
    else {
      const started = { ...input, validFrom: textOrNull(values.from) };
      await (isNew ? act(REGISTER_SET, { input: started }) : act(UPDATE_SET, { id: source!.id, input: started }));
    }
    onClose();
  }

  return (
    <FormDialog
      open
      wide
      onOpenChange={(open) => !open && onClose()}
      title={isNew ? "セットを追加" : "セットを直す"}
      description={
        isInUse
          ? "使っているセットなので、適用日から新しい内容に替えます。それまでは、いまの内容を使います。"
          : undefined
      }
      fields={[
        { name: "name", label: "名称", required: true, width: "half" },
        {
          name: "folder",
          label: "フォルダ",
          type: "select",
          options: folders.map(({ id, name }) => ({ value: String(id), label: name })),
          width: "half",
        },
        {
          name: "kind",
          label: "用途",
          type: "select",
          options: SET_KINDS,
          required: true,
          width: "half",
          disabled: !isNew,
        },
        {
          name: "accountingScope",
          label: "使う範囲",
          type: "select",
          options: ["外来のみ", "入院のみ", "入外共通"],
          width: "half",
          when: (v) => v.kind === "会計",
        },
        {
          name: "from",
          label: isInUse ? "適用日" : "開始日",
          type: "date",
          required: true,
          width: "half",
        },
        { name: "validTo", label: "終了日", type: "date", width: "half" },
        ...itemFields,
      ]}
      initial={{
        name: source?.name ?? "",
        folder: numberText(source?.orderSetFolderId ?? null),
        kind: source?.kind ?? "",
        accountingScope: source?.accountingScope ?? "",
        from: isInUse ? addDays(today, 1) : ((isNew ? null : source?.validFrom) ?? today),
        validTo: (isNew ? null : source?.validTo) ?? "",
        items: items.length > 0 ? JSON.stringify(items) : "",
      }}
      // 用途が変わると、入れられるものが変わる
      onValuesChange={(values, changed) => (changed === "kind" ? { ...values, items: "" } : values)}
      onSave={save}
    />
  );
}

const parseItems = (value: string): SetItem[] => (value ? JSON.parse(value) : []);

// ---- 記録のテンプレート

const TEMPLATES = graphql(`
  query AllRecordTemplates {
    recordTemplates {
      id
      name
      clinicalDocumentTypeId
      content
    }
    clinicalDocumentTypes {
      id
      name
    }
  }
`);

const REGISTER_TEMPLATE = graphql(`
  mutation RegisterRecordTemplate($input: RecordTemplateInput!) {
    registerRecordTemplate(input: $input) {
      id
    }
  }
`);

const UPDATE_TEMPLATE = graphql(`
  mutation UpdateRecordTemplate($id: Long!, $input: RecordTemplateInput!) {
    updateRecordTemplate(id: $id, input: $input) {
      id
    }
  }
`);

const REMOVE_TEMPLATE = graphql(`
  mutation RemoveRecordTemplate($id: Long!) {
    removeRecordTemplate(id: $id)
  }
`);

function TemplateSection() {
  const query = useData(TEMPLATES, {});
  const act = useAction();
  const types = query.data?.clinicalDocumentTypes ?? [];
  const toInput = ({ name, type, content }: FormValues) => ({ name, clinicalDocumentTypeId: Number(type), content });
  return (
    <MasterSection
      title="記録のテンプレート"
      isOpenToAll
      query={query}
      rows={query.data?.recordTemplates ?? []}
      nameOf={(row) => row.name}
      searchOf={(row) => [row.content]}
      columns={[
        {
          header: "分類",
          width: "w-28",
          cell: (row) => types.find(({ id }) => id === row.clinicalDocumentTypeId)?.name ?? "―",
        },
        {
          header: "内容",
          width: "w-1/2",
          cell: (row) => <span className="block truncate">{row.content.replaceAll("\n", " ")}</span>,
        },
      ]}
      fields={[
        {
          name: "type",
          label: "記録の分類",
          type: "select",
          options: types.map(({ id, name }) => ({ value: String(id), label: name })),
          required: true,
          width: "half",
        },
        { name: "name", label: "名称", required: true, width: "half" },
        { name: "content", label: "内容", type: "textarea", required: true },
      ]}
      toValues={(row) => ({ type: String(row.clinicalDocumentTypeId), name: row.name, content: row.content })}
      onRegister={(values) => act(REGISTER_TEMPLATE, { input: toInput(values) })}
      onUpdate={({ id }, values) => act(UPDATE_TEMPLATE, { id, input: toInput(values) })}
      onRemove={({ id }) => act(REMOVE_TEMPLATE, { id })}
    />
  );
}
