import { SectionMenu } from "@/components/layout/section-menu";

const ITEMS = [
  { label: "施設基準の一覧", href: "/facility-standards" },
  { label: "様式9", href: "/facility-standards/form-9" },
];

export function StandardsMenu({ current }: { current: string }) {
  return <SectionMenu items={ITEMS} current={current} />;
}
