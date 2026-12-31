import { SEPARATOR } from "@/components/form-dialog";
import { addDays } from "@/lib/format";
import type { AdministrationTask, Order } from "./types";

/** 終了日のない注射を、どこまで先に展開するか */
const DAYS_AHEAD = 7;

/** 注射を、1 回ごとの投与の予定に展開する（UC-037 の手順 6、A1） */
export function expandTasks(order: Order, today: string): AdministrationTask[] {
  if (order.kind !== "注射" || !order.startDate) return [];
  const step = Number(order.values.interval || 0) + 1;
  const last = order.endDate ?? addDays(today > order.startDate ? today : order.startDate, DAYS_AHEAD);
  const tasks: AdministrationTask[] = [];
  for (let date = order.startDate; date <= last; date = addDays(date, step)) {
    for (const time of order.values.times.split(SEPARATOR)) {
      const scheduledAt = `${date}T${time.padStart(5, "0")}`;
      tasks.push({
        id: `${order.id}-${scheduledAt}`,
        orderId: order.id,
        patientId: order.patientId,
        scheduledAt,
        status: "未投与",
      });
    }
  }
  return tasks;
}
