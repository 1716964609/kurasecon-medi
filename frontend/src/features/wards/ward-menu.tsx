import { SectionMenu } from "@/components/layout/section-menu";

const LABELS = { list: "病棟の患者", vitals: "バイタルの一括入力", injections: "注射の実施", need: "看護必要度" };

/** 病棟の画面を切り替える。選んでいる病棟は変えない */
export function WardMenu({ wardId, current }: { wardId: number | undefined; current: keyof typeof LABELS }) {
  return (
    <SectionMenu
      current={LABELS[current]}
      items={[
        { label: LABELS.list, href: wardId ? `/wards?ward=${wardId}` : "/wards" },
        ...(wardId
          ? [
              { label: LABELS.vitals, href: `/wards/${wardId}/vitals` },
              { label: LABELS.injections, href: `/wards/${wardId}/injections` },
              { label: LABELS.need, href: `/wards/${wardId}/nursing-need` },
            ]
          : []),
      ]}
    />
  );
}
