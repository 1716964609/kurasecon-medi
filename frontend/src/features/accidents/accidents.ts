import { graphql } from "@/gql";
import type { AccidentMonthsQuery, TrafficAccidentFieldsFragment } from "@/gql/graphql";
import { formatShortDate } from "@/lib/format";
import { useData } from "@/lib/query";

// 患者の交通事故と、診療月ごとの書類。S40～S42 と、その重ねる表示で共通に使う

graphql(`
  fragment CertificateFields on AccidentCertificateView {
    doctorName
    certificate {
      id
      version
      status
      doctorId
      periodStart
      periodEnd
      treatmentStartedOn
      inpatientFrom
      inpatientTo
      inpatientDays
      outpatientFrom
      outpatientTo
      outpatientActualDays
      course
      findings
      initialConsciousness
      preExisting
      fixationKind
      fixationFrom
      fixationTo
      attendantReason
      attendantFrom
      attendantTo
      residualDisability
      outcome
      healedOn
      confirmedAt
    }
    diseases {
      patientDiseaseId
      displayName
      startedOn
    }
  }
`);

graphql(`
  fragment FindingFields on ResidualDisabilityFinding {
    kind
    site
    movement
    passiveRight
    passiveLeft
    activeRight
    activeLeft
    description
  }
`);

graphql(`
  fragment ResidualCertificateFields on ResidualCertificateView {
    doctorName
    needsRevision
    certificate {
      id
      version
      status
      symptomFixedOn
      occupation
      diseaseNames
      inpatientDays
      outpatientActualDays
      preExisting
      subjectiveSymptoms
      objectiveFindings
      prospect
      confirmedAt
      handedOn
      handedTo
    }
    findings {
      ...FindingFields
    }
  }
`);

graphql(`
  fragment TrafficAccidentFields on TrafficAccidentView {
    calculatedTotal
    notices
    accident {
      id
      patientId
      status
      accidentDate
      accidentTime
      firstVisitOn
      workRelation
      situation
      counterpart
      policeReport
      place
      injuredSite
      previousInstitution
      previousFirstVisitOn
      memo
      endedOn
      endedBy
      endChangedReason
    }
    routes {
      insuranceName
      insurerName
      explainedByName
      route {
        id
        method
        startDate
        endDate
        endReason
        endNote
        correctionNote
        coveredRange
        explainedOn
        illnessReportStatus
        illnessReportOn
        copaymentPayer
        trafficAccidentInsurerId
      }
    }
    insurers {
      accidentInsurer {
        id
        autoInsurerId
        role
        claimNumber
        policyNumber
        contactPerson
        contactPhone
      }
      autoInsurer {
        name
      }
    }
    consents {
      insurerName
      documents
      consent {
        id
        trafficAccidentInsurerId
        consentedOn
        signer
        revokedOn
      }
    }
    contacts {
      insurerName
      staffName
      contact {
        id
        contactedAt
        direction
        kind
        content
      }
    }
    certificates {
      ...CertificateFields
    }
    residualCertificates {
      ...ResidualCertificateFields
    }
    deadlines {
      kind
      lastDay
      daysLeft
    }
  }
`);

const ACCIDENTS = graphql(`
  query PatientTrafficAccidents($patientId: Long!) {
    patientTrafficAccidents(patientId: $patientId) {
      ...TrafficAccidentFields
    }
  }
`);

graphql(`
  fragment AmountFields on StatementAmounts {
    technical
    medicine
    examination
    other
    total
  }
`);

graphql(`
  fragment AccidentMonthFields on AccidentMonth {
    treatmentMonth
    scope
    periodStart
    periodEnd
    actualDays
    isOngoing
    billedAmount
    insurerName
    revisedAmount
    difference
    amounts {
      ...AmountFields
    }
    missing {
      kind
      message
      assignee
    }
    route {
      id
      method
      startDate
      endDate
      patientTrafficAccidentId
      copaymentPayer
      trafficAccidentInsurerId
    }
    patientPayment {
      billedAmount
      paidAmount
      insurerPaidAmount
      balance
    }
    statement {
      ...StatementFields
    }
    collection {
      paidAmount
      remainingAmount
      overpaidAmount
      needsHandling
      lateDays
      delay
      payments {
        amount
        isCanceled
        payment {
          id
          paidOn
        }
      }
    }
  }
`);

graphql(`
  fragment StatementFields on AccidentStatement {
    id
    version
    status
    purpose
    scope
    periodStart
    periodEnd
    actualDays
    technicalPoints
    medicinePoints
    technicalUnitPrice
    medicineUnitPrice
    technicalRatePercent
    examinationAmount
    billedAmount
    sentOn
    dueOn
    needsRevision
    accidentPaymentRouteId
    accidentCertificateId
    trafficAccidentInsurerId
    shortfallHandling
    shortfallReason
  }
`);

const MONTHS = graphql(`
  query AccidentMonths($accidentId: Long!) {
    accidentMonths(accidentId: $accidentId) {
      ...AccidentMonthFields
    }
  }
`);

export type TrafficAccident = TrafficAccidentFieldsFragment;
export type Route = TrafficAccident["routes"][number];
export type Insurer = TrafficAccident["insurers"][number];
export type Certificate = TrafficAccident["certificates"][number];
export type ResidualCertificate = TrafficAccident["residualCertificates"][number];
export type AccidentMonth = AccidentMonthsQuery["accidentMonths"][number];

/** 患者の交通事故。新しい順 */
export const usePatientAccidents = (patientId: number) => useData(ACCIDENTS, { patientId });
/** 支払方法を切り替えると、会計は後ろで計算し直される。終わったら、開いたままの画面にも出す */
export const useAccidentMonths = (accidentId: number) => useData(MONTHS, { accidentId }, { pollSeconds: 10 });

const ACCIDENT_DATES = graphql(`
  query PatientAccidentDates($patientId: Long!) {
    patientTrafficAccidents(patientId: $patientId) {
      accident {
        id
        accidentDate
      }
    }
  }
`);

/** 傷病名などで、原因となった事故を選ぶときの選択肢 */
export const useAccidentOptions = (patientId: number) =>
  (useData(ACCIDENT_DATES, { patientId }).data?.patientTrafficAccidents ?? []).map(({ accident }) => ({
    value: String(accident.id),
    label: `${formatShortDate(accident.accidentDate)} の事故`,
  }));

/** 今の支払方法。治療か期間が終わっていれば空 */
export const currentRoute = ({ routes }: TrafficAccident, today: string) =>
  routes.findLast(({ route }) => route.startDate <= today && (!route.endDate || route.endDate >= today));

/** 事故に関わる保険会社の選択肢 */
export const insurerOptions = ({ insurers }: TrafficAccident) =>
  insurers.map(({ accidentInsurer, autoInsurer }) => ({
    value: String(accidentInsurer.id),
    label: `${autoInsurer.name}（${accidentInsurer.role}）`,
  }));
