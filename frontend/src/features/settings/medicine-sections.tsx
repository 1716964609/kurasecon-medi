"use client";

import { type FormField, type FormValues } from "@/components/form-dialog";
import { Badge } from "@/components/ui/badge";
import { graphql } from "@/gql";
import type { AdoptedMedicinesQuery, FacilityMedicineInput } from "@/gql/graphql";
import { isActiveOn } from "@/lib/format";
import { useAction, useData } from "@/lib/query";
import { useNow } from "@/lib/use-now";
import { medicineField } from "./code-field";
import { MasterSection } from "./master-section";
import { numberOrNull, numberText, textOrNull } from "./master-values";

// S33 院内マスターのうち、薬（UC-010）。血液製剤は、採用薬に 1 袋の量を加えたもの（BR-254）

const ADOPTED_MEDICINES = graphql(`
  query AdoptedMedicines {
    facilityMedicines(includesAll: true) {
      isUsable
      facilityMedicine {
        id
        name
        kana
        searchKeyword
        dosageForms
        unit
        bloodKind
        bloodUnitsPerBag
        bloodVolumeMl
        bloodSourceVolumeMl
        validFrom
        validTo
      }
      medicine {
        code
        name
        price
        unit
      }
    }
  }
`);

const REGISTER_FACILITY_MEDICINE = graphql(`
  mutation RegisterFacilityMedicine($input: FacilityMedicineInput!) {
    registerFacilityMedicine(input: $input) {
      id
    }
  }
`);

const CHANGE_FACILITY_MEDICINE = graphql(`
  mutation ChangeFacilityMedicine($id: Long!, $effectiveFrom: Date!, $input: FacilityMedicineInput!) {
    changeFacilityMedicine(id: $id, effectiveFrom: $effectiveFrom, input: $input) {
      id
    }
  }
`);

const END_FACILITY_MEDICINE = graphql(`
  mutation EndFacilityMedicine($id: Long!, $lastDay: Date!) {
    endFacilityMedicine(id: $id, lastDay: $lastDay) {
      id
    }
  }
`);

const IMPORT_FACILITY_MEDICINES = graphql(`
  mutation ImportFacilityMedicines($csv: String!, $isCheckOnly: Boolean!) {
    importFacilityMedicines(csv: $csv, isCheckOnly: $isCheckOnly) {
      registered
      rejected {
        line
        reasons
      }
    }
  }
`);

const DOSAGE_FORMS = ["内用", "外用", "注射", "歯科"];
const BLOOD_KINDS = ["赤血球・全血", "血小板", "血漿"];

type Adopted = AdoptedMedicinesQuery["facilityMedicines"][number];
type Row = Adopted["facilityMedicine"] & Pick<Adopted, "medicine" | "isUsable">;

const CODE_FIELD = medicineField({ name: "medicineCode", label: "国のマスターの薬", required: true });
const NAME_FIELDS: FormField[] = [
  { name: "name", label: "院内での名称", required: true, width: "half" },
  { name: "kana", label: "検索用の読み", width: "half" },
  { name: "searchKeyword", label: "検索キーワード", width: "half" },
];

const toInput = (v: FormValues): FacilityMedicineInput => ({
  medicineCode: v.medicineCode,
  name: v.name,
  kana: textOrNull(v.kana),
  searchKeyword: textOrNull(v.searchKeyword),
  dosageForms: v.dosageForms || "注射",
  unit: v.unit,
  bloodKind: textOrNull(v.bloodKind) as FacilityMedicineInput["bloodKind"],
  bloodUnitsPerBag: numberOrNull(v.bloodUnitsPerBag),
  bloodVolumeMl: numberOrNull(v.bloodVolumeMl),
  bloodSourceVolumeMl: numberOrNull(v.bloodSourceVolumeMl),
});

const toValues = (row: Row): FormValues => ({
  medicineCode: row.medicine.code,
  name: row.name,
  kana: row.kana ?? "",
  searchKeyword: row.searchKeyword ?? "",
  dosageForms: row.dosageForms,
  unit: row.unit,
  bloodKind: row.bloodKind ?? "",
  bloodUnitsPerBag: numberText(row.bloodUnitsPerBag),
  bloodVolumeMl: numberText(row.bloodVolumeMl),
  bloodSourceVolumeMl: numberText(row.bloodSourceVolumeMl),
});

/** 採用薬の読み書き。二つの一覧で同じものを使う */
function useMedicineMaster(title: string, isBlood: boolean) {
  const query = useData(ADOPTED_MEDICINES, {});
  const act = useAction();
  const today = useNow()?.slice(0, 10) ?? "";
  return {
    title,
    query,
    rows: (query.data?.facilityMedicines ?? [])
      .map(({ facilityMedicine, ...rest }): Row => ({ ...facilityMedicine, ...rest }))
      .filter((row) => (row.bloodKind !== null) === isBlood),
    nameOf: (row: Row) => row.name,
    detailOf: (row: Row) => (
      <>
        {row.medicine.name !== row.name && row.medicine.name}
        {/* 自院の期間の中なのに使えないのは、国のマスターから消えた薬 */}
        {!row.isUsable && isActiveOn(today, row.validFrom, row.validTo) && (
          <Badge variant="problem">国のマスターで廃止</Badge>
        )}
      </>
    ),
    searchOf: (row: Row) => [row.kana, row.searchKeyword, row.medicine.code, row.medicine.name],
    toValues,
    onRegister: (values: FormValues, period: { validFrom: string | null; validTo: string | null }) =>
      act(REGISTER_FACILITY_MEDICINE, { input: { ...toInput(values), ...period } }),
    onChange: ({ id, validTo }: Row, values: FormValues, effectiveFrom: string) =>
      act(CHANGE_FACILITY_MEDICINE, { id, effectiveFrom, input: { ...toInput(values), validTo } }),
    onEnd: ({ id }: Row, lastDay: string) => act(END_FACILITY_MEDICINE, { id, lastDay }),
    csv: {
      headers: "医薬品コード、名称、剤形、単位",
      options: `読み、検索キーワード、開始日、終了日${
        isBlood ? "、血液製剤の種類、1 袋の単位数、1 袋の容量、1 袋の原材料の量" : ""
      }`,
      onImport: async (csv: string, isCheckOnly: boolean) =>
        (await act(IMPORT_FACILITY_MEDICINES, { csv, isCheckOnly }, isCheckOnly ? [] : undefined))
          .importFacilityMedicines,
    },
  };
}

const priceText = ({ medicine }: Row) => `${Number(medicine.price)}円/${medicine.unit}`;

export function MedicineSection() {
  return (
    <MasterSection
      {...useMedicineMaster("採用薬", false)}
      columns={[
        { header: "コード", width: "w-28", cell: (row) => row.medicine.code },
        { header: "剤形", width: "w-24", cell: (row) => row.dosageForms },
        { header: "単位", width: "w-16", cell: (row) => row.unit },
        { header: "薬価", width: "w-28", align: "right", cell: priceText },
      ]}
      fields={[
        CODE_FIELD,
        ...NAME_FIELDS,
        { name: "dosageForms", label: "選べる剤形", type: "multi", options: DOSAGE_FORMS, required: true },
        { name: "unit", label: "院内の単位", required: true, width: "half" },
      ]}
    />
  );
}

export function BloodProductSection() {
  return (
    <MasterSection
      {...useMedicineMaster("血液製剤", true)}
      columns={[
        { header: "種類", width: "w-28", cell: (row) => row.bloodKind },
        { header: "単位数", width: "w-16", align: "right", cell: (row) => row.bloodUnitsPerBag },
        { header: "容量", width: "w-20", align: "right", cell: (row) => `${row.bloodVolumeMl}mL` },
        { header: "原材料の血液", width: "w-24", align: "right", cell: (row) => `${row.bloodSourceVolumeMl}mL` },
        { header: "薬価", width: "w-28", align: "right", cell: priceText },
      ]}
      fields={[
        CODE_FIELD,
        ...NAME_FIELDS,
        { name: "bloodKind", label: "製剤の種類", type: "select", options: BLOOD_KINDS, required: true, width: "half" },
        { name: "unit", label: "院内の単位", required: true, width: "half" },
        {
          name: "bloodUnitsPerBag",
          label: "1 袋の単位数",
          type: "number",
          unit: "単位",
          required: true,
          width: "third",
        },
        { name: "bloodVolumeMl", label: "1 袋の容量", type: "number", unit: "mL", required: true, width: "third" },
        {
          name: "bloodSourceVolumeMl",
          label: "原材料の血液の量",
          type: "number",
          unit: "mL",
          required: true,
          width: "third",
        },
      ]}
      initial={{ unit: "袋" }}
    />
  );
}
