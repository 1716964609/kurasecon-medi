import { graphql } from "@/gql";
import { useData } from "@/lib/query";

// 算定ルールなどは、国のマスターの番号だけを持つ。一覧に出す番号をまとめて渡し、コードと名称を読む

const PROCEDURES = graphql(`
  query ProcedureNames($ids: [Long!]!) {
    medicalProcedures(ids: $ids) {
      id
      code
      name
    }
  }
`);

const MEDICINES = graphql(`
  query MedicineNames($ids: [Long!]!) {
    medicines(ids: $ids) {
      id
      code
      name
    }
  }
`);

const COMMENTS = graphql(`
  query CommentNames($ids: [Long!]!) {
    comments(ids: $ids) {
      id
      code
      name: text
    }
  }
`);

type Ids = (number | null)[];
const needed = (ids: Ids) => [...new Set(ids.filter((id) => id !== null))].sort((a, b) => a - b);

export const useProcedureNames = (ids: Ids) => {
  const variables = { ids: needed(ids) };
  return lookup(useData(PROCEDURES, variables, { enabled: variables.ids.length > 0 }).data?.medicalProcedures);
};

export const useMedicineNames = (ids: Ids) => {
  const variables = { ids: needed(ids) };
  return lookup(useData(MEDICINES, variables, { enabled: variables.ids.length > 0 }).data?.medicines);
};

export const useCommentNames = (ids: Ids) => {
  const variables = { ids: needed(ids) };
  return lookup(useData(COMMENTS, variables, { enabled: variables.ids.length > 0 }).data?.comments);
};

/** 届くまでは、名称もコードも空にする */
function lookup(rows: { id: number; code: string; name: string }[] | undefined) {
  const found = new Map(rows?.map((row) => [row.id, row]));
  return {
    nameOf: (id: number | null) => (id === null ? "―" : (found.get(id)?.name ?? "")),
    codeOf: (id: number | null) => (id === null ? "" : (found.get(id)?.code ?? "")),
    nameOfCode: (code: string) => rows?.find((row) => row.code === code)?.name,
  };
}
