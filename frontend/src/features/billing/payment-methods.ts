import type { Choice } from "@/components/form";
import { graphql } from "@/gql";
import { useData } from "@/lib/query";

const PAYMENT_METHODS = graphql(`
  query PaymentMethods {
    paymentMethods {
      id
      name
    }
  }
`);

/** 今日使える支払方法 */
export function usePaymentMethods(): Choice[] {
  const { data } = useData(PAYMENT_METHODS, {});
  return (data?.paymentMethods ?? []).map(({ id, name }) => ({ value: String(id), label: name }));
}
