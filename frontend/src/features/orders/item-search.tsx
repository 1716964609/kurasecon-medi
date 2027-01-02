"use client";

import { useState } from "react";
import { SearchResults } from "@/components/search-list";
import { graphql } from "@/gql";
import type { SearchCommentsQuery, SearchMedicinesQuery, SearchNationalMedicinesQuery } from "@/gql/graphql";
import { toHalfWidth } from "@/lib/format";
import { useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { idIn } from "./picked-items";
import { useProcedureChoices } from "./section-choice";

const MEDICINES = graphql(`
  query SearchMedicines($keyword: String!, $on: Date) {
    searchMedicines(keyword: $keyword, on: $on) {
      facilityMedicine {
        id
        name
        unit
        dosageForms
        bloodKind
      }
      medicine {
        isNarcotic
        isSelfInjectable
        maxDays
      }
    }
  }
`);

const PHYSIOLOGICAL_TESTS = graphql(`
  query SearchPhysiologicalTests($keyword: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {
    searchPhysiologicalTests(keyword: $keyword, on: $on, setting: $setting) {
      code
      name
      sectionCode
      points
      pointType
      itemKind
    }
  }
`);

const ACCOUNTING_ITEMS = graphql(`
  query SearchAccountingItems($keyword: String!, $on: Date, $setting: MedicalProcedureMasterSetting) {
    searchAccountingItems(keyword: $keyword, on: $on, setting: $setting) {
      totalProcedures
      procedures {
        code
        name
        sectionCode
        points
        pointType
        itemKind
      }
      medicines {
        facilityMedicine {
          id
          name
          unit
        }
        medicine {
          code
        }
      }
      equipment {
        code
        name
        unit
      }
      nonInsuredServices {
        id
        name
      }
    }
  }
`);

const NATIONAL_MEDICINES = graphql(`
  query SearchNationalMedicines($keyword: String!, $on: Date) {
    searchNationalMedicines(keyword: $keyword, on: $on) {
      code
      name
      unit
      price
      dosageForm
    }
  }
`);

const COMMENTS = graphql(`
  query SearchComments($keyword: String!) {
    searchComments(keyword: $keyword) {
      code
      text
      needsValue
    }
  }
`);

/** 薬の検索に要る文字数（BR-081） */
const MIN_KEYWORD = 3;
const isTooShort = (keyword: string) => keyword.trim() !== "" && keyword.trim().length < MIN_KEYWORD;
const TOO_SHORT = `薬の取り違えを防ぐため、${MIN_KEYWORD} 文字以上を入れると探します。`;
const MAX_SHOWN = 8;
/** 診療行為は 9,000 件を超えるので、少し多めに見せる。欄の中で送れる */
const MAX_ITEMS = 20;

export type Medicine = SearchMedicinesQuery["searchMedicines"][number];
export const formsOf = ({ facilityMedicine }: Medicine) =>
  facilityMedicine.dosageForms.split("、") as ("内用" | "外用" | "注射")[];

/** 入力が止まるまで待ってから探す */
function useKeyword(minLength = 1) {
  const [keyword, setKeyword] = useState("");
  const settled = useDebounced(keyword.trim());
  const isReady = settled === keyword.trim() && settled.length >= minLength;
  return { keyword, setKeyword, settled, isReady };
}

type SearchProps<Item> = {
  id?: string;
  /** この日に使えるものだけを探す */
  on: string;
  autoFocus?: boolean;
  invalid?: boolean;
  onSelect: (item: Item) => void;
};

/** 自院で使える薬を探す */
export function MedicineSearch({
  on,
  accepts,
  onSelect,
  ...props
}: SearchProps<Medicine> & { accepts: (medicine: Medicine) => boolean }) {
  const { keyword, setKeyword, settled, isReady } = useKeyword(MIN_KEYWORD);
  const { data } = useData(MEDICINES, { keyword: settled, on }, { enabled: isReady });
  return (
    <SearchResults
      {...props}
      label="薬の名前"
      placeholder={`薬の名前を ${MIN_KEYWORD} 文字以上入れる`}
      keyword={keyword}
      onKeywordChange={setKeyword}
      found={isReady ? data?.searchMedicines.filter(accepts).slice(0, MAX_SHOWN) : undefined}
      hint={isTooShort(keyword) && TOO_SHORT}
      itemKey={({ facilityMedicine }) => String(facilityMedicine.id)}
      onSelect={(medicine) => {
        setKeyword("");
        onSelect(medicine);
      }}
    >
      {(medicine) => (
        <>
          <span className="font-bold">{medicine.facilityMedicine.name}</span>
          <span className="text-xs text-muted-foreground">{medicine.facilityMedicine.dosageForms}</span>
          {medicine.medicine.isNarcotic && <span className="ml-auto text-xs text-problem">麻薬</span>}
        </>
      )}
    </SearchResults>
  );
}

export type NationalMedicine = SearchNationalMedicinesQuery["searchNationalMedicines"][number];

/** 国のマスターの医薬品を探す。自院で採用していない薬も出す */
export function NationalMedicineSearch({ on, onSelect, ...props }: SearchProps<NationalMedicine>) {
  const { keyword, setKeyword, settled, isReady } = useKeyword(MIN_KEYWORD);
  const { data } = useData(NATIONAL_MEDICINES, { keyword: settled, on }, { enabled: isReady });
  return (
    <SearchResults
      {...props}
      label="薬の名前"
      placeholder={`薬の名前を ${MIN_KEYWORD} 文字以上入れて探す`}
      keyword={keyword}
      onKeywordChange={setKeyword}
      found={isReady ? data?.searchNationalMedicines.slice(0, MAX_SHOWN) : undefined}
      hint={isTooShort(keyword) && TOO_SHORT}
      itemKey={({ code }) => code}
      onSelect={(medicine) => {
        setKeyword("");
        onSelect(medicine);
      }}
    >
      {({ name, price, unit }) => (
        <>
          <span className="font-bold">{name}</span>
          <span className="text-xs text-muted-foreground">
            {Number(price)}円/{unit}
          </span>
        </>
      )}
    </SearchResults>
  );
}

export type Comment = SearchCommentsQuery["searchComments"][number];

/** レセプトの選択式コメントを、文面で探す */
export function CommentSearch({ onSelect, ...props }: Omit<SearchProps<Comment>, "on">) {
  const { keyword, setKeyword, settled, isReady } = useKeyword();
  const { data } = useData(COMMENTS, { keyword: settled }, { enabled: isReady });
  return (
    <SearchResults
      {...props}
      label="コメントの文面"
      placeholder="コメントの文面で探す"
      keyword={keyword}
      onKeywordChange={setKeyword}
      found={isReady ? data?.searchComments.slice(0, MAX_SHOWN) : undefined}
      itemKey={({ code }) => code}
      onSelect={(comment) => {
        setKeyword("");
        onSelect(comment);
      }}
    >
      {({ text, needsValue }) => (
        <>
          <span className="font-bold">{text}</span>
          {needsValue && <span className="ml-auto text-xs text-muted-foreground">値を記入する</span>}
        </>
      )}
    </SearchResults>
  );
}

/** key は、種類と番号をつないだもの。例：「procedure:61」 */
export type FoundItem = {
  key: string;
  name: string;
  unit?: string;
  group: string;
  /** 医薬品の、国のマスターのコード */
  medicineCode?: string;
  /** 似た名前を見分けるための、区分番号と点数。例：「A001　76 点」 */
  detail?: string;
};

const POINT_UNITS: Record<string, string> = { 点数: "点", 金額: "円", 割合加算: "% 加算", 割合減算: "% 減算" };

function detailOf({
  sectionCode,
  points,
  pointType,
}: {
  sectionCode: string | null;
  points: string;
  pointType: string;
}) {
  return [sectionCode, `${Number(points).toLocaleString()} ${POINT_UNITS[pointType] ?? pointType}`]
    .filter(Boolean)
    .join("　");
}

const PLACEHOLDERS = {
  all: "名前、読み、区分番号で探す",
  procedure: "診療行為の名前、読み、区分番号で探す",
};

/** もう一方だけで算定できるものを、候補から除く（BR-513） */
export type Setting = "入院" | "外来";
export const settingOf = (isInpatient: boolean): Setting => (isInpatient ? "入院" : "外来");

/** 会計依頼で選べる、診療行為、医薬品、器材、保険外診療を探す */
export function AccountingItemSearch({
  on,
  only,
  setting,
  hasSections = false,
  onSelect,
  ...props
}: SearchProps<FoundItem> & {
  /** この種類だけを探す */
  only?: "procedure";
  setting?: Setting;
  /** 項目が分からなくても、区分だけを決めて、面積や長さで選べるようにする（UC-043 の A3） */
  hasSections?: boolean;
}) {
  const { keyword, setKeyword, settled, isReady } = useKeyword();
  const { data } = useData(ACCOUNTING_ITEMS, { keyword: settled, on, setting }, { enabled: isReady });
  const all = data?.searchAccountingItems;
  // 区分番号で探したら、その区分の、もとになる項目から並べる。名前で探したら、よく使う順のまま
  const code = settled.normalize("NFKC").trim().toUpperCase();
  const rankOf = (item: { sectionCode: string | null; itemKind: string | null }) =>
    (item.sectionCode === code ? 0 : 2) + (item.itemKind === "基本" ? 0 : 1);
  const isCode = all?.procedures.some(({ sectionCode }) => sectionCode === code);
  const procedures = isCode ? all!.procedures.toSorted((a, b) => rankOf(a) - rankOf(b)) : (all?.procedures ?? []);
  const found: FoundItem[] = all
    ? [
        ...procedures.map((procedure) => ({
          key: `procedure:${procedure.code}`,
          name: toHalfWidth(procedure.name),
          group: "診療行為",
          detail: detailOf(procedure),
        })),
        ...all.medicines.map(({ facilityMedicine: { id, name, unit }, medicine }) => ({
          key: `medicine:${id}`,
          medicineCode: medicine.code,
          name,
          unit,
          group: "医薬品",
        })),
        ...all.equipment.map(({ code, name, unit }) => ({
          key: `equipment:${code}`,
          name,
          unit: unit ?? undefined,
          group: "器材",
        })),
        ...all.nonInsuredServices.map(({ id, name }) => ({ key: `service:${id}`, name, group: "保険外診療" })),
      ]
    : [];
  // いちばん上の項目の区分に、ほかの項目もあるときだけ調べる
  const [first] = procedures;
  const section =
    hasSections && first && procedures.filter(({ sectionCode }) => sectionCode === first.sectionCode).length > 1
      ? (first.sectionCode ?? undefined)
      : undefined;
  const choices = useProcedureChoices(section, on, setting);
  const bySection: FoundItem[] =
    section && first && choices && choices.values.length > 0
      ? [
          {
            key: `section:${section}`,
            name: (choices.procedures.find(({ itemKind }) => itemKind === "基本") ?? first).name.replace(/（.*$/, ""),
            group: `${choices.values.map(({ name }) => name).join("と")}を入れて決める`,
            detail: section,
          },
        ]
      : [];
  const shown = [...bySection, ...found.filter(({ key }) => !only || idIn(key, only))];
  // サーバーは診療行為を 50 件までしか返さないので、当てはまる数から数える
  const unsent = all ? all.totalProcedures - all.procedures.length : 0;
  return (
    <FoundItems
      {...props}
      label="項目"
      placeholder={PLACEHOLDERS[only ?? "all"]}
      keyword={keyword}
      onKeywordChange={setKeyword}
      found={isReady && all ? shown : undefined}
      unsent={unsent}
      onSelect={onSelect}
    />
  );
}

/** 心電図、超音波などの生体検査を探す */
export function PhysiologicalTestSearch({
  on,
  setting,
  onSelect,
  ...props
}: SearchProps<FoundItem> & { setting?: Setting }) {
  const { keyword, setKeyword, settled, isReady } = useKeyword();
  const { data } = useData(PHYSIOLOGICAL_TESTS, { keyword: settled, on, setting }, { enabled: isReady });
  return (
    <FoundItems
      {...props}
      label="検査項目"
      placeholder="検査の名前、読み、区分番号で探す"
      keyword={keyword}
      onKeywordChange={setKeyword}
      found={
        isReady
          ? // 検査そのものを先に、加算を後に並べる
            data?.searchPhysiologicalTests
              .toSorted((a, b) => Number(a.itemKind !== "基本") - Number(b.itemKind !== "基本"))
              .map((test) => ({
                key: `procedure:${test.code}`,
                name: toHalfWidth(test.name),
                group: "",
                detail: detailOf(test),
              }))
          : undefined
      }
      onSelect={onSelect}
    />
  );
}

function FoundItems({
  found,
  unsent = 0,
  onSelect,
  onKeywordChange,
  ...props
}: Omit<React.ComponentProps<typeof SearchResults<FoundItem>>, "itemKey" | "children" | "note"> & {
  /** 当てはまるが、受け取っていない数 */
  unsent?: number;
}) {
  const rest = found ? Math.max(0, found.length - MAX_ITEMS) + unsent : 0;
  return (
    <SearchResults
      {...props}
      found={found?.slice(0, MAX_ITEMS)}
      note={rest > 0 && `ほかに ${rest.toLocaleString()} 件あります。言葉を空白で区切って足すと絞れます。`}
      itemKey={(item) => item.key}
      onKeywordChange={onKeywordChange}
      onSelect={(item) => {
        onKeywordChange("");
        onSelect(item);
      }}
    >
      {(item) => (
        <>
          <span className="font-bold">{item.name}</span>
          <span className="shrink-0 text-xs text-muted-foreground">{item.group}</span>
          {item.detail && (
            <span className="ml-auto shrink-0 text-xs text-muted-foreground tabular-nums">{item.detail}</span>
          )}
        </>
      )}
    </SearchResults>
  );
}
