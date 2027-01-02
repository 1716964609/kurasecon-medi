import { graphql } from "@/gql";
import { useSyncExternalStore } from "react";
import { useData } from "./query";

const ME = graphql(`
  query Me {
    home {
      permissions
      medicalInstitution {
        name
        hintStartedOn
      }
      staff {
        id
        name
        role
        occupation
        hpkiVerifiedAt
      }
    }
  }
`);

const subscribeNothing = () => () => undefined;
/** サーバーで作った HTML を引き継いでいる間は false */
const useIsHydrated = () =>
  useSyncExternalStore(
    subscribeNothing,
    () => true,
    () => false,
  );

/**
 * ログイン中の本人。読み終わるまでは空。主メニューが先に読み終わっていても、引き継いでいる間は空にして、
 * サーバーで作った HTML と食い違わないようにする
 */
export function useMe() {
  const { data } = useData(ME, {});
  return useIsHydrated() ? data?.home : undefined;
}

const STAFF_NAMES = graphql(`
  query StaffNames {
    staffMembers {
      staff {
        id
        name
      }
    }
  }
`);

/** 職員の番号から名前を引く */
export function useStaffName() {
  const { data } = useData(STAFF_NAMES, {});
  const names = new Map(data?.staffMembers.map(({ staff }) => [staff.id, staff.name]));
  return (id: number | null) => (id === null ? "―" : (names.get(id) ?? "―"));
}
