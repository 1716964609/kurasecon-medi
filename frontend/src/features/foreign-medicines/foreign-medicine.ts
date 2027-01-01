import { graphql } from "@/gql";
import type { ForeignMedicineFieldsFragment, PatientForeignMedicineFieldsFragment } from "@/gql/graphql";
import { useData } from "@/lib/query";

graphql(`
  fragment ForeignMedicineFields on ForeignMedicineView {
    medicine {
      id
      country
      name
      genericName
      approvalNumber
      dosageForm
      isTraditional
      sourceName
      sourceUrl
      checkedBy
      checkedOn
    }
    ingredients {
      id
      name
      strength
      facilityMedicineId
      facilityMedicineName
    }
    needsReview
  }
`);

graphql(`
  fragment PatientForeignMedicineFields on PatientForeignMedicineView {
    record {
      id
      patientId
      photoFileId
      readText
      usageByPatient
      status
      patientConfirmedAt
      checkedBy
      checkedAt
      endedOn
    }
    medicine {
      ...ForeignMedicineFields
    }
    matches {
      ingredientName
      facilityMedicineId
      facilityMedicineName
      currentOrders
      allergyNames
    }
  }
`);

graphql(`
  fragment ForeignMedicineReadingFields on ForeignMedicineReading {
    result
    madeBy
    lines
    candidate {
      country
      name
      genericName
      approvalNumber
      dosageForm
      ingredients {
        name
        strength
      }
    }
    known {
      ...ForeignMedicineFields
    }
  }
`);

const PATIENT_FOREIGN_MEDICINES = graphql(`
  query PatientForeignMedicines($patientId: Long!) {
    patientForeignMedicines(patientId: $patientId) {
      ...PatientForeignMedicineFields
    }
  }
`);

export type ForeignMedicine = ForeignMedicineFieldsFragment;
export type PatientForeignMedicine = PatientForeignMedicineFieldsFragment;

export const usePatientForeignMedicines = (patientId: number) => useData(PATIENT_FOREIGN_MEDICINES, { patientId });

/** 確かめるまでは、読んだ文字の 1 行目を名前の代わりにする */
export const nameOf = ({ medicine, record }: PatientForeignMedicine) =>
  medicine?.medicine.name ?? record.readText?.split("\n")[0] ?? "名前の分からない薬";
