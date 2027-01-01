import { ListLayout } from "@/components/layout/list-layout";
import { SectionMenu } from "@/components/layout/section-menu";

const ITEMS = [
  { label: "施設", href: "/settings/facility" },
  { label: "ユーザーと権限", href: "/settings/users" },
  { label: "国のマスター", href: "/settings/national-masters" },
  { label: "算定ルール", href: "/settings/calculation-rules" },
  { label: "自己負担と公費", href: "/settings/copayment" },
  { label: "労災と自賠責の基準", href: "/settings/accident-standards" },
  { label: "院内マスター", href: "/settings/masters" },
  { label: "検査項目", href: "/settings/lab-tests" },
  { label: "セットとテンプレート", href: "/settings/sets" },
  { label: "定期処方の締切", href: "/settings/prescription-schedules" },
  { label: "記録とデータの項目", href: "/settings/records" },
  { label: "説明文書", href: "/settings/explanation-forms" },
  { label: "シミュレーター", href: "/simulators" },
];

/** 設定の画面。左のメニューは、どの設定でも同じにする */
export function SettingsLayout({ current, children }: { current: string; children: React.ReactNode }) {
  return (
    <ListLayout title="設定" menu={<SectionMenu items={ITEMS} current={current} />}>
      {children}
    </ListLayout>
  );
}
