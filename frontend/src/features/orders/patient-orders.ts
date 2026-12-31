import { graphql } from "@/gql";
import { usePages } from "@/lib/query";
import type { OrderKind } from "./order-view";

const PATIENT_ORDERS = graphql(`
  query PatientOrders($patientId: Long!, $kind: OrderKind, $after: Long) {
    patientOrders(patientId: $patientId, kind: $kind, includesCancelled: true, after: $after) {
      hasMoreEnded
      activeOrders {
        ...OrderFields
      }
      endedOrders {
        ...OrderFields
      }
    }
  }
`);

/** 患者の、外来と入院のオーダー（BR-271）。取り消したものは、終わったものに入る */
export function usePatientOrders(patientId: number, kind?: OrderKind) {
  const { data, ...query } = usePages(PATIENT_ORDERS, { patientId, kind }, ({ patientOrders }) =>
    patientOrders.hasMoreEnded ? { after: patientOrders.endedOrders.at(-1)?.order.id } : undefined,
  );
  return {
    ...query,
    data: data && {
      active: data.flatMap(({ patientOrders }) => patientOrders.activeOrders),
      ended: data.flatMap(({ patientOrders }) => patientOrders.endedOrders),
    },
  };
}
