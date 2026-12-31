import { ListLayout } from "@/components/layout/list-layout";
import { ClaimsMenu } from "./claims-menu";

/** S44 算定ナビ。診療録から会計を試算するので、見本では動かない */
export function HintsScreen() {
  return (
    <ListLayout title="レセプト" menu={<ClaimsMenu current="算定ナビ" />}>
      <p className="px-1 text-muted-foreground">算定ナビは、サーバーにつないだときだけ使えます。</p>
    </ListLayout>
  );
}
