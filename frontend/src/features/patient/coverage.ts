import { graphql } from "@/gql";
import type { PatientCoverageQuery } from "@/gql/graphql";
import { formatPeriod, formatShortDate, isActiveOn } from "@/lib/format";
import { formatYen } from "@/lib/money";
import { insuranceLabel, insuranceNumbers } from "./insurance-label";

export const PATIENT_COVERAGE = graphql(`
  query PatientCoverage($patientId: Long!) {
    patientInsurances(patientId: $patientId) {
      notices
      healthInsurances {
        isClaimable
        warnings
        insurance {
          id
          insuranceSystem
          insurerNumber
          symbol
          number
          relationship
          burdenRate
          validFrom
          validTo
        }
      }
      accidentInsurances {
        id
        kind
        accidentType
        laborInsuranceNumber
        injuredOn
        businessName
        businessAddress
        laborOffice
        memo
      }
    }
    patientSubsidies(patientId: $patientId) {
      warnings
      subsidy {
        name
        lawNumber
        isCeilingManaged
      }
      patientSubsidy {
        id
        publicSubsidyId
        payerNumber
        recipientNumber
        incomeCategory
        ceilingAmount
        validFrom
        validTo
      }
      otherInstitutionPayments {
        id
        amount
        paidOn
      }
    }
    patientLimits(patientId: $patientId) {
      isBurdenZero
      ceilingAmounts {
        id
        incomeCategory
        isMultipleApplicable
        isLongTerm
        highCostCount
        validFrom
        validTo
      }
      burdenExemptions {
        id
        kind
        validFrom
        validTo
      }
      careInsurances {
        id
        careLevel
        certificationStatus
        validFrom
        validTo
      }
    }
    insuranceCombinations(patientId: $patientId) {
      id
      name
    }
  }
`);

type Insurances = PatientCoverageQuery["patientInsurances"];
type Limits = PatientCoverageQuery["patientLimits"];

/** 種類ごとの、登録した内容 */
export type CoverageRecords = {
  医療保険: Insurances["healthInsurances"][number]["insurance"];
  労災: Insurances["accidentInsurances"][number];
  公費: PatientCoverageQuery["patientSubsidies"][number];
  限度額: Limits["ceilingAmounts"][number];
  減免: Limits["burdenExemptions"][number];
  介護保険: Limits["careInsurances"][number];
};
export type CoverageKind = keyof CoverageRecords;
export const COVERAGE_KINDS = ["医療保険", "労災", "公費", "限度額", "減免", "介護保険"] as const;

export type CoverageTarget = { [Kind in CoverageKind]: { kind: Kind; record?: CoverageRecords[Kind] } }[CoverageKind];

export type CoverageRow = {
  id: string;
  target: CoverageTarget;
  summary: string;
  period: string;
  /** 期間を持たない労災は、いつでも選べる */
  isActive: boolean;
  warnings: string[];
};

/** すべての種類を、一つの表の行にする */
export function coverageRows(data: PatientCoverageQuery, today: string): CoverageRow[] {
  const row = (
    target: CoverageTarget,
    id: number,
    summary: (string | false | null | undefined)[],
    { validFrom, validTo }: { validFrom: string | null; validTo: string | null },
    warnings: string[] = [],
  ) => ({
    id: `${target.kind}-${id}`,
    target,
    summary: summary.filter(Boolean).join("　"),
    period: formatPeriod(validFrom, validTo),
    isActive: isActiveOn(today, validFrom, validTo),
    warnings,
  });
  const { patientInsurances, patientSubsidies, patientLimits } = data;

  return [
    ...patientInsurances.healthInsurances.map(({ insurance, isClaimable, warnings }) =>
      row(
        { kind: "医療保険", record: insurance },
        insurance.id,
        [
          insuranceLabel(insurance),
          insurance.relationship,
          insuranceNumbers(insurance),
          !isClaimable && "レセプトに含めない",
        ],
        insurance,
        warnings,
      ),
    ),
    ...patientInsurances.accidentInsurances.map((accident) => ({
      ...row(
        { kind: "労災", record: accident },
        accident.id,
        [
          accident.accidentType ?? accident.kind,
          accident.injuredOn && `${formatShortDate(accident.injuredOn)} に負傷`,
          accident.businessName,
        ],
        { validFrom: accident.injuredOn, validTo: null },
        accident.laborInsuranceNumber ? [] : ["労働保険番号がまだ入っていません"],
      ),
    })),
    ...patientSubsidies.map((record) =>
      row(
        { kind: "公費", record },
        record.patientSubsidy.id,
        [
          [record.subsidy.lawNumber, record.subsidy.name].filter(Boolean).join(" "),
          record.patientSubsidy.incomeCategory,
          record.patientSubsidy.ceilingAmount && `上限 ${formatYen(Number(record.patientSubsidy.ceilingAmount))}`,
          record.otherInstitutionPayments.length > 0 && `他院の支払 ${record.otherInstitutionPayments.length} 件`,
        ],
        record.patientSubsidy,
        record.warnings,
      ),
    ),
    ...patientLimits.ceilingAmounts.map((record) =>
      row(
        { kind: "限度額", record },
        record.id,
        [record.incomeCategory, record.isMultipleApplicable && "多数回該当", record.isLongTerm && "長期入院該当"],
        record,
      ),
    ),
    ...patientLimits.burdenExemptions.map((record) =>
      row(
        { kind: "減免", record },
        record.id,
        [record.kind],
        record,
        record.kind === "減額" ? ["減額は自動では計算しません。会計で負担額を直してください"] : [],
      ),
    ),
    ...patientLimits.careInsurances.map((record) =>
      row(
        { kind: "介護保険", record },
        record.id,
        [`認定 ${record.certificationStatus}`, record.careLevel, "請求には使わない"],
        record,
      ),
    ),
  ];
}
