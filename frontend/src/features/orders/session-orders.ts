import { graphql } from "@/gql";
import { useData } from "@/lib/query";

const SESSION_ORDERS = graphql(`
  query SessionOrders($sessionId: Long!) {
    orders(sessionId: $sessionId) {
      ...OrderFields
    }
  }
`);

/** 一つの受付で出したオーダー。取り消したものは含まない */
export const useSessionOrders = (sessionId: number | null, options?: { pollSeconds: number }) =>
  useData(SESSION_ORDERS, { sessionId: sessionId ?? 0 }, { enabled: sessionId !== null, ...options });
