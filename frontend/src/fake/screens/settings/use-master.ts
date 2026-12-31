import { useFakeStore } from "@/fake/store";
import type { MasterRow } from "@/fake/types";
import type { Master } from "./master-types";

export function useMaster(master: Master) {
  const { data, update } = useFakeStore();
  const rows = data.masters[master.key] ?? master.load(data);

  function save(next: MasterRow[]) {
    update((d) => ({ masters: { ...d.masters, [master.key]: next }, ...master.apply?.(next, d) }));
  }

  return { rows, save };
}

/** マスターを変えられる権限を持っているか（UC-002） */
export function useCanEditMasters() {
  const { data } = useFakeStore();
  return data.staffMembers.some((s) => s.name === data.currentStaff && s.permissions.includes("マスター編集"));
}
