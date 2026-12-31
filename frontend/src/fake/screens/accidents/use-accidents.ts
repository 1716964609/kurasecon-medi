import type {
  Accident,
  AccidentCertificate,
  AccidentInsurer,
  AutoInsurer,
  DisabilityCertificate,
  DisclosureConsent,
  InsurerContact,
  InsurerPayment,
  PaymentRoute,
  Statement,
} from "@/features/accidents/types";
import type { FakeData } from "@/fake/data";
import { nextId, useFakeStore } from "@/fake/store";
import { addDays, formatShortDate } from "@/lib/format";
import { paidAmount } from "@/fake/screens/billing/amounts";
import { combinationNameOf, routeOn } from "./combination";
import { buildStatement, dueDateOf, paidOf, type StatementDraft } from "./statements";

const add = <Row extends { id: string }>(rows: Row[], values: Omit<Row, "id">): Row[] => [
  ...rows,
  { ...values, id: nextId(rows) } as Row,
];
const change = <Row extends { id: string }>(rows: Row[], id: string, values: Partial<Row>) =>
  rows.map((row) => (row.id === id ? { ...row, ...values } : row));

/** 事故、支払方法、文書、入金への操作。S40～S42 で同じものを使う */
export function useAccidents() {
  const { data, update } = useFakeStore();
  const today = data.now.slice(0, 10);
  const isDoctor = data.staffMembers.some((s) => s.name === data.currentStaff && s.role === "医師");

  /** 登録すると、支払方法は「確認中」か「労災」から始まる（UC-080） */
  function addAccident(values: Omit<Accident, "id" | "status">) {
    const id = nextId(data.accidents);
    const isWork = values.workRelation === "仕事中" || values.workRelation === "通勤中";
    update((d) => ({
      accidents: [...d.accidents, { ...values, id, status: "治療中" }],
      paymentRoutes: add(d.paymentRoutes, {
        accidentId: id,
        method: isWork ? "労災" : "確認中",
        startDate: values.firstVisitOn,
      }),
    }));
    return id;
  }
  const editAccident = (id: string, values: Partial<Accident>) =>
    update((d) => ({ accidents: change(d.accidents, id, values) }));

  function addInsurer(values: Omit<AccidentInsurer, "id">) {
    update((d) => ({ accidentInsurers: add(d.accidentInsurers, values) }));
  }
  const editInsurer = (id: string, values: Partial<AccidentInsurer>) =>
    update((d) => ({ accidentInsurers: change(d.accidentInsurers, id, values) }));
  function addAutoInsurer(values: Omit<AutoInsurer, "id">) {
    const id = nextId(data.autoInsurers);
    update((d) => ({ autoInsurers: [...d.autoInsurers, { ...values, id }] }));
    return id;
  }

  const addConsent = (values: Omit<DisclosureConsent, "id" | "explainedBy">) =>
    update((d) => ({ disclosureConsents: add(d.disclosureConsents, { ...values, explainedBy: d.currentStaff }) }));
  const revokeConsent = (id: string) =>
    update((d) => ({ disclosureConsents: change(d.disclosureConsents, id, { revokedOn: today }) }));

  const addContact = (values: Omit<InsurerContact, "id" | "by">) =>
    update((d) => ({ insurerContacts: add(d.insurerContacts, { ...values, by: d.currentStaff }) }));

  /**
   * 支払方法を決める、または切り替える（UC-081、UC-087、UC-088）。
   * 前の支払方法を前日で終え、その日から後の会計を新しい保険組合せに移す（BR-355）
   */
  function setRoute(
    accident: Accident,
    values: Omit<PaymentRoute, "id" | "accidentId">,
    end: Pick<PaymentRoute, "endReason" | "endNote">,
  ) {
    const patient = data.patients.find((p) => p.id === accident.patientId)!;
    const current = routeOn(data, accident.id, values.startDate);
    const next: PaymentRoute = { ...values, id: nextId(data.paymentRoutes), accidentId: accident.id };
    const isReplaced = current?.startDate === values.startDate;
    const from = current && combinationNameOf(patient, accident, current);
    const to = combinationNameOf(patient, accident, next);
    const isMoved = (sessionId: string) => {
      const session = data.sessions.find((s) => s.id === sessionId);
      return session?.patientId === patient.id && session.scheduledAt.slice(0, 10) >= values.startDate;
    };
    const isThirdParty = values.method === "健康保険";
    const month = values.startDate.slice(0, 7);
    update((d) => ({
      paymentRoutes: [
        ...d.paymentRoutes
          .filter((r) => !(isReplaced && r.id === current.id))
          .map((r) => (r.id === current?.id ? { ...r, ...end, endDate: addDays(values.startDate, -1) } : r)),
        next,
      ],
      ...(from !== to && {
        accountings: d.accountings.map((a) =>
          isMoved(a.sessionId) && a.units.some((unit) => unit.insurance === from)
            ? {
                ...a,
                units: a.units.map((unit) => (unit.insurance === from ? { ...unit, insurance: to } : unit)),
                status: a.status === "確定" ? "要再確定" : a.status,
                revisions: [
                  ...a.revisions,
                  { at: d.now, by: d.currentStaff, trigger: "事故の支払方法の切り替え", difference: 0 },
                ],
              }
            : a,
        ),
        invoices: d.invoices.map((i) =>
          i.sessionId && isMoved(i.sessionId) && hasInsurance(d, i.sessionId, from)
            ? { ...i, status: "請求後変更" }
            : i,
        ),
      }),
      // 特記事項は、事故日と関係なく月の 1 日から付ける（BR-350）
      ...(isThirdParty && {
        claimNotes: add(d.claimNotes, {
          patientId: patient.id,
          kind: "特記事項",
          scope: "外来",
          content: "10 第三",
          startMonth: month,
        }),
      }),
    }));
  }

  /** 後から傷病届が出たとき（UC-087 の A3） */
  const fileIllnessReport = (routeId: string, illnessReportOn: string) =>
    update((d) => ({
      paymentRoutes: change(d.paymentRoutes, routeId, { illnessReport: "提出済", illnessReportOn }),
    }));

  function saveCertificate(values: Omit<AccidentCertificate, "id" | "version">, before?: AccidentCertificate) {
    update((d) => {
      // 確定したものは変えずに、新しい版を作る（BR-333）
      if (before && before.status === "下書き")
        return { accidentCertificates: change(d.accidentCertificates, before.id, values) };
      return {
        accidentCertificates: add(
          before && values.status === "確定"
            ? change(d.accidentCertificates, before.id, { status: "差し替え済" })
            : d.accidentCertificates,
          { ...values, version: (before?.version ?? 0) + 1 },
        ),
      };
    });
  }

  function saveDisabilityCertificate(
    values: Omit<DisabilityCertificate, "id" | "version">,
    before?: DisabilityCertificate,
  ) {
    update((d) => {
      if (before && before.status === "下書き")
        return { disabilityCertificates: change(d.disabilityCertificates, before.id, values) };
      return {
        disabilityCertificates: add(
          before && values.status === "確定"
            ? change(d.disabilityCertificates, before.id, { status: "差し替え済" })
            : d.disabilityCertificates,
          { ...values, version: (before?.version ?? 0) + 1 },
        ),
      };
    });
  }
  const handDisabilityCertificate = (id: string, handedTo: DisabilityCertificate["handedTo"], handedOn: string) =>
    update((d) => ({ disabilityCertificates: change(d.disabilityCertificates, id, { handedTo, handedOn }) }));

  /** 治療の終わり。決めるのは医師だけ（BR-359） */
  function endTreatment(
    accident: Accident,
    values: { status: Exclude<Accident["status"], "治療中">; endedOn: string; endChangedReason?: string },
  ) {
    update((d) => ({
      accidents: change(d.accidents, accident.id, { ...values, endedBy: d.currentStaff }),
      paymentRoutes: d.paymentRoutes.map((r) =>
        r.accidentId === accident.id && (!r.endDate || r.endReason === "治療が終わった")
          ? { ...r, endDate: values.endedOn, endReason: "治療が終わった" }
          : r,
      ),
      // 症状固定は病名の転帰にない言葉なので、病名は医師が別に直す
      diseases: d.diseases.map((disease) =>
        disease.accidentId === accident.id && !disease.outcome && values.status !== "症状固定"
          ? { ...disease, outcome: values.status, endDate: values.endedOn }
          : disease,
      ),
    }));
  }

  /** 明細書を確定する。before を渡すと、その版を取り消して置き換える（BR-339） */
  function confirmStatement(draft: StatementDraft, before?: Statement, mandatedTo?: string) {
    const id = nextId(data.statements);
    update((d) => ({
      statements: [
        ...(before ? change(d.statements, before.id, { status: "取消済" }) : d.statements),
        { ...buildStatement(d, draft, mandatedTo), id, version: (before?.version ?? 0) + 1, status: "確定" },
      ],
    }));
    return id;
  }
  function confirmStatements(drafts: StatementDraft[]) {
    update((d) => ({
      statements: drafts.reduce<Statement[]>(
        (rows, draft) => add(rows, { ...buildStatement(d, draft), version: 1, status: "確定" }),
        d.statements,
      ),
    }));
  }

  function sendStatement(statement: Statement, sentOn: string) {
    const isForPatient = statement.purpose === "患者に交付";
    update((d) => ({
      statements: change(d.statements, statement.id, {
        sentOn,
        status: isForPatient ? "交付済" : "送付済",
        dueOn: isForPatient || statement.billedAmount === 0 ? undefined : dueDateOf(sentOn),
      }),
    }));
  }
  const setDueDate = (id: string, dueOn: string) =>
    update((d) => ({ statements: change(d.statements, id, { dueOn }) }));

  /** 入金の割り当てに合わせて、明細書の状態を決め直す */
  const withStatuses = (d: FakeData, insurerPayments: InsurerPayment[], ids: string[]): Partial<FakeData> => ({
    insurerPayments,
    statements: d.statements.map((s) => {
      if (!ids.includes(s.id)) return s;
      const paid = paidOf({ ...d, insurerPayments }, s.id);
      return { ...s, status: paid <= 0 ? "送付済" : paid < s.billedAmount ? "一部入金" : "入金済" };
    }),
  });
  function addPayment(values: Omit<InsurerPayment, "id" | "by">) {
    update((d) =>
      withStatuses(
        d,
        add(d.insurerPayments, { ...values, by: d.currentStaff }),
        values.allocations.map((a) => a.statementId),
      ),
    );
  }
  /** 取り消した入金は消さずに残す（UC-085 の A4） */
  function cancelPayment(payment: InsurerPayment) {
    const ids = payment.allocations.map((a) => a.statementId);
    update((d) => {
      const { insurerPayments, statements } = withStatuses(
        d,
        change(d.insurerPayments, payment.id, { isCanceled: true }),
        ids,
      );
      return {
        insurerPayments,
        // 差額も決め直しになるので、患者への差額の請求も取り消す
        statements: statements?.map((s) =>
          ids.includes(s.id) ? { ...s, shortfallHandling: undefined, shortfallReason: undefined } : s,
        ),
        invoices: d.invoices.filter((i) => !i.statementId || !ids.includes(i.statementId)),
      };
    });
  }
  /** 患者が差額を払った後は、先にその領収を取り消す */
  const isShortfallPaid = (payment: InsurerPayment) =>
    data.invoices.some(
      (i) =>
        payment.allocations.some((a) => a.statementId === i.statementId) &&
        (i.settlementId !== undefined || paidAmount(i) > 0),
    );

  /** 差額の扱い（BR-341）。患者に請求するときは、差額だけの請求を作る */
  function settleShortfall(
    statement: Statement,
    { handling, reason }: { handling: NonNullable<Statement["shortfallHandling"]>; reason: string },
  ) {
    const accident = data.accidents.find((a) => a.id === statement.accidentId)!;
    const rest = statement.billedAmount - paidOf(data, statement.id);
    update((d) => ({
      statements: change(d.statements, statement.id, {
        shortfallHandling: handling,
        shortfallReason: reason,
        ...(handling !== "再請求する" && { status: "入金済" as const }),
      }),
      ...(handling === "患者に請求する" && {
        invoices: add(d.invoices, {
          patientId: accident.patientId,
          statementId: statement.id,
          scope: statement.scope,
          label: `${formatShortDate(statement.periodStart)}～ 事故の差額`,
          billedOn: today,
          totalPoints: 0,
          insuredAmount: rest,
          mealAmount: 0,
          uninsuredAmount: 0,
          specialCharges: [],
          discount: 0,
          status: "確定済" as const,
          isClosed: false,
          payments: [],
        }),
      }),
    }));
  }

  return {
    today,
    isDoctor,
    addAccident,
    editAccident,
    addInsurer,
    editInsurer,
    addAutoInsurer,
    addConsent,
    revokeConsent,
    addContact,
    setRoute,
    fileIllnessReport,
    saveCertificate,
    saveDisabilityCertificate,
    handDisabilityCertificate,
    endTreatment,
    confirmStatement,
    confirmStatements,
    sendStatement,
    setDueDate,
    addPayment,
    cancelPayment,
    isShortfallPaid,
    settleShortfall,
  };
}

const hasInsurance = (data: FakeData, sessionId: string, insurance: string | undefined) =>
  data.accountings.some((a) => a.sessionId === sessionId && a.units.some((unit) => unit.insurance === insurance));
