import { graphql } from "@/gql";
import type { WardStatusQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";

const WARD_OVERVIEW = graphql(`
  query WardOverview($date: Date!) {
    wardOverview(date: $date) {
      bedCount
      occupiedBeds
      occupancyRate
      wards {
        bedCount
        occupiedBeds
        ward {
          id
          name
          wardType
        }
      }
    }
  }
`);

/** 病棟ごとの、使っている病床の数（UC-077 の手順 2） */
export function useWardOverview(date: string) {
  const { data, ...query } = useData(WARD_OVERVIEW, { date });
  return { ...query, data: data?.wardOverview };
}

graphql(`
  fragment WardMovementFields on WardMovement {
    kind
    hospitalizationId
    plannedOn
    patient {
      id
      patientNumber
      name
      kana
      sex
    }
    fromWard {
      name
    }
    fromRoom {
      name
    }
    toWard {
      name
    }
    toRoom {
      id
      name
    }
  }
`);

const WARD_STATUS = graphql(`
  query WardStatus($date: Date!, $wardId: Long) {
    wardStatus(date: $date, wardId: $wardId) {
      unassigned {
        ...WardMovementFields
      }
      arrivals {
        ...WardMovementFields
      }
      departures {
        ...WardMovementFields
      }
      wards {
        occupancy {
          ward {
            id
            name
          }
        }
        rooms {
          occupiedBeds
          sex
          room {
            id
            name
            wardId
            bedCount
            roomCharge
            memo
          }
          patients {
            hospitalizationId
            bedPosition
            dayNumber
            plannedDischargeOn
            daysUntilDischarge
            patient {
              id
              patientNumber
              name
              kana
              birthDate
              sex
            }
            alerts {
              ...PatientAlerts
            }
            department {
              name
            }
            doctor {
              id
              name
            }
          }
        }
      }
    }
  }
`);

/** 病室ごとの患者と、これから動く患者（UC-077 の手順 4～6）。病棟を省けば、すべての病棟 */
export function useWardStatus(date: string, wardId: number | null) {
  const { data, ...query } = useData(WARD_STATUS, { date, wardId });
  return { ...query, data: data?.wardStatus };
}

export type WardStatus = WardStatusQuery["wardStatus"];
export type WardMovement = WardStatus["arrivals"][number];
export type WardPatient = WardStatus["wards"][number]["rooms"][number]["patients"][number];
