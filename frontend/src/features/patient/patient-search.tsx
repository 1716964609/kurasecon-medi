"use client";

import { SearchResults } from "@/components/search-list";
import { graphql } from "@/gql";
import type { PatientChoicesQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";
import { useState } from "react";

const PATIENT_CHOICES = graphql(`
  query PatientChoices($search: String!) {
    patients(search: $search, limit: 8) {
      age
      hasSameName
      patient {
        id
        patientNumber
        name
        kana
        sex
        birthDate
        address
      }
    }
  }
`);

export type PatientChoice = PatientChoicesQuery["patients"][number];

/** 文字に当てはまる患者。文字がなければ探さない */
export function usePatientChoices(keyword: string) {
  const search = useDebounced(keyword.trim());
  const { data } = useData(PATIENT_CHOICES, { search }, { enabled: search !== "" });
  return search === "" ? [] : data?.patients;
}

/** 患者番号、氏名、読みで患者を探して選ぶ */
export function PatientSearch({
  id,
  label = "患者",
  invalid,
  onSelect,
}: {
  id?: string;
  label?: string;
  invalid?: boolean;
  onSelect: (choice: PatientChoice) => void;
}) {
  const [keyword, setKeyword] = useState("");
  const found = usePatientChoices(keyword);

  return (
    <SearchResults
      id={id}
      label={label}
      placeholder="患者番号、氏名、カナで探す"
      invalid={invalid}
      keyword={keyword}
      onKeywordChange={setKeyword}
      found={keyword.trim() ? found : undefined}
      itemKey={(choice) => String(choice.patient.id)}
      onSelect={(choice) => {
        setKeyword("");
        onSelect(choice);
      }}
    >
      {(choice) => (
        <>
          <span className="font-bold">{choice.patient.name}</span>
          <span className="text-xs text-muted-foreground">{describePatient(choice)}</span>
        </>
      )}
    </SearchResults>
  );
}

export const describePatient = ({ age, patient }: Pick<PatientChoice, "age" | "patient">) =>
  `${patient.patientNumber}　${patient.kana}　${age ?? "年齢不明"} ${patient.sex}`;
