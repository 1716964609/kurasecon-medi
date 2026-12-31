"use client";

import { Notice } from "@/components/notice";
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
      {isUnconfirmed && <Notice tone="pending">{category}のアレルギーは、まだ確認していません。</Notice>}
      {isNone && <p className="text-muted-foreground">{category}のアレルギー：なし</p>}
    </>
  );
}
