"use client";

import {
  DepartmentSection,
  DosageUsageSection,
  NonInsuredServiceSection,
  PaymentMethodSection,
  VisitPurposeSection,
} from "./hospital-master-sections";
import { MasterTabs } from "./master-tabs";
import { BloodProductSection, MedicineSection } from "./medicine-sections";
import { ImagingDeviceSection, ImagingOptionSection, MealItemSection } from "./order-item-sections";

const TABS = {
  採用薬: MedicineSection,
  用法: DosageUsageSection,
  保険外診療: NonInsuredServiceSection,
  診療科: DepartmentSection,
  来院目的: VisitPurposeSection,
  支払方法: PaymentMethodSection,
  食事の項目: MealItemSection,
  撮影の装置: ImagingDeviceSection,
  撮影の選択肢: ImagingOptionSection,
  血液製剤: BloodProductSection,
};

/** S33 院内マスター（UC-010） */
export function HospitalMastersScreen() {
  return <MasterTabs current="院内マスター" tabs={TABS} />;
}
