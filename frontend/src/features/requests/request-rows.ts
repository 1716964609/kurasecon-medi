import { scheduledTimeOf } from "@/features/administration/administration";
import { describeMedicines, isUrgent, orderPeriod, summarizeOrder } from "@/features/orders/order-summary";
import { useOpenHints, type HintView } from "@/features/hints/hint";
import { questionOf, useOpenInquiries, type InquiryView } from "@/features/hints/inquiry";
import { parseRecord } from "@/features/records/record-content";
import { graphql } from "@/gql";
import type { PatientAlertsFragment, RequestPatientFragment, RequestsQuery } from "@/gql/graphql";
import { roleOf } from "@/guide";
import { formatDateTime, formatPeriod, formatShortDate, toLocal } from "@/lib/format";
import { useData } from "@/lib/query";
import { useMe } from "@/lib/use-me";

graphql(`
  fragment RequestPatient on Patient {
    id
    patientNumber
    name
  }
`);

graphql(`
  fragment DepartmentOrderFields on DepartmentOrderView {
    wardName
    roomName
    receivedByName
    performedByName
    patient {
      ...RequestPatient
    }
    alerts {
      ...PatientAlerts
    }
    reception {
      status
      receivedAt
      performedAt
    }
    order {
      ...OrderFields
    }
  }
`);

const REQUESTS = graphql(`
  query Requests($date: Date!) {
    orderRequests(statuses: ["未承認", "取消未承認", "未受諾", "準備中", "取消済"]) {
      wardName
      roomName
      changes
      patient {
        ...RequestPatient
      }
      alerts {
        ...PatientAlerts
      }
      request {
        ...OrderFields
      }
      previous {
        ...OrderFields
      }
    }
    confirmationRequests(status: "未確認") {
      id
      doctorId
      requestedByName
      editedAt
      scope
      currentContent
      previousContent
      diseaseName
      diseaseStartDate
      patient {
        ...RequestPatient
      }
      alerts {
        ...PatientAlerts
      }
    }
    laboratory: departmentOrders(department: "検査", date: $date) {
      ...DepartmentOrderFields
    }
    radiology: departmentOrders(department: "放射", date: $date) {
      ...DepartmentOrderFields
    }
    accidentCertificatesToConfirm {
      patient {
        ...RequestPatient
      }
      accident {
        id
        accidentDate
      }
      certificate {
        certificate {
          id
          doctorId
          periodStart
          periodEnd
          course
        }
      }
    }
    scheduledTasks(from: $date) {
      status
      performerName
      wardName
      roomName
      patient {
        ...RequestPatient
      }
      alerts {
        ...PatientAlerts
      }
      order {
        doctorId
      }
      task {
        ...TaskFields
      }
      rp {
        ...RpFields
      }
    }
  }
`);

/** 左の表示メニュー。受けて実施するものと、書いたものを確かめるものに分ける */
export const VIEW_GROUPS = {
  オーダー: ["受諾待ち", "日付未定", "検査と照射", "注射ラベル", "取消の確認"],
  確認: ["承認待ち", "診断書の確定", "算定の確認"],
} as const;
export type View = (typeof VIEW_GROUPS)[keyof typeof VIEW_GROUPS][number];

export const CONFIRMED_KINDS = ["診療録", "傷病名"] as const;
export const OUTPATIENT = "外来";

type Confirmation = RequestsQuery["confirmationRequests"][number];

/** 種類の違う依頼を、一つの一覧に並べるための形 */
export type RequestRow = {
  id: string;
  view: View;
  patient: RequestPatientFragment;
  alerts: PatientAlertsFragment;
  doctorId: number;
  /** 病棟の名前か「外来」。傷病名では「入院」のこともある */
  place: string | null;
  roomName: string | null;
  kind: string;
  text: string;
  date: string | null;
  status: string;
  /** 一覧の一番上に出す */
  isUrgent?: boolean;
} & (
  | { type: "オーダー"; request: RequestsQuery["orderRequests"][number] }
  | { type: "部門"; order: RequestsQuery["laboratory"][number] }
  | { type: "投与"; task: RequestsQuery["scheduledTasks"][number] }
  | { type: "診療録"; confirmation: Confirmation; content: string }
  | { type: "傷病名"; confirmation: Confirmation }
  | { type: "診断書"; accidentId: number; course: string }
  | { type: "手がかり"; hint: HintView }
  | { type: "医師への確認"; inquiry: InquiryView }
);

const VIEW_OF_STATUS: Record<string, View> = {
  未承認: "承認待ち",
  取消未承認: "承認待ち",
  未受諾: "受諾待ち",
  準備中: "日付未定",
  取消済: "取消の確認",
};

/** 未処理の依頼。date は、検査と照射、注射ラベルを見る日。算定ナビは、使い始めた医療機関だけで読む */
export function useRequestRows(date: string, { usesHints, isDoctor }: { usesHints: boolean; isDoctor: boolean }) {
  const { data, ...query } = useData(REQUESTS, { date }, { pollSeconds: 30 });
  const role = roleOf(useMe()?.staff.occupation);
  // 医師には答えを待っているものを、医事課には返事があったものを出す（UC-092）。ほかの職種には、することがない
  const inquiryStatus = isDoctor ? "返事待ち" : role === "医療事務" || role === "システム管理者" ? "返事あり" : null;
  const hints = useOpenHints(usesHints).data?.openCalculationHints ?? [];
  const inquiries = useOpenInquiries(usesHints).data?.calculationInquiries ?? [];
  const rows = data && [
    ...data.orderRequests.map(toOrderRow),
    ...data.confirmationRequests.flatMap(toConfirmationRow),
    ...[...data.laboratory, ...data.radiology].map(toDepartmentRow),
    ...data.scheduledTasks.flatMap(toTaskRow),
    ...data.accidentCertificatesToConfirm.map(toCertificateRow),
    ...hints.map(toHintRow),
    ...inquiries.filter(({ inquiry }) => inquiry.status === inquiryStatus).map(toInquiryRow),
  ];
  return { ...query, data: rows };
}

const placeOf = ({ wardName, roomName }: { wardName: string | null; roomName: string | null }) => ({
  place: wardName ?? OUTPATIENT,
  roomName,
});

function toOrderRow(request: RequestsQuery["orderRequests"][number]): RequestRow {
  const { patient, alerts, request: view } = request;
  const { order } = view;
  return {
    type: "オーダー",
    id: `order-${order.id}`,
    view: VIEW_OF_STATUS[order.status],
    patient,
    alerts,
    doctorId: order.doctorId,
    ...placeOf(request),
    kind: order.kind,
    text: summarizeOrder(view),
    date: orderPeriod(view),
    status: order.status,
    isUrgent: isUrgent(view.content),
    request,
  };
}

function toDepartmentRow(department: RequestsQuery["laboratory"][number]): RequestRow {
  const { patient, alerts, order: view, reception } = department;
  const { order } = view;
  return {
    type: "部門",
    id: `department-${order.id}`,
    view: "検査と照射",
    patient,
    alerts,
    doctorId: order.doctorId,
    ...placeOf(department),
    kind: order.kind,
    text: summarizeOrder(view),
    date: orderPeriod(view),
    // 承認や受諾が済んでいないものは、まだ受け付けられない
    status: order.status === "有効" ? (reception?.status ?? "受付前") : order.status,
    isUrgent: isUrgent(view.content),
    order: department,
  };
}

/** 職員が下書きした、自賠責の診断書。確定するのは、書く医師だけ（UC-083 の手順 1） */
function toCertificateRow({
  patient,
  accident,
  certificate: { certificate },
}: RequestsQuery["accidentCertificatesToConfirm"][number]): RequestRow {
  return {
    type: "診断書",
    id: `certificate-${certificate.id}`,
    view: "診断書の確定",
    patient,
    alerts: NO_ALERTS,
    doctorId: certificate.doctorId,
    place: null,
    roomName: null,
    kind: "診断書",
    text: `${formatShortDate(accident.accidentDate)} の交通事故`,
    date: formatPeriod(certificate.periodStart, certificate.periodEnd),
    status: "下書き",
    accidentId: accident.id,
    course: certificate.course,
  };
}

const NO_ALERTS = { allergyNames: [], hasInfection: false };

/** 自分の職種が書くべき、入院の記録の不足（UC-091） */
function toHintRow(view: HintView): RequestRow {
  const { hint, patient, itemName } = view;
  return {
    type: "手がかり",
    id: `hint-${hint.id}`,
    view: "算定の確認",
    patient,
    alerts: NO_ALERTS,
    doctorId: 0,
    place: hint.hospitalizationId === null ? OUTPATIENT : "入院",
    roomName: null,
    kind: "手がかり",
    text: [itemName, hint.message].filter(Boolean).join("　"),
    date: hint.lastServiceDate
      ? formatPeriod(hint.serviceDate, hint.lastServiceDate)
      : formatShortDate(hint.serviceDate),
    status: hint.status,
    hint: view,
  };
}

function toInquiryRow(view: InquiryView): RequestRow {
  const { inquiry, patient, hospitalizationId, overdueDays } = view;
  return {
    type: "医師への確認",
    id: `inquiry-${inquiry.id}`,
    view: "算定の確認",
    patient,
    alerts: NO_ALERTS,
    doctorId: inquiry.doctorId,
    place: hospitalizationId === null ? OUTPATIENT : "入院",
    roomName: null,
    kind: "確認",
    text: `${inquiry.subject}　${questionOf(inquiry)}`,
    date: overdueDays > 0 ? `期限を ${overdueDays} 日過ぎています` : `${formatShortDate(inquiry.dueOn)} まで`,
    status: inquiry.status,
    inquiry: view,
  };
}

/** まだ投与していないものだけに、ラベルが要る */
function toTaskRow(task: RequestsQuery["scheduledTasks"][number]): RequestRow[] {
  if (!task.rp || (task.status !== "未投与" && task.status !== "予定日超過")) return [];
  return [
    {
      type: "投与",
      id: `task-${task.task.id}`,
      view: "注射ラベル",
      patient: task.patient,
      alerts: task.alerts,
      doctorId: task.order.doctorId,
      ...placeOf(task),
      kind: "注射",
      text: describeMedicines(task.rp),
      date: `${formatShortDate(task.task.scheduledDate)} ${scheduledTimeOf(task.task)}`,
      status: task.status,
      task,
    },
  ];
}

function toConfirmationRow(confirmation: Confirmation): RequestRow[] {
  const { patient, alerts, doctorId, editedAt, scope, currentContent, diseaseName, diseaseStartDate } = confirmation;
  const common = {
    id: `confirmation-${confirmation.id}`,
    view: "承認待ち",
    patient,
    alerts,
    doctorId,
    place: scope,
    roomName: null,
    date: editedAt && `${formatDateTime(toLocal(editedAt))} に入力`,
    status: "未承認",
    confirmation,
  } as const;
  if (currentContent !== null) {
    const text = parseRecord(currentContent).text.replaceAll("\n", " ").slice(0, 40);
    return [{ ...common, type: "診療録", kind: "診療録", text, content: currentContent }];
  }
  // 内容がどちらも空なら、変更がもう破棄されている（BR-275）
  if (diseaseName === null) return [];
  const from = diseaseStartDate ? `　${formatShortDate(diseaseStartDate)} から` : "";
  return [{ ...common, type: "傷病名", kind: "傷病名", text: `${diseaseName}${from}` }];
}
