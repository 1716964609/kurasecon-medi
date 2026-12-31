import { graphql } from "@/gql";
import type { StayQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";

const STAY = graphql(`
  query Stay($id: Long!) {
    hospitalization(id: $id) {
      dayNumber
      isStartDateUnverified
      hospitalization {
        id
        status
        admittedOn
        dischargedOn
        dischargedAt
        feeStartDate
        dischargeDestination
        admissionSource
        admissionSourceName
        isEmergency
        isCommunityCareTarget
        isOver90DaysExempt
        over90DaysReason
      }
      patient {
        id
        patientNumber
        name
        birthDate
        sex
      }
      location {
        bedPosition
      }
      ward {
        id
        name
      }
      room {
        id
        name
        bedCount
      }
      department {
        id
        name
      }
      doctor {
        id
        name
      }
    }
    movementHistory(hospitalizationId: $id) {
      locations {
        id
        isCompleted
        movedAt
        wardId
        roomId
        bedPosition
      }
      departments {
        id
        isCompleted
        startDate
        departmentId
        doctorId
      }
    }
    outsideVisits(hospitalizationId: $id) {
      explanation
      outsideVisit {
        id
        visitedOn
        institutionName
        institutionCode
        departmentName
        reason
        deductionPercent
        settlement
        claim {
          includesBundledServices
          includesExpensiveScan
          isSettledByAgreement
        }
      }
    }
  }
`);

/** 一つの入院の内容、移動の履歴と予定、他院の受診 */
export const useStay = (id: number | null) => useData(STAY, { id: id ?? 0 }, { enabled: id !== null });

export type StayDetail = StayQuery;
export type Stay = StayQuery["hospitalization"];
export type OutsideVisit = StayQuery["outsideVisits"][number]["outsideVisit"];

/** 今、病床を使っている */
export const isInHospital = ({ hospitalization: { status } }: Stay) => status === "入院中" || status === "退院予定";
