import { graphql } from "@/gql";
import { useData } from "@/lib/query";

const ORDER_MASTERS = graphql(`
  query OrderMasters($on: Date!, $patientId: Long!, $hasPatient: Boolean!, $needsBlood: Boolean!) {
    labTests(on: $on, onlyOrderable: true) {
      id
      name
      resultCategory
    }
    imagingDevices(on: $on) {
      id
      name
      method
    }
    imagingOptions(on: $on) {
      id
      kind
      name
      method
      hasLaterality
    }
    mealItems(on: $on) {
      id
      category
      name
    }
    patientDiseases(patientId: $patientId) @include(if: $hasPatient) {
      disease {
        id
        displayName
        endDate
      }
    }
    transfusionReadiness(patientId: $patientId) @include(if: $hasPatient) {
      consentFiles {
        id
        title
      }
    }
    facilityMedicines(on: $on) @include(if: $needsBlood) {
      facilityMedicine {
        id
        name
        bloodKind
      }
    }
  }
`);

/** オーダーの入力で選ぶもの。用法と薬は、処方と検索で別に読む。セットを作るときは、患者を渡さない */
export const useOrderMasters = ({
  on,
  patientId,
  needsBlood,
}: {
  on: string;
  patientId?: number;
  needsBlood: boolean;
}) => useData(ORDER_MASTERS, { on, patientId: patientId ?? 0, hasPatient: patientId !== undefined, needsBlood }).data;
