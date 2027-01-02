"use client";

import { SearchResults } from "@/components/search-list";
import { graphql } from "@/gql";
import type { PatientCandidatesQuery } from "@/gql/graphql";
import { Badge } from "@/components/ui/badge";
import { formatShortDate } from "@/lib/format";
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

const PATIENT_CANDIDATES = graphql(`
  query PatientCandidates($search: String!) {
    patientCandidates(search: $search) {
      total
      rows {
        lastVisitedOn
        todayVisitPurposes
        isInHospital
        patient {
          age
          patient {
            id
            patientNumber
            name
            kana
            sex
          }
        }
      }
    }
  }
`);

type PatientCandidate = PatientCandidatesQuery["patientCandidates"]["rows"][number];
export type PatientChoice = PatientCandidate["patient"] & Pick<PatientCandidate, "isInHospital">;

/** 同姓同名を調べるために、文字に当てはまる患者を読む。文字がなければ探さない */
export function usePatientChoices(keyword: string) {
  const search = useDebounced(keyword.trim());
  const { data } = useData(PATIENT_CHOICES, { search }, { enabled: search !== "" });
  return search === "" ? [] : data?.patients;
}

/** 患者番号、氏名、読み、生年月日で患者を探して選ぶ。何も入れないうちは、最近来た患者を出す */
export function PatientSearch({
  id,
  label = "患者",
  placeholder = "患者番号、氏名、カナ、生年月日で探す",
  invalid,
  autoFocus,
  onSelect,
}: {
  id?: string;
  label?: string;
  placeholder?: string;
  invalid?: boolean;
  autoFocus?: boolean;
  onSelect: (choice: PatientChoice) => void;
}) {
  const [keyword, setKeyword] = useState("");
  const [isOpen, setIsOpen] = useState(false);
  const search = useDebounced(keyword.trim());
  const { rows: found, total = 0 } =
    useData(PATIENT_CANDIDATES, { search }, { enabled: isOpen }).data?.patientCandidates ?? {};

  return (
    <SearchResults
      id={id}
      label={label}
      placeholder={placeholder}
      invalid={invalid}
      autoFocus={autoFocus}
      keyword={keyword}
      onKeywordChange={setKeyword}
      onFocus={() => setIsOpen(true)}
      found={isOpen ? found : undefined}
      foundLabel={search === "" ? "最近来た患者" : undefined}
      note={
        search !== "" &&
        total > (found?.length ?? 0) &&
        `ほかに ${total - found!.length} 件あります。続けて入れてください。`
      }
      itemKey={(choice) => String(choice.patient.patient.id)}
      onSelect={({ patient, isInHospital }) => {
        setKeyword("");
        setIsOpen(false);
        onSelect({ ...patient, isInHospital });
      }}
    >
      {(choice) => (
        <>
          <span className="flex-none text-xs tabular-nums">{choice.patient.patient.patientNumber}</span>
          <span className="font-bold whitespace-nowrap">{choice.patient.patient.name}</span>
          <span className="text-xs text-muted-foreground max-sm:order-last max-sm:basis-full">
            {describeKana(choice.patient)}
          </span>
          <span className="ml-auto flex flex-none items-center gap-1.5 text-xs text-muted-foreground">
            {choice.isInHospital && <Badge variant="secondary">入院中</Badge>}
            {choice.todayVisitPurposes.length > 0 ? (
              <Badge variant="pending">今日 受付済み（{choice.todayVisitPurposes.join("、")}）</Badge>
            ) : (
              choice.lastVisitedOn && `前回 ${formatShortDate(choice.lastVisitedOn)}`
            )}
          </span>
        </>
      )}
    </SearchResults>
  );
}

const describeKana = ({ age, patient }: PatientCandidate["patient"]) =>
  `${patient.kana}　${age ?? "年齢不明"} ${patient.sex}`;

export const describePatient = (candidate: PatientCandidate["patient"]) =>
  `${candidate.patient.patientNumber}　${describeKana(candidate)}`;
