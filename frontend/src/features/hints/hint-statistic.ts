import { graphql } from "@/gql";
import type { HintStatisticsQuery } from "@/gql/graphql";

export const STATISTICS = graphql(`
  query HintStatistics($from: Date!, $to: Date!, $departmentId: Long, $isInpatient: Boolean) {
    calculationHintStatistics(from: $from, to: $to, departmentId: $departmentId, isInpatient: $isInpatient) {
      procedureCode
      itemName
      kind
      shown
      resolved
      notDone
      notApplicable
      alreadyWritten
      proceeded
      confirmedPoints
      needsReview
      setting {
        isEnabled
        extraKeywords
        responsibleRole
        reason
      }
    }
  }
`);

export const EXCERPTS = graphql(`
  query HintExcerpts($procedureCode: String!, $kind: CalculationHintKind!, $from: Date!, $to: Date!) {
    hintExcerpts(procedureCode: $procedureCode, kind: $kind, from: $from, to: $to) {
      serviceDate
      text
    }
  }
`);

export const TRY_SETTING = graphql(`
  query TryHintSetting($input: HintSettingInput!) {
    tryHintSetting(input: $input) {
      shownBefore
      shownAfter
    }
  }
`);

export const SAVE_SETTING = graphql(`
  mutation SaveHintSetting($input: HintSettingInput!) {
    saveHintSetting(input: $input) {
      id
    }
  }
`);

export const SETTINGS = graphql(`
  query HintSettings {
    hintSettings {
      itemName
      changedByName
      isAbolished
      setting {
        id
        procedureCode
        kind
        isEnabled
        extraKeywords
        responsibleRole
        reason
        validFrom
      }
    }
  }
`);

export type HintStatistic = HintStatisticsQuery["calculationHintStatistics"][number];
