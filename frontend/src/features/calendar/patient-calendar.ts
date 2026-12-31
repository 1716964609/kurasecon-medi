import { graphql } from "@/gql";
import type { PatientCalendarQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";

const PATIENT_CALENDAR = graphql(`
  query PatientCalendar($patientId: Long!, $from: Date!, $to: Date!) {
    patientCalendar(patientId: $patientId, from: $from, to: $to) {
      undatedOrderCount
      days {
        date
        dayNumber
      }
      rows {
        doctorName
        startDate
        endDate
        isOpenEnded
        order {
          id
          kind
          status
          startDate
          endDate
          note
        }
        rp {
          ...RpFields
        }
        content {
          ...OrderContentFields
        }
        doses {
          status
          performerName
          task {
            ...TaskFields
          }
          record {
            ...AdministrationFields
          }
        }
      }
      receptions {
        orderId
        reception {
          id
          performedAt
        }
      }
      rehabilitations {
        record {
          id
          orderId
          startedAt
          isDeleted
        }
      }
      documents {
        typeName
        authorName
        document {
          id
          performedAt
          content
        }
      }
      measurements {
        categoryName
        item {
          id
          name
          unit
          inputType
        }
        normalRange {
          lowerLimit
          upperLimit
        }
        values {
          measurementRecordId
          recordedAt
          recordedByName
          value
          abnormalFlag
          memo
        }
      }
      labTestResults {
        name
        rows {
          labTest {
            id
            name
            unit
          }
          cells {
            orderId
            testedOn
            result {
              value
              abnormalFlag
            }
          }
        }
      }
      latestBefore {
        subject
        name
        date
      }
    }
  }
`);

export type PatientCalendar = PatientCalendarQuery["patientCalendar"];
export type CalendarMeasurement = PatientCalendar["measurements"][number];
export type LabResultRow = PatientCalendar["labTestResults"][number]["rows"][number];

/** 患者の、ある期間のオーダー、投与、記録、数値（UC-075）。一度に 14 日まで（BR-225） */
export function usePatientCalendar(patientId: number, from: string, to: string) {
  const { data, ...query } = useData(PATIENT_CALENDAR, { patientId, from, to });
  return { ...query, data: data?.patientCalendar };
}
