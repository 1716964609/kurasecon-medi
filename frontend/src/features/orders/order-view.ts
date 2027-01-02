import { graphql } from "@/gql";
import type { OrderFieldsFragment } from "@/gql/graphql";

graphql(`
  fragment RpFields on RpView {
    usageName
    rp {
      id
      rpNumber
      dosageForm
      prescriptionType
      dispensing
      dosageUsageId
      usageNote
      isAsNeeded
      days
      repeatCount
      intervalDays
      isExcludedFromPolypharmacy
      dispensingInstruction
      bodySite
      excessReason
      injectionTechnique
      infusionRate
      isSlidingScale
      discontinuedFrom
    }
    timings {
      scheduledTime
      timing
    }
    items {
      code
      name
      isNarcotic
      item {
        id
        facilityMedicineId
        equipmentMasterId
        dose
        unit
        billingQuantity
        isBroughtIn
        isWardStock
        genericSubstitution
        noSubstitutionReason
        selectedTreatmentReason
        comment
        isCommentPrinted
      }
      otcSimilarJudgement {
        result
        exemptReason
        evidence
        useStartedOn
      }
    }
  }
`);

/** 種類ごとの内容 */
graphql(`
  fragment OrderContentFields on OrderContent {
    __typename
    ... on Prescription {
      rps {
        ...RpFields
      }
    }
    ... on Injection {
      rps {
        ...RpFields
      }
    }
    ... on LabTestContent {
      tests: items {
        item {
          isUrgent
        }
        labTest {
          id
          name
        }
      }
    }
    ... on PhysiologicalContent {
      procedures: items {
        item {
          comment
        }
        procedure {
          code
          name
        }
      }
    }
    ... on ImagingContent {
      imaging: detail {
        imagingDeviceId
        modality
        bodyPartOptionId
        bodyPart
        laterality
        directions
        imageCount
        condition
        contrastMethod
        contrastMedicineId
        contrastQuantity
        supplement
      }
      contrastMedicine {
        id
        name
        unit
      }
    }
    ... on RehabilitationContent {
      rehabilitation: detail {
        diseaseCategory
        patientDiseaseId
        startReason
        startDateForLimit
        hasPt
        hasOt
        hasSt
        ptContent
        otContent
        stContent
        complication
        contraindication
        goal
        location
        planEvaluatedOn
        additionTarget
        additionStartReason
        additionStartDate
        earlyAdditionAdmissionDate
        previousAdmissionDate
        isTransferredIn
      }
      disease {
        displayName
      }
      acutePeriods {
        state
        isSuspected
        startedOn
        endedOn
      }
      additionPeriods {
        addition
        to
      }
    }
    ... on MealContent {
      meal: detail {
        startTiming
        endTiming
        dietItemId
        specialDietKind
        specialDietDisease
        isOnlyTubeProduct
        stapleItemId
        sideItemId
        tubeItemId
        drinkItemId
        caution
      }
      diet {
        name
      }
      staple {
        name
      }
      side {
        name
      }
      tube {
        name
      }
      drink {
        name
      }
    }
    ... on AccountingRequestContent {
      undecided {
        sectionCode
        name
        choiceValues
        quantity
        note
      }
      requests: items {
        code
        name
        item {
          medicalProcedureMasterId
          facilityMedicineId
          equipmentMasterId
          nonInsuredServiceId
          quantity
          minutes
          note
        }
      }
    }
    ... on TransfusionContent {
      transfusion: detail {
        facilityMedicineId
        product
        units
        scheduledTime
        bloodTypeConfirmed
        consentFileId
        emergencyReason
      }
      bags
      medicine {
        unit
      }
    }
  }
`);

graphql(`
  fragment OrderFields on OrderView {
    createdByName
    doctorName
    order {
      id
      kind
      scope
      status
      sessionId
      hospitalizationId
      patientId
      doctorId
      createdBy
      startDate
      endDate
      note
      refillCount
      insuranceCombinationId
    }
    content {
      ...OrderContentFields
    }
  }
`);

export type OrderView = OrderFieldsFragment;
export type OrderKind = OrderView["order"]["kind"];
type Contents = OrderView["content"];
export type Content<Type extends Contents["__typename"]> = Extract<Contents, { __typename: Type }>;
export type RpView = Content<"Prescription">["rps"][number];

/** 取り消したもの */
export const CANCELLED = ["取消済", "取消確認済"];
