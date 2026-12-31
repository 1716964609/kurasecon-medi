import { graphql } from "@/gql";
import type { PatientDiseasesQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";

const PATIENT_DISEASES = graphql(`
  query PatientDiseases($patientId: Long!) {
    patientDiseases(patientId: $patientId) {
      disease {
        id
        displayName
        isMain
        isSuspected
        scope
        startDate
        endDate
        outcome
        status
        dpcRole
        insuranceCombinationId
        showsOnReceipt
        isForStatistics
        isWorkRelated
        managementFee
        patientTrafficAccidentId
      }
      master {
        code
        name
        icd10Code
      }
      modifiers {
        modifierCode
        name
        position
      }
    }
  }
`);

const COMBINATIONS = graphql(`
  query InsuranceCombinations($patientId: Long!, $on: Date!) {
    insuranceCombinations(patientId: $patientId, on: $on) {
      id
      name
    }
  }
`);

/** 病名を載せるレセプトとして選べる保険 */
export const useCombinations = (patientId: number, on: string) =>
  useData(COMBINATIONS, { patientId, on }).data?.insuranceCombinations ?? [];

/** 患者の傷病名。主病が先に並ぶ */
export const useDiseases = (patientId: number) => useData(PATIENT_DISEASES, { patientId });

export type DiseaseView = PatientDiseasesQuery["patientDiseases"][number];
export const OUTCOMES = ["治癒", "軽快", "中止", "死亡", "転医"] as const;
export const DPC_ROLES = [
  "主傷病",
  "入院の契機",
  "医療資源を最も投入",
  "医療資源を２番目に投入",
  "入院時併存症",
  "入院後発症疾患",
] as const;
