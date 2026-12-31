import { createCalendar } from "@/fake/cost-calendar";
import { nextId, useFakeStore } from "@/fake/store";
import type { Hospitalization, Move, OutsideVisit } from "@/fake/types";

/** 入院、移動、退院への操作（UC-023～026） */
export function useStays() {
  const { data, update } = useFakeStore();

  function change(id: string, next: (stay: Hospitalization) => Hospitalization) {
    update((d) => ({ hospitalizations: d.hospitalizations.map((h) => (h.id === id ? next(h) : h)) }));
  }

  function add(values: Omit<Hospitalization, "id" | "status" | "moves" | "outsideVisits">) {
    const id = nextId(data.hospitalizations);
    update((d) => ({
      hospitalizations: [...d.hospitalizations, { ...values, id, status: "入院予定", moves: [], outsideVisits: [] }],
    }));
    return id;
  }

  /** 到着したら「入院中」にし、その月のコストカレンダーを作る（UC-023 の手順 6） */
  function admit(stay: Hospitalization) {
    const today = data.now.slice(0, 10);
    // 予定より早く着いたときは、着いた日を入院日にする
    const admittedOn = stay.admittedOn! < today ? stay.admittedOn! : today;
    const countedFrom = stay.countedFrom! < admittedOn ? stay.countedFrom! : admittedOn;
    const admitted: Hospitalization = { ...stay, status: "入院中", admittedOn, countedFrom };
    change(stay.id, () => admitted);
    update((d) => ({
      costCalendars: [
        ...d.costCalendars,
        createCalendar(admitted, admittedOn.slice(0, 7), today, { orders: d.orders, masters: d }),
      ],
    }));
  }

  function remove(id: string) {
    update((d) => ({ hospitalizations: d.hospitalizations.filter((h) => h.id !== id) }));
  }

  function addMove(stay: Hospitalization, move: Omit<Move, "id" | "isCompleted">) {
    change(stay.id, (h) => ({ ...h, moves: [...h.moves, { ...move, id: nextId(h.moves), isCompleted: false }] }));
  }

  /** 完了して初めて、居場所と担当が変わる（BR-053） */
  function completeMove(stay: Hospitalization, move: Move) {
    const from = { roomId: stay.roomId, bed: stay.bed, department: stay.department };
    const today = data.now.slice(0, 10);
    // 予定より早く移ったときは、移った日を残す
    const on = move.on < today ? move.on : today;
    change(stay.id, (h) => ({
      ...h,
      roomId: move.roomId ?? h.roomId,
      bed: move.bed ?? h.bed,
      department: move.department ?? h.department,
      doctor: move.doctor ?? h.doctor,
      moves: h.moves.map((m) => (m.id === move.id ? { ...m, on, from, isCompleted: true } : m)),
    }));
  }

  function removeMove(stay: Hospitalization, move: Move) {
    change(stay.id, (h) => ({ ...h, moves: h.moves.filter((m) => m.id !== move.id) }));
  }

  /** 退院を完了すると、食事のオーダーをその日の夕食で止める（BR-054） */
  function discharge(stay: Hospitalization, dischargedOn: string, dischargedTo: string) {
    change(stay.id, (h) => ({ ...h, status: "退院済", dischargedOn, dischargedTo }));
    update((d) => ({
      orders: d.orders.map((o) =>
        o.hospitalizationId === stay.id && o.kind === "食事"
          ? { ...o, endDate: dischargedOn, values: { ...o.values, endMeal: "夕" } }
          : o,
      ),
    }));
  }

  /** 退院を取り消すと、食事の終わりは未設定に戻る（BR-108） */
  function cancelDischarge(stay: Hospitalization) {
    change(stay.id, (h) => ({ ...h, status: "入院中", dischargedOn: undefined, dischargedTo: undefined }));
    update((d) => ({
      orders: d.orders.map((o) =>
        o.hospitalizationId === stay.id && o.kind === "食事"
          ? { ...o, endDate: undefined, values: { ...o.values, endMeal: "" } }
          : o,
      ),
    }));
  }

  function addOutsideVisit(stay: Hospitalization, visit: Omit<OutsideVisit, "id">) {
    change(stay.id, (h) => ({ ...h, outsideVisits: [...h.outsideVisits, { ...visit, id: nextId(h.outsideVisits) }] }));
  }

  return { change, add, admit, remove, addMove, completeMove, removeMove, discharge, cancelDischarge, addOutsideVisit };
}
