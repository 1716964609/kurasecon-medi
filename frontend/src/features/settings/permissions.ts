import type { MeQuery } from "@/gql/graphql";
import { useMe } from "@/lib/use-me";

type Permission = MeQuery["home"]["permissions"][number];

/** この権限を持っているか（UC-002）。読み終わるまでは、持っているものとして扱い、知らせをちらつかせない */
export const useCan = (permission: Permission) => useMe()?.permissions.includes(permission) ?? true;
