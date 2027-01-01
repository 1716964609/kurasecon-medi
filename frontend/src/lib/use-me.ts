import { graphql } from "@/gql";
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

/** ログイン中の本人。読み終わるまでは空 */
export const useMe = () => useData(ME, {}).data?.home;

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
