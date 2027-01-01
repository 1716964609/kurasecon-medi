"use client";

import { Notice } from "@/components/notice";
import { graphql } from "@/gql";
import { formatShortDate } from "@/lib/format";
import { useData } from "@/lib/query";
import { useDebounced } from "@/lib/use-debounced";

const SIMILAR = graphql(`
  query SimilarPatients($name: String!, $birthDate: Date) {
    similarPatients(name: $name, birthDate: $birthDate) {
      patient {
        patient {
          id
          patientNumber
          name
          birthDate
          address
        }
      }
      matchedKind
      matchedName
      isSameBirthDate
    }
  }
`);

/** ローマ字や通称など、ほかの表記が似ている患者を見せる（UC-099 の手順 2）。公式の氏名は、いつもの同姓同名の知らせに任せる */
export function SimilarNameNotice({
  name,
  birthDate,
  exceptId,
}: {
  name: string;
  birthDate: string | null;
  exceptId?: number;
}) {
  const settled = useDebounced(name.trim());
  const { data } = useData(SIMILAR, { name: settled, birthDate }, { enabled: settled !== "" });
  const found = (settled ? (data?.similarPatients ?? []) : []).filter(
    ({ patient, matchedKind }) => matchedKind !== null && patient.patient.id !== exceptId,
  );
  if (found.length === 0) return null;
  return (
    <Notice tone="pending" title="ほかの表記が似ている患者がいます">
      {found.map(({ patient: { patient }, matchedKind, matchedName, isSameBirthDate }) => (
        <p key={`${patient.id}-${matchedName}`}>
          {patient.patientNumber}　{patient.name}　{matchedKind} {matchedName}
          {patient.birthDate && `　${formatShortDate(patient.birthDate)}生`}
          {isSameBirthDate && "（生年月日が同じ）"}　{patient.address}
        </p>
      ))}
      同じ人なら、新しく登録せず、その患者に表記を足してください。
    </Notice>
  );
}
