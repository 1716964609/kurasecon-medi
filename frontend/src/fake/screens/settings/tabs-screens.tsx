"use client";

import { COPAYMENT_MASTERS, HOSPITAL_MASTERS, LAB_TEST_MASTER, RECORD_MASTERS, RULE_MASTER } from "./masters";
import { MasterTabsScreen } from "./masters-tabs";
import { ORDER_COST_RULE_MASTER, ORDER_ITEM_MASTERS } from "./order-item-masters";

/** S31 算定ルール（UC-005） */
export function CalculationRulesScreen() {
  return <MasterTabsScreen current="算定ルール" masters={[RULE_MASTER, ORDER_COST_RULE_MASTER]} />;
}

/** S32 自己負担と公費（UC-006、UC-007） */
export function CopaymentScreen() {
  return <MasterTabsScreen current="自己負担と公費" masters={COPAYMENT_MASTERS} />;
}

/** S33 院内マスター（UC-010） */
export function HospitalMastersScreen() {
  return <MasterTabsScreen current="院内マスター" masters={[...HOSPITAL_MASTERS, ...ORDER_ITEM_MASTERS]} />;
}

/** S34 検査項目（UC-011） */
export function LabTestsScreen() {
  return <MasterTabsScreen current="検査項目" masters={[LAB_TEST_MASTER]} />;
}

/** S37 記録とデータの項目（UC-028、UC-030、UC-031） */
export function RecordItemsScreen() {
  return <MasterTabsScreen current="記録とデータの項目" masters={RECORD_MASTERS} />;
}
