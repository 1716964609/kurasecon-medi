"use client";

import Link from "next/link";
import { Notice } from "@/components/notice";
import { nameOf, usePatientForeignMedicines } from "./foreign-medicine";

/** 診察とオーダーに出す、飲んでいる海外の薬（UC-100 の手順 9、UC-034 への追加）。保存は止めない */
export function ForeignMedicineNote({ patientId }: { patientId: number }) {
  const medicines = usePatientForeignMedicines(patientId).data?.patientForeignMedicines.filter(
    ({ record }) => record.endedOn === null,
  );
  if (!medicines?.length) return null;
  return (
    <Notice tone="pending" title="飲んでいる海外の薬">
      <ul className="flex flex-col gap-0.5">
        {medicines.map((view) => (
          <li key={view.record.id}>
            {view.record.status === "確認済" ? (
              <>
                {nameOf(view)}：
                {view.matches
                  .map(({ ingredientName, facilityMedicineName, currentOrders }) =>
                    [
                      ingredientName,
                      facilityMedicineName && `同じ成分の採用薬 ${facilityMedicineName}`,
                      currentOrders.length > 0 && `今のオーダーにもあります`,
                    ]
                      .filter(Boolean)
                      .join("、"),
                  )
                  .join("／")}
              </>
            ) : (
              `${nameOf(view)}（${view.record.status === "成分不明" ? "成分不明" : "確認待ち"}）`
            )}
          </li>
        ))}
      </ul>
      <Link href={`/patients/${patientId}/profile`} className="underline underline-offset-4">
        海外の薬を開く
      </Link>
    </Notice>
  );
}
