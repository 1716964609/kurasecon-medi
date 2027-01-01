import { graphql } from "@/gql";
import type { CostCalendarQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";

/** 入院のコストカレンダーがある月と、その月に使っていた病棟と診療科を引くための移動の履歴 */
export const CALENDARS = graphql(`
  query CostCalendars($hospitalizationId: Long!) {
    costCalendars(hospitalizationId: $hospitalizationId) {
      id
      yearMonth
    }
    hospitalization(id: $hospitalizationId) {
      insuranceName
      hospitalization {
        id
        status
        admittedOn
        dischargedOn
      }
      patient {
        id
        patientNumber
        name
      }
      alerts {
        ...PatientAlerts
      }
      ward {
        name
      }
      room {
        name
        bedCount
      }
      location {
        bedPosition
      }
    }
    movementHistory(hospitalizationId: $hospitalizationId) {
      locations {
        isCompleted
        movedAt
        wardId
      }
      departments {
        isCompleted
        startDate
        departmentId
      }
    }
  }
`);

const CALENDAR = graphql(`
  query CostCalendar($id: Long!) {
    costCalendar(id: $id) {
      totalPoints
      dpcPoints
      patientAmount
      privateAmount
      burdenProblems
      missingDates
      calendar {
        id
        yearMonth
        isLocked
        hospitalizationId
      }
      patient {
        id
        name
      }
      charges {
        insuranceCombinationId
        insuranceName
        insuranceAmount
        mealAmount
        isLimited
        yenPerPoint
        accident {
          ...AccidentChargeFields
        }
      }
      rows {
        departmentName
        insuranceName
        totalPoints
        unit {
          id
          categoryCode
          claimType
          insuranceCombinationId
          departmentId
          isAutoCalculated
          accidentSite
          points
          feeAmount
          times
        }
        items {
          ...ItemFields
        }
        days {
          date
          count
        }
      }
      conflicts {
        serviceDate
        orderKind
        conflict {
          id
          reason
        }
      }
      problems {
        ...ProblemFields
      }
    }
  }
`);

export const useCalendar = (id: number | undefined) =>
  useData(CALENDAR, { id: id ?? 0 }, { enabled: id !== undefined });

export type CalendarView = CostCalendarQuery["costCalendar"];
export type CalendarRow = CalendarView["rows"][number];

export const daysOf = (yearMonth: string) => {
  const [year, month] = yearMonth.split("-").map(Number);
  const count = new Date(Date.UTC(year, month, 0)).getUTCDate();
  return Array.from({ length: count }, (_, index) => `${yearMonth}-${String(index + 1).padStart(2, "0")}`);
};
