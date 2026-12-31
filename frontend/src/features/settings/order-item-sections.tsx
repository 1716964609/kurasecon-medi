"use client";

import type { FormValues } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import { graphql } from "@/gql";
import type { ImagingDeviceInput, ImagingOptionInput, MealItemInput } from "@/gql/graphql";
import { useAction, useData, useDataList } from "@/lib/query";
import { MasterSection } from "./master-section";
import { flag, isYes, mark, textOrNull } from "./master-values";

// S33 院内マスターのうち、食事と照射のオーダーで選ぶもの（UC-010）

const DISPLAY_ORDER = { name: "displayOrder", label: "表示の順番", type: "number", width: "half" } as const;
const MEAL_CATEGORIES = ["治療食", "主食", "副食", "経管食", "飲料"];
const IMAGING_METHODS = ["単純撮影", "特殊撮影", "造影剤使用撮影", "乳房撮影", "透視", "CT", "MRI"] as const;

const MEAL_ITEMS = graphql(`
  query AllMealItems {
    mealItems(includesAll: true) {
      id
      category
      name
      isNone
      isSpecialDiet
      displayOrder
      validFrom
      validTo
    }
  }
`);

const REGISTER_MEAL_ITEM = graphql(`
  mutation RegisterMealItem($input: MealItemInput!) {
    registerMealItem(input: $input) {
      id
    }
  }
`);

const UPDATE_MEAL_ITEM = graphql(`
  mutation UpdateMealItem($id: Long!, $input: MealItemChangeInput!) {
    updateMealItem(id: $id, input: $input) {
      id
    }
  }
`);

const END_MEAL_ITEM = graphql(`
  mutation EndMealItem($id: Long!, $lastDay: Date!) {
    endMealItem(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const IMPORT_MEAL_ITEMS = graphql(`
  mutation ImportMealItems($csv: String!, $isCheckOnly: Boolean!) {
    importMealItems(csv: $csv, isCheckOnly: $isCheckOnly) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

const toMealItemInput = (v: FormValues): MealItemInput => ({
  category: v.category as MealItemInput["category"],
  name: v.name,
  displayOrder: Number(v.displayOrder),
  isSpecialDiet: isYes(v.isSpecialDiet),
  isNone: isYes(v.isNone),
});

export function MealItemSection() {
  const query = useData(MEAL_ITEMS, {});
  const act = useAction();
  return (
    <MasterSection
      title="食事の項目"
      query={query}
      rows={query.data?.mealItems ?? []}
      note="名前を変えると、過去の食事オーダーの表示も変わります"
      nameOf={(row) => row.name}
      searchOf={(row) => [row.category]}
      columns={[
        { header: "区分", width: "w-24", cell: (row) => <Badge variant="secondary">{row.category}</Badge> },
        { header: "特別食加算", width: "w-28", cell: (row) => mark(row.isSpecialDiet) },
        { header: "順番", width: "w-16", align: "right", cell: (row) => row.displayOrder },
      ]}
      fields={[
        { name: "category", label: "区分", type: "select", options: MEAL_CATEGORIES, required: true, width: "half" },
        { name: "name", label: "名称", required: true, width: "half" },
        DISPLAY_ORDER,
        {
          name: "isSpecialDiet",
          label: "特別食加算の対象になる治療食",
          type: "check",
          width: "half",
          when: (v) => v.category === "治療食",
        },
        { name: "isNone", label: "「なし」を表す項目", type: "check", width: "half" },
      ]}
      lockedFields={["category", "isNone"]}
      toValues={(row) => ({
        category: row.category,
        name: row.name,
        displayOrder: String(row.displayOrder),
        isSpecialDiet: flag(row.isSpecialDiet),
        isNone: flag(row.isNone),
      })}
      onRegister={(values, period) => act(REGISTER_MEAL_ITEM, { input: { ...toMealItemInput(values), ...period } })}
      onUpdate={({ id }, { name, displayOrder, isSpecialDiet }) =>
        act(UPDATE_MEAL_ITEM, {
          id,
          input: { name, displayOrder: Number(displayOrder), isSpecialDiet: isYes(isSpecialDiet) },
        })
      }
      onEnd={({ id }, lastDay) => act(END_MEAL_ITEM, { id, lastDay })}
      csv={{
        headers: "区分、名称",
        options: "なし、特別食加算の対象、順序、開始日、終了日",
        onImport: async (csv, isCheckOnly) =>
          (await act(IMPORT_MEAL_ITEMS, { csv, isCheckOnly }, isCheckOnly ? [] : undefined)).importMealItems,
      }}
    />
  );
}

const IMAGING_DEVICES = graphql(`
  query AllImagingDevices {
    imagingDevices(includesAll: true) {
      id
      name
      method
      performance
      facilityNotation
      isDigital
      displayOrder
      validFrom
      validTo
    }
  }
`);

const REGISTER_IMAGING_DEVICE = graphql(`
  mutation RegisterImagingDevice($input: ImagingDeviceInput!) {
    registerImagingDevice(input: $input) {
      id
    }
  }
`);

const CHANGE_IMAGING_DEVICE = graphql(`
  mutation ChangeImagingDevice($id: Long!, $effectiveFrom: Date!, $input: ImagingDeviceInput!) {
    changeImagingDevice(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_IMAGING_DEVICE = graphql(`
  mutation EndImagingDevice($id: Long!, $lastDay: Date!) {
    endImagingDevice(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const IMPORT_IMAGING_DEVICES = graphql(`
  mutation ImportImagingDevices($csv: String!, $isCheckOnly: Boolean!) {
    importImagingDevices(csv: $csv, isCheckOnly: $isCheckOnly) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

const IMAGING_PERFORMANCES = graphql(`
  query ImagingPerformances($method: ImagingDeviceMethod!) {
    imagingPerformances(method: $method)
  }
`);

const SCANNERS = ["CT", "MRI"] as const;

const toImagingDeviceInput = (v: FormValues): ImagingDeviceInput => ({
  name: v.name,
  method: v.method as ImagingDeviceInput["method"],
  performance: textOrNull(v.performance),
  facilityNotation: textOrNull(v.facilityNotation),
  isDigital: isYes(v.isDigital),
  displayOrder: Number(v.displayOrder),
});

export function ImagingDeviceSection() {
  const query = useData(IMAGING_DEVICES, {});
  const performances = useDataList(
    IMAGING_PERFORMANCES,
    SCANNERS.map((method) => ({ method })),
  );
  const act = useAction();
  return (
    <MasterSection
      title="撮影の装置"
      query={query}
      rows={query.data?.imagingDevices ?? []}
      note="CT と MRI は、性能によって点数が変わります"
      nameOf={(row) => row.name}
      searchOf={(row) => [row.method, row.performance]}
      columns={[
        { header: "撮影の方法", width: "w-28", cell: (row) => row.method },
        { header: "性能", width: "w-44", wrap: true, cell: (row) => row.performance ?? "―" },
        { header: "届出", width: "w-20", cell: (row) => row.facilityNotation ?? "―" },
        { header: "デジタル", width: "w-20", cell: (row) => mark(row.isDigital) },
      ]}
      fields={[
        { name: "name", label: "画面に出す名称", required: true, width: "half" },
        {
          name: "method",
          label: "撮影の方法",
          type: "select",
          options: IMAGING_METHODS,
          required: true,
          width: "half",
        },
        ...SCANNERS.map((method, index) => ({
          name: "performance",
          label: "性能",
          type: "select" as const,
          options: performances.data?.[index].imagingPerformances ?? [],
          required: true,
          width: "half" as const,
          when: (v: FormValues) => v.method === method,
        })),
        {
          name: "facilityNotation",
          label: "必要な届出の略称",
          width: "half",
          when: (v) => v.method === "CT" || v.method === "MRI",
        },
        DISPLAY_ORDER,
        { name: "isDigital", label: "デジタルで撮り、画像を電子媒体に保存する", type: "check" },
      ]}
      toValues={(row) => ({
        name: row.name,
        method: row.method,
        performance: row.performance ?? "",
        facilityNotation: row.facilityNotation ?? "",
        displayOrder: String(row.displayOrder),
        isDigital: flag(row.isDigital),
      })}
      onRegister={(values, period) =>
        act(REGISTER_IMAGING_DEVICE, { input: { ...toImagingDeviceInput(values), ...period } })
      }
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(CHANGE_IMAGING_DEVICE, { id, effectiveFrom, input: { ...toImagingDeviceInput(values), validTo } })
      }
      onEnd={({ id }, lastDay) => act(END_IMAGING_DEVICE, { id, lastDay })}
      csv={{
        headers: "名称、撮影の方法、デジタル",
        options: "性能、必要な届出、順序、開始日、終了日",
        onImport: async (csv, isCheckOnly) =>
          (await act(IMPORT_IMAGING_DEVICES, { csv, isCheckOnly }, isCheckOnly ? [] : undefined)).importImagingDevices,
      }}
    />
  );
}

const IMAGING_OPTIONS = graphql(`
  query AllImagingOptions {
    imagingOptions(includesAll: true) {
      id
      kind
      method
      name
      diagnosisClass
      partGroup
      hasLaterality
      displayOrder
      validFrom
      validTo
    }
  }
`);

const REGISTER_IMAGING_OPTION = graphql(`
  mutation RegisterImagingOption($input: ImagingOptionInput!) {
    registerImagingOption(input: $input) {
      id
    }
  }
`);

const CHANGE_IMAGING_OPTION = graphql(`
  mutation ChangeImagingOption($id: Long!, $effectiveFrom: Date!, $input: ImagingOptionInput!) {
    changeImagingOption(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_IMAGING_OPTION = graphql(`
  mutation EndImagingOption($id: Long!, $lastDay: Date!) {
    endImagingOption(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const IMPORT_IMAGING_OPTIONS = graphql(`
  mutation ImportImagingOptions($csv: String!, $isCheckOnly: Boolean!) {
    importImagingOptions(csv: $csv, isCheckOnly: $isCheckOnly) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

const DIAGNOSIS_CLASSES = ["頭部・胸部・腹部・脊椎", "その他"];
const isPart = (v: FormValues) => v.kind === "部位";

const toImagingOptionInput = (v: FormValues): ImagingOptionInput => ({
  kind: v.kind as ImagingOptionInput["kind"],
  name: v.name,
  method: textOrNull(v.method) as ImagingOptionInput["method"],
  diagnosisClass: textOrNull(v.diagnosisClass) as ImagingOptionInput["diagnosisClass"],
  partGroup: textOrNull(v.partGroup),
  hasLaterality: isYes(v.hasLaterality),
  displayOrder: Number(v.displayOrder),
});

export function ImagingOptionSection() {
  const query = useData(IMAGING_OPTIONS, {});
  const act = useAction();
  return (
    <MasterSection
      title="撮影の選択肢"
      query={query}
      rows={query.data?.imagingOptions ?? []}
      note="照射で選ぶ部位、方向、条件です"
      nameOf={(row) => row.name}
      searchOf={(row) => [row.kind, row.method, row.partGroup]}
      columns={[
        { header: "種類", width: "w-20", cell: (row) => <Badge variant="secondary">{row.kind}</Badge> },
        { header: "撮影の方法", width: "w-28", cell: (row) => row.method ?? "すべて" },
        { header: "写真診断の区分", width: "w-44", cell: (row) => row.diagnosisClass ?? "―" },
        { header: "まとまり", width: "w-20", cell: (row) => row.partGroup ?? "―" },
        { header: "左右", width: "w-16", cell: (row) => mark(row.hasLaterality) },
      ]}
      fields={[
        {
          name: "kind",
          label: "種類",
          type: "select",
          options: ["部位", "方向", "条件"],
          required: true,
          width: "half",
        },
        { name: "name", label: "名称", required: true, width: "half" },
        {
          name: "method",
          label: "使う撮影の方法（空ならすべて）",
          type: "select",
          options: IMAGING_METHODS,
          width: "half",
        },
        DISPLAY_ORDER,
        {
          name: "diagnosisClass",
          label: "写真診断の区分",
          type: "select",
          options: DIAGNOSIS_CLASSES,
          required: true,
          width: "half",
          when: isPart,
        },
        { name: "partGroup", label: "同じ部位とみなすまとまり", placeholder: "例：胸部", width: "half", when: isPart },
        { name: "hasLaterality", label: "左右がある", type: "check", when: isPart },
      ]}
      toValues={(row) => ({
        kind: row.kind,
        name: row.name,
        method: row.method ?? "",
        displayOrder: String(row.displayOrder),
        diagnosisClass: row.diagnosisClass ?? "",
        partGroup: row.partGroup ?? "",
        hasLaterality: flag(row.hasLaterality),
      })}
      onRegister={(values, period) =>
        act(REGISTER_IMAGING_OPTION, { input: { ...toImagingOptionInput(values), ...period } })
      }
      onChange={({ id, validTo }, values, effectiveFrom) =>
        act(CHANGE_IMAGING_OPTION, { id, effectiveFrom, input: { ...toImagingOptionInput(values), validTo } })
      }
      onEnd={({ id }, lastDay) => act(END_IMAGING_OPTION, { id, lastDay })}
      csv={{
        headers: "種類、名称",
        options: "撮影の方法、写真診断の区分、同一の部位のまとまり、左右、順序、開始日、終了日",
        onImport: async (csv, isCheckOnly) =>
          (await act(IMPORT_IMAGING_OPTIONS, { csv, isCheckOnly }, isCheckOnly ? [] : undefined)).importImagingOptions,
      }}
    />
  );
}
