import { graphql } from "@/gql";
import type { FacilityStandardsQuery } from "@/gql/graphql";
import { formatNumber } from "@/lib/money";

graphql(`
  fragment CriterionFields on FacilityCriterion {
    id
    name
    notation
    comparison
    threshold
    formula
    exclusion
    formNumber
    periodType
  }
`);

graphql(`
  fragment CriterionResultFields on FacilityCriterionResult {
    value
    numerator
    denominator
    judgement
    decision
    yearMonth
  }
`);

graphql(`
  fragment FacilityTaskFields on FacilityTask {
    id
    kind
    dueOn
    graceUntil
    formNumber
    facilityStandardId
    completedOn
  }
`);

/** 届出の台帳と、その月の実績、期限のある用件（UC-055、UC-056） */
export const STANDARDS = graphql(`
  query FacilityStandards($yearMonth: String!) {
    facilityStandards {
      id
      name
      notation
      status
      wardId
      acceptanceNumber
      acceptedOn
      submittedOn
      validFrom
      validTo
      returnedReason
      coveredNotations
      copyStorageKey
      nursingRatio
      nursingNeedType
      transitionalUntil
      suspendedFrom
      suspendedTo
    }
    facilityCriteriaStatus(yearMonth: $yearMonth) {
      mark
      standard {
        id
      }
      criteria {
        mark
        isAutomatic
        isUnconfirmed
        margin
        unmetMonths
        toleratedMonths
        changeDueOn
        changeEffectiveFrom
        criterion {
          ...CriterionFields
        }
        result {
          ...CriterionResultFields
        }
      }
    }
    facilityTasks {
      ...FacilityTaskFields
    }
    facilityTaskNotices {
      daysLeft
      task {
        id
      }
    }
  }
`);

export type Standard = FacilityStandardsQuery["facilityStandards"][number];
export type CriterionStatus = FacilityStandardsQuery["facilityCriteriaStatus"][number]["criteria"][number];
export type Task = FacilityStandardsQuery["facilityTasks"][number];

/** 施設基準の印。色だけに頼らず、言葉も添える */
export const MARKS = {
  緑: { label: "適合", variant: "done" },
  黄: { label: "一時的な変動", variant: "pending" },
  灰: { label: "未確認", variant: "outline" },
  赤: { label: "不適合", variant: "problem" },
} as const;

export const STATUS_VARIANT = {
  準備中: "outline",
  審査中: "info",
  受理: "secondary",
  停止中: "problem",
  辞退: "outline",
} as const;

const plain = (value: string) => formatNumber(Number(value));

/** 例：7（基準 8 以下） */
export const describeThreshold = ({ threshold, comparison }: CriterionStatus["criterion"]) =>
  `${plain(threshold)} ${comparison}`;
export const describeValue = (result: CriterionStatus["result"]) => (result ? plain(result.value) : "―");
