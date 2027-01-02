"use client";

import { useState } from "react";
import { FormDialog } from "@/components/form-dialog";
import { Refusal } from "@/components/refusal";
import { Button } from "@/components/ui/button";
import { AccountingItemSearch, type FoundItem, type Setting } from "@/features/orders/item-search";
import { idIn } from "@/features/orders/picked-items";
import type { CalculationItemInput, CalculationUnitInput } from "@/gql/graphql";
import { useSubmit } from "@/lib/use-submit";
import { AccidentFeeDialog, usesAccidentFees } from "./accident-charge";
import type { Combination } from "./accounting";
import { CATEGORY_CHOICES } from "./category";

/** 見つかった項目を、会計に渡す形にする */
function toItem({ key, medicineCode }: FoundItem, quantity = "1"): CalculationItemInput {
  const procedureCode = idIn(key, "procedure");
  const equipmentCode = idIn(key, "equipment");
  const serviceId = idIn(key, "service");
  return {
    quantity,
    ...(procedureCode && { procedureCode }),
    ...(equipmentCode && { equipmentCode }),
    ...(serviceId && { nonInsuredServiceId: Number(serviceId) }),
    ...(medicineCode && { medicineCode }),
  };
}

/**
 * 項目を探して、新しい算定単位として足す。
 * 診療行為と保険外診療はすぐに足し、医薬品と器材は、数量と診療識別を選んでから足す
 */
export function AddUnit({
  on,
  setting,
  combinations,
  onAdd,
}: {
  on: string;
  setting: Setting;
  /** この日に選べる保険。労災か自賠責があれば、それだけの項目も足せる */
  combinations: Combination[];
  onAdd: (input: CalculationUnitInput) => Promise<unknown>;
}) {
  const { reasons, submit } = useSubmit();
  const [picked, setPicked] = useState<FoundItem | null>(null);
  const [isAddingFee, setIsAddingFee] = useState(false);
  return (
    <>
      <AccountingItemSearch
        on={on}
        setting={setting}
        onSelect={(item) =>
          idIn(item.key, "procedure") || idIn(item.key, "service")
            ? submit(() => onAdd({ items: [toItem(item)] }))
            : setPicked(item)
        }
      />
      <Refusal reasons={reasons} />
      {combinations.some(usesAccidentFees) && (
        <Button variant="secondary" className="self-start" onClick={() => setIsAddingFee(true)}>
          労災と自賠責の項目を足す
        </Button>
      )}
      {isAddingFee && (
        <AccidentFeeDialog on={on} combinations={combinations} onAdd={onAdd} onClose={() => setIsAddingFee(false)} />
      )}
      {picked && (
        <FormDialog
          open
          onOpenChange={(open) => !open && setPicked(null)}
          title={picked.name}
          fields={[
            { name: "quantity", label: "数量", type: "number", unit: picked.unit, required: true, width: "half" },
            { name: "times", label: "回数（内服薬では日数）", type: "number", required: true, width: "half" },
            { name: "category", label: "診療識別", type: "select", options: CATEGORY_CHOICES, required: true },
          ]}
          initial={{ quantity: "1", times: "1" }}
          action="足す"
          onSave={async ({ quantity, times, category }) => {
            await onAdd({ items: [toItem(picked, quantity)], times: Number(times), categoryCode: category });
            setPicked(null);
          }}
        />
      )}
    </>
  );
}
