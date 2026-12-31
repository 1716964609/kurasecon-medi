import { SectionMenu } from "@/components/layout/section-menu";

const ITEMS = [
  { label: "入院計算", href: "/billing/inpatient" },
  { label: "請求書と領収", href: "/billing/invoices" },
  { label: "交通事故", href: "/billing/accidents" },
];

export function BillingMenu({ current }: { current: "入院計算" | "請求書と領収" | "交通事故" }) {
  return <SectionMenu items={ITEMS} current={current} />;
}
