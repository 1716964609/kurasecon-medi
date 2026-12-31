import { SectionMenu } from "@/components/layout/section-menu";

const ITEMS = [
  { label: "レセプト一覧", href: "/claims" },
  { label: "請求ファイル", href: "/claims/files" },
  { label: "返戻", href: "/claims/returns" },
  { label: "審査の通知", href: "/claims/notices" },
  { label: "保険会社への請求", href: "/claims/insurers" },
  { label: "算定ナビ", href: "/claims/hints" },
];

export function ClaimsMenu({ current }: { current: string }) {
  return <SectionMenu items={ITEMS} current={current} />;
}
