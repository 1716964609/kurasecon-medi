import { ListLayout } from "@/components/layout/list-layout";
import { SectionMenu } from "@/components/layout/section-menu";

/** 何についての設定かで分ける。探すときに、全部を読まなくて済むようにする */
const GROUPS = [
  {
    label: "病院と職員",
    items: [
      { label: "施設", href: "/settings/facility" },
      { label: "ユーザーと権限", href: "/settings/users" },
      { label: "施設基準", href: "/facility-standards" },
    ],
  },
  {
    label: "診療で使うもの",
    items: [
      { label: "院内マスター", href: "/settings/masters" },
      { label: "検査項目", href: "/settings/lab-tests" },
      { label: "セットとテンプレート", href: "/settings/sets" },
      { label: "定期処方の締切", href: "/settings/prescription-schedules" },
      { label: "記録とデータの項目", href: "/settings/records" },
      { label: "説明文書", href: "/settings/explanation-forms" },
    ],
  },
  {
    label: "点数と負担",
    items: [
      { label: "国のマスター", href: "/settings/national-masters" },
      { label: "算定ルール", href: "/settings/calculation-rules" },
      { label: "自己負担と公費", href: "/settings/copayment" },
      { label: "労災と自賠責の基準", href: "/settings/accident-standards" },
    ],
  },
  { label: "試す", items: [{ label: "シミュレーター", href: "/simulators" }] },
];

/** 設定の画面。左のメニューは、どの設定でも同じにする */
export function SettingsLayout({ current, children }: { current: string; children: React.ReactNode }) {
  return (
    <ListLayout
      title="設定"
      menu={GROUPS.map(({ label, items }) => (
        <section key={label} aria-label={label} className="mb-2.5">
          <h2 className="px-3.5 pb-1 text-xs text-muted-foreground">{label}</h2>
          <SectionMenu items={items} current={current} />
        </section>
      ))}
    >
      {children}
    </ListLayout>
  );
}
