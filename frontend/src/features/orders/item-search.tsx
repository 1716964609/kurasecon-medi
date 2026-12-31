"use client";

import { useState } from "react";
import { SearchResults } from "@/components/search-list";
import { graphql } from "@/gql";
import type { SearchCommentsQuery, SearchMedicinesQuery, SearchNationalMedicinesQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { idIn } from "./picked-items";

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
  query SearchPhysiologicalTests($keyword: String!, $on: Date) {
    searchPhysiologicalTests(keyword: $keyword, on: $on) {
      code
      name
    }
  }
`);

const ACCOUNTING_ITEMS = graphql(`
  query SearchAccountingItems($keyword: String!, $on: Date) {
    searchAccountingItems(keyword: $keyword, on: $on) {
      procedures {
        code
        name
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
const MAX_SHOWN = 8;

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
};

const PLACEHOLDERS = {
  all: "診療行為、医薬品、器材、保険外診療の名前で探す",
  procedure: "診療行為の名前で探す",
};

/** 会計依頼で選べる、診療行為、医薬品、器材、保険外診療を探す */
export function AccountingItemSearch({
  on,
  only,
  onSelect,
  ...props
}: SearchProps<FoundItem> & {
  /** この種類だけを探す */
  only?: "procedure";
}) {
  const { keyword, setKeyword, settled, isReady } = useKeyword();
  const { data } = useData(ACCOUNTING_ITEMS, { keyword: settled, on }, { enabled: isReady });
  const all = data?.searchAccountingItems;
  const found: FoundItem[] = all
    ? [
        ...all.procedures.map(({ code, name }) => ({ key: `procedure:${code}`, name, group: "診療行為" })),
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
  return (
    <FoundItems
      {...props}
      label="項目"
      placeholder={PLACEHOLDERS[only ?? "all"]}
      keyword={keyword}
      onKeywordChange={setKeyword}
      found={isReady && all ? found.filter(({ key }) => !only || idIn(key, only)) : undefined}
      onSelect={onSelect}
    />
  );
}

/** 心電図、超音波などの生体検査を探す */
export function PhysiologicalTestSearch({ on, onSelect, ...props }: SearchProps<FoundItem>) {
  const { keyword, setKeyword, settled, isReady } = useKeyword();
  const { data } = useData(PHYSIOLOGICAL_TESTS, { keyword: settled, on }, { enabled: isReady });
  return (
    <FoundItems
      {...props}
      label="検査項目"
      placeholder="検査の名前で探す"
      keyword={keyword}
      onKeywordChange={setKeyword}
      found={
        isReady
          ? data?.searchPhysiologicalTests.map(({ code, name }) => ({ key: `procedure:${code}`, name, group: "" }))
          : undefined
      }
      onSelect={onSelect}
    />
  );
}

function FoundItems({
  found,
  onSelect,
  onKeywordChange,
  ...props
}: Omit<React.ComponentProps<typeof SearchResults<FoundItem>>, "itemKey" | "children">) {
  return (
    <SearchResults
      {...props}
      found={found?.slice(0, MAX_SHOWN)}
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
          <span className="text-xs text-muted-foreground">{item.group}</span>
        </>
      )}
    </SearchResults>
  );
}
