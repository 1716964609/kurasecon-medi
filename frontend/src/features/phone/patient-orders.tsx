"use client";

import { Loaded } from "@/components/loaded";
import { OrderCard } from "@/features/orders/order-card";
import { usePatientOrders } from "@/features/orders/patient-orders";
import { EmptyCard } from "./phone-page";
import type { ChartPartProps } from "./patient-screen";

/** いま続いているオーダー。出すことと直すことは、パソコンで行う */
export function PatientOrders({ patient }: ChartPartProps) {
  const query = usePatientOrders(patient.id);
  return (
    <Loaded query={query}>
      {({ active }) => (
        <>
          {active.length === 0 && <EmptyCard>続いているオーダーはありません。</EmptyCard>}
          {active.map((view) => (
            <div key={view.order.id} className="paper rounded-xl px-1 py-0.5 shadow-raised">
              <OrderCard view={view} showsPeriod />
            </div>
          ))}
          <p className="px-1 text-xs text-muted-foreground">オーダーを出すときは、パソコンを使ってください。</p>
        </>
      )}
    </Loaded>
  );
}
