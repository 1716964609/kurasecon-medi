import type { Metadata } from "next";
import { Suspense } from "react";
import { Connected } from "@/bff/connected";
import { OrdersScreen as SampleOrdersScreen } from "@/fake/screens/orders/orders-screen";
import { OrdersScreen } from "@/features/orders/orders-screen";

export const metadata: Metadata = { title: "オーダー" };

/** S09 オーダー */
export default function Page({ params }: PageProps<"/patients/[patientId]/orders">) {
  return (
    <Suspense>
      <Connected sample={<SampleOrdersScreen params={params} />}>
        <OrdersScreen params={params} />
      </Connected>
    </Suspense>
  );
}
