import {
  CalculatorIcon,
  DropletIcon,
  FootprintsIcon,
  HeartPulseIcon,
  PillIcon,
  RadiationIcon,
  SyringeIcon,
  TestTubeIcon,
  UtensilsIcon,
  type LucideIcon,
} from "lucide-react";
import type { OrderKind } from "./order-view";

/** オーダーの種類を表す絵。同じ種類には、どの画面でも同じ絵を使う */
export const ORDER_ICONS: Record<OrderKind, LucideIcon> = {
  処方: PillIcon,
  注射: SyringeIcon,
  検体検査: TestTubeIcon,
  生体検査: HeartPulseIcon,
  照射: RadiationIcon,
  リハビリ: FootprintsIcon,
  食事: UtensilsIcon,
  会計依頼: CalculatorIcon,
  輸血: DropletIcon,
};
