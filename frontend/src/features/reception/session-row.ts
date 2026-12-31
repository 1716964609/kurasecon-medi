import { graphql } from "@/gql";

export const SESSIONS = graphql(`
  query Sessions($on: Date!, $doctorId: Long) {
    sessions(on: $on, doctorId: $doctorId) {
      ...SessionRow
    }
  }

  fragment SessionRow on SessionView {
    session {
      id
      status
      scheduledAt
      patientMemo
      countsAsVisitDay
    }
    patient {
      id
      patientNumber
      name
      kana
      sex
      birthDate
    }
    alerts {
      ...PatientAlerts
    }
    visitPurpose {
      id
      name
    }
    doctor {
      id
      name
    }
    qualification {
      insuranceConfirmedAt
      hasOpenDeclaration
      lastCheck {
        checkedAt
        method
        result
      }
    }
  }
`);
