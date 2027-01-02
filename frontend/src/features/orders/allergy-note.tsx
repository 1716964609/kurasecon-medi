"use client";

import { Notice } from "@/components/notice";
import { ForeignMedicineNote } from "@/features/foreign-medicines/foreign-medicine-note";
import { CareRequestNote } from "@/features/languages/care-request-note";
import { graphql } from "@/gql";
import { useData } from "@/lib/query";
import type { OrderKind } from "./order-view";

const ALLERGIES = graphql(`
  query AllergiesForOrder($patientId: Long!, $kind: OrderKind!) {
    allergiesForOrder(patientId: $patientId, kind: $kind) {
      category
      isNone
      isUnconfirmed
      active {
        name
      }
    }
  }
`);

export function AllergyNote({ patientId, kind }: { patientId: number; kind: OrderKind }) {
  const { data } = useData(ALLERGIES, { patientId, kind });
  if (!data) return null;
  const { category, active, isNone, isUnconfirmed } = data.allergiesForOrder;
  return (
    <>
      {active.length > 0 && (
        <Notice tone="problem">
          <strong>
            {category}のアレルギー：{active.map(({ name }) => name).join("、")}
          </strong>
        </Notice>
      )}
      {isUnconfirmed && (
        <Notice tone="pending">
          {active.length > 0
            ? `上のほかに${category}のアレルギーがないかは、まだ確認していません。`
            : `${category}のアレルギーは、まだ確認していません。`}
        </Notice>
      )}
      {isNone && <p className="text-muted-foreground">{category}のアレルギー：なし</p>}
      {kind === "食事" ? <CareRequestNote patientId={patientId} /> : <ForeignMedicineNote patientId={patientId} />}
    </>
  );
}
