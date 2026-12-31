import { graphql } from "@/gql";
import type { InstitutionHintRulesQuery } from "@/gql/graphql";
import { useData } from "@/lib/query";

const RULES = graphql(`
  query InstitutionHintRules {
    institutionHintRules {
      itemName
      checkedByName
      registeredByName
      origin
      rule {
        id
        reviewAdjustmentId
        returnReasonId
        procedureCode
        medicineCode
        requirement
        message
        responsibleRole
        status
        validFrom
        stoppedOn
        stopReason
        registeredAt
      }
    }
  }
`);

export const HINT_RULE_DRAFT = graphql(`
  query HintRuleDraft($reviewAdjustmentId: Long, $returnReasonId: Long) {
    institutionHintRuleDraft(reviewAdjustmentId: $reviewAdjustmentId, returnReasonId: $returnReasonId) {
      procedureCode
      medicineCode
      itemName
      origin
      requirement
      message
      responsibleRole
      pastCount
      pastPoints
      nationalRules {
        id
        ruleType
        source
      }
    }
  }
`);

export const TRY_HINT_RULE = graphql(`
  query TryHintRule($input: InstitutionHintRuleInput!) {
    tryInstitutionHintRule(input: $input) {
      matched
      total
      isTooMany
      includesOriginal
      examples {
        serviceDate
        sessionId
        hospitalizationId
        patient {
          name
          patientNumber
        }
      }
    }
  }
`);

export const SAVE_HINT_RULE = graphql(`
  mutation SaveHintRule($id: Long, $input: InstitutionHintRuleInput!) {
    saveInstitutionHintRule(id: $id, input: $input) {
      origin
    }
  }
`);

export const ACTIVATE_HINT_RULE = graphql(`
  mutation ActivateHintRule($id: Long!, $checkedBy: Long!, $validFrom: Date!) {
    activateInstitutionHintRule(id: $id, checkedBy: $checkedBy, validFrom: $validFrom) {
      origin
    }
  }
`);

export const STOP_HINT_RULE = graphql(`
  mutation StopHintRule($id: Long!, $reason: String!) {
    stopInstitutionHintRule(id: $id, reason: $reason) {
      origin
    }
  }
`);

export type HintRuleView = InstitutionHintRulesQuery["institutionHintRules"][number];

export const useHintRules = () => useData(RULES, {});
