import { SectionMenu } from "@/components/layout/section-menu";

const label = { list: "病棟の患者", vitals: "バイタルの一括入力", injections: "注射の実施", need: "看護必要度" };

/** 病棟の画面を切り替える。選んでいる病棟は変えない */
export function WardMenu({ wardId, current }: { wardId: string; current: keyof typeof label }) {
  return (
    <SectionMenu
      current={label[current]}
      items={[
        { label: label.list, href: `/wards?ward=${wardId}` },
        { label: label.vitals, href: `/wards/${wardId}/vitals` },
        { label: label.injections, href: `/wards/${wardId}/injections` },
        { label: label.need, href: `/wards/${wardId}/nursing-need` },
      ]}
    />
  );
}
