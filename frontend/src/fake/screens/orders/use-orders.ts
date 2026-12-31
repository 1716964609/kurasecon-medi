import type { FakeData } from "@/fake/data";
import { nextId, useFakeStore } from "@/fake/store";
import { expandTasks } from "@/fake/tasks";
import type { AdministrationTask, Order, OrderContent, OrderStatus } from "@/fake/types";
import { addDays } from "@/lib/format";

export type NewOrder = {
  patientId: string;
  sessionId?: string;
  hospitalizationId?: string;
  startDate?: string;
  endDate?: string;
  /** 省くと、ログインしている職員 */
  enteredBy?: string;
};

/** オーダーへの操作。S04、S09、S17 で同じものを使う */
export function useOrders() {
  const { data, update } = useFakeStore();

  const isDoctor = (name: string) => data.staffMembers.some((s) => s.name === name && s.role === "医師");

  /** 医師が入力したものは職員が受諾し、職員が入力したものは医師が承認する（BR-113） */
  function initialStatus(enteredBy: string, isUndecided: boolean): OrderStatus {
    if (isUndecided) return "準備中";
    return isDoctor(enteredBy) ? "未受諾" : "未承認";
  }

  function add(contents: { content: OrderContent; startDate?: string; endDate?: string }[], base: NewOrder) {
    update((d) => {
      let { orders, tasks, administrationEvents } = d;
      for (const { content, startDate, endDate } of contents) {
        const enteredBy = base.enteredBy ?? d.currentStaff;
        const on = startDate ?? base.startDate;
        const status = initialStatus(enteredBy, isUndecidedContent(content));
        const id = nextId(orders);
        const performedAt = content.kind === "注射" && content.values.isDone === "はい" && content.values.performedAt;
        if (performedAt) {
          // 投薬が済んでいるので、実施の記録も同時に作る（UC-037 の A2）
          const record = { orderId: id, scheduledAt: performedAt, by: d.currentStaff };
          const note = content.values.unverifiedReason;
          tasks = [
            ...tasks,
            {
              ...record,
              id: `${id}-${performedAt}`,
              patientId: base.patientId,
              status: "実施済",
              performedAt,
              isVerified: false,
              note,
            },
          ];
          administrationEvents = [
            ...administrationEvents,
            { ...record, id: nextId(administrationEvents), action: "実施", at: performedAt, note },
          ];
        }
        orders = [
          ...orders,
          {
            ...base,
            id,
            ...(performedAt && { isPerformed: true }),
            startDate: isUndecidedContent(content) ? undefined : on,
            endDate: endDate ?? base.endDate,
            enteredBy,
            status,
            history: [{ status, by: enteredBy, at: d.now }],
            ...content,
          },
        ];
      }
      return { orders, tasks, administrationEvents };
    });
  }

  function change(order: Order, values: { content: OrderContent; startDate?: string; endDate?: string }) {
    const status = initialStatus(data.currentStaff, isUndecidedContent(values.content));
    replace(
      order.id,
      (o) =>
        ({
          ...o,
          ...values.content,
          startDate: values.startDate ?? o.startDate,
          endDate: values.endDate,
          status,
          previousContent: contentOf(o),
          history: [...o.history, { status, by: data.currentStaff, at: data.now, reason: "内容の変更" }],
        }) as Order,
    );
    // 注射を直すと番号が変わり、まだ投与していない予定は作り直す（BR-121）
    update((d) => ({ tasks: d.tasks.filter((t) => t.orderId !== order.id || t.status === "実施済") }));
  }

  function replace(id: string, next: (order: Order) => Order) {
    update((d) => ({ orders: d.orders.map((o) => (o.id === id ? next(o) : o)) }));
  }

  function setStatus(ids: string[], status: OrderStatus, reason?: string) {
    update((d) => {
      const changed = d.orders.filter((o) => ids.includes(o.id));
      return {
        orders: d.orders.map((o) =>
          ids.includes(o.id)
            ? {
                ...o,
                status,
                previousContent: undefined,
                history: [...o.history, { status, by: d.currentStaff, at: d.now, reason }],
              }
            : o,
        ),
        tasks:
          status === "有効"
            ? [...d.tasks, ...changed.flatMap((o) => newTasks(d, o))]
            : status === "取消済"
              ? d.tasks.filter((t) => !ids.includes(t.orderId))
              : d.tasks,
      };
    });
  }

  /** 承認または受諾する。取消の承認なら「取消済」になる（UC-046、UC-047 の A4） */
  function approve(orders: Order[]) {
    setStatus(
      orders.filter((o) => o.status !== "取消未承認").map((o) => o.id),
      "有効",
    );
    setStatus(
      orders.filter((o) => o.status === "取消未承認").map((o) => o.id),
      "取消済",
    );
  }

  /** 医師なら「取消済」、職員なら「取消未承認」になる（UC-047） */
  function cancel(order: Order, reason: string) {
    setStatus([order.id], isDoctor(data.currentStaff) ? "取消済" : "取消未承認", reason);
  }

  /** ある日から止める（BR-117）。rpIndex を渡すと、その Rp だけを止める（UC-047 の A3） */
  function stop(order: Order, stoppedFrom: string, reason: string, rpIndex?: number) {
    if (order.kind === "処方" && rpIndex !== undefined) {
      const entry = { status: order.status, by: data.currentStaff, at: data.now };
      replace(order.id, (o) => ({
        ...o,
        rps: order.rps.map((rp, i) => (i === rpIndex ? { ...rp, stoppedFrom } : rp)),
        history: [...o.history, { ...entry, reason: `Rp ${rpIndex + 1} を中止：${reason}` }],
      }));
      return;
    }
    replace(order.id, (o) => ({
      ...o,
      stoppedFrom,
      endDate: addDays(stoppedFrom, -1),
      history: [...o.history, { status: o.status, by: data.currentStaff, at: data.now, reason: `中止：${reason}` }],
    }));
    update((d) => ({
      tasks: d.tasks.filter((t) => t.orderId !== order.id || t.status === "実施済" || t.scheduledAt < stoppedFrom),
    }));
  }

  return { add, change, replace, setStatus, approve, cancel, stop, isDoctor };
}

/** オーダーから、入力した内容だけを取り出す */
export function contentOf(order: Order): OrderContent {
  if (order.kind === "処方") {
    const { kind, dispensing, category, refillCount, rps } = order;
    return { kind, dispensing, category, refillCount, rps };
  }
  if (order.kind === "検体検査") return { kind: order.kind, tests: order.tests, isUrgent: order.isUrgent };
  return { kind: order.kind, values: order.values };
}

function isUndecidedContent(content: OrderContent) {
  return content.kind === "生体検査" && content.values.undecided === "はい";
}

/** 有効になった注射を、今日からの投与の予定に展開する（UC-037 の手順 6） */
function newTasks(data: FakeData, order: Order): AdministrationTask[] {
  const today = data.now.slice(0, 10);
  return expandTasks(order, today).filter(
    (task) => task.scheduledAt >= today && !data.tasks.some((t) => t.id === task.id),
  );
}
