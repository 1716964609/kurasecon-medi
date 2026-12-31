import type { Choice } from "@/components/form";
import { graphql } from "@/gql";
import { useData } from "./query";

// どの画面でも選ぶ、職員、病棟、来院目的

const DOCTORS = graphql(`
  query Doctors {
    staffMembers {
      staff {
        id
        name
        role
        joinedOn
        retiredOn
      }
    }
  }
`);

const WARDS = graphql(`
  query Wards {
    hospitalSettings {
      wards {
        ward {
          id
          name
          validTo
          isDpc
        }
        rooms {
          id
          name
          bedCount
          validTo
        }
      }
    }
  }
`);

const VISIT_PURPOSES = graphql(`
  query VisitPurposes($on: Date) {
    visitPurposes(on: $on) {
      id
      name
    }
  }
`);

const toChoice = ({ id, name }: { id: number; name: string }): Choice => ({ value: String(id), label: name });

/** その日に在籍している医師 */
export function useDoctors(on: string): Choice[] {
  const { data } = useData(DOCTORS, {});
  return (data?.staffMembers ?? [])
    .map(({ staff }) => staff)
    .filter((s) => s.role === "医師" && (!s.joinedOn || s.joinedOn <= on) && (!s.retiredOn || s.retiredOn >= on))
    .map(toChoice);
}

/** 使い終わったものも含む、すべての病棟と病室。番号から名前を引くときに使う */
export const useAllWards = () => useData(WARDS, {}).data?.hospitalSettings.wards ?? [];

/** DPC の対象病棟か。設定を変えた病棟は新しい 1 件になり、入院は古い番号のままなので、名前で探す */
export const useIsDpcWard = (name: string | undefined) =>
  useAllWards().some(({ ward }) => ward.isDpc && ward.name === name);

/** その日に使っている病棟 */
export function useWards(on: string): Choice[] {
  return useAllWards()
    .map(({ ward }) => ward)
    .filter((ward) => !ward.validTo || ward.validTo >= on)
    .map(toChoice);
}

/** その日に選べる来院目的 */
export function useVisitPurposes(on: string): Choice[] {
  const { data } = useData(VISIT_PURPOSES, { on });
  return (data?.visitPurposes ?? []).map(toChoice);
}

const DEPARTMENTS = graphql(`
  query Departments($on: Date) {
    departments(on: $on) {
      id
      name
    }
  }
`);

/** その日に使っている診療科 */
export function useDepartments(on: string): Choice[] {
  const { data } = useData(DEPARTMENTS, { on });
  return (data?.departments ?? []).map(toChoice);
}
