import { graphql } from "@/gql";
import type { AccidentStatementViewFieldsFragment } from "@/gql/graphql";
import type { AccidentMonth } from "./accidents";
import type { StatementSheetData } from "./statement-sheet";

// 自賠責の明細書を、作る、送る、印刷する。S41 と S42 で共通に使う

graphql(`
  fragment AccidentStatementViewFields on AccidentStatementView {
    amounts {
      ...AmountFields
    }
    statement {
      ...StatementFields
      autoLiabilityStandardId
    }
    header {
      recipientName
      recipientDepartment
      contactPerson
      claimNumber
      policyNumber
      patientName
      patientNumber
      patientBirthDate
      accidentDate
      diseaseNames
      institutionName
      institutionAddress
      institutionPhoneNumber
    }
    lines {
      categoryCode
      name
      remark
      statementColumn
      points
      amount
      times
    }
    missing {
      kind
      message
      assignee
    }
    patientPayment {
      billedAmount
      paidAmount
      balance
    }
    feeInvoice {
      ...InvoiceFields
    }
  }
`);

export const INSURER_MAILINGS = graphql(`
  query InsurerMailings($ids: [Long!]!) {
    insurerMailings(statementIds: $ids) {
      recipientName
      recipientDepartment
      recipientPostalCode
      recipientAddress
      institutionName
      institutionAddress
      institutionPhoneNumber
      totalAmount
      statements {
        ...AccidentStatementViewFields
      }
      certificates {
        ...CertificateDocumentFields
      }
    }
  }
`);

export type StatementView = AccidentStatementViewFieldsFragment;

/** 同じ分かを見分ける番号。明細書を作る前は、支払方法の期間と入外と初日で決まる */
export const monthKey = ({ statement, route, scope, periodStart }: AccidentMonth) =>
  statement ? `s${statement.id}` : `${route.id}-${scope}-${periodStart}`;

/** 作る明細書の指定。支払方法を切り替えた後の新しい版は、終わった日までにする */
export function statementInput({ route, scope, periodStart, periodEnd, statement }: AccidentMonth) {
  return {
    paymentRouteId: route.id,
    scope,
    periodStart: periodStart < route.startDate ? route.startDate : periodStart,
    periodEnd: route.endDate && periodEnd > route.endDate ? route.endDate : periodEnd,
    replacesId: statement?.id ?? null,
  };
}

export function toStatementSheet({ statement: s, amounts, header, lines }: StatementView): StatementSheetData {
  const attention = [header.recipientDepartment, header.contactPerson && `${header.contactPerson} 様`];
  return {
    scope: s.scope as StatementSheetData["scope"],
    periodStart: s.periodStart,
    periodEnd: s.periodEnd,
    actualDays: s.actualDays,
    purpose: s.purpose,
    billedAmount: Number(s.billedAmount),
    lines: lines.map((line) => ({
      code: line.categoryCode ?? "",
      name: line.name,
      remark: line.remark ?? undefined,
      column: line.statementColumn,
      points: line.points ?? undefined,
      amount: line.amount === null ? undefined : Number(line.amount),
      count: line.times,
    })),
    technicalPoints: s.technicalPoints,
    medicinePoints: s.medicinePoints,
    examinationAmount: Number(s.examinationAmount),
    amounts: {
      technical: Number(amounts.technical),
      medicine: Number(amounts.medicine),
      examination: Number(amounts.examination),
      other: Number(amounts.other),
      total: Number(amounts.total),
    },
    rates: {
      technicalPrice: Number(s.technicalUnitPrice),
      medicinePrice: Number(s.medicineUnitPrice),
      ratePercent: s.technicalRatePercent,
    },
    patient: {
      name: header.patientName,
      patientNumber: header.patientNumber,
      birthDate: header.patientBirthDate ?? undefined,
    },
    accidentDate: header.accidentDate,
    claimNumber: header.claimNumber ?? undefined,
    policyNumber: header.policyNumber ?? undefined,
    insurer: header.recipientName ?? undefined,
    attention: attention.filter(Boolean).join("　") || undefined,
    diseases: header.diseaseNames,
    institution: {
      name: header.institutionName,
      address: header.institutionAddress,
      phone: header.institutionPhoneNumber,
    },
    isHealthInsurance: s.autoLiabilityStandardId === null,
  };
}
